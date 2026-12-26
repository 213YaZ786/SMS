package com.yaz.sms.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What the pane offers: its line, its action's word, and what the action does. */
class UndoOffer(val text: String, val action: String, val undo: () -> Any?)

/**
 * The Undo pane of Dialer and Notes, at the bottom of its box over [bottom], its words kept while it slides out.
 * [shape]: a capsule; Material's ExtraLarge where the words may stand on two rows, so the rounding never cuts them.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/recents/UndoDelete.kt#UndoPane
 */
@Composable
fun BoxScope.UndoPane(
    offer: UndoOffer?,
    bottom: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape
) {
    val rememberedHaptics = rememberHaptics()
    val undoWords = remember { arrayOfNulls<UndoOffer>(1) }
    if (offer != null) undoWords[0] = offer
    // The bar slides on the theme's default spatial spring, its fades the effects specs (in on the default one, out on
    // the fast one).
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = offer != null,
        enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.defaultSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()),
        modifier = modifier.align(Alignment.BottomCenter).padding(bottom = bottom, start = PageGutter, end = PageGutter)
    ) {
        FloatingPane(shape = shape) {
            // One row while the words and the action fit; else the action goes under the words, centred. Left-handed,
            // the action is laid before the words.
            val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    start = if (oneHandedMode == OneHandedMode.START) 6.dp else 20.dp,
                    end = if (oneHandedMode == OneHandedMode.START) 20.dp else 6.dp,
                    top = 4.dp,
                    bottom = 4.dp
                )
            ) {
                val words: @Composable () -> Unit = {
                    Text(
                        undoWords[0]?.text.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                }
                if (oneHandedMode == OneHandedMode.END) words()
                QuietButton(onClick = {
                    rememberedHaptics.done()
                    offer?.undo?.invoke()
                }) { Text(undoWords[0]?.action.orEmpty()) }
                if (oneHandedMode == OneHandedMode.START) words()
            }
        }
    }
}
