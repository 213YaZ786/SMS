package com.yaz.sms.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.LoadingMark
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.icon.AppIcons
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Drafts of an app lock screen, shown before unlock: the glass ground and the app's mark, nothing of any message. Three
 * ways, one picture each, for the user's choice; no app code. The parts are those of Signal's PassphrasePromptActivity:
 * an unlock glyph, a button under it, the system's fingerprint sheet over the screen.
 * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/PassphrasePromptActivity.java#PassphrasePromptActivity
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class LockDraftScreenshotTest : ScreenshotBase() {

    /** The phone by day alone, as the drafts are compared side by side. */
    private fun draft(name: String, body: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
        draw(night = false, plain = false, body = body)
        val path = "src/test/screenshots/lock_draft_${name}_phone_light.png"
        compose.onRoot().captureRoboImage(
            path,
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
                recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
            )
        )
        checkScreen(path)
    }

    @Composable
    private fun Mark(modifier: Modifier) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingMark(size = 160.dp, running = false) }
    }

    /** The mark in the middle, Unlock under the thumb. */
    @Test
    fun buttonLow() = draft("a") {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Mark(Modifier.weight(1f))
            BoldButton(filled = true, onClick = {}) { Text("Unlock") }
            Spacer(Modifier.height(96.dp))
        }
    }

    /** The lock itself, large and round, is the unlock. */
    @Test
    fun roundLock() = draft("b") {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Mark(Modifier.weight(1f))
            BoldButton(filled = true, shape = CircleShape, onClick = {}, modifier = Modifier.size(96.dp)) {
                Icon(AppIcons.Lock, contentDescription = "Unlock", modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(96.dp))
        }
    }

    /** The ground and the mark while Android's fingerprint sheet, drawn here as a plain pane, covers the bottom. */
    @Test
    fun underSheet() = draft("c") {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
            Mark(Modifier.weight(1f))
            ZoneSurface(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.fillMaxWidth().padding(8.dp).height(360.dp)) {}
        }
    }
}
