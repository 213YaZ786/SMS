package com.yaz.sms.navigation

import android.app.Application
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.ui.icon.AppIcons
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * The compose button, Frontr's MovableAction in SMS (requests.md point 51). Its snap math as PipSnapAlgorithmTest checks
 * it, same display, same stack and same movement bounds; then the button itself in a window with a phone's status bar
 * and three-button navigation bar: at rest 16 dp from the end and above the bar, let go left of the middle it ends 16 dp
 * from the start at the height it was left (right to left: from the right edge), TalkBack's action sends it to the other
 * side.
 * https://github.com/LineageOS/android_frameworks_base/blob/lineage-24.0/libs/WindowManager/Shell/tests/unittest/src/com/android/wm/shell/common/pip/PipSnapAlgorithmTest.java
 * not ported: testApplySnapFraction_stashedLeft, _stashedRight, _stashedRight_withInset, _notStashed_isNotOffBounds
 * (no stash: the button is never moved off the page), testSnapRectToClosestEdge_topEdge, _bottomEdge and
 * testGetSnapFraction_topEdge, _bottomEdge (only the left and right sides are kept), setUp (its display and bounds are the
 * fields below)
 * The insets sent as Frontr's PostPageScreenshotTest sends them (WindowInsetsPaddingTest's sendInsets).
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostPageScreenshotTest.kt#sendInsets
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class MovableActionTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val displayBounds = IntRect(0, 0, 2000, 2000)
    private val stackBoundsCentered = IntRect(900, 900, 1100, 1100)
    private val movementBounds = IntRect(0, 0, displayBounds.width - stackBoundsCentered.width, displayBounds.width - stackBoundsCentered.width)

    @Test
    fun testApplySnapFraction_topEdge() {
        val bounds = applySnapFraction(stackBoundsCentered, movementBounds, 0.25f)

        assertEquals(movementBounds.width / 4, bounds.left)
        assertEquals(movementBounds.top, bounds.top)
    }

    @Test
    fun testApplySnapFraction_rightEdge() {
        val bounds = applySnapFraction(stackBoundsCentered, movementBounds, 1.5f)

        assertEquals(movementBounds.right, bounds.left)
        assertEquals(movementBounds.height / 2, bounds.top)
    }

    @Test
    fun testApplySnapFraction_bottomEdge() {
        val bounds = applySnapFraction(stackBoundsCentered, movementBounds, 2.25f)

        assertEquals((movementBounds.width * 0.75f).toInt(), bounds.left)
        assertEquals(movementBounds.bottom, bounds.top)
    }

    @Test
    fun testApplySnapFraction_leftEdge() {
        val bounds = applySnapFraction(stackBoundsCentered, movementBounds, 3.75f)

        assertEquals(movementBounds.left, bounds.left)
        assertEquals((movementBounds.height * 0.25f).toInt(), bounds.top)
    }

    @Test
    fun testSnapRectToClosestEdge_rightEdge() {
        // Move the centered rect slightly to the right side.
        val bounds = snapRectToClosestEdge(stackBoundsCentered.translate(IntOffset(10, 0)), movementBounds, 0)

        assertEquals(movementBounds.right, bounds.left)
    }

    @Test
    fun testSnapRectToClosestEdge_leftEdge() {
        // Move the centered rect slightly to the left side.
        val bounds = snapRectToClosestEdge(stackBoundsCentered.translate(IntOffset(-10, 0)), movementBounds, 0)

        assertEquals(movementBounds.left, bounds.left)
    }

    @Test
    fun testGetSnapFraction_leftEdge() {
        val snapFraction = getSnapFraction(stackBoundsCentered.translate(IntOffset(-10, 0)), movementBounds)

        assertEquals(3.5f, snapFraction, 0.1f)
    }

    @Test
    fun testGetSnapFraction_rightEdge() {
        val snapFraction = getSnapFraction(stackBoundsCentered.translate(IntOffset(10, 0)), movementBounds)

        assertEquals(1.5f, snapFraction, 0.1f)
    }

    // The fraction kept on one window, applied on another: same side, same share of the height.
    @Test
    fun testSnapFraction_anotherWindowSize() {
        val phone = IntRect(48, 150, 900, 2100)
        val tablet = IntRect(48, 150, 1700, 1000)
        val button = IntSize(144, 144)
        val right = snapRectToClosestEdge(IntRect(IntOffset(700, 1125), button), phone, 0)
        val onTablet = applySnapFraction(right, tablet, getSnapFraction(right, phone))
        assertEquals(tablet.right, onTablet.left)
        assertEquals((right.top - phone.top).toFloat() / phone.height, (onTablet.top - tablet.top).toFloat() / tablet.height, 0.01f)

        val left = snapRectToClosestEdge(IntRect(IntOffset(100, 600), button), phone, 0)
        assertEquals(tablet.left, applySnapFraction(left, tablet, getSnapFraction(left, phone)).left)
        // The default, bottom right, is the fraction 2.
        val corner = applySnapFraction(IntRect(IntOffset.Zero, button), phone, 2f)
        assertEquals(IntOffset(phone.right, phone.bottom), corner.topLeft)
    }

    // The place kept, as Main writes it on landing.
    private var kept: Float? = null

    // The button alone over the window, as Main lays it over the list: the button drawn, then the bars sent.
    private fun showButton(direction: LayoutDirection = LayoutDirection.Ltr) {
        compose.activity.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    MovableAction(
                        icon = AppIcons.NewChat,
                        label = "New message",
                        snapFraction = kept,
                        onSnapFraction = { kept = it },
                        onClick = {}
                    )
                }
            }
        }
        compose.waitForIdle()
        val px = compose.activity.resources.displayMetrics.density
        sendInsets(
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (24 * px).roundToInt(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (48 * px).roundToInt()))
                .build()
        )
        compose.waitForIdle()
    }

    // Ported from https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#sendInsets
    // through Frontr's PostPageScreenshotTest: the insets go to the activity's content view, both bars at once.
    private fun sendInsets(insets: WindowInsetsCompat): WindowInsetsCompat {
        return compose.runOnIdle {
            val windowInsets = insets.toWindowInsets()!!
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val returnedInsets = view.dispatchApplyWindowInsets(windowInsets)
            WindowInsetsCompat.toWindowInsetsCompat(returnedInsets, view)
        }
    }

    private val button: SemanticsMatcher = hasContentDescription("New message") and hasClickAction()

    private fun buttonBounds(): Rect = compose.onNode(button).fetchSemanticsNode().boundsInRoot

    private fun dp(value: Float): Float = value * compose.density.density

    private fun window(): Rect = compose.onRoot().fetchSemanticsNode().boundsInRoot

    @Test
    fun atRestSixteenFromTheEndAndAboveTheBar() {
        showButton()
        val at = buttonBounds()
        val window = window()
        assertEquals("64 dp across", dp(64f), at.width, 1f)
        assertEquals("16 dp from the end", dp(16f), window.right - at.right, 1f)
        assertEquals("16 dp above the navigation bar", dp(16f + 48f), window.bottom - at.bottom, 1f)
    }

    // A finger's drag from the button's centre by [by], in twelve steps a frame apart, still down; [letGo] lifts it. The
    // button follows past the touch slop, so it trails the finger by that much. The finger held between two touch inputs
    // as AppBarTest's enterAlways test holds it (down, moves, a check, then up), through ListTopScreenshotTest's holdHalfway.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    private fun hold(by: Offset) {
        compose.onNode(button).performTouchInput {
            val from = center
            down(from)
            val steps = 12
            repeat(steps) { i ->
                val f = (i + 1f) / steps
                moveTo(Offset(from.x + by.x * f, from.y + by.y * f), delayMillis = 16L)
            }
        }
        compose.waitForIdle()
    }

    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    private fun letGo() {
        compose.onNode(button).performTouchInput { up() }
        compose.waitForIdle()
    }

    private fun drag(by: Offset) {
        hold(by)
        letGo()
    }

    @Test
    fun letGoLeftOfTheMiddleItEndsSixteenFromTheStart() {
        showButton()
        val before = buttonBounds()
        val window = window()
        // To a quarter of the window left of its middle, 100 dp higher.
        val middle = (window.left + window.right) / 2f
        hold(Offset(middle - window.width / 4f - before.center.x, -dp(100f)))
        val held = buttonBounds()
        assertTrue("held left of the middle", held.center.x < middle)
        assertTrue("held higher", held.top < before.top - dp(80f))
        letGo()
        val after = buttonBounds()
        assertEquals("16 dp from the start", dp(16f), after.left - window.left, 1f)
        // The lift scales the layer from its centre: its centre's height is the place it was let go at.
        assertEquals("left at the height it was let go", held.center.y, after.center.y, 1f)
        val fraction = kept
        assertTrue("its place kept on the start side ($fraction)", fraction != null && fraction > 3f && fraction < 4f)
    }

    @Test
    fun rightToLeftItEndsSixteenFromTheStart() {
        showButton(LayoutDirection.Rtl)
        val before = buttonBounds()
        val window = window()
        assertEquals("at rest 16 dp from the end, the left", dp(16f), before.left - window.left, 1f)
        // To a quarter of the window right of its middle: the start side right to left.
        val middle = (window.left + window.right) / 2f
        drag(Offset(middle + window.width / 4f - before.center.x, 0f))
        val after = buttonBounds()
        assertEquals("16 dp from the start, the right", dp(16f), window.right - after.right, 1f)
    }

    @Test
    fun talkBackSendsItToTheOtherSide() {
        showButton()
        val window = window()
        val actions = compose.onNode(button).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        val move = actions.single { it.label == "Move to the other side" }
        compose.runOnIdle { move.action() }
        compose.waitForIdle()
        assertEquals("16 dp from the start", dp(16f), buttonBounds().left - window.left, 1f)
        val said = compose.onNode(button).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        assertTrue("TalkBack reads its name", said.contains("New message"))
    }
}
