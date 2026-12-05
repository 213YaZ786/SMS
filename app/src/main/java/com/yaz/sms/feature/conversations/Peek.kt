package com.yaz.sms.feature.conversations

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.yaz.sms.core.dial.NumberActions
import com.yaz.sms.core.mms.mediaWord
import com.yaz.sms.core.sms.PendingSends
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.sms.Box as MessageBox
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.data.sms.Message
import com.yaz.sms.data.sms.Messages
import com.yaz.sms.ui.component.BlurBehind
import com.yaz.sms.ui.component.ContactAvatar
import com.yaz.sms.ui.component.DropdownMenuGroup
import com.yaz.sms.ui.component.DropdownMenuItem
import com.yaz.sms.ui.component.FloatingPane
import com.yaz.sms.ui.component.GroupSpacing
import com.yaz.sms.ui.component.HoldAction
import com.yaz.sms.ui.component.PageGutter
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.rememberCrossWindowBlur
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.glass.LocalGlassBackdrop
import com.yaz.sms.ui.icon.AppIcons
import org.koin.compose.koinInject

/**
 * A glance at a conversation without leaving the list, held up in glass:
 * its last messages, a field to answer on the spot, and what can be done
 * with it. It is marked read only when answered or opened.
 * Held as the suite's long press (the user, 2026-12-02, on Frontr's: "assure toi de corriger partout", "centered
 * horizontally et vertically toujours"): the app blurs its own screen behind it (BlurBehind, as HoldMenu), the glance
 * and its actions are one block centred both ways in the room the system bars and the keyboard leave, rising on
 * the theme's default spatial spring and closing as HoldMenu does; the actions are GlassMenu's groups under the glance
 * ([PeekGroups]), the ones that take something away (Report spam, Block, Trash) in a last group, in red.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/feature/conversations/Peek.kt#Peek
 * https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
 * not ported: Action (the old look: a round glass pane per action, its word under it, in a FlowRow)
 */
@Composable
internal fun Peek(
    c: Conversation,
    title: String,
    photo: String?,
    look: com.yaz.sms.core.dial.ContactLook.Look?,
    pinned: Boolean,
    archived: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onPin: (Boolean) -> Unit,
    onArchive: (Boolean) -> Unit,
    onRead: () -> Unit,
    /** Marks the conversation unread (Signal's handleMarkAsUnread), in the caller. */
    onUnread: () -> Unit = {},
    onDelete: () -> Unit,
    /** Starts the multi select on this conversation (AOSP Messaging's select mode). */
    onSelect: () -> Unit = {},
    /** Report spam (Google Messages): asks first, in the caller's dialog; shown for a person with a number. */
    onReportSpam: (() -> Unit)? = null,
    /** Not spam, for a conversation in Spam. */
    onNotSpam: (() -> Unit)? = null,
    /** Block the number, asked first by the caller (the Spam list's Block). */
    onBlock: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val messages: Messages = koinInject()
    val scope = rememberCoroutineScope()
    var last by remember { mutableStateOf<List<Message>>(emptyList()) }
    // The glance shows four messages: only those are read, not a page of 200.
    LaunchedEffect(c.threadId) { last = messages.thread(c.threadId, PEEK_MESSAGES) }
    var text by remember { mutableStateOf("") }
    val sends: PendingSends = koinInject()
    val store: SettingsStore = koinInject()
    // The thread's own path for a reply (ThreadScreen.queue): PendingSends, so the chat when the person has it, an
    // address without a number kept off SMS, One SMS each for a marked group, and the undo delay. It answers whether the
    // message was handed over: false (nobody to write to, SMS not the messaging app) leaves Peek open with its words.
    // Not ported: sentEffects, playing, quote (a reply here has no effect, no quote), mentionsWire (no mentions in a glance).
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/thread/ThreadScreen.kt#queue
    fun queue(text: String, sub: Int, attachments: List<com.yaz.sms.core.mms.Attachment>, quoted: String?): Boolean {
        if (c.addresses.none { it.isNotBlank() }) {
            android.widget.Toast.makeText(context, "Nobody to write to in this conversation", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        if (android.provider.Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) {
            android.widget.Toast.makeText(context, "SMS must be your messaging app to send", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        val seconds = store.current.undoSeconds
        val p = PendingSends.Waiting(
            key = System.nanoTime(), text = text, sub = sub, attachments = attachments, quoted = quoted, effect = null,
            people = c.addresses, thread = c.threadId, wire = null, seconds = seconds,
            dueAt = android.os.SystemClock.elapsedRealtime() + seconds * 1000L
        )
        if (seconds <= 0) sends.sendNow(p) else sends.queue(p)
        return true
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    // HoldMenu's lift and fade (the panes kit's, Frontr's): [rise] 0 at rest, 1 shown; [fade] the veil, the blur and the
    // block going out. Rises from a little lower and smaller on the theme's default spatial spring (MotionScheme.expressive()'s
    // defaultSpatialSpec, HoldMenu's SpringDefaultSpatialDamping and Stiffness); the blur and the dim rise with it.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/component/HoldMenu.kt#HoldMenu
    // not ported: HoldMenu (the item's travel, the reactions bar, held and the stacking by priority: Peek draws its own glance)
    // not ported: xFor (the block is centred by Alignment.Center in the room the bars leave)
    val rise = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    var closing by remember { mutableStateOf(false) }
    var dialogWindow by remember { mutableStateOf<android.view.Window?>(null) }
    LaunchedEffect(Unit) { rise.animateTo(1f, motion.defaultSpatialSpec()) }
    // HoldMenu's close: the block sinks back while the veil, the blur and the block fade, then the window hides and Peek
    // is dismissed in the same frame; [after] runs once it is gone. The fade on the theme's default effects spring
    // (Suite U19) where HoldMenu keeps SystemUI's 250 ms accelerate.
    fun close(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            val fading = launch { fade.animateTo(0f, motion.defaultEffectsSpec()) }
            rise.animateTo(0f, motion.defaultSpatialSpec())
            fading.join()
            dialogWindow?.decorView?.visibility = android.view.View.INVISIBLE
            onDismiss()
            after()
        }
    }
    // What can be done with the conversation, in Peek's order; what takes something away (Report spam, Block, Trash)
    // flagged danger, so it goes last, in red. Signal's conversation menu: Read on an unread conversation, Unread on a
    // read one, named as the card's menu names them. Each runs once Peek is gone (close), but Trash, which asks first
    // over the glance.
    val trash = HoldAction(AppIcons.Delete, "Trash", danger = true) { confirmDelete = true }
    val actions = listOfNotNull(
        if (onNotSpam != null) HoldAction(AppIcons.ReportOff, "Not spam") { onNotSpam() } else null,
        HoldAction(AppIcons.PushPin, if (pinned) "Unpin" else "Pin") { onPin(!pinned) },
        if (c.unread > 0) HoldAction(AppIcons.DoneAll, "Mark read") { onRead() }
        else HoldAction(AppIcons.MarkUnread, "Mark unread") { onUnread() },
        HoldAction(if (archived) AppIcons.Unarchive else AppIcons.Archive, if (archived) "Unarchive" else "Archive") { onArchive(!archived) },
        if (!c.group && c.address.count(Char::isDigit) >= 3) HoldAction(AppIcons.Call, "Call") { NumberActions.dial(context, c.address) } else null,
        HoldAction(AppIcons.SelectAll, "Select") { onSelect() },
        if (onReportSpam != null) HoldAction(AppIcons.Report, "Report spam", danger = true) { onReportSpam() } else null,
        if (onBlock != null) HoldAction(AppIcons.Block, "Block", danger = true) { onBlock() } else null,
        trash
    )

    // A window of its own over the list, which the app blurs behind it, as HoldMenu's: Dialog with
    // usePlatformDefaultWidth = false and decorFitsSystemWindows = false, so the block is placed in the room the
    // system bars and the keyboard leave (WindowInsets.safeDrawing).
    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val dialogView = LocalView.current
        LaunchedEffect(dialogView) { dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window }
        // Blur and dim rise with the lift and fall with the close, the window's own animations off.
        BlurBehind(
            radiusDp = 24,
            blur = rememberCrossWindowBlur(),
            strength = { minOf(rise.value.coerceIn(0f, 1f), fade.value) },
            noWindowAnimation = true
        )
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = { close() })
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            // The glance and its groups, one block centred both ways (Alignment.Center); taller than the room (the
            // 200 % font, the keyboard up), it scrolls from its top.
            Column(
                Modifier
                    .graphicsLayer {
                        val s = 0.86f + 0.14f * rise.value
                        scaleX = s
                        scaleY = s
                        translationY = (1f - rise.value) * 60f
                        alpha = minOf(rise.value.coerceIn(0f, 1f), fade.value)
                    }
                    .verticalScroll(rememberScrollState())
                    // The page gutter at its sides (Insets.kt's PageGutter, point 36), as Frontr's post page sets its rows
                    // on the page's gutter so one line runs down the screen.
                    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/post/PostDetailScreen.kt#L307-L310
                    .padding(horizontal = PageGutter, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ZoneSurface(
                    // Material 3's shape scale: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Shapes.kt#ShapeDefaults
                    shape = ShapeDefaults.ExtraLarge,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // The face and the name, one group centred on the row, as every row of the menu under it.
                        // At Material's minimum interactive size (48 dp) inside its clickable: the node lays out at least
                        // that and centres the face and the name in it.
                        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            modifier = Modifier.fillMaxWidth().clickable {
                                haptics.tick()
                                onOpen()
                            }.minimumInteractiveComponentSize()
                        ) {
                            ContactAvatar(title, photo, 36.dp, look = look)
                            // Two lines before the ellipsis, broken between words, a word wider than the line at a syllable,
                            // as the conversation card's name (ConversationsScreen's ConversationLine, point 54).
                            // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/Hyphens.kt#Hyphens
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.Auto),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        last.forEach { m ->
                            val mine = m.box != MessageBox.RECEIVED
                            Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                                ZoneSurface(
                                    shape = ShapeDefaults.Large,
                                    accent = mine,
                                    modifier = Modifier.widthIn(max = 360.dp)
                                ) {
                                    Text(
                                        m.body.ifBlank { mediaWord(m.parts.firstOrNull()?.contentType) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            // The quick reply as the composer's field: on the page's pane shape (ShapeDefaults.ExtraLarge), at
                            // least Material's minimum interactive size tall (LocalMinimumInteractiveComponentSize). Its words
                            // and their hint inside BasicTextField's decorationBox over that minimum height, as OutlinedTextField
                            // lays its decoration inside BasicTextField over defaultMinSize: the whole pane is the field, and
                            // TalkBack's target.
                            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/OutlinedTextField.kt#L327-L410
                            // not ported: the label, the icons, the prefix and suffix, the supporting text, the error and
                            // the outline of OutlinedTextFieldDefaults.DecorationBox (the hint alone, the pane is the container)
                            FloatingPane(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.weight(1f)) {
                                BasicTextField(
                                    value = text,
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = LocalMinimumInteractiveComponentSize.current),
                                    onValueChange = { text = it },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = LocalContentColor.current),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    maxLines = 4,
                                    decorationBox = @Composable { innerTextField ->
                                        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                                            if (text.isEmpty()) Text("Quick reply", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            innerTextField()
                                        }
                                    }
                                )
                            }
                            FloatingPane(shape = CircleShape, accent = text.isNotBlank(), onClick = {
                                if (text.isBlank()) return@FloatingPane
                                // The result checked: on a refusal Peek stays open, the words kept in its field.
                                if (!queue(text, android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID, emptyList(), null)) {
                                    haptics.reject()
                                    return@FloatingPane
                                }
                                haptics.done()
                                messages.markRead(c.threadId)
                                close()
                            }, modifier = Modifier.size(52.dp)) {
                                // The composer's Send: a round of 52 dp (Composer.kt), its icon at 24 dp.
                                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                                    Icon(AppIcons.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                PeekGroups(actions) { action -> if (action === trash) action.run() else close(action.run) }
            }
        }
        if (confirmDelete) {
            // The list's own question (ConversationsScreen.kt's TrashDialog, Frontr's DeleteFolderDialog laid).
            TrashDialog(
                count = 1,
                onDelete = {
                    confirmDelete = false
                    haptics.firm()
                    close(onDelete)
                },
                onDismiss = { confirmDelete = false }
            )
        }
    }
}

/** How many messages a glance reads. */
private const val PEEK_MESSAGES = 4

/**
 * Peek's actions as Material 3 Expressive's grouped menu in this kit's glass, laid as HoldMenu's HoldPalette lays a
 * held item's: GlassMenu.kt's DropdownMenuGroup and DropdownMenuItem, the groups spaced by GroupSpacing, each group's
 * shape by its index and the count. Every action that takes nothing away in a first group, in Peek's order; the
 * dangerous ones in a last group, text and leadingIcon in the error colour. Each row is DropdownMenuItemContent's: the
 * whole row the tap target, at least 48 dp high, its leadingIcon and text one group centred both ways. The column is
 * GlassMenu's width, 280 dp at most. As HoldMenu's HoldPalette, each group grows in a beat after the one above it
 * ([popIn]) and each row rises into it, one after the other, on the theme's fast spatial spring (Suite U19); a tap hands
 * the action to [onPick], which runs it once Peek is gone.
 * https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#DropdownMenuItemContent
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/component/HoldMenu.kt#HoldPalette
 * not ported: DropdownMenuItemContent (GlassMenu.kt's own port of it, which its DropdownMenuItem draws each row with)
 * not ported: maxHeight (Peek's whole block scrolls when taller than the room, so the groups never scroll alone)
 * not ported: onNatural (nothing stacks the groups against an item here)
 */
@Composable
private fun PeekGroups(actions: List<HoldAction>, onPick: (HoldAction) -> Unit) {
    val motion = MaterialTheme.motionScheme
    val groups = listOf(actions.filterNot { it.danger }, actions.filter { it.danger }).filter { it.isNotEmpty() }
    // Over the blurred screen in a window of its own the groups float on no backdrop, as HoldMenu's do.
    CompositionLocalProvider(LocalGlassBackdrop provides null) {
        Column(Modifier.widthIn(max = PeekMenuWidth), verticalArrangement = Arrangement.spacedBy(GroupSpacing)) {
            groups.forEachIndexed { index, group ->
                Box(Modifier.popIn(index + 1)) {
                    DropdownMenuGroup(index = index, count = groups.size) {
                        group.forEachIndexed { i, action ->
                            val order = groups.take(index).sumOf { it.size } + i
                            val rise = remember { Animatable(1f) }
                            LaunchedEffect(Unit) {
                                delay(30L * order)
                                rise.animateTo(0f, motion.fastSpatialSpec())
                            }
                            val color = if (action.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            Box(
                                Modifier.graphicsLayer {
                                    translationY = rise.value * 8.dp.toPx()
                                    alpha = (1f - rise.value).coerceIn(0f, 1f)
                                }
                            ) {
                                DropdownMenuItem(
                                    text = action.label,
                                    onClick = { onPick(action) },
                                    color = color,
                                    leadingIcon = {
                                        Icon(
                                            action.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                            tint = if (action.danger) color else LocalContentColor.current
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// GlassMenu.kt's MenuWidth (private there): the grouped menu's width, as HoldMenu's HoldMenuWidth.
private val PeekMenuWidth = 280.dp

/**
 * Grows from small with a spring, the second part a beat after the first: HoldMenu's popIn, on the theme's fast spatial
 * spring (Suite U19) where HoldMenu keeps its own.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/component/HoldMenu.kt#popIn
 * not ported: HoldPalette (PeekGroups above is its port)
 */
@Composable
private fun Modifier.popIn(order: Int): Modifier {
    val motion = MaterialTheme.motionScheme
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(30L * order)
        grow.animateTo(1f, motion.fastSpatialSpec())
    }
    return graphicsLayer {
        val s = 0.6f + 0.4f * grow.value
        scaleX = s
        scaleY = s
        alpha = grow.value.coerceIn(0f, 1f)
    }
}
