package com.yaz.sms.feature.thread

import android.Manifest
import android.app.Application
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.screenshot.PageTopScreenshotTest
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requests.md point 45, on ThreadScreen itself over PageTopScreenshotTest's stores (Suite U6, no jump; ui-rules 12):
 * - the first letter typed, over SMS and over the encrypted chat, moves no bubble: the newest message stays at the
 *   same height on the screen (the list's bottom padding follows the composer's height, ThreadScreen's composerHeight);
 * - every tap target of the composer, in each state it shows (empty, words over SMS, words over the chat, the styles
 *   shown), is at least Material's minimum interactive size, read from LocalMinimumInteractiveComponentSize.
 * The frame is ScreenshotBase's draw (AppSurface's theme, quiet glass look and ground), the stores and Koin as
 * PageTopScreenshotTest's.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ScreenshotBase.kt#draw
 * https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#LocalMinimumInteractiveComponentSize
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class SendLaterPlaceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var least: Dp = 0.dp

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
        File(compose.activity.filesDir, "chat-links.json").delete()
    }

    // PageTopScreenshotTest's forgetFileRoots (FileProvider.java#getPathStrategy keeps an earlier test's folder).
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    // ComposerWordsScreenshotTest's chatWithMarie: the number proven for a chat in chat-links.json, before RichChat reads it.
    private fun chatWithMarie() {
        File(compose.activity.filesDir, "chat-links.json").writeText(
            """{"612345678": {"phone": "$MARIE", "chatId": 7, "proven": true}}"""
        )
    }

    // ScreenshotBase's draw, by day with the glass on, then the conversation read and settled.
    private fun showThread(draft: String) {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    least = LocalMinimumInteractiveComponentSize.current
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            ReadableScroll { ThreadScreen(threadId = 2, address = MARIE, draft = draft, onBack = {}) }
                        }
                    }
                }
            }
        }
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

    private fun typeFirstLetter() {
        compose.onNode(hasSetTextAction()).performTextInput("O")
        settle()
    }

    private fun assertAtLeastMinimum(matcher: SemanticsMatcher, what: String) {
        val nodes = compose.onAllNodes(matcher).fetchSemanticsNodes()
        assertTrue("$what is shown", nodes.isNotEmpty())
        val px = with(compose.density) { least.toPx() }
        nodes.forEach { node ->
            val b = node.boundsInRoot
            assertTrue("$what: ${b.width} x ${b.height} px, under $least ($px px)", b.width >= px - 0.5f && b.height >= px - 0.5f)
        }
    }

    private fun tap(label: String) = hasContentDescription(label) and hasClickAction()

    // Material's trailing icon test: the 48 dp icon button sized and placed inside the field. Here the field's own icons lie
    // within its line and the 15 dp above and under it (Composer's padding): their 48 dp overlap the field's padding and
    // never make it taller.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/TextFieldTest.kt#testTextField_trailingAndLeading_sizeAndPosition_iconButton
    private fun assertWithinTheField(label: String) {
        val field = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val trailingPosition = compose.onNode(tap(label)).fetchSemanticsNode().boundsInRoot
        val padding = with(compose.density) { 15.dp.toPx() } + 0.5f
        assertTrue("$label: from ${trailingPosition.top} to ${trailingPosition.bottom}, the field from ${field.top - padding} to ${field.bottom + padding}",
            trailingPosition.top >= field.top - padding && trailingPosition.bottom <= field.bottom + padding)
    }

    @Test
    fun theFirstLetterOverSmsMovesNoBubble() {
        showThread(draft = "")
        val before = newestTop()
        typeFirstLetter()
        assertEquals("the newest bubble moved", before, newestTop(), 0.5f)
    }

    @Test
    fun theFirstLetterOverTheChatMovesNoBubble() {
        chatWithMarie()
        showThread(draft = "")
        val before = newestTop()
        typeFirstLetter()
        assertEquals("the newest bubble moved", before, newestTop(), 0.5f)
    }

    @Test
    fun theEmptyComposersTargetsAreLargeEnough() {
        showThread(draft = "")
        assertAtLeastMinimum(tap("Camera"), "Camera")
        assertAtLeastMinimum(tap("Add a photo, a file or a contact"), "+")
        assertWithinTheField("Camera")
    }

    @Test
    fun theComposersTargetsOverSmsAreLargeEnough() {
        showThread(draft = "On arrive dans dix minutes")
        assertAtLeastMinimum(tap("Send later"), "Send later")
        assertWithinTheField("Send later")
        assertAtLeastMinimum(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasAnyDescendant(hasContentDescription("Send")), "Send")
        assertAtLeastMinimum(tap("Add a photo, a file or a contact"), "+")
    }

    @Test
    fun theComposersTargetsOverTheChatAreLargeEnough() {
        chatWithMarie()
        showThread(draft = "On arrive dans dix minutes")
        assertAtLeastMinimum(tap("Text styles"), "Aa")
        assertAtLeastMinimum(tap("Send later"), "Send later")
        assertWithinTheField("Text styles")
        assertWithinTheField("Send later")
        compose.onNode(tap("Text styles")).performClick()
        settle()
        listOf("bold", "italic", "underline", "strike").forEach { assertAtLeastMinimum(tap(it), it) }
    }
}

private const val MARIE = "+33612345678"
private const val NEWEST = "Le code de la porte est 482913"
