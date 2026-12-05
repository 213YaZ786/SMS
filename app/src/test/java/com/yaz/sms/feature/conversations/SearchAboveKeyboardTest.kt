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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.Filter
import com.yaz.sms.core.sms.SwipeAction
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.main.TabFrame
import com.yaz.sms.ui.component.LocalDockPadding
import com.yaz.sms.ui.component.PageGutter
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

/**
 * The conversations' search results end above the keyboard (requests.md point 48): TabFrame's bottom is the navigation
 * bar or the keyboard, the larger, so the list's last card, its end room for the compose button kept, ends above the
 * keyboard as it ends above the bar. Drawn as ListStaysTest draws the list (Main's LocalDockPadding, TabFrame with the
 * search open in its centre, the cards on the page gutter with ComposeButtonRoom), the keyboard sent as it sends the bar.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/conversations/ListStaysTest.kt#theLastCardEndsTheButtonsRoomAboveTheBar
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class SearchAboveKeyboardTest {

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

    // Twelve results of a search for "a".
    private val found = (1L..12L).map { id ->
        Conversation(id, "+3361234567$id", "A message with an a, number $id", 1_600_000_000_000L + id * 86_400_000L, 0, fromMe = false, failed = false)
    }

    private fun show() {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                CompositionLocalProvider(LocalDockPadding provides navigationBar) {
                    val listState = rememberLazyListState()
                    TabFrame(
                        title = null,
                        onOpenSettings = {},
                        scroll = listState,
                        pinTop = true,
                        center = {
                            ListTopRow(open = true, query = "a", onQuery = {}, autoFocus = false, onClose = {}) { widthStyle ->
                                FilterCapsule(filter = Filter.ALL, unreadCount = 0, spamCount = 0, spamOn = true, onFilter = {}, onSearch = {}, modifier = widthStyle)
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
                            items(found, key = { it.threadId }) { c ->
                                Box(Modifier.testTag("card/${c.threadId}")) {
                                    Row(Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth().height(IntrinsicSize.Min)) {
                                        ConversationLine(
                                            c, name = "Person ${c.threadId}", holdMedia = false, photo = null, look = null, pinned = false,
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
                }
            }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(2_000L)
        compose.waitForIdle()
    }

    private fun dp(value: Float): Float = value * compose.density.density

    // ListStaysTest's sendInsets (WindowInsetsPaddingTest's): the insets go to the activity's content view.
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
    fun theLastResultEndsAboveTheKeyboard() {
        show()
        val keyboard = 320f
        sendInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, dp(keyboard).roundToInt()))
        settle()
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(found.size - 1)
        settle()
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val last = compose.onNode(hasTestTag("card/12")).fetchSemanticsNode().boundsInRoot
        assertEquals("the last result ends the button's room above the keyboard", dp(16f + 64f + 16f), window.bottom - dp(keyboard) - last.bottom, 1f)
    }
}
