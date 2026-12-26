package com.yaz.sms.feature.settings

// Settings' changed tiles turned one way, then the other, on the real Settings page, and their effect read where the user meets it
// (requests.md point 35; "every setting tested both ways"): each change goes through the page or the app's SettingsStore. Tiles found
// by their text and tapped as Frontr's SettingsScreenshotTest opens a section
// (https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt), a tile's value
// read as its state for TalkBack (Compose's testing finders, https://developer.android.com/develop/ui/compose/testing#finders). Koin
// started with the app's module as in Koin's Android test documentation (https://insert-koin.io/docs/reference/koin-test/testing).
// The once-only step of the store read as SecureDefaultsTest reads it, from a file written by hand.
import android.app.Application
import android.content.Intent
import android.os.Looper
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
import com.yaz.sms.core.security.applyScreenSecurity
import com.yaz.sms.core.update.StoreLink
import com.yaz.sms.data.settings.Settings
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.settings.ThemeMode
import com.yaz.sms.di.appModule
import com.yaz.sms.ui.theme.AppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The tablet: the open section's tiles sit beside the list, all in view, so a tap lands on its tile.
@Config(application = Application::class, sdk = [36], qualifiers = "w1280dp-h800dp-320dpi")
class SettingsBothWaysTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val file: File get() = File(compose.activity.applicationContext.filesDir, "settings.json")

    @Before
    fun startKoinOnce() {
        file.delete()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
        forgetFileRoots()
    }

    // SendLaterPlaceTest's forgetFileRoots: the bubble's composer leaves this test's folder in FileProvider's static map.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/feature/thread/SendLaterPlaceTest.kt#forgetFileRoots
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    private val store: SettingsStore get() = GlobalContext.get().get()

    private fun tap(text: String) {
        compose.onAllNodesWithText(text).onFirst().performClick()
        compose.waitForIdle()
    }

    private fun shows(text: String): Boolean = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    // A tile's value is its state for TalkBack (the kit's TileFace): the tile named [name] says [state].
    private fun says(name: String, state: String): Boolean =
        compose.onAllNodes(hasText(name) and hasStateDescription(state)).fetchSemanticsNodes().isNotEmpty()

    // The real page, with the section [open] chosen.
    private fun settingsPage(open: String) {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) { SettingsScreen(onBack = {}) }
        }
        compose.waitForIdle()
        tap(open)
    }

    private fun change(transform: (Settings) -> Settings) {
        store.update(transform)
        compose.waitForIdle()
    }

    private fun secure(window: Window): Boolean = (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    // The one switch toggles both ways from its tile, on by default, and its tile says so.
    @Test
    fun screenSecurityTileBothWays() {
        settingsPage("Appearance")
        assertTrue(store.current.screenSecurity)
        assertTrue(says("Screen security", "On"))
        tap("Screen security")
        assertFalse(store.current.screenSecurity)
        assertTrue(says("Screen security", "Off"))
        tap("Screen security")
        assertTrue(store.current.screenSecurity)
        assertTrue(says("Screen security", "On"))
        // The two switches it replaced are gone.
        assertFalse(shows("Hide in recents"))
        assertFalse(shows("Block screenshots"))
    }

    // Point 74: off by default, the tile turns it on and off.
    @Test
    fun leftHandedTileBothWays() {
        settingsPage("Appearance")
        assertEquals(com.yaz.sms.ui.component.OneHandedMode.END, store.current.oneHandedMode)
        assertTrue(says("Left-handed", "Off"))
        tap("Left-handed")
        assertEquals(com.yaz.sms.ui.component.OneHandedMode.START, store.current.oneHandedMode)
        assertTrue(says("Left-handed", "On"))
        tap("Left-handed")
        assertEquals(com.yaz.sms.ui.component.OneHandedMode.END, store.current.oneHandedMode)
    }

    // Unknown senders off by default, both ways from its tile; Old codes on Never; Voice to text hidden without Language.
    @Test
    fun unknownSendersOldCodesAndVoiceTiles() {
        settingsPage("Messages")
        assertFalse(store.current.filterUnknown)
        assertTrue(says("Filter unknown senders", "Off"))
        tap("Filter unknown senders")
        assertTrue(store.current.filterUnknown)
        tap("Filter unknown senders")
        assertFalse(store.current.filterUnknown)
        assertEquals(com.yaz.sms.core.sms.OtpAutoDeletePolicy.NEVER, store.current.otpAutoDeletePolicy)
        assertTrue(shows("Delete old codes"))
        assertFalse(shows("Voice to text"))
    }

    // Signal's applyScreenSecurity on a window: FLAG_SECURE on, then off.
    @Test
    fun screenSecurityOnTheWindowBothWays() {
        val window = compose.activity.window
        applyScreenSecurity(compose.activity, true)
        assertTrue(secure(window))
        applyScreenSecurity(compose.activity, false)
        assertFalse(secure(window))
        applyScreenSecurity(null, true)
        assertFalse(secure(window))
    }

    // The bubble's window follows the one key, both ways, as MainActivity's does.
    @Test
    fun screenSecurityReachesTheBubble() {
        val bubble = Robolectric.buildActivity(BubbleActivity::class.java, Intent()).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val window = bubble.get().window
        assertTrue(secure(window))
        store.update { it.copy(screenSecurity = false) }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(secure(window))
        store.update { it.copy(screenSecurity = true) }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(secure(window))
        bubble.pause().stop().destroy()
    }

    // The once-only step: a file of the version before takes Screen security on when either old switch was on, off when both were.
    @Test
    fun screenSecurityFromTheTwoOldSwitches() {
        val context = compose.activity.applicationContext
        fun read(hide: Boolean, block: Boolean): Settings {
            file.writeText("""{"hideInRecents": $hide, "blockScreenshots": $block, "defaultsVersion": 1}""")
            return SettingsStore(context).current
        }
        assertTrue(read(hide = true, block = false).screenSecurity)
        assertTrue(read(hide = false, block = true).screenSecurity)
        assertTrue(read(hide = true, block = true).screenSecurity)
        val bothOff = read(hide = false, block = false)
        assertFalse(bothOff.screenSecurity)
        assertEquals(SettingsStore.CURRENT_VERSION, bothOff.defaultsVersion)
        // Run once: the file now at the current version keeps the user's later choice, and the old keys are gone from it.
        assertFalse(SettingsStore(context).current.screenSecurity)
        SettingsStore(context).update { it.copy(screenSecurity = true) }
        assertTrue(SettingsStore(context).current.screenSecurity)
        assertFalse(file.readText().contains("hideInRecents"))
        assertFalse(file.readText().contains("blockScreenshots"))
        // A file from before the secure defaults: step 1 turned Block screenshots on, so Screen security is on.
        file.writeText("""{"hideInRecents": false, "blockScreenshots": false}""")
        assertTrue(SettingsStore(context).current.screenSecurity)
    }

    // Pure black toggles both ways from its tile; it is no tile while Light is chosen, and comes back with Dark or the system's theme.
    @Test
    fun pureBlackTileBothWaysAndAbsentUnderLight() {
        settingsPage("Appearance")
        assertFalse(store.current.pureBlack)
        tap("Pure black")
        assertTrue(store.current.pureBlack)
        tap("Pure black")
        assertFalse(store.current.pureBlack)
        change { it.copy(themeMode = ThemeMode.LIGHT) }
        assertFalse(shows("Pure black"))
        change { it.copy(themeMode = ThemeMode.DARK) }
        assertTrue(shows("Pure black"))
        change { it.copy(themeMode = ThemeMode.SYSTEM) }
        assertTrue(shows("Pure black"))
    }

    // Without Store the app always updates itself: the tile is on, says so, and a tap changes nothing.
    @Test
    fun updateByItselfLockedWithoutStore() {
        val context = compose.activity
        assertFalse(StoreLink.present(context))
        settingsPage("About")
        assertTrue(says("Update by itself", "Store is not installed"))
        assertTrue(StoreLink.selfUpdates(context))
        tap("Update by itself")
        assertTrue(StoreLink.selfUpdates(context))
        assertTrue(says("Update by itself", "Store is not installed"))
    }

    // About as Frontr's: the version as the page's text, its name and one line, no back arrow on the page.
    @Test
    fun aboutAndTheBareTitle() {
        settingsPage("About")
        assertTrue(shows("SMS, MMS and encrypted chat"))
        assertFalse(compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back")).fetchSemanticsNodes().isNotEmpty())
        assertEquals(1, compose.onAllNodesWithText("Settings").fetchSemanticsNodes().size)
    }

    // A file of older versions with the keys no longer kept (speechModel, composeHintSeen, answerSeen) still reads: the others keep
    // their values, and the dead keys leave the file once it is written again.
    @Test
    fun oldFileWithDeadKeysReads() {
        val context = compose.activity.applicationContext
        file.writeText(
            """{"speechModel": "small", "composeHintSeen": true, "answerSeen": ["a", "b"], "pureBlack": true, """ +
                """"swipeLeft": "DELETE", "undoSeconds": 6, "hideInRecents": true, "blockScreenshots": true, "defaultsVersion": 1}"""
        )
        val read = SettingsStore(context).current
        assertTrue(read.pureBlack)
        assertEquals("DELETE", read.swipeLeft)
        assertEquals(6, read.undoSeconds)
        assertTrue(read.screenSecurity)
        val written = file.readText()
        listOf("speechModel", "composeHintSeen", "answerSeen").forEach { assertFalse(it, written.contains(it)) }
    }
}
