package com.yaz.sms.feature.thread

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The way back to the newest message and a message coming in at the bottom (requests.md point 44), on a thread laid out
 * as ThreadContent's: a LazyColumn in reverse (item 0 the newest, at the bottom), each row with animateItem, 40 bubbles of
 * mixed heights, NewestInSight over the list's keys and LatestButton calling scrollToBottom(force = false) as the screen
 * does. From a few rows up the list only goes down, frame by frame, and stops at the newest with no second move (Element
 * X's animateScrollToBottom); from far up it lands at once (scrollToBottom's scrollToItem past 10 rows); a message coming
 * in at the bottom is in sight at once, the position kept by index (keepScrollPositionIfNewestItemIsDisplayed).
 * The cases of Element X's own timeline tests, on SMS's list:
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#animateScrollToBottom
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#keepScrollPositionIfNewestItemIsDisplayed
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class ScrollToBottomTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var state: LazyListState
    private lateinit var scope: CoroutineScope

    // The thread's messages, oldest first, as ThreadContent's rows.
    private val messages = mutableStateListOf<Int>()

    // Mixed heights: a line, two lines, a picture, a long text.
    private fun heightOf(i: Int) = listOf(48, 72, 120, 56, 200, 64, 96)[i % 7].dp

    // ThreadContent's list in small: NewestInSight on the keys from the bottom, the LazyColumn in reverse with animateItem
    // on every row, LatestButton at the bottom end.
    // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#L227-L240
    @Composable
    private fun Thread() {
        state = rememberLazyListState()
        scope = rememberCoroutineScope()
        val timelineItems = messages.asReversed().map { "m/$it" }
        NewestInSight(state, timelineItems, newestKey = timelineItems.firstOrNull(), waitingCount = 0)
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = state, reverseLayout = true, modifier = Modifier.fillMaxSize()) {
                items(messages.asReversed(), key = { "m/$it" }) { i ->
                    Box(Modifier.fillMaxWidth().animateItem().height(heightOf(i))) { BasicText("Message $i") }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd)) { LatestButton(0) { state.scrollToBottom(scope, force = false) } }
        }
    }

    private fun setThread(count: Int) {
        messages.clear()
        messages.addAll(0 until count)
        rule.activity.setContent { AppTheme(darkTheme = false, dynamicColor = false) { Thread() } }
        rule.waitForIdle()
    }

    // As near [index] as the list goes: the oldest rows may not fill the screen, the list then stops a row short of it.
    private fun scrollTo(index: Int) {
        rule.runOnIdle { scope.launch { state.scrollToItem(index) } }
        rule.waitForIdle()
        assertTrue("at ${state.firstVisibleItemIndex}, not near $index", kotlin.math.abs(state.firstVisibleItemIndex - index) <= 1)
    }

    private fun tapLatest() =
        rule.onNodeWithContentDescription("Newest messages").performSemanticsAction(SemanticsActions.OnClick)

    private fun rowTop(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    // From 5 rows up (Message 34 at the bottom edge, the five newest below it): the list goes down only, frame by frame,
    // ends at the newest, and the rows still shown never move again after it (the stop and second move of point 44).
    @Test
    fun fromFiveRowsUpItOnlyGoesDown() {
        setThread(40)
        scrollTo(5)
        rule.mainClock.autoAdvance = false
        tapLatest()
        val frames = (1..90).map {
            rule.mainClock.advanceTimeByFrame()
            Triple(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, rowTop("Message 34"))
        }
        val after = (1..30).map { rule.mainClock.advanceTimeByFrame(); rowTop("Message 34") }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        val back = frames.zipWithNext().filter { (a, b) -> b.first > a.first || (b.first == a.first && b.second > a.second) || b.third > a.third + 0.5f }
        assertTrue("the list went back up between frames: $back in $frames", back.isEmpty())
        assertTrue("it moved over several frames: $frames", frames.map { it.first to it.second }.distinct().size > 3)
        assertEquals(0 to 0, frames.last().first to frames.last().second)
        assertTrue("the rows moved again after the scroll: $after", after.all { kotlin.math.abs(it - frames.last().third) <= 0.5f })
        rule.onNodeWithText("Message 39").assertIsDisplayed()
    }

    // From 30 rows up: at the newest from the first frame (scrollToItem), no slide through 30 rows.
    @Test
    fun fromThirtyRowsUpItLandsAtOnce() {
        setThread(40)
        scrollTo(30)
        rule.mainClock.autoAdvance = false
        tapLatest()
        rule.mainClock.advanceTimeByFrame()
        val first = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertEquals(0 to 0, first)
        rule.onNodeWithText("Message 39").assertIsDisplayed()
    }

    // Frame by frame after messages come in at the bottom: the list's place, the row at its bottom edge, whether it scrolls.
    // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#keepScrollPositionIfNewestItemIsDisplayed
    private fun arriving(newest: List<Int>): List<Triple<Pair<Int, Int>, Any?, Boolean>> {
        rule.mainClock.autoAdvance = false
        // Applied at once, so the next frame recomposes with it (the clock no longer advances by itself).
        rule.runOnUiThread { Snapshot.withMutableSnapshot { messages.addAll(newest) } }
        val frames = (1..30).map {
            rule.mainClock.advanceTimeByFrame()
            Triple(state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset, state.layoutInfo.visibleItemsInfo.firstOrNull()?.key, state.isScrollInProgress)
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        return frames
    }

    // At the newest, a message comes in: from the frame it is laid out it sits at the bottom, the list kept at index 0 with
    // no scroll (never the row before it held at the bottom and the new one under the screen); three at once (Send again ×3)
    // the same.
    // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#keepScrollPositionIfNewestItemIsDisplayed
    @Test
    fun aMessageArrivingAtTheBottomEndsInSight() {
        setThread(40)
        val one = arriving(listOf(40))
        assertTrue("the list left its place or scrolled: $one", one.all { (place, _, scrolling) -> place == (0 to 0) && !scrolling })
        assertTrue("the new message never reached the bottom: $one", one.any { it.second == "m/40" })
        assertTrue("the new message came after its row: $one", one.dropWhile { it.second != "m/40" }.all { it.second == "m/40" })
        rule.onNodeWithText("Message 40").assertIsDisplayed()

        val three = arriving(listOf(41, 42, 43))
        assertTrue("the list left its place or scrolled: $three", three.all { (place, _, scrolling) -> place == (0 to 0) && !scrolling })
        assertEquals("m/43", three.last().second)
        rule.onNodeWithText("Message 43").assertIsDisplayed()
        rule.onNodeWithText("Message 40").assertIsDisplayed()
        assertEquals(0 to 0, state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset)
    }
}
