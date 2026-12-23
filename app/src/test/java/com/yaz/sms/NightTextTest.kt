package com.yaz.sms

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.update.UpdateMode
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.settings.ThemeMode
import com.yaz.sms.di.appModule
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowRoleManager

/**
 * requests.md point 78: a text reaching the page with no colour anywhere above it resolves to LocalContentColor's own
 * default, Color.Black, unreadable by night, and a test whose frame gives the content colour itself hides it. This runs
 * MainActivity itself with the theme set to dark, walks the places reachable by taps and fails on any text whose drawn
 * colour is Color.Black, read as androidx's TextTest reads it through GetTextLayoutResult. Ported from LinkedOut's
 * NightTextTest
 * https://raw.githubusercontent.com/213YaZ786/LinkedOut/main/app/src/test/java/com/linkedout/app/navigation/NightTextTest.kt#NightTextTest
 * Cases: glass on, glass off, the guide's tiles (welcomeSeen false) and a conversation asked for by another app.
 * not ported: tapTab, dockTab (platform: SMS has no dock of tabs)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class NightTextTest {

    @get:Rule val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val failures = mutableListOf<String>()
    private val seen = mutableSetOf<String>()
    private var glassCase = true

    @After
    fun stop() {
        compose.mainClock.autoAdvance = true
        scenario?.close()
        stopKoin()
        forgetFileRoots()
    }

    // PageTopScreenshotTest's forgetFileRoots: FileProvider's static roots of this test's folder emptied.
    // https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    @Test
    fun `no text is drawn black by night, glass on`() = walk(glass = true)

    @Test
    fun `no text is drawn black by night, glass off`() = walk(glass = false)

    @Test
    fun `no text of the guide is drawn black by night`() {
        launch(glass = true, welcomeSeen = false)
        waitUntil("the guide") { onScreen(hasText("Start")) || onScreen(hasContentDescription("Start")) }
        collect("guide")
        report()
    }

    @Test
    fun `no text of a conversation is drawn black by night`() {
        launch(glass = true, welcomeSeen = true, asked = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:+212661234567")))
        settle(1_500)
        collect("conversation")
        report()
    }

    private fun walk(glass: Boolean) {
        launch(glass, welcomeSeen = true)
        // Robolectric has no SMS provider: the list shows its own words, the failed read's or the empty one's.
        waitUntil("the list") { onScreen(hasContentDescription("Settings")) }
        collect("list")

        tap(hasContentDescription("New message") and hasClickAction())
        settle(1_500)
        collect("New message")
        back()

        tap(hasContentDescription("Settings") and hasClickAction())
        settle(1_500)
        collect("Settings")
        report()
    }

    private fun launch(glass: Boolean, welcomeSeen: Boolean, asked: Intent? = null) {
        glassCase = glass
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        // SMS as the messaging app, so the list and its top show, as PageTopScreenshotTest grants them.
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)
        val roles = Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java))
        roles.addAvailableRole(RoleManager.ROLE_SMS)
        roles.addHeldRole(RoleManager.ROLE_SMS)
        startKoin {
            androidContext(context)
            modules(appModule)
        }
        GlobalContext.get().get<SettingsStore>().update {
            it.copy(welcomeSeen = welcomeSeen, updates = UpdateMode.OFF, checkLinks = false, themeMode = ThemeMode.DARK, glass = glass)
        }
        val intent = (asked ?: Intent()).setClass(context, MainActivity::class.java)
        scenario = ActivityScenario.launch(intent)
        compose.mainClock.autoAdvance = false
        settle(1_000)
    }

    // Every text of the screen drawn in Color.Black, named with its route and the glass state.
    private fun collect(route: String) {
        val nodes = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true
        ).fetchSemanticsNodes()
        assertTrue("$route (glass $glassCase) drew no text", nodes.isNotEmpty())
        nodes.forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val result = results.firstOrNull() ?: return@forEach
            val text = result.layoutInput.text.text
            if (text.isNotBlank() && result.layoutInput.style.color == Color.Black) {
                val line = "\"$text\" on $route, glass $glassCase"
                if (seen.add(line)) failures += line
            }
        }
    }

    private fun report() {
        assertTrue("texts drawn black by night:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    // A tap on the [index]th node matching, scrolled into view when its page scrolls; a missing one fails the walk.
    private fun tap(matcher: SemanticsMatcher, index: Int = 0) {
        check(compose.onAllNodes(matcher).fetchSemanticsNodes().size > index) {
            "nothing to tap for ${matcher.description}, on screen: " + shownTexts()
        }
        val node = compose.onAllNodes(matcher)[index]
        try { node.performScrollTo() } catch (_: AssertionError) { }
        node.performClick()
    }

    // The texts on screen, read from SemanticsProperties.Text as the test framework's own printToString lists them:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/semantics/SemanticsProperties.kt#Text
    private fun shownTexts(): String = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true
    ).fetchSemanticsNodes().joinToString(" | ") { it.config[SemanticsProperties.Text].joinToString("") { t -> t.text } }

    private fun back() {
        scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle(1_000)
    }

    private fun onScreen(matcher: SemanticsMatcher): Boolean =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun settle(durationMillis: Long) {
        var remainingMillis = durationMillis
        while (remainingMillis > 0) {
            val stepMillis = minOf(STEP_MILLIS, remainingMillis)
            compose.mainClock.advanceTimeBy(stepMillis)
            ShadowLooper.idleMainLooper(stepMillis, TimeUnit.MILLISECONDS)
            compose.waitForIdle()
            remainingMillis -= stepMillis
        }
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val until = System.nanoTime() + READ_TIMEOUT * 1_000_000
        while (!condition()) {
            check(System.nanoTime() < until) { "Timed out waiting for $what, on screen: " + shownTexts() }
            settle(STEP_MILLIS)
            Thread.sleep(STEP_MILLIS)
        }
        settle(500)
    }

    private companion object {
        const val STEP_MILLIS = 50L
        const val READ_TIMEOUT = 30_000L
    }
}
