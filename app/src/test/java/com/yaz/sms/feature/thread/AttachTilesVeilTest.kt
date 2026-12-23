package com.yaz.sms.feature.thread

import android.Manifest
import android.app.Application
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.screenshot.PageTopScreenshotTest
import com.yaz.sms.ui.component.LABEL_CONTRAST
import com.yaz.sms.ui.component.calculateContrast
import com.yaz.sms.ui.component.washedGround
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The veil behind the + tiles, on ThreadScreen itself over PageTopScreenshotTest's stores: it is there while the tiles
 * are out, a finger down on it puts them away, it is gone with them, and the conversation does not move. Its opacity
 * keeps the tiles' names at a label's ratio over the worst grounds, on Material's baseline schemes. The frame, the stores
 * and Koin are SendLaterPlaceTest's.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/SendLaterPlaceTest.kt#SendLaterPlaceTest
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class AttachTilesVeilTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, ContactsContract.AUTHORITY)
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)
        forgetFileRoots()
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

    // PageTopScreenshotTest's forgetFileRoots (FileProvider.java#getPathStrategy keeps an earlier test's folder).
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    private fun showThread() {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            ReadableScroll { ThreadScreen(threadId = 2, address = "+33612345678", draft = "", onBack = {}) }
                        }
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(NEWEST, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
    }

    private fun settle() {
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    private fun newestTop(): Float =
        compose.onAllNodesWithText(NEWEST, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.top

    // The veil is told from the open +, also "Close", by the traversal index Material's Scrim gives itself.
    private val veil = hasContentDescription("Close") and SemanticsMatcher.keyIsDefined(SemanticsProperties.TraversalIndex)

    private fun veils() = compose.onAllNodes(veil).fetchSemanticsNodes().size

    private fun openTiles() {
        compose.onNode(hasContentDescription("Add a photo, a file or a contact") and hasClickAction()).performClick()
        settle()
    }

    private fun tiles() = compose.onAllNodes(hasContentDescription("Photos")).fetchSemanticsNodes().size

    @Test
    fun aFingerDownOnTheVeilPutsTheTilesAway() {
        showThread()
        assertEquals("a veil with the tiles closed", 0, veils())
        val before = newestTop()
        openTiles()
        assertEquals("no veil behind the tiles", 1, veils())
        assertTrue("the tiles are out", tiles() > 0)
        assertEquals("the newest bubble moved under the tiles", before, newestTop(), 0.5f)
        compose.onNode(veil).performTouchInput { down(center) }
        settle()
        assertEquals("the tiles stayed", 0, tiles())
        assertEquals("the veil stayed", 0, veils())
        assertEquals("the newest bubble moved", before, newestTop(), 0.5f)
    }

    @Test
    fun theNamesReadOverAnyGroundUnderTheVeil() {
        listOf(lightColorScheme(), darkColorScheme()).forEach { scheme ->
            val opacity = veilOpacity(scheme.onBackground, scheme.background)
            println("veil opacity, background ${scheme.background}: $opacity")
            listOf(Color.Black, Color.White, scheme.primary).forEach { under ->
                val ground = washedGround(under, scheme.background.copy(alpha = opacity))
                val ratio = calculateContrast(scheme.onBackground, ground)
                assertTrue("$ratio over $under", ratio >= LABEL_CONTRAST)
            }
        }
    }
}

private const val NEWEST = "Le code de la porte est 482913"
