package com.yaz.sms.feature.main

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.ui.component.FloatingFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Point 87: FloatingFrame's soft top edge on the drawn pixels, the list scrolled. A header that holds nothing (the
 * person page's `top = {}`) erases nothing under the status bar; a header that holds something (Settings' title)
 * still fades what runs under it. The insets sent as androidx's WindowInsetsPaddingTest sends them, the pixels read
 * by Compose's captureToImage.
 * https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#sendInsets
 * https://developer.android.com/develop/ui/compose/testing
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class SoftTopEdgeTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    // The colour drawn a quarter of the way down the status bar once the list is scrolled.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#sendInsets
    private fun underTheStatusBar(top: @Composable ColumnScope.() -> Unit): Color {
        compose.activity.setContent {
            val list = rememberLazyListState()
            Box(Modifier.fillMaxSize().background(Color.White)) {
                FloatingFrame(bottom = 0.dp, top = top, scroll = list) { padding ->
                    LazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxSize().testTag("list")) {
                        items(60) { Box(Modifier.fillMaxWidth().height(80.dp).background(Color.Red)) }
                    }
                }
            }
        }
        compose.waitForIdle()
        val bar = (48 * compose.density.density).toInt()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, bar, 0, 0)).build()
        compose.runOnIdle { compose.activity.window.decorView.dispatchApplyWindowInsets(insets.toWindowInsets()!!) }
        compose.waitForIdle()
        compose.onNodeWithTag("list").performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(2_000L)
        compose.waitForIdle()
        val drawn = compose.onRoot().captureToImage().asAndroidBitmap()
        return Color(drawn.getPixel(drawn.width / 2, bar / 4))
    }

    // https://developer.android.com/develop/ui/compose/testing
    @Test
    fun anEmptyHeaderErasesNothingUnderTheStatusBar() {
        assertEquals(Color.Red, underTheStatusBar(top = {}))
    }

    // https://developer.android.com/develop/ui/compose/testing
    @Test
    fun aHeaderThatHoldsSomethingStillFades() {
        val drawn = underTheStatusBar(top = { Box(Modifier.fillMaxWidth().height(64.dp)) })
        assertTrue("the rows are not faded: $drawn", drawn.green > 0.5f)
    }
}
