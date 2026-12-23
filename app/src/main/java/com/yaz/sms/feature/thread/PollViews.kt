package com.yaz.sms.feature.thread

import androidx.compose.animation.AnimatedVisibility
import com.yaz.sms.core.common.takeWhole
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ShapeDefaults
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.BoldIconButton
import com.yaz.sms.ui.component.QuietButton
import com.yaz.sms.ui.component.softBottomEdge
import com.yaz.sms.ui.component.softTopEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yaz.sms.core.sms.Polls
import com.yaz.sms.ui.component.DialogNameField
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.rememberDialogNameState
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons

/**
 * A new poll: a question and two to six choices, each in the app's own name field (DialogNameField), laid out as Frontr's
 * NameDialog lays its one: the field's state read as text, the confirm enabled once it holds what it needs, Cancel beside it.
 * Here Send needs the question and two choices. The key of a choice (1️⃣ to 6️⃣) is Polls.write's, given at sending in the
 * order of the choices kept, so the fields show no key of their own. Cut on a whole grapheme at sending, a newline (only a
 * paste brings one) made a space, as GroupNameDialog cuts at saving (Signal's BreakIteratorCompat, core/common/Graphemes.kt).
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#NameDialog
 */
@Composable
internal fun PollDialog(onSend: (String, List<String>) -> Unit, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    val state = rememberDialogNameState()
    // A field state per choice; each row keyed by its own state, so a choice taken out leaves the others' text and focus.
    val options = remember { mutableStateListOf(TextFieldState(), TextFieldState()) }
    val name = state.text.toString()
    val ready = name.isNotBlank() && options.count { it.text.isNotBlank() } >= 2
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    val onConfirm = {
        haptics.done()
        onSend(name.replace('\n', ' ').takeWhole(200), options.map { it.text.toString().replace('\n', ' ').takeWhole(100) })
    }
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Poll") },
        text = {
            // What is typed reads in its own direction, as the poll's bubble shows it (TextDirection.Content): DialogNameField
            // takes its text style from LocalTextStyle, so a left-to-right question in a right-to-left app keeps its "?" at its end.
            // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/TextDirection.kt#Content
            ProvideTextStyle(TextStyle(textDirection = TextDirection.Content)) {
                // The dialog's text slot is bounded (ZoneAlertDialog's weight): six choices at a 200 % font scroll inside it.
                // Both cut edges fade while more waits beyond them (point 78), never a hard clip, as ChoiceDialog's.
                // https://raw.githubusercontent.com/android/snippets/main/compose/snippets/src/main/java/com/example/compose/snippets/graphics/GraphicsModifiersSnippets.kt#FadedEdgeBox
                val scrollState = rememberScrollState()
                Column(
                    Modifier
                        .softTopEdge({ 0.dp }, { if (scrollState.canScrollBackward) 1f else 0f })
                        .softBottomEdge({ 0.dp }, { if (scrollState.canScrollForward) 1f else 0f })
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // The action key keeps Compose's own default (defaultKeyboardActionWithResult), which DialogNameField's
                    // onDone replaces: Next moves to the first choice.
                    DialogNameField(
                        state, "Question",
                        onDone = { defaultKeyboardActionWithResult(ImeAction.Next, focusManager, keyboardController) },
                        modifier = Modifier.focusRequester(requester),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
                    )
                    options.forEachIndexed { i, option ->
                        key(option) {
                            // Next to the following choice, the last one Done (the keyboard closes).
                            val imeAction = if (i == options.lastIndex) ImeAction.Done else ImeAction.Next
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                DialogNameField(
                                    option, "Choice ${i + 1}",
                                    onDone = { defaultKeyboardActionWithResult(imeAction, focusManager, keyboardController) },
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction)
                                )
                                if (options.size > 2) BoldIconButton(onClick = {
                                    haptics.tick()
                                    options.removeAt(i)
                                }) { Icon(AppIcons.Close, contentDescription = "Remove") }
                            }
                        }
                    }
                    // Each DialogNameField asks for the focus once the dialog's first frame has passed, the last one composed
                    // winning: the question takes it back on the frame after (a choice added later keeps it, as it should).
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        withFrameNanos { }
                        requester.requestFocus()
                    }
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
                    AnimatedVisibility(
                        options.size < Polls.MAX,
                        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec())
                    ) {
                        QuietButton(onClick = {
                            haptics.tick()
                            options.add(TextFieldState())
                        }) {
                            Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add a choice")
                        }
                    }
                }
            }
        },
        confirmButton = {
            BoldButton(onClick = onConfirm, enabled = ready, filled = true) { Text("Send") }
        },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * What a poll field's action key does: Compose's own default for its IME action, which DialogNameField's onDone stands in
 * for (Next and Previous move the focus, Done hides the keyboard); false for an action with no default.
 * https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/text/input/internal/TextFieldDecoratorModifier.kt#defaultKeyboardActionWithResult
 * not ported: onImeActionPerformed (DialogNameField's onKeyboardAction calls onDone, which calls this)
 */
private fun defaultKeyboardActionWithResult(imeAction: ImeAction, focusManager: FocusManager, keyboardController: SoftwareKeyboardController?): Boolean =
    when (imeAction) {
        ImeAction.Next -> {
            focusManager.moveFocus(FocusDirection.Next)
            true
        }
        ImeAction.Previous -> {
            focusManager.moveFocus(FocusDirection.Previous)
            true
        }
        ImeAction.Done -> {
            keyboardController?.hide()
            true
        }
        else -> false
    }

/**
 * A poll in its bubble: each choice a bar that fills with its share of
 * the votes, the user's own marked; a tap votes, another tap on the same
 * choice takes the vote back, a tap on another changes it.
 */
@Composable
internal fun PollCard(poll: Polls.Poll, counts: Map<String, Int>, mine: List<String>, onVote: (String?) -> Unit) {
    val haptics = rememberHaptics()
    val votes = Polls.tally(counts, poll.options.size)
    val total = votes.sum()
    val myChoice = mine.map(Polls::choiceOf).firstOrNull { it >= 0 } ?: -1
    val accent = MaterialTheme.colorScheme.primary
    val track = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.06f)
    // The bars on the theme's springs (Suite U19): the first growth on the slow spatial spec, each vote's share on the
    // default one, the chosen bar's press on the fast one.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Poll, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            // The question reads in its own direction, from its first strong letter, the layout's when it has none: a
            // left-to-right question in a right-to-left app keeps its "?" at its end, as a message's words do (MessageBody).
            // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/TextDirection.kt#Content
            Text(poll.question, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        // The bars grow in one after the other as the poll is first shown, as Material's FAB menu staggers its items.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/FloatingActionButtonMenu.kt#FloatingActionButtonMenuItemColumn
        // not ported: FloatingActionButtonMenuItemColumn (in ui/component/StaggeredEntrance.kt#rememberVisibleCount)
        val visibleCount = com.yaz.sms.ui.component.rememberVisibleCount(true, poll.options.size)
        poll.options.forEachIndexed { i, option ->
            val share = if (total > 0) votes[i] / total.toFloat() else 0f
            val grown by animateFloatAsState(if (i < visibleCount) 1f else 0f, motion.slowSpatialSpec(), label = "grown")
            val fill by animateFloatAsState(share, motion.defaultSpatialSpec(), label = "share")
            val chosen = i == myChoice
            val press = remember { Animatable(1f) }
            LaunchedEffect(chosen) {
                if (chosen) {
                    press.snapTo(0.94f)
                    press.animateTo(1f, motion.fastSpatialSpec())
                }
            }
            Box(
                Modifier
                    .padding(vertical = 3.dp)
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .graphicsLayer { scaleX = press.value; scaleY = press.value }
                    // Material 3's shape scale: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Shapes.kt
                    .clip(ShapeDefaults.Large)
                    .drawBehind {
                        val r = CornerRadius(ShapeDefaults.Large.topStart.toPx(size, this))
                        drawRoundRect(track, cornerRadius = r)
                        val w = size.width * fill * grown
                        // Light enough for the choice's words on it (point 78: 4.5:1 measured on the pictures).
                        if (w > 0f) drawRoundRect(accent.copy(alpha = if (chosen) 0.28f else 0.14f), size = Size(w, size.height), cornerRadius = r)
                    }
                    .clickable {
                        haptics.tick()
                        onVote(if (chosen) null else Polls.keys[i])
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // A choice in its own direction too (TextDirection.Content, as the question).
                    Text(option, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (chosen) Icon(AppIcons.Done, contentDescription = "Your vote", tint = accent, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                    if (total > 0) Text(
                        "${(share * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        // Measured on one's own bubble (ThreadScreen.kt#fadedInk, point 59).
                        // 0.8: the share sits on the choice's fill, where 0.7 fell to 4.37:1.
                        color = fadedInk(androidx.compose.material3.LocalContentColor.current, 0.8f, LocalBubbleGround.current),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
        Text(
            when {
                total == 0 -> "Tap a choice to vote"
                total == 1 -> "1 vote"
                else -> "$total votes"
            },
            style = MaterialTheme.typography.labelMedium,
            color = fadedInk(androidx.compose.material3.LocalContentColor.current, 0.7f, LocalBubbleGround.current),
            modifier = Modifier.padding(top = 6.dp, start = 2.dp)
        )
    }
}
