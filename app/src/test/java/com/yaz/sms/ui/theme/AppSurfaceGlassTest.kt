package com.yaz.sms.ui.theme

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import com.yaz.sms.ui.glass.GlassLook
import com.yaz.sms.ui.glass.LocalGlass
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config

/**
 * Point 88: with glass on, the app's own surface gives its screens Dialer's clear cards (liquid zones), not flat ones.
 * The value is read inside the themed content and asserted outside, as androidx's MaterialThemeTest does.
 * https://github.com/androidx/androidx/blob/androidx-main/wear/compose/compose-material/src/androidTest/kotlin/androidx/wear/compose/material/MaterialThemeTest.kt#sets_default_textstyle
 * Koin is started as AttachTilesVeilTest starts it.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/AttachTilesVeilTest.kt#startStoresAndKoin
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class AppSurfaceGlassTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun startStoresAndKoin() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
    }

    @Test
    fun theAppSurfaceGivesClearCards() {
        var look: GlassLook? = null
        compose.activity.setContent {
            with(compose.activity) { AppSurface { look = LocalGlass.current } }
        }
        compose.waitForIdle()
        assertTrue("glass is on and its zones are liquid", look?.liquidZones == true)
    }
}
