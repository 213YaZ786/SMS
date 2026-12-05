package com.yaz.sms.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.Filter
import com.yaz.sms.core.sms.SwipeAction
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.conversations.ComposeButtonRoom
import com.yaz.sms.feature.conversations.ConversationLine
import com.yaz.sms.feature.conversations.FilterCapsule
import com.yaz.sms.feature.conversations.LINE_WIDTH
import com.yaz.sms.feature.conversations.ListTopRow
import com.yaz.sms.feature.main.TabFrame
import com.yaz.sms.ui.component.PageGutter
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The list's top (requests.md points 6 and 17), drawn by the app's own frame: TabFrame as ConversationsScreen calls it on
 * every message (no title, the filter capsule in its centre, Settings at its end), over the list's column of cards on the
 * page gutter. Pictures:
 * - list_top: the list at its top, the top shown;
 * - list_top_menu: the filter pill tapped, its GlassMenu open (a Popup: the window's picture);
 * - list_top_gone: a swipe up the list, TabFrame's enterAlwaysScrollBehavior having slid the top away;
 * - list_top_back: then a short swipe down, the top back over the list;
 * - list_top_drag: a finger held halfway through a drag from the list's top, the cards following the top (point 43).
 * Each on a phone and a tablet by day and by night, with Glass effects off, right to left, at 200 % text and on a 360 dp
 * phone (ScreenshotBase). Replaces ListTopDraftScreenshotTest and ListTopHideDraftScreenshotTest, which laid copies of
 * TabFrame's top (FloatingFrame, FloatingTop, a TopAppBarState of their own) and of the filter menu's groups.
 * The swipes are the finger's (performTouchInput), since the top follows the list's nested scroll; the pill is tapped
 * through its own OnClick action, as Frontr's openSection, a touch leaving a ripple off Compose's clock.
 *
 * Ports:
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListTopHideDraftScreenshotTest.kt#ListTopHideDraftScreenshotTest
 * (its people, talk and two frames, the top gone and back)
 * not ported: capture (ScreenshotBase's), Frame (TabFrame draws the top and holds the scroll behaviour now), options
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListTopDraftScreenshotTest.kt#ListTopDraftScreenshotTest
 * (its closed and menu pictures)
 * not ported: DropdownMenuGroups (the copy of the menu: FilterCapsule's GlassMenu opens here), Top (TabFrame), capture
 * and options (ScreenshotBase's), closedPlain (every's plain)
 * https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#ConversationsScreen
 * (its TabFrame call and its LazyColumn on the page gutter, one column: the cards' rows of a wide window, CardRow, are
 * the list's own, not the top's)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class ListTopScreenshotTest : ScreenshotBase() {

    // TabFrame's setup card reads the settings and the chat through Koin: started with the app's own module, as Frontr's
    // PostMenuScreenshotTest starts it.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostMenuScreenshotTest.kt#startKoinOnce
    @Before
    fun startKoinOnce() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostMenuScreenshotTest.kt#stopKoinAgain
    @After
    fun stopKoinAgain() = stopKoin()

    private fun talk(id: Long, snippet: String, address: String, unread: Int = 0, fromMe: Boolean = false) =
        Conversation(id, address, snippet, 1_600_000_000_000L + id * 86_400_000L, unread, fromMe, failed = false)

    private val people: List<Pair<Conversation, String>> = listOf(
        talk(1, "See you at eight", "+212661234567") to "Ahmed Benali",
        talk(2, "The documents are ready, I left them at the reception desk, please come and take them before noon", "+33612345678", unread = 3) to "Joëlle Martin",
        talk(3, "Thanks a lot", "+7916123456", unread = 1) to "Valentina Ivanova",
        talk(4, "On my way", "+81901234567", fromMe = true) to "Akira Tanaka",
        talk(5, "Call me back when you can, it is about the contract and the signature", "+2348031234567", unread = 12) to "Marie-Christine Delacroix-Beaumont and her whole family",
        talk(6, "Dinner is booked for seven", "+966501234567") to "فاطمة الزهراء",
        talk(7, "Meeting moved to Friday", "+34612345678") to "Sofía García",
        talk(8, "Your code is 482913", "+353851234567", unread = 1) to "Liam O'Connor",
        talk(9, "Happy birthday, many returns of the day", "+4915123456789") to "Jürgen Weber",
        talk(10, "I will send the pictures tonight", "+5511912345678") to "Camila Souza",
        talk(11, "Ok", "+919876543210") to "Priya Nair",
        talk(12, "See you tomorrow", "+447911123456") to "Oliver Smith"
    )

    // ConversationsScreen on every message: TabFrame with the filter capsule in its centre, the list's LazyColumn under it.
    @Composable
    private fun Home() {
        val listState = rememberLazyListState()
        TabFrame(
            title = null,
            onOpenSettings = {},
            scroll = listState,
            center = {
                ListTopRow(open = false, query = "", onQuery = {}, autoFocus = false, onClose = {}) { widthStyle ->
                    FilterCapsule(filter = Filter.ALL, unreadCount = 3, spamCount = 2, spamOn = true, onFilter = {}, onSearch = {}, modifier = widthStyle)
                }
            }
        ) { padding ->
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + ComposeButtonRoom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(people, key = { it.first.threadId }) { (c, name) ->
                    Row(Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth().height(IntrinsicSize.Min)) {
                        ConversationLine(
                            c, name = name, holdMedia = false, photo = null, look = null, pinned = false,
                            onOpen = {}, onPeek = {}, encrypted = false,
                            left = SwipeAction.NONE, right = SwipeAction.NONE, archived = false,
                            note = null, onSwipe = {},
                            modifier = Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth().fillMaxHeight()
                        )
                    }
                }
            }
        }
    }

    // Every variant of one view: the four pictures, Glass effects off, right to left, then the two edges.
    private fun every(name: String, window: Boolean = false, interact: () -> Unit = {}) {
        capture(name, interact = interact, window = window) { Box(Modifier.fillMaxSize()) { Home() } }
        capture(name, interact = interact, window = window, plain = true) { Box(Modifier.fillMaxSize()) { Home() } }
        capture(name, interact = interact, window = window, rtl = true) { Box(Modifier.fillMaxSize()) { Home() } }
        captureEdge(name, interact = interact, window = window) { Box(Modifier.fillMaxSize()) { Home() } }
    }

    // The filter pill ("All", its chevron) tapped through its own OnClick action.
    private fun openMenu() {
        compose.onAllNodes(hasText("All") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    // A finger's swipe up the list from its very top: the list goes down, the top slides away with it. The list is the
    // node a lazy list marks with ScrollToIndex: the frame's top also scrolls the list (FloatingFrame's `scroll`) and
    // comes first.
    private fun goDown() {
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.3f) }
        compose.waitForIdle()
    }

    // Then a short move back up the list: the top comes back at once.
    private fun comeBack() {
        goDown()
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput { swipeDown(startY = centerY, endY = centerY + height * 0.15f) }
        compose.waitForIdle()
    }

    // A finger held on the list at its top and moved up 30 dp past the touch slop (requests.md point 43): about half the top
    // gone, the cards right under what is left of it, moved up as far. The finger stays down for the picture; the next
    // picture's drag first lets the last one go (the same window keeps its touch state), the test's end lets the last go.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    private fun holdHalfway() {
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput {
            if (currentPosition() != null) cancel()
            down(center)
            moveBy(Offset(0f, -viewConfiguration.touchSlop), delayMillis = 100L)
            repeat(3) { moveBy(Offset(0f, -10.dp.toPx()), delayMillis = 100L) }
        }
        compose.waitForIdle()
    }

    @Test
    fun top() = every("list_top")

    @Test
    fun menu() = every("list_top_menu", window = true, interact = ::openMenu)

    @Test
    fun gone() = every("list_top_gone", interact = ::goDown)

    @Test
    fun back() = every("list_top_back", interact = ::comeBack)

    @Test
    fun drag() = every("list_top_drag", interact = ::holdHalfway)
}
