package com.yaz.sms.screenshot

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.main.WelcomeContent
import com.yaz.sms.feature.main.rememberSetupTiles
import com.yaz.sms.navigation.Readable
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The guide as drawn on a phone and a tablet, by day and by night, with "Glass effects" off, right to left, at 200 % text and
 * on a 360 dp phone (requests.md point 35: each tile's line as Frontr's). Its tiles are the app's own (rememberSetupTiles, read
 * from the system and the stores as the guide reads them), drawn by WelcomeContent in SmsApp's Readable column; Frontr's
 * WelcomeContent is split from its WelcomeScreen so that a picture can be taken of it:
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/welcome/WelcomeScreen.kt#WelcomeContent
 * Koin started with the app's module as in SettingsScreenshotTest. Robolectric's phone holds no SMS role to ask for and allows
 * notifications, so the tiles show a first run with both settled and installs not yet allowed.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class GuideScreenshotTest : ScreenshotBase() {

    @Before
    fun startKoinOnce() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() = stopKoin()

    @Test
    fun guide() {
        capture("guide") { Guide() }
        capture("guide", plain = true) { Guide() }
        capture("guide", rtl = true) { Guide() }
        captureEdge("guide") { Guide() }
    }

    @androidx.compose.runtime.Composable
    private fun Guide() = Readable { WelcomeContent(rememberSetupTiles(), reopened = false, onStart = {}) }
}
