package com.yaz.sms.core.security

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.security.advancedprotection.AdvancedProtectionManager
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.BubbleActivity
import com.yaz.sms.data.settings.Settings
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.settings.SettingsScreen
import com.yaz.sms.ui.theme.AppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

// requests.md point 38: Android's Advanced Protection both ways, through Robolectric's ShadowAdvancedProtectionManager as the fake
// manager: its setAdvancedProtectionEnabled is the hidden system API, reached by reflection on the manager the shadow implements.
// https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowAdvancedProtectionManager.java#ShadowAdvancedProtectionManager
// While it is on, Screen security, Check links and media from unknown numbers are held at their safest whatever the stored
// switches say, the stored values untouched and back once it is off, as ReFra keeps the user's preference under AAPM:
// https://github.com/IacobIonut01/ReFra/blob/main/app/core/ui/src/androidMain/kotlin/com/dot/gallery/core/Settings.kt#getSandboxedDecode
// The window and the tiles are read as SettingsBothWaysTest reads them (the bubble's FLAG_SECURE, a tile's state for TalkBack), on the
// tablet so the open section's tiles are in view.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w1280dp-h800dp-320dpi")
class AdvancedProtectionTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val file: File get() = File(compose.activity.applicationContext.filesDir, "settings.json")

    @Before
    fun startKoinOnce() {
        file.delete()
        forgetFileRoots()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        setAdvancedProtectionEnabled(false)
        stopKoin()
        forgetFileRoots()
    }

    // The bubble's composer asks FileProvider for its camera file, whose roots stay in a static cache made from the files folder
    // of the first test that asked; Robolectric gives every test a folder of its own, so the cache is emptied before and after,
    // as PageTopScreenshotTest does:
    // https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    private val store: SettingsStore get() = GlobalContext.get().get()

    private val manager: AdvancedProtectionManager
        get() = compose.activity.applicationContext.getSystemService(AdvancedProtectionManager::class.java)

    private fun setAdvancedProtectionEnabled(enabled: Boolean) {
        ReflectionHelpers.callInstanceMethod<Unit>(
            manager, "setAdvancedProtectionEnabled", ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, enabled)
        )
    }

    // The three switches at their least safe, as a user may have set them.
    private val unsafe: (Settings) -> Settings = { it.copy(screenSecurity = false, checkLinks = false, showStrangerMedia = true) }

    // What the file holds, read by a store of its own (Advanced Protection never read there).
    private fun written(): Settings = SettingsStore(compose.activity.applicationContext).current

    private fun secure(window: Window): Boolean = (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    @Test
    fun `Android's answer read both ways`() {
        val context = compose.activity
        assertNotNull(manager)
        assertFalse(AdvancedProtection.isOn(context))
        setAdvancedProtectionEnabled(true)
        assertTrue(AdvancedProtection.isOn(context))
        setAdvancedProtectionEnabled(false)
        assertFalse(AdvancedProtection.isOn(context))
    }

    @Test
    fun `the three switches held at their safest and back`() {
        store.update(unsafe)
        store.setAdvancedProtection(true)
        assertTrue(store.current.screenSecurity)
        assertTrue(store.current.checkLinks)
        assertFalse(store.current.showStrangerMedia)
        // The stored values stay the user's.
        assertFalse(written().screenSecurity)
        assertFalse(written().checkLinks)
        assertTrue(written().showStrangerMedia)
        // A change made meanwhile goes to the stored values; the ones in effect stay held.
        store.update { it.copy(checkLinks = true) }
        assertTrue(written().checkLinks)
        store.update { it.copy(checkLinks = false) }
        assertTrue(store.current.checkLinks)
        store.setAdvancedProtection(false)
        assertFalse(store.current.screenSecurity)
        assertFalse(store.current.checkLinks)
        assertTrue(store.current.showStrangerMedia)
        // Off, it changes nothing: a user's safe values stay.
        store.update { it.copy(screenSecurity = true, checkLinks = true, showStrangerMedia = false) }
        assertTrue(store.current.screenSecurity)
        assertFalse(store.current.showStrangerMedia)
    }

    // The bubble reads it as it starts: FLAG_SECURE held on while it is on, the user's choice again once it is off.
    @Test
    fun `the bubble reads it as it starts`() {
        store.update(unsafe)
        setAdvancedProtectionEnabled(true)
        val bubble = Robolectric.buildActivity(BubbleActivity::class.java, Intent()).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val window = bubble.get().window
        assertTrue(secure(window))
        assertTrue(store.current.checkLinks)
        assertFalse(store.current.showStrangerMedia)
        setAdvancedProtectionEnabled(false)
        bubble.pause().stop().start().resume()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(secure(window))
        assertFalse(store.current.checkLinks)
        assertTrue(store.current.showStrangerMedia)
        bubble.pause().stop().destroy()
    }

    private fun tap(text: String) {
        compose.onAllNodesWithText(text).onFirst().performClick()
        compose.waitForIdle()
    }

    private fun says(name: String, state: String): Boolean =
        compose.onAllNodes(hasText(name) and hasStateDescription(state)).fetchSemanticsNodes().isNotEmpty()

    private fun settingsPage(open: String) {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) { SettingsScreen(onBack = {}) }
        }
        compose.waitForIdle()
        tap(open)
    }

    // The held tiles say so on their second line, show the value in effect, and a tap changes nothing; once it is off they are
    // the user's switches again.
    @Test
    fun `the held tiles say Advanced Protection and a tap changes nothing`() {
        store.update(unsafe)
        store.setAdvancedProtection(true)
        settingsPage("Messages")
        assertTrue(says("Check links", "Advanced Protection"))
        assertTrue(says("Unknown media", "Advanced Protection"))
        tap("Check links")
        tap("Unknown media")
        assertFalse(written().checkLinks)
        assertTrue(written().showStrangerMedia)
        settingsPage("Appearance")
        assertTrue(says("Screen security", "Advanced Protection"))
        tap("Screen security")
        assertFalse(written().screenSecurity)
        store.setAdvancedProtection(false)
        settingsPage("Messages")
        assertTrue(says("Check links", "Off"))
        tap("Check links")
        assertTrue(written().checkLinks)
        assertTrue(says("Check links", "On"))
    }
}
