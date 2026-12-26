package com.yaz.sms.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The item HoldMenu lifts is a copy to look at: a press on its button closes the menu and never runs the button, no word
 * of it is read to TalkBack, a key's focus passes it by; the menu's own rows still answer. A real finger on the window,
 * as Material's own test presses what a Surface covers:
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/SurfaceTest.kt#surface_blockClicksBehind
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HoldMenuTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(0)
    private var menuOpen by mutableStateOf(true)
    private var clickable = Rect.Zero
    private var small = Rect.Zero
    private var focused = false
    private val focusRequester = FocusRequester()
    private val ran = mutableListOf<String>()

    // A held card: a button in its middle, a small one in its corner whose touch goes on past the card's edge.
    private fun setContent() {
        val icon = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).build()
        val density = rule.activity.resources.displayMetrics.density
        rule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    if (menuOpen) {
                        HoldMenu(
                            bounds = Rect(Offset(16 * density, 80 * density), Offset(395 * density, 240 * density)),
                            actions = listOf(HoldAction(icon, "Copy") { ran += "Copy" }),
                            onDismiss = { menuOpen = false }
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                Box(
                                    Modifier
                                        .align(Alignment.Center)
                                        .size(120.dp, 48.dp)
                                        .onGloballyPositioned { clickable = it.boundsInRoot() }
                                        .focusRequester(focusRequester)
                                        .onFocusChanged { focused = it.hasFocus }
                                        .clickable { state += 1 }
                                ) { Text("Held") }
                                Box(
                                    Modifier
                                        .align(Alignment.BottomStart)
                                        .size(20.dp)
                                        .onGloballyPositioned { small = it.boundsInRoot() }
                                        .clickable { state += 1 }
                                )
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun press(at: Offset) {
        rule.onNode(isDialog()).performTouchInput { click(at) }
        rule.waitForIdle()
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/SurfaceTest.kt#surface_blockClicksBehind
    @Test
    fun holdMenu_blockClicksOnTheCopy() {
        setContent()
        press(clickable.center)
        // still 0
        assertEquals(0, state)
        assertFalse("the tap closes the menu", menuOpen)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/SurfaceTest.kt#surface_blockClicksBehind
    @Test
    fun holdMenu_blockClicksBesideTheCopy() {
        setContent()
        // Just under the card's corner, where the small button's 48 dp still reach.
        press(Offset(small.center.x, small.bottom + small.height / 4))
        // still 0
        assertEquals(0, state)
        assertFalse("the tap closes the menu", menuOpen)
    }

    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ChatReactionOverlay.kt#ChatReactionOverlay
    // not ported: ChatReactionOverlay (in shared/panes/main/ui/component/HoldMenu.kt.tpl#HoldMenu)
    @Test
    fun holdMenu_copyHasNoContentDescription() {
        setContent()
        rule.onAllNodesWithText("Held").assertCountEquals(0)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/focus/FocusProperties.kt#FocusProperties
    @Test
    fun holdMenu_copyTakesNoFocus() {
        setContent()
        rule.runOnIdle { focusRequester.requestFocus() }
        rule.waitForIdle()
        assertFalse("a key's focus on the copy", focused)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/SurfaceTest.kt#surface_blockClicksBehind
    @Test
    fun holdMenu_rowsStillClick() {
        setContent()
        rule.onNodeWithText("Copy").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Copy"), ran)
        assertEquals(0, state)
        assertFalse("the row closes the menu", menuOpen)
    }
}
