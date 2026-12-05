package com.yaz.sms.feature.thread

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.sms.Box as MessageBox
import com.yaz.sms.data.sms.Message
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import kotlin.math.roundToInt

/**
 * The conversation's More menu and the person page's end (requests.md points 50 and 49).
 * - More opens the panes kit's GlassMenu 8 dp under its button, every row its icon then its words, in Signal's
 *   ConversationOptionsMenu order: the calls and Add contact, then Search, Silence and Vanishing messages;
 * - the person page, on a phone on its side with three-button navigation, scrolled to its end: its last row ends 16 dp
 *   above the navigation bar.
 * The page drawn as PersonPageScreenshotTest draws it; the bar sent as Frontr's PostPageScreenshotTest sends insets, to the
 * page's own window (a Dialog drawn under the bars, decorFitsSystemWindows off).
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/PersonPageScreenshotTest.kt#contactPage
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostPageScreenshotTest.kt#sendInsets
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class MoreMenuAndPageEndTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun dp(value: Float): Float = value * compose.density.density

    // Every glide and fade over.
    private fun settle() {
        compose.mainClock.advanceTimeBy(2_000L)
        compose.waitForIdle()
    }

    // The words of every row, in the menu's order; four weeks of vanishing messages (vanishLabel).
    private val rows = listOf("Call", "Encrypted call", "Video call", "Add contact", "Search", "Silence", "Vanish after 4 weeks")

    @Test
    fun everyMoreRowHasItsWordsEightUnderTheButton() {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                // The conversation's top end, as ThreadScreen lays the menu's button.
                Box(Modifier.fillMaxSize().padding(top = 40.dp, end = 16.dp), contentAlignment = Alignment.TopEnd) {
                    CallButtons(
                        choices = CallChoices(phone = {}, encrypted = {}, video = {}),
                        onAddContact = {},
                        onSearch = {},
                        silenced = false,
                        onSilence = {},
                        vanish = 2_419_200,
                        onVanish = {}
                    )
                }
            }
        }
        compose.waitForIdle()
        val more = compose.onNode(hasContentDescription("More") and hasClickAction())
        val button = more.fetchSemanticsNode().boundsInWindow
        more.performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val tops = rows.map { words ->
            val row = compose.onNode(hasText(words) and hasClickAction()).fetchSemanticsNode()
            assertTrue("$words is a row of its own", row.boundsInWindow.height >= dp(48f) - 1f)
            row.boundsInWindow.top
        }
        assertEquals("the rows in the menu's order", tops.sorted(), tops)
        // The menu's top is its first row's: GlassMenu's rows fill their group to its edges (DropdownMenuItemContent), and
        // its Popup covers the whole window from its origin, so both are read in window coordinates.
        assertEquals("8 dp under the button", dp(8f), tops.first() - button.bottom, 1f)
    }

    private fun said(id: Long, body: String, box: MessageBox = MessageBox.RECEIVED) =
        Message(id, 1, "+33612345678", body, 1_791_000_000_000L + id * 60_000, box, read = true, delivered = true, subId = 1)

    private val talk = listOf(
        said(1, "Le code est 482913"),
        said(2, "Regarde https://www.example.com/?utm_source=x&id=3"),
        said(3, "On se voit demain à 14h", MessageBox.SENT)
    )

    // Ported from https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#sendInsets
    // through Frontr's PostPageScreenshotTest: the insets go to the page's window, the Dialog's decor view.
    private fun sendInsets(type: Int, sentInsets: Insets): WindowInsetsCompat {
        val insets = WindowInsetsCompat.Builder().setInsets(type, sentInsets).build()
        return compose.runOnIdle {
            val windowInsets = insets.toWindowInsets()!!
            val view = ShadowDialog.getLatestDialog().window!!.decorView
            val returnedInsets = view.dispatchApplyWindowInsets(windowInsets)
            WindowInsetsCompat.toWindowInsetsCompat(returnedInsets, view)
        }
    }

    // The lowest of the list's rows on screen.
    private fun lowestRow(list: SemanticsNode): Float = list.children.maxOf { it.boundsInRoot.bottom }

    @Test
    @Config(qualifiers = "w914dp-h411dp-420dpi")
    fun thePersonPageEndsAboveThreeButtons() {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                PersonPage(
                    name = "Marie-Christine Delacroix-Beaumont", number = "0612345678", address = "+33612345678",
                    photo = null, contactId = 12, group = false, encrypted = false,
                    messages = talk, stranger = { false },
                    calls = CallChoices(phone = {}, encrypted = null, video = null),
                    onBackground = {}, onEncryption = {}, onName = {}, onClose = {}
                )
            }
        }
        compose.waitForIdle()
        val bar = 48f
        sendInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, dp(bar).roundToInt()))
        settle()
        // To the page's end.
        val page = compose.onNode(hasScrollToIndexAction())
        repeat(3) {
            page.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dp(2_000f)) }
            settle()
        }
        val list = page.fetchSemanticsNode()
        assertEquals("the last row 16 dp above the navigation bar", dp(bar + 16f), list.boundsInRoot.bottom - lowestRow(list), 1f)
    }
}
