package com.yaz.sms.feature.thread

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import com.yaz.sms.screenshot.ScreenshotBase
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper.shadowMainLooper

/**
 * Requests.md point 55: the microphone turning into Send as the first words are typed, caught mid-way on the theme's
 * springs (MotionScheme.expressive()'s fastSpatialSpec for the scale and the size, fastEffectsSpec for the fade), one
 * frame at a set clock time as the suite proves its motion, drawn by the Composer itself in ScreenshotBase's frame
 * (AppSurface's theme, quiet glass look and ground), on a phone and a tablet, by day and by night. The frame is taken as
 * Roborazzi's recordVideo takes each of its frames: idle first, the main clock held (autoAdvance off), the action done,
 * then the clock stepped (advanceTimeBy), the Robolectric main Looper idled for the same time (idleMainLooperFor),
 * waitForIdle and the capture; the clock given back after (wasAutoAdvance).
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
 * https://raw.githubusercontent.com/takahirom/roborazzi/main/roborazzi/src/main/java/com/github/takahirom/roborazzi/RoboVideoRecording.kt#recordVideo
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the app's own starts the chat engine, none of the screen's business.
@Config(application = Application::class, sdk = [36])
class SendSwapFrameTest : ScreenshotBase() {

    @Before
    fun startKoin() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        compose.mainClock.autoAdvance = true
        stopKoin()
        forgetFileRoots()
    }

    // SendLaterPlaceTest's forgetFileRoots: the composer's camera file leaves this test's folder in FileProvider's static map.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/feature/thread/SendLaterPlaceTest.kt#forgetFileRoots
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    @Test
    fun micTurningIntoSend() = capture("composer_send_swap_mid", interact = {
        // The composer settled with nothing written (the microphone), then the clock held and a word typed: five frames
        // of 16 ms, the swap halfway, both icons on the way.
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNode(hasSetTextAction()).performTextInput("Ok")
        // RoboVideoRecorderScope.delay: frame by frame, the Looper idled after each so the animations' coroutines
        // (posted on the main Looper) start and run with the clock, not only once it has stopped.
        var remainingMillis = DURATION_MILLIS
        while (remainingMillis > 0) {
            val stepMillis = minOf(FRAME_MILLIS, remainingMillis)
            compose.mainClock.advanceTimeBy(stepMillis)
            shadowMainLooper().idleFor(stepMillis, TimeUnit.MILLISECONDS)
            compose.waitForIdle()
            remainingMillis -= stepMillis
        }
        assertTrue("Send is coming", compose.onAllNodesWithContentDescription("Send").fetchSemanticsNodes().isNotEmpty())
        assertTrue(
            "the microphone is going",
            compose.onAllNodesWithContentDescription("Hold to record a voice message").fetchSemanticsNodes().isNotEmpty()
        )
    }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Composer(
                initial = "",
                quote = null,
                onClearQuote = {},
                modifier = Modifier,
                tiles = remember { AttachTilesState() },
                onSend = { _, _, _ -> true }
            )
        }
    }
}

// Five frames of 16 ms: the words land in the first two, the swap starts in the third and is halfway at the fifth (the
// mic fading under Send, both near half their size, as frames stepped one by one showed).
private const val FRAME_MILLIS = 16L
private const val DURATION_MILLIS = 80L
