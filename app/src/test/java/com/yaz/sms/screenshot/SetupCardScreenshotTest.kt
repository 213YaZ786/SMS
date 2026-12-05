package com.yaz.sms.screenshot

import android.app.Application
import android.app.role.RoleManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.Filter
import com.yaz.sms.feature.conversations.FilterCapsule
import com.yaz.sms.feature.conversations.HomeHeaderLayoutMobile
import com.yaz.sms.feature.main.TabFrame
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowRoleManager

/**
 * Requests.md point 52: the card of the step still missing (SetupZone), in the list's top as TabFrame draws it, on the
 * page gutter alone, its two buttons side by side while both fit with their words on one line, else one under the other,
 * each the whole width, never squeezed at 200 %. The SMS role available and not held, as on a phone where SMS is not yet
 * the messaging app (Robolectric's ShadowRoleManager.addAvailableRole). Pictures by ScreenshotBase (phone and tablet, day
 * and night, glass off, right to left, 200 % and 360 dp), the list's top as PageTopScreenshotTest's Archive draws it.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/PageTopScreenshotTest.kt#archive
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class SetupCardScreenshotTest : ScreenshotBase() {

    @Before
    fun roleToChoose() {
        Shadow.extract<ShadowRoleManager>(compose.activity.getSystemService(RoleManager::class.java)).addAvailableRole(RoleManager.ROLE_SMS)
    }

    // The list's top as ConversationsScreen calls TabFrame (the filter capsule in the centre), with nothing under it.
    @Composable
    private fun ListTop() {
        val listState = rememberLazyListState()
        TabFrame(
            title = null,
            onOpenSettings = {},
            scroll = listState,
            center = {
                HomeHeaderLayoutMobile { widthStyle ->
                    FilterCapsule(filter = Filter.ALL, unreadCount = 0, spamCount = 0, spamOn = true, onFilter = {}, onSearch = {}, modifier = widthStyle)
                }
            }
        ) { LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {} }
    }

    @Test
    fun setupCard() {
        capture("setup_card") { ListTop() }
        capture("setup_card", plain = true) { ListTop() }
        capture("setup_card", rtl = true) { ListTop() }
        captureEdge("setup_card") { ListTop() }
    }

    // ScreenshotBase's frame, by day with the glass on, for the measures.
    private fun show() {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            ReadableScroll { ListTop() }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun button(words: String): Rect = compose.onNode(hasText(words) and hasClickAction()).fetchSemanticsNode().boundsInRoot

    @Test
    fun bothButtonsShareTheLineWhileTheyFit() {
        val saved = RuntimeEnvironment.getQualifiers()
        try {
            RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
            show()
            val notNow = button("Not now")
            val choose = button("Choose SMS")
            val gutter = with(compose.density) { 16.dp.toPx() }
            val window = with(compose.density) { 411.dp.toPx() }
            assertEquals("one line", notNow.top, choose.top, 0.5f)
            assertEquals("each its share", notNow.width, choose.width, 1f)
            assertEquals("the card's start on the gutter", gutter, notNow.left, 1f)
            assertEquals("the card's end on the gutter", window - gutter, choose.right, 1f)
        } finally {
            RuntimeEnvironment.setQualifiers(saved)
        }
    }

    @Test
    fun theButtonsStackWholeWhenTheyDoNotFit() = stackedAt("w360dp-h760dp-xhdpi", 360)

    // Both labels fit the line together at 200 % on a 411 dp phone, but "Choose SMS" not in its half: stacked, never
    // squeezed onto two lines.
    // https://robolectric.org/device-configuration/
    @Test
    fun theButtonsStackWhenTheWiderLabelDoesNotFitItsHalf() = stackedAt("w411dp-h914dp-420dpi", 411)

    // The device's width and density by RuntimeEnvironment.setQualifiers, the font scale by setFontScale (Robolectric's
    // device configuration), saved first and restored after, as Roborazzi's captureRoboImage does.
    // https://robolectric.org/device-configuration/
    // https://raw.githubusercontent.com/takahirom/roborazzi/main/roborazzi-compose/src/main/java/com/github/takahirom/roborazzi/RoborazziCompose.kt#L58-L91
    private fun stackedAt(qualifiers: String, widthDp: Int) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            RuntimeEnvironment.setQualifiers(qualifiers)
            RuntimeEnvironment.setFontScale(2f)
            show()
            val notNow = button("Not now")
            val choose = button("Choose SMS")
            val gutter = with(compose.density) { 16.dp.toPx() }
            val window = with(compose.density) { widthDp.dp.toPx() }
            assertTrue("one under the other: ${notNow.bottom} then ${choose.top}", choose.top >= notNow.bottom)
            assertEquals("the first the whole width", window - 2 * gutter, notNow.width, 1f)
            assertEquals("the second the whole width", window - 2 * gutter, choose.width, 1f)
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) {
                RuntimeEnvironment.setFontScale(savedFontScale)
            }
        }
    }
}
