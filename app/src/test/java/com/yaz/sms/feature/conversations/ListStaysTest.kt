package com.yaz.sms.feature.conversations

import android.app.Application
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.Filter
import com.yaz.sms.core.sms.SwipeAction
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.main.TabFrame
import com.yaz.sms.feature.thread.StarredEntry
import com.yaz.sms.navigation.MovableAction
import com.yaz.sms.ui.component.LocalDockPadding
import com.yaz.sms.ui.component.PageGutter
import com.yaz.sms.ui.icon.AppIcons
import com.yaz.sms.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

private const val TOP_ROW = "topRow"
private const val CAPSULE = "capsule"
private const val STARRED = "starred"
private const val PINNED = "pinned"

/**
 * The conversations list holds still (requests.md points 47, 49, 50, 51), drawn as ConversationsScreen draws it: Main's
 * LocalDockPadding (the navigation bar alone), TabFrame with ListTopRow in its centre (the filter capsule, or the search
 * field in its place), the list's LazyColumn on the page gutter with its end room for the compose button
 * (ComposeButtonRoom), Starred as the search's first row, the pinned faces, the cards, and Main's MovableAction over it.
 * - the search opened and closed: the top's row keeps its place and its height, the list's first row its y (Starred while
 *   the search is open, the pinned faces under it);
 * - a pinned face unread then read: no card moves;
 * - the filter menu: its top 8 dp under the capsule's bottom;
 * - at the list's end, with a phone's three-button navigation bar: the last card ends the button's room above the bar, 16 dp
 *   above the button, the button 16 dp above the bar.
 * The screen's TabFrame call and list as ListTopScreenshotTest copies them, Koin started as it starts it.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListTopScreenshotTest.kt#ListTopScreenshotTest
 * The insets sent as Frontr's PostPageScreenshotTest sends them (WindowInsetsPaddingTest's sendInsets).
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostPageScreenshotTest.kt#sendInsets
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class ListStaysTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun startKoinOnce() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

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

    // The screen's state the tests turn: the search, and the pinned conversation's unread count.
    private var searchOpen by mutableStateOf(false)
    private var pinnedUnread by mutableStateOf(0)

    private fun pinned() = talk(20, "Are you coming to the wedding on Saturday? We kept you a seat at our table", "+33699887766", unread = pinnedUnread)

    // Main's frame and ConversationsScreen on every message, one column.
    @Composable
    private fun Home() {
        val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        CompositionLocalProvider(LocalDockPadding provides navigationBar) {
            Box(Modifier.fillMaxSize()) {
                val listState = rememberLazyListState()
                val open = searchOpen
                var wasSearching by remember { mutableStateOf(open) }
                SideEffect {
                    if (wasSearching != open) listState.requestScrollToItem(0)
                    wasSearching = open
                }
                TabFrame(
                    title = null,
                    onOpenSettings = {},
                    scroll = listState,
                    pinTop = open,
                    center = {
                        Box(Modifier.testTag(TOP_ROW)) {
                            ListTopRow(open = open, query = "", onQuery = {}, autoFocus = false, onClose = {}) { widthStyle ->
                                FilterCapsule(
                                    filter = Filter.ALL, unreadCount = 3, spamCount = 2, spamOn = true, onFilter = {}, onSearch = {},
                                    modifier = widthStyle.testTag(CAPSULE)
                                )
                            }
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
                        if (open) item(key = "starred") {
                            Box(Modifier.animateItem().fillMaxWidth().testTag(STARRED), contentAlignment = Alignment.Center) { StarredEntry {} }
                        }
                        item(key = "pinned") {
                            Box(Modifier.animateItem().testTag(PINNED)) {
                                PinnedFaces(listOf(pinned()), face = { PinnedFace("Nadia Haddad", null, null) }, selected = { null }, onOpen = {}, onPeek = {})
                            }
                        }
                        items(people, key = { it.first.threadId }) { (c, name) ->
                            Box(Modifier.animateItem().testTag("card/${c.threadId}")) {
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
                MovableAction(icon = AppIcons.NewChat, label = "New message", snapFraction = null, onSnapFraction = {}, onClick = {})
            }
        }
    }

    private fun show() {
        compose.activity.setContent { AppTheme(darkTheme = false, dynamicColor = false) { Home() } }
        settle()
    }

    // Every glide and fade over.
    private fun settle() {
        compose.mainClock.advanceTimeBy(2_000L)
        compose.waitForIdle()
    }

    private fun bounds(tag: String): Rect = compose.onNode(hasTestTag(tag)).fetchSemanticsNode().boundsInRoot

    private fun dp(value: Float): Float = value * compose.density.density

    @Test
    fun theSearchMovesNeitherTheTopNorTheFirstRow() {
        show()
        val row = bounds(TOP_ROW)
        val firstRow = bounds(PINNED).top
        searchOpen = true
        settle()
        assertEquals("the top's row kept its place", row.top, bounds(TOP_ROW).top, 0.5f)
        assertEquals("the top's row kept its height", row.height, bounds(TOP_ROW).height, 0.5f)
        assertEquals("the list's first row, Starred, where the first row was", firstRow, bounds(STARRED).top, 0.5f)
        assertEquals("the pinned faces right under Starred", bounds(STARRED).bottom + dp(8f), bounds(PINNED).top, 0.5f)
        searchOpen = false
        settle()
        assertEquals("the top's row as it was", row, bounds(TOP_ROW))
        assertEquals("the first row back where it was", firstRow, bounds(PINNED).top, 0.5f)
    }

    @Test
    fun aPinnedFaceWritingMovesNoCard() {
        show()
        val card = bounds("card/1").top
        val faces = bounds(PINNED).height
        pinnedUnread = 1
        settle()
        assertEquals("the pinned faces' row kept its height", faces, bounds(PINNED).height, 0.5f)
        assertEquals("the first card did not move", card, bounds("card/1").top, 0.5f)
        pinnedUnread = 0
        settle()
        assertEquals("read again, the first card still there", card, bounds("card/1").top, 0.5f)
    }

    @Test
    fun theFilterMenuOpensEightUnderTheCapsule() {
        show()
        val capsule = compose.onNode(hasTestTag(CAPSULE)).fetchSemanticsNode().boundsInWindow
        compose.onAllNodes(hasText("All") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        // The menu's top is its first row's, All: GlassMenu's rows fill their group to its edges (DropdownMenuItemContent),
        // and its Popup covers the whole window from its origin, so both are read in window coordinates. The pill reads All
        // too, above the menu.
        val first = compose.onAllNodes(hasText("All") and hasClickAction()).fetchSemanticsNodes().maxOf { it.boundsInWindow.top }
        assertEquals("8 dp under the capsule", dp(8f), first - capsule.bottom, 1f)
    }

    // Ported from https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#sendInsets
    // through Frontr's PostPageScreenshotTest: the insets go to the activity's content view.
    private fun sendInsets(type: Int, sentInsets: Insets): WindowInsetsCompat {
        val insets = WindowInsetsCompat.Builder().setInsets(type, sentInsets).build()
        return compose.runOnIdle {
            val windowInsets = insets.toWindowInsets()!!
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val returnedInsets = view.dispatchApplyWindowInsets(windowInsets)
            WindowInsetsCompat.toWindowInsetsCompat(returnedInsets, view)
        }
    }

    @Test
    fun theLastCardEndsTheButtonsRoomAboveTheBar() {
        show()
        val bar = 48f
        sendInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, dp(bar).roundToInt()))
        settle()
        // The pinned faces, then the twelve cards: the last at index 12.
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(people.size)
        settle()
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val last = bounds("card/12")
        val button = compose.onNode(hasContentDescription("New message") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val aboveBar = window.bottom - dp(bar)
        assertEquals("the space under the last card is the button's room", dp(16f + 64f + 16f), aboveBar - last.bottom, 1f)
        assertEquals("the last card 16 dp above the button", dp(16f), button.top - last.bottom, 1f)
        assertEquals("the button 16 dp above the bar", dp(16f), aboveBar - button.bottom, 1f)
    }
}
