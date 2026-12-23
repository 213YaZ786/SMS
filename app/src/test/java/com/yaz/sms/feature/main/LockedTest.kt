package com.yaz.sms.feature.main

// The app lock's behaviour (core/security/AppLock, feature/main/Locked), on the real composable with a real activity's
// lifecycle. Koin started as SettingsBothWaysTest starts it; the phone's screen lock is Robolectric's ShadowBiometricManager,
// the time away ShadowSystemClock's. Android's prompt is not shown by Robolectric, so an unlock is set on AppLock's state.
// https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/feature/settings/SettingsBothWaysTest.kt#SettingsBothWaysTest
import android.app.Application
import android.hardware.biometrics.BiometricManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.security.AppLock
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.di.appModule
import java.io.File
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager
import org.robolectric.shadows.ShadowSystemClock

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class LockedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val store: SettingsStore get() = GlobalContext.get().get()

    @Before
    fun startKoinOnce() {
        File(compose.activity.applicationContext.filesDir, "settings.json").delete()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
        unlocked(false)
        screenLock(true)
    }

    @After
    fun stopKoinAgain() = stopKoin()

    private fun screenLock(there: Boolean) =
        Shadow.extract<ShadowBiometricManager>(compose.activity.getSystemService(BiometricManager::class.java))
            .setCanAuthenticate(there)

    @Suppress("UNCHECKED_CAST")
    private fun unlocked(open: Boolean) {
        val field = AppLock::class.java.getDeclaredField("_open").apply { isAccessible = true }
        (field.get(AppLock) as MutableStateFlow<Boolean>).value = open
    }

    private fun page() {
        compose.activity.setContent { compose.activity.Locked { Text("A message") } }
        compose.waitForIdle()
    }

    private fun assertShown(shown: Boolean) {
        compose.waitForIdle()
        assertEquals(if (shown) 1 else 0, compose.onAllNodesWithText("A message").fetchSemanticsNodes().size)
        assertEquals(if (shown) 0 else 1, compose.onAllNodesWithContentDescription("Unlock").fetchSemanticsNodes().size)
    }

    private fun awayFor(seconds: Long) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    @Test
    fun offShowsContentAndOnHidesIt() {
        page()
        assertShown(true)
        store.update { it.copy(lock = true) }
        assertShown(false)
        store.update { it.copy(lock = false) }
        assertShown(true)
    }

    @Test
    fun openWithinTheDelayThenLockedAfterIt() {
        store.update { it.copy(lock = true) }
        page()
        unlocked(true)
        assertShown(true)
        awayFor(30)
        assertShown(true)
        awayFor(61)
        assertShown(false)
    }

    @Test
    fun noScreenLockNeverShutsOut() {
        screenLock(false)
        store.update { it.copy(lock = true) }
        page()
        assertShown(true)
    }
}
