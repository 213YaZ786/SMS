package com.yaz.sms.feature.main

// TabFrame's top and the finger (requests.md points 40 and 43): one swipe from the very top scrolls the list as far as
// Material's own enterAlwaysScrollBehavior does, the top comes back with the list at its top (a swipe back, a jump), a short
// drag at the top that slid it part way gives it back on release, and pinTop keeps it. A drag from the top moves the list's
// first row with the top, by the finger's travel, in the same layout pass (the top's height is its full height plus
// heightOffset, so FloatingFrame's padding follows it). The list is a LazyColumn under the behaviour's nested scroll, swiped by
// the finger, as Material's AppBarTest does it; the top's place is read from its Settings button, slid with it (its position,
// unclipped), what shows of it from the same button's bounds, clipped by the top's own.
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
    // [firstRow] goes on row 0 only (a test that follows it pass by pass). [topOnly]: the padding's top read in composition
    // and nothing else of it, as a screen that takes only the top (ConversationsScreen reads it in composition).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Composable
    private fun Items(paddingValues: PaddingValues, firstRow: Modifier = Modifier, topOnly: Boolean = false) {
        val padding = if (topOnly) PaddingValues(top = paddingValues.calculateTopPadding()) else paddingValues
        LazyColumn(modifier = Modifier.fillMaxSize().testTag(LazyListTag), state = state, contentPadding = padding) {
            items(1000) { i -> BasicText("Item $i", Modifier.fillMaxWidth().height(40.dp).then(if (i == 0) firstRow else Modifier)) }
        }
    }

    // TabFrame as ConversationsScreen calls it: the list's own state as its scroll, pinTop while a selection or the search holds it.
    // [controls] and [firstRow] let a test follow the top and the first row.
    private fun setTabFrame(
        pinTop: Boolean = false,
        controls: (@Composable () -> Unit)? = null,
        firstRow: Modifier = Modifier,
        topOnly: Boolean = false
    ) {
        rule.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                state = rememberLazyListState()
                TabFrame(title = null, onOpenSettings = {}, scroll = state, pinTop = pinTop, controls = controls) { paddingValues ->
                    Items(paddingValues, firstRow, topOnly)
                }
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

    // What shows of the top: its Settings button's bounds, clipped by the top's own (empty once the top is gone).
    private fun settingsBounds() =
        rule.onAllNodesWithContentDescription("Settings").onFirst().fetchSemanticsNode().boundsInRoot

    // The top's place: its Settings button's position, slid with it by TabFrame's layout, unclipped.
    private fun settingsTop() =
        rule.onAllNodesWithContentDescription("Settings").onFirst().fetchSemanticsNode().positionInRoot.y

    // The list's first row, where it is drawn.
    private fun rowTop() = rule.onNodeWithText("Item 0").fetchSemanticsNode().positionInRoot.y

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
        assertTrue("the top still shows, its Settings at $boundsAfter", boundsAfter.height < 1f)
    }

    // A swipe back down to the top, then a jump to the top (the search closed: animateScrollToItem(0)), each with the top gone.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Test
    fun backAtTheTopShowsTheTop() {
        setTabFrame()
        val topBefore = settingsTop()
        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue(settingsBounds().height < 1f)

        repeat(10) {
            if (state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0) {
                rule.onNodeWithTag(LazyListTag).performTouchInput { swipeDown() }
                rule.waitForIdle()
            }
        }
        assertEquals(0, state.firstVisibleItemIndex)
        assertEquals(topBefore, settingsTop(), 0.5f)

        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue(settingsBounds().height < 1f)
        rule.onNodeWithTag(LazyListTag).performScrollToIndex(0)
        rule.waitForIdle()
        assertEquals(topBefore, settingsTop(), 0.5f)
    }

    // A short drag at the top, slow so the list does not fling, that slides the top more than half away and the list not at
    // all: Material's settle takes it to collapsed, the top comes back once the drag is over.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_dragSnapToCollapsed
    @Test
    fun aShortDragAtTheTopComesBackOnRelease() {
        setTabFrame()
        val topBefore = settingsTop()
        val appBarHeightPx = appBarHeightPx()
        rule.onNodeWithTag(LazyListTag).performTouchInput {
            down(Offset(x = centerX, y = centerY))
            repeat(20) { moveBy(Offset(0f, -appBarHeightPx * 0.04f), delayMillis = 50L) }
        }
        rule.waitForIdle()
        val topDuring = settingsTop()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag(LazyListTag).performTouchInput {
            moveBy(Offset.Zero, delayMillis = 300L)
            up()
        }
        // Frame by frame while Material's settle runs (it heads for collapsed): the top is back from the first frame on.
        val frames = (1..40).map { rule.mainClock.advanceTimeByFrame(); settingsTop() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertTrue("the drag slid the top from $topBefore to $topDuring only", topBefore - topDuring > appBarHeightPx / 2f)
        assertTrue("the top after release, frame by frame: $frames", frames.all { abs(it - topBefore) <= 0.5f })
        assertEquals(0, state.firstVisibleItemIndex)
        assertEquals(0, state.firstVisibleItemScrollOffset)
        assertEquals(topBefore, settingsTop(), 0.5f)
    }

    // A drag from the list's top, slower than a fling and shorter than the top: the first row goes up with the top, by the
    // finger's travel, frame by frame, and in every layout pass the two moved alike (no frame where the top left and the
    // rows stood still, the gap of requests.md point 43). The top's place is a mark at the end of its controls, the first
    // row's its own; both are read in each pass's onGloballyPositioned, once the whole pass is laid out. The list itself
    // never scrolls: the drag went to the top.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Test
    fun aDragFromTheTopMovesTheFirstRowWithTheTop() {
        var topAt: LayoutCoordinates? = null
        var rowAt: LayoutCoordinates? = null
        val passes = mutableListOf<Pair<Float, Float>>()
        fun record() {
            val top = topAt ?: return
            val row = rowAt ?: return
            if (top.isAttached && row.isAttached) passes += top.positionInRoot().y to row.positionInRoot().y
        }
        setTabFrame(
            controls = { Box(Modifier.onGloballyPositioned { topAt = it; record() }) },
            firstRow = Modifier.onGloballyPositioned { rowAt = it; record() }
        )
        val appBarHeightPx = appBarHeightPx()
        val step = appBarHeightPx / 16f
        val topBefore = settingsTop()
        val rowBefore = rowTop()

        rule.mainClock.autoAdvance = false
        // Past the touch slop first, so each step after it goes whole to the scroll.
        rule.onNodeWithTag(LazyListTag).performTouchInput {
            down(Offset(x = centerX, y = centerY))
            moveBy(Offset(0f, -(viewConfiguration.touchSlop + 1f)), delayMillis = 16L)
        }
        rule.mainClock.advanceTimeByFrame()
        var top = settingsTop()
        var row = rowTop()
        val atSlop = top
        val frames = (1..6).map {
            rule.onNodeWithTag(LazyListTag).performTouchInput { moveBy(Offset(0f, -step), delayMillis = 16L) }
            rule.mainClock.advanceTimeByFrame()
            val topNow = settingsTop()
            val rowNow = rowTop()
            ((top - topNow) to (row - rowNow)).also {
                top = topNow
                row = rowNow
            }
        }
        val dragged = passes.toList()
        val scrolled = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        rule.onNodeWithTag(LazyListTag).performTouchInput {
            moveBy(Offset.Zero, delayMillis = 300L)
            up()
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertTrue("each frame the top and the first row moved alike: $frames", frames.all { (t, r) -> abs(t - r) <= 0.5f })
        assertEquals("the top went up by the finger's travel", step * 6, atSlop - top, 1.5f)
        assertEquals("the first row went up as far as the top", topBefore - top, rowBefore - row, 0.5f)
        val (top0, row0) = dragged.first()
        assertTrue("in every layout pass the first row followed the top: $dragged", dragged.all { (t, r) -> abs((top0 - t) - (row0 - r)) <= 0.5f })
        assertTrue("the passes saw the drag: $dragged", dragged.any { (t, _) -> top0 - t >= step * 5 })
        assertEquals("the list itself never scrolled", 0 to 0, scrolled)
    }

    // The top growing then shrinking at rest (its controls, the setup card leaving, a text at 200 %): from the next frame the
    // first row sits right under the top again, never under it nor with a gap. The growth is a Box of the controls whose
    // height changes, the top's bottom read from it. Both readers: the list given the padding whole (read while it
    // measures: right in the frame of the change), and a screen taking only its top in composition (FloatingFrame's own
    // note: read in composition, the padding comes a frame late; right from the frame after). Each change is followed for
    // two frames.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Test
    fun theTopGrowingOrShrinkingAtRestMovesTheFirstRow() {
        val readers = listOf(false, true).map { topOnly ->
            val extra = mutableStateOf(0.dp)
            setTabFrame(controls = { Box(Modifier.fillMaxWidth().height(extra.value).testTag("grow")) }, topOnly = topOnly)
            fun topBottom() = rule.onNodeWithTag("grow").fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
            val gap = rowTop() - topBottom()

            rule.mainClock.autoAdvance = false
            val after = listOf(48.dp, 0.dp, 96.dp, 0.dp).map { height ->
                rule.runOnUiThread { Snapshot.withMutableSnapshot { extra.value = height } }
                val frames = (1..2).map {
                    rule.mainClock.advanceTimeByFrame()
                    rowTop() - topBottom() - gap
                }
                height to frames
            }
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
            Triple(topOnly, after, state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset)
        }

        val (_, whole, wholeScrolled) = readers[0]
        val (_, topOnly, topOnlyScrolled) = readers[1]
        assertTrue("the list given the padding: the first row's gap off by, frame after frame: $whole", whole.all { (_, f) -> f.all { abs(it) <= 0.5f } })
        assertTrue("a top read in composition: the first row's gap off by, frame after frame: $topOnly", topOnly.all { (_, f) -> abs(f[1]) <= 0.5f })
        assertEquals("the list itself never scrolled", 0 to 0, wholeScrolled)
        assertEquals("the list itself never scrolled", 0 to 0, topOnlyScrolled)
    }

    // A selection taken or the search open: the list scrolls, the top stays.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/AppBarTest.kt#topAppBar_enterAlways_scrollingAndContentMovement
    @Test
    fun pinTopKeepsTheTop() {
        setTabFrame(pinTop = true)
        val topBefore = settingsTop()
        rule.onNodeWithTag(LazyListTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue(state.firstVisibleItemIndex > 0)
        assertEquals(topBefore, settingsTop(), 0.5f)
    }
}
