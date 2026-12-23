package com.yaz.sms.screenshot

import android.hardware.biometrics.BiometricManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.main.Locked
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager

/**
 * The locked screen as the app draws it: the mark and the round lock, nothing of any message. Koin started with the app's
 * module, as SettingsScreenshotTest.
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/screenshot/SettingsScreenshotTest.kt#SettingsScreenshotTest
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class LockScreenshotTest : ScreenshotBase() {

    @Before
    fun startKoinOnce() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
        GlobalContext.get().get<SettingsStore>().update { it.copy(lock = true) }
        Shadow.extract<ShadowBiometricManager>(compose.activity.getSystemService(BiometricManager::class.java))
            .setCanAuthenticate(true)
    }

    @After
    fun stopKoinAgain() = stopKoin()

    @Test
    fun locked() {
        // Read before composing: the rule's getter idles the looper, not allowed inside a composition.
        val activity = compose.activity
        capture("lock") { activity.Locked {} }
        capture("lock", plain = true) { activity.Locked {} }
        captureEdge("lock") { activity.Locked {} }
    }
}
