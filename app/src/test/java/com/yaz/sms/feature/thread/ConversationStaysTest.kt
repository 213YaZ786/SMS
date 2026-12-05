package com.yaz.sms.feature.thread

import android.Manifest
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.mms.MmsPart
import com.yaz.sms.core.voice.Transcriber
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.conversations.dayLabel
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.screenshot.PageTopScreenshotTest
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requests.md points 46 and 52, on ThreadScreen itself over PageTopScreenshotTest's stores, as SendLaterPlaceTest:
 * - nothing that appears under the conversation moves it (Suite U6): the newest bubble stays at the same height when the +
 *   opens (its tiles float over the conversation), when the 141st character of a plain SMS shows the counter (in Send's
 *   column, no row of its own), and a voice message stays put when its transcript arrives (its one line there from the
 *   first frame, Transcriber's state set as Language would leave it);
 * - one gutter: the list's sides (a day's heading, as wide as the list's rows), the composer's (+ and Send) and the top's
 *   (More, and the face centred between the top's ends) on the same x, on a phone and on a tablet's readable column.
 * The frame is SendLaterPlaceTest's (ScreenshotBase's draw: AppSurface's theme, quiet glass look and ground).
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/SendLaterPlaceTest.kt
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class ConversationStaysTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, ContactsContract.AUTHORITY)
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)
        forgetFileRoots()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
        forgetFileRoots()
    }

    // PageTopScreenshotTest's forgetFileRoots (FileProvider.java#getPathStrategy keeps an earlier test's folder).
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    // ScreenshotBase's draw, by day with the glass on.
    private fun frame(body: @Composable () -> Unit) {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            ReadableScroll { body() }
                        }
                    }
                }
            }
        }
    }

    // The conversation read and settled.
    private fun showThread(draft: String) {
        frame { ThreadScreen(threadId = 2, address = MARIE, draft = draft, onBack = {}) }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(NEWEST, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
    }

    private fun settle() {
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    // Where the newest bubble's words sit on the screen, in pixels from the top.
    private fun newestTop(): Float =
        compose.onAllNodesWithText(NEWEST, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.top

    private fun tap(label: String) = hasContentDescription(label) and hasClickAction()

    private fun bounds(matcher: SemanticsMatcher): Rect = compose.onNode(matcher).fetchSemanticsNode().boundsInRoot

    @Test
    fun thePlusOpeningMovesNoBubble() {
        showThread(draft = "")
        val before = newestTop()
        val plus = bounds(tap("Add a photo, a file or a contact"))
        compose.onNode(tap("Add a photo, a file or a contact")).performClick()
        settle()
        val tiles = compose.onAllNodesWithContentDescription("Photos").fetchSemanticsNodes()
        assertTrue("the tiles are shown", tiles.isNotEmpty())
        assertTrue("the tiles end above the composer", tiles.all { it.boundsInRoot.bottom <= plus.top + 0.5f })
        assertEquals("the newest bubble moved", before, newestTop(), 0.5f)
    }

    @Test
    fun theCounterAtThe141stCharacterMovesNoBubble() {
        // A plain SMS of 140 characters on many lines: the field is at its six lines already, the counter not yet shown
        // (one SMS, 20 left); the 141st character shows it.
        showThread(draft = "Bonjour\n".repeat(18).take(140))
        assertTrue("no counter at 140 characters", compose.onAllNodesWithText(" left", substring = true).fetchSemanticsNodes().isEmpty())
        val before = newestTop()
        compose.onNode(hasSetTextAction()).performTextInput("x")
        settle()
        assertTrue("the counter is shown", compose.onAllNodesWithText(" left", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals("the newest bubble moved", before, newestTop(), 0.5f)
    }

    @Test
    fun aTranscriptArrivingMovesNothing() {
        // Language on the phone, ours and signed as SMS (Transcriber.available: Sisters.packages("language") and
        // PackageManager.checkSignatures, Robolectric's comparing PackageInfo.signatures).
        val packages = shadowOf(compose.activity.packageManager)
        val ours = arrayOf(Signature("5ab1e5"))
        packages.getInternalMutablePackageInfo(compose.activity.packageName).signatures = ours
        packages.installPackage(PackageInfo().apply {
            packageName = LANGUAGE
            applicationInfo = ApplicationInfo().apply { packageName = LANGUAGE }
            signatures = ours
        })
        val part = MmsPart(Uri.parse("content://com.yaz.sms.test/voice/1"), "audio/mp4", "voice-1.m4a")
        val key = part.uri.toString()
        val transcriber = GlobalContext.get().get<Transcriber>()
        // Language listening to it, as Transcriber.transcribe leaves it while it waits: the tile's first frames.
        flow<Map<String, Transcriber.State>>(transcriber, "_states").value = mapOf(key to Transcriber.State.Working)
        // The voice message as the newest, at the bottom as the conversation's list lays it.
        frame { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { VoiceTile(part, mine = false) } }
        settle()
        assertTrue("its line is there while it listens", compose.onAllNodesWithText("Writing it out").fetchSemanticsNodes().isNotEmpty())
        val before = compose.onAllNodesWithContentDescription("Play").fetchSemanticsNodes().first().boundsInRoot.top
        // The words arrive, as Transcriber.transcribe sets them.
        flow<Map<String, String>>(transcriber, "_texts").value = mapOf(key to WORDS)
        flow<Map<String, Transcriber.State>>(transcriber, "_states").value = mapOf(key to Transcriber.State.Done(WORDS))
        settle()
        assertTrue("the words are shown", compose.onAllNodesWithText(WORDS).fetchSemanticsNodes().isNotEmpty())
        val after = compose.onAllNodesWithContentDescription("Play").fetchSemanticsNodes().first().boundsInRoot.top
        assertEquals("the voice message moved when its words came", before, after, 0.5f)
        // A tap shows them all: the tile grows, on the user's own move.
        compose.onAllNodesWithText(WORDS).onFirst().performClick()
        settle()
        val open = compose.onAllNodesWithContentDescription("Play").fetchSemanticsNodes().first().boundsInRoot.top
        assertTrue("a tap opens every line", open < after - 0.5f)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> flow(transcriber: Transcriber, name: String): MutableStateFlow<T> =
        Transcriber::class.java.getDeclaredField(name).apply { isAccessible = true }.get(transcriber) as MutableStateFlow<T>

    // The list's sides are a day's heading, as wide as the list's rows (the widest node with its words); the composer's are
    // the + and Send, the top's end More, its face centred between the top's two ends.
    private fun assertOneGutter() {
        showThread(draft = "On arrive dans dix minutes")
        val day = dayLabel(Instant.ofEpochMilli(FIRST).atZone(ZoneId.systemDefault()).toLocalDate())
        val list = compose.onAllNodesWithText(day, useUnmergedTree = true).fetchSemanticsNodes().maxBy { it.boundsInRoot.width }.boundsInRoot
        val plus = bounds(tap("Add a photo, a file or a contact"))
        val send = bounds(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasAnyDescendant(hasContentDescription("Send")))
        val more = bounds(tap("More"))
        val face = compose.onAllNodesWithContentDescription(", details", substring = true).fetchSemanticsNodes().first().boundsInRoot
        assertEquals("the composer's start", list.left, plus.left, 0.5f)
        assertEquals("the composer's end", list.right, send.right, 0.5f)
        assertEquals("the top's end", list.right, more.right, 0.5f)
        assertEquals("the top's middle", (list.left + list.right) / 2f, face.center.x, 0.5f)
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val gutter = with(compose.density) { 16.dp.toPx() }
        assertEquals("the list is centred in the window", list.left - window.left, window.right - list.right, 0.5f)
        assertTrue("at least the gutter from the edge", list.left - window.left >= gutter - 0.5f)
    }

    @Test
    fun onAPhoneTheListTheComposerAndTheTopShareOneGutter() {
        assertOneGutter()
        val gutter = with(compose.density) { 16.dp.toPx() }
        val day = dayLabel(Instant.ofEpochMilli(FIRST).atZone(ZoneId.systemDefault()).toLocalDate())
        val list = compose.onAllNodesWithText(day, useUnmergedTree = true).fetchSemanticsNodes().maxBy { it.boundsInRoot.width }.boundsInRoot
        assertEquals("the gutter on a phone", gutter, list.left, 0.5f)
    }

    @Test
    fun onATabletTheListTheComposerAndTheTopShareOneGutter() {
        val saved = RuntimeEnvironment.getQualifiers()
        try {
            RuntimeEnvironment.setQualifiers("w1280dp-h800dp-320dpi")
            assertOneGutter()
        } finally {
            RuntimeEnvironment.setQualifiers(saved)
        }
    }
}

private const val MARIE = "+33612345678"
private const val NEWEST = "Le code de la porte est 482913"
// The first message of the conversation (PageTopScreenshotTest.Stores), its day's heading.
private const val FIRST = 1_791_000_000_000L
private const val LANGUAGE = "com.yaz.language"
private const val WORDS = "Je serai là dans dix minutes, garde-moi une place près de la fenêtre, et commande-moi un café s'il te plaît"
