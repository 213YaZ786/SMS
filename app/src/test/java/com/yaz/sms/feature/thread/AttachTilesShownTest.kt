package com.yaz.sms.feature.thread

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The + tiles once their stagger has run: every tile at its whole size (drawn bounds as laid out) and fully opaque
 * (its icon drawn in the theme's primary itself). Android's animations off are Compose's MotionDurationScale at 0,
 * given to the test rule as its effect context.
 * https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/MotionDurationScale.kt
 * https://developer.android.com/develop/ui/compose/testing
 */
abstract class AttachTilesShown(scale: Float) {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(
        object : MotionDurationScale {
            override val scaleFactor = scale
        }
    )

    // https://developer.android.com/develop/ui/compose/testing
    protected fun everyTileIsFullyShown() {
        var primary = Color.Unspecified
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                primary = MaterialTheme.colorScheme.primary
                Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.BottomCenter) {
                    AttachTiles(Drop.entries) {}
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000L)
        compose.waitForIdle()
        val drawn = compose.onRoot().captureToImage().asAndroidBitmap()
        val wanted = primary.toArgb()
        // https://developer.android.com/develop/ui/compose/testing
        fun near(pixel: Int) = listOf(16, 8, 0).all { abs((pixel shr it and 0xFF) - (wanted shr it and 0xFF)) <= 2 }
        Drop.entries.forEach { drop ->
            val tile = compose.onNode(hasContentDescription(drop.label), useUnmergedTree = true).fetchSemanticsNode()
            val bounds = tile.boundsInRoot
            assertEquals("${drop.label} is scaled", tile.size.width.toFloat(), bounds.width, 0.5f)
            assertEquals("${drop.label} is scaled", tile.size.height.toFloat(), bounds.height, 0.5f)
            val opaque = (bounds.left.roundToInt() until bounds.right.roundToInt()).any { x ->
                (bounds.top.roundToInt() until bounds.bottom.roundToInt()).any { y -> near(drawn.getPixel(x, y)) }
            }
            assertTrue("${drop.label} is not fully opaque", opaque)
        }
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class AttachTilesShownTest : AttachTilesShown(1f) {
    // https://developer.android.com/develop/ui/compose/testing
    @Test
    fun onceTheClockHasRun() = everyTileIsFullyShown()
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class AttachTilesShownAnimationsOffTest : AttachTilesShown(0f) {
    // https://developer.android.com/develop/ui/compose/testing
    @Test
    fun withAndroidsAnimationsOff() = everyTileIsFullyShown()
}
