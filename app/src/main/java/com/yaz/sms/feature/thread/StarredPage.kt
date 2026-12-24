package com.yaz.sms.feature.thread

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yaz.sms.core.mms.mediaWord
import com.yaz.sms.feature.compose.shownName
import com.yaz.sms.data.settings.StarStore
import com.yaz.sms.data.settings.Stars
import com.yaz.sms.data.sms.Message
import com.yaz.sms.data.sms.Messages
import com.yaz.sms.ui.component.EmptyZone
import com.yaz.sms.ui.component.FloatingAction
import com.yaz.sms.ui.component.FloatingFrame
import com.yaz.sms.ui.component.FloatingTop
import com.yaz.sms.ui.component.HoldAction
import com.yaz.sms.ui.component.HoldMenu
import com.yaz.sms.ui.component.PageGutter
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.navigationBarBottom
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.icon.AppIcons
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.koin.compose.koinInject

/** What a starred message says in the list: its words, else a word for its media. */
internal fun starredText(m: Message): String =
    com.yaz.sms.core.sms.Markup.plain(com.yaz.sms.core.sms.Effects.plain(com.yaz.sms.core.sms.SmsReactions.plain(m.body)))
        .ifBlank { mediaWord(m.parts.firstOrNull()?.contentType) }

/**
 * The starred messages, newest first, each under the name of its conversation:
 * the page Zulip calls its starred messages narrow, a list of the messages that
 * carry the flag, each with the header of the conversation it belongs to, a tap
 * opening that conversation anchored at the message
 * (https://github.com/zulip/zulip-flutter/blob/main/lib/widgets/message_list.dart,
 * StarredMessagesNarrow: RecipientHeader on every message, tapOpensConversation,
 * the empty page saying how to star a message). On a pane of glass over a full
 * screen dialog like the Shared page. [thread] narrows it to one conversation
 * (the conversation's own search); null lists every conversation.
 * Messages deleted since are dropped from the stars as the list is read.
 */
@Composable
internal fun StarredPage(thread: Long?, titleOf: (Message) -> String, onOpen: (Message) -> Unit, onClose: () -> Unit) {
    val messages: Messages = koinInject()
    val store: StarStore = koinInject()
    val stars by store.stars.collectAsState()
    val changes by messages.changes.collectAsState()
    val asked = remember(stars, thread) { if (thread == null) stars.keys else Stars.inThread(stars, thread) }
    // Null until read, and null again when the store cannot be read: nothing is then taken for deleted.
    val found by produceState<List<Message>?>(null, asked, changes) { value = messages.byUid(asked) }
    LaunchedEffect(found) {
        val read = found ?: return@LaunchedEffect
        // What the store answered, plus the stars of other conversations that this page did not ask for.
        store.keepAlive(read.associate { it.uid to it.threadId } + stars.filter { thread != null && it.value != thread })
    }
    val shown = remember(found, stars) { found.orEmpty().filter { stars[it.uid] == it.threadId }.sortedByDescending { it.date } }
    val haptics = rememberHaptics()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PageBars()
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                // The title bare and pinned, no back arrow (Suite U10, requests.md point 36): the system back closes the
                // dialog (onDismissRequest). As Frontr's Settings: the title never moves (no scroll behaviour), the list
                // fades under it (softEdge) and starts 16 dp under the header's measured height, so a title wrapped at
                // 200 % never covers the first line; the lines on the page gutter.
                // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#SettingsScreen
                // not ported: SettingsListDetail, SettingsFoldedSections and the dialogs (a list of starred lines here)
                val list = rememberLazyListState()
                FloatingFrame(
                    bottom = navigationBarBottom(),
                    scroll = list,
                    softEdge = true,
                    top = { FloatingTop("Starred messages") }
                ) { padding ->
                    if (found != null && shown.isEmpty()) EmptyZone(
                        title = "No starred messages",
                        message = "Touch and hold a message, then choose Star.",
                        icon = AppIcons.Star,
                        modifier = Modifier.fillMaxSize().padding(padding)
                    ) else LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 16.dp, bottom = padding.calculateBottomPadding() + 32.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        items(shown, key = { it.uid }) { m ->
                            StarredLine(m, titleOf(m), onOpen = {
                                haptics.tick()
                                onOpen(m)
                            }, onUnstar = {
                                haptics.done()
                                store.toggle(m.uid, m.threadId)
                            })
                        }
                    }
                }
            }
        }
    }
}

/**
 * One starred message: its conversation's name, its words (or a word for its media) and its date. Swiped, the star
 * comes off, the star button does it too (Jetpack Compose's SwipeToDismissBox). Held, it opens the suite's long press
 * menu instead of acting at once (point 30): the line lifted over the blurred page with Open, Copy and Unstar under it,
 * as Frontr's FolderZone opens HoldMenu: a flag, the line's bounds, the line drawn again as `held`, the original hidden
 * while the menu is open.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FolderZone
 * not ported: editable (every starred line has its menu), the folder's Rename and Delete (Open, Copy, Unstar here)
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun StarredLine(m: Message, name: String, onOpen: () -> Unit, onUnstar: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value != SwipeToDismissBoxValue.Settled) onUnstar()
        value != SwipeToDismissBoxValue.Settled
    })
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var menuOpen by remember { mutableStateOf(false) }
    if (menuOpen) {
        val widthDp = with(LocalDensity.current) { bounds.width.toDp() }
        // The words alone are copied, never the word standing for a picture (ActionListPresenter's canBeCopied).
        val said = com.yaz.sms.core.sms.Markup.plain(com.yaz.sms.core.sms.Effects.plain(com.yaz.sms.core.sms.SmsReactions.plain(m.body)))
        HoldMenu(
            bounds = bounds,
            actions = listOfNotNull(
                HoldAction(AppIcons.Message, "Open", run = onOpen),
                if (canBeCopied(said)) HoldAction(AppIcons.Copy, "Copy") { copy(context, "Message", said) } else null,
                HoldAction(AppIcons.StarOutline, "Unstar", run = onUnstar)
            ),
            onDismiss = { menuOpen = false }
        ) {
            Box(Modifier.width(widthDp)) { StarredBody(m, name, {}, {}, {}) }
        }
    }
    SwipeToDismissBox(
        state = state,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .graphicsLayer { alpha = if (menuOpen) 0f else 1f },
        // Unstar shows only while the line is swiped, as the official TodoListItem draws its ground by dismissDirection:
        // at rest nothing lies under the line's glass.
        // https://github.com/android/snippets/blob/main/compose/snippets/src/main/java/com/example/compose/snippets/components/SwipeToDismissBox.kt#TodoListItem
        // not ported: the two colours of its grounds (the word and its star stand on the page), ListItem (StarredBody)
        backgroundContent = {
            when (state.dismissDirection) {
                SwipeToDismissBoxValue.Settled -> {}
                else -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    Icon(AppIcons.StarOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Unstar", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    ) {
        StarredBody(m, name, onOpen, {
            haptics.firm()
            menuOpen = true
        }, onUnstar)
    }
}

/**
 * The starred line's card, drawn in the list and again, lifted, in its menu, as Frontr's FolderBody beside FolderZone:
 * the zone with its tap and its long press (onHold), the name, the words and the date, the star button.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FolderBody
 * not ported: count, turn and the folder's rows (a starred line has none), onToggle, onRename, onDelete, onFile
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarredBody(m: Message, name: String, onOpen: () -> Unit, onHold: () -> Unit, onUnstar: () -> Unit) {
    val date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault()))
    val shape = ShapeDefaults.ExtraLarge
    ZoneSurface(
        shape = shape,
        modifier = Modifier.fillMaxWidth().clip(shape).combinedClickable(
            onClickLabel = "Open the conversation",
            onLongClickLabel = "More options",
            onClick = onOpen,
            onLongClick = onHold
        )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
            Column(Modifier.weight(1f)) {
                // The name is never cut before its second line (Suite U1, requests.md point 37): two lines, a word wider
                // than the line broken at a syllable with a hyphen, then the ellipsis; a number shown left to right (shownName).
                // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/Hyphens.kt#Hyphens
                // not ported: None, Unspecified, valueOf, toString (Hyphens' other values and its serialisation: a name takes Auto alone)
                Text(
                    shownName(name),
                    style = MaterialTheme.typography.titleSmall.copy(hyphens = Hyphens.Auto),
                    // The card is clear glass: the ground's halos show through it, so the name takes the headings' ink.
                    color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(starredText(m), style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FloatingAction(AppIcons.Star, "Unstar", onUnstar, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
