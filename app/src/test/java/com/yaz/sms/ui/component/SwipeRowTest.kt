package com.yaz.sms.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * SwipeRow in both layout directions. The word of the action under way stands in the part of the row the item has left;
 * the action that runs is the one of the side Material's own box, under the same swipe, is dismissed to.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/SwipeToDismissTest.kt#swipeDismiss_dismissBySwipe_toEnd_rtl
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipeRowTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val swipeDismissTag = "swipeDismiss"
    private val dismissContentTag = "dismissContent"
    private val materialTag = "material"

    private lateinit var swipeToDismissBoxState: SwipeToDismissBoxState
    private val ran = mutableListOf<SwipeToDismissBoxValue>()

    private fun setContent(layoutDirection: LayoutDirection) {
        val icon = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).build()
        rule.setContent {
            MaterialTheme {
                swipeToDismissBoxState = rememberSwipeToDismissBoxState()
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    Column {
                        SwipeRow(
                            start = SwipeAction(icon, "Keep") { ran += SwipeToDismissBoxValue.StartToEnd },
                            end = SwipeAction(icon, "Drop") { ran += SwipeToDismissBoxValue.EndToStart },
                            modifier = Modifier.testTag(swipeDismissTag)
                        ) { Box(Modifier.fillMaxWidth().height(80.dp).testTag(dismissContentTag)) }
                        SwipeToDismissBox(
                            state = swipeToDismissBoxState,
                            modifier = Modifier.testTag(materialTag),
                            backgroundContent = {}
                        ) { Box(Modifier.fillMaxWidth().height(80.dp)) }
                    }
                }
            }
        }
    }

    private fun boundsOf(tag: String): Rect = rule.onNodeWithTag(tag).fetchSemanticsNode().let { Rect(it.positionInRoot, it.size.toSize()) }

    // The finger held 130 dp to the right or to the left, [label] the word of the action it uncovers.
    private fun assertUncovered(layoutDirection: LayoutDirection, toTheRight: Boolean, label: String) {
        setContent(layoutDirection)
        rule.onNodeWithTag(swipeDismissTag).performTouchInput {
            down(center)
            moveBy(Offset(130.dp.toPx() * (if (toTheRight) 1f else -1f), 0f))
        }
        rule.waitForIdle()
        val row = boundsOf(swipeDismissTag)
        val dismissContent = boundsOf(dismissContentTag)
        val uncovered = if (toTheRight) Rect(row.left, row.top, dismissContent.left, row.bottom)
        else Rect(dismissContent.right, row.top, row.right, row.bottom)
        val word = rule.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the item follows the finger: $dismissContent in $row", uncovered.width > 0f)
        assertTrue("\"$label\" at $word, uncovered $uncovered", word.width > 0f && word.left >= uncovered.left && word.right <= uncovered.right)
    }

    @Test
    fun background_toEnd() = assertUncovered(LayoutDirection.Ltr, toTheRight = true, "Keep")

    @Test
    fun background_toStart() = assertUncovered(LayoutDirection.Ltr, toTheRight = false, "Drop")

    @Test
    fun background_toEnd_rtl() = assertUncovered(LayoutDirection.Rtl, toTheRight = false, "Keep")

    @Test
    fun background_toStart_rtl() = assertUncovered(LayoutDirection.Rtl, toTheRight = true, "Drop")

    private fun assertDismissed(layoutDirection: LayoutDirection, value: SwipeToDismissBoxValue, swipe: TouchInjectionScope.() -> Unit) {
        setContent(layoutDirection)
        listOf(swipeDismissTag, materialTag).forEach { rule.onNodeWithTag(it).performTouchInput(swipe) }
        rule.waitForIdle()
        assertEquals("Material's box", value, swipeToDismissBoxState.currentValue)
        assertEquals("SwipeRow's action", listOf(value), ran)
    }

    @Test
    fun dismissBySwipe_toEnd() = assertDismissed(LayoutDirection.Ltr, SwipeToDismissBoxValue.StartToEnd) { swipeRight() }

    @Test
    fun dismissBySwipe_toStart() = assertDismissed(LayoutDirection.Ltr, SwipeToDismissBoxValue.EndToStart) { swipeLeft() }

    @Test
    fun dismissBySwipe_toEnd_rtl() = assertDismissed(LayoutDirection.Rtl, SwipeToDismissBoxValue.StartToEnd) { swipeLeft() }

    @Test
    fun dismissBySwipe_toStart_rtl() = assertDismissed(LayoutDirection.Rtl, SwipeToDismissBoxValue.EndToStart) { swipeRight() }
}
