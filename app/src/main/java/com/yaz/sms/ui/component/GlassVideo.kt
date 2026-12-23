package com.yaz.sms.ui.component

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.TextureView
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.LocalGlassBackdrop
import com.yaz.sms.ui.glass.glassFloating
import com.yaz.sms.ui.glass.glassSource
import com.yaz.sms.ui.glass.rememberGlassBackdrop
import com.yaz.sms.ui.glass.rememberGlassLook
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A video in the app's own player: the picture at its own shape on black,
 * and over it the controls as panes of glass in the theme's colours, the
 * picture showing through them as the lists do under the dock. Media3's
 * own controls were a grey bar and menus of another app.
 *
 * A tap shows or hides the controls, a double tap on the left third goes back
 * ten seconds and on the right third forward, each tap after it within 650 ms
 * adding ten more under a mark on the tapped half (DoubleTapPlayerView). A vertical drag sets the brightness on the left
 * half and the volume on the right half, a level showing while it lasts.
 * While it plays the controls leave after a few seconds.
 * [controls] false (a GIF) leaves the bare picture.
 *
 * The picture is a TextureView, not a SurfaceView: a surface is drawn by
 * the system beside the window, so the glass would find nothing to bend.
 *
 * Shared across the apps of this base: edit Modules/shared, then run sync.sh.
 */
@Composable
fun GlassVideo(
    player: ExoPlayer,
    muted: Boolean,
    onMutedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    controls: Boolean = true
) {
    val look = LocalGlass.current
    val backdrop = rememberGlassBackdrop()
    val haptics = rememberHaptics()

    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    var state by remember(player) { mutableIntStateOf(player.playbackState) }
    var wantsToPlay by remember(player) { mutableStateOf(player.playWhenReady) }
    var suppressionReason by remember(player) { mutableIntStateOf(player.playbackSuppressionReason) }
    var ratio by remember(player) { mutableFloatStateOf(0f) }
    var speed by remember(player) { mutableFloatStateOf(player.playbackParameters.speed) }
    // A file that cannot be read says so, as Media3's PlayerView shows its
    // error_message when player.getPlayerError() is set (androidx/media,
    // libraries/ui/src/main/java/androidx/media3/ui/PlayerView.java, updateErrorMessage).
    var failed by remember(player) { mutableStateOf(player.playerError != null) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            // PlayerView's ComponentListener.onPlayWhenReadyChanged calls updateBuffering: the mark follows playWhenReady too
            // https://github.com/androidx/media/blob/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerView.java#updateBuffering
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                wantsToPlay = playWhenReady
            }

            // Util.shouldShowPlayButton reads the suppression reason too, so the button follows it
            // https://github.com/androidx/media/blob/release/libraries/common/src/main/java/androidx/media3/common/util/Util.java#shouldShowPlayButton
            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                suppressionReason = playbackSuppressionReason
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                state = playbackState
                if (playbackState == Player.STATE_READY) failed = false
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                failed = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                speed = playbackParameters.speed
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    UpdatePlaybackStatus(paused = !playing)

    // Inside a viewer the controls follow the viewer's own chrome state (LocalViewerChrome: the buttons
    // around the media come and go with them, one tap for both, as Google Photos and ReFra); alone, the
    // player keeps its own.
    val ownShown = remember(player) { mutableStateOf(true) }
    var shown by (LocalViewerChrome.current ?: ownShown)
    var menu by remember(player) { mutableStateOf(false) }
    // Each touch restarts the wait before the controls leave.
    var touches by remember(player) { mutableIntStateOf(0) }
    val ended = state == Player.STATE_ENDED
    // The controls stay only when PlayerView would show them indefinitely, else they leave after the wait, unless a menu is open.
    // https://github.com/androidx/media/blob/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerView.java#shouldShowControllerIndefinitely
    LaunchedEffect(shown, state, wantsToPlay, menu, touches) {
        if (shown && !shouldShowControllerIndefinitely(state, wantsToPlay) && !menu) {
            delay(HIDE_AFTER_MS)
            shown = false
        }
    }
    LaunchedEffect(ended) { if (ended) shown = true }
    // A film that cannot play has no tap to bring the chrome back: a viewer's buttons must not stay hidden over it.
    LaunchedEffect(failed) { if (failed) shown = true }

    var position by remember(player) { mutableLongStateOf(0L) }
    var duration by remember(player) { mutableLongStateOf(0L) }
    var dragging by remember(player) { mutableStateOf<Float?>(null) }
    LaunchedEffect(player, shown, playing, state) {
        do {
            position = player.currentPosition
            duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            delay(POSITION_EVERY_MS)
        } while (shown && playing)
    }

    // Double tap mode, ported from DoubleTapPlayerView (MIT), DoubleTapGestureListener: isDoubleTapping, doubleTapDelay,
    // mRunnable (the mode ends after doubleTapDelay without a tap: onDoubleTapFinished), keepInDoubleTapMode.
    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/DoubleTapPlayerView.kt#DoubleTapGestureListener
    // not ported: cancelInDoubleTapMode (platform: failed returns before any gesture), onDown (in GlassVideo.kt.tpl#onDoubleTapProgressUp),
    // onSingleTapUp (in GlassVideo.kt.tpl#onDoubleTapProgressUp), onSingleTapConfirmed (platform: Compose's onTap does it),
    // onDoubleTap (platform: Compose's onDoubleTap does it), onDoubleTapEvent (in GlassVideo.kt.tpl#onDoubleTapProgressUp),
    // controls (platform: no listener object here)
    var isDoubleTapping by remember(player) { mutableStateOf(false) }
    var mRunnable by remember(player) { mutableIntStateOf(0) }
    fun keepInDoubleTapMode() {
        isDoubleTapping = true
        mRunnable++
    }

    fun jump(by: Long) {
        val target = (player.currentPosition + by).coerceIn(0L, if (duration > 0) duration else Long.MAX_VALUE)
        player.seekTo(target)
        position = target
        touches++
    }

    // YouTubeOverlay's visibility and secondsView.isForward and .seconds, and the tap point of the circle: the mark keeps its
    // side and seconds while it leaves, it never flips side or text on its way out.
    var visibility by remember(player) { mutableStateOf(false) }
    var isForward by remember(player) { mutableStateOf(true) }
    var seconds by remember(player) { mutableIntStateOf(0) }
    var posX by remember(player) { mutableFloatStateOf(0f) }
    var posY by remember(player) { mutableFloatStateOf(0f) }
    var resetAnimation by remember(player) { mutableIntStateOf(0) }
    val seekSeconds = SEEK_SECONDS

    // YouTubeOverlay.PerformListener.shouldForward: true forward, false rewind, null ignore, from the position of the tap
    // on the width: 35 % and 65 %. SeekListener's onVideoStartReached and onVideoEndReached are taken as refusals: no
    // rewind under 500 ms, no forward at the end (a duration still unknown does not refuse).
    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/YouTubeOverlay.kt#shouldForward
    // not ported: the first test of PlaybackState.STATE_ERROR, STATE_NONE and STATE_STOPPED with cancelInDoubleTapMode (platform: Player states differ from PlaybackState)
    fun shouldForward(posX: Float, width: Float): Boolean? {
        if (player.currentPosition > 500 && posX < width * 0.35) return false
        val duration = player.duration
        if ((duration == C.TIME_UNSET || player.currentPosition < duration) && posX > width * 0.65) return true
        return null
    }

    // YouTubeOverlay.seekToPosition.
    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/YouTubeOverlay.kt#seekToPosition
    fun seekToPosition(newPosition: Long) {
        // Start of the video reached
        if (newPosition <= 0) {
            player.seekTo(0)
            position = 0
            return
        }

        // End of the video reached
        val total = player.duration
        if (total != C.TIME_UNSET && newPosition >= total) {
            player.seekTo(total)
            position = total
            return
        }

        // Otherwise
        keepInDoubleTapMode()
        player.seekTo(newPosition)
        position = newPosition
        touches++
    }

    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/YouTubeOverlay.kt#forwarding
    fun forwarding() {
        seconds += seekSeconds
        seekToPosition(player.currentPosition + seekSeconds * 1000)
    }

    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/YouTubeOverlay.kt#rewinding
    fun rewinding() {
        seconds += seekSeconds
        seekToPosition(player.currentPosition - seekSeconds * 1000)
    }

    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/YouTubeOverlay.kt#onDoubleTapStarted
    fun onDoubleTapStarted(posX: Float, width: Float) {
        if (shouldForward(posX, width) == null) return
    }

    // YouTubeOverlay.onDoubleTapProgressUp, run at each tap of the mode (DoubleTapGestureListener.onDown) and, for the first
    // double tap, at onDoubleTap.
    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/YouTubeOverlay.kt#onDoubleTapProgressUp
    // not ported: changeConstraints (platform: Compose has no constraints)
    fun onDoubleTapProgressUp(at: Offset, width: Float) {
        val shouldForward = shouldForward(at.x, width)

        // YouTube behavior: show overlay on MOTION_UP, but check whether the first double tap is in invalid area. The
        // controls are hidden by the app, as PerformListener.onAnimationStart says.
        if (!visibility) {
            if (shouldForward != null) {
                seconds = 0
                visibility = true
                shown = false
                menu = false
            } else {
                return
            }
        }

        when (shouldForward) {
            false -> {
                // First time tap or switched
                if (isForward) {
                    isForward = false
                    seconds = 0
                }
                haptics.tick()
                // Cancel ripple and start new without triggering overlay disappearance
                posX = at.x
                posY = at.y
                resetAnimation++
                rewinding()
            }
            true -> {
                // First time tap or switched
                if (!isForward) {
                    isForward = true
                    seconds = 0
                }
                haptics.tick()
                posX = at.x
                posY = at.y
                resetAnimation++
                forwarding()
            }
            else -> {
                // Middle area tapped: do nothing
            }
        }
    }

    // DoubleTapGestureListener's mRunnable, posted by keepInDoubleTapMode: after doubleTapDelay isDoubleTapping is false and
    // controls?.onDoubleTapFinished() runs, where the circle's performAtEnd hides the overlay (visibility).
    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/DoubleTapPlayerView.kt#DoubleTapGestureListener
    LaunchedEffect(mRunnable) {
        if (isDoubleTapping) {
            delay(DOUBLE_TAP_DELAY)
            isDoubleTapping = false
            visibility = false
        }
    }

    // Material's motion roles in place of DTPV's animationDuration (650 ms, the circle) and cycleDuration (750 ms, the
    // triangles in five steps): the fades and the triangles' steps are effects, the circle's growth is spatial.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#fastEffectsSpec
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#defaultSpatialSpec
    val fastEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val defaultSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    // CircleClipTapView.resetAnimation: the circle's valueAnimator ends and starts again from the new tap, 0 to 1.
    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/views/CircleClipTapView.kt#resetAnimation
    // An Animatable run from a LaunchedEffect, as androidx's sample does:
    // https://github.com/androidx/androidx/blob/androidx-main/compose/animation/animation-core/samples/src/main/java/androidx/compose/animation/core/samples/AnimatableSamples.kt#AnimatableFadeIn
    // not ported: AnimatableFadeIn (platform: sample only shows usage), fadeIn (platform: the overlay fades by AnimatedVisibility)
    val valueAnimator = remember(player) { Animatable(0f) }
    suspend fun resetAnimation() {
        valueAnimator.snapTo(0f)
        valueAnimator.animateTo(1f, defaultSpatialSpec)
    }
    LaunchedEffect(resetAnimation) { if (resetAnimation > 0) resetAnimation() }

    // SecondsView.start: firstAnimator to fifthAnimator, one step each, again and again while the overlay shows.
    // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/views/YouTubeSecondsView.kt#start
    // https://github.com/androidx/androidx/blob/androidx-main/compose/animation/animation-core/samples/src/main/java/androidx/compose/animation/core/samples/AnimatableSamples.kt#AnimatableFadeIn
    // not ported: AnimatableFadeIn (platform: sample only shows usage), fadeIn (platform: the overlay fades by AnimatedVisibility)
    val firstAnimator = remember(player) { Animatable(0f) }
    suspend fun start() {
        while (true) {
            firstAnimator.snapTo(0f)
            for (step in 1..TRIANGLE_STEPS) firstAnimator.animateTo(step.toFloat(), fastEffectsSpec)
        }
    }
    LaunchedEffect(visibility) { if (visibility) start() }

    fun playOrPause() {
        // Util.handlePlayPauseButtonAction: the play action when the play button shows, the pause action otherwise
        handlePlayPauseButtonAction(player)
        touches++
    }

    // Brightness (left half) and volume (right half) by a vertical drag, as mpv-android does
    // (MIT, https://github.com/mpv-android/mpv-android at 2540110: app/src/main/java/is/xyz/mpv/TouchGestures.kt for the
    // gesture, MPVActivity.kt onPropertyChange for the two levels). The brightness is the window's, put back to
    // BRIGHTNESS_OVERRIDE_NONE when the player leaves.
    val view = LocalView.current
    val context = LocalContext.current
    val level = remember { LevelDrag() }
    var levelVolume by remember { mutableStateOf(false) }
    var levelValue by remember { mutableFloatStateOf(0f) }
    var levelShown by remember { mutableStateOf(false) }
    var levelHeld by remember { mutableStateOf(false) }
    var levelEnds by remember { mutableIntStateOf(0) }
    val currentMuted by rememberUpdatedState(muted)
    val currentOnMutedChange by rememberUpdatedState(onMutedChange)
    LaunchedEffect(levelHeld, levelEnds) {
        if (!levelHeld && levelShown) {
            delay(LEVEL_BUBBLE_MS)
            levelShown = false
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            level.window?.let { window ->
                val attributes = window.attributes
                attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attributes
            }
        }
    }

    // mpv-android MPVActivity.kt onPropertyChange(PropertyChange.Init): the starting level is cached before it changes.
    fun levelBegin(right: Boolean) {
        level.volume = right
        levelVolume = right
        if (right) {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            level.maxVolume = if (audio.isVolumeFixed) 0 else audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            // A muted film starts from silence: raising it above zero unmutes.
            level.initialVolume = if (currentMuted) 0 else audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            level.lastVolume = -1
            levelValue = if (level.maxVolume > 0) level.initialVolume.toFloat() / level.maxVolume else 0f
            levelShown = level.maxVolume > 0
        } else {
            val window = windowOf(view, context)
            level.window = level.window ?: window
            level.initialBrightness = window?.attributes?.screenBrightness?.takeIf { it >= 0f }
                ?: systemBrightness(context) ?: 0.5f
            levelValue = level.initialBrightness
            levelShown = window != null
        }
        levelHeld = true
    }

    // mpv-android MPVActivity.kt onPropertyChange(PropertyChange.Volume / Bright): [diff] is the drag so far scaled by the
    // screen height (TouchGestures.processMovement), times CONTROL_VOLUME_MAX / CONTROL_BRIGHT_MAX.
    fun levelMove(diff: Float) {
        if (level.volume) {
            if (level.maxVolume == 0) return
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val volume = (level.initialVolume + (diff * CONTROL_VOLUME_MAX * level.maxVolume).toInt()).coerceIn(0, level.maxVolume)
            if (volume != level.lastVolume) {
                level.lastVolume = volume
                if (volume > 0 && currentMuted) currentOnMutedChange(false)
                if (volume > 0 || !currentMuted) audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
            }
            levelValue = volume.toFloat() / level.maxVolume
        } else {
            val window = level.window ?: return
            val brightness = (level.initialBrightness + diff * CONTROL_BRIGHT_MAX).coerceIn(0f, 1f)
            val attributes = window.attributes
            attributes.screenBrightness = brightness
            window.attributes = attributes
            levelValue = brightness
        }
    }

    // mpv-android MPVActivity.kt onPropertyChange(PropertyChange.Finalize): the gesture text goes when the finger lifts.
    fun levelEnd() {
        levelHeld = false
        levelEnds++
    }

    // The lift, a small component's move: MotionScheme.expressive()'s fastSpatialSpec.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    // not ported: expressive (platform: the app's theme supplies it)
    val levelLift = animateDpAsState(
        if (shown) (-96).dp else 0.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "levelLift"
    )
    val fastSpatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    Box(modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (look != null) Modifier.glassSource(backdrop, look) else Modifier)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            key(player) {
                AndroidView(
                    factory = { context -> TextureView(context).also(player::setVideoTextureView) },
                    onRelease = player::clearVideoTextureView,
                    modifier = if (ratio > 0f) Modifier.aspectRatio(ratio) else Modifier.fillMaxSize()
                )
            }
        }

        // It does nothing, so no pane: plain text with a soft shadow. It comes and goes by AnimatedVisibility
        // (https://github.com/androidx/androidx/blob/androidx-main/compose/animation/animation/samples/src/main/java/androidx/compose/animation/samples/AnimatedVisibilitySamples.kt#AnimatedVisibilityWithBooleanVisibleParamNoReceiver).
        AnimatedVisibility(
            visible = failed,
            // PlayerControlViewLayoutManager's fades, linear over 250 ms.
            // https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#L36-L37
            enter = fadeIn(tween(DURATION_FOR_SHOWING_ANIMATION_MS, easing = LinearEasing)),
            // https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#L36-L37
            exit = fadeOut(tween(DURATION_FOR_HIDING_ANIMATION_MS, easing = LinearEasing)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Text(
                "Can't play this video",
                style = MaterialTheme.typography.titleMedium.overVideo(),
                // Over the black ground: the night of the scheme, as the double tap's mark (onDarkGround).
                color = MaterialTheme.colorScheme.onDarkGround().onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 48.dp, vertical = 40.dp)
            )
        }
        if (failed) return@Box

        if (!controls) return@Box

        // A tap on the picture, and the click action of TalkBack, show the controls or hide them.
        // https://github.com/androidx/media/blob/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerView.java#toggleControllerVisibility
        // not ported: useController (platform: the layer exists only when controls is true)
        fun toggleControllerVisibility() {
            val controllerHideOnTouch = true
            if (isDoubleTapping) return
            if (!shown) {
                shown = true
            } else if (controllerHideOnTouch) {
                shown = false
            }
            menu = false
            touches++
        }

        Box(
            Modifier
                .fillMaxSize()
                // PlayerView.updateContentDescription: "Hide player controls" while they are fully shown, "Show player
                // controls" otherwise (Media3's strings exo_controls_hide and exo_controls_show, res/values/strings.xml).
                // https://github.com/androidx/media/blob/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerView.java#updateContentDescription
                .semantics {
                    contentDescription = if (shown) "Hide player controls" else "Show player controls"
                    onClick {
                        toggleControllerVisibility()
                        true
                    }
                }
                // DoubleTapGestureListener.onSingleTapUp: a tap in the mode, seen at its up, is a progress. GestureDetector's
                // onSingleTapUp is a tap, never a drag or a long press: the pointer stays within the touch slop and comes up
                // before the long press timeout. Seen on the Initial pass, as waitForUpOrCancellation does, so the touch
                // stays the detector's below. (onDown only calls onDoubleTapProgressDown, which is empty.)
                // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/DoubleTapPlayerView.kt#DoubleTapGestureListener
                .pointerInput(player) {
                    awaitEachGesture {
                        val e = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var isTap = true
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == e.id } ?: break
                            if (event.changes.count { it.pressed } > 1 ||
                                (change.position - e.position).getDistance() > viewConfiguration.touchSlop ||
                                change.uptimeMillis - e.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                            ) isTap = false
                            if (!change.pressed && isTap && isDoubleTapping) {
                                onDoubleTapProgressUp(change.position, size.width.toFloat())
                            }
                        } while (change.pressed)
                    }
                }
                .pointerInput(player) {
                    // DoubleTapPlayerView's gesture listener: onTap is GestureDetector's onSingleTapConfirmed (ignored in the
                    // mode), onDoubleTap its onDoubleTap.
                    detectTapGestures(
                        onTap = { toggleControllerVisibility() },
                        onDoubleTap = { at ->
                            if (!isDoubleTapping) {
                                keepInDoubleTapMode()
                                onDoubleTapStarted(at.x, size.width.toFloat())
                                onDoubleTapProgressUp(at, size.width.toFloat())
                            }
                        }
                    )
                }
                // After the tap detector so it sees the events first: a drag taken here is consumed, which cancels the
                // tap and keeps the viewer's pager and swipe down to close (the frame's draggable) from starting.
                // mpv-android TouchGestures.onTouchEvent / processMovement: the dead zone at the top and bottom, the side
                // of the first touch, a horizontal move past the trigger is left alone, a vertical one is taken. The
                // trigger is Compose's touch slop, not mpv's 1/30 of the screen, so no parent claims the drag before us.
                .pointerInput(player) {
                    val trigger = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        val height = size.height.toFloat()
                        if (width < 1f || height < 1f) return@awaitEachGesture
                        if (down.position.y < height * DEADZONE_PERCENT / 100f ||
                            down.position.y > height * (100 - DEADZONE_PERCENT) / 100f
                        ) return@awaitEachGesture
                        var taken = false
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!taken && (change.isConsumed || event.changes.count { it.pressed } > 1)) break
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!taken) {
                                if (abs(dx) > trigger) break
                                if (abs(dy) > trigger) {
                                    taken = true
                                    levelBegin(down.position.x > width / 2f)
                                }
                            }
                            if (taken) {
                                levelMove(-dy / height)
                                change.consume()
                            }
                        } while (change.pressed)
                        if (taken) levelEnd()
                    }
                }
        )

        CompositionLocalProvider(LocalGlassBackdrop provides backdrop.takeIf { look != null }) {
            // The mark of the double tap: the tapped half, its arc, the circle from the tap, the triangles and the seconds.
            AnimatedVisibility(
                visible = visibility,
                enter = fadeIn(fastEffectsSpec),
                exit = fadeOut(fastEffectsSpec),
                modifier = Modifier.fillMaxSize()
            ) {
                // YouTubeOverlay: the circle_clip_tap_view and the seconds_view, in the night of the scheme (the mark sits
                // over the film). The wash is dark and translucent, the tap circle light; the seconds view is a polite live
                // region for TalkBack.
                // https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/res/layout/yt_overlay.xml
                val scheme = MaterialTheme.colorScheme
                val night = remember(scheme) { scheme.onDarkGround() }
                val circleBackgroundColor = night.scrim.copy(alpha = 0.4f)
                val circleColor = night.onSurface.copy(alpha = 0.12f)
                SimpleBox(
                    isForward = isForward,
                    circleClipTapView = Modifier.drawBehind {
                        onDraw(!isForward, valueAnimator.value, posX, posY, circleBackgroundColor, circleColor)
                    },
                    secondsView = Modifier.semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = quick_seek_x_second(seconds) + if (isForward) " forward" else " back"
                    }
                ) {
                    SimpleAlignInColumn(this, isForward, seconds, night) { firstAnimator.value }
                }
            }

            // The level while the finger drags brightness or volume, and a moment after (mpv-android's gestureTextView,
            // res/layout/player.xml: centred over the film, hidden at Finalize). Above the play buttons when they show.
            AnimatedVisibility(
                visible = levelShown,
                // PlayerControlViewLayoutManager's fades, linear over 250 ms, no scale.
                // https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#L36-L37
                enter = fadeIn(tween(DURATION_FOR_SHOWING_ANIMATION_MS, easing = LinearEasing)),
                exit = fadeOut(tween(DURATION_FOR_HIDING_ANIMATION_MS, easing = LinearEasing)),
                modifier = Modifier
                    .align(Alignment.Center)
                    // The lift when the play buttons show is animated, read in the offset lambda (no recomposition per frame).
                    .offset { IntOffset(0, levelLift.value.roundToPx()) }
            ) {
                // It does nothing, so no pane: the icon, the bar and the level straight on the film, the text with a soft shadow.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Icon(
                        when {
                            !levelVolume -> PlayerIcons.Brightness
                            levelValue <= 0f -> PlayerIcons.VolumeOff
                            else -> PlayerIcons.VolumeOn
                        },
                        contentDescription = if (levelVolume) "Volume" else "Brightness",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                    Box(
                        Modifier
                            .width(120.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(levelValue.coerceIn(0f, 1f))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        "${(levelValue * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.overVideo(),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 44.dp)
                    )
                }
            }

            // PlayerView's exo_buffering sits under the controller, centred (exo_player_view.xml): the controls cover it
            // while they show, and they leave while a film buffers to play (shouldShowControllerIndefinitely).
            // https://github.com/androidx/media/blob/release/libraries/ui/src/main/res/layout/exo_player_view.xml
            BufferingView(state, wantsToPlay, Modifier.align(Alignment.Center))

            AnimatedVisibility(
                visible = shown,
                // The controls' fade, as above.
                // https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#L36-L37
                enter = fadeIn(tween(DURATION_FOR_SHOWING_ANIMATION_MS, easing = LinearEasing)),
                // https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#L36-L37
                exit = fadeOut(tween(DURATION_FOR_HIDING_ANIMATION_MS, easing = LinearEasing)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundGlass(PlayerIcons.Replay10, "Back 10 seconds", 52.dp) {
                        haptics.tick()
                        jump(-JUMP_MS)
                    }
                    RoundGlass(
                        icon = when {
                            ended -> PlayerIcons.Replay
                            shouldShowPlayButton(wantsToPlay, state, suppressionReason, true) -> PlayerIcons.Play
                            else -> PlayerIcons.Pause
                        },
                        label = when {
                            ended -> "Play again"
                            shouldShowPlayButton(wantsToPlay, state, suppressionReason, true) -> "Play"
                            else -> "Pause"
                        },
                        size = 76.dp,
                        accent = true
                    ) {
                        haptics.tick()
                        playOrPause()
                    }
                    RoundGlass(PlayerIcons.Forward10, "Forward 10 seconds", 52.dp) {
                        haptics.tick()
                        jump(JUMP_MS)
                    }
                }
            }

            AnimatedVisibility(
                visible = shown,
                // The bottom bar also goes down by its own height (ofTranslationY), on ObjectAnimator's default interpolator.
                // https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#ofTranslationY
                enter = fadeIn(tween(DURATION_FOR_SHOWING_ANIMATION_MS, easing = LinearEasing)) +
                    slideInVertically(tween(DURATION_FOR_SHOWING_ANIMATION_MS, easing = AccelerateDecelerate)) { it },
                exit = fadeOut(tween(DURATION_FOR_HIDING_ANIMATION_MS, easing = LinearEasing)) +
                    slideOutVertically(tween(DURATION_FOR_HIDING_ANIMATION_MS, easing = AccelerateDecelerate)) { it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    AnimatedVisibility(
                        visible = menu,
                        // Material's menu motion, from the corner of the speed it opens from.
                        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#DropdownMenuContent
                        // not ported: DropdownMenuContent (platform: only its motion, the pane is the player's)
                        enter = fadeIn(fastEffectsSpec) + scaleIn(fastSpatialSpec, initialScale = 0.8f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)),
                        exit = fadeOut(fastEffectsSpec) + scaleOut(fastSpatialSpec, targetScale = 0.8f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f))
                    ) {
                        GlassPane(shape = androidx.compose.material3.ShapeDefaults.ExtraLarge, modifier = Modifier.padding(bottom = 10.dp)) {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                SPEEDS.forEach { choice ->
                                    val chosen = choice == speed
                                    Text(
                                        "${speedLabel(choice)}×",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                                        color = if (chosen) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .clickable(role = Role.Button) {
                                                haptics.tick()
                                                player.setPlaybackSpeed(choice)
                                                menu = false
                                                touches++
                                            }
                                            .padding(horizontal = 26.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                    GlassPane(shape = androidx.compose.material3.ShapeDefaults.ExtraLarge, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            val shownAt = dragging?.let { (it * duration).toLong() } ?: position
                            Text(clock(shownAt), style = MaterialTheme.typography.labelLarge)
                            // The thumb glides linearly over the poll interval instead of stepping every 250 ms; the dragged
                            // value is shown as it is (snap), and held after the release, as the seek's position is set at once.
                            val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                            val thumb by animateFloatAsState(
                                targetValue = dragging ?: fraction,
                                animationSpec = if (dragging != null) snap() else tween(POSITION_EVERY_MS.toInt(), easing = LinearEasing),
                                label = "seekThumb"
                            )
                            Slider(
                                value = thumb,
                                onValueChange = {
                                    dragging = it
                                    touches++
                                },
                                onValueChangeFinished = {
                                    dragging?.let { fraction ->
                                        val target = (fraction * duration).toLong()
                                        player.seekTo(target)
                                        position = target
                                    }
                                    dragging = null
                                    touches++
                                },
                                enabled = duration > 0,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = LocalContentColor.current.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                            )
                            Text(clock(duration), style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${speedLabel(speed)}×",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(start = 10.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClickLabel = "Playback speed") {
                                        haptics.tick()
                                        menu = !menu
                                        touches++
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClickLabel = if (muted) "Turn sound on" else "Mute") {
                                        haptics.tick()
                                        onMutedChange(!muted)
                                        touches++
                                    }
                            ) {
                                Icon(
                                    if (muted) PlayerIcons.VolumeOff else PlayerIcons.VolumeOn,
                                    contentDescription = if (muted) "Sound off" else "Sound on",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The viewer's colours. A picture or a film is looked at on black, so the
 * night of the same Material You scheme is used whatever the hour, and the
 * glass is made from it: light text and accent on dark panes, as a player is
 * expected to look, instead of light panes greyed by the black around them.
 */
@Composable
fun DarkGround(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val night = remember(scheme) { scheme.onDarkGround() }
    // The page's quiet glass goes on in the player (Haze's materials, https://github.com/chrisbanes/haze/blob/main/haze-materials/src/commonMain/kotlin/dev/chrisbanes/haze/blur/materials/HazeMaterials.kt;
    // the long press menu's pane, dialogGlass; the user, 2026-11-01).
    val look = rememberGlassLook(night, enabled = LocalGlass.current != null, quiet = LocalGlass.current?.quiet == true, liquidZones = LocalGlass.current?.liquidZones == true)
    MaterialTheme(colorScheme = night) {
        CompositionLocalProvider(LocalGlass provides look, content = content)
    }
}

/**
 * The controls stay when the state is IDLE or ENDED or the player is not to play (controllerAutoShow always on).
 * https://github.com/androidx/media/blob/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerView.java#shouldShowControllerIndefinitely
 * not ported: player null and COMMAND_GET_TIMELINE with getCurrentTimeline (platform: the player is never null here and
 * an empty timeline is IDLE)
 */
internal fun shouldShowControllerIndefinitely(playbackState: Int, playWhenReady: Boolean): Boolean {
    val controllerAutoShow = true
    return controllerAutoShow &&
        (playbackState == Player.STATE_IDLE ||
            playbackState == Player.STATE_ENDED ||
            !playWhenReady)
}

/**
 * Whether the centre button is a play button (else a pause button).
 * https://github.com/androidx/media/blob/release/libraries/common/src/main/java/androidx/media3/common/util/Util.java#shouldShowPlayButton
 * not ported: player null (platform: the player is never null here)
 */
internal fun shouldShowPlayButton(player: Player, shouldShowPlayIfSuppressed: Boolean = true): Boolean =
    shouldShowPlayButton(player.playWhenReady, player.playbackState, player.playbackSuppressionReason, shouldShowPlayIfSuppressed)

internal fun shouldShowPlayButton(
    playWhenReady: Boolean,
    playbackState: Int,
    playbackSuppressionReason: Int,
    shouldShowPlayIfSuppressed: Boolean
): Boolean =
    !playWhenReady ||
        playbackState == Player.STATE_IDLE ||
        playbackState == Player.STATE_ENDED ||
        (shouldShowPlayIfSuppressed &&
            playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_SCRUBBING)

/**
 * The play button's action: prepare when idle, back to the start when ended, then play.
 * https://github.com/androidx/media/blob/release/libraries/common/src/main/java/androidx/media3/common/util/Util.java#handlePlayButtonAction
 */
internal fun handlePlayButtonAction(player: Player): Boolean {
    val state = player.playbackState
    var methodTriggered = false
    if (state == Player.STATE_IDLE && player.isCommandAvailable(Player.COMMAND_PREPARE)) {
        player.prepare()
        methodTriggered = true
    } else if (state == Player.STATE_ENDED && player.isCommandAvailable(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)) {
        player.seekToDefaultPosition()
        methodTriggered = true
    }
    if (player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)) {
        player.play()
        methodTriggered = true
    }
    return methodTriggered
}

/**
 * The pause button's action.
 * https://github.com/androidx/media/blob/release/libraries/common/src/main/java/androidx/media3/common/util/Util.java#handlePauseButtonAction
 */
internal fun handlePauseButtonAction(player: Player): Boolean {
    if (player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)) {
        player.pause()
        return true
    }
    return false
}

/**
 * The centre button's action: the play action when the play button shows, else the pause action.
 * https://github.com/androidx/media/blob/release/libraries/common/src/main/java/androidx/media3/common/util/Util.java#handlePlayPauseButtonAction
 */
internal fun handlePlayPauseButtonAction(player: Player, playIfSuppressed: Boolean = true): Boolean =
    if (shouldShowPlayButton(player, playIfSuppressed)) handlePlayButtonAction(player) else handlePauseButtonAction(player)

/**
 * PlayerView.updateBuffering with SHOW_BUFFERING_WHEN_PLAYING: the spinner shows when the state is STATE_BUFFERING and
 * playWhenReady. The bufferingView is the app's LoadingMark at the size of the centre Play button.
 * https://github.com/androidx/media/blob/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerView.java#updateBuffering
 */
@Composable
internal fun BufferingView(playbackState: Int, playWhenReady: Boolean, modifier: Modifier = Modifier) {
    val showBuffering = SHOW_BUFFERING_WHEN_PLAYING
    val showBufferingSpinner =
        playbackState == Player.STATE_BUFFERING &&
            (showBuffering == SHOW_BUFFERING_ALWAYS || (showBuffering == SHOW_BUFFERING_WHEN_PLAYING && playWhenReady))
    if (showBufferingSpinner) LoadingMark(modifier.testTag(BUFFERING_VIEW_TAG), size = 76.dp)
}

internal const val BUFFERING_VIEW_TAG = "exo_buffering"
private const val SHOW_BUFFERING_NEVER = 0
private const val SHOW_BUFFERING_WHEN_PLAYING = 1
private const val SHOW_BUFFERING_ALWAYS = 2

/**
 * The screen stays on while a film plays and only then: mpv-android clears FLAG_KEEP_SCREEN_ON when paused and adds
 * it otherwise. Here the host view's flag, put back to what it was on dispose.
 * https://github.com/mpv-android/mpv-android/blob/master/app/src/main/java/is/xyz/mpv/MPVActivity.kt#L1722-L1731
 * not ported: updatePiPParams (platform: no picture in picture here)
 * not ported: ic_play_arrow_black_24dp, ic_pause_black_24dp (in GlassVideo.kt.tpl#GlassVideo)
 */
@Composable
internal fun UpdatePlaybackStatus(paused: Boolean) {
    val window = LocalView.current
    val FLAG_KEEP_SCREEN_ON = true
    fun clearFlags(flags: Boolean) { if (flags) window.keepScreenOn = false }
    fun addFlags(flags: Boolean) { if (flags) window.keepScreenOn = true }
    DisposableEffect(window, paused) {
        val keepScreenOnBefore = window.keepScreenOn
        if (paused) {
            clearFlags(FLAG_KEEP_SCREEN_ON)
        } else {
            addFlags(FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window.keepScreenOn = keepScreenOnBefore }
    }
}

/** A day scheme turned to its night through its own inverse roles; a night one as it is. */
private fun ColorScheme.onDarkGround(): ColorScheme =
    if (background.luminance() < 0.5f) {
        this
    } else {
        copy(
            primary = inversePrimary,
            onPrimary = onPrimaryContainer,
            primaryContainer = onPrimaryContainer,
            onPrimaryContainer = primaryContainer,
            secondaryContainer = onSecondaryContainer,
            onSecondaryContainer = secondaryContainer,
            background = inverseSurface,
            onBackground = inverseOnSurface,
            surface = inverseSurface,
            onSurface = inverseOnSurface,
            onSurfaceVariant = inverseOnSurface.copy(alpha = 0.8f),
            surfaceContainerLowest = inverseSurface,
            surfaceContainerLow = inverseSurface,
            surfaceContainer = inverseSurface,
            surfaceContainerHigh = inverseSurface,
            surfaceContainerHighest = inverseSurface,
            inverseSurface = surface,
            inverseOnSurface = onSurface,
            inversePrimary = primary
        )
    }

// CircleClipTapView.updatePathShape: the half of the screen clipped by an arc, on the left for a rewind, on the right for a
// forward. arcSize is the dp of the file's own default, 80.
// https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/views/CircleClipTapView.kt#updatePathShape
private fun DrawScope.updatePathShape(isLeft: Boolean): Path {
    val widthPx = size.width
    val heightPx = size.height
    val arcSize = ARC_SIZE_DP.dp.toPx()
    val halfWidth = widthPx * 0.5f

    val shapePath = Path()
    val w = if (isLeft) 0f else widthPx
    val f = if (isLeft) 1 else -1

    shapePath.moveTo(w, 0f)
    shapePath.lineTo(f * (halfWidth - arcSize) + w, 0f)
    shapePath.quadraticTo(f * (halfWidth + arcSize) + w, heightPx / 2, f * (halfWidth - arcSize) + w, heightPx)
    shapePath.lineTo(w, heightPx)

    shapePath.close()
    return shapePath
}

// CircleClipTapView.invalidateWithCurrentRadius: the circle's radius from minRadius to maxRadius as the factor goes 0 to 1.
// https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/views/CircleClipTapView.kt#invalidateWithCurrentRadius
private fun DrawScope.invalidateWithCurrentRadius(factor: Float): Float {
    val minRadius = MIN_RADIUS_DP.dp.toPx()
    val maxRadius = MAX_RADIUS_DP.dp.toPx()
    return minRadius + ((maxRadius - minRadius) * factor)
}

// CircleClipTapView.onDraw: the background clipped to the shape, then the circle at the tap, of currentRadius.
// https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/views/CircleClipTapView.kt#onDraw
// not ported: backgroundPaint, circlePaint (platform: Compose draws with colours)
private fun DrawScope.onDraw(isLeft: Boolean, factor: Float, cX: Float, cY: Float, circleBackgroundColor: Color, circleColor: Color) {
    val shapePath = updatePathShape(isLeft)
    val currentRadius = invalidateWithCurrentRadius(factor)

    // Background
    clipPath(shapePath) {
        drawPath(shapePath, circleBackgroundColor)

        // Circle
        drawCircle(circleColor, currentRadius, Offset(cX, cY))
    }
}

// plurals.xml quick_seek_x_second in English: one is "%d second", other and many "%d seconds". A template cannot add an
// app resource, so the plural is written here.
// https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/res/values/plurals.xml
private fun quick_seek_x_second(quantity: Int): String = if (quantity == 1) "$quantity second" else "$quantity seconds"

// YouTubeSecondsView's five animators on one clock [t] from 0 to 5, a unit each: firstAnimator lights icon1, secondAnimator
// icon2, thirdAnimator icon3 while icon1 goes out (icon1.alpha = 1f - icon3.alpha), fourthAnimator puts icon2 out and
// fifthAnimator icon3. Each stage's doOnStart sets the alphas it begins with.
// https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/java/com/github/vkay94/dtpv/youtube/views/YouTubeSecondsView.kt#firstAnimator
private fun iconAlpha(icon: Int, t: Float): Float {
    val firstAnimator = t.toInt().coerceIn(0, TRIANGLE_STEPS - 1)
    val animatedValue = t.coerceIn(0f, TRIANGLE_STEPS.toFloat()) - firstAnimator
    val icons = when (firstAnimator) {
        0 -> floatArrayOf(animatedValue, 0f, 0f)
        1 -> floatArrayOf(1f, animatedValue, 0f)
        2 -> floatArrayOf(1f - animatedValue, 1f, animatedValue)
        3 -> floatArrayOf(0f, 1f - animatedValue, 1f)
        else -> floatArrayOf(0f, 0f, 1f - animatedValue)
    }
    return icons[icon].coerceIn(0f, 1f)
}

/**
 * The overlay of a double tap, yt_overlay.xml: a root_constraint_layout over the whole video, the circle_clip_tap_view in it
 * and the seconds_view 50 % wide at the start (a rewind) or the end (a forward), centred in the video's height
 * https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/res/layout/yt_overlay.xml
 * The boxes aligned in a box, as androidx's sample does:
 * https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/samples/src/main/java/androidx/compose/foundation/layout/samples/BoxSample.kt#SimpleBox
 * [circleClipTapView] and [secondsView] are the modifiers of the two views (the circle's drawing, the live region).
 */
@Composable
private fun SimpleBox(isForward: Boolean, circleClipTapView: Modifier, secondsView: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box {
        Box(Modifier.fillMaxSize().then(circleClipTapView))
        Column(
            Modifier
                .align(if (isForward) Alignment.CenterEnd else Alignment.CenterStart)
                .fillMaxWidth(0.5f)
                .then(secondsView),
            content = content
        )
    }
}

/**
 * yt_seconds_view.xml: the triangle_container with icon_1, icon_2 and icon_3 over tv_seconds, the container turned 180
 * degrees for a rewind (SecondsView.isForward), the three aligned in a column as androidx's sample does:
 * https://github.com/vkay94/DoubleTapPlayerView/blob/master/doubletapplayerview/src/main/res/layout/yt_seconds_view.xml
 * https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/samples/src/main/java/androidx/compose/foundation/layout/samples/ColumnSample.kt#SimpleAlignInColumn
 * It sits over the film, so it is always in the night of the scheme (onDarkGround), never onSurface by day.
 */
@Composable
private fun SimpleAlignInColumn(scope: ColumnScope, isForward: Boolean, seconds: Int, night: ColorScheme, step: () -> Float) {
    with(scope) {
        Row(Modifier.align(Alignment.CenterHorizontally).graphicsLayer { rotationZ = if (isForward) 0f else 180f }) {
            for (icon in 0 until 3) {
                Icon(
                    PlayerIcons.Play,
                    contentDescription = null,
                    tint = night.onSurface,
                    modifier = Modifier.size(24.dp).graphicsLayer { alpha = iconAlpha(icon, step()) }
                )
            }
        }
        Text(
            quick_seek_x_second(seconds),
            style = MaterialTheme.typography.labelLarge.overVideo(),
            color = night.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(4.dp)
        )
    }
}

/** A round pane of glass with one icon, pressed in when touched. */
@Composable
private fun RoundGlass(icon: ImageVector, label: String, size: Dp, accent: Boolean = false, onClick: () -> Unit) {
    GlassPane(shape = CircleShape, accent = accent, onClick = onClick, modifier = Modifier.size(size)) {
        // Play, pause and replay fade into one another instead of swapping in a frame.
        Crossfade(targetState = icon, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "roundGlassIcon") { shownIcon ->
            Icon(shownIcon, contentDescription = label, modifier = Modifier.size(size * 0.46f))
        }
    }
}

/**
 * A pane of the player's glass: the picture bent and frosted under it, so
 * its text stays readable on any frame. Without glass, a plain zone.
 */
@Composable
private fun GlassPane(
    shape: Shape,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val look = LocalGlass.current
    val backdrop = LocalGlassBackdrop.current
    val scheme = MaterialTheme.colorScheme
    val color = if (accent) scheme.onPrimaryContainer else scheme.onSurface
    val presses = remember { MutableInteractionSource() }
    val pressed by presses.collectIsPressedAsState()
    // A press, as RoundAction's: MotionScheme.expressive()'s fastSpatialSpec.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    // not ported: expressive (platform: the app's theme supplies it)
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    CompositionLocalProvider(LocalContentColor provides color) {
        Box(
            contentAlignment = Alignment.Center,
            content = content,
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .then(
                    if (look != null && backdrop != null) {
                        // A film can be bright: the body dark and dense, light icons on it,
                        // as Media3's PlayerControlView and the big players draw theirs.
                        Modifier.glassFloating(
                            backdrop, shape, look,
                            tint = if (accent) scheme.primaryContainer.copy(alpha = 0.9f)
                                else scheme.surfaceContainerLowest.copy(alpha = 0.6f),
                            lens = 1.3f
                        )
                    } else {
                        Modifier.background(if (accent) scheme.primaryContainer else scheme.surfaceContainerHigh.copy(alpha = 0.92f), shape)
                    }
                )
                .then(
                    if (onClick != null) {
                        Modifier.clickable(interactionSource = presses, indication = null, role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    }
                )
        )
    }
}

private fun clock(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

private fun speedLabel(speed: Float): String =
    if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().trimEnd('0')

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private const val HIDE_AFTER_MS = 3_000L
// https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#L36-L37
private const val DURATION_FOR_HIDING_ANIMATION_MS = 250
private const val DURATION_FOR_SHOWING_ANIMATION_MS = 250
// ObjectAnimator's default interpolator, which ofTranslationY runs on.
// https://raw.githubusercontent.com/androidx/media/release/libraries/ui/src/main/java/androidx/media3/ui/PlayerControlViewLayoutManager.java#ofTranslationY
private val AccelerateDecelerate = Easing { android.view.animation.AccelerateDecelerateInterpolator().getInterpolation(it) }
private const val POSITION_EVERY_MS = 250L
private const val JUMP_MS = 10_000L

/**
 * A text that does nothing sits straight on the film, no pane (a pane means a tap): a soft shadow keeps it readable
 * over any picture. Compose's TextStyle shadow, https://developer.android.com/develop/ui/compose/text/style-text#add-shadow
 */
private fun TextStyle.overVideo(): TextStyle =
    copy(shadow = Shadow(color = Color.Black.copy(alpha = 0.5f), offset = Offset(0f, 2f), blurRadius = 8f))

// DoubleTapPlayerView's doubleTapDelay (a gesture timeout, not an animation) and YouTubeOverlay's seekSeconds, CircleClipTapView's
// minRadius, maxRadius and arcSize, the five steps of SecondsView.
private const val DOUBLE_TAP_DELAY = 650L
private const val SEEK_SECONDS = 10
private const val TRIANGLE_STEPS = 5
private const val ARC_SIZE_DP = 80
private const val MIN_RADIUS_DP = 30
private const val MAX_RADIUS_DP = 400

// mpv-android (MIT, https://github.com/mpv-android/mpv-android at 2540110), TouchGestures.kt companion: CONTROL_VOLUME_MAX
// and CONTROL_BRIGHT_MAX (a drag of the screen's whole height moves the level 1.5 times its range, so the start need not
// be the bottom), DEADZONE (percent of the height at the top and bottom left alone, for the status bar). LEVEL_BUBBLE_MS
// is how long the level stays after the finger lifts.
private const val CONTROL_VOLUME_MAX = 1.5f
private const val CONTROL_BRIGHT_MAX = 1.5f
private const val DEADZONE_PERCENT = 5
private const val LEVEL_BUBBLE_MS = 700L

// What one level drag holds: mpv-android (MIT, https://github.com/mpv-android/mpv-android at 2540110),
// app/src/main/java/is/xyz/mpv/MPVActivity.kt fields initialBright, initialVolume, maxVolume.
private class LevelDrag {
    var volume = false
    var window: Window? = null
    var initialBrightness = 0f
    var initialVolume = 0
    var maxVolume = 0
    var lastVolume = -1
}

// mpv-android (MIT, https://github.com/mpv-android/mpv-android at 2540110), app/src/main/java/is/xyz/mpv/Utils.kt
// getScreenBrightness: without a brightness of its own the window starts from the system setting (as there, not with
// auto-brightness).
private fun systemBrightness(context: Context): Float? = try {
    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
} catch (e: Settings.SettingNotFoundException) {
    null
}

/** Material icons (Apache 2.0), from google/material-design-icons, 24 dp grid. */
private object PlayerIcons {
    val Play by lazy { build("M8 5v14l11-7z") }
    val Pause by lazy { build("M6 19h4V5H6v14zm8-14v14h4V5h-4z") }
    val Replay by lazy { build("M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8z") }
    val Replay10 by lazy {
        build(
            "M11.99,5V1l-5,5l5,5V7c3.31,0,6,2.69,6,6s-2.69,6-6,6s-6-2.69-6-6h-2c0,4.42,3.58,8,8,8s8-3.58,8-8S16.41,5,11.99,5z",
            "M10.89,16h-0.85v-3.26l-1.01,0.31v-0.69l1.77-0.63h0.09V16z",
            "M15.17,14.24c0,0.32-0.03,0.6-0.1,0.82s-0.17,0.42-0.29,0.57s-0.28,0.26-0.45,0.33s-0.37,0.1-0.59,0.1 " +
                "s-0.41-0.03-0.59-0.1s-0.33-0.18-0.46-0.33s-0.23-0.34-0.3-0.57s-0.11-0.5-0.11-0.82V13.5c0-0.32,0.03-0.6,0.1-0.82 " +
                "s0.17-0.42,0.29-0.57s0.28-0.26,0.45-0.33s0.37-0.1,0.59-0.1s0.41,0.03,0.59,0.1c0.18,0.07,0.33,0.18,0.46,0.33 " +
                "s0.23,0.34,0.3,0.57s0.11,0.5,0.11,0.82V14.24z M14.32,13.38c0-0.19-0.01-0.35-0.04-0.48s-0.07-0.23-0.12-0.31 " +
                "s-0.11-0.14-0.19-0.17s-0.16-0.05-0.25-0.05s-0.18,0.02-0.25,0.05s-0.14,0.09-0.19,0.17s-0.09,0.18-0.12,0.31 " +
                "s-0.04,0.29-0.04,0.48v0.97c0,0.19,0.01,0.35,0.04,0.48s0.07,0.24,0.12,0.32s0.11,0.14,0.19,0.17s0.16,0.05,0.25,0.05 " +
                "s0.18-0.02,0.25-0.05s0.14-0.09,0.19-0.17s0.09-0.19,0.11-0.32s0.04-0.29,0.04-0.48V13.38z"
        )
    }
    val Forward10 by lazy {
        build(
            "M18,13c0,3.31-2.69,6-6,6s-6-2.69-6-6s2.69-6,6-6v4l5-5l-5-5v4c-4.42,0-8,3.58-8,8c0,4.42,3.58,8,8,8s8-3.58,8-8H18z",
            "M12.25,13.44v0.74c0,1.9,1.31,1.82,1.44,1.82c0.14,0,1.44,0.09,1.44-1.82v-0.74c0-1.9-1.31-1.82-1.44-1.82 " +
                "C13.55,11.62,12.25,11.53,12.25,13.44z M14.29,13.32v0.97c0,0.77-0.21,1.03-0.59,1.03c-0.38,0-0.6-0.26-0.6-1.03v-0.97 " +
                "c0-0.75,0.22-1.01,0.59-1.01C14.07,12.3,14.29,12.57,14.29,13.32z",
            // The "1", a polygon in the source file.
            "M10.86,15.94L10.86,11.67L10.77,11.67L9,12.3L9,12.99L10.01,12.68L10.01,15.94z"
        )
    }
    // google/material-design-icons at 49d4db3, src/device/brightness_medium/materialicons/24px.svg
    val Brightness by lazy {
        build("M20 15.31L23.31 12 20 8.69V4h-4.69L12 .69 8.69 4H4v4.69L.69 12 4 15.31V20h4.69L12 23.31 15.31 20H20v-4.69zM12 18V6c3.31 0 6 2.69 6 6s-2.69 6-6 6z")
    }
    val VolumeOn by lazy {
        build("M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z")
    }
    val VolumeOff by lazy {
        build("M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z")
    }

    private fun build(vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        paths.forEach { builder.addPath(PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) }
        return builder.build()
    }
}
