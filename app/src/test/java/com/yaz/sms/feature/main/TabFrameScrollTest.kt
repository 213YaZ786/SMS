package com.yaz.sms.feature.main

// TabFrame's top and the finger (requests.md point 40): one swipe from the very top scrolls the list as far as Material's own
// enterAlwaysScrollBehavior does, the top comes back with the list at its top (a swipe back, a jump), a short drag at the top
// that slid it part way gives it back on release, and pinTop keeps it. The list is a LazyColumn under the behaviour's nested
// scroll, swiped by the finger, as Material's AppBarTest does it; the top's place is read from its Settings button.
// Koin started with the app's module (TabFrame's setup card reads the settings), as ListTopScreenshotTest starts it.
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import com.yaz.sms.ui.theme.AppTheme
import kotlin.math.abs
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LazyListTag = "lazyList"

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class TabFrameScrollTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListTopScreenshotTest.kt#startKoinOnce
    @Before
    fun startKoinOnce() {
        startKoin {
            androidContext(rule.activity.applicationContext)
            modules(appModule)
        }
    }

    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListTopScreenshotTest.kt#stopKoinAgain
    @After
    fun stopKoinAgain() = stopKoin()

    private lateinit var state: LazyListState

    // The list of AppBarTest's enterAlways test, tagged, under the top's padding: a thousand rows, so a fling never reaches its end.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Composable
    private fun Items(paddingValues: PaddingValues) {
        LazyColumn(modifier = Modifier.fillMaxSize().testTag(LazyListTag), state = state, contentPadding = paddingValues) {
            items(1000) { i -> BasicText("Item $i", Modifier.fillMaxWidth().height(40.dp)) }
        }
    }

    // TabFrame as ConversationsScreen calls it: the list's own state as its scroll, pinTop while a selection or the search holds it.
    private fun setTabFrame(pinTop: Boolean = false) {
        rule.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                state = rememberLazyListState()
                TabFrame(title = null, onOpenSettings = {}, scroll = state, pinTop = pinTop) { paddingValues -> Items(paddingValues) }
            }
        }
        rule.waitForIdle()
    }

    // Material's enterAlwaysScrollBehavior alone, as AppBarTest sets it on its LazyColumn, its top as tall as TabFrame's.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @OptIn(ExperimentalMaterial3Api::class)
    private fun setEnterAlways(appBarHeightPx: Float) {
        rule.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                state = rememberLazyListState()
                val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState(initialHeightOffsetLimit = -appBarHeightPx))
                val top = with(LocalDensity.current) { appBarHeightPx.toDp() }
                Box(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) { Items(PaddingValues(top = top)) }
            }
        }
        rule.waitForIdle()
    }

    // The top's place: its Settings button, moved with it by TabFrame's translationY.
    private fun settingsBounds() =
        rule.onAllNodesWithContentDescription("Settings").onFirst().fetchSemanticsNode().boundsInRoot

    // The top's height with the status bar: the first row's top at rest (FloatingFrame's padding).
    private fun appBarHeightPx() = rule.onNodeWithText("Item 0").fetchSemanticsNode().boundsInRoot.top

    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Test
    fun oneSwipeFromTheTopScrollsAsFarAsEnterAlways() {
        setTabFrame()
        val appBarHeightPx = appBarHeightPx()
        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        val tabFrame = state.firstVisibleItemIndex
        val boundsAfter = settingsBounds()

        setEnterAlways(appBarHeightPx)
        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        val enterAlways = state.firstVisibleItemIndex

        assertTrue("TabFrame scrolled $tabFrame rows, enterAlways $enterAlways", enterAlways > 0 && abs(tabFrame - enterAlways) <= 1)
        assertTrue("the top still shows, its Settings at ${boundsAfter.bottom}", boundsAfter.bottom <= 1f)
    }

    // A swipe back down to the top, then a jump to the top (the search closed: animateScrollToItem(0)), each with the top gone.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Test
    fun backAtTheTopShowsTheTop() {
        setTabFrame()
        val boundsBefore = settingsBounds()
        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue(settingsBounds().bottom <= 1f)

        repeat(10) {
            if (state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0) {
                rule.onNodeWithTag(LazyListTag).performTouchInput { swipeDown() }
                rule.waitForIdle()
            }
        }
        assertEquals(0, state.firstVisibleItemIndex)
        assertEquals(boundsBefore.top, settingsBounds().top, 0.5f)

        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue(settingsBounds().bottom <= 1f)
        rule.onNodeWithTag(LazyListTag).performScrollToIndex(0)
        rule.waitForIdle()
        assertEquals(boundsBefore.top, settingsBounds().top, 0.5f)
    }

    // A short drag at the top, slow so the list does not fling, that slides the top more than half away and the list not at
    // all: Material's settle takes it to collapsed, the top comes back once the drag is over.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_dragSnapToCollapsed
    @Test
    fun aShortDragAtTheTopComesBackOnRelease() {
        setTabFrame()
        val boundsBefore = settingsBounds()
        val appBarHeightPx = appBarHeightPx()
        rule.onNodeWithTag(LazyListTag).performTouchInput {
            down(Offset(x = centerX, y = centerY))
            repeat(20) { moveBy(Offset(0f, -appBarHeightPx * 0.04f), delayMillis = 50L) }
        }
        rule.waitForIdle()
        val boundsDuring = settingsBounds()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag(LazyListTag).performTouchInput {
            moveBy(Offset.Zero, delayMillis = 300L)
            up()
        }
        // Frame by frame while Material's settle runs (it heads for collapsed): the top is back from the first frame on.
        val frames = (1..40).map { rule.mainClock.advanceTimeByFrame(); settingsBounds().top }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertTrue("the drag slid the top from ${boundsBefore.top} to ${boundsDuring.top} only", boundsBefore.top - boundsDuring.top > appBarHeightPx / 2f)
        assertTrue("the top after release, frame by frame: $frames", frames.all { abs(it - boundsBefore.top) <= 0.5f })
        assertEquals(0, state.firstVisibleItemIndex)
        assertEquals(0, state.firstVisibleItemScrollOffset)
        assertEquals(boundsBefore.top, settingsBounds().top, 0.5f)
    }

    // A selection taken or the search open: the list scrolls, the top stays.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Test
    fun pinTopKeepsTheTop() {
        setTabFrame(pinTop = true)
        val boundsBefore = settingsBounds()
        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue(state.firstVisibleItemIndex > 0)
        assertEquals(boundsBefore.top, settingsBounds().top, 0.5f)
    }
}
