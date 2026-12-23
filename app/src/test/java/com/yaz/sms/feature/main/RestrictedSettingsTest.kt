package com.yaz.sms.feature.main

// Point 73, restricted settings: the guard for our own package (isPackageEcmGuarded) read through ShadowPackageManager's install source, and
// the two-step tap (back from the ask without the access: the words, then App info, then the ask again). Ported from Launcher's
// https://raw.githubusercontent.com/213YaZ786/Launcher/main/app/src/test/java/com/yaz/launcher/feature/setup/RestrictedSettingsTest.kt
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class RestrictedSettingsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val words = "Allow restricted settings in App info"

    private fun installer(preinstalled: Boolean) {
        val info = PackageInfo().apply {
            packageName = "com.example.store"
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.example.store"
                flags = if (preinstalled) ApplicationInfo.FLAG_SYSTEM else 0
            }
        }
        val pm = shadowOf(compose.activity.packageManager)
        pm.installPackage(info)
        pm.setInstallSourceInfo(compose.activity.packageName, null, "com.example.store")
    }

    private var opened = 0

    // A tile as the card and the guide make it: a tap, the words in its place when the helper says so.
    private fun showTile(missing: Boolean = true) {
        compose.activity.setContent {
            val tap = rememberRestrictedTap(missing, { missing }) { opened++ }
            Text(if (tap.notice) words else "Not allowed", Modifier.clickable { tap.onTap() })
        }
    }

    private fun backFromThePage() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    @Test
    fun anAppFromANonPreinstalledInstallerIsGuarded() {
        installer(preinstalled = false)
        assertTrue(RestrictedSettings.isPackageEcmGuarded(compose.activity))
    }

    @Test
    fun anAppFromAPreinstalledInstallerIsNot() {
        installer(preinstalled = true)
        assertFalse(RestrictedSettings.isPackageEcmGuarded(compose.activity))
    }

    @Test
    fun backWithoutTheAccessGuardedSaysItAndTheTwoTapsFollow() {
        installer(preinstalled = false)
        showTile()
        compose.onNodeWithText("Not allowed").performClick()
        assertEquals(1, opened)
        backFromThePage()
        compose.onNodeWithText(words).assertExists()
        // The next tap opens App info, not the access page.
        compose.onNodeWithText(words).performClick()
        assertEquals(1, opened)
        val appInfo = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appInfo.action)
        assertEquals("package:" + compose.activity.packageName, appInfo.dataString)
        // The one after goes to the access page again.
        compose.onNodeWithText("Not allowed").performClick()
        assertEquals(2, opened)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test
    fun notGuardedThereAreNoWordsAndTheAccessPageIsDirect() {
        installer(preinstalled = true)
        showTile()
        compose.onNodeWithText("Not allowed").performClick()
        backFromThePage()
        compose.onNodeWithText("Not allowed").assertExists()
        compose.onNodeWithText("Not allowed").performClick()
        assertEquals(2, opened)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test
    fun backWithTheAccessGrantedSaysNothing() {
        installer(preinstalled = false)
        var missing = true
        compose.activity.setContent {
            val tap = rememberRestrictedTap(missing, { missing }) { opened++ }
            Text(if (tap.notice) words else "Not allowed", Modifier.clickable { tap.onTap() })
        }
        compose.onNodeWithText("Not allowed").performClick()
        missing = false
        backFromThePage()
        compose.onNodeWithText("Not allowed").assertExists()
    }
}
