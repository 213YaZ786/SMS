package com.yaz.sms.screenshot

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.core.security.MediaCheck
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.feature.thread.BubbleGlass
import com.yaz.sms.feature.thread.Cluster
import com.yaz.sms.feature.thread.Clusters
import com.yaz.sms.feature.thread.Delivery
import com.yaz.sms.feature.thread.MessageAction
import com.yaz.sms.feature.thread.MessageBody
import com.yaz.sms.feature.thread.MessageFooter
import com.yaz.sms.feature.thread.MessageMenu
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.icon.AppIcons
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * DRAFT for requests.md point 30: a message held, as Frontr's long press the user validated (2026-12-02). Over the
 * conversation the app blurs (BlurBehind), the bubble lifts and travels to the middle of the screen with its menu: the
 * reactions bar over it (the six most used, the user's own tinted, "+" to Android's emoji picker), the actions under
 * it as GlassMenu's groups, every row's icon and label one centred group, Delete alone in a last group, in red. The
 * block is centred both ways in the room the system bars leave. Drawn by the real parts: the thread's bubble
 * (MessageBody and MessageFooter in BubbleGlass in the thread, in a ZoneSurface at Level2 for the held copy, as ThreadScreen
 * draws them) and MessageMenu itself, with
 * ThreadScreen's reactions, chosen, actions and onMoreReactions (it hands them to the panes kit's HoldMenu). The menu
 * is a Dialog, so the picture is the window's (captureScreenRoboImage).
 * Pictures: message_menu_align_draft (a sent message), message_menu_align_received_draft (a received one),
 * message_menu_align_bottom_draft (the last message, near the bottom), message_menu_align_font200_draft (the 200 % font).
 *
 * Ports:
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/MessageMenuAlignDraftScreenshotTest.kt#MessageMenuAlignDraftScreenshotTest
 * (its thread, BubbleOf, actions, reactions and four pictures, kept)
 * https://github.com/takahirom/roborazzi/blob/main/sample-android/src/test/java/com/github/takahirom/roborazzi/sample/WindowCaptureTest.kt#WindowCaptureTest
 * (captureScreenRoboImage: every window of the screen in one picture, a dialog's included)
 * not ported: ReactionsBar (the test's copy of the bar: HoldMenu draws the real one), Held (the copy of the old
 * overlay laid inline: blurred list, veil, MenuPlacement, Palette), MenuPlacement and Palette (the old look)
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class MessageMenuAlignDraftScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    private var pictures = 0

    // A phone by day and by night and a tablet, at [fontScale] (set before the content and put back after, as
    // Roborazzi's captureRoboImage does with its fontScale); a key per picture, so the menu of one never opens the next.
    // Frames pass for the lift, the travel, the blur and the groups to settle.
    private fun capture(name: String, fontScale: Float = 1f, body: @Composable () -> Unit) {
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            listOf(Triple("phone", "w411dp-h914dp-420dpi", false), Triple("phone", "w411dp-h914dp-420dpi", true), Triple("tablet", "w1280dp-h800dp-320dpi", false)).forEach { (device, qualifiers, night) ->
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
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
                repeat(30) { compose.mainClock.advanceTimeByFrame() }
                compose.waitForIdle()
                val path = "src/test/screenshots/${name}_${device}_${if (night) "dark" else "light"}.png"
                captureScreenRoboImage(path, roborazziOptions = options)
                checkScreen(path)
            }
        } finally {
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    // The thread: who wrote it, its words, its status.
    private class Line(val words: String, val mine: Boolean, val delivery: Delivery?)

    private val thread = listOf(
        Line("Tu es là ?", false, null),
        Line("Oui, j'arrive dans dix minutes", true, Delivery.Read),
        Line("Ok pour demain", false, null),
        Line("Ok pour demain", true, Delivery.Delivered),
        Line("On se voit à 14h devant la gare, ne sois pas en retard cette fois ci", false, null),
        Line("Parfait, à tout à l'heure", true, Delivery.Sent),
        Line("Ok", false, null),
        Line("Merci", true, Delivery.Sent)
    )

    // ThreadScreen's two bubbles: the thread's BubbleGlass, and the copy [lifted] over the blurred screen, a ZoneSurface at
    // Material's menu elevation (Level2).
    // https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/feature/thread/ThreadScreen.kt#BubbleGlass
    @Composable
    private fun BubbleOf(line: Line, modifier: Modifier = Modifier, lifted: Boolean = false) {
        val shape = Clusters.corners(Cluster.SINGLE, line.mine)
        val body: @Composable () -> Unit = {
            MessageBody(
                words = AnnotatedString(line.words), plain = line.words, blurred = false, poll = null,
                visual = emptyList(), kinds = emptyList<MediaCheck.Kind?>(), held = true,
                footer = { mismatched, onMedia -> MessageFooter("10:42", line.delivery, false, onMedia = onMedia, mismatched = mismatched) },
                onMore = null, interactive = false, mine = line.mine
            )
        }
        if (lifted) ZoneSurface(shape = shape, accent = line.mine, shadowElevation = com.yaz.sms.ui.glass.ElevationTokens.Level2, modifier = modifier) {
            // As ThreadScreen provides it for the lifted copy.
            val glassLook = com.yaz.sms.ui.glass.LocalGlass.current!!
            androidx.compose.runtime.CompositionLocalProvider(
                com.yaz.sms.feature.thread.LocalBubbleGround provides if (line.mine) com.yaz.sms.ui.component.washedGround(glassLook.ground, glassLook.accentTint) else null,
                content = body
            )
        }
        else BubbleGlass(shape = shape, mine = line.mine, modifier = modifier, content = body)
    }

    // ThreadScreen's list for an SMS: Send again only on the user's own sent message; Delete the one in red.
    private fun actions(mine: Boolean) = listOfNotNull(
        MessageAction(AppIcons.Reply, "Reply") {},
        MessageAction(AppIcons.Copy, "Copy") {},
        MessageAction(AppIcons.SelectAll, "Select") {},
        MessageAction(AppIcons.Forward, "Forward") {},
        MessageAction(AppIcons.Translate, "Translate") {},
        if (mine) MessageAction(AppIcons.Send, "Send again") {} else null,
        MessageAction(AppIcons.Star, "Star") {},
        MessageAction(AppIcons.Info, "Details") {},
        MessageAction(AppIcons.Delete, "Delete", danger = true) {}
    )

    private val reactions = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

    /**
     * The thread, and the menu of the message at [held] once its bounds in the window are known (the bubble's own
     * place, as ThreadScreen's long press gives them); the original is hidden while it is lifted, as HoldMenu asks.
     * [bottom] shows the whole thread and holds its last message.
     */
    @Composable
    private fun Held(held: Int, bottom: Boolean) {
        var bounds by remember { mutableStateOf<Rect?>(null) }
        val shown = if (bottom) thread else thread.take(6)
        val index = if (bottom) shown.lastIndex else held
        Column(
            Modifier.fillMaxSize().padding(top = 56.dp, start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = if (bottom) Arrangement.spacedBy(6.dp, Alignment.Bottom) else Arrangement.spacedBy(6.dp)
        ) {
            shown.forEachIndexed { i, line ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (line.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.fillMaxWidth(0.82f), contentAlignment = if (line.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        BubbleOf(
                            line,
                            Modifier
                                .onGloballyPositioned { if (i == index) bounds = it.boundsInWindow() }
                                .graphicsLayer { alpha = if (i == index && bounds != null) 0f else 1f }
                        )
                    }
                }
            }
        }
        bounds?.let { b ->
            val line = shown[index]
            MessageMenu(
                bounds = b,
                reactions = reactions,
                chosen = listOf("👍"),
                actions = actions(line.mine),
                onReact = {},
                onDismiss = {},
                onMoreReactions = {}
            ) { BubbleOf(line, lifted = true) }
        }
    }

    @Test
    fun sent() = capture("message_menu_align_draft") { Held(held = 3, bottom = false) }

    @Test
    fun received() = capture("message_menu_align_received_draft") { Held(held = 2, bottom = false) }

    @Test
    fun bottom() = capture("message_menu_align_bottom_draft") { Held(held = 0, bottom = true) }

    @Test
    fun font200() = capture("message_menu_align_font200_draft", fontScale = 2f) { Held(held = 3, bottom = false) }
}
