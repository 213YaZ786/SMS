package com.yaz.sms.screenshot

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.feature.thread.CallChoices
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.feature.thread.GroupMember
import com.yaz.sms.feature.thread.GroupTools
import com.yaz.sms.feature.thread.PersonPage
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
 * DRAFT for requests.md point 30: a group's member held, as a finger does it. A real long press on the member's line
 * (GroupSection.kt's MemberLine on the real PersonPage of a group over the encrypted chat) opens the panes kit's
 * HoldMenu instead of asking at once: the app blurs its own screen (BlurBehind), the line lifts and travels to the
 * middle of the screen, Copy number in a first group, Remove alone in a last group in red. The menu is a Dialog, so
 * the picture is the window's (captureScreenRoboImage).
 * Picture: member_hold_draft (Ahmed held).
 *
 * Ports:
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListHoldDraftScreenshotTest.kt#ListHoldDraftScreenshotTest
 * (its capture: a phone by day and by night and a tablet, a key per picture, the item held, frames for the lift, the
 * travel, the blur and the groups to settle, the window's picture)
 * not ported: talk, people, Card, actions, RoomListModalBottomSheetContent and Held (the list's own copies; the real
 * PersonPage, MemberLine and HoldMenu draw the page and the menu here)
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class MemberHoldDraftScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    private var pictures = 0

    // The screen drawn on a phone by day and by night and on a tablet; [hold] presses the line the picture shows lifted,
    // then frames pass for the lift, the travel, the blur and the groups to settle. A key per picture gives each its own
    // state, so the menu of one never opens the next.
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

    // PersonPageScreenshotTest's group over the encrypted chat: three members, each line removable.
    private val tools = GroupTools(
        members = listOf(
            GroupMember("+33612345678", "Marie-Christine Delacroix-Beaumont"),
            GroupMember("+33699887766", "Ahmed"),
            GroupMember("+33611223344", "Joëlle Martin")
        ),
        chat = true, left = false, picture = null, mentionsOn = true,
        onMentions = {}, onPicture = {}, onRemove = {}, onLeave = {}
    )

    // Compose's own longClick on the member's name: the line's combinedClickable takes it and opens the menu.
    private fun holdMember(name: String) {
        compose.onNodeWithText(name, useUnmergedTree = true).performTouchInput { longClick() }
    }

    @Test
    fun member() = capture("member_hold_draft", hold = { holdMember("Ahmed") }) {
        PersonPage(
            name = "Marie-Christine, Ahmed, Joëlle", number = null, address = "+33612345678",
            photo = null, contactId = null, group = true, encrypted = true,
            messages = emptyList(), stranger = { false },
            calls = CallChoices(phone = null, encrypted = null, video = null),
            onBackground = {}, onEncryption = {}, onName = {},
            groupTools = tools, onClose = {}
        )
    }
}
