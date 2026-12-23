package com.yaz.sms.screenshot

import android.os.SystemClock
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
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.core.security.MediaCheck
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.feature.thread.Cluster
import com.yaz.sms.feature.thread.Clusters
import com.yaz.sms.feature.thread.Delivery
import com.yaz.sms.feature.thread.EffectSheet
import com.yaz.sms.feature.thread.MessageBody
import com.yaz.sms.feature.thread.MessageFooter
import com.yaz.sms.feature.thread.BubbleGlass
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * DRAFT for requests.md point 30 (point 12's picture, drawn by the real sheet): the effects picker as iOS's Send with
 * effect and Telegram's MessageSendPreview. Over the conversation the app blurs (EffectSheet's BlurBehind), the typed
 * message lifted as a bubble at the top playing the effect picked, under it the effects as tiles in two groups,
 * Bubble and Screen, then the quiet Send later and the round Send. The sheet is the app's EffectSheet, opened over a
 * thread; "Slam" is tapped as a finger does, so its tile is the chosen one and its effect has played on the bubble.
 * The sheet is a Dialog, so the picture is the window's (captureScreenRoboImage). The bubble's time is the clock's:
 * the clock is held at one instant in UTC for every picture. Emoji may draw as boxes under Robolectric.
 * Pictures: effect_picker_draft (encrypted chat: the other side sees it) and effect_picker_sms_draft (SMS: the line
 * saying only the user sees it, unless the words bring one).
 *
 * Ports:
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/EffectPickerDraftScreenshotTest.kt#EffectPickerDraftScreenshotTest
 * (its thread behind, its Bubble, capture and two pictures, kept)
 * https://github.com/takahirom/roborazzi/blob/main/sample-android/src/test/java/com/github/takahirom/roborazzi/sample/WindowCaptureTest.kt#WindowCaptureTest
 * (captureScreenRoboImage: every window of the screen in one picture, a dialog's included)
 * The clock, from Robolectric: ShadowSystem#currentTimeMillis answers SystemClock's time in the classes it
 * instruments (ConversationToolsKt here, so EffectSheet's System.currentTimeMillis answers FIXED_NOW), and the paused looper's
 * clock is moved by SystemClock.setCurrentTimeMillis.
 * https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowSystem.java#currentTimeMillis
 * https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowPausedSystemClock.java#setCurrentTimeMillis
 * not ported: MessageSendPreview (the test's copy of the sheet: blurred thread, veil, lifted bubble, selector, Send and
 * Send later laid inline; the real EffectSheet draws them now)
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// Only the file that reads the clock is instrumented (its name taken as a package prefix): the whole app package made
// ASM give up on ThreadScreenKt, too large to instrument ("Too many operations").
@Config(application = android.app.Application::class, sdk = [36], instrumentedPackages = ["com.yaz.sms.feature.thread.ConversationToolsKt"])
class EffectPickerDraftScreenshotTest {

    // Outer to the compose rule (order 0 runs first), so the clock and the zone are set before the activity starts.
    @get:Rule(order = 0)
    val fixedClock = object : ExternalResource() {
        private var zone: TimeZone? = null

        override fun before() {
            zone = TimeZone.getDefault()
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            SystemClock.setCurrentTimeMillis(FIXED_NOW)
        }

        override fun after() {
            TimeZone.setDefault(zone)
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    private var pictures = 0

    // A phone by day and by night and a tablet; a key per picture, so the sheet of one never opens the next. [pick]
    // taps what the picture shows chosen, then frames pass for the sheet and the effect to settle.
    private fun capture(name: String, pick: () -> Unit, body: @Composable () -> Unit) {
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
            pick()
            repeat(30) { compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
            val path = "src/test/screenshots/${name}_${device}_${if (night) "dark" else "light"}.png"
            captureScreenRoboImage(path, roborazziOptions = options)
            checkScreen(path)
        }
    }

    // The thread behind: a few messages, which the sheet's BlurBehind blurs.
    private val behind = listOf(
        "Tu es là ?" to false, "Oui, j'arrive dans dix minutes" to true, "Ok pour demain" to false,
        "À tout de suite" to true, "On se voit à 14h devant la gare" to false, "Parfait" to true, "Merci" to false
    )

    @Composable
    private fun Bubble(words: String, mine: Boolean, delivery: Delivery?) {
        BubbleGlass(shape = Clusters.corners(Cluster.SINGLE, mine), mine = mine, modifier = Modifier) {
            MessageBody(
                words = AnnotatedString(words), plain = words, blurred = false, poll = null,
                visual = emptyList(), kinds = emptyList<MediaCheck.Kind?>(), held = true,
                footer = { mismatched, onMedia -> MessageFooter("10:42", delivery, false, onMedia = onMedia, mismatched = mismatched) },
                onMore = null, interactive = false, mine = mine
            )
        }
    }

    // The conversation, and over it the app's EffectSheet for the words typed ([carried]: the encrypted chat).
    @Composable
    private fun Sheet(carried: Boolean) {
        Column(Modifier.fillMaxSize().padding(top = 56.dp, start = 12.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            behind.forEach { (words, mine) ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.fillMaxWidth(0.82f), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        Bubble(words, mine, if (mine) Delivery.Read else null)
                    }
                }
            }
        }
        EffectSheet(
            carried = carried,
            words = "Bonne fête ! On se voit demain à 14h",
            canSend = true,
            onLater = {},
            onSend = {},
            onDismiss = {}
        )
    }

    // A finger on the "Slam" tile: setEffectId chooses it and plays it on the bubble.
    private fun pickSlam() {
        compose.onNodeWithText("Slam", useUnmergedTree = true).performClick()
    }

    @Test
    fun chat() = capture("effect_picker_draft", pick = ::pickSlam) { Sheet(carried = true) }

    @Test
    fun sms() = capture("effect_picker_sms_draft", pick = ::pickSlam) { Sheet(carried = false) }

    private companion object {
        // The one instant every picture of this test draws at: 2026-11-08T12:00:00Z.
        const val FIXED_NOW = 1_794_139_200_000L
    }
}
