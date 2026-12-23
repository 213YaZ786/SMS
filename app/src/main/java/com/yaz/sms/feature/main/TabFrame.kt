package com.yaz.sms.feature.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.yaz.sms.navigation.LocalReadableInset
import com.yaz.sms.ui.component.FloatingAction
import com.yaz.sms.ui.component.FloatingFrame
import com.yaz.sms.ui.component.FloatingTop
import com.yaz.sms.ui.component.LocalDockPadding
import com.yaz.sms.ui.icon.AppIcons

/**
 * The main screen's frame. The content takes the whole screen, top to
 * bottom; its name, the way to Settings, the setup steps while any is
 * left and its own [controls] (search, filters) float over it in glass.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabFrame(
    title: String?,
    onOpenSettings: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    /** In the title's place, the screen's own buttons on the same line (FloatingTop's center slot). */
    center: (@Composable () -> Unit)? = null,
    controls: (@Composable () -> Unit)? = null,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    /** The content's own scroll state: a drag on the header scrolls it (FloatingFrame's `scroll`). */
    scroll: androidx.compose.foundation.gestures.ScrollableState? = null,
    /** True while the top must stay (a selection taken, the search open): it never slides away. */
    pinTop: Boolean = false,
    /** On the top row alone (its controls fade while a selection covers them). */
    topModifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val inset = LocalReadableInset.current
    // Material 3's enterAlwaysScrollBehavior (https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#enterAlwaysScrollBehavior):
    // the top slides away with the list going down and comes back at the first move up. canScroll is the list's own:
    // a list that fits (nothing to scroll either way) never moves it, nor does a pinned top.
    val state = rememberTopAppBarState(initialHeightOffsetLimit = -1f, initialHeightOffset = 0f, initialContentOffset = 0f)
    val behavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        state,
        canScroll = { !pinTop && scroll != null && (scroll.canScrollForward || scroll.canScrollBackward) }
    )
    // The limit is the top's own height, set while the top is measured (below). The status bar is not in it: FloatingFrame
    // lays its Spacer above the top slot, so the slot never held it; the top only shrinks to nothing under it, as Material's
    // TopAppBar shrinks below its window insets.
    // At the list's top once it has stopped, or while pinned, the top is always there (a jump back to the top, a search
    // closed, a short drag at the top released). During a drag or a fling EnterAlwaysScrollBehavior's onPreScroll decides
    // alone (it slides the top away before the list moves: a reset then undid each step of a drag from the top).
    // ScrollableState.isScrollInProgress, by gesture, fling or program:
    // https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/gestures/ScrollableState.kt#isScrollInProgress
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#EnterAlwaysScrollBehavior
    LaunchedEffect(scroll, pinTop) {
        snapshotFlow {
            (pinTop || (scroll != null && !scroll.isScrollInProgress && !scroll.canScrollBackward)) && state.heightOffset != 0f
        }.collect { if (it) state.heightOffset = 0f }
    }
    // The soft edge under the top goes with it once more than half of it has left.
    val shown by remember { derivedStateOf { state.heightOffset > state.heightOffsetLimit / 2f } }
    // The keyboard's inset, following its animation: with it up (the search typing), the page ends above it as above the
    // bar, the union of both at the bottom (the larger), as the conversation's composer stands on them (ThreadScreen.kt).
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/androidMain/kotlin/androidx/compose/foundation/layout/WindowInsets.android.kt#ime
    // not ported: ime itself (WindowInsetsHolder's, read through WindowInsets.ime as it is)
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    FloatingFrame(
        scroll = scroll,
        // The bar alone (LocalDockPadding, the navigation bar where no dock is drawn), or the keyboard over it: an empty
        // page is centred between the top and the bar, and the list adds the room of what floats at its bottom once,
        // itself (ConversationsScreen).
        bottom = maxOf(LocalDockPadding.current, keyboard),
        softEdge = shown,
        top = {
            // The top's height is its full height plus heightOffset, so FloatingFrame's header (its padding, its soft edge)
            // follows it, and the content's padding below takes the same height, the list moving with the top pixel for pixel;
            // the content is laid at its full height, slid up by the offset and clipped, so it leaves as it did when it was only
            // translated. Material 3's
            // TopAppBarMeasurePolicy (the height) and BottomAppBar's layout block (the limit set inside the layout pass):
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#TopAppBarLayout
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#L3115-L3127
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#L1370-L1380
            // not ported: TopAppBarLayout (its navigation icon, title and actions: FloatingTop draws them), placeTopAppBar (the
            // title kept centred in the shrinking bar: here the whole top slides up with the offset, as before)
            // not ported: minIntrinsicWidth, minIntrinsicHeight, maxIntrinsicWidth, maxIntrinsicHeight (FloatingFrame measures
            // the top, never its intrinsics)
            // not ported: adjustHeightOffsetLimit (TopAppBar's onSizeChanged: the limit is set in the layout pass, as BottomAppBar)
            // Clipped only while it slides (clipToBounds' clip, TopAppBar's "clip after padding so we don't show the title over
            // the inset area"): at rest nothing is cut, the panes' shadows whole, as FloatingPane draws them before its clip.
            Box(
                Modifier
                    .graphicsLayer { clip = state.heightOffset < 0f }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)

                        // Sets the app bar's height offset to collapse the entire bar's height when
                        // content is scrolled.
                        state.heightOffsetLimit = -placeable.height.toFloat()

                        // Subtract the scrolledOffset from the maxHeight. The scrolledOffset is expected to be
                        // equal or smaller than zero.
                        val scrolledOffsetValue = state.heightOffset
                        val heightOffset = if (scrolledOffsetValue.isNaN()) 0 else scrolledOffsetValue.roundToInt()
                        val maxLayoutHeight = placeable.height
                        val layoutHeight =
                            if (constraints.maxHeight == Constraints.Infinity) {
                                maxLayoutHeight
                            } else {
                                (maxLayoutHeight + heightOffset).coerceAtLeast(0)
                            }
                        layout(placeable.width, layoutHeight) { placeable.place(0, layoutHeight - maxLayoutHeight) }
                    }
            ) {
                Column {
                    FloatingTop(title = title, modifier = topModifier, leading = leading, center = center, trailing = { FloatingAction(AppIcons.Settings, "Settings", onOpenSettings) })
                    // Until SMS can take messages, the steps to get there come first; their 4 dp only with the card, which
                    // SetupZone draws on its modifier (no card, no room).
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { SetupZone(Modifier.padding(top = 4.dp)) }
                    controls?.invoke()
                }
            }
        },
        overlay = overlay
    ) { padding ->
        // The content's padding: FloatingFrame's, its top the header's height now, the status bar plus the top's layoutHeight
        // above (its full height, -heightOffsetLimit, plus heightOffset), as Scaffold gives the content the top bar's height.
        // Computed from the scroll state, not read from FloatingFrame: FloatingFrame writes its padding while it measures, so
        // a list already measured in that pass, or one reading it in composition (ConversationsScreen), only took it a frame
        // later, the cards trailing the top (TabFrameScrollTest's layout passes). heightOffset is written before the frame,
        // so whoever reads this top is laid out again in the same pass as the top. The status bar is the one FloatingFrame's
        // Spacer takes (windowInsetsTopHeight of WindowInsets.statusBars), so at rest the value is FloatingFrame's own.
        // FloatingFrame's top is still read first: the limit is a plain var (TopAppBarState.heightOffsetLimit), so a top that
        // grows or shrinks at rest (the setup card leaving, controls coming or going, the 200 % font) changes no state the
        // readers saw but FloatingFrame's paddingHolder, which then lays them out again. Until the top is first measured
        // (the limit still its initial -1) FloatingFrame's value is the one taken.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Scaffold.kt#L147-L161
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#L3115-L3127
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#L1370-L1380
        // not ported: paddingHolder (FloatingFrame's own, read through its calculateTopPadding; the top here is the state's
        // once the limit is set)
        val density = LocalDensity.current
        val statusBars = WindowInsets.statusBars
        val contentPadding = remember(padding, statusBars, density) {
            object : PaddingValues {
                override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                    padding.calculateLeftPadding(layoutDirection)

                override fun calculateTopPadding(): Dp {
                    val framePadding = padding.calculateTopPadding()
                    if (state.heightOffsetLimit == -1f) return framePadding
                    val scrolledOffsetValue = state.heightOffset
                    val heightOffset = if (scrolledOffsetValue.isNaN()) 0 else scrolledOffsetValue.roundToInt()
                    val maxLayoutHeight = -state.heightOffsetLimit.roundToInt()
                    val layoutHeight = (maxLayoutHeight + heightOffset).coerceAtLeast(0)
                    return with(density) { (statusBars.getTop(density) + layoutHeight).toDp() }
                }

                override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                    padding.calculateRightPadding(layoutDirection)

                override fun calculateBottomPadding(): Dp = padding.calculateBottomPadding()
            }
        }
        // The list takes the whole width: its grid of cards fills a wide window (Android's "Feed" layout); a
        // single column keeps itself to LINE_WIDTH, centred. The behaviour's nested scroll sits on the list.
        Box(Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection)) { content(contentPadding) }
    }
}
