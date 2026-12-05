package com.yaz.sms.feature.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.core.text.isDigitsOnly
import com.yaz.sms.data.sms.Message
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.BoldIconButton
import com.yaz.sms.ui.component.HoldAction
import com.yaz.sms.ui.component.HoldMenu
import com.yaz.sms.ui.component.QuietButton
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.rememberGroupLabelSize
import com.yaz.sms.ui.component.rememberHaptics

/**
 * Element X's ActionListPresenter.buildActions chooses what one event offers: Forward when its content canBeForwarded,
 * Copy when it canBeCopied. Here a message with words or with parts (pictures, films, files) can be forwarded, and
 * one with words copied.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/actionlist/ActionListPresenter.kt#buildActions
 * not ported: present, handleEvent, computeForMessage (the menu opens at once, nothing to load), postFilter (no redacted or
 * state events here), TimelineItemActionComparator (the menu keeps its own order), canRedact (any message can be deleted here).
 */
internal fun canBeForwarded(timelineItem: Message, content: String): Boolean = content.isNotBlank() || timelineItem.parts.isNotEmpty()

internal fun canBeCopied(content: String): Boolean = content.isNotBlank()

/**
 * One action of a message's menu: its icon, its word, red when it takes something away. It is the panes kit's
 * [HoldAction] under the name ThreadScreen gives it, since HoldMenu draws the message's menu.
 */
typealias MessageAction = HoldAction

/**
 * A message held (a long press on the bubble, its quote, its media, a gallery cell, or TalkBack's long click), drawn by
 * the panes kit's HoldMenu (ui/component/HoldMenu.kt), the suite's long press as Frontr's (the user, 2026-12-02: "rendu
 * long clic super : assure toi de corriger partout", "centered horizontally et vertically toujours"). The app blurs its
 * own screen; the bubble, drawn again by [held] at its [bounds], lifts and travels with its menu to the middle of the
 * screen on Material 3 Expressive's default spatial spring (SpringDefaultSpatialDamping 0.8, stiffness 380); the block
 * (the reactions bar, the bubble, the actions) is centred both ways, Alignment.CenterVertically in the room the system
 * bars leave; the actions are GlassMenu's groups (DropdownMenuGroup, every row's icon and label one centred group), the
 * dangerous ones (Delete) alone in a last group, in red. HoldMenu was made from this menu and covers all it
 * offered: the reactions bar ([reactions], the six most used) with its button to Android's emoji picker
 * ([onMoreReactions], AppIcons.Add), the user's own reactions tinted ([chosen]), the actions in the caller's order,
 * each run once the bubble is back in its place.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/feature/thread/MessageMenu.kt#MessageMenu
 * https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#DropdownMenuGroup
 * https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/Alignment.kt#CenterVertically
 * https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ExpressiveMotionTokens.kt#SpringDefaultSpatialDamping
 * not ported: DropdownMenuGroup (GlassMenu.kt's own port of it, which HoldMenu's groups call)
 * not ported: mine (HoldMenu centres the bar and the groups in the readable column and the bubble keeps its own x)
 * not ported: MenuPlacement (Signal's ReactionOverlayPlacement; HoldMenu stacks the bar and the item and the groups itself)
 * not ported: Palette, PaletteMenu, popIn, Whole (the old look: round glass tiles in BalancedFlow rows, a palette under a
 * tapped name that nothing opened, their pop and their popup over the window; HoldMenu's groups and its own pop instead)
 */
@Composable
fun MessageMenu(
    bounds: Rect,
    reactions: List<String>?,
    chosen: List<String>,
    actions: List<MessageAction>,
    onReact: (String) -> Unit,
    onDismiss: () -> Unit,
    onMoreReactions: (() -> Unit)? = null,
    held: @Composable () -> Unit
) {
    HoldMenu(
        bounds = bounds,
        actions = actions,
        onDismiss = onDismiss,
        reactions = reactions,
        chosen = chosen,
        onReact = onReact,
        onMoreReactions = onMoreReactions,
        moreIcon = com.yaz.sms.ui.icon.AppIcons.Add,
        held = held
    )
}

/**
 * Tiles of words in a flow that adapts, taken from PersonActions in this app (ui/component/PersonActions.kt, the
 * suite's model): the least width of a tile is measured, not guessed, as the widest label on one line in the current
 * style, font scale and language (TextMeasurer, https://developer.android.com/develop/ui/compose/text/measure-text-layout),
 * plus [side] each side, never under [floor]; how many fit a line follows, then the rows are balanced (5 tiles that do
 * not fit one row make 3 + 2, never 4 + 1), and when one line labels leave a lone tile the least width becomes the
 * widest word, so labels wrap between words (FlowRow with maxItemsInEachRow, weight and fillMaxRowHeight,
 * https://developer.android.com/develop/ui/compose/layouts/flow). [maxPerRow] keeps the design's count on a wide
 * window. [fill] spreads the flow over the whole width, else it is as wide as its tiles. [tile] draws one tile with
 * the modifier it must take; its label is a [TileLabel].
 * Official: "Check that your app's layouts adapt correctly without breaking, overlapping, or hiding content"
 * (https://developer.android.com/develop/ui/compose/accessibility/scalable-content).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BalancedFlow(
    labels: List<String>,
    style: TextStyle,
    floor: Dp,
    gap: Dp,
    modifier: Modifier = Modifier,
    rowGap: Dp = gap,
    side: Dp = 0.dp,
    maxPerRow: Int = 4,
    fill: Boolean = false,
    tile: @Composable FlowRowScope.(index: Int, tileModifier: Modifier) -> Unit
) {
    if (labels.isEmpty()) return
    BoxWithConstraints(if (fill) modifier.fillMaxWidth() else modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val available = maxWidth
        // The widest label on one line and the widest single word, in px.
        val widths = remember(labels, style, density) {
            val oneLine = labels.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
            val word = labels.maxOf { label ->
                label.split(' ').filter { it.isNotEmpty() }.maxOfOrNull { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width } ?: 0
            }
            oneLine to word
        }
        val oneLineWidth = maxOf(floor, with(density) { widths.first.toDp() } + side * 2)
        val wordWidth = maxOf(floor, with(density) { widths.second.toDp() } + side * 2)
        fun perRowFor(width: Dp): Int {
            val fit = ((available + gap) / (width + gap)).toInt().coerceIn(1, maxPerRow)
            val lines = (labels.size + fit - 1) / fit
            return (labels.size + lines - 1) / lines
        }
        fun lone(perRow: Int) = labels.size > perRow && labels.size % perRow == 1
        // One line labels first; the widest word instead (labels wrapping between words, as Google Messages' and iOS's
        // menu labels do) when it gives more tiles to a line, or when the one line width leaves a lone last tile and
        // the word width does not. A lone tile stays only when neither width avoids it.
        val perOneLine = perRowFor(oneLineWidth)
        val perWord = perRowFor(wordWidth)
        val wrapped = !lone(perWord) && (perWord > perOneLine || lone(perOneLine))
        val perRow = if (wrapped) perWord else perOneLine
        val minWidth = minOf(if (wrapped) wordWidth else oneLineWidth, available)
        val inRow = minOf(perRow, labels.size)
        // The row is as wide as its tiles' least widths and gaps added in whole pixels, as FlowRow rounds each of them
        // (Dp.roundToPx): added in dp it came one pixel short of three tiles (3 x 78 dp + 2 x 6 dp = 645.75 px, three
        // tiles of 205 px and two gaps of 16 px need 647), and the third tile of a line dropped to the next.
        val rowWidth = minOf(with(density) { (minWidth.roundToPx() * inRow + gap.roundToPx() * (inRow - 1)).toDp() }, available)
        // One size for every label of the group, computed once from the width a tile gets in a full row
        // (rememberGroupLabelSize, ui/component/GroupLabelSize.kt: the ladder of TextAutoSize.StepBased asked of the
        // whole group); the TileLabels below read it, none sizes itself.
        val tileWidth = ((if (fill) available else rowWidth) - gap * (inRow - 1)) / inRow
        val labelSize = rememberGroupLabelSize(labels, style, tileWidth - side * 2)
        CompositionLocalProvider(LocalGroupLabelSize provides labelSize) {
            FlowRow(
                if (fill) Modifier.fillMaxWidth() else Modifier.width(rowWidth),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(rowGap),
                maxItemsInEachRow = perRow
            ) {
                labels.indices.forEach { i -> tile(i, Modifier.weight(1f).fillMaxRowHeight().widthIn(min = minWidth)) }
            }
        }
    }
}

/** The size a [BalancedFlow] computed for its group; unspecified outside one, where a label sizes itself. */
internal val LocalGroupLabelSize = compositionLocalOf { TextUnit.Unspecified }

/**
 * A halo in the page's own colour for plain text drawn over messages: a TextStyle shadow, offset 0, blur 12 dp,
 * the surface colour at high alpha (https://developer.android.com/develop/ui/compose/text/style-text#add-shadow),
 * so it reads in light and dark over any bubble.
 */
@Composable
internal fun haloShadow(): Shadow =
    Shadow(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), Offset.Zero, with(LocalDensity.current) { 12.dp.toPx() })

/** The text drawn twice at the same place, so its halo is dense enough; the second copy is silent to TalkBack. */
@Composable
internal fun HaloStack(modifier: Modifier = Modifier, draw: @Composable (Modifier) -> Unit) {
    Box(modifier) {
        draw(Modifier)
        draw(Modifier.clearAndSetSemantics {})
    }
}

/**
 * The name of a tile: lines break between words only. In a [BalancedFlow] it is drawn at the one size the group
 * computed (no autosize of its own, so two tiles never read in two sizes); alone, a single word still too wide
 * shrinks as the last resort, Compose's TextAutoSize.StepBased
 * (https://developer.android.com/develop/ui/compose/text/autosize), as the label of PersonActionTile in this app.
 * [halo] puts a halo in the page's colour behind it, for plain text over messages ([haloShadow]).
 */
@Composable
internal fun TileLabel(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, halo: Boolean = false) {
    val group = LocalGroupLabelSize.current
    val grouped = group.isSpecified
    val size = if (grouped && group.value < style.fontSize.value) group else style.fontSize
    val shadow = if (halo) haloShadow() else null
    val look = style.copy(color = color, textAlign = TextAlign.Center, fontSize = size, shadow = shadow ?: style.shadow)
    val draw: @Composable (Modifier) -> Unit = { m ->
        // Never under 14 sp (Suite U1, requests.md point 37): the shrink stops at the kit's ReadableMinSize, as the kit's
        // BalancedFlow TileLabel does and Frontr's Typography keeps every style at 14 sp at least (a style already under
        // it is drawn at its size: StepBased takes maxFontSize as its floor then).
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/theme/Type.kt#Typography
        if (grouped) {
            BasicText(text, m, style = look)
        } else {
            BasicText(text, m, style = look, autoSize = TextAutoSize.StepBased(minFontSize = com.yaz.sms.ui.component.ReadableMinSize, maxFontSize = style.fontSize, stepSize = 0.5.sp))
        }
    }
    if (halo) HaloStack(modifier, draw) else draw(modifier)
}

/** The most copies "Send again" makes at once, so that the carrier does not take them for spam. */
const val SEND_AGAIN_MAX = 10

/**
 * The seconds between two copies of "Send again": the idea of a pause between two messages of a run, so the carrier
 * does not take them for spam, from https://github.com/CodingInfinite/BulkSMSSender and
 * https://github.com/AhsenSaeed/AndroidBulkSmsSender (no licence file: idea only, no code taken).
 */
const val SEND_AGAIN_GAP = 2

/**
 * Material Icons "remove" (Apache-2.0, https://github.com/google/material-design-icons, src/content/remove/materialicons/24px.svg),
 * the minus of the count; the plus is AppIcons.Add. Built as AppIcons.build does.
 */
private val Minus: ImageVector by lazy {
    ImageVector.Builder("Remove", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString("M19 13H5v-2h14v2z").toNodes(),
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black)
        )
    }.build()
}

/**
 * "Send again": the words of the user's message (first lines), a count from 1 to [SEND_AGAIN_MAX] chosen with a
 * round glass button each side of the number, Send and Cancel. The user's own idea ("le dupliquer X fois, X
 * ajustable"): no messaging app has it, so it is built on this app's own parts: ZoneAlertDialog (the app's dialog),
 * BoldIconButton, BoldButton and QuietButton (the app's glass buttons, Material 3 shapes), and the queueing
 * itself is ThreadScreen's sendAgain over core/sms/PendingSends. The count steps on Material 3's stepper idea
 * (a number between a minus and a plus); haptics are the app's own (tick on a step, done on Send, reject at a bound).
 */
@Composable
fun SendAgainDialog(words: String, attachments: Int, onSend: (Int) -> Unit, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    // The count is typed in a small field (Android's text input docs: a state-based BasicTextField, digits only
    // by an InputTransformation), or stepped with the buttons, which rewrite the field. Empty or 0 is no count.
    val field = androidx.compose.foundation.text.input.rememberTextFieldState("1")
    val typed = field.text.toString().toIntOrNull()
    val count = typed?.takeIf { it in 1..SEND_AGAIN_MAX }
    val number = typed ?: 0
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Send again") },
        text = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                val shown = words.ifBlank { if (attachments == 1) "1 attachment" else "$attachments attachments" }
                Text(
                    shown,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 20.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    BoldIconButton(onClick = {
                        if (number > 1) {
                            field.setTextAndPlaceCursorAtEnd((number - 1).toString())
                            haptics.tick()
                        } else haptics.reject()
                    }, enabled = number > 1) { Icon(Minus, contentDescription = "Fewer copies") }
                    CountField(field)
                    BoldIconButton(onClick = {
                        if (number < SEND_AGAIN_MAX) {
                            field.setTextAndPlaceCursorAtEnd((number + 1).toString())
                            haptics.tick()
                        } else haptics.reject()
                    }, enabled = number < SEND_AGAIN_MAX) { Icon(com.yaz.sms.ui.icon.AppIcons.Add, contentDescription = "More copies") }
                }
            }
        },
        confirmButton = {
            BoldButton(filled = true, enabled = count != null, onClick = {
                haptics.done()
                count?.let(onSend)
            }) { Text("Send") }
        },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * The count of "Send again" typed directly: a state-based BasicTextField, number keyboard, one line, two digits
 * at most and digits only, from Android's text input docs (the phone-number example:
 * `InputTransformation.maxLength(10).then { if (!asCharSequence().isDigitsOnly()) revertAllChanges() }`),
 * https://developer.android.com/develop/ui/compose/text/user-input
 * A number over [SEND_AGAIN_MAX] is replaced by what was just typed (held from 1 to the maximum), so the field never shows a count that will not be sent.
 * Digits centred, in the size of the number it replaces.
 */
@Composable
private fun CountField(state: androidx.compose.foundation.text.input.TextFieldState) {
    // Over the maximum, what was just typed replaces the number ("3" in a field holding "1" gives 3, not 13
    // or 31): the new text minus `originalText`, the buffer's text before the edit. InputTransformation and
    // TextFieldBuffer.originalText, Compose's user-input page:
    // https://developer.android.com/develop/ui/compose/text/user-input
    val transformation = remember {
        androidx.compose.foundation.text.input.InputTransformation {
            val now = asCharSequence().toString()
            if (!now.isDigitsOnly()) {
                revertAllChanges()
            } else if ((now.toIntOrNull() ?: 0) > SEND_AGAIN_MAX) {
                val before = originalText.toString()
                val typedNow = when {
                    before.isNotEmpty() && now.startsWith(before) -> now.removePrefix(before)
                    before.isNotEmpty() && now.endsWith(before) -> now.removeSuffix(before)
                    else -> now.takeLast(1)
                }.ifEmpty { now.takeLast(1) }
                replace(0, length, (typedNow.toIntOrNull() ?: SEND_AGAIN_MAX).coerceIn(1, SEND_AGAIN_MAX).toString())
            }
        }.then(androidx.compose.foundation.text.input.InputTransformation.maxLength(2))
    }
    // BasicTextField's TextFieldSizeNode makes it ten letters wide unless held: held at its widest count's digits,
    // measured in its own style as computeMinSize measures its default text, with the 8 dp sides, 72 dp at least.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/text/TextFieldSize.kt#computeMinSize
    // not ported: TextFieldSizeNode, TextFieldSize, legacyTextFieldMinSize (BasicTextField's own, run inside it)
    val style = MaterialTheme.typography.headlineMedium
    val measurer = rememberTextMeasurer()
    val digits = with(LocalDensity.current) { measurer.measure(SEND_AGAIN_MAX.toString(), style, softWrap = false, maxLines = 1).size.width.toDp() }
    androidx.compose.foundation.text.BasicTextField(
        state = state,
        // 72 dp at least, wider as its headlineMedium digits grow with the font (ui-rules 6: a minimum, never a size),
        // the digits kept off the field's edge.
        modifier = Modifier
            .widthIn(min = 72.dp, max = maxOf(72.dp, digits + 16.dp))
            .clip(ShapeDefaults.Large)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            // Tapped, the number is selected whole, so "3" typed replaces it (with the cursor before
            // the 1, "3" made 31, held at 10). TextFieldState.edit and its selection, Compose's
            // user-input page: https://developer.android.com/develop/ui/compose/text/user-input
            .onFocusChanged { focus ->
                if (focus.isFocused) state.edit { selection = androidx.compose.ui.text.TextRange(0, length) }
            }
            .semantics { contentDescription = "Number of copies" },
        textStyle = style.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        ),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
        ),
        lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
        inputTransformation = transformation,
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary)
    )
}
