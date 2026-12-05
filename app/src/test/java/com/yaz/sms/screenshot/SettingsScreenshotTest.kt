package com.yaz.sms.screenshot

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.settings.SettingsScreen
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

/**
 * Settings as drawn on a phone and a tablet, by day and by night, with "Glass effects" off, at 200 % text, on a 360 dp phone
 * and right to left, with the settings a first run has (requests.md point 35: the title bare and pinned, no arrow; Appearance
 * as Frontr's; About as Frontr's). Ported from Frontr's SettingsScreenshotTest: as it opens (the sections folded on a phone,
 * the first one's page beside the list on a tablet), then each section opened by a tap on its row, as Compose's testing guide
 * taps a node found by its text (https://developer.android.com/develop/ui/compose/testing/interactions).
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt#SettingsScreenshotTest
 * The screen reads its settings through a view model and the chat, the messages and the transcriber through Koin, so Koin is
 * started with the app's own module, as the app starts it: the stores read an empty files folder, which gives the defaults.
 * not ported: background, backgroundOn, backgroundOnEdge, withBackgroundSync (Frontr's background updates; SMS has none)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the app's own starts the chat engine, none of the screen's business.
@Config(application = android.app.Application::class, sdk = [36])
class SettingsScreenshotTest : ScreenshotBase() {

    @Before
    fun startKoinOnce() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() = stopKoin()

    // A row is found by its text: on a tablet the open section's name is on its row and on its page, so the first.
    private fun tap(text: String) {
        compose.onAllNodesWithText(text).onFirst().performClick()
        compose.waitForIdle()
    }

    // Every variant of one view: the four pictures, Glass effects off, right to left, then the two edges.
    private fun every(name: String, open: String? = null, edgeInteract: () -> Unit = { if (open != null) tap(open) }) {
        val interact = { if (open != null) tap(open) }
        capture(name, interact = interact) { SettingsScreen(onBack = {}) }
        capture(name, interact = interact, plain = true) { SettingsScreen(onBack = {}) }
        capture(name, interact = interact, rtl = true) { SettingsScreen(onBack = {}) }
        captureEdge(name, interact = edgeInteract) { SettingsScreen(onBack = {}) }
    }

    @Test
    fun folded() = every("settings")

    @Test
    fun chat() = every("settings_chat", open = "Encrypted chat")

    @Test
    fun messages() = every("settings_messages", open = "Messages")

    @Test
    fun appearance() = every("settings_appearance", open = "Appearance")

    // requests.md point 38: Messages and Appearance while Android's Advanced Protection is on, the three switches it holds set by
    // the user at their least safe: Check links and Screen security on, Unknown media off, each saying "Advanced Protection"
    // (SettingsStore.setAdvancedProtection, as an activity calls it when it starts), as ReFra's security settings show the values
    // AAPM enforces:
    // https://github.com/IacobIonut01/ReFra/blob/main/app/feature/settings/src/commonMain/kotlin/com/dot/gallery/feature/settings/ui/SettingsSecurityContent.kt#L127-L200
    private fun underAdvancedProtection() {
        val store: SettingsStore = GlobalContext.get().get()
        store.update { it.copy(screenSecurity = false, checkLinks = false, showStrangerMedia = true) }
        store.setAdvancedProtection(true)
    }

    @Test
    fun messagesHeld() {
        underAdvancedProtection()
        every("settings_messages_held", open = "Messages")
    }

    @Test
    fun appearanceHeld() {
        underAdvancedProtection()
        every("settings_appearance_held", open = "Appearance")
    }

    // About at 200 % and on a 360 dp phone: its tiles, then the version as the page's text, the page scrolled to it through
    // its scroll action as Compose's testing guide scrolls to a node, as Frontr's aboutEdge.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt#aboutEdge
    @Test
    fun about() = every("settings_about", open = "About", edgeInteract = {
        tap("About")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("SMS, MMS and encrypted chat"))
        compose.waitForIdle()
    })
}
