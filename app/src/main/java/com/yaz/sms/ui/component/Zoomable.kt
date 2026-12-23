package com.yaz.sms.ui.component

import androidx.compose.animation.core.animate
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.Job
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch

/**
 * A picture the user can zoom: pinch to zoom, pan while zoomed, double tap
 * to zoom where tapped or back. At rest a single finger is left alone, so a
 * pager or a swipe to close around it still gets it. [content] draws the
 * picture filling the box; the zoom applies to it. [onTap] gets a single tap.
 *
 * Shared across the apps of this base: edit Modules/shared, then run sync.sh.
 */
@Composable
fun Zoomable(
    modifier: Modifier = Modifier,
    onZoomChanged: (Boolean) -> Unit = {},
    onTap: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    // The scale is a plain state, set at once with the offset (an Animatable's snapTo launched per pinch event
    // landed a frame after the offset); the double tap's spring runs in [anim], which a pinch stops first
    // (AnimatableAnimateToGenericsType: https://github.com/androidx/androidx/blob/androidx-main/compose/animation/animation-core/samples/src/main/java/androidx/compose/animation/core/samples/AnimatableSamples.kt#AnimatableAnimateToGenericsType).
    var scale by remember { mutableFloatStateOf(1f) }
    var anim by remember { mutableStateOf<Job?>(null) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // The double tap's zoom on the theme's default spatial spring.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    // not ported: expressive (platform: the app's theme supplies it)
    val defaultSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    fun clamp(candidate: Offset, s: Float): Offset {
        val maxX = size.width * (s - 1f) / 2f
        val maxY = size.height * (s - 1f) / 2f
        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
    }

    fun set(newScale: Float, newOffset: Offset) {
        anim?.cancel()
        val was = scale > 1f
        scale = newScale
        offset = if (newScale <= 1f) Offset.Zero else clamp(newOffset, newScale)
        if (was != newScale > 1f) onZoomChanged(newScale > 1f)
    }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    // A single tap, told once it is known not to be the first of a double tap (a viewer
                    // hides its chrome with it, as ReFra's and Glimpse's do).
                    onTap = onTap?.let { tapped -> { _: Offset -> tapped() } },
                    onDoubleTap = { tap ->
                        haptics.tick()
                        anim?.cancel()
                        val zoomed = scale > 1f
                        val target = if (zoomed) 1f else DOUBLE_TAP_SCALE
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        val goal = if (zoomed) Offset.Zero else clamp((centre - tap) * (DOUBLE_TAP_SCALE - 1f), DOUBLE_TAP_SCALE)
                        val from = offset
                        val start = scale
                        anim = scope.launch {
                            // The zoom springs in towards the tapped point, and back.
                            animate(start, target, animationSpec = defaultSpatialSpec) { value, _ ->
                                scale = value
                                val t = if (target == start) 1f else ((value - start) / (target - start)).coerceIn(0f, 1f)
                                offset = from + (goal - from) * t
                            }
                            offset = goal
                        }
                        onZoomChanged(!zoomed)
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            set((scale * zoom).coerceIn(1f, MAX_SCALE), offset + pan)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        ) { content() }
    }
}

private const val DOUBLE_TAP_SCALE = 2.5f
private const val MAX_SCALE = 5f
