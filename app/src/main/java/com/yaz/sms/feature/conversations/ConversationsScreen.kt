package com.yaz.sms.feature.conversations

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.Hyphens
import com.yaz.sms.feature.compose.shownNumber
import com.yaz.sms.core.dial.NumberActions
import com.yaz.sms.core.dial.Numbers
import com.yaz.sms.core.dial.T9
import com.yaz.sms.core.sms.Filter
import com.yaz.sms.core.sms.Lists
import com.yaz.sms.core.sms.SpamJudge
import com.yaz.sms.data.contacts.PhoneBook
import com.yaz.sms.data.contacts.PhoneIndex
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.settings.SpamStore
import com.yaz.sms.data.settings.Spams
import com.yaz.sms.data.settings.Trash
import com.yaz.sms.data.settings.TrashStore
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.data.sms.Messages
import com.yaz.sms.feature.main.RESTRICTED_SETTINGS
import com.yaz.sms.feature.main.RestrictedSettings
import com.yaz.sms.feature.main.SetupStep
import com.yaz.sms.feature.main.TabFrame
import com.yaz.sms.feature.main.rememberSetup
import com.yaz.sms.core.dial.People
import com.yaz.sms.feature.thread.Delivery
import com.yaz.sms.navigation.ComposeButtonMargin
import com.yaz.sms.navigation.ComposeButtonSize
import com.yaz.sms.ui.component.ContactAvatar
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import com.yaz.sms.ui.component.DropdownMenuGroup
import com.yaz.sms.ui.component.GlassMenu
import com.yaz.sms.ui.component.MenuPill
import com.yaz.sms.ui.component.HoldAction
import com.yaz.sms.ui.component.HoldMenu
import com.yaz.sms.ui.component.SelectableDropdownMenuItem
import com.yaz.sms.ui.component.TopActionSize
import com.yaz.sms.ui.component.EmptyZone
import com.yaz.sms.ui.component.FloatingPane
import com.yaz.sms.ui.component.LoadingMark
import com.yaz.sms.ui.component.PillItem
import com.yaz.sms.ui.component.PillMenu
import com.yaz.sms.ui.component.PillMotion
import com.yaz.sms.ui.component.SearchPill
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.component.rememberPillMenu
import com.yaz.sms.ui.icon.AppIcons
import org.koin.compose.koinInject


/**
 * The conversations, on the whole screen under floating glass: who waits
 * for an answer on top, then pinned ones, then the newest. A tap opens
 * one, a long press offers the rest.
 */
@Composable
fun ConversationsScreen(onOpenSettings: () -> Unit, onOpenThread: (Long, String) -> Unit, openThread: Long? = null) {
    val messages: Messages = koinInject()
    val chat: com.yaz.sms.core.chat.RichChat = koinInject()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val book: PhoneBook = koinInject()
    val store: SettingsStore = koinInject()
    // Read again on each return: the role may have been given meanwhile.
    LifecycleResumeEffect(Unit) {
        messages.refresh()
        if (book.canRead()) book.refresh()
        onPauseOrDispose { }
    }
    val all by messages.conversations.collectAsState()
    // The Trash keeps conversations apart, 30 days (data/settings/TrashStore.kt); a trashed
    // conversation is not read, warmed, answered or announced while it is there.
    val trash: TrashStore = koinInject()
    val trashed by trash.items.collectAsState()
    val live = remember(all, trashed) { all.filterNot { Lists.isTrashed(it, trashed) } }
    // The newest conversations ready before a tap (their latest messages laid out), while this list shows.
    val ahead = live.take(6).map { it.threadId to it.date }
    androidx.compose.runtime.LaunchedEffect(ahead) {
        ahead.forEach { (t, date) -> if (warmed[t] != date) { com.yaz.sms.feature.thread.ThreadsAhead.forget(t); warmed[t] = date } }
        com.yaz.sms.feature.thread.ThreadsAhead.warm(messages, ahead.map { it.first })
    }
    val loaded by messages.loaded.collectAsState()
    // The read itself failed (Messages.failed): the list says so, with Retry, rather than "No messages yet".
    val failedRead by messages.failed.collectAsState()
    val contacts by book.entries.collectAsState()
    val settings by store.settings.collectAsState()
    val context = LocalContext.current
    val index = remember(contacts, com.yaz.sms.core.dial.PrivateNames.version.intValue) { PhoneIndex(contacts, Numbers.countryIso(context)) }
    // The list of dangerous sites is kept a day fresh while the app is in front (Android
    // gives an app started in the background for a message no network).
    androidx.compose.runtime.LaunchedEffect(settings.checkLinks) {
        if (settings.checkLinks) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.yaz.sms.core.link.BadHosts.refresh(context) }
    }
    // Spam (SpamJudge): the senders reported or cleared answer at once, the classifier trained on the
    // labelled messages follows off the main thread (SpamStore.filter). The classifier judges only a
    // sender not in the contacts, with fewer than three replies and no encrypted chat. Each
    // conversation's verdict is kept while its newest message and its known state stay the same,
    // so a change of the store reads only what moved.
    val spamStore: SpamStore = koinInject()
    val spamData by spamStore.data.collectAsState()
    val spamFilter by androidx.compose.runtime.produceState(spamStore.filter(spamData, withModel = false), spamData) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { spamStore.filter(spamData) }
    }
    val chatLinks by chat.links.collectAsState()
    // The chat's read marks, for the delivery tick of the user's own newest message.
    val chatRefs by chat.refs.collectAsState()
    val kept = remember { HashMap<Long, Pair<List<Any>, Boolean>>() }
    val spamThreads: Set<Long> = remember(all, index, chatLinks, settings.spamProtection, spamFilter) {
        if (!settings.spamProtection) emptySet() else buildSet {
            for (c in all) {
                val isKnown = SpamJudge.isKnown(index.find(T9.clean(c.address)) != null, c.sent) ||
                    (!c.group && chat.linkFor(c.address) != null)
                val key = listOf<Any>(c.date, c.snippet, c.fromMe, isKnown, spamFilter)
                val spam = kept[c.threadId]?.takeIf { it.first == key }?.second
                    ?: SpamJudge.isSpam(c, isKnown, spamFilter).also { kept[c.threadId] = key to it }
                if (spam) add(c.threadId)
            }
        }
    }
    // Unknown senders (core/sms/Unknown): nobody is unknown until the contacts are read, or without their permission.
    val bookLoaded by book.loaded.collectAsState()
    val unknownThreads: Set<Long> = remember(all, index, bookLoaded, settings.filterUnknown) {
        if (!settings.filterUnknown || !bookLoaded || !book.canRead()) emptySet() else buildSet {
            val contactLookup = com.yaz.sms.core.sms.ContactLookup { index.find(T9.clean(it)) != null }
            for (c in all) {
                val sent = c.sent > 0 || c.fromMe
                if (c.addresses.all { com.yaz.sms.core.sms.rawCategorize(it, "", contactLookup, sent) == com.yaz.sms.core.sms.Category.UNKNOWN }) add(c.threadId)
            }
        }
    }
    // Everything together, SMS and chat; the archive behind its button.
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    if (filter == Filter.UNKNOWN && !settings.filterUnknown) filter = Filter.ALL
    var query by rememberSaveable { mutableStateOf("") }

    fun nameOf(c: Conversation): String? =
        if (c.group) settings.groupNames[c.threadId] ?: c.addresses.joinToString(", ") { a -> index.find(T9.clean(a))?.name?.substringBefore(' ') ?: Numbers.format(context, a) }
        // Someone with no number goes by the name they chose in the chat.
        else if ('@' in c.address) chat.nameFor(c.address) ?: c.address.substringBefore('@')
        else index.find(T9.clean(c.address))?.name
    // What was just done, waiting its few seconds to be taken back (the Undo pane): Trash, archive, block.
    var undoing by remember { mutableStateOf<UndoOffer?>(null) }
    val undoWords = remember { arrayOfNulls<UndoOffer>(1) }
    // Conversations whose deletion Android refused, how many (the dialog with the role button).
    var deleteFailed by remember { mutableStateOf(0) }
    val notifier = remember { com.yaz.sms.core.sms.MessageNotifier(context) }
    val setup = rememberSetup()
    val say: (String) -> Unit = { words -> android.widget.Toast.makeText(context, words, android.widget.Toast.LENGTH_SHORT).show() }
    // The threads the store holds now: a selection or a pin list may name some that are gone.
    val existing = remember(all) { all.mapTo(HashSet()) { it.threadId } }
    // A trashed conversation tapped: it is restored to be read.
    var restoring by remember { mutableStateOf<Conversation?>(null) }
    val rememberedHaptics = rememberHaptics()
    // The words of the messages themselves, as AOSP Messaging's SearchActivity finds them (Messages.search, the
    // provider's text search), asked off the main thread once the typing has paused for 300 ms. Kept with the
    // query it answers, so a stale answer never lights a conversation for the next letters.
    val bodies by androidx.compose.runtime.produceState(Pair("", emptyMap<Long, com.yaz.sms.data.sms.Found>()), query, all) {
        val q = query.trim()
        if (q.isEmpty()) {
            value = Pair("", emptyMap())
        } else {
            kotlinx.coroutines.delay(300)
            value = Pair(q, messages.search(q).associateBy { it.threadId })
        }
    }
    // Names, numbers and the newest message first, then the conversations only an older message matches (with the
    // words found, which stand under the name in place of the last message).
    val searched = remember(all, filter, settings.pinned, settings.archived, trashed, query, index, spamThreads, unknownThreads, bodies) {
        // Case and accents folded as the new message picker does (People.plain), a number found with or without spaces (T9.clean).
        val q = People.plain(query.trim())
        val digits = if (query.any(Char::isLetter)) "" else T9.clean(query.filterNot(Char::isWhitespace)).filter(Char::isDigit)
        // The pins stay in the order the user pinned them.
        val listed = Lists.shown(all, filter, settings.pinned, settings.archived, trashed = trashed, spam = spamThreads, unknown = unknownThreads)
            .let { list -> list.filter { it.threadId in settings.pinned }.sortedBy { settings.pinned.indexOf(it.threadId) } + list.filterNot { it.threadId in settings.pinned } }
        if (q.isEmpty()) Pair(listed, emptyMap<Long, com.yaz.sms.data.sms.Found>())
        else {
            val (named, rest) = listed.partition { c ->
                nameOf(c)?.let { People.plain(it).contains(q) } == true ||
                    c.addresses.any { a -> People.plain(a).contains(q) || (digits.isNotEmpty() && T9.clean(a).contains(digits)) } ||
                    People.plain(c.snippet).contains(q)
            }
            val inside = if (bodies.first == query.trim()) bodies.second else emptyMap()
            val older = rest.filter { it.threadId in inside }
            Pair(named + older, older.associate { it.threadId to inside.getValue(it.threadId) })
        }
    }
    val shown = searched.first
    val olderFound = searched.second
    // The code chip comes only from a conversation the inbox shows: not archived, not in Spam.
    val code = remember(live, settings.archived, spamThreads) {
        Lists.latestCode(live.filter { !Lists.isArchived(it, settings.archived) && it.threadId !in spamThreads }, System.currentTimeMillis())
    }
    // What Spam holds, on its chip.
    val spamCount = remember(all, settings.archived, trashed, spamThreads) {
        all.count { it.threadId in spamThreads && !Lists.isArchived(it, settings.archived) && !Lists.isTrashed(it, trashed) }
    }
    // What the Unread entry of the filter menu would show, the same rule as the list.
    val unreadCount = remember(all, settings.pinned, settings.archived, trashed, spamThreads, unknownThreads) {
        Lists.shown(all, Filter.UNREAD, settings.pinned, settings.archived, trashed = trashed, spam = spamThreads, unknown = unknownThreads).size
    }
    // The unread conversations among the unknown senders, on their entry.
    val unknownCount = remember(all, settings.archived, trashed, spamThreads, unknownThreads) {
        Lists.shown(all, Filter.UNKNOWN, emptyList(), settings.archived, trashed = trashed, spam = spamThreads, unknown = unknownThreads).count { it.unread > 0 }
    }
    // Conversations the store no longer holds leave the Trash's list.
    androidx.compose.runtime.LaunchedEffect(all) {
        if (all.isNotEmpty()) trash.keepThreads(all.mapTo(HashSet()) { it.threadId })
    }
    var servicesOpen by rememberSaveable { mutableStateOf(false) }
    var peeking by remember { mutableStateOf<Conversation?>(null) }
    // The card held by a long press, with its bounds in the window: lifted in place over the blurred list (HoldMenu).
    var holding by remember { mutableStateOf<Pair<Conversation, androidx.compose.ui.geometry.Rect>?>(null) }
    // Several conversations taken at once (AOSP Messaging's multi select,
    // MultiSelectActionModeCallback): archive, read, block or delete in one go.
    var picked by remember { mutableStateOf<Set<Long>?>(null) }
    var confirmTrashMany by remember { mutableStateOf(false) }
    var confirmBlockMany by remember { mutableStateOf(false) }
    // Conversations to delete for good, taken from the Trash; emptying says it was all of it.
    var forever by remember { mutableStateOf<Set<Long>?>(null) }
    var emptying by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(picked != null) { picked = null }
    // The list moves under a selection: what was taken and is gone leaves it, and an empty one ends it.
    androidx.compose.runtime.LaunchedEffect(existing) {
        val taking = picked ?: return@LaunchedEffect
        val still = taking.filterTo(HashSet()) { it in existing }
        if (still.size != taking.size) picked = still.ifEmpty { null }
    }
    // No "To answer" cards (the user, 2026-10-28): the pinned faces and the unread counts say it already.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    // Into the Trash: nothing is deleted, the date of each conversation's newest message is kept
    // as its cutoff. Same cutoff rule as AOSP Messaging's DeleteConversationAction
    // (https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/datamodel/action/DeleteConversationAction.java);
    // the time to keep and the list of what waits are Aves' bin (https://github.com/deckerst/aves/blob/develop/lib/model/source/trash.dart),
    // and the move is Fossify Messages' moveMessageToRecycleBin (https://github.com/FossifyOrg/Messages, extensions/Context.kt).
    fun moveToTrash(those: Collection<Conversation>) {
        trash.trash(those.associate { it.threadId to it.date })
        // The notification of a conversation put away goes with it.
        those.forEach { notifier.cancel(it.threadId) }
    }

    // The Trash with its Undo pane, shaped like onActionBarArchive's snackbar (its undoRunnable does the other way):
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/AbstractConversationListActivity.java#L146-L176
    fun onActionBarTrash(conversations: Collection<Conversation>) {
        val conversationIds = conversations.map { it.threadId }
        if (conversationIds.isEmpty()) return
        moveToTrash(conversations)
        val undoRunnable = { trash.restore(conversationIds) }
        undoing = UndoOffer("Moved to Trash", undoRunnable)
    }

    // Archive and unarchive in one function, AOSP Messaging's onActionBarArchive(conversations, isToArchive): each
    // conversation archived or not, an undoRunnable that does the other way, the message in a snackbar with Undo,
    // the selection left. Signal's handleArchive and handleUnarchive are the same two ways (selectedConversations,
    // count, snackBarTitle, the selection ended).
    // Not ported: handleArchive, handleUnarchive (both are this function with isToArchive), showProgress, progressDialog,
    // dismissProgressDialog, SignalProgressDialog (the store is written at once, nothing to wait for), Completable and
    // lifecycleDisposable (RxJava off-thread work: store.update is not on the main thread),
    // mainNavigationViewModel.getSnackbarRegistry (this screen's Undo pane), UpdateConversationArchiveStatusAction
    // (Android's SMS store has no archive: Settings keeps thread to date).
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/AbstractConversationListActivity.java#L146-L176
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListFragment.java#handleArchive
    fun onActionBarArchive(conversations: Collection<Conversation>, isToArchive: Boolean) {
        val selectedConversations = conversations.toList()
        val count = selectedConversations.size
        if (count == 0) return
        val conversationIds = selectedConversations.mapTo(LinkedHashSet()) { it.threadId }
        val snackBarTitle = when {
            isToArchive && count == 1 -> "Archived"
            isToArchive -> "$count archived"
            count == 1 -> "Moved to inbox"
            else -> "$count moved to inbox"
        }
        store.update { s ->
            s.copy(archived = if (isToArchive) s.archived + selectedConversations.map { it.threadId to it.date } else s.archived - conversationIds)
        }
        if (isToArchive) conversationIds.forEach { notifier.cancel(it) }
        picked = null
        val undoRunnable = { onActionBarArchive(selectedConversations, !isToArchive) }
        undoing = UndoOffer(snackBarTitle, undoRunnable)
    }

    // Signal's handlePin: the conversations not pinned yet in the order given (LinkedHashSet), more than the limit
    // refused with its words, the selection ended. Signal's limit is 3 chats; this list shows nine faces.
    // Not ported: SimpleTask, SignalExecutors.BOUNDED, ThreadTable.pinConversations, ConversationUtil.refreshRecipientShortcuts
    // (the pin is Settings' list, kept in the order pinned), RemoteConfig.pinnedChatLimit (PINNED_FACES_MAX).
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListFragment.java#handlePin
    fun handlePin(conversations: Collection<Conversation>) {
        val toPin = conversations.filter { it.threadId !in settings.pinned }.mapTo(LinkedHashSet()) { it.threadId }
        val pinnedCount = settings.pinned.count { it in existing }
        if (toPin.size + pinnedCount > PINNED_FACES_MAX) {
            rememberedHaptics.reject()
            say("Up to $PINNED_FACES_MAX pinned conversations")
            picked = null
            return
        }
        store.update { s -> s.copy(pinned = s.pinned + toPin.filterNot { it in s.pinned }) }
        picked = null
    }

    // Signal's handleUnpin.
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListFragment.java#handleUnpin
    fun handleUnpin(ids: Collection<Long>) {
        store.update { s -> s.copy(pinned = s.pinned - ids.toSet()) }
        picked = null
    }

    // Signal's handleMarkAsUnread: setForcedUnread off the main thread, then the selection ended. Android's store has
    // no forced flag: the newest message received in each thread is set unread (setForcedUnread below).
    // Not ported: SimpleTask (a coroutine does it), SignalDatabase.threads() (Telephony's providers).
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListFragment.java#handleMarkAsUnread
    fun handleMarkAsUnread(conversations: Collection<Conversation>) {
        val ids = conversations.map { it.threadId }
        scope.launch {
            val marked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { setForcedUnread(context, ids) }
            if (!marked) {
                rememberedHaptics.reject()
                say("Could not mark as unread")
            }
            picked = null
        }
    }

    // AOSP Messaging's onActionBarBlock: the destinations blocked, then onUpdateDestinationBlockedAction: on success a
    // snackbar whose Undo (undoRunnable) unblocks them; on failure an error.
    // Not ported: AlertDialog (the screens' own confirm dialogs ask first), UpdateDestinationBlockedAction (Android's
    // BlockedNumberContract is written by NumberActions), SnackBarInteraction, exitMultiSelectState (picked = null by the caller).
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/AbstractConversationListActivity.java#L193-L227
    fun onActionBarBlock(conversations: Collection<Conversation>) {
        scope.launch {
            val blocked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                conversations.filter { NumberActions.block(context, it.address) }
            }
            val success = blocked.isNotEmpty()
            if (!success) {
                rememberedHaptics.reject()
                say("Could not block")
                return@launch
            }
            if (blocked.size < conversations.size) say("Could not block ${conversations.size - blocked.size}")
            val undoRunnable = {
                scope.launch { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { blocked.forEach { NumberActions.unblock(context, it.address) } } }
                Unit
            }
            undoing = UndoOffer("Blocked", undoRunnable)
        }
    }

    // Report spam and Not spam on a conversation, as Google Messages offers them
    // (https://support.google.com/messages/answer/9061432): the sender is reported or cleared and the
    // messages received from it train the classifier (SpamStore, SpamBlocker's LocalAI.kt updateCategory:
    // spam or ham). Report spam may block the number too, a box of its confirmation.
    var reporting by remember { mutableStateOf<Conversation?>(null) }
    var blocking by remember { mutableStateOf<Conversation?>(null) }
    fun reportSpam(c: Conversation, block: Boolean) {
        scope.launch {
            spamStore.report(SpamJudge.senderKey(c.address), Spams.received(messages.thread(c.threadId, Spams.MAX_PER_REPORT * 2)))
            if (block) onActionBarBlock(listOf(c))
        }
    }
    fun notSpam(c: Conversation) {
        scope.launch { spamStore.notSpam(SpamJudge.senderKey(c.address),Spams.received(messages.thread(c.threadId, Spams.MAX_PER_REPORT * 2))) }
    }
    // A person with a number or a name, not a group nor someone met over the chat: what SpamJudge can sort.
    fun canReport(c: Conversation) = settings.spamProtection && !c.group && c.address.isNotBlank() && '@' !in c.address

    // Deleted for good, from the Trash: the messages up to each cutoff (Messages.deleteUpTo, AOSP
    // Messaging's MmsUtils.deleteThread), then the chat side of them and the entry go. An entry
    // whose deletion the store refused stays, as Aves' deleteExpiredTrash keeps what it could not delete
    // (https://github.com/deckerst/aves/blob/develop/lib/model/source/trash.dart); one, several or
    // all of the Trash is Fossify Messages' emptyMessagesRecycleBin and
    // emptyMessagesRecycleBinForConversation (https://github.com/FossifyOrg/Messages, extensions/Context.kt).
    fun deleteForever(threads: Set<Long>) {
        val entries = trashed.filterKeys { it in threads }
        scope.launch {
            val gone = entries.filter { (thread, t) -> messages.deleteUpTo(thread, t.cutoff) }.keys
            if (gone.size < entries.size) {
                rememberedHaptics.reject()
                deleteFailed = entries.size - gone.size
            }
            if (gone.isEmpty()) return@launch
            // The chat side of its messages goes too, before their numbers are reused.
            chat.prune()
            store.update { s -> s.copy(pinned = s.pinned - gone, archived = s.archived - gone) }
            trash.forget(gone)
        }
    }

    // Conversations over the encrypted chat carry a lock in the list.
    val links by chat.links.collectAsState()
    fun encrypted(c: Conversation): Boolean = if (c.group) chat.groupReady(c.addresses) else chat.linkFor(c.address) != null
    val asking: com.yaz.sms.core.sms.OpenRequests = koinInject()
    // A tap and a long press, the same on a row and on a pinned avatar.
    val openConversation: (Conversation) -> Unit = { c ->
        val taking = picked
        // A trashed conversation is restored to be read (Google Messages).
        if (taking == null && filter == Filter.TRASH) restoring = c
        else if (taking == null) {
            // A conversation found by an older message opens on it (SearchActivity hands ComposeMessageActivity
            // "select_id"; here the thread scrolls to the uid and lights it, as for SHOW_MESSAGE).
            olderFound[c.threadId]?.let { hit ->
                asking.showIn.value = c.threadId
                asking.showMessage.value = hit.uid
            }
            onOpenThread(c.threadId, c.addresses.joinToString(","))
        }
        else picked = (if (c.threadId in taking) taking - c.threadId else taking + c.threadId).ifEmpty { null }
    }
    val peekConversation: (Conversation) -> Unit = { c ->
        val taking = picked
        // In the Trash a long press selects; a glance would read what is not to be read.
        if (taking == null && filter != Filter.TRASH) peeking = c
        else picked = (if (taking != null && c.threadId in taking) taking - c.threadId else (taking ?: emptySet()) + c.threadId).ifEmpty { null }
    }
    // A long press on a card: its actions where it stands. In the Trash, or with a selection going, it selects as before.
    val holdConversation: (Conversation, androidx.compose.ui.geometry.Rect) -> Unit = { c, at ->
        if (picked == null && filter != Filter.TRASH) holding = c to at else peekConversation(c)
    }
    // A group's people, up to four, for the cluster of their faces (Element X's AvatarCluster).
    fun membersOf(c: Conversation): List<PinnedFace> = if (!c.group) emptyList() else c.addresses.take(4).map { a ->
        val e = index.find(T9.clean(a))
        PinnedFace(e?.name ?: "", e?.photo, e?.look)
    }
    // [lifted] is the copy HoldMenu draws in its own window: it opens nothing, swipes nothing and holds nothing again.
    val lineOf: @Composable (Conversation, Modifier, Boolean) -> Unit = { c, cardModifier, lifted ->
        ConversationLine(
            c,
            modifier = cardModifier,
            onHold = if (lifted) null else ({ at -> holdConversation(c, at) }),
            hidden = !lifted && holding?.first?.threadId == c.threadId,
            members = remember(c.addresses, index) { membersOf(c) },
            name = nameOf(c),
            // The thread's rule (ThreadScreen holdMedia): the media of a message received from a number not in the
            // contacts wait for a tap while Settings "Show media from unknown numbers" is off; a group is held
            // when any of its people is unknown.
            holdMedia = !settings.showStrangerMedia && !c.fromMe &&
                (if (c.group) c.addresses.any { index.find(T9.clean(it)) == null } else index.find(T9.clean(c.address)) == null),
            photo = if (c.group) null else index.find(T9.clean(c.address))?.photo,
            look = if (c.group) null else index.find(T9.clean(c.address))?.look,
            pinned = c.threadId in settings.pinned,
            onOpen = { if (!lifted) openConversation(c) },
            onPeek = { if (!lifted) peekConversation(c) },
            encrypted = remember(links, c.threadId) { encrypted(c) },
            left = if (lifted || picked != null || filter == Filter.TRASH) com.yaz.sms.core.sms.SwipeAction.NONE else com.yaz.sms.core.sms.SwipeAction.of(settings.swipeLeft, com.yaz.sms.core.sms.SwipeAction.ARCHIVE),
            right = if (lifted || picked != null || filter == Filter.TRASH) com.yaz.sms.core.sms.SwipeAction.NONE else com.yaz.sms.core.sms.SwipeAction.of(settings.swipeRight, com.yaz.sms.core.sms.SwipeAction.DELETE),
            note = if (filter == Filter.TRASH) trashed[c.threadId]?.let { Trash.daysLabel(Trash.daysLeft(it, System.currentTimeMillis())) } else null,
            archived = Lists.isArchived(c, settings.archived),
            onSwipe = { action ->
                when (action) {
                    com.yaz.sms.core.sms.SwipeAction.ARCHIVE -> onActionBarArchive(listOf(c), !Lists.isArchived(c, settings.archived))
                    com.yaz.sms.core.sms.SwipeAction.DELETE -> onActionBarTrash(listOf(c))
                    // The swipe toggles: Read on an unread conversation, Unread on a read one (Signal's handleMarkAsRead, handleMarkAsUnread).
                    com.yaz.sms.core.sms.SwipeAction.READ -> if (c.unread > 0) messages.markRead(c.threadId) else handleMarkAsUnread(listOf(c))
                    com.yaz.sms.core.sms.SwipeAction.PIN -> if (c.threadId in settings.pinned) handleUnpin(listOf(c.threadId)) else handlePin(listOf(c))
                    com.yaz.sms.core.sms.SwipeAction.REPLY -> onOpenThread(c.threadId, c.addresses.joinToString(","))
                    com.yaz.sms.core.sms.SwipeAction.NONE -> Unit
                }
            },
            selected = picked?.contains(c.threadId),
            open = c.threadId == openThread,
            // Silence from the conversation's menu: its end time kept in Settings, a bell while it lasts.
            silenced = (settings.silenced[c.threadId] ?: 0L) > System.currentTimeMillis(),
            delivery = remember(c, chatRefs) { deliveryOf(c, chat) },
            found = olderFound[c.threadId]?.body,
            target = query.trim()
        )
    }
    val line: @Composable (Conversation, Modifier) -> Unit = { c, cardModifier -> lineOf(c, cardModifier, false) }
    // The theme's springs for what moves on this page (point 55): the panes sliding in and the rows gliding to their place
    // a part of the screen (defaultSpatialSpec), their fades on defaultEffectsSpec, as the search swap (ListTopRow).
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme

    val archive = filter == Filter.ARCHIVED
    val inTrash = filter == Filter.TRASH
    // Spam is a place of its own (Google Messages' Spam & blocked).
    val inSpam = filter == Filter.SPAM
    // The Archive, the Trash and Spam are places side by side, away from the inbox.
    val apart = archive || inTrash || inSpam || filter == Filter.UNKNOWN
    // One line at the top (the user, 2026-10-16): the search behind a magnifier that
    // opens into the field, as Material 3's search from an app bar icon, and one
    // Unread toggle; no title on the list, as Google Messages shows none.
    var searching by rememberSaveable { mutableStateOf(false) }
    // The system back leaves the Archive, the Trash or Spam for every message, the search closed, as their back arrow
    // did (point 36: no arrow); a selection taken is let go first, by its own BackHandler above.
    androidx.activity.compose.BackHandler(enabled = filter != Filter.ALL && picked == null) {
        searching = false
        query = ""
        filter = Filter.ALL
    }
    val canFilter = messages.canRead() && all.isNotEmpty()
    var starredOpen by rememberSaveable { mutableStateOf(false) }
    val openRequests: com.yaz.sms.core.sms.OpenRequests = koinInject()
    if (starredOpen) com.yaz.sms.feature.thread.StarredPage(
        thread = null,
        titleOf = { m ->
            val c = all.firstOrNull { it.threadId == m.threadId }
            (c?.let { nameOf(it) }) ?: Numbers.format(context, c?.address ?: m.address)
        },
        onOpen = { m ->
            val there = all.firstOrNull { it.threadId == m.threadId }
            if (there != null && Lists.isTrashed(there, trashed)) restoring = there
            else {
                starredOpen = false
                searching = false
                query = ""
                openRequests.showMessage.value = m.uid
                onOpenThread(m.threadId, there?.addresses?.joinToString(",") ?: m.address)
            }
        },
        onClose = { starredOpen = false }
    )
    // The search opened or folded away: the list at its first row (the Starred row while the search is open, the cards
    // under it), where the keyboard had pushed it from. LazyListState.requestScrollToItem takes the position at the next
    // measure, in the pass that adds or removes the Starred row: asked as the composition is applied (SideEffect), before
    // the list is measured, so a list already at its top keeps its rows' own glides (animateItem) and none is cut short by
    // a scroll animated over them (animateScrollToItem's stop then second move, point 44's cause).
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/lazy/LazyListState.kt#requestScrollToItem
    // not ported: requestScrollToItem itself and snapToItemIndexInternal (LazyListState's own, called as they are)
    val searchOpen = searching || query.isNotEmpty()
    var wasSearching by remember { mutableStateOf(searchOpen) }
    androidx.compose.runtime.SideEffect {
        if (wasSearching != searchOpen) listState.requestScrollToItem(0)
        wasSearching = searchOpen
    }
    // While a selection lives the header's controls fade out and take no tap, keeping their room (point 60).
    val headerAlpha by animateToMode(picked != null)
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val hideKeyboard = remember(keyboard) { OnScrollListener { keyboard?.hide() } }
    // A message arriving while the list shows its newest conversation, focused, is seen: no notification (point 65).
    // ConversationListFragment's setScrolledToNewestConversationIfNeeded (not in the Archive, the search or a filter:
    // the first row), and false on pause.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/ConversationListFragment.java#setScrolledToNewestConversationIfNeeded
    val hasWindowFocus = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose {
            resumed = false
            com.yaz.sms.core.sms.MessageNotifier.isConversationListScrolledToNewestConversation = false
        }
    }
    val isScrolledToFirstConversation by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 } }
    androidx.compose.runtime.SideEffect {
        com.yaz.sms.core.sms.MessageNotifier.isConversationListScrolledToNewestConversation =
            resumed && filter == Filter.ALL && query.isBlank() && isScrolledToFirstConversation && hasWindowFocus
    }
    TabFrame(
        title = if (archive) "Archive" else if (inTrash) "Trash" else null,
        onOpenSettings = onOpenSettings,
        // Faded out, the header is INVISIBLE as androidx's mDecorToolbar: its room kept, nothing placed, so it takes no tap.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/app/WindowDecorActionBar.java#animateToMode
        // not ported: animateToMode (in app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#animateToMode)
        topModifier = Modifier.layout { measurable, constraints ->
            val mDecorToolbar = measurable.measure(constraints)
            layout(mDecorToolbar.width, mDecorToolbar.height) {
                if (headerAlpha > 0f) mDecorToolbar.placeWithLayer(0, 0) { alpha = headerAlpha }
            }
        },
        scroll = listState,
        // A selection taken or the search open keeps the top in place.
        pinTop = picked != null || searching || query.isNotEmpty(),
        // No back arrow in the Archive, the Trash or Spam (Suite U10, requests.md point 36): the system back (the
        // BackHandler above) and the filter menu lead back to every message, as Frontr's pages keep no arrow.
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/post/PostDetailScreen.kt#PostDetailScreen
        // One glass capsule (the user, 2026-11-24): the filter menu at its start, the search after it. A tap on the
        // search part opens the field in its place, as before.
        center = if (!canFilter) null else ({
            ListTopRow(
                open = searchOpen,
                query = query,
                onQuery = { query = it },
                autoFocus = searching && query.isEmpty(),
                onClose = { searching = false }
            ) { widthStyle ->
                FilterCapsule(
                    filter = filter,
                    unreadCount = unreadCount,
                    spamCount = spamCount,
                    spamOn = settings.spamProtection,
                    unknownCount = unknownCount,
                    unknownOn = settings.filterUnknown,
                    onFilter = {
                        picked = null
                        filter = it
                    },
                    onSearch = {
                        rememberedHaptics.tick()
                        searching = true
                    },
                    modifier = widthStyle
                )
            }
        }),
        // Nothing under the top while the search is open: Starred is the list's first row then (see the list below).
        overlay = {
            // Several conversations taken: their actions in one pill, as AOSP
            // Messaging's select mode offers them (archive, read, block, delete).
            androidx.compose.animation.AnimatedVisibility(
                visible = picked != null,
                // The mContextView's fadeIn after the header's fadeOut, its fadeOut before the header's fadeIn (playSequentially).
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/app/WindowDecorActionBar.java#animateToMode
                // not ported: animateToMode (in app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#animateToMode)
                enter = androidx.compose.animation.fadeIn(tween(FADE_IN_DURATION_MS, FADE_OUT_DURATION_MS)),
                exit = androidx.compose.animation.fadeOut(tween(FADE_OUT_DURATION_MS)),
                modifier = Modifier.align(Alignment.TopCenter)
                    .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
                    .padding(top = 8.dp)
            ) {
                // Only the conversations that still exist (the list moves under a selection).
                val taken = picked.orEmpty().filterTo(HashSet()) { it in existing }
                val those = all.filter { it.threadId in taken }
                // The buttons this pill drew, now a menu for flagActionItems (point 61): Delete stays in the bar.
                // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#L621-L676
                val menu = buildList {
                    // Select all: every conversation the list shows now.
                    if (taken.size < shown.size) add(MenuItemImpl(AppIcons.SelectAll, "Select all") {
                        rememberedHaptics.tick()
                        picked = shown.mapTo(HashSet()) { it.threadId }
                    })
                    if (inTrash) {
                        // Restore or delete for good what was taken (Google Messages' Trash).
                        add(MenuItemImpl(AppIcons.RestoreFromTrash, "Restore") {
                            rememberedHaptics.done()
                            trash.restore(taken)
                            picked = null
                        })
                        add(MenuItemImpl(AppIcons.DeleteForever, "Delete forever", requiresActionButton = true, tint = MaterialTheme.colorScheme.error) { forever = taken })
                    } else {
                        // Signal's selection menu: Read when something in it is unread, else Unread (handleMarkAsRead, handleMarkAsUnread).
                        if (those.any { it.unread > 0 }) add(MenuItemImpl(AppIcons.DoneAll, "Mark read") {
                            rememberedHaptics.done()
                            those.forEach { messages.markRead(it.threadId) }
                            picked = null
                        }) else add(MenuItemImpl(AppIcons.MarkUnread, "Mark unread") {
                            rememberedHaptics.done()
                            handleMarkAsUnread(those)
                        })
                        // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/MultiSelectActionModeCallback.java#updateActionIconsVisiblity
                        val icons = updateActionIconsVisiblity(those, { Lists.isArchived(it, settings.archived) }) { index.find(T9.clean(it.address)) != null }
                        if (icons.mArchiveMenuItem) add(MenuItemImpl(AppIcons.Archive, "Archive") {
                            rememberedHaptics.done()
                            onActionBarArchive(those, true)
                        })
                        if (icons.mUnarchiveMenuItem) add(MenuItemImpl(AppIcons.Unarchive, "Unarchive") {
                            rememberedHaptics.done()
                            onActionBarArchive(those, false)
                        })
                        icons.mAddContactMenuItem?.let { conversation ->
                            add(MenuItemImpl(AppIcons.PersonAdd, "Add contact") {
                                picked = null
                                NumberActions.addContact(context, conversation.address)
                            })
                        }
                        // In Spam: Not spam for what was taken, beside Block and Move to trash.
                        if (inSpam) add(MenuItemImpl(AppIcons.ReportOff, "Not spam") {
                            rememberedHaptics.done()
                            those.forEach(::notSpam)
                            picked = null
                        })
                        if (those.isNotEmpty() && those.all { !it.group && it.address.count(Char::isDigit) >= 3 } && NumberActions.canBlock(context) &&
                            those.any { !NumberActions.isBlocked(context, it.address) })
                            add(MenuItemImpl(AppIcons.Block, "Block") { confirmBlockMany = true })
                        add(MenuItemImpl(AppIcons.Delete, "Move to trash", requiresActionButton = true, tint = MaterialTheme.colorScheme.error) { confirmTrashMany = true })
                    }
                }
                SelectionBar(taken.size, menu) { picked = null }
            }
            // What was just done (Trash, archive, block) can be taken back for a few seconds: the Undo pane,
            // its words kept while it slides out. Above the keyboard as above the bar (the union of both insets), as the
            // conversation's composer stands on them (ThreadScreen.kt).
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/androidMain/kotlin/androidx/compose/foundation/layout/WindowInsets.android.kt#ime
            // not ported: ime itself (WindowInsetsHolder's, read through WindowInsets.ime as it is)
            val offer = undoing
            if (offer != null) undoWords[0] = offer
            androidx.compose.animation.AnimatedVisibility(
                visible = offer != null,
                enter = androidx.compose.animation.slideInVertically(motion.defaultSpatialSpec()) { it } + androidx.compose.animation.fadeIn(motion.defaultEffectsSpec()),
                exit = androidx.compose.animation.slideOutVertically(motion.defaultSpatialSpec()) { it } + androidx.compose.animation.fadeOut(motion.defaultEffectsSpec()),
                modifier = Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars.union(androidx.compose.foundation.layout.WindowInsets.ime))
                    .padding(bottom = 16.dp)
            ) {
                FloatingPane(shape = CircleShape) {
                    // Left-handed, the button before the words (FlorisBoard's OneHandedMode START), the padding with it.
                    val start = com.yaz.sms.ui.component.LocalLeftHanded.current
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = if (start) 6.dp else 20.dp, end = if (start) 20.dp else 6.dp, top = 4.dp, bottom = 4.dp)) {
                        if (!start) {
                            Text(undoWords[0]?.text.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.width(8.dp))
                        }
                        androidx.compose.material3.TextButton(onClick = {
                            rememberedHaptics.done()
                            offer?.undo?.invoke()
                            undoing = null
                        }) { Text("Undo") }
                        if (start) {
                            Spacer(Modifier.width(8.dp))
                            Text(undoWords[0]?.text.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            // In the Trash with nothing taken: all of it at once; above the keyboard as the Undo pane.
            androidx.compose.animation.AnimatedVisibility(
                visible = inTrash && picked == null && query.isBlank() && shown.isNotEmpty(),
                enter = androidx.compose.animation.slideInVertically(motion.defaultSpatialSpec()) { it } + androidx.compose.animation.fadeIn(motion.defaultEffectsSpec()),
                exit = androidx.compose.animation.slideOutVertically(motion.defaultSpatialSpec()) { it } + androidx.compose.animation.fadeOut(motion.defaultEffectsSpec()),
                modifier = Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars.union(androidx.compose.foundation.layout.WindowInsets.ime))
                    .padding(bottom = 16.dp)
            ) {
                FloatingPane(shape = CircleShape) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                        val buttons = listOf<@Composable () -> Unit>({
                            androidx.compose.material3.TextButton(onClick = {
                                rememberedHaptics.done()
                                trash.restore(shown.map { it.threadId })
                            }) { Text("Restore all") }
                        }, {
                            androidx.compose.material3.TextButton(onClick = {
                                emptying = true
                                forever = shown.mapTo(HashSet()) { it.threadId }
                            }) { Text("Empty trash", color = MaterialTheme.colorScheme.error) }
                        })
                        (if (com.yaz.sms.ui.component.LocalLeftHanded.current) buttons.asReversed() else buttons).forEach { it() }
                    }
                }
            }
        }
    ) { padding ->
        // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/home/impl/src/main/kotlin/io/element/android/features/home/impl/filters/RoomListFiltersEmptyStateResources.kt#fromSelectedFilters
        val filtered = FiltersEmptyState.fromSelectedFilters(listOfNotNull(filter.takeIf { it == Filter.UNREAD }))
        when {
            // The role not held: the text gets the button that asks for it again, whatever "Not now" said before.
            !messages.canRead() -> EmptyZone(
                title = "Your messages show here",
                // Restricted settings (point 73): the same words and button as the card, the next tap App info.
                message = if (setup.roleRestricted) "$RESTRICTED_SETTINGS." else "Once SMS is your messaging app.",
                icon = AppIcons.Message,
                actionLabel = if (setup.roleRestricted) "Open settings" else "Choose SMS",
                onAction = { setup.run(SetupStep.ROLE) },
                modifier = Modifier.fillMaxSize().padding(padding)
            )
            // The read itself failed: not "No messages yet".
            failedRead && all.isEmpty() -> EmptyZone(
                title = "Could not read your messages",
                message = "Android did not answer.",
                icon = AppIcons.Message,
                actionLabel = "Retry",
                onAction = { messages.refresh() },
                modifier = Modifier.fillMaxSize().padding(padding)
            )
            !loaded -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
            // The words of the messages are still being looked for: no "Nothing found" before they are.
            shown.isEmpty() && query.isNotBlank() && bodies.first != query.trim() ->
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
            shown.isEmpty() -> EmptyZone(
                // Element X's empty state of a filter: its own words and a way to clear it (fromSelectedFilters).
                title = when {
                    query.isNotBlank() -> "Nothing found"
                    filtered != null -> filtered.title
                    filter == Filter.ARCHIVED -> "Nothing in the archive"
                    filter == Filter.TRASH -> "Trash is empty"
                    filter == Filter.SPAM -> "No spam"
                    filter == Filter.UNKNOWN -> "No unknown senders"
                    else -> "No messages yet"
                },
                message = when {
                    query.isNotBlank() -> "No name, number or message matches \"$query\"."
                    filtered != null -> filtered.subtitle
                    filter == Filter.ALL -> "Write to someone with the button below."
                    filter == Filter.TRASH -> "Conversations you trash stay here 30 days."
                    inSpam -> "Report a conversation as spam to put it here."
                    filter == Filter.UNKNOWN -> "Messages from numbers not in your contacts show here."
                    else -> "Archive a conversation with a long press; it comes back with its next message."
                },
                icon = when (filter) {
                    Filter.TRASH -> AppIcons.Delete
                    Filter.SPAM -> AppIcons.Report
                    Filter.UNKNOWN -> AppIcons.Person
                    else -> AppIcons.Message
                },
                actionLabel = "Show all".takeIf { filtered != null && query.isBlank() },
                onAction = { filter = Filter.ALL },
                modifier = Modifier.fillMaxSize().padding(padding)
            )
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
              // As many columns as fit, each card at least 280 dp (its face column and a bubble of words), as
              // Android's "Feed" canonical layout, GridCells.Adaptive(minSize): a phone upright keeps one, a
              // tablet in landscape takes three (the user, 2026-10-28: two left room unused).
              // https://developer.android.com/guide/topics/large-screens/large-screen-canonical-layouts
              val gap = 8.dp
              // The page gutter on each side (Insets.kt's PageGutter), as Frontr's post page sets its rows on the page's
              // gutter so one line runs down the screen.
              // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/post/PostDetailScreen.kt#L307-L310
              val inner = maxWidth - com.yaz.sms.ui.component.PageGutter * 2
              val columns = ((inner + gap) / (280.dp + gap)).toInt().coerceIn(1, 4)
              val cell = (inner - gap * (columns - 1)) / columns
              val oneColumn = Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth()
              LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().nestedScroll(hideKeyboard),
                // At the end, once, the compose button's room above the navigation bar (TabFrame's bottom): its 64 dp and
                // its 16 dp gap on each side, so the last card ends 16 dp above the button at rest.
                contentPadding = PaddingValues(start = com.yaz.sms.ui.component.PageGutter, end = com.yaz.sms.ui.component.PageGutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + ComposeButtonRoom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                // The cards of a list, one per line or in rows of equal cells: this app's SettingsScreen.kt
                // TileGrid (tiles.chunked(columns), a row per chunk), after AOSP SystemUI's TileLayout
                // https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/src/com/android/systemui/qs/TileLayout.java
                fun androidx.compose.foundation.lazy.LazyListScope.cards(list: List<Conversation>, key: (Conversation) -> Any) {
                    if (columns == 1) items(list, key = key) { c -> Box(Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.defaultEffectsSpec())) { line(c, oneColumn) } }
                    else items(list.chunked(columns), key = { row -> key(row.first()) }) { row ->
                        CardRow(row, cell, gap, Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.defaultEffectsSpec())) { c, m -> line(c, m) }
                    }
                }
                // The starred messages of every conversation, where the search lives (Google Messages): the search's first
                // row while it is open, as Material's SearchBar shows what goes with a search in its content under the
                // field; the top keeps its height. The rows above the cards glide with them (animateItem) when it comes.
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
                if (!apart && canFilter && searchOpen) {
                    item(key = "starred") {
                        Box(Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.defaultEffectsSpec()).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            com.yaz.sms.feature.thread.StarredEntry { starredOpen = true }
                        }
                    }
                }
                if (code != null && filter == Filter.ALL && query.isBlank()) {
                    item(key = "code") { Box(Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.defaultEffectsSpec())) { CodeChip(code.first, code.second, nameOf(code.first)) } }
                }
                // The first nine pinned conversations leave the rows for avatars on top (iOS Messages), in
                // the inbox only: not in a search, the Archive, the Trash, Spam nor the Unread view.
                val faces = if (filter == Filter.ALL && query.isBlank()) shown.filter { it.threadId in settings.pinned }.take(PINNED_FACES_MAX) else emptyList()
                if (faces.isNotEmpty()) {
                    item(key = "pinned") {
                        Box(Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.defaultEffectsSpec())) { PinnedFaces(
                            faces,
                            face = { c ->
                                val entry = if (c.group) null else index.find(T9.clean(c.address))
                                PinnedFace(nameOf(c) ?: Numbers.format(context, c.address), entry?.photo, entry?.look, membersOf(c))
                            },
                            selected = { c -> picked?.contains(c.threadId) },
                            onOpen = openConversation,
                            onPeek = peekConversation
                        ) }
                    }
                }
                val onFaces = faces.mapTo(HashSet()) { it.threadId }
                // People first; every service (banks, deliveries, codes) in one stack.
                val (services, people) = shown.filterNot { it.threadId in onFaces }.partition { Lists.isService(it) && filter == Filter.ALL && query.isBlank() }
                cards(people) { it.threadId }
                if (services.isNotEmpty()) {
                    // No heading between the two groups (Google Messages, iOS and Signal show none): a wider gap
                    // sets the Services card apart from the people's cards.
                    if (people.isNotEmpty()) item(key = "people") { Spacer(Modifier.height(8.dp)) }
                    item(key = "services") {
                        ServicesStack(services, open = servicesOpen) { servicesOpen = !servicesOpen }
                    }
                    if (servicesOpen) cards(services) { "s/${it.threadId}" }
                }
              }
            }
        }
    }

    // The offer to take back what was just done lasts a few seconds.
    undoing?.let { offer ->
        androidx.compose.runtime.LaunchedEffect(offer) {
            kotlinx.coroutines.delay(5_000)
            if (undoing === offer) undoing = null
        }
    }

    if (confirmTrashMany) {
        val taken = picked.orEmpty()
        TrashDialog(
            count = taken.size,
            onDelete = {
                confirmTrashMany = false
                rememberedHaptics.done()
                onActionBarTrash(all.filter { it.threadId in taken })
                picked = null
            },
            onDismiss = { confirmTrashMany = false }
        )
    }
    // Deleting for good asks first (Google Messages), one conversation, several, or all of the Trash.
    forever?.let { threads ->
        val close = { forever = null; emptying = false }
        DeleteForeverDialog(
            count = threads.size,
            emptying = emptying,
            onDelete = {
                close()
                rememberedHaptics.firm()
                deleteForever(threads)
                picked = null
            },
            onDismiss = close
        )
    }
    // A trashed conversation is restored before it is read.
    restoring?.let { c ->
        RestoreDialog(
            name = nameOf(c) ?: Numbers.format(context, c.address),
            onRestore = {
                rememberedHaptics.done()
                trash.restore(listOf(c.threadId))
                restoring = null
            },
            onDismiss = { restoring = null }
        )
    }
    if (confirmBlockMany) {
        // Only the numbers not yet blocked (AbstractConversationListActivity.java#onActionBarBlock offers Block for a number once).
        val those = all.filter { it.threadId in picked.orEmpty() && !NumberActions.isBlocked(context, it.address) }
        BlockDialog(
            count = those.size,
            onBlock = {
                confirmBlockMany = false
                rememberedHaptics.done()
                onActionBarBlock(those)
                picked = null
            },
            onDismiss = { confirmBlockMany = false }
        )
    }
    // A deletion Android refused: AbstractConversationListActivity#onActionBarDelete answers "requires default sms app" with a
    // change button when SMS is not the default app (isDefaultSmsApp, getChangeDefaultSmsAppIntent), here the dialog of this
    // file's confirmTrashMany:
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/AbstractConversationListActivity.java#onActionBarDelete
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#confirmTrashMany
    if (deleteFailed > 0) {
        val isDefaultSmsApp = android.provider.Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        DeleteFailedDialog(
            count = deleteFailed,
            isDefaultSmsApp = isDefaultSmsApp,
            restricted = setup.roleRestricted,
            onChooseSms = {
                // While Android guards the app the dialog stays, to say so on the way back (point 73).
                if (!RestrictedSettings.isPackageEcmGuarded(context)) deleteFailed = 0
                setup.run(SetupStep.ROLE)
            },
            onDismiss = { deleteFailed = 0 }
        )
    }
    // A long press on a card: Element X's RoomListContextMenu, shown for the card held. The handlers are the list's own.
    // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/home/impl/src/main/kotlin/io/element/android/features/home/impl/roomlist/RoomListContextMenu.kt#RoomListContextMenu
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListFragment.java#handlePin
    // not ported: eventSink and RoomListEvent (the handlers are called), onRoomSettingsClick (no room settings page)
    // not ported: handlePin (ported above in this function, its call is the favourite change)
    // not ported: RoomListContextMenu (ported as the function of this name below in this file)
    holding?.let { (c, at) ->
        RoomListContextMenu(
            contextMenu = RoomListState.ContextMenu.Shown(
                roomName = nameOf(c),
                hasNewContent = c.unread > 0,
                isFavorite = c.threadId in settings.pinned,
                isArchived = Lists.isArchived(c, settings.archived),
                isSpam = c.threadId in spamThreads
            ),
            canReportRoom = canReport(c),
            bounds = at,
            onRoomMarkReadClick = { messages.markRead(c.threadId) },
            onRoomMarkUnreadClick = { handleMarkAsUnread(listOf(c)) },
            onFavoriteChange = { isFavorite -> if (isFavorite) handlePin(listOf(c)) else handleUnpin(listOf(c.threadId)) },
            onArchiveChange = { isArchived -> onActionBarArchive(listOf(c), isArchived) },
            onRoomSelectClick = { picked = setOf(c.threadId) },
            onLeaveRoomClick = { onActionBarTrash(listOf(c)) },
            onReportRoomClick = { reporting = c },
            onNotSpamClick = { notSpam(c) },
            onDismissRequest = { holding = null }
        ) { lineOf(c, Modifier.fillMaxSize(), true) }
    }
    peeking?.let { c ->
        Peek(
            c,
            title = nameOf(c) ?: Numbers.format(context, c.address),
            photo = if (c.group) null else index.find(T9.clean(c.address))?.photo,
            look = if (c.group) null else index.find(T9.clean(c.address))?.look,
            pinned = c.threadId in settings.pinned,
            archived = Lists.isArchived(c, settings.archived),
            onDismiss = { peeking = null },
            onOpen = {
                peeking = null
                onOpenThread(c.threadId, c.addresses.joinToString(","))
            },
            // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListFragment.java#handlePin
            onPin = { on -> if (on) handlePin(listOf(c)) else handleUnpin(listOf(c.threadId)) },
            // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/AbstractConversationListActivity.java#onActionBarArchive
            onArchive = { on -> onActionBarArchive(listOf(c), on) },
            onRead = { messages.markRead(c.threadId) },
            // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListFragment.java#handleMarkAsUnread
            onUnread = { handleMarkAsUnread(listOf(c)) },
            onSelect = {
                picked = setOf(c.threadId)
                peeking = null
            },
            // The Trash with its Undo pane, as onActionBarArchive's snackbar (AbstractConversationListActivity.java#onActionBarArchive).
            onDelete = { onActionBarTrash(listOf(c)) },
            onReportSpam = if (canReport(c) && c.threadId !in spamThreads) ({ reporting = c }) else null,
            onNotSpam = if (c.threadId in spamThreads) ({ notSpam(c) }) else null,
            // In Spam: Block asks first, as the selection's Block does; hidden when the number is already blocked.
            onBlock = if (c.threadId in spamThreads && !c.group &&
                c.address.count(Char::isDigit) >= 3 && NumberActions.canBlock(context) && !NumberActions.isBlocked(context, c.address)
            ) ({ blocking = c }) else null
        )
    }
    // The Block of a conversation in Spam asks first, as the selection's Block does.
    blocking?.let { c ->
        BlockDialog(
            count = 1,
            onBlock = {
                blocking = null
                rememberedHaptics.done()
                onActionBarBlock(listOf(c))
            },
            onDismiss = { blocking = null }
        )
    }
    // Report spam asks first; the number may be blocked with it.
    reporting?.let { c ->
        ReportSpamDialog(
            name = nameOf(c) ?: Numbers.format(context, c.address),
            canBlock = !c.group && c.address.count(Char::isDigit) >= 3 && NumberActions.canBlock(context),
            onDismiss = { reporting = null }
        ) { block ->
            reporting = null
            rememberedHaptics.done()
            reportSpam(c, block)
        }
    }
}

/** A menu's item: [requiresActionButton] stays in the bar (SHOW_AS_ACTION_ALWAYS), the others ask for a place. */
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/widget/ActionMenuPresenter.java#flagActionItems
internal class MenuItemImpl(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val requiresActionButton: Boolean = false,
    val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    val onMenuItemClick: () -> Unit
) {
    var isActionButton = false
    val requestsActionButton get() = !requiresActionButton
}

/**
 * As many actions as the width holds, the rest overflowed (point 61). [widthLimit] is the room for buttons, each
 * [mMinCellSize] wide. One cell is kept for the overflow button when something does not fit.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/widget/ActionMenuPresenter.java#flagActionItems
 * not ported: mStrictWidthLimit, measureChildForCells, firstActionWidth (platform: every button one size)
 * not ported: seenGroups, inGroup (platform: no menu groups here)
 * not ported: mExpandedActionViewsExclusive, isActionViewExpanded (platform: no action views here)
 */
internal fun flagActionItems(visibleItems: List<MenuItemImpl>, widthLimit: Int, mMinCellSize: Int) {
    val itemsSize = visibleItems.size
    var maxActions = widthLimit / mMinCellSize
    var requiredItems = 0
    var requestedItems = 0
    var hasOverflow = false
    for (i in 0 until itemsSize) {
        val item = visibleItems[i]
        if (item.requiresActionButton) {
            requiredItems++
        } else if (item.requestsActionButton) {
            requestedItems++
        } else {
            hasOverflow = true
        }
    }
    // Reserve a spot for the overflow item if needed.
    if (hasOverflow || requiredItems + requestedItems > maxActions) {
        maxActions--
    }
    maxActions -= requiredItems
    // Flag as many more requested items as will fit.
    for (i in 0 until itemsSize) {
        val item = visibleItems[i]
        if (item.requiresActionButton) {
            item.isActionButton = true
        } else if (item.requestsActionButton) {
            val isAction = maxActions > 0
            if (isAction) maxActions--
            item.isActionButton = isAction
        } else {
            item.isActionButton = false
        }
    }
}

/** Which of the selection's items show, as MultiSelectActionModeCallback's menu items are set visible. */
internal class ActionIcons(
    val mArchiveMenuItem: Boolean,
    val mUnarchiveMenuItem: Boolean,
    /** The one conversation Add contact is offered for. */
    val mAddContactMenuItem: Conversation?
)

/**
 * Add contact for one person not yet in the contacts; Archive while one taken is not archived, Unarchive while one is.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/MultiSelectActionModeCallback.java#updateActionIconsVisiblity
 * not ported: mBlockMenuItem, mBlockedSet (in app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#ConversationsScreen)
 */
internal fun updateActionIconsVisiblity(
    mSelectedConversations: List<Conversation>,
    isArchived: (Conversation) -> Boolean,
    isInContacts: (Conversation) -> Boolean
): ActionIcons {
    var mAddContactMenuItem: Conversation? = null
    if (mSelectedConversations.size == 1) {
        val conversation = mSelectedConversations[0]
        val isGroup = conversation.group
        // The participant is a number to keep: not someone met over the chat, not a sender in letters.
        val otherParticipant = conversation.address.takeIf { '@' !in it && it.count(Char::isDigit) >= 3 }
        if (!isGroup && otherParticipant != null && !isInContacts(conversation)) mAddContactMenuItem = conversation
    }
    var hasCurrentlyArchived = false
    var hasCurrentlyUnarchived = false
    for (conversation in mSelectedConversations) {
        if (isArchived(conversation)) {
            hasCurrentlyArchived = true
        } else {
            hasCurrentlyUnarchived = true
        }
        // If we found at least one of each example we don't need to keep looping.
        if (hasCurrentlyArchived && hasCurrentlyUnarchived) break
    }
    return ActionIcons(hasCurrentlyUnarchived, hasCurrentlyArchived, mAddContactMenuItem)
}

// androidx's action mode replaces the bar it covers: the bar fades out, then the action mode's view fades in
// (playSequentially); leaving, the reverse (point 60).
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/app/WindowDecorActionBar.java#animateToMode
// not ported: showForActionMode, hideForActionMode (platform: the bar's room is kept, nothing shows or hides)
// not ported: shouldAnimateContextView (platform: Compose animates once laid out)
private const val FADE_OUT_DURATION_MS = 100
private const val FADE_IN_DURATION_MS = 200

@Composable
internal fun animateToMode(toActionMode: Boolean): androidx.compose.runtime.State<Float> {
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/app/WindowDecorActionBar.java#animateToMode
    val fadeOut = tween<Float>(FADE_OUT_DURATION_MS)
    val fadeIn = tween<Float>(FADE_IN_DURATION_MS, FADE_OUT_DURATION_MS)
    // mDecorToolbar's visibility: toActionMode it fades out, else it fades in once the mContextView has gone.
    val mDecorToolbar = animateFloatAsState(if (toActionMode) 0f else 1f, if (toActionMode) fadeOut else fadeIn, label = "toActionMode")
    return mDecorToolbar
}

/**
 * The list's scroll listener (onScrolled): a drag or a fling of the list hides the keyboard, so it never lies over the
 * results (point 62). Compose's nested scroll gives the state with each step: UserInput is TOUCH_SCROLL, SideEffect is
 * FLING.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversationlist/ConversationListFragment.java#L192-L213
 * not ported: isScrolledToFirstConversation, setScrolledToNewestConversationIfNeeded (in app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#ConversationsScreen)
 */
internal class OnScrollListener(private val hideImeKeyboard: () -> Unit) : NestedScrollConnection {
    private var mCurrentState = SCROLL_STATE_IDLE

    fun onScrolled(dx: Float, dy: Float) {
        if (mCurrentState == SCROLL_STATE_TOUCH_SCROLL || mCurrentState == SCROLL_STATE_FLING) {
            if (dx != 0f || dy != 0f) hideImeKeyboard()
        }
    }

    fun onScrollStateChanged(newState: Int) {
        mCurrentState = newState
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        onScrollStateChanged(
            when (source) {
                NestedScrollSource.UserInput -> SCROLL_STATE_TOUCH_SCROLL
                NestedScrollSource.SideEffect -> SCROLL_STATE_FLING
                else -> SCROLL_STATE_IDLE
            }
        )
        onScrolled(consumed.x, consumed.y)
        return Offset.Zero
    }
}

private const val SCROLL_STATE_IDLE = 0
private const val SCROLL_STATE_TOUCH_SCROLL = 1
private const val SCROLL_STATE_FLING = 2

/**
 * The selection's pill, as this list already drew it: Close and the count (the mode's own), the items flagActionItems
 * keeps in the bar, then More with the others, as the conversation's More (point 61).
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#L621-L676
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/thread/CallButtons.kt#L53-L87
 */
@Composable
internal fun SelectionBar(count: Int, visibleItems: List<MenuItemImpl>, onClose: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val countStyle = MaterialTheme.typography.titleMedium
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = com.yaz.sms.ui.component.PageGutter), contentAlignment = Alignment.Center) {
        // The room for items: the pill's own sides (6 dp each), Close and the count with its sides taken off.
        val widthLimit = with(density) {
            (maxWidth - 12.dp - TopActionSize - 12.dp).roundToPx() - measurer.measure("$count", countStyle).size.width
        }
        flagActionItems(visibleItems, widthLimit, with(density) { TopActionSize.roundToPx() })
        val (actions, overflowItems) = visibleItems.partition { it.isActionButton }
        FloatingPane(shape = CircleShape) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                // Left-handed, the pill is laid the other way round (FlorisBoard's OneHandedMode START): More, the
                // actions from the last, the count, Close.
                val start = com.yaz.sms.ui.component.LocalLeftHanded.current
                val close: @Composable () -> Unit = {
                com.yaz.sms.ui.component.FloatingAction(AppIcons.Close, "Leave the selection", onClose)
                Text("$count", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 6.dp))
                }
                if (!start) close()
                (if (start) emptyList() else actions).forEach { action ->
                    com.yaz.sms.ui.component.FloatingAction(action.icon, action.title, action.onMenuItemClick, tint = action.tint)
                }
                if (overflowItems.isNotEmpty()) Box {
                    com.yaz.sms.ui.component.FloatingAction(if (open) AppIcons.Close else AppIcons.GridView, if (open) "Close" else "More", { open = !open })
                    GlassMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuGroup(index = 0, count = 1) {
                            overflowItems.forEach { action ->
                                com.yaz.sms.ui.component.DropdownMenuItem(
                                    text = action.title,
                                    onClick = {
                                        open = false
                                        action.onMenuItemClick()
                                    },
                                    leadingIcon = {
                                        Icon(
                                            action.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                if (start) {
                    actions.asReversed().forEach { action ->
                        com.yaz.sms.ui.component.FloatingAction(action.icon, action.title, action.onMenuItemClick, tint = action.tint)
                    }
                    // The count, then Close at the far end.
                    Text("$count", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 6.dp))
                    com.yaz.sms.ui.component.FloatingAction(AppIcons.Close, "Leave the selection", onClose)
                }
            }
        }
    }
}

/** RoomListState.ContextMenu.Shown: what the menu is shown for, with the archive and spam states this list also has. */
internal object RoomListState {
    object ContextMenu {
        data class Shown(val roomName: String?, val hasNewContent: Boolean, val isFavorite: Boolean, val isArchived: Boolean, val isSpam: Boolean)
    }
}

/**
 * RoomListContextMenu: the menu of one room. Element X shows it in a ModalBottomSheet; HoldMenu lifts the card where it
 * stands over the blurred list instead, the actions as GlassMenu's groups under it. Each click does what the eventSink's
 * event did, through the list's handlers.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/home/impl/src/main/kotlin/io/element/android/features/home/impl/roomlist/RoomListContextMenu.kt#RoomListContextMenu
 * not ported: ModalBottomSheet and scrollable (HoldMenu's own window), HideContextMenu and RoomListEvent (onDismiss and
 * the handlers), onRoomSettingsClick (no room settings page in SMS), RoomListContextMenuPreview (a preview)
 */
@Composable
internal fun RoomListContextMenu(
    contextMenu: RoomListState.ContextMenu.Shown,
    canReportRoom: Boolean,
    bounds: Rect,
    onRoomMarkReadClick: () -> Unit,
    onRoomMarkUnreadClick: () -> Unit,
    onFavoriteChange: (isFavorite: Boolean) -> Unit,
    onArchiveChange: (isArchived: Boolean) -> Unit,
    onRoomSelectClick: () -> Unit,
    onLeaveRoomClick: () -> Unit,
    onReportRoomClick: () -> Unit,
    onNotSpamClick: () -> Unit,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    HoldMenu(
        bounds = bounds,
        actions = RoomListModalBottomSheetContent(
            contextMenu = contextMenu,
            canReportRoom = canReportRoom,
            onRoomMarkReadClick = onRoomMarkReadClick,
            onRoomMarkUnreadClick = onRoomMarkUnreadClick,
            onFavoriteChange = onFavoriteChange,
            onArchiveChange = onArchiveChange,
            onRoomSelectClick = onRoomSelectClick,
            onLeaveRoomClick = onLeaveRoomClick,
            onReportRoomClick = onReportRoomClick,
            onNotSpamClick = onNotSpamClick
        ),
        onDismiss = onDismissRequest,
        held = content
    )
}

/**
 * RoomListModalBottomSheetContent: the rows of the menu, as HoldMenu's actions, in Element X's steps: mark as read when
 * the room has new content, else as unread; favourite named by its state (a plain action, the Switch row is not drawn);
 * report and leave in the destructive style (leave is Delete, which moves to the Trash). Archive and Select take the
 * place of the room's Settings row; in Spam the report row is Not spam.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/home/impl/src/main/kotlin/io/element/android/features/home/impl/roomlist/RoomListContextMenu.kt#RoomListModalBottomSheetContent
 * not ported: the Column with verticalScroll and the ListItem rows (HoldMenu draws GlassMenu's groups), the room name's
 * ListItem and FontStyle.Italic (the card is the heading), ListItemContent.Switch and ListItemStyle, stringResource and
 * CompoundIcons (Material Symbols of AppIcons)
 */
internal fun RoomListModalBottomSheetContent(
    contextMenu: RoomListState.ContextMenu.Shown,
    canReportRoom: Boolean,
    onRoomMarkReadClick: () -> Unit,
    onRoomMarkUnreadClick: () -> Unit,
    onFavoriteChange: (isFavorite: Boolean) -> Unit,
    onArchiveChange: (isArchived: Boolean) -> Unit,
    onRoomSelectClick: () -> Unit,
    onLeaveRoomClick: () -> Unit,
    onReportRoomClick: () -> Unit,
    onNotSpamClick: () -> Unit
): List<HoldAction> = listOfNotNull(
    if (contextMenu.isFavorite) HoldAction(AppIcons.PushPin, "Unpin") { onFavoriteChange(false) }
    else HoldAction(AppIcons.PushPin, "Pin") { onFavoriteChange(true) },
    if (contextMenu.isArchived) HoldAction(AppIcons.Unarchive, "Unarchive") { onArchiveChange(false) }
    else HoldAction(AppIcons.Archive, "Archive") { onArchiveChange(true) },
    if (contextMenu.hasNewContent) HoldAction(AppIcons.DoneAll, "Mark read") { onRoomMarkReadClick() }
    else HoldAction(AppIcons.MarkUnread, "Mark unread") { onRoomMarkUnreadClick() },
    HoldAction(AppIcons.SelectAll, "Select") { onRoomSelectClick() },
    // Report room and Leave room in ListItemStyle.Destructive, report first: HoldMenu puts them in its last group, in red.
    if (contextMenu.isSpam) HoldAction(AppIcons.ReportOff, "Not spam") { onNotSpamClick() }
    else if (canReportRoom) HoldAction(AppIcons.Report, "Report spam", danger = true) { onReportRoomClick() }
    else null,
    HoldAction(AppIcons.Delete, "Delete", danger = true) { onLeaveRoomClick() }
)

/**
 * HomeHeaderLayoutMobile: the list's one top row as Bluesky's home header lays it out: a slot at each side (TabFrame's
 * Back and Settings), the children in the middle, their width kept to a centre column (`widthStyle`, CENTER_COLUMN_WIDTH
 * on a tablet). The children are the capsule: the filter pill at its start, Search after it.
 * https://raw.githubusercontent.com/bluesky-social/social-app/main/src/view/com/home/HomeHeaderLayoutMobile.tsx#HomeHeaderLayoutMobile
 * not ported: StatusBarFade (the frame's own soft edge), the Animated.View with headerMinimalShellTransform and onLayout,
 * the Logo and its PressableScale, the feeds Link, useSession, useNavigation, useAnalytics and the haptics of the logo
 * (nothing of it exists here), IS_NATIVE and IS_LIQUID_GLASS (this is native glass)
 */
@Composable
internal fun HomeHeaderLayoutMobile(children: @Composable (widthStyle: Modifier) -> Unit) {
    val widthStyle = Modifier.widthIn(max = CENTER_COLUMN_WIDTH).fillMaxWidth()
    children(widthStyle)
}

private val CENTER_COLUMN_WIDTH = 520.dp

/**
 * The filter menu of the capsule: Material 3 Expressive's grouped menu (DropdownMenuGroup of SelectableDropdownMenuItem),
 * All and Unread with its count in the first group, Archive, Spam with its count and Trash in the second, the shown one
 * checked. It opens under the pill, in a window of its own (GlassMenu).
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#SelectableDropdownMenuItem
 * not ported: SelectableDropdownMenuItem itself, MenuItemShapes and SelectableMenuItemColors (they are the panes kit's
 * GlassMenu.kt, which this function calls), supportingText, trailingContent, leadingIcon, enabled, interactionSource
 */
@Composable
private fun FilterMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    filter: Filter,
    unreadCount: Int,
    spamCount: Int,
    spamOn: Boolean,
    unknownCount: Int,
    unknownOn: Boolean,
    onClick: (Filter) -> Unit
) {
    GlassMenu(expanded = expanded, onDismissRequest = onDismissRequest, contentOffset = CapsuleMenuOffset) {
        DropdownMenuGroup(index = 0, count = 2) {
            SelectableDropdownMenuItem(selected = filter == Filter.ALL, onClick = { onClick(Filter.ALL) }, text = "All")
            SelectableDropdownMenuItem(
                selected = filter == Filter.UNREAD, onClick = { onClick(Filter.UNREAD) }, text = "Unread",
                count = unreadCount.takeIf { it > 0 }
            )
        }
        DropdownMenuGroup(index = 1, count = 2) {
            SelectableDropdownMenuItem(selected = filter == Filter.ARCHIVED, onClick = { onClick(Filter.ARCHIVED) }, text = "Archive")
            if (spamOn) SelectableDropdownMenuItem(
                selected = filter == Filter.SPAM, onClick = { onClick(Filter.SPAM) }, text = "Spam",
                count = spamCount.takeIf { it > 0 }
            )
            if (unknownOn) SelectableDropdownMenuItem(
                selected = filter == Filter.UNKNOWN, onClick = { onClick(Filter.UNKNOWN) }, text = "Unknown senders",
                count = unknownCount.takeIf { it > 0 }
            )
            SelectableDropdownMenuItem(selected = filter == Filter.TRASH, onClick = { onClick(Filter.TRASH) }, text = "Trash")
        }
    }
}

/**
 * The list's capsule as AppBarWithSearch's sample gives it: the navigation icon is the filter pill with its menu (the
 * panes kit's MenuPill, a chevron after the filter's name), the input field the Search hint, whose tap opens the field.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
 * not ported: AppBarWithSearch's state, colors, windowInsets, scrollBehavior and actions (see the function of this name)
 */
@Composable
internal fun FilterCapsule(
    filter: Filter,
    unreadCount: Int,
    spamCount: Int,
    spamOn: Boolean,
    onFilter: (Filter) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    unknownCount: Int = 0,
    unknownOn: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    AppBarWithSearch(
        modifier = modifier,
        navigationIcon = {
            Box {
                MenuPill(
                    icon = when (filter) {
                        Filter.UNREAD -> AppIcons.MarkUnread
                        Filter.ARCHIVED -> AppIcons.Archive
                        Filter.SPAM -> AppIcons.Report
                        Filter.UNKNOWN -> AppIcons.Person
                        Filter.TRASH -> AppIcons.Delete
                        Filter.ALL -> AppIcons.Message
                    },
                    label = when (filter) {
                        Filter.UNREAD -> "Unread"
                        Filter.ARCHIVED -> "Archive"
                        Filter.SPAM -> "Spam"
                        Filter.UNKNOWN -> "Unknown"
                        Filter.TRASH -> "Trash"
                        Filter.ALL -> "All"
                    },
                    expanded = expanded,
                    trailingIcon = AppIcons.ArrowDown,
                    onClick = { expanded = true }
                )
                FilterMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    filter = filter, unreadCount = unreadCount, spamCount = spamCount, spamOn = spamOn,
                    unknownCount = unknownCount, unknownOn = unknownOn,
                    onClick = {
                        expanded = false
                        onFilter(it)
                    }
                )
            }
        },
        inputField = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TopActionSize)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Search", onClick = onSearch)
                    .padding(horizontal = 12.dp)
            ) {
                Icon(AppIcons.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                SearchHint(SEARCH_HINTS)
            }
        }
    )
}

// The capsule's words, from the longest to the shortest: "Search", then none, so the icon stands alone where the word
// does not fit whole (requests.md point 37: never "…").
private val SEARCH_HINTS = listOf("Search", "")

/**
 * The capsule's words: [hints] from the longest to the shortest. The text shrinks first (TextAutoSize down to 14 sp),
 * then drops to the next shorter form when it still overflows, as Frontr's capsule does; here the last form is empty,
 * the search icon alone.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/component/FeedBanner.kt#SearchHint
 */
@Composable
private fun SearchHint(hints: List<String>, modifier: Modifier = Modifier) {
    var form by remember(hints) { mutableStateOf(0) }
    val style = MaterialTheme.typography.bodyLarge
    androidx.compose.foundation.text.BasicText(
        hints[form],
        modifier = modifier,
        style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        onTextLayout = { if (it.hasVisualOverflow && form < hints.lastIndex) form++ }
    )
}

// The capsule's side padding and its vertical room, Material 3's AppBarWithSearchHorizontalPadding and
// AppBarWithSearchVerticalPadding (4 dp each).
private val AppBarWithSearchHorizontalPadding = 4.dp
private val AppBarWithSearchVerticalPadding = 4.dp

// The capsule's row, as Frontr's FeedBanner computes its own: AppBarWithSearchVerticalPadding above and below the input
// field's least height (TopActionSize, the Search part's heightIn), 4 + 48 + 4 = 56 dp.
private val CapsuleRowHeight = AppBarWithSearchVerticalPadding + TopActionSize + AppBarWithSearchVerticalPadding

// MenuPill's own room (the panes kit's GlassMenu.kt): 14 dp above and below its 20 dp icon and labelLarge line.
private val MenuPillVerticalPadding = 14.dp
private val MenuPillContentHeight = 20.dp

/**
 * Where the filter menu opens (GlassMenu's `contentOffset`): 8 dp under the capsule, as the menu of an expanded
 * AppBarWithSearch or DockedSearchBar sits under the bar, not on its edge. GlassMenu anchors on the pill, which is centred
 * in the capsule's row, so the offset is the pill's bottom to the capsule's bottom plus the gap:
 *   row height  = AppBarWithSearchVerticalPadding 4 + TopActionSize 48 + AppBarWithSearchVerticalPadding 4 = 56 dp
 *   pill height = MenuPillVerticalPadding 14 + MenuPillContentHeight 20 + MenuPillVerticalPadding 14 = 48 dp
 *   below the pill = (56 - 48) / 2 = 4 dp
 *   offset      = 4 + 8 dp gap = 12 dp
 * Valid while no part of the capsule is taller than the field.
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/FeedBanner.kt#CapsuleMenuOffset
 */
private val CapsuleMenuOffset: androidx.compose.ui.unit.DpOffset = run {
    val row = CapsuleRowHeight
    val pill = MenuPillVerticalPadding + MenuPillContentHeight + MenuPillVerticalPadding
    androidx.compose.ui.unit.DpOffset(0.dp, (row - pill) / 2 + 8.dp)
}

// The compose button's room at the list's end (SmsApp's MovableAction): its 16 dp gap, its 64 dp, its 16 dp gap.
internal val ComposeButtonRoom = ComposeButtonMargin + ComposeButtonSize + ComposeButtonMargin

/**
 * The list's one top row: the filter capsule ([capsule], given HomeHeaderLayoutMobile's width), or the search field in its
 * place while the search is [open], AppBarWithSearch's input field in the bar's own row. Each is held in the capsule's row
 * height, CapsuleRowHeight, a minimum, and centred in it, so the top never changes height when the search opens or closes
 * and nothing under it moves. The swap on the theme's motion scheme: the fade on defaultEffectsSpec, the size (only at a
 * large font, where the two differ) on defaultSpatialSpec.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
 * not ported: AppBarWithSearch (ported as the composable of this name below in this file)
 * not ported: AppBarWithSearchImpl (its body is that composable's)
 * not ported: expressive (the theme chooses the scheme, this reads the one it holds)
 */
@Composable
internal fun ListTopRow(
    open: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    autoFocus: Boolean,
    onClose: () -> Unit,
    capsule: @Composable (Modifier) -> Unit
) {
    val motionScheme = MaterialTheme.motionScheme
    // The capsule's row in whole pixels as AppBarWithSearch lays it, each padding rounded on its own around the field
    // (4 dp is 10.5 px at 420 dpi: 11 + 126 + 11), so the field's row is not a pixel shorter than the capsule's.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
    val rowHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
        (AppBarWithSearchVerticalPadding.roundToPx() + TopActionSize.roundToPx() + AppBarWithSearchVerticalPadding.roundToPx()).toDp()
    }
    androidx.compose.animation.AnimatedContent(
        open,
        transitionSpec = {
            (androidx.compose.animation.fadeIn(motionScheme.defaultEffectsSpec()) togetherWith
                androidx.compose.animation.fadeOut(motionScheme.defaultEffectsSpec()))
                .using(androidx.compose.animation.SizeTransform { _, _ -> motionScheme.defaultSpatialSpec() })
        },
        contentAlignment = Alignment.Center,
        label = "search"
    ) { isVisible ->
        Box(Modifier.fillMaxWidth().heightIn(min = rowHeight), contentAlignment = Alignment.Center) {
            if (isVisible) SearchPill(
                query, onQuery, hint = "Search",
                modifier = Modifier.widthIn(max = CENTER_COLUMN_WIDTH).fillMaxWidth(),
                floating = true, autoFocus = autoFocus,
                onClose = onClose
            )
            else HomeHeaderLayoutMobile { widthStyle -> capsule(widthStyle) }
        }
    }
}

/**
 * AppBarWithSearch: a bar with a navigation icon at its start, the input field taking the room left and actions at its
 * end, here drawn as one glass capsule (FloatingPane) in the place of Material's Surface. The navigation icon is the
 * filter pill, the input field the Search part that opens the real field in its place. The body is the source's
 * AppBarWithSearchImpl: a Row, the icon in a Box padded at the start, the field in a Box with the weight.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SearchBar.kt#AppBarWithSearch
 * not ported: AppBarWithSearchImpl (its body is this function's), SearchBarState and its expansion (the field opens
 * through SearchPill), colors and AppBarWithSearchColors, the scrolled colours and animateColorAsState, tonalElevation
 * and shadowElevation (the glass draws its own), windowInsets and scrollBehavior (TabFrame's top holds it), SearchBarImpl
 * (the input field is drawn by the caller), the actions slot (Settings is TabFrame's trailing action)
 */
@Composable
private fun AppBarWithSearch(
    inputField: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable (() -> Unit)? = null,
    shape: androidx.compose.ui.graphics.Shape = CircleShape
) {
    FloatingPane(shape = shape, modifier = modifier) {
        Row(
            modifier = Modifier.heightIn(min = TopActionSize).padding(horizontal = AppBarWithSearchHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            navigationIcon?.let {
                Box(Modifier.padding(start = AppBarWithSearchHorizontalPadding)) { it() }
            }
            Box(modifier = Modifier.weight(1f).padding(vertical = AppBarWithSearchVerticalPadding)) { inputField() }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationLine(
    c: Conversation,
    name: String?,
    /** The newest message's media wait for a tap (a stranger's, Settings asking so): nothing is read or decoded. */
    holdMedia: Boolean,
    photo: String?,
    look: com.yaz.sms.core.dial.ContactLook.Look?,
    pinned: Boolean,
    onOpen: () -> Unit,
    onPeek: () -> Unit,
    encrypted: Boolean,
    left: com.yaz.sms.core.sms.SwipeAction,
    right: com.yaz.sms.core.sms.SwipeAction,
    archived: Boolean,
    /** In the Trash, what remains of the 30 days, in the place of the time. */
    note: String? = null,
    onSwipe: (com.yaz.sms.core.sms.SwipeAction) -> Unit,
    /** Several at once (AOSP Messaging's multi select): null out of it, else whether this one is taken. */
    selected: Boolean? = null,
    /**
     * The conversation shown beside the list on a wide window: its card carries the accent, as the open
     * conversation in Google Messages and Signal on a tablet (ZoneSurface's accent, Modules ui/component).
     */
    open: Boolean = false,
    /** A group's people, for the cluster of their faces. */
    members: List<PinnedFace> = emptyList(),
    /** Where the user's own newest message stands, drawn before the time (Signal's DeliveryStatusView); null when it is not theirs. */
    delivery: Delivery? = null,
    /** The conversation is silenced: a bell after the name (AOSP Messaging's mNotificationBellView). */
    silenced: Boolean = false,
    /** The words of an older message the search found here, shown in place of the last message, [target] in bold. */
    found: String? = null,
    target: String = "",
    /**
     * A long press lifts the card in place (the panes kit's HoldMenu) instead of a glance: called with the card's
     * bounds in its window. Null keeps [onPeek], as the pinned faces do.
     */
    onHold: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    /** The card is lifted in the menu's window: the original stays in place, drawn clear. */
    hidden: Boolean = false,
    /** The card's outer size: a column's width by default, a grid cell's in the grid. */
    modifier: Modifier = Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth()
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    // An empty name falls back to the formatted number, else "Unknown" (Dialer's CallLine after AOSP Dialer's
    // CallLogEntryText.java). The number is shown wrapped left to right (shownNumber, LineageOS Dialer's
    // ContactGridManager.updateDeviceNumberRow), so it never reads "33612345678+" in right-to-left text; an empty one
    // stays empty for "Unknown".
    // https://github.com/LineageOS/android_packages_apps_Dialer/blob/lineage-22.2/java/com/android/incallui/contactgrid/ContactGridManager.java#updateDeviceNumberRow
    val title = remember(name, c.address) {
        val formatted = Numbers.format(context, c.address)
        conversationTitle(name, if (formatted.isBlank()) formatted else shownNumber(formatted))
    }
    val unread = c.unread > 0
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    // The theme's springs (MotionScheme.expressive()): the press and the swipe's way back small spatial moves
    // (fastSpatialSpec); the card leaving across its column a larger one (defaultSpatialSpec, damped enough that it
    // never swings back into sight).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    val sink by animateFloatAsState(if (pressed) 0.97f else 1f, motion.fastSpatialSpec(), label = "sink")

    // Swiped either way, it follows the finger and, past a point, does
    // what Settings chose for that side (archive and delete at first).
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pull = remember { androidx.compose.animation.core.Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    val reach = with(androidx.compose.ui.platform.LocalDensity.current) { 88.dp.toPx() }
    val side = if (pull.value < 0f) left else right
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    Box(modifier.onGloballyPositioned { bounds = it.boundsInWindow() }.graphicsLayer { alpha = if (hidden) 0f else 1f }.pointerInput(c.threadId, left, right) {
        detectHorizontalDragGestures(
            onDragEnd = {
                val action = if (pull.value < 0f) left else right
                val fire = armed && action != com.yaz.sms.core.sms.SwipeAction.NONE
                armed = false
                scope.launch {
                    if (fire && (action == com.yaz.sms.core.sms.SwipeAction.DELETE || action == com.yaz.sms.core.sms.SwipeAction.ARCHIVE)) {
                        // It leaves the way it was pushed.
                        pull.animateTo(if (pull.value < 0f) -size.width.toFloat() else size.width.toFloat(), motion.defaultSpatialSpec())
                        onSwipe(action)
                        pull.snapTo(0f)
                    } else {
                        if (fire) onSwipe(action)
                        pull.animateTo(0f, motion.fastSpatialSpec())
                    }
                }
            },
            onDragCancel = {
                armed = false
                scope.launch { pull.animateTo(0f, motion.fastSpatialSpec()) }
            },
            onHorizontalDrag = { change, dx ->
                val beyond = kotlin.math.abs(pull.value) > reach
                val next = (pull.value + dx * (if (beyond) 0.35f else 1f)).coerceIn(-reach * 1.6f, reach * 1.6f)
                scope.launch { pull.snapTo(next) }
                val now = kotlin.math.abs(next) >= reach && (if (next < 0f) left else right) != com.yaz.sms.core.sms.SwipeAction.NONE
                if (now != armed) {
                    armed = now
                    haptics.threshold(now)
                }
                change.consume()
            }
        )
    }) {
        // Under the line as it slides: what letting go will do, on the side it uncovers.
        if (pull.value != 0f && side != com.yaz.sms.core.sms.SwipeAction.NONE) {
            val danger = side == com.yaz.sms.core.sms.SwipeAction.DELETE
            val tint = when {
                !armed -> MaterialTheme.colorScheme.onSurfaceVariant
                danger -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.primary
            }
            val icon = when (side) {
                com.yaz.sms.core.sms.SwipeAction.ARCHIVE -> if (archived) AppIcons.Unarchive else AppIcons.Archive
                com.yaz.sms.core.sms.SwipeAction.DELETE -> AppIcons.Delete
                com.yaz.sms.core.sms.SwipeAction.READ -> if (c.unread > 0) AppIcons.DoneAll else AppIcons.MarkUnread
                com.yaz.sms.core.sms.SwipeAction.PIN -> AppIcons.PushPin
                else -> AppIcons.Reply
            }
            val label = when (side) {
                com.yaz.sms.core.sms.SwipeAction.READ -> if (c.unread > 0) "Mark as read" else "Mark as unread"
                com.yaz.sms.core.sms.SwipeAction.ARCHIVE -> if (archived) "Unarchive" else "Archive"
                com.yaz.sms.core.sms.SwipeAction.PIN -> if (pinned) "Unpin" else "Pin"
                else -> side.label
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(if (pull.value < 0f) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 20.dp).graphicsLayer {
                        val shown = (kotlin.math.abs(pull.value) / reach).coerceIn(0f, 1f)
                        alpha = shown
                        scaleX = 0.7f + 0.3f * shown
                        scaleY = 0.7f + 0.3f * shown
                    }
            ) {
                Icon(icon, contentDescription = null, tint = tint)
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
            }
        }
        // The list card of every app: Material 3's extraLarge corner (ShapeTokens.CornerExtraLarge, 28 dp,
        // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ShapeTokens.kt).
        val shape = MaterialTheme.shapes.extraLarge
        ZoneSurface(
            shape = shape,
            accent = open,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = sink
                scaleY = sink
                translationX = pull.value
            }.clip(shape).combinedClickable(
                interactionSource = press,
                indication = null,
                onClickLabel = "Open",
                onLongClickLabel = if (onHold != null) "Actions" else "Glance",
                onClick = {
                    haptics.tick()
                    onOpen()
                },
                onLongClick = {
                    haptics.firm()
                    if (onHold != null) onHold(bounds) else onPeek()
                }
            )
        ) {
            // The row of Dialer's recents (RecentsScreen.kt CallLine, after AOSP Dialer's call log entry) and of
            // Signal's conversation list item (conversation_list_item_view.xml, avatar at the start, the name with
            // the date pinned at the end of the same line, the snippet under it and the unread count at its end):
            // the face, then a column that takes all the width left. First line the name (or the number) and the
            // time (or the Trash's note), second line the last message and the unread count. The lock and the
            // pin sit on the face's bottom corners.
            // The face is centred on the name and message block (Google Messages and iOS Messages centre the
            // avatar on the two lines; Signal anchors it to the name's top, the user asked for centred), the whole
            // row centred in a grid cell made taller by a neighbour's thumbnail.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)) {
                Box(Modifier.padding(start = 6.dp)) {
                    // Taken in the multi select: the check stands where the face was.
                    if (selected == true) Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(CARD_FACE).background(MaterialTheme.colorScheme.primary, CircleShape)
                    ) {
                        Icon(AppIcons.Done, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    else FaceAvatar(name?.takeIf { it.isNotBlank() }, photo, look, members, CARD_FACE)
                    if (encrypted) FaceMark(AppIcons.Lock, "End-to-end encrypted", Modifier.align(Alignment.BottomStart).offset(x = (-2).dp, y = 2.dp))
                    if (pinned) FaceMark(AppIcons.PushPin, "Pinned", Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp))
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    // The name takes what the time leaves and is cut with an ellipsis; the time is never cut and
                    // never wraps. The time is centred on the name's line (Signal's conversation_list_item_view.xml:
                    // conversation_list_item_date constrained top and bottom to the name,
                    // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/res/layout/conversation_list_item_view.xml).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The name, then the bell right after it (AOSP Messaging's mNotificationBellView, shown for a
                        // conversation whose notifications are off, ConversationListItemView.java,
                        // https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/ui/conversationlist/ConversationListItemView.java).
                        // The bell is measured first, so a long name is cut before it, never the bell.
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            // The name starts at the face's side whatever its script (Dialer's CallLine, Compose's
                            // TextDirection): an Arabic name in a left-to-right app would end up against the time.
                            // A name is never cut before its second line (Suite U1, requests.md point 37): two lines, a
                            // word wider than the line broken at a syllable with a hyphen, then the ellipsis.
                            // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/Hyphens.kt#Hyphens
                            // not ported: None, Unspecified, valueOf, toString (Hyphens' other values and its serialisation: a name takes Auto alone)
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr,
                                hyphens = Hyphens.Auto
                            ),
                            fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (name.isNullOrBlank()) 1 else 2,
                            // A number is cut in its middle, so its last digits, the ones that tell it apart, stay
                            // (Compose's TextOverflow.MiddleEllipsis, single line).
                            overflow = if (name.isNullOrBlank()) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (silenced) {
                            Spacer(Modifier.width(6.dp))
                            Icon(AppIcons.NotificationsOff, contentDescription = "Silenced", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                        }
                        Spacer(Modifier.width(8.dp))
                        // The user's own newest message: its tick (or the error mark) before the time, the icons and
                        // tints of the thread's MessageFooter; the words are for TalkBack.
                        if (delivery != null) {
                            Icon(
                                when (delivery) {
                                    Delivery.Sending -> AppIcons.Schedule
                                    Delivery.Sent -> AppIcons.Done
                                    Delivery.Delivered, Delivery.Read -> AppIcons.DoneAll
                                    Delivery.Failed -> AppIcons.Error
                                },
                                contentDescription = delivery.word,
                                tint = when (delivery) {
                                    Delivery.Failed -> MaterialTheme.colorScheme.error
                                    Delivery.Read -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            note ?: timeLabel(context, c.date),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    // The last message straight in the card; its end stops before the unread count, which sits at
                    // the end of the message's first line, right under the time (Signal's
                    // conversation_list_item_view.xml: conversation_list_item_status_container at the parent's end,
                    // below the date, level with the summary's first line,
                    // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/res/layout/conversation_list_item_view.xml).
                    // The rule: the count and the message block are both aligned by their first baseline
                    // (alignByBaseline; the block hands its baseline up through FirstLine), so the two meet whatever
                    // the font size or script. A subject above the text keeps the rule: the count meets the subject's
                    // line; under a picture or a card, the first line of the words.
                    Row {
                        if (found != null) Text(
                            remember(found, target) { foundSnippet(found, target) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).alignByBaseline().heightIn(min = 20.dp)
                        ) else LastMessageBubble(
                            c, unread, who = if (c.fromMe) "you" else title, hold = holdMedia,
                            time = note ?: timeLabel(context, c.date),
                            modifier = Modifier.weight(1f).alignByBaseline()
                        )
                        if (unread) {
                            Spacer(Modifier.width(8.dp))
                            UnreadBadge(c.unread, Modifier.alignByBaseline())
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * A small mark on a face's bottom corner (the lock of an encrypted conversation, the pin): a round of the card's
 * colour so the mark reads over a photo, the icon in the accent. Taken from HomeParts' count badge on the pinned
 * faces (feature/conversations/HomeParts.kt, a round aligned to the face's corner and offset). No outside app's
 * code for such marks was found (GitHub code search of Element X's avatar components and Signal's conversation
 * list, 2026-10-28). TalkBack reads the description with the card.
 */
@Composable
internal fun FaceMark(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, modifier: Modifier = Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(18.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)) {
        Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
    }
}

/** The face of a person card. */
private val CARD_FACE = 48.dp

/**
 * The text of a conversation's title: its name, else the number as formatted, else "Unknown". A blank name counts
 * as empty. Dialer's CallLine (RecentsScreen.kt: `name ?: shown`, name taken only when not blank, shown =
 * formatted number `ifBlank { "Unknown" }`) after AOSP Dialer's CallLogEntryText.java.
 */
internal fun conversationTitle(name: String?, formatted: String): String =
    name?.takeIf { it.isNotBlank() } ?: formatted.ifBlank { "Unknown" }

/**
 * The unread count's text: the number, "9+" past nine. Signal's ConversationListItem.java sets the indicator's
 * text from the count (setUnreadIndicator, https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListItem.java);
 * the cap at nine is this app's badge as before (HomeParts' pinned faces).
 */
/**
 * Signal's unread indicator (conversation_list_item_view.xml): wrap_content, minWidth 18 dp, a round of the
 * accent behind white text, so it grows with the font and "9+" is never clipped. TalkBack reads it as "3 unread".
 */
@Composable
internal fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    // The Text itself carries the disc, so its baseline reaches the Row: the caller passes Modifier.alignByBaseline()
    // (a Row's scope alone offers it) and the count meets the message's first baseline at any font size or script.
    Text(
        unreadLabel(count),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimary,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(horizontal = 5.dp, vertical = 1.dp)
            .clearAndSetSemantics { contentDescription = "$count unread" }
    )
}

// "9+" shown left to right as a number is (shownNumber: BidiFormatter.unicodeWrap with TextDirectionHeuristics.LTR), so a
// right-to-left layout never reads it "+9"; the semantics keep their own words (UnreadBadge's "$count unread").
// https://github.com/LineageOS/android_packages_apps_Dialer/blob/lineage-22.2/java/com/android/incallui/contactgrid/ContactGridManager.java#updateDeviceNumberRow
internal fun unreadLabel(count: Int): String = if (count > 9) com.yaz.sms.feature.compose.shownNumber("9+") else count.toString()

/**
 * A stack that hands up the first baseline of its first child that has one, as a Text does (a Column does not), so a
 * Row can align the unread count on it with alignByBaseline: a subject's first line, or under a picture or a card the
 * first line of the words. The child's own offset is added.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/commonMain/kotlin/androidx/compose/foundation/layout/Row.kt#alignByBaseline
 * not ported: RowScope.alignBy(alignmentLine) and alignBy(alignmentLineBlock) (only the first baseline is aligned),
 * RowScope.weight and align (called, not redeclared), Row itself (the library's)
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/commonMain/kotlin/androidx/compose/foundation/layout/Row.kt#alignByBaseline
 */
@Composable
internal fun FirstLine(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        var alignmentLine = AlignmentLine.Unspecified
        var alignBy = 0
        placeables.forEach {
            val baseline = it[FirstBaseline]
            if (alignmentLine == AlignmentLine.Unspecified && baseline != AlignmentLine.Unspecified) alignmentLine = alignBy + baseline
            alignBy += it.height
        }
        val width = (placeables.maxOfOrNull { it.width } ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val lines: Map<AlignmentLine, Int> = if (alignmentLine == AlignmentLine.Unspecified) emptyMap() else mapOf<AlignmentLine, Int>(FirstBaseline to alignmentLine)
        layout(width, alignBy.coerceIn(constraints.minHeight, constraints.maxHeight), lines) {
            var alignBy = 0
            placeables.forEach {
                it.placeRelative(0, alignBy)
                alignBy += it.height
            }
        }
    }
}

/**
 * Where the user's own newest message stands, for the mark before the time; null when the newest message is not
 * theirs, or is a draft. Read as the thread's own bubble does (ThreadScreen: the chat's read mark, then failed,
 * leaving, delivered, else sent), from what readConversations kept of the same row.
 */
internal fun deliveryOf(c: Conversation, chat: com.yaz.sms.core.chat.RichChat): Delivery? = when {
    !c.fromMe || c.draft != null || c.lastId == 0L -> null
    chat.refOf(c.lastMms, c.lastId)?.seen == true -> Delivery.Read
    c.failed -> Delivery.Failed
    c.sending -> Delivery.Sending
    c.delivered -> Delivery.Delivered
    else -> Delivery.Sent
}

/**
 * The words of a message that the search found, cut around the first match with an ellipsis where the text goes on,
 * every match in bold. Ported from AOSP Messaging's SearchActivity.TextViewSnippet (setText, onLayout:
 * pattern "\b" + the quoted target, case insensitive; the snippet starts at the first match; each match gets a
 * bold StyleSpan; https://android.googlesource.com/platform/packages/apps/Mms/+/refs/heads/main/src/com/android/mms/ui/SearchActivity.java).
 * Changed for the card: the window is a fixed lead before the match instead of one grown to the width of the view
 * (the card's own two lines cut the end), and each word of the query is lit, as the provider's search matches words.
 * The text is first cleared of the chat's markup, effects and reaction wording, as the card's last message is.
 */
internal fun foundSnippet(body: String, target: String): androidx.compose.ui.text.AnnotatedString {
    val text = com.yaz.sms.core.sms.Markup.plain(com.yaz.sms.core.sms.Effects.plain(com.yaz.sms.core.sms.SmsReactions.plain(body))).replace('\n', ' ')
    val words = target.split(' ', '\t').filter { it.isNotEmpty() }
    if (words.isEmpty()) return androidx.compose.ui.text.AnnotatedString(text)
    val pattern = Regex(words.joinToString("|") { (if (it.first().isLetterOrDigit()) "\\b" else "") + Regex.escape(it) }, RegexOption.IGNORE_CASE)
    val first = pattern.find(text)?.range?.first ?: 0
    val from = if (first > LEAD) first - LEAD else 0
    val shown = (if (from > 0) "…" else "") + text.substring(from)
    return androidx.compose.ui.text.buildAnnotatedString {
        append(shown)
        pattern.findAll(shown).forEach { m ->
            addStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
        }
    }
}

/** How much of the message stands before the first match on the card. */
private const val LEAD = 24

/**
 * The conversation's last message straight in the card, no bubble (Signal's conversation_list_item_view.xml: the
 * snippet is plain text, two lines, under the name). A message the user sent starts with "You:" (Signal's list
 * item prefixes the sender), a draft keeps "Draft:" (bold), a message that failed keeps "Not sent:" in the error
 * colour, a picture message's subject is the first line (AOSP Messaging's ConversationListItemView.setSubject).
 * Two lines at most, then an ellipsis. Not clickable: the card is the tap target.
 */
@Composable
private fun LastMessageBubble(c: Conversation, unread: Boolean, who: String, hold: Boolean, time: String, modifier: Modifier = Modifier) {
    // What the newest message is besides words (LastMessagePreview.kt): a reaction, a picture or a film, a sound,
    // a card, a place, a file, a link alone. Null for words and for a draft.
    val lead = remember(c) { Lead.of(c) }
    if (lead is Lead.Reaction) {
        ReactionBubble(c, lead, who, unread, time, modifier)
        return
    }
    val said = lead?.caption(c) ?: c.snippet
    val words = com.yaz.sms.core.sms.Markup.plain(com.yaz.sms.core.sms.Effects.plain(com.yaz.sms.core.sms.SmsReactions.plain(said)))
    val draft = c.draft?.let { com.yaz.sms.core.sms.Markup.plain(it) }
    val subject = c.subject?.takeIf { c.draft == null }
    // A message of a subject alone has no snippet line.
    // A message the user sent starts with "You:" (a draft with "Draft:", a failure with "Not sent:").
    val sent = c.fromMe && !c.failed && draft == null
    val text = when {
        draft != null -> androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)) { append("Draft:") }
            append(" ")
            append(draft)
        }
        said.isEmpty() -> null
        // With a lead, "Not sent:" stands on a line of its own above it.
        c.failed && lead == null -> androidx.compose.ui.text.AnnotatedString("Not sent: $words")
        sent -> androidx.compose.ui.text.AnnotatedString("You: $words")
        else -> androidx.compose.ui.text.AnnotatedString(words)
    }
    val ink = when {
        c.failed -> MaterialTheme.colorScheme.error
        unread -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val weight = if (unread) FontWeight.Medium else FontWeight.Normal
    // At least one line high, for a message with nothing to say.
    FirstLine(modifier.heightIn(min = 20.dp)) {
        if (subject != null) Text(
            "Subject: $subject",
            style = MaterialTheme.typography.bodyMedium,
            color = ink,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (lead != null) {
            if (c.failed) Text("Not sent:", style = MaterialTheme.typography.bodyMedium, color = ink, fontWeight = FontWeight.Bold)
            LeadView(lead, who, hold, ink, weight)
        }
        if (text != null) Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = ink,
            fontWeight = weight,
            modifier = Modifier.padding(top = if (lead != null) 4.dp else 0.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The conversations laid out in [columns] cells of equal width, each row as tall as its tallest card, as
 * SettingsScreen's TileGrid does it (equal cells, a row of IntrinsicSize.Min whose cells fill its height; a
 * last row that is not full is centred).
 */
@Composable
private fun CardRow(cards: List<Conversation>, cell: androidx.compose.ui.unit.Dp, gap: androidx.compose.ui.unit.Dp, modifier: Modifier, card: @Composable (Conversation, Modifier) -> Unit) {
    Row(
        modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
    ) {
        cards.forEach { c -> androidx.compose.runtime.key(c.threadId) { card(c, Modifier.width(cell).fillMaxHeight()) } }
    }
}

/** The date of each conversation's newest message when it was made ready. */
private val warmed = HashMap<Long, Long>()

/** What the Undo pane says, and what its button does. */
internal class UndoOffer(val text: String, val undo: () -> Any?)

/**
 * The words of the list when a filter leaves it empty: Element X's RoomListFiltersEmptyStateResources, the title
 * and the subtitle, built from the filters selected. Here only Unread is a filter of the inbox (the Archive, the
 * Trash and Spam are places with their own empty words).
 * Not ported: RoomListFilter.People, RoomListFilter.Rooms, RoomListFilter.Favourites, RoomListFilter.Invites (filters
 * this list does not have), StringRes (the words are written here), isSpaceFilterSelected's spaces (no spaces here).
 */
internal data class FiltersEmptyState(val title: String, val subtitle: String) {
    companion object {
        // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/home/impl/src/main/kotlin/io/element/android/features/home/impl/filters/RoomListFiltersEmptyStateResources.kt#fromSelectedFilters
        fun fromSelectedFilters(selectedFilters: List<Filter>, isSpaceFilterSelected: Boolean = false): FiltersEmptyState? {
            return when {
                isSpaceFilterSelected -> FiltersEmptyState(
                    title = "No conversations found",
                    subtitle = "Remove a filter to see more."
                )
                selectedFilters.isEmpty() -> null
                selectedFilters.size == 1 -> {
                    when (selectedFilters.first()) {
                        Filter.UNREAD -> FiltersEmptyState(
                            title = "No unread conversations",
                            subtitle = "Everything is read."
                        )
                        else -> null
                    }
                }
                else -> FiltersEmptyState(
                    title = "No conversations found",
                    subtitle = "Remove a filter to see more."
                )
            }
        }
    }
}

/**
 * Signal's ThreadTable.setForcedUnread for Android's store, which has no such flag: the newest message received in
 * each thread is set unread (read = 0), so the list counts one unread message and the dot shows. True when every
 * thread could be marked; false when one has nothing received, or the store refused (SMS is not the default app).
 * Shaped like Messages.markRead (this app's data/sms/Messages.kt, the same two tables written the same way).
 * Not ported: markRead (the opposite write: read and seen to 1 for the whole thread), SignalDatabase.threads(), the
 * forced-unread column (Signal's own database).
 */
// https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/data/sms/Messages.kt#markRead
internal fun setForcedUnread(context: android.content.Context, ids: Collection<Long>): Boolean {
    var marked = true
    for (threadId in ids) {
        val thread = arrayOf(threadId.toString())
        val done = runCatching {
            val smsId = context.contentResolver.query(
                android.provider.Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(android.provider.Telephony.Sms._ID, android.provider.Telephony.Sms.DATE),
                "${android.provider.Telephony.Sms.THREAD_ID} = ?", thread, "${android.provider.Telephony.Sms.DATE} DESC LIMIT 1"
            )?.use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else null }
            // A picture message keeps its date in seconds, an SMS in milliseconds.
            val mmsId = context.contentResolver.query(
                android.provider.Telephony.Mms.Inbox.CONTENT_URI,
                arrayOf(android.provider.Telephony.Mms._ID, android.provider.Telephony.Mms.DATE),
                "${android.provider.Telephony.Mms.THREAD_ID} = ?", thread, "${android.provider.Telephony.Mms.DATE} DESC LIMIT 1"
            )?.use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) * 1000 else null }
            val row = when {
                smsId == null && mmsId == null -> return@runCatching false
                mmsId == null || (smsId != null && smsId.second >= mmsId.second) ->
                    android.content.ContentUris.withAppendedId(android.provider.Telephony.Sms.CONTENT_URI, smsId!!.first)
                else -> android.content.ContentUris.withAppendedId(android.provider.Telephony.Mms.CONTENT_URI, mmsId.first)
            }
            context.contentResolver.update(
                row,
                android.content.ContentValues().apply { put(android.provider.Telephony.Sms.READ, 0) },
                null, null
            ) > 0
        }.getOrDefault(false)
        if (!done) marked = false
    }
    return marked
}

/**
 * The list's questions, each laid as Frontr's DeleteFolderDialog (the user, 2026-12-02: a title that asks, at most one
 * short line, the action and Cancel), moved out of ConversationsScreen so that a picture draws each, as
 * DeleteFolderDialog was moved out of FoldersScreen. A deletion or a block drops touches while another app's window
 * covers the dialog (refuseObscuredTaps); a failure with nothing pending closes with Done alone, as RefreshDialog.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#DeleteFolderDialog
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#RefreshDialog
 * not ported: DeleteFolderDialog (its frame is taken by each dialog below; a folder's name is its own)
 * not ported: RefreshDialog (its slider of stops; only its Done alone is taken, in DeleteFailedDialog)
 */
@Composable
internal fun TrashDialog(count: Int, onDelete: () -> Unit, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        refuseObscuredTaps = true,
        title = { Text(if (count == 1) "Move this conversation to Trash?" else "Move $count conversations to Trash?") },
        text = { Text("Kept 30 days") },
        confirmButton = { BoldButton(filled = true, onClick = onDelete) { Text("Move to trash") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// Deleting for good, one conversation, several, or all of the Trash ([emptying], its count the one line).
@Composable
internal fun DeleteForeverDialog(count: Int, emptying: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        refuseObscuredTaps = true,
        title = { Text(if (emptying) "Empty Trash?" else if (count == 1) "Delete this conversation forever?" else "Delete $count conversations forever?") },
        text = if (!emptying) null else {
            { Text(if (count == 1) "1 conversation" else "$count conversations") }
        },
        confirmButton = { BoldButton(filled = true, onClick = onDelete) { Text(if (emptying) "Empty trash" else "Delete forever") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// A trashed conversation is restored before it is read: its name the one line.
@Composable
internal fun RestoreDialog(name: String, onRestore: () -> Unit, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore this conversation?") },
        text = { Text(name) },
        confirmButton = { BoldButton(filled = true, onClick = onRestore) { Text("Restore") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun BlockDialog(count: Int, onBlock: () -> Unit, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        refuseObscuredTaps = true,
        title = { Text(if (count == 1) "Block this number?" else "Block $count numbers?") },
        text = { Text("No calls or messages from them") },
        confirmButton = { BoldButton(filled = true, onClick = onBlock) { Text("Block") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// A deletion Android refused: Choose SMS when SMS is not the default app, else Done alone.
@Composable
internal fun DeleteFailedDialog(count: Int, isDefaultSmsApp: Boolean, onChooseSms: () -> Unit, onDismiss: () -> Unit, restricted: Boolean = false) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Could not delete 1 conversation" else "Could not delete $count conversations") },
        text = if (isDefaultSmsApp) null else {
            { Text(if (restricted) RESTRICTED_SETTINGS else "SMS is not your messaging app") }
        },
        confirmButton = {
            if (isDefaultSmsApp) QuietButton(onClick = onDismiss) { Text("Done") }
            else BoldButton(filled = true, onClick = onChooseSms) { Text(if (restricted) "Open settings" else "Choose SMS") }
        },
        dismissButton = if (isDefaultSmsApp) null else ({ QuietButton(onClick = onDismiss) { Text("Cancel") } })
    )
}
