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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.sms.Box as MessageBox
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.data.sms.Message
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.conversations.Peek
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.screenshot.PageTopScreenshotTest
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import org.junit.After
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
 * Requests.md point 53: every tap target at least Material's minimum interactive size (LocalMinimumInteractiveComponentSize,
 * 48 dp) in the conversation with words in the field, Peek, a group's page and the page of what was shared, each drawn by
 * its real composable over SendLaterPlaceTest's stores and frame (ScreenshotBase's draw: AppSurface's theme, quiet glass
 * look and ground). Every node a tap acts on is read at its own size, unclipped (SemanticsNode.size), but the text fields
 * (Peek's is read on its own), the messages' bubbles (content, the size of their words) and the links inside a message's
 * words, which keep the sentence's line (WCAG 2.5.8's inline exception), found by the marker Compose's TextLinkScope sets
 * on them, as BasicTextLookaheadTest finds them.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/SendLaterPlaceTest.kt#assertAtLeastMinimum
 * https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation/src/androidDeviceTest/kotlin/androidx/compose/foundation/text/BasicTextLookaheadTest.kt
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class TouchTargetsTest {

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
    }

    // PageTopScreenshotTest's forgetFileRoots (FileProvider.java#getPathStrategy keeps an earlier test's folder).
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    // ScreenshotBase's draw, by day with the glass on; then, when the page reads a store, until [shown] is there.
    private fun show(shown: String?, body: @Composable () -> Unit) {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    least = LocalMinimumInteractiveComponentSize.current
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) { body() }
                    }
                }
            }
        }
        if (shown != null) compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(shown, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    // What a node says, for the failure's words.
    private fun describe(node: SemanticsNode): String {
        val words = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
            ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
            ?: node.config.getOrNull(SemanticsActions.OnClick)?.label
            ?: "node ${node.id}"
        return "$words (${node.size.width} x ${node.size.height} px)"
    }

    private val inlineLink = SemanticsMatcher.keyIsDefined(SemanticsProperties.LinkTestMarker)

    // A message's bubble (its long press "More" opens the message's menu): content at the size of its words, a line of
    // text at least 38 dp tall, as Signal's and Google Messages' bubbles; not one of point 53's controls.
    private val bubble = SemanticsMatcher("a message's bubble") { it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "More" }

    private fun assertEveryTargetLargeEnough(where: String) {
        val px = with(compose.density) { least.toPx() }
        val nodes = compose.onAllNodes(hasClickAction() and !hasSetTextAction() and !inlineLink and !bubble).fetchSemanticsNodes()
        assertTrue("$where shows its targets", nodes.isNotEmpty())
        val small = nodes.filter { it.size.width < px - 0.5f || it.size.height < px - 0.5f }
        assertTrue("$where, under $least ($px px): " + small.joinToString { describe(it) }, small.isEmpty())
    }

    @Test
    fun theConversationWithWords() {
        show(NEWEST) { ReadableScroll { ThreadScreen(threadId = 2, address = MARIE, draft = "On arrive dans dix minutes", onBack = {}) } }
        assertTrue("Copy code is shown", compose.onAllNodesWithText("Copy 482913").fetchSemanticsNodes().isNotEmpty())
        assertEveryTargetLargeEnough("the conversation")
    }

    @Test
    fun peek() {
        show(NEWEST) {
            Peek(
                Conversation(2, MARIE, NEWEST, 1_791_000_240_000L, 0, fromMe = false, failed = false),
                title = "Marie-Christine Delacroix-Beaumont", photo = null, look = null, pinned = false, archived = false,
                onDismiss = {}, onOpen = {}, onPin = {}, onArchive = {}, onRead = {}, onDelete = {}
            )
        }
        assertEveryTargetLargeEnough("Peek")
        // The quick reply's field: its pane is its target, at least 48 dp tall.
        val px = with(compose.density) { least.toPx() }
        val field = compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        assertTrue("Peek's field: ${describe(field)}", field.size.height >= px - 0.5f)
    }

    private fun said(id: Long, body: String, box: MessageBox = MessageBox.RECEIVED) =
        Message(id, 1, MARIE, body, 1_791_000_000_000L + id * 60_000, box, read = true, delivered = true, subId = 1)

    // A code, a link and a meeting: kinds of the shared page and action pills of a bubble.
    private val talk = listOf(
        said(1, "Le code est 482913"),
        said(2, "Regarde https://www.example.com/?utm_source=x&id=3"),
        said(3, "On se voit demain à 14h", MessageBox.SENT)
    )

    @Test
    fun theGroupPage() {
        show(null) {
            PersonPage(
                name = "Marie-Christine, Ahmed, Joëlle", number = null, address = MARIE,
                photo = null, contactId = null, group = true, encrypted = true,
                messages = talk, stranger = { false },
                calls = CallChoices(phone = null, encrypted = null, video = null),
                onBackground = {}, onEncryption = {}, onName = {},
                groupTools = GroupTools(
                    members = listOf(
                        GroupMember(MARIE, "Marie-Christine Delacroix-Beaumont"),
                        GroupMember("+33699887766", "Ahmed"),
                        GroupMember("+33611223344", "Joëlle Martin")
                    ),
                    chat = true, left = false, picture = null, mentionsOn = true,
                    onMentions = {}, onPicture = {}, onRemove = {}, onLeave = {}
                ),
                onClose = {}
            )
        }
        assertTrue("a member's remove button is shown", compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().any {
            it.config.getOrNull(SemanticsActions.OnClick)?.label?.startsWith("Remove ") == true
        })
        assertEveryTargetLargeEnough("the group's page")
    }

    @Test
    fun theSharedPage() {
        show(null) { SharedPage("Marie-Christine Delacroix-Beaumont", talk, stranger = { false }) {} }
        assertTrue("the kinds' chips are shown", compose.onAllNodesWithText("All").fetchSemanticsNodes().isNotEmpty())
        assertEveryTargetLargeEnough("the shared page")
    }
}

private const val MARIE = "+33612345678"
private const val NEWEST = "Le code de la porte est 482913"
