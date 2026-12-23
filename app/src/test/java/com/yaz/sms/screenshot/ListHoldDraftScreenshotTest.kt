package com.yaz.sms.screenshot

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.core.sms.SwipeAction
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.feature.conversations.ConversationLine
import com.yaz.sms.feature.conversations.LINE_WIDTH
import com.yaz.sms.feature.conversations.RoomListContextMenu
import com.yaz.sms.feature.conversations.RoomListState
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * DRAFT for requests.md point 30: a conversation card held, as a finger does it. A real long press on the card
 * (ConversationLine's onHold, the card's bounds in its window) opens the list's real menu, ConversationsScreen.kt's
 * RoomListContextMenu over the panes kit's HoldMenu: the app blurs its own screen (BlurBehind), the card lifts and
 * travels to the middle of the screen, its actions under it as GlassMenu's groups, the dangerous ones last in red. The
 * menu is a Dialog, so the picture is the window's (captureScreenRoboImage): the blur and the dialog's window show.
 * Pictures: list_hold_draft (a card high in the list, unread: Mark read) and list_hold_bottom_draft (the last card of a
 * list packed to the bottom, an Arabic name, read: Mark unread).
 *
 * Ports:
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListHoldDraftScreenshotTest.kt#ListHoldDraftScreenshotTest
 * (its people, its Card, its capture and its two pictures, kept)
 * https://github.com/takahirom/roborazzi/blob/main/sample-android/src/test/java/com/github/takahirom/roborazzi/sample/WindowCaptureTest.kt#WindowCaptureTest
 * (captureScreenRoboImage: every window of the screen in one picture, a dialog's included)
 * not ported: RoomListModalBottomSheetContent (the test's copy of the old round tiles: the real RoomListContextMenu draws
 * the menu), Held (the copy of HoldMenu's layers laid inline: blurred list, veil, lifted card, pane), actions (the rows
 * now come from the real menu itself)
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class ListHoldDraftScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    private var pictures = 0

    // The screen drawn on a phone by day and by night and on a tablet; [hold] presses the card the picture shows lifted,
    // then frames pass for the lift, the travel, the blur and the groups to settle. The activity keeps the state of the
    // screen drawn before: a key per picture gives each its own, so the menu of one never opens the next.
    private fun capture(name: String, hold: () -> Unit, body: @Composable () -> Unit) {
        listOf(Triple("phone", "w411dp-h914dp-420dpi", false), Triple("phone", "w411dp-h914dp-420dpi", true), Triple("tablet", "w1280dp-h800dp-320dpi", false)).forEach { (device, qualifiers, night) ->
            RuntimeEnvironment.setQualifiers(qualifiers)
            val picture = pictures++
            compose.activity.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    AppTheme(darkTheme = night, dynamicColor = false) {
                        val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                        CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                            key(picture) {
                                Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) { body() }
                            }
                        }
                    }
                }
            }
            compose.waitForIdle()
            hold()
            repeat(30) { compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
            val path = "src/test/screenshots/${name}_${device}_${if (night) "dark" else "light"}.png"
            captureScreenRoboImage(path, roborazziOptions = options)
            checkScreen(path)
        }
    }

    private fun talk(id: Long, snippet: String, address: String, unread: Int = 0, fromMe: Boolean = false) =
        Conversation(id, address, snippet, 1_600_000_000_000L + id * 86_400_000L, unread, fromMe, failed = false)

    // Names of several countries, one long, one Arabic; the held card (a two line message) is marked in each list.
    private val people: List<Pair<Conversation, String>> = listOf(
        talk(1, "See you at eight", "+212661234567") to "Ahmed Benali",
        talk(2, "The documents are ready, I left them at the reception desk, please come and take them before noon", "+33612345678", unread = 3) to "Joëlle Martin",
        talk(3, "Thanks a lot", "+7916123456", unread = 1) to "Valentina Ivanova",
        talk(4, "On my way", "+81901234567", fromMe = true) to "Akira Tanaka",
        talk(5, "Call me back when you can, it is about the contract and the signature, I need it today", "+2348031234567", unread = 12) to "Marie-Christine Delacroix-Beaumont and her whole family",
        talk(6, "Dinner is booked for seven, bring the children and the cake", "+966501234567") to "فاطمة الزهراء",
        talk(7, "Meeting moved to Friday", "+34612345678") to "Sofía García",
        talk(8, "Your code is 482913", "+353851234567", unread = 1) to "Liam O'Connor",
        talk(9, "Happy birthday, many returns of the day", "+4915123456789") to "Jürgen Weber",
        talk(10, "I will send the pictures tonight", "+5511912345678") to "Camila Souza",
        talk(11, "Ok", "+919876543210") to "Priya Nair"
    )

    // As ConversationsScreen's lineOf: a row as tall as its card, the card filling it; [onHold] is the card's long press
    // (null for the lifted copy, which holds nothing again), [hidden] keeps the original's place while it is lifted.
    @Composable
    private fun Card(
        c: Conversation,
        name: String,
        onHold: ((Rect) -> Unit)?,
        hidden: Boolean,
        modifier: Modifier = Modifier,
        lifted: Boolean = false
    ) {
        if (lifted) {
            ConversationLine(
                c, name = name, holdMedia = false, photo = null, look = null, pinned = false,
                onOpen = {}, onPeek = {}, encrypted = false,
                left = SwipeAction.NONE, right = SwipeAction.NONE, archived = false,
                note = null, onSwipe = {}, onHold = null, hidden = false,
                modifier = Modifier.fillMaxSize()
            )
            return
        }
        Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ConversationLine(
                c, name = name, holdMedia = false, photo = null, look = null, pinned = false,
                onOpen = {}, onPeek = {}, encrypted = false,
                left = SwipeAction.NONE, right = SwipeAction.NONE, archived = false,
                note = null, onSwipe = {}, onHold = onHold, hidden = hidden,
                modifier = Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth().fillMaxHeight()
            )
        }
    }

    /**
     * The list, and the list's own menu for the card held, as ConversationsScreen composes them (holding, lineOf,
     * RoomListContextMenu). [bottom] packs the list to the bottom of the window.
     */
    @Composable
    private fun HeldList(shown: List<Pair<Conversation, String>>, bottom: Boolean) {
        var holding by remember { mutableStateOf<Pair<Conversation, Rect>?>(null) }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = LINE_WIDTH).fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = com.yaz.sms.ui.component.PageGutter, vertical = 8.dp),
                verticalArrangement = if (bottom) Arrangement.Bottom else Arrangement.Top
            ) {
                shown.forEach { (c, name) ->
                    Card(
                        c, name,
                        onHold = { at -> holding = c to at },
                        hidden = holding?.first?.threadId == c.threadId,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                if (bottom) Spacer(Modifier.height(24.dp))
            }
        }
        holding?.let { (c, at) ->
            val name = shown.first { it.first.threadId == c.threadId }.second
            RoomListContextMenu(
                contextMenu = RoomListState.ContextMenu.Shown(
                    roomName = name, hasNewContent = c.unread > 0, isFavorite = false, isArchived = false, isSpam = false
                ),
                canReportRoom = true,
                bounds = at,
                onRoomMarkReadClick = {}, onRoomMarkUnreadClick = {}, onFavoriteChange = {}, onArchiveChange = {},
                onRoomSelectClick = {}, onLeaveRoomClick = {}, onReportRoomClick = {}, onNotSpamClick = {},
                onDismissRequest = { holding = null }
            ) { Card(c, name, onHold = null, hidden = false, lifted = true) }
        }
    }

    // Compose's own longClick on the card's name: the card's combinedClickable takes it and calls onHold.
    private fun holdCard(name: String) {
        compose.onNodeWithText(name, useUnmergedTree = true).performTouchInput { longClick() }
    }

    @Test
    fun middle() = capture("list_hold_draft", hold = { holdCard("Joëlle Martin") }) { HeldList(people.take(7), bottom = false) }

    @Test
    fun bottom() = capture("list_hold_bottom_draft", hold = { holdCard("فاطمة الزهراء") }) {
        HeldList(people.subList(6, 11) + people[5], bottom = true)
    }
}
