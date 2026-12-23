package com.yaz.sms.feature.thread

import com.yaz.sms.ui.glass.glassZone
import com.yaz.sms.core.common.takeWhole

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyLayoutScrollScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import android.content.ClipData
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import com.yaz.sms.ui.component.staggeredItem
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import com.yaz.sms.ui.component.HeroGlow
import kotlin.math.roundToInt
import android.content.ClipboardManager
import android.provider.Telephony
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.theme.harmonized
import com.yaz.sms.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.MutableState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.yaz.sms.core.dial.NumberActions
import com.yaz.sms.core.dial.Numbers
import com.yaz.sms.core.dial.T9
import com.yaz.sms.core.sms.Codes
import com.yaz.sms.core.sms.MessageNotifier
import com.yaz.sms.core.sms.SmsSender
import com.yaz.sms.core.mms.MmsTransport
import com.yaz.sms.core.chat.RichChat
import com.yaz.sms.data.settings.SettingsStore
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import com.yaz.sms.core.chat.RichRef
import com.yaz.sms.core.translate.TranslationResult
import com.yaz.sms.core.translate.Translator
import java.util.Locale
import com.yaz.sms.data.contacts.PhoneBook
import com.yaz.sms.data.contacts.PhoneIndex
import com.yaz.sms.data.sms.Box as MessageBox
import com.yaz.sms.data.sms.Message
import com.yaz.sms.data.sms.Messages
import com.yaz.sms.feature.conversations.dayLabel
import com.yaz.sms.navigation.LocalReadableInset
import com.yaz.sms.ui.component.FloatingFrame
import com.yaz.sms.ui.component.FloatingPane
import com.yaz.sms.ui.component.FloatingTop
import com.yaz.sms.ui.component.PageGutter
import com.yaz.sms.ui.component.PillItem
import com.yaz.sms.ui.component.PillMenu
import com.yaz.sms.ui.component.PillMotion
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.component.rememberPillMenu
import com.yaz.sms.ui.icon.AppIcons
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlin.math.PI
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * One conversation on the whole screen: the messages pass under the name
 * at the top and under the message being written at the bottom, both in
 * glass. Opening it marks it read.
 */
@Composable
fun ThreadScreen(threadId: Long?, address: String, draft: String, onBack: () -> Unit, bubble: Boolean = false) {
    // The conversation's own background: the light all its glass lies on.
    val store: SettingsStore = koinInject()
    val settings by store.settings.collectAsState()
    var shownThread by remember { mutableStateOf(threadId) }
    // A conversation keeps flat panes for its bubbles; the person page takes the app's clear cards again.
    val appGlass = com.yaz.sms.ui.glass.LocalGlass.current
    val scheme = MaterialTheme.colorScheme
    val base = remember(appGlass == null, scheme) {
        if (appGlass == null) null else com.yaz.sms.ui.glass.glassLookOf(scheme, quiet = true, liquidZones = false)
    }
    // Unless chosen here, the person's own colour from the Contacts app.
    val context = LocalContext.current
    val personColor by androidx.compose.runtime.produceState<Int?>(null, address) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (address.contains(',')) null else com.yaz.sms.core.dial.ContactLook.ofNumber(context, address)?.color
        }
    }
    val chosen = shownThread?.let { settings.backgrounds[it] }
    val look = rememberSceneLook(chosen ?: personColor?.let { colorCode(it) }, base)
    androidx.compose.runtime.CompositionLocalProvider(com.yaz.sms.ui.glass.LocalGlass provides look) {
        Box(Modifier.fillMaxSize()) {
            // A photo chosen for this conversation, under everything.
            val picture by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, chosen, shownThread) {
                value = shownThread?.takeIf { chosen?.startsWith(PHOTO) == true }?.let { t ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { android.graphics.BitmapFactory.decodeFile(pictureFile(context, t).path)?.asImageBitmap() }.getOrNull()
                    }
                }
            }
            // No back arrow: the system back leaves (Frontr's PostDetailScreen, point 36); onBack is taken by the menu's
            // Archive and Delete alone.
            ThreadContent(threadId, address, draft, base, picture, doodles = chosen == DOODLE, bubble = bubble, onThread = { shownThread = it }, onBack = onBack)
            SceneWash(look)
        }
    }
}

@Composable
private fun ThreadContent(
    threadId: Long?,
    address: String,
    draft: String,
    appLook: com.yaz.sms.ui.glass.GlassLook?,
    picture: androidx.compose.ui.graphics.ImageBitmap?,
    doodles: Boolean,
    bubble: Boolean,
    onThread: (Long?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val messages: Messages = koinInject()
    val book: PhoneBook = koinInject()
    val scope = rememberCoroutineScope()
    // A short word where a failure used to only buzz or say nothing (Media.kt's Toasts).
    val say: (String) -> Unit = { words -> android.widget.Toast.makeText(context, words, android.widget.Toast.LENGTH_SHORT).show() }
    // Without the SMS role no write to the provider: the dialog below offers to ask again (AOSP Messaging's
    // ConversationFragment.warnOfMissingActionConditions, https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ConversationFragment.java#warnOfMissingActionConditions).
    var missingRole by remember { mutableStateOf(false) }
    val askRole = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { }
    if (missingRole) MissingRoleDialog(
        onChoose = {
            missingRole = false
            val roles = context.getSystemService(android.app.role.RoleManager::class.java)
            runCatching { askRole.launch(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_SMS)) }.onFailure { say("Could not ask for it") }
        },
        onDismiss = { missingRole = false }
    )
    val contacts by book.entries.collectAsState()
    // Read once, then kept up to date by the book itself: not again at each conversation opened.
    LaunchedEffect(Unit) { if (book.canRead() && contacts.isEmpty()) book.refresh() }
    val changes by messages.changes.collectAsState()
    LaunchedEffect(Unit) { messages.watch() }
    val chat: RichChat = koinInject()
    // Media shared from another app, waiting for the conversation the user picks.
    val openRequests: com.yaz.sms.core.sms.OpenRequests = koinInject()
    val sharedIn by openRequests.sharedMedia.collectAsState()
    val sharedTo by openRequests.sharedTo.collectAsState()
    val chatChanges by chat.changes.collectAsState()
    val links by chat.links.collectAsState()
    val refs by chat.refs.collectAsState()
    // The starred messages, by uid (Zulip's starredMessages set, see StarStore).
    val starStore: com.yaz.sms.data.settings.StarStore = koinInject()
    val stars by starStore.stars.collectAsState()
    // The reactions the user sends most come first in the long press bar (ReactionStore, Element Web's recent emoji).
    val reactionStore: com.yaz.sms.data.settings.ReactionStore = koinInject()
    val reactionUses by reactionStore.uses.collectAsState()
    val reactionBar = remember(reactionUses) { com.yaz.sms.data.settings.ReactionHistory.bar(reactionUses) }
    // The "+" of the bar waits here for the emoji, whichever message asked: what to do with it.
    var emojiPick by remember { mutableStateOf<((String) -> Unit)?>(null) }

    // The thread is found from the numbers when only they are known, and the
    // numbers from the thread when only it is known (a notification).
    val given = remember(address) { address.split(',').map { it.trim() }.filter { it.isNotEmpty() } }
    var people by remember { mutableStateOf(given) }
    var thread by remember { mutableStateOf(threadId) }
    LaunchedEffect(address) {
        if (thread == null && given.isNotEmpty()) {
            thread = withContext(Dispatchers.IO) { runCatching { Telephony.Threads.getOrCreateThreadId(context, given.toSet()) }.getOrNull() }
        }
        val t = thread
        if (t != null) messages.addressesOf(t).takeIf { it.isNotEmpty() }?.let { people = it }
    }
    // A conversation opened before shows at once as it was left, then is read again.
    var list by remember { mutableStateOf(threadId?.let { opened.get(it)?.first } ?: emptyList()) }
    // Read only while the conversation is really in front: in the
    // background its new messages stay unread and notified.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val inFront by lifecycle.currentStateFlow.collectAsState()
    val shown = inFront.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    // The newest messages first; going back in the conversation reads more.
    var window by remember { mutableIntStateOf(Messages.PAGE) }
    val kept = remember { threadId?.let { opened.get(it) } }
    var rows by remember { mutableStateOf(kept?.second ?: emptyList()) }
    // The messages the rows on screen were made from.
    var rowsOfList by remember { mutableStateOf(kept?.first) }
    // The encrypted chat's events concern this conversation only when it goes over the chat.
    val overChat = remember(links, people) { people.size > 1 || people.any { '@' in it || chat.linkFor(it) != null } }
    val chatKey = if (overChat) chatChanges else 0
    // True once the conversation has been read as it is now: what was there when it opened is not
    // news, only what comes after it drops in (Google Messages and iOS Messages show a conversation
    // at its newest message at once; only a message arriving while it is open animates in).
    var read by remember { mutableStateOf(false) }
    // The provider could not be read: the list on screen stays, with a Retry (Messages.threadOrNull is null then).
    var loadFailed by remember { mutableStateOf(false) }
    var loadTry by remember { mutableIntStateOf(0) }
    // The window the list on screen was read with: a search for a message is over only once the widest one was read.
    var loadedWindow by remember { mutableIntStateOf(0) }
    LaunchedEffect(thread, changes, chatKey, window, loadTry) {
        val t = thread ?: return@LaunchedEffect
        // Opened for the first time: the newest few first, on screen at once, then the page.
        if (list.isEmpty() && window == Messages.PAGE) {
            val first = messages.threadOrNull(t, FIRST)
            if (first != null) list = first
            // On screen before the page is read: its rows are made first.
            if (!first.isNullOrEmpty()) androidx.compose.runtime.snapshotFlow { rowsOfList }.first { it === first }
        }
        val loaded = messages.threadOrNull(t, window)
        loadFailed = loaded == null
        if (loaded != null) {
            loadedWindow = window
            list = loaded
            read = true
        }
    }
    // The messages unread when the conversation opened, kept before they are marked read below: the divider
    // "N unread messages" stays until the conversation is left. The read flag is AOSP Messaging's
    // ConversationMessageData.getIsRead (MessageColumns.READ,
    // https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/datamodel/data/ConversationMessageData.java);
    // Signal Android takes the unread state once, when the conversation loads, before it marks anything read
    // (ConversationFragment: conversationItemDecorations.setUnreadState(unreadCount, firstUnreadId),
    // https://github.com/signalapp/Signal-Android app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ConversationFragment.kt).
    var unreadUids by remember(thread) { mutableStateOf<Set<String>>(emptySet()) }
    var unreadChecked by remember(thread) { mutableStateOf(false) }
    // True once the list may show: nothing unread, or opened at the divider (else a jump would show).
    var unreadSettled by remember(thread) { mutableStateOf(false) }
    LaunchedEffect(thread) {
        delay(1500)
        unreadSettled = true
    }
    // Signal's ConversationFragment: unreadCount, the first unread message and the conversation's window
    // (https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ConversationFragment.kt#onResume).
    var unreadTotal by remember(thread) { mutableIntStateOf(0) }
    var unreadReach by remember(thread) { mutableIntStateOf(-1) }
    LaunchedEffect(thread, list, shown) {
        val t = thread ?: return@LaunchedEffect
        if (!shown || list.isEmpty() || unreadChecked) return@LaunchedEffect
        if (unreadReach < 0) {
            // Read again, not from what the list holds: a conversation reopened from memory may be out of date.
            val count = messages.unreadCount(t)
            var limit = Messages.PAGE
            var fresh = messages.threadOrNull(t, limit) ?: return@LaunchedEffect
            // Further back until the oldest unread message is in the window, before the line is placed.
            while (fresh.size >= limit && limit < 5000 && fresh.count { it.box == MessageBox.RECEIVED && !it.read } < count) {
                limit *= 2
                fresh = messages.threadOrNull(t, limit) ?: return@LaunchedEffect
            }
            unreadUids = fresh.filter { it.box == MessageBox.RECEIVED && !it.read }.map { it.uid }.toSet()
            unreadTotal = count
            unreadReach = fresh.size
            if (limit > window) window = limit
        }
        if (list.size < unreadReach) return@LaunchedEffect
        unreadChecked = true
        if (unreadUids.isEmpty()) unreadSettled = true
    }
    // Opening a conversation clears the notice of a message that failed in it.
    LaunchedEffect(thread, shown) {
        val t = thread ?: return@LaunchedEffect
        if (shown) MessageNotifier(context).cancelFailed(t)
    }
    // The conversation in front keeps its notifications quiet (Signal's onResume setVisibleThread and onPause
    // clearVisibleThread, same file; in a bubble the notification holds the bubble, so not there).
    androidx.compose.runtime.DisposableEffect(thread, shown, bubble) {
        if (shown && !bubble) thread?.let { MessageNotifier.visibleThread = it }
        onDispose { if (!bubble && MessageNotifier.visibleThread == thread) MessageNotifier.visibleThread = -1L }
    }
    val index = remember(contacts, com.yaz.sms.core.dial.PrivateNames.version.intValue) { PhoneIndex(contacts, Numbers.countryIso(context)) }
    val to = people.firstOrNull().orEmpty()
    val group = people.size > 1
    // A group's people still in it, and whether the user left (the chat's group follows its members).
    val groupsNow by chat.groups.collectAsState()
    val members = remember(groupsNow, people) { if (group) chat.membersOf(people) else people }
    val left = remember(groupsNow, people) { group && chat.groupOf(people)?.left == true }
    val entry = remember(index, to) { index.find(T9.clean(to)) }
    val prefs by koinInject<SettingsStore>().settings.collectAsState()
    val title = if (group) thread?.let { prefs.groupNames[it] } ?: members.joinToString(", ") { index.find(T9.clean(it))?.name?.substringBefore(' ') ?: Numbers.format(context, it) }
    else if ('@' in to) chat.nameFor(to) ?: to.substringBefore('@')
    else entry?.name ?: Numbers.format(context, to)
    val canCall = !group && to.count(Char::isDigit) >= 3
    // With one number: the rich chat when it has SMS too, else SMS.
    val linked = remember(links, to) { if (group || to.isBlank()) null else chat.linkFor(to) }
    // A group goes over the encrypted chat when each of its members does.
    val encrypted = remember(links, people) { linked != null || (group && chat.groupReady(people)) }
    val broadcastThreads by com.yaz.sms.data.settings.BroadcastStore.of(context).threads.collectAsState()
    LaunchedEffect(encrypted, chatChanges, shown) { if (encrypted && shown) chat.markSeen(people) }
    // Live location (Delta Chat Android's location streaming): ours, while shared, and what the others share.
    val locator: com.yaz.sms.core.chat.LiveLocator = koinInject()
    val liveEnd = if (encrypted && !left) chat.liveChat(people)?.let { prefs.liveUntil[it] } else null
    val locationChanges by chat.locations.collectAsState()
    val chatReady by chat.ready.collectAsState()
    val liveSpots by androidx.compose.runtime.produceState(emptyList<RichChat.LiveSpot>(), encrypted, people, locationChanges, chatReady) {
        value = if (encrypted && chatReady) chat.liveSpots(people) else emptyList()
    }
    // "Updated N min ago" and the end of the sharing, read again every half minute while the screen is in front.
    var liveNow by remember { mutableStateOf(System.currentTimeMillis()) }
    val liveShown = liveEnd != null || liveSpots.isNotEmpty()
    LaunchedEffect(shown, liveShown, locationChanges) {
        liveNow = System.currentTimeMillis()
        while (shown && liveShown) {
            delay(30_000)
            liveNow = System.currentTimeMillis()
        }
    }
    val sharingLive = liveEnd != null && liveEnd > liveNow
    // Mentions in a group (Signal's): the others offered when @ is typed; "@Name" is the mention, in the chat and over SMS.
    val mentionSetting = remember { com.yaz.sms.core.chat.MentionSetting.of(context) }
    val mentionsOff by mentionSetting.off.collectAsState()
    val chatNames by androidx.compose.runtime.produceState<Map<String, String>>(emptyMap(), members, encrypted, group) {
        value = if (group && encrypted) chat.chatNames(members) else emptyMap()
    }
    val myNames by androidx.compose.runtime.produceState<List<String>>(emptyList(), group) {
        value = if (group) withContext(Dispatchers.IO) { com.yaz.sms.core.chat.MentionSetting.myNames(context) } else emptyList()
    }
    // The name each member goes by on this phone, and the number it stands for.
    val localNames = remember(members, index, group) {
        if (!group) emptyMap() else members.associateBy { p -> index.find(T9.clean(p))?.name ?: Numbers.format(context, p) }.mapKeys { it.key.trim() }.filterKeys { it.isNotEmpty() }
    }
    val mentionWords = remember(localNames, chatNames, myNames) { (localNames.keys + chatNames.values + myNames).distinct() }
    /** The words as the others must read them: each name given here replaced by the one the member chose in the chat. */
    fun mentionsWire(text: String): String? {
        if (!group || !encrypted || com.yaz.sms.core.chat.Mentions.STARTER !in text) return null
        val found = com.yaz.sms.core.chat.Mentions.find(text, localNames.keys)
        if (found.isEmpty()) return null
        return com.yaz.sms.core.chat.Mentions.replace(text, found) { f ->
            val phone = localNames.entries.firstOrNull { it.key.equals(f.name, ignoreCase = true) }?.value
            com.yaz.sms.core.chat.Mentions.STARTER + (phone?.let { chatNames[it] } ?: f.name)
        }.first
    }

    val density = LocalDensity.current
    var composerHeight by remember { mutableStateOf(0.dp) }
    // Where the composer begins and where the list ends, in the window: the last message keeps the same gap above it,
    // received or sent; the + tiles float over the conversation and never count in it.
    var composerTop by remember { mutableStateOf(Float.NaN) }
    var listBottom by remember { mutableStateOf(Float.NaN) }
    // The + tiles: the composer opens them, this screen draws them over the conversation (AttachArc.kt's AttachTilesState).
    val attachTiles = remember { AttachTilesState() }
    // A message swiped to answer it: shown over the field, sent quoted.
    var quote by remember { mutableStateOf<String?>(null) }
    var quoteFrom by remember { mutableStateOf<String?>(null) }
    // One of the user's own chat messages being changed: its chat id and text.
    var editing by remember { mutableStateOf<Pair<Int, String>?>(null) }
    // How long messages last in the encrypted chat, in seconds; 0 for always.
    var vanish by remember { mutableIntStateOf(0) }
    LaunchedEffect(encrypted, chatChanges) { vanish = if (encrypted) chat.timer(people) else 0 }
    // Messages waiting their few seconds before they go, and text taken back.
    val store: SettingsStore = koinInject()
    val sends: com.yaz.sms.core.sms.PendingSends = koinInject()
    val allWaiting by sends.waiting.collectAsState()
    val waiting = remember(allWaiting, people, thread) {
        val set = people.toSet()
        allWaiting.filter { (thread != null && it.thread == thread) || it.people.toSet() == set }
    }
    var restore by remember { mutableStateOf<String?>(null) }
    // The saved draft read from the database arrives late: the field takes it only while still empty,
    // so what the user has already typed is never overwritten (Composer's lateDraft).
    var lateDraft by remember { mutableStateOf<String?>(null) }
    // A send refused after the delay gives its text back, even if the screen was away meanwhile.
    val returnedAll by sends.returned.collectAsState()
    LaunchedEffect(returnedAll, people) {
        sends.takeReturned(people).takeIf { it.isNotEmpty() }?.let { restore = it.joinToString("\n") }
    }
    // The draft left last time back into the field, read as AOSP Messaging
    // reads it when its conversation opens (ReadDraftDataAction).
    LaunchedEffect(thread) {
        if (draft.isEmpty()) {
            val t = thread ?: return@LaunchedEffect
            withContext(Dispatchers.IO) { com.yaz.sms.data.sms.Drafts.of(context, t) }?.let { lateDraft = it }
        }
    }
    // A message held back to go at a chosen time.
    var scheduling by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var scheduled by remember { mutableStateOf(com.yaz.sms.core.sms.Timed.scheduled(context)) }
    // Received messages that arrive while the conversation is open drop in: those newer than
    // the newest one read when it opened, so neither the first read nor an older page counts.
    var known by remember { mutableStateOf<Set<String>?>(null) }
    var newestKnown by remember { mutableStateOf(0L) }
    // Sent with an effect: it plays here at once, and the bubble remembers it a while.
    val sentEffects = remember { androidx.compose.runtime.mutableStateMapOf<String, Pair<com.yaz.sms.core.sms.Effects.Effect, Long>>() }
    var playing by remember { mutableStateOf<Triple<com.yaz.sms.core.sms.Effects.Effect, String, androidx.compose.ui.geometry.Offset?>?>(null) }
    var fresh by remember { mutableStateOf<Set<String>>(emptySet()) }
    val haptics = rememberHaptics()
    // The tick of a message leaving: only when this conversation's screen is there to feel it.
    val peopleNow by androidx.compose.runtime.rememberUpdatedState(people)
    LaunchedEffect(sends) {
        sends.sent.collect { w -> if (w.people.toSet() == peopleNow.toSet()) haptics.done() }
    }
    LaunchedEffect(list, read) {
        if (!read) return@LaunchedEffect
        val received = list.filter { it.box == MessageBox.RECEIVED }.map { it.uid }.toSet()
        val before = known
        if (before != null) {
            val new = list.filter { it.box == MessageBox.RECEIVED && it.uid !in before && it.date > newestKnown }.map { it.uid }.toSet()
            if (new.isNotEmpty()) {
                fresh = fresh + new
                haptics.tick()
                // A message that came in with an effect, or whose words bring one, plays it.
                list.filter { it.uid in new }.maxByOrNull { it.date }?.let { m ->
                    val (words, carried) = com.yaz.sms.core.sms.Effects.read(m.body)
                    val screen = carried?.takeIf { it.screen } ?: com.yaz.sms.core.sms.Effects.fromWords(words)
                    screen?.let { playing = Triple(it, words, null) }
                }
            } else {
                // Opened on unread news: the newest unread one with an effect plays once.
                Unit
            }
        }
        known = received
        newestKnown = maxOf(newestKnown, list.maxOfOrNull { it.date } ?: 0L)
    }
    // The sending and its countdown belong to the app (PendingSends): leaving the conversation
    // never cancels a message in its delay. Here: what the screen alone does (effects, field, haptic).
    // The subject being written: offered over SMS and MMS only, never in the encrypted chat nor to someone without a
    // number; a message with one goes as MMS.
    val subjectState = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val subjectOffered = !encrypted && people.none { '@' in it }
    fun queue(text: String, sub: Int, attachments: List<com.yaz.sms.core.mms.Attachment>, quoted: String?, effect: com.yaz.sms.core.sms.Effects.Effect? = null) {
        // Not the default SMS app: nothing is written, the dialog offers the role (AOSP Messaging's sendMessage).
        if (!isReadyForAction(context)) {
            missingRole = true
            return
        }
        quote = null
        effect?.let { e ->
            sentEffects[text] = e to System.currentTimeMillis()
            if (e.screen) playing = Triple(e, text, null)
        }
        val subject = if (subjectOffered) com.yaz.sms.core.mms.MmsSubject.cleanse(subjectState.value) else null
        subjectState.value = null
        val seconds = store.current.undoSeconds
        val p = com.yaz.sms.core.sms.PendingSends.Waiting(
            key = System.nanoTime(), text = text, sub = sub, attachments = attachments, quoted = quoted, effect = effect,
            people = people, thread = thread, wire = mentionsWire(text), seconds = seconds,
            dueAt = android.os.SystemClock.elapsedRealtime() + seconds * 1000L, subject = subject
        )
        if (seconds <= 0) sends.sendNow(p) else sends.queue(p)
    }
    /**
     * "Send again x N": the user's own message goes [count] more times, each its own message through the same
     * path as the composer, PendingSends (undo delay, the encrypted chat when the person has it, SMS or MMS
     * otherwise), with the original's attachments (the parts of its picture message). Own idea of the user, no app
     * has it. The copies are spaced by [SEND_AGAIN_GAP] seconds (the pause between two messages of a run, idea only
     * from https://github.com/CodingInfinite/BulkSMSSender and https://github.com/AhsenSaeed/AndroidBulkSmsSender,
     * no licence file: no code taken), and each waits as its own item in PendingSends, so the Cancel of a waiting
     * bubble drops the copies not yet sent (idea of cancelling a run while it goes, same two repositories).
     * With Undo send off (undoSeconds 0) the copies after the first still wait their spacing, but not as undo
     * items: [com.yaz.sms.core.sms.PendingSends.Waiting.undo] is false, so the bubble shows a sending mark, no
     * countdown ring, and cannot be taken back.
     */
    fun sendAgain(m: Message, words: String, count: Int) {
        if (!isReadyForAction(context)) {
            missingRole = true
            return
        }
        val files = m.parts.map { com.yaz.sms.core.mms.Attachment(it.uri, it.contentType) }
        val undo = store.current.undoSeconds
        val now = android.os.SystemClock.elapsedRealtime()
        val base = System.nanoTime()
        repeat(count.coerceIn(1, SEND_AGAIN_MAX)) { i ->
            val seconds = undo + SEND_AGAIN_GAP * i
            val p = com.yaz.sms.core.sms.PendingSends.Waiting(
                key = base + i, text = words, sub = m.subId, attachments = files, quoted = null, effect = null,
                people = people, thread = thread, wire = mentionsWire(words), seconds = seconds,
                dueAt = now + seconds * 1000L, undo = undo > 0, subject = m.subject
            )
            if (seconds <= 0) sends.sendNow(p) else sends.queue(p)
        }
    }
    scheduling?.let { (text, sub) ->
        com.yaz.sms.feature.conversations.TimeChoice("Send later", onPick = { at ->
            com.yaz.sms.core.sms.Timed.schedule(context, com.yaz.sms.core.sms.Scheduled(System.currentTimeMillis(), people, text, at, sub))
            scheduled = com.yaz.sms.core.sms.Timed.scheduled(context)
            scheduling = null
        }, onDismiss = {
            restore = text
            scheduling = null
        })
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val calls = rememberCallChoices(to, linked != null, canCall)
    // Off the main thread: folding reactions and days over a long thread
    // would hold the first frame; the rows on screen stay until the new ones are ready.
    LaunchedEffect(list) {
        val from = list
        if (from === rowsOfList) return@LaunchedEffect
        rows = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { rowsOf(from) }
        rowsOfList = from
        thread?.let { opened.put(it, from to rows) }
    }
    val clusters = remember(rows, group) { clustersOf(rows, group) }
    // The names of the SIMs when more than one is active, by subscription id: the same lookup as the message's Details
    // (MessageDetails.kt, SubscriptionManager.activeSubscriptionInfoList displayName); AOSP Messaging's
    // ConversationMessageView.simNameVisible shows a SIM's name only for a multi-SIM phone, on the last message of a
    // cluster (!getCanClusterWithNextMessage).
    val simNames = remember(shown) {
        runCatching {
            if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE) != android.content.pm.PackageManager.PERMISSION_GRANTED) return@runCatching null
            context.getSystemService(android.telephony.SubscriptionManager::class.java)
                ?.activeSubscriptionInfoList?.takeIf { it.size > 1 }
                ?.associate { it.subscriptionId to it.displayName.toString() }
        }.getOrNull().orEmpty()
    }
    // The messages of the rows, oldest first: where a quote finds the message it answers.
    val bubbleMessages = remember(rows) { rows.filterIsInstance<Row.Bubble>().map { it.message } }
    // The divider: the oldest of the messages unread at opening that the rows show (a reaction folded under its
    // message has no row), and how many of them there are.
    val unreadMark = remember(rows, unreadUids, unreadTotal) {
        if (unreadUids.isEmpty()) null
        else rows.filterIsInstance<Row.Bubble>().filter { it.message.uid in unreadUids }.let { found ->
            // The count is the provider's (Messages.unreadCount), the line the oldest unread message the rows show.
            found.firstOrNull()?.let { it.message.uid to maxOf(found.size, unreadTotal) }
        }
    }
    // Opened with the divider near the top (Signal Android's UnreadDividerInstrumentationTest: "opens scrolled to
    // oldest unread" rather than at the bottom, https://github.com/signalapp/Signal-Android
    // app/src/androidTest/java/org/thoughtcrime/securesms/conversation/v2/UnreadDividerInstrumentationTest.kt).
    // The list is in reverse: the message's row is brought to the bottom edge, then the list is moved back
    // toward the newest by the room left, which stops at the newest message when all the unread ones fit.
    LaunchedEffect(unreadMark, read, rowsOfList === list, composerTop, listBottom, unreadChecked) {
        if (unreadSettled || !unreadChecked || unreadUids.isEmpty()) return@LaunchedEffect
        if (!read || rowsOfList !== list || composerTop.isNaN() || listBottom.isNaN()) return@LaunchedEffect
        val first = unreadMark?.first
        val row = if (first == null) -1 else rows.indexOfFirst { it.key == "m/$first" }
        if (row < 0) {
            unreadSettled = true
            return@LaunchedEffect
        }
        val before = scheduled.count { it.to.toSet() == people.toSet() } + waiting.size
        val key = "m/$first"
        runCatching {
            listState.scrollToItem(before + rows.size - 1 - row)
            var item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            var tries = 0
            while (item == null && tries++ < 3) {
                androidx.compose.runtime.withFrameNanos { }
                item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            }
            val info = listState.layoutInfo
            if (item != null) {
                val room = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding - item.size
                if (room > 0) listState.scrollBy(-room.toFloat())
            }
        }
        unreadSettled = true
    }
    // The day of the topmost message on screen floats under the header while the list moves, and goes
    // 1.5 s after it stops; never at rest at the newest message.
    val listMoving = listState.isScrollInProgress
    val awayFromNewest by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 } }
    // Telegram's updateMessagesVisiblePart
    // (https://github.com/DrKLO/Telegram/blob/master/TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java):
    // the floating date reads the topmost cell below clipTop, the line under the header where it sits (a view whose
    // bottom <= clipTop is skipped). The list is in reverse: an item's offset counts from the bottom of the content,
    // so its top in the list's own coordinates is viewportEndOffset - offset - size (LazyListLayoutInfo,
    // androidx LazyListMeasure.kt / LazyListMeasuredItem.kt: placed at mainAxisLayoutSize - offset - size), and
    // clipTop is afterContentPadding, the list's top padding (padding top + 8 dp).
    val dayOnTop by remember(rows, scheduled, waiting, people) {
        derivedStateOf {
            val before = scheduled.count { it.to.toSet() == people.toSet() } + waiting.size
            val zone = ZoneId.systemDefault()
            var label = ""
            val info = listState.layoutInfo
            for (item in info.visibleItemsInfo.asReversed()) {
                if (info.viewportEndOffset - item.offset <= info.afterContentPadding) continue
                val row = rows.getOrNull(rows.size - 1 - (item.index - before)) ?: continue
                label = when (row) {
                    is Row.Day -> row.label
                    is Row.Bubble -> dayLabel(Instant.ofEpochMilli(row.message.date).atZone(zone).toLocalDate())
                }
                break
            }
            label
        }
    }
    var dayShown by remember { mutableStateOf(false) }
    LaunchedEffect(listMoving) {
        if (listMoving && unreadSettled) dayShown = true
        else {
            delay(1500)
            dayShown = false
        }
    }
    // The floating day is on screen, its exit included: the in-flow heading it replaces stays hidden until it is gone,
    // so the same word is never drawn twice. Read in the rows' layer block only, never in composition.
    var dayHeld by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { dayShown && awayFromNewest }.collectLatest { floats ->
            if (floats) dayHeld = true
            else {
                delay(400)
                dayHeld = false
            }
        }
    }
    // Telegram's minDateChild (updateMessagesVisiblePart, ChatActivity.java): among the day headings whose bottom is
    // below clipTop, the topmost (smallest bottom). Its top, in the list's coordinates, drives the hiding of the
    // heading and the push of the floating day; read from layer blocks only (no recomposition per frame).
    val dayLine by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            var line: DayLine? = null
            // Ascending index runs from the bottom up: the last heading kept is the topmost.
            for (item in info.visibleItemsInfo) {
                val top = info.viewportEndOffset - item.offset - item.size
                if (top + item.size <= info.afterContentPadding) continue
                if ((item.key as? String)?.startsWith("day/") == true) line = DayLine(item.key, top)
            }
            line
        }
    }
    // The messages that have been in front of the user: those on screen (between the header and the field) once the
    // conversation has settled; one that comes in view is read, as Signal marks messages read as they are shown.
    var seen by remember(thread) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(thread) {
        androidx.compose.runtime.snapshotFlow {
            if (!unreadSettled) emptyList<String>()
            else {
                val info = listState.layoutInfo
                info.visibleItemsInfo.filter { item ->
                    val top = info.viewportEndOffset - item.offset - item.size
                    top + item.size > info.afterContentPadding && top < info.viewportEndOffset - info.beforeContentPadding
                }.mapNotNull { (it.key as? String)?.takeIf { k -> k.startsWith("m/") }?.removePrefix("m/") }
            }
        }.collect { onScreen -> if (!seen.containsAll(onScreen)) seen = seen + onScreen }
    }
    // Read only up to what was seen, or all at the bottom; the notification goes then, not on opening
    // (Element X's TimelinePresenter, sendReadReceiptIfNeeded, called when the scroll stops; ported below).
    val lastReadReceiptId = remember(thread) { mutableStateOf<String?>(null) }
    LaunchedEffect(thread, shown, unreadChecked, unreadSettled, list, seen) {
        val t = thread ?: return@LaunchedEffect
        // The settled list only: before, the newest end is not what the user looks at; no role, no write.
        if (!shown || !unreadChecked || !unreadSettled || !isReadyForAction(context)) return@LaunchedEffect
        val before = scheduled.count { it.to.toSet() == people.toSet() } + waiting.size
        sendReadReceiptIfNeeded(listState.firstVisibleItemIndex - before, rows.asReversed(), lastReadReceiptId, seen) { newest ->
            // Read exactly up to the newest message seen (Messages.markRead with upToDate), all of it at the bottom.
            val unread = list.filter { it.box == MessageBox.RECEIVED && !it.read }
            if (unread.isNotEmpty()) {
                if (newest == null) messages.markRead(t) else messages.markRead(t, newest.date)
            }
            // The provider's markRead cancels the notification once nothing is unread; in its bubble it is only quieted.
            if (bubble) MessageNotifier(context).settle(t) else if (unread.isEmpty()) MessageNotifier(context).cancel(t)
        }
    }
    // The incoming messages below the view that were not seen: unread when the conversation opened, or come in since.
    // Signal's count is the thread's unread messages (ConversationViewModel.scrollButtonStateStore, unreadCount); the
    // list is in reverse, so "below" is a smaller item index than the first visible one.
    val rowIndex = remember(rows) { rows.withIndex().associate { (i, r) -> r.key to i } }
    val unseenBelow by remember(rowIndex, waiting, people) {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex
            val before = scheduled.count { it.to.toSet() == people.toSet() } + waiting.size
            (unreadUids + fresh).count { uid ->
                uid !in seen && rowIndex["m/$uid"]?.let { r -> before + rows.size - 1 - r < first } == true
            }
        }
    }
    // A message added at the bottom while reading there comes into sight, not under the field (NewestInSight). The keys
    // of the list as its LazyColumn lays them out from the bottom: the scheduled messages, the waiting ones, the rows.
    val timelineItems = remember(rows, waiting, scheduled, people) {
        scheduled.filter { it.to.toSet() == people.toSet() }.map { "sched/${it.id}" } +
            waiting.asReversed().map { "wait/${it.key}" } + rows.asReversed().map { it.key }
    }
    NewestInSight(listState, timelineItems, newestKey = rows.lastOrNull()?.key, waitingCount = waiting.size)
    // The person's page, opened from their face: the calls, the tools, what was shared.
    // Held by OpenRequests, so a turn of the screen or a move between one pane and two keeps it open.
    val requests: com.yaz.sms.core.sms.OpenRequests = koinInject()
    val personOf by requests.personOf.collectAsState()
    val personOpen = personOf == address
    val showPerson: (Boolean) -> Unit = { on -> requests.personOf.value = if (on) address else null }
    // Another conversation opened (a notification) forgets the page left open in the last one.
    LaunchedEffect(address) { if (requests.personOf.value != address) requests.personOf.value = null }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var at by remember { mutableStateOf(0) }
    var sharedOpen by remember { mutableStateOf(false) }
    var silenceOpen by remember { mutableStateOf(false) }
    // This conversation as the list knows it, what the More menu archives or moves to the Trash (point 67), then the
    // list's own question and move (its confirmTrashMany, TrashDialog and moveToTrash), and back to the list.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#confirmTrashMany
    val all by messages.conversations.collectAsState()
    // A conversation opened alone (a bubble, a notification) may come before the list was ever read.
    LaunchedEffect(Unit) { if (all.isEmpty()) messages.refresh() }
    val taken = thread?.let { t -> all.firstOrNull { it.threadId == t } }
    val trash: com.yaz.sms.data.settings.TrashStore = koinInject()
    var confirmTrashMany by remember { mutableStateOf(false) }
    if (confirmTrashMany) {
        com.yaz.sms.feature.conversations.TrashDialog(
            count = 1,
            onDelete = {
                confirmTrashMany = false
                taken?.let {
                    trash.trash(mapOf(it.threadId to it.date))
                    MessageNotifier(context).cancel(it.threadId)
                    onBack()
                }
            },
            onDismiss = { confirmTrashMany = false }
        )
    }
    var choosingVanish by remember { mutableStateOf(false) }
    var encryptionOpen by remember { mutableStateOf(false) }
    // Asked from the Contacts app's "verified" mark: the keys at once.
    val keysFor by requests.keysFor.collectAsState()
    LaunchedEffect(keysFor) {
        val number = keysFor ?: return@LaunchedEffect
        if (com.yaz.sms.core.dial.T9.clean(number).takeLast(9) == com.yaz.sms.core.dial.T9.clean(to).takeLast(9)) {
            encryptionOpen = true
            requests.keysFor.value = null
        }
    }
    val settingsNow by store.settings.collectAsState()
    val transcriber: com.yaz.sms.core.voice.Transcriber = koinInject()
    val silencedUntil = thread?.let { t -> settingsNow.silenced[t]?.takeIf { it > System.currentTimeMillis() } }
    LaunchedEffect(thread) { onThread(thread) }
    var pollOpen by remember { mutableStateOf(false) }
    if (pollOpen) PollDialog(onSend = { question, options ->
        pollOpen = false
        queue(com.yaz.sms.core.sms.Polls.write(question, options), android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID, emptyList(), null)
    }) { pollOpen = false }
    var backgroundOpen by remember { mutableStateOf(false) }
    val theirColor by androidx.compose.runtime.produceState<Int?>(null, to) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.yaz.sms.core.dial.ContactLook.ofNumber(context, to)?.color }
    }
    if (backgroundOpen && thread != null && appLook != null) BackgroundSheet(
        current = settingsNow.backgrounds[thread],
        base = appLook,
        theirPhoto = if (group) null else entry?.photo,
        theirColor = if (group) null else theirColor,
        picture = pictureFile(context, thread!!),
        onPick = { code ->
            // A photo no longer used goes from the phone.
            if (code?.startsWith(PHOTO) != true) thread?.let { pictureFile(context, it).delete() }
            backgroundOpen = false
            val t = thread ?: return@BackgroundSheet
            store.update { s -> s.copy(backgrounds = if (code == null) s.backgrounds - t else s.backgrounds + (t to code)) }
        },
        onDismiss = { backgroundOpen = false }
    )
    // Searching reads further back than the screen does.
    LaunchedEffect(searching) { if (searching && window < 5000) window = 5000 }
    val matches = remember(rows, query) {
        val q = fold(query.trim())
        if (q.isEmpty()) emptyList() else rows.indices.filter { i -> (rows[i] as? Row.Bubble)?.message?.body?.let { fold(it).contains(q) } == true }.reversed()
    }
    LaunchedEffect(matches) { at = 0 }
    LaunchedEffect(at, matches) {
        val row = matches.getOrNull(at) ?: return@LaunchedEffect
        val before = scheduled.count { it.to.toSet() == people.toSet() } + waiting.size
        runCatching { listState.animateScrollToItem(before + rows.size - 1 - row) }
    }
    // Opened at a starred message: the conversation scrolls to it once, the way Zulip opens a
    // conversation anchored at the message tapped in its starred list
    // (https://github.com/zulip/zulip-flutter/blob/main/lib/widgets/message_list.dart,
    // tapOpensConversation / initAnchorMessageId). Further back than the page, it reads further.
    val showUid by requests.showMessage.collectAsState()
    var starredOpen by remember { mutableStateOf(false) }
    // The message a sister app asked for is lit for a moment once reached, as Signal pulses a message jumped to
    // (ConversationAdapter.pulseAtPosition marks it for one bind; here a wash of the accent that fades).
    var lit by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showUid, rows, thread, rowsOfList, loadedWindow) {
        val uid = showUid ?: return@LaunchedEffect
        // A starred message of this conversation, or the one a sister app asked for here (SHOW_MESSAGE, checked in MainActivity).
        val asked = requests.showIn.value == thread
        if (stars[uid] != thread && !asked) return@LaunchedEffect
        val row = rows.indexOfFirst { it.key == "m/$uid" }
        if (row < 0) {
            if (window < 5000) window = 5000
            // Read as far back as it goes and still not there: said, and the request cleared.
            else if (loadedWindow >= 5000 && rowsOfList === list) {
                say("Message not found")
                requests.showMessage.value = null
                if (asked) requests.showIn.value = null
            }
            return@LaunchedEffect
        }
        val before = scheduled.count { it.to.toSet() == people.toSet() } + waiting.size
        runCatching { listState.animateScrollToItem(before + rows.size - 1 - row) }
        requests.showMessage.value = null
        if (asked) {
            requests.showIn.value = null
            lit = uid
        }
    }
    LaunchedEffect(lit) {
        if (lit != null) {
            delay(1800)
            lit = null
        }
    }
    // A tap on a bubble's quote: the thread scrolls to the message it answers and lights it with the same wash
    // (lit). Element X's inReplyToClick goes to the replied event (TimelineItemEventRow.kt); Signal's quote tap
    // jumps and pulses it (ConversationFragment onQuoteClicked). An SMS quote has only its excerpt: the newest
    // earlier message that starts with it. Further back than the page, the thread is read further first.
    var quoteJump by remember { mutableStateOf<QuoteJump?>(null) }
    LaunchedEffect(quoteJump) {
        val jump = quoteJump ?: return@LaunchedEffect
        try {
            fun find(): Int {
                val all = rows.filterIsInstance<Row.Bubble>().map { it.message }
                val target = jump.uid?.let { u -> all.firstOrNull { it.uid == u } }
                    ?: all.firstOrNull { it.uid == jump.from }?.let { QuoteForm.originalOf(all, it, jump.excerpt) }
                return if (target == null) -1 else rows.indexOfFirst { it.key == "m/${target.uid}" }
            }
            var row = find()
            if (row < 0 && window < 5000 && list.size >= window) {
                val from = list.size
                window = 5000
                kotlinx.coroutines.withTimeoutOrNull(5000) {
                    androidx.compose.runtime.snapshotFlow { rowsOfList === list && list.size > from }.first { it }
                }
                row = find()
            }
            if (row < 0) {
                say("Original message not found")
                return@LaunchedEffect
            }
            val before = scheduled.count { it.to.toSet() == people.toSet() } + waiting.size
            runCatching { listState.animateScrollToItem(before + rows.size - 1 - row) }
            lit = rows[row].key.removePrefix("m/")
        } finally {
            if (quoteJump === jump) quoteJump = null
        }
    }
    // A request for another conversation (still pending while this one leaves) is not this screen's to clear.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (requests.showIn.value == null) requests.showMessage.value = null } }
    if (starredOpen) StarredPage(
        thread = thread,
        titleOf = { title },
        onOpen = { m ->
            starredOpen = false
            searching = false
            query = ""
            requests.showMessage.value = m.uid
        },
        onClose = { starredOpen = false }
    )
    if (silenceOpen && thread != null) SilenceDialog(silencedUntil, onPick = { until ->
        val t = thread ?: return@SilenceDialog
        store.update { s -> s.copy(silenced = if (until == null) s.silenced - t else s.silenced.filterValues { it > System.currentTimeMillis() } + (t to until)) }
        if (until != null) com.yaz.sms.core.sms.MessageNotifier(context).cancel(t)
    }) { silenceOpen = false }
    if (choosingVanish && encrypted) VanishDialog(vanish, onPick = { seconds -> scope.launch { if (chat.setTimer(people, seconds)) vanish = seconds else say("Could not change it") } }) { choosingVanish = false }
    if (encryptionOpen) EncryptionDialog(to) { encryptionOpen = false }
    // The group's picture as the chat has it, read when its page is open and after any change of the chat.
    val groupPicture by androidx.compose.runtime.produceState<String?>(null, personOpen, group, encrypted, chatChanges, groupsNow) {
        value = if (personOpen && group && encrypted) chat.groupPicture(people) else null
    }
    // Outside the conversation's flat panes: the list's look, clear cards (point 88).
    if (personOpen) androidx.compose.runtime.CompositionLocalProvider(
        com.yaz.sms.ui.glass.LocalGlass provides com.yaz.sms.ui.glass.rememberGlassLook(MaterialTheme.colorScheme, appLook != null, quiet = true)
    ) { PersonPage(
        name = if (group) title else entry?.name ?: Numbers.format(context, to),
        number = if (group) null else Numbers.format(context, to),
        address = to,
        photo = entry?.photo,
        contactId = entry?.contactId,
        group = group,
        encrypted = encrypted,
        messages = list,
        stranger = { m -> index.find(T9.clean(m.address)) == null },
        holdMedia = { m -> !prefs.showStrangerMedia && m.box == MessageBox.RECEIVED && index.find(T9.clean(m.address)) == null },
        calls = calls,
        threadId = thread,
        onBackground = if (thread != null && appLook != null) ({ backgroundOpen = true }) else null,
        onEncryption = { encryptionOpen = true },
        onStarred = if (thread != null) ({ showPerson(false); starredOpen = true }) else null,
        onName = { name ->
            thread?.let { t ->
                store.update { s -> s.copy(groupNames = if (name.isBlank()) s.groupNames - t else s.groupNames + (t to name.trim())) }
                if (encrypted && name.isNotBlank()) scope.launch { chat.nameGroup(people, name.trim()) }
            }
        },
        groupTools = if (group) GroupTools(
            members = members.map { p ->
                val e = index.find(T9.clean(p))
                GroupMember(p, e?.name ?: Numbers.format(context, p), e?.photo)
            },
            chat = encrypted,
            left = left,
            picture = groupPicture,
            mentionsOn = thread?.let { it !in mentionsOff } ?: true,
            onMentions = { on -> thread?.let { mentionSetting.set(it, on) } },
            onPicture = { jpeg -> scope.launch { if (chat.setGroupPicture(people, jpeg)) haptics.done() else { haptics.reject(); say("Could not change the picture") } } },
            onRemove = { who -> scope.launch { if (chat.removeMember(people, who.phone)) haptics.done() else { haptics.reject(); say("Could not remove them") } } },
            onLeave = { scope.launch { if (chat.leaveGroup(people)) haptics.done() else { haptics.reject(); say("Could not leave the group") } } }
        ) else null,
        onClose = { showPerson(false) }
    ) }
    LaunchedEffect(personOpen) { if (personOpen && window < 5000) window = 5000 }
    if (sharedOpen) {
        // Everything the conversation holds, not only what the screen shows.
        LaunchedEffect(Unit) { if (window < 5000) window = 5000 }
        SharedPage(if (group) title else entry?.name ?: Numbers.format(context, to), list, stranger = { m -> index.find(T9.clean(m.address)) == null },
            holdMedia = { m -> !prefs.showStrangerMedia && m.box == MessageBox.RECEIVED && index.find(T9.clean(m.address)) == null }) { sharedOpen = false }
    }
    // A tap on a message that failed: Signal's ConversationFragment.onMessageWithErrorClicked (a terminated group says so,
    // else the message is sent again; its Details tell why), with AOSP Messaging's retrySend check of the SMS role.
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ConversationFragment.kt#onMessageWithErrorClicked
    fun onMessageWithErrorClicked(messageRecord: Message) {
        if (left) {
            say("You left this group")
        } else if (!isReadyForAction(context)) {
            missingRole = true
        } else {
            scope.launch {
                val sent = withContext(Dispatchers.IO) {
                    if (!messageRecord.mms) SmsSender.retry(context, messageRecord.id, messageRecord.address, messageRecord.body, messageRecord.subId)
                    else MmsTransport.resend(context, messageRecord.id)
                }
                if (sent) MessageNotifier(context).cancelFailed(messageRecord.threadId) else say("Could not send, try again later")
            }
        }
    }
    // Back closes the + tiles, then the search, then leaves (point 64): the inputs of ConversationInputManager, in order.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ConversationInputManager.java#onBackPressed
    val mInputs = listOf(
        ConversationInput(attachTiles.showAttachmentSourcePicker) { attachTiles.showAttachmentSourcePicker = false },
        ConversationInput(searching) { searching = false; query = "" }
    )
    androidx.activity.compose.BackHandler(enabled = mInputs.any { it.mShowing }) { onBackPressed(mInputs) }
    // mListScrollListener with the touch slop, hideAllComposeInputs the keyboard and the + tiles (point 63).
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ConversationFragment.java#L231-L268
    val softwareKeyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val mScrollToDismissThreshold = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
    val mListScrollListener = remember(softwareKeyboard, mScrollToDismissThreshold) {
        ConversationScrollListener(mScrollToDismissThreshold) {
            softwareKeyboard?.hide()
            attachTiles.showAttachmentSourcePicker = false
        }
    }
    // The keyboard lifts the conversation with the field, the message being answered kept in sight.
    val keyboard = WindowInsets.ime.exclude(WindowInsets.navigationBars).asPaddingValues().calculateBottomPadding()
    FloatingFrame(
        bottom = composerHeight + 8.dp + keyboard,
        // The list is laid out from the bottom: a drag on the header scrolls it the way a drag on it does.
        scroll = listState,
        reverseLayout = true,
        // The bubbles pass whole under the round buttons to the top of the screen (the user, 2026-10-31), as iOS's Messages.
        softEdge = false,
        top = {
            // No back arrow (Suite U10, requests.md point 36): the system back leaves, as Frontr's post page keeps no top
            // capsule and its onBack only in the route's signature. The person's face at the centre of the screen (their
            // page a tap away), the calls at the end, on the page gutter: the kit's FloatingTop keeps both action slots,
            // the empty start one too, so the face stays centred.
            // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/post/PostDetailScreen.kt#PostDetailScreen
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FloatingTop(
                title = null,
                center = {
                // The face alone, no name: a round tap target the size of the other round actions, the person's page
                // behind it. The face is the list's (FaceAvatar: photo, look, a group's members in one circle, the
                // default person icon without a picture) with its lock mark (FaceMark). After AOSP Messaging's
                // ContactIconView, the contact's round icon that a tap opens onto the contact:
                // https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/ui/ContactIconView.java
                // and the list's FaceAvatar / FaceMark (feature/conversations/GroupFace.kt, ConversationsScreen.kt).
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(com.yaz.sms.ui.component.TopActionSize)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClickLabel = "About them"
                        ) {
                            haptics.tick()
                            showPerson(true)
                        }
                        .semantics { contentDescription = "$title, details" }
                ) {
                    val faceMembers = if (group) members.take(4).map { p ->
                        val e = index.find(T9.clean(p))
                        com.yaz.sms.feature.conversations.PinnedFace(e?.name ?: "", e?.photo, e?.look)
                    } else emptyList()
                    com.yaz.sms.feature.conversations.FaceAvatar(
                        if (group) title else entry?.name?.takeIf { it.isNotBlank() },
                        if (group) null else entry?.photo,
                        if (group) null else entry?.look,
                        faceMembers,
                        com.yaz.sms.ui.component.TopActionSize
                    )
                    if (encrypted) com.yaz.sms.feature.conversations.FaceMark(
                        AppIcons.Lock, "End-to-end encrypted",
                        Modifier.align(Alignment.BottomStart).offset(x = (-2).dp, y = 2.dp)
                    )
                }
                },
                trailing = {
                CallButtons(
                    calls,
                    onAddContact = if (!group && entry == null && to.count(Char::isDigit) >= 3) ({ NumberActions.addContact(context, to) }) else null,
                    onSearch = { searching = true },
                    silenced = silencedUntil != null,
                    onSilence = if (thread != null) ({ silenceOpen = true }) else null,
                    vanish = if (encrypted) vanish else null,
                    onVanish = { choosingVanish = true },
                    // Archive, Unarchive and Delete as the list does them (ConversationsScreen's onActionBarArchive and
                    // moveToTrash); archived or trashed, back to the list, as AOSP's closeConversation.
                    conversation = taken?.let { c ->
                        ConversationActions(
                            archived = com.yaz.sms.core.sms.Lists.isArchived(c, prefs.archived),
                            archiveConversation = {
                                store.update { s -> s.copy(archived = s.archived + (c.threadId to c.date)) }
                                MessageNotifier(context).cancel(c.threadId)
                                onBack()
                            },
                            unarchiveConversation = { store.update { s -> s.copy(archived = s.archived - c.threadId) } },
                            deleteConversation = { confirmTrashMany = true }
                        )
                    }
                )
                }
            )

            // On the theme's scheme (ui-rules 16, point 78), as every move of this screen.
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
            androidx.compose.animation.AnimatedVisibility(
                visible = searching,
                enter = androidx.compose.animation.fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    androidx.compose.animation.expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = androidx.compose.animation.fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    androidx.compose.animation.shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
            ) {
                SearchBar(query, { query = it }, matches.size, at, onOlder = { if (matches.isNotEmpty()) at = (at + 1) % matches.size }, onNewer = { if (matches.isNotEmpty()) at = (at - 1 + matches.size) % matches.size }, onClose = {
                    searching = false
                    query = ""
                })
            }
          }
        },
        overlay = {
          // The "+" of the reaction bar: with our Keyboard as the phone's keyboard, it opens on its emoji page and
          // the first emoji tapped is the reaction; else Android's own emoji picker (EmojiPickerDialog).
          emojiPick?.let { target ->
              val ourKeyboard = remember { KeyboardEmoji.isCurrent(context) }
              val chosen: (String) -> Unit = { emoji ->
                  emojiPick = null
                  haptics.done()
                  target(emoji)
              }
              if (ourKeyboard) KeyboardEmojiTarget(onPick = chosen, onClose = { emojiPick = null })
              else EmojiPickerDialog(onPick = chosen) { emojiPick = null }
          }
          // Short answers to the last message, from the phone's own engine, over the field.
          val newest = list.maxByOrNull { it.date }
          var usedFor by remember { mutableStateOf<String?>(null) }
          val service = to.any(Char::isLetter) || to.count(Char::isDigit) in 1..6
          val replies by androidx.compose.runtime.produceState(emptyList<String>(), newest?.uid) {
              value = if (newest == null || newest.box != MessageBox.RECEIVED || service) emptyList()
              else withContext(Dispatchers.Default) { com.yaz.sms.core.sms.Replies.suggest(context, list.sortedBy { it.date }) }
          }
          // Reading further up: the way back to the newest, and how many came in meanwhile.
          // It floats over the conversation, above the composer, as AOSP Messaging's notice
          // does: appearing or going, it never moves the messages.
          // Shown once the newest message is more than a screen away, and counting the incoming messages below the view
          // that were not seen, as Signal's scroll-to-bottom button (ConversationFragment.ScrollListener
          // isScrolledPastButtonThreshold shows it, ConversationScrollButtonState.unreadCount counts), see unseenBelow.
          val away by remember {
              derivedStateOf {
                  val info = listState.layoutInfo
                  val visible = info.visibleItemsInfo
                  if (visible.isEmpty()) false
                  else {
                      // The distance from the newest message (item 0, the list is in reverse): the items above the first
                      // visible one at the visible items' average height, plus how far into it the list is.
                      val average = visible.sumOf { it.size } / visible.size
                      val scrolled = listState.firstVisibleItemIndex.toLong() * average + listState.firstVisibleItemScrollOffset
                      scrolled > info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
                  }
              }
          }
          val newCount = if (away) unseenBelow else 0
          androidx.compose.animation.AnimatedVisibility(
              // Under the + tiles' place: it stands aside while they are out.
              visible = away && !attachTiles.isVisible,
              // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
              // Material's own start and end scale for a button shown and hidden.
              // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/FloatingActionButton.kt#ShowHideTargetScale
              enter = androidx.compose.animation.fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                  androidx.compose.animation.scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), initialScale = 0.2f),
              exit = androidx.compose.animation.fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                  androidx.compose.animation.scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 0.2f),
              modifier = Modifier
                  // Left-handed, on the thumb's side (FlorisBoard's OneHandedMode START).
                  .align(if (com.yaz.sms.ui.component.LocalLeftHanded.current) Alignment.BottomStart else Alignment.BottomEnd)
                  .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                  .padding(horizontal = LocalReadableInset.current)
                  .padding(start = 16.dp, end = 16.dp, bottom = composerHeight + 8.dp)
          ) {
              // Element X's jumpToBottom on a live timeline: scrollToBottom(force = false), see scrollToBottom below.
              LatestButton(newCount) { listState.scrollToBottom(scope, force = false) }
          }
          // The + tiles over the conversation, above the composer's column, as Element X's MessagesView draws its
          // SuggestionsPickerView in the timeline's Box aligned to the bottom (MessagesViewContent its attachments menu from
          // the composer's state) while the composer keeps its size; held up by the composer's height as LatestButton is.
          // Never in that column: composerTop and composerHeight (the list's bottom room) never count them, so the
          // conversation stays where it is when the + opens.
          // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/MessagesView.kt#MessagesViewContent
          // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/MessagesView.kt#L385-L398
          // not ported: MessagesViewContent (its Box is FloatingFrame's overlay here), focusOnPinnedEvent (SMS has no pinned messages banner)
          val motion = MaterialTheme.motionScheme
          androidx.compose.animation.AnimatedVisibility(
              visible = attachTiles.isVisible,
              // No enter of its own: each tile comes in after the one before (AttachArc.kt's AttachTiles,
              // StaggeredEntrance.kt); a fade on the parent would draw its layer offscreen and clip what the tiles draw
              // outside its bounds.
              // https://developer.android.com/develop/ui/compose/graphics/draw/modifiers
              enter = androidx.compose.animation.EnterTransition.None,
              // Going: the fade on the theme's effects spring, the height into the composer on its spatial spring.
              // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
              // not ported: expressive (the app's theme is MaterialExpressiveTheme: its scheme is read here)
              exit = androidx.compose.animation.fadeOut(motion.defaultEffectsSpec()) +
                  androidx.compose.animation.shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Bottom),
              modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                  .padding(horizontal = LocalReadableInset.current)
                  .padding(start = PageGutter, end = PageGutter, bottom = composerHeight)
          ) {
              AttachTiles(attachTiles.drops, attachTiles::eventSink)
          }
          Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                  .align(Alignment.BottomCenter)
                  .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                  .padding(horizontal = LocalReadableInset.current)
                  .onSizeChanged { composerHeight = with(density) { it.height.toDp() } }
                  .onGloballyPositioned { composerTop = it.boundsInWindow().top }
          ) {
            // The messages could not be read: the list stays, a tap reads them again.
            if (loadFailed) FloatingPane(shape = CircleShape, accent = true, onClick = {
                haptics.tick()
                loadTry++
            }) {
                // At Material's minimum interactive size (48 dp; the node lays out at least that and centres the row).
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.minimumInteractiveComponentSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Could not read messages", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(10.dp))
                    Text("Retry", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            ReplyChips(if (usedFor == newest?.uid) emptyList() else replies) { reply ->
                haptics.tick()
                usedFor = newest?.uid
                restore = reply
            }
            // The live location of the others, then ours while shared (a pill with Stop), over the field.
            liveSpots.take(3).forEach { LiveCard(it, group, liveNow) }
            if (sharingLive && liveEnd != null) LivePill(liveEnd) {
                scope.launch { if (locator.stopSharing(people)) haptics.done() else { haptics.reject(); say("Could not stop sharing") } }
            }
            // A group the user left can be read, not written to (Delta Chat's chat that can no longer send).
            // Material 3's shape scale: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Shapes.kt
            // It does nothing, so no zone: plain text, centred (the software rules' "a zone means a tap"). In the composer's
            // place: at least the composer's height (8 dp, the 56 dp field row, 8 dp), on the page gutter, centred both ways,
            // so the conversation above it ends where it ends over the composer.
            if (left) Text(
                "You left this group",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = PageGutter).wrapContentHeight()
            ) else Composer(
                initial = draft,
                mentionNames = remember(localNames) { localNames.keys.toList() },
                quote = quote,
                quoteFrom = quoteFrom,
                onClearQuote = { quote = null },
                modifier = Modifier,
                restore = restore,
                onRestored = { restore = null },
                lateDraft = lateDraft,
                onLateDraftTaken = { lateDraft = null },
                onSchedule = { text, sub -> scheduling = text to sub },
                editing = editing?.second,
                onCancelEdit = { editing = null },
                onEdit = { typed ->
                    val e = editing
                    editing = null
                    if (e != null && typed.isNotBlank() && typed != e.second) scope.launch { if (!chat.edit(e.first, typed)) { haptics.reject(); say("Could not edit it") } }
                },
                onSendEffect = { text, sub, effect, attachments -> if (people.isNotEmpty()) queue(text, sub, attachments, quote, effect) },
                onDraft = { typed ->
                    // Kept even as the screen goes: its own scope ends with it.
                    val with = people.filter { '@' !in it }.toSet()
                    Thread { com.yaz.sms.data.sms.Drafts.keep(context, with, typed) }.start()
                },
                incoming = sharedIn.takeIf { it.isNotEmpty() && sharedTo != null && sharedTo == address },
                onIncomingTaken = {
                    openRequests.sharedMedia.value = emptyList()
                    openRequests.sharedTo.value = null
                },
                effectsCarried = encrypted,
                // The SMS counter: only for a plain SMS, as Google Messages. A number alone, or a group marked "One SMS
                // each" (BroadcastStore, read by PendingSends.send), goes as SMS; the encrypted chat and a group MMS do not.
                plainSms = !encrypted && people.none { '@' in it } &&
                    (!group || (thread != null && thread in broadcastThreads)),
                tiles = attachTiles,
                subject = if (subjectOffered) subjectState else null,
                onPoll = if (encrypted) ({ pollOpen = true }) else null,
                onLive = if (encrypted) ({ seconds -> scope.launch { if (locator.share(people, seconds)) haptics.done() else { haptics.reject(); say("Could not share your location") } } }) else null,
                simPicked = thread?.let { settingsNow.simPicks[it] },
                lastSubId = rows.asReversed().firstNotNullOfOrNull { r -> (r as? Row.Bubble)?.message?.takeIf { it.subId >= 0 && !it.rich }?.subId },
                onSimPicked = { sub -> thread?.let { t -> store.update { it.copy(simPicks = it.simPicks + (t to sub)) } } },
                // Transcriber keeps each sound's words by its address: taken once, then forgotten (the draft is not a message).
                writeOut = if (settingsNow.voiceToText && transcriber.available) ({ uri ->
                    transcriber.transcribe(uri)
                    val words = transcriber.texts.value[uri.toString()]
                    withContext(Dispatchers.IO) { transcriber.forget(listOf(uri.toString())) }
                    words
                }) else null,
                onSend = { typed, sub, attachments ->
                    if (people.isEmpty()) return@Composer false
                    // Without the SMS role the text stays in the field and the dialog offers the role.
                    if (!isReadyForAction(context)) {
                        missingRole = true
                        return@Composer false
                    }
                    queue(typed, sub, attachments, quote)
                    true
                }
            )
          }
          // A screen effect over everything, letting touches through.
          playing?.let { (e, w, o) -> com.yaz.sms.ui.effects.ScreenEffect(com.yaz.sms.ui.effects.ScreenKind.valueOf(e.name), w, o) { playing = null } }
        }
    ) { padding ->
        val inset = LocalReadableInset.current
        // While the + tiles are out the whole conversation is blurred under a veil (AttachArc.kt), both in this slot:
        // the glass of the header, the composer and the tiles bends it and none of them is blurred.
        val behind = behindTilesProgress(attachTiles)
        Box(Modifier.fillMaxSize().blurBehindTiles { behind.value }) {
        // The conversation's own photo when one was chosen; else the person's light.
        if (picture != null) PictureGround(picture, com.yaz.sms.ui.glass.LocalGlass.current?.ground ?: MaterialTheme.colorScheme.background)
        else if (doodles) DoodleGround(doodleInk(com.yaz.sms.ui.glass.LocalGlass.current?.dark ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f), MaterialTheme.colorScheme.onSurface))
        // Their light: the colours of their photo (never the picture), else of their colour.
        else HeroGlow(if (group) null else entry?.photo, height = padding.calculateTopPadding() + 320.dp, color = if (group) null else entry?.look?.color?.let { androidx.compose.ui.graphics.Color(it) })
        // Near the oldest message shown, with more behind it: read the next page.
        // Only once the rows of the messages read are on screen: before, the
        // empty list looks like its top, and pages were read one after the
        // other until the whole conversation was (seconds on a long one).
        val nearTop by remember { derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 15 } }
        LaunchedEffect(nearTop, rowsOfList, list.size) {
            if (nearTop && rowsOfList === list && rows.isNotEmpty() && list.size >= window && listState.layoutInfo.totalItemsCount > 15) window += Messages.PAGE
        }
        // Hidden while the list moves to the divider, so no jump is seen: only a conversation that shows unread messages.
        val unreadPending = thread != null && !unreadSettled && list.any { it.box == MessageBox.RECEIVED && !it.read }
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(mListScrollListener)
                .padding(horizontal = inset)
                .onGloballyPositioned { listBottom = it.boundsInWindow().bottom }
                // Shown once the composer is measured: its first frame never lays the messages
                // out against a guessed gap, then moves them.
                .graphicsLayer { alpha = if (composerTop.isNaN() || listBottom.isNaN() || unreadPending) 0f else 1f },
            // The sides on the page gutter, the top's own (FloatingTop), so the bubbles' edges, the More button and Send
            // line up (Frontr's PageGutter).
            // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/Insets.kt#PageGutter
            contentPadding = PaddingValues(
                start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 8.dp,
                bottom = if (composerTop.isNaN() || listBottom.isNaN()) padding.calculateBottomPadding() + 16.dp
                else with(density) { (listBottom - composerTop).coerceAtLeast(0f).toDp() } + 16.dp
            ),
            // A short conversation sits by the composer, as a long one does.
            // No gap of its own: each message brings its margins by its place in its cluster (Signal's
            // MessageShape top and bottom padding, Cluster), the other rows their own.
            verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.Bottom)
        ) {
            // Messages scheduled for later, at the very bottom; a tap cancels one.
            items(scheduled.filter { it.to.toSet() == people.toSet() }, key = { "sched/${it.id}" }) { sc ->
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth().animateItem(MaterialTheme.motionScheme.defaultEffectsSpec(), MaterialTheme.motionScheme.defaultSpatialSpec(), MaterialTheme.motionScheme.defaultEffectsSpec()).padding(vertical = 3.dp)) {
                    FloatingPane(shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp), onClick = {
                        haptics.tick()
                        com.yaz.sms.core.sms.Timed.cancel(context, sc.id)
                        scheduled = com.yaz.sms.core.sms.Timed.scheduled(context)
                        restore = sc.text
                    }, modifier = Modifier.widthIn(max = 320.dp)) {
                        Text(sc.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, end = 6.dp)) {
                        Icon(AppIcons.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Scheduled " + com.yaz.sms.feature.conversations.aheadLabel(context, sc.at).replaceFirstChar { it.lowercase() } + ", tap to cancel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // Waiting messages sit at the bottom, their ring emptying; a tap takes one back.
            items(waiting.asReversed(), key = { "wait/${it.key}" }) { p ->
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
                PendingBubble(p, Modifier.animateItem(MaterialTheme.motionScheme.defaultEffectsSpec(), MaterialTheme.motionScheme.defaultSpatialSpec(), MaterialTheme.motionScheme.defaultEffectsSpec()).padding(vertical = Cluster.SINGLE.top)) {
                    haptics.tick()
                    // Already gone when its delay ended a moment ago: nothing to take back.
                    sends.cancel(p.key)?.let {
                        restore = it.text
                        subjectState.value = it.subject
                    }
                }
            }
            items(rows.asReversed(), key = { it.key }) { row ->
                when (row) {
                    is Row.Day -> Text(
                        row.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            // Telegram's updateMessagesVisiblePart (ChatActivity.java): a date cell whose bottom is above
                            // clipTop is alpha 0, under the header; the topmost one below it, once its top reaches clipTop,
                            // is alpha 0 too while the floating date stands in its place; else alpha 1. Read in the
                            // layer block, so a scroll frame redraws these few rows and recomposes nothing.
                            .graphicsLayer {
                                val info = listState.layoutInfo
                                val item = info.visibleItemsInfo.firstOrNull { it.key == row.key }
                                alpha = if (item == null) 1f else {
                                    val top = info.viewportEndOffset - item.offset - item.size
                                    when {
                                        top + item.size <= info.afterContentPadding -> 0f
                                        dayHeld && dayLine?.key == row.key && top <= info.afterContentPadding -> 0f
                                        else -> 1f
                                    }
                                }
                            }
                            .fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    // A message deleted, here or for everyone, fades away as the others close up.
                    is Row.Bubble -> {
                    // The wash, the fade in and the fade out are effects (colour, alpha): MotionScheme.expressive()'s
                    // defaultEffectsSpec, read from the theme.
                    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
                    val wash by animateFloatAsState(if (lit == row.message.uid) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "lit")
                    val rich = chat.refOf(row.message.mms, row.message.id).also { refs.size }
                    // Its place in its run of messages; one with reactions (a poll's votes aside) ends the run.
                    val cluster = (clusters[row.message.uid] ?: Cluster.SINGLE).endedBy(
                        row.smsReactions.isNotEmpty() || rich?.reactions.orEmpty().any { com.yaz.sms.core.sms.Polls.choiceOf(it) < 0 }
                    )
                    Box(
                        // No entrance for the rows a conversation opens with (fadeInSpec null until it has been
                        // read); a message added after that fades in (LazyItemScope.animateItem, the theme's effects spring).
                        Modifier.fillMaxWidth().animateItem(
                            fadeInSpec = if (read) MaterialTheme.motionScheme.defaultEffectsSpec<Float>() else null,
                            fadeOutSpec = MaterialTheme.motionScheme.defaultEffectsSpec()
                        )
                            .padding(top = cluster.top, bottom = cluster.bottom)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f * wash), ShapeDefaults.Large)
                    ) {
                      val mineRow = row.message.box != MessageBox.RECEIVED
                      Column(
                          Modifier.fillMaxWidth(),
                          horizontalAlignment = if (mineRow) Alignment.End else Alignment.Start
                      ) {
                      // Where reading stopped, above the oldest message that was unread when the conversation opened.
                      if (unreadMark != null && unreadMark.first == row.message.uid) UnreadDivider(unreadMark.second)
                      // What a reaction by text is about: the message's words, or "image" / "video" for a message of only
                      // that (the iPhone names it, quoting nothing). Said in Google's way or the iPhone's (Settings, and
                      // Automatic: the way of the last reaction received here); a group takes it as it takes any text.
                      // Quik's sendReaction (https://github.com/quik-sms/quik/pull/846) sends to the one address of a
                      // conversation; here the people of the group get it in a picture message, as a group's other texts.
                      // Without the quote an SMS reply carries («excerpt» and a line break): the reaction is about the words.
                      val reactWords = remember(row.message.body) { com.yaz.sms.core.sms.Effects.read(row.message.body).first.let { QuoteForm.split(it)?.rest ?: it } }
                      // The message this one answers: the «excerpt» line of an SMS or MMS, or the chat's quote field. Who wrote
                      // it and where it is come from the thread's own messages (an SMS names neither).
                      val smsQuote = remember(row.message.body, rich == null) {
                          if (rich == null) QuoteForm.split(com.yaz.sms.core.sms.Effects.read(row.message.body).first) else null
                      }
                      val chatMsgId = chat.chatIdOf(row.message.mms, row.message.id).also { refs.size }
                      val chatQuote by androidx.compose.runtime.produceState<com.yaz.sms.core.chat.ChatQuote?>(null, chatMsgId, chatReady) {
                          value = chatMsgId?.let { chat.quoteOf(it) }
                      }
                      val shownQuote = remember(smsQuote, chatQuote, bubbleMessages, index) {
                          val (excerpt, uid, author) = when {
                              smsQuote != null -> Triple(smsQuote.excerpt, null, null)
                              chatQuote != null -> chatQuote!!.let { Triple(it.text, it.uid, it.author) }
                              else -> return@remember null
                          }
                          val origin = uid?.let { u -> bubbleMessages.firstOrNull { it.uid == u } }
                              ?: QuoteForm.originalOf(bubbleMessages, row.message, excerpt)
                          val name = origin?.let { o ->
                              if (o.box != MessageBox.RECEIVED) "You" else index.find(T9.clean(o.address))?.name ?: Numbers.format(context, o.address)
                          }
                          QuoteShown(name ?: author, excerpt, origin?.uid)
                      }
                      val reactMedia = if (reactWords.isNotBlank()) null else row.message.parts.firstNotNullOfOrNull { p ->
                          when {
                              p.contentType.startsWith("image/", ignoreCase = true) -> "image"
                              p.contentType.startsWith("video/", ignoreCase = true) -> "video"
                              else -> null
                          }
                      }
                      Bubble(
                        row.message,
                        fresh = row.message.box == MessageBox.RECEIVED && row.message.uid in fresh,
                        rich = rich,
                        cluster = cluster,
                        smsReactions = row.smsReactions,
                        // A reaction by text to a message with words, a picture or a film: Google Messages shows Google's
                        // as such, an iPhone reads either as words.
                        onSmsReact = if (!row.message.rich && !left && people.none { '@' in it } && (reactWords.isNotBlank() || reactMedia != null)) ({ emoji ->
                            val removed = emoji in row.smsMine
                            val style = com.yaz.sms.core.sms.SmsReactions.styleFor(prefs.reactionFormat, list)
                            val text = com.yaz.sms.core.sms.SmsReactions.compose(style, emoji, reactWords, removed, reactMedia)
                            if (!isReadyForAction(context)) {
                                missingRole = true
                            } else scope.launch(Dispatchers.IO) {
                                if (group) MmsTransport.send(context, people, text, emptyList(), row.message.subId, thread)
                                else SmsSender.send(context, to, text, row.message.subId, thread)
                            }
                        }) else null,
                        smsMine = row.smsMine,
                        reactionBar = reactionBar,
                        onReactionUsed = { emoji -> reactionStore.used(emoji) },
                        onPickEmoji = { target -> emojiPick = target },
                        onReact = { emoji ->
                            scope.launch {
                                val sent = chat.refs.value.entries.firstOrNull { it.value.mms == row.message.mms && it.value.id == row.message.id }?.let { chat.react(it.key.toLong(), emoji) }
                                if (sent == false) { haptics.reject(); say("Could not react") }
                            }
                        },
                        onPollShown = { scope.launch { chat.recount(row.message.mms, row.message.id) } },
                        sender = if (group && row.message.box == MessageBox.RECEIVED) row.message.address.let { index.find(T9.clean(it))?.name ?: Numbers.format(context, it) } else null,
                        // A group's member: a colour of their own for the name, their face beside the run's last bubble.
                        senderKey = if (group && row.message.box == MessageBox.RECEIVED) T9.clean(row.message.address).ifEmpty { row.message.address.trim().lowercase() } else null,
                        face = if (group && row.message.box == MessageBox.RECEIVED) ({
                            val who = index.find(T9.clean(row.message.address))
                            com.yaz.sms.feature.conversations.FaceAvatar(who?.name?.takeIf { it.isNotBlank() }, who?.photo, who?.look, emptyList(), GroupFaceSize)
                        }) else null,
                        // A failed picture message goes again too (AOSP Messaging's ResendMessageAction).
                        onRetry = { onMessageWithErrorClicked(row.message) },
                        onDelete = {
                            // Asked and confirmed in the bubble (DeleteDialog); the provider's answer decides.
                            if (!isReadyForAction(context)) {
                                missingRole = true
                            } else {
                                scope.launch {
                                    if (withContext(Dispatchers.IO) { messages.deleteMessage(row.message) }) {
                                        // A message that is gone loses its star (zulip-flutter handleDeleteMessageEvent).
                                        starStore.remove(row.message.uid)
                                        chat.prune()
                                    } else say("Could not delete")
                                }
                            }
                        },
                        onQuote = { quoteFrom = if (row.message.box == MessageBox.RECEIVED) row.message.address.let { index.find(T9.clean(it))?.name ?: Numbers.format(context, it) } else null; quote = QuoteForm.quotable(row.message) },
                        onEdit = { id -> editing = id to row.message.body },
                        onDeleteForAll = { id -> scope.launch { if (!chat.deleteForAll(id)) { haptics.reject(); say("Could not delete for everyone") } } },
                        onPin = { id, on -> scope.launch { if (!chat.pin(id, on)) { haptics.reject(); say(if (on) "Could not pin it" else "Could not unpin it") } } },
                        chatId = chat.chatIdOf(row.message.mms, row.message.id).also { refs.size },
                        stranger = row.message.box == MessageBox.RECEIVED && index.find(T9.clean(row.message.address)) == null,
                        holdMedia = !prefs.showStrangerMedia && row.message.box == MessageBox.RECEIVED && index.find(T9.clean(row.message.address)) == null,
                        highlight = if (searching) query.trim().takeIf { it.isNotEmpty() } else null,
                        mentionWords = mentionWords,
                        starred = row.message.uid in stars,
                        onStar = {
                            haptics.tick()
                            starStore.toggle(row.message.uid, row.message.threadId)
                        },
                        sentEffect = sentEffects[com.yaz.sms.core.sms.Effects.plain(row.message.body)]?.takeIf { (_, at) -> row.message.box != MessageBox.RECEIVED && row.message.date >= at - 10_000 }?.first,
                        onReplay = { e, words -> playing = Triple(e, words, null) },
                        onSendAgain = if (!left && people.isNotEmpty()) ({ count -> sendAgain(row.message, reactWords, count) }) else null,
                        simName = if (rich == null && row.message.subId >= 0) simNames[row.message.subId]?.takeIf { it.isNotBlank() } else null,
                        quote = shownQuote,
                        onQuoteJump = { shownQuote?.let { haptics.tick(); quoteJump = QuoteJump(row.message.uid, it.excerpt, it.uid) } }
                    )
                      }
                    }
                    }
                }
            }
        }
        // The day floating under the header (and under the search bar) while the list moves.
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding() + 8.dp), contentAlignment = Alignment.TopCenter) {
            FloatingDay(
                label = { dayOnTop },
                visible = { dayShown && awayFromNewest },
                // Telegram's floatingDateViewOffset (updateMessagesVisiblePart, ChatActivity.java): the next heading
                // pushes the floating date up. Telegram's offset = minDateChild.getY() + its height - clipTop is
                // taken in (h, 2h) with h the floating date's height, its cells being as tall as it is; ours are
                // taller, so the heading's top stands for it: offset = top + h - clipTop, translation = offset - 2h,
                // zero once the heading's top is a full h below clipTop and when it has reached clipTop.
                modifier = Modifier.graphicsLayer {
                    val line = dayLine
                    val gap = if (line == null) 0 else line.top - listState.layoutInfo.afterContentPadding
                    val h = size.height
                    translationY = if (line != null && gap > 0 && gap < h) (gap - h).toFloat() else 0f
                }
            )
        }
        }
        AttachVeil(attachTiles, behind)
    }
}

/**
 * Whether the thread may write to the provider: this app holds the SMS role (AOSP Messaging's isReadyForAction,
 * UiUtils.isReadyForAction: the default SMS app), https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ConversationFragment.java#isReadyForAction
 * not ported: isReadyForDeleteAction (the same check here), warnOfMissingActionConditions (the dialog in ThreadContent).
 */
private fun isReadyForAction(context: android.content.Context): Boolean =
    context.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_SMS) == true

/**
 * Element X's TimelinePresenter.sendReadReceiptIfNeeded: at the bottom of the conversation everything is marked read;
 * higher up, only up to the newest message the user saw, once per message. [timelineItems] are the rows, newest
 * first; [markAsRead] gets that message, or null at the bottom.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelinePresenter.kt#sendReadReceiptIfNeeded
 */
private fun sendReadReceiptIfNeeded(
    firstVisibleIndex: Int,
    timelineItems: List<Row>,
    lastReadReceiptId: MutableState<String?>,
    seen: Set<String>,
    markAsRead: (Message?) -> Unit
) {
    // If we are at the bottom of the conversation, we mark it as read.
    if (firstVisibleIndex <= 0) {
        markAsRead(null)
    } else {
        // Get the last valid message seen by the user, as the first index might refer to a day heading
        val eventId = getLastEventIdBeforeOrAt(firstVisibleIndex, timelineItems, seen)
        if (eventId != null && eventId.uid != lastReadReceiptId.value) {
            lastReadReceiptId.value = eventId.uid
            markAsRead(eventId)
        }
    }
}

/** TimelinePresenter.getLastEventIdBeforeOrAt: from [index] on (older), the first message that was seen. */
private fun getLastEventIdBeforeOrAt(index: Int, items: List<Row>, seen: Set<String>): Message? {
    for (i in index until items.count()) {
        val item = items[i]
        if (item is Row.Bubble && item.message.uid in seen) {
            return item.message
        }
    }
    return null
}

/**
 * Element X's TimelineScrollHelper.scrollToBottom, on the thread's list (reverse layout: item 0 is the newest, at the
 * bottom). Far from the bottom, more than 10 rows, the list jumps there at once; nearer, it slides there by scroll deltas
 * only ([animateScrollToBottom]), so the rows' animateItem never moves them a second time once it is done.
 * [onScrollFinishAt] is Element X's read receipt at the bottom; SMS passes nothing: it marks read from the rows seen
 * (the effect on `seen` calling sendReadReceiptIfNeeded), never from the scroll's end. [areTimelineAnimationsEnabled]
 * is always true here, the rows always use animateItem.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#scrollToBottom
 *
 * @param force If true, ensure we settle at the bottom even if the user is already seeing the most recent item.
 */
internal fun LazyListState.scrollToBottom(
    coroutineScope: CoroutineScope,
    force: Boolean,
    areTimelineAnimationsEnabled: Boolean = true,
    onScrollFinishAt: (Int) -> Unit = {}
) {
    coroutineScope.launch {
        val firstVisibleIndex = firstVisibleItemIndex
        val isAtBottom = firstVisibleIndex == 0 && firstVisibleItemScrollOffset == 0
        when {
            firstVisibleIndex > 10 -> {
                scrollToItem(0)
                // This scroll starts and ends in the same frame, so `isScrollInProgress` never changes for the composition: report it directly
                onScrollFinishAt(0)
            }
            areTimelineAnimationsEnabled && !isAtBottom -> {
                // The items may be animating, see [animateScrollToBottom]
                animateScrollToBottom()
                onScrollFinishAt(0)
            }
            firstVisibleIndex != 0 -> animateScrollToItem(0)
            force && !isAtBottom -> {
                scrollToItem(0)
                onScrollFinishAt(0)
            }
            force -> onScrollFinishAt(0)
        }
    }
}

/**
 * Scrolls smoothly to the bottom of the timeline (Element X's TimelineView).
 *
 * Unlike [LazyListState.animateScrollToItem], it only dispatches scroll deltas. `animateScrollToItem` stops the item placement animations while it
 * scrolls, and doesn't update their positions: once it's done, the items which are still displayed animate from their position before the scroll.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#animateScrollToBottom
 */
internal suspend fun LazyListState.animateScrollToBottom() {
    // The distance is estimated while the first item isn't displayed, so a few scrolls may be needed
    repeat(MAX_SCROLLS_TO_BOTTOM) {
        if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0) return
        scroll {
            val distance = LazyLayoutScrollScope(this@animateScrollToBottom, this).calculateDistanceTo(targetIndex = 0)
            var scrolled = 0f
            try {
                animate(0f, distance.toFloat(), animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { value, _ ->
                    val delta = value - scrolled
                    val consumed = scrollBy(delta)
                    scrolled += consumed
                    if (abs(consumed - delta) > 0.5f) {
                        // The bottom was reached before the estimated distance
                        throw BottomReachedException()
                    }
                }
            } catch (_: BottomReachedException) {
                // Nothing more to scroll
            }
        }
    }
}

// https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#MAX_SCROLLS_TO_BOTTOM
private const val MAX_SCROLLS_TO_BOTTOM = 3

// https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#BottomReachedException
private class BottomReachedException : Exception()

/**
 * When new items are inserted at the bottom of the timeline while its newest item is displayed, even partially, keep the scroll position by index
 * (Element X's TimelineView).
 *
 * By default, the scroll position is kept by the key of the first visible item, which is the bottom one: if it's the newest item, because the timeline
 * is scrolled even a bit, the new items are then placed below it, out of the screen. Keeping the position by index places them at the bottom instead,
 * and they slide in like when the timeline is scrolled to the bottom. See [LazyListState.requestScrollToItem].
 * [timelineItems] are the list's keys from the bottom (scheduled, waiting, rows); a scheduled message and a day heading
 * are SMS's virtual items, below or between the messages as Element X's typing notification and day separators.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#keepScrollPositionIfNewestItemIsDisplayed
 */
internal fun LazyListState.keepScrollPositionIfNewestItemIsDisplayed(timelineItems: List<String>, insertion: Set<String>) {
    if (isScrollInProgress) return
    // The index of the previously newest event, before the items were inserted below it
    val previousNewestEventIndex = timelineItems.indexOfFirst { !it.isVirtual() && it !in insertion } - insertion.size
    if (firstVisibleItemIndex <= previousNewestEventIndex) {
        // The position doesn't change, so the item animations are kept
        requestScrollToItem(firstVisibleItemIndex, firstVisibleItemScrollOffset)
    }
}

/** Element X's `it is TimelineItem.Virtual`, in the thread's keys: a day heading or a scheduled message. */
private fun String.isVirtual(): Boolean = startsWith("day/") || startsWith("sched/")

/**
 * The newest messages kept in sight, as Element X's TimelineView does it: the rows inserted below the newest one
 * ([rememberTimelineItemsInsertion]) keep the list's position by index while the newest row is shown, before they are
 * measured (its DisposableEffect), then, the scroll finished and near the bottom, [scrollToBottom] with force brings
 * them whole into sight (TimelineScrollHelper's LaunchedEffect on canAutoScroll and newEventState).
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#L227-L240
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#L498-L503
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/TimelineView.kt#L590-L600
 * canAutoScroll is SMS's own "reading there": the two rows at the bottom (Element X's firstVisibleItemIndex < 3) plus the
 * messages just queued, so several added at once (Send again ×N) count in it ([waitingCount] growing by `added`).
 * not ported: newEventState's FromMe and FromOther (SMS scrolls for its own messages only near the bottom too: a Send
 * again from far up never jumps), isLive (SMS always shows the newest end)
 */
@Composable
internal fun NewestInSight(listState: LazyListState, timelineItems: List<String>, newestKey: String?, waitingCount: Int) {
    val coroutineScope = rememberCoroutineScope()
    val timelineItemsInsertion = rememberTimelineItemsInsertion(timelineItems)
    if (timelineItemsInsertion.isNotEmpty()) {
        // Runs once per insertion, before the new items are measured
        DisposableEffect(timelineItemsInsertion) {
            listState.keepScrollPositionIfNewestItemIsDisplayed(timelineItems, timelineItemsInsertion)
            onDispose {}
        }
    }
    var waitingBefore by remember { mutableIntStateOf(0) }
    LaunchedEffect(newestKey, waitingCount) {
        val added = (waitingCount - waitingBefore).coerceAtLeast(0)
        waitingBefore = waitingCount
        val isScrollFinished = !listState.isScrollInProgress
        val canAutoScroll = listState.firstVisibleItemIndex <= 2 + added
        val shouldScrollToBottom = isScrollFinished && canAutoScroll
        if (shouldScrollToBottom) {
            listState.scrollToBottom(coroutineScope, force = true)
        }
    }
}

/**
 * Element X's rememberTimelineItemsInsertion: the keys the last update of [timelineItems] inserted at the bottom of the
 * list, below the previously newest message; empty for the first rows, older pages, or another conversation.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/AnimateTimelineItem.kt#rememberTimelineItemsInsertion
 * not ported: TimelineItemsInsertions, TimelineItemsInsertion, awaitInsertionFrameOver, onInsertionApplied (Element X's own
 * slide of the inserted items: SMS's rows slide with animateItem, so the insertion is only its keys)
 */
@Composable
internal fun rememberTimelineItemsInsertion(timelineItems: List<String>): Set<String> =
    rememberItemsInsertion(timelineItems, ::keysInsertedAtBottom)

/**
 * Returns the keys of the items the last update of [items] inserted, as computed by [insertedKeys] from the previous and
 * the current items (Element X's rememberItemsInsertion, its insertion being the keys alone).
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/AnimateTimelineItem.kt#rememberItemsInsertion
 */
@Composable
private fun <T : Any> rememberItemsInsertion(
    items: T,
    insertedKeys: (previous: T?, current: T) -> Set<String>,
): Set<String> {
    // The items of the last applied composition: the composition can be discarded, so it's only updated once applied
    val previousItems = remember { ItemsHolder<T>() }
    val insertion = remember(items) {
        insertedKeys(previousItems.items, items)
    }
    SideEffect {
        previousItems.items = items
    }
    return insertion
}

// https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/AnimateTimelineItem.kt#ItemsHolder
private class ItemsHolder<T : Any> {
    var items: T? = null
}

/**
 * Returns the keys of the items inserted below the newest event of [previous], i.e. the new messages, which slide in from the bottom
 * (Element X's keysInsertedAtBottom, on the thread's keys from the bottom).
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/AnimateTimelineItem.kt#keysInsertedAtBottom
 * not ported: isForwardLoadingIndicator (SMS reads a thread from its newest end only: no forward pagination)
 */
internal fun keysInsertedAtBottom(previous: List<String>?, current: List<String>): Set<String> {
    if (previous == null) return emptySet()
    val previousNewestEventIndex = previous.indexOfFirst { !it.isVirtual() }
    if (previousNewestEventIndex == -1) return emptySet()
    val previousNewestEventKey = previous[previousNewestEventIndex]
    val newestEventIndex = current.indexOfFirst { it == previousNewestEventKey }
    if (newestEventIndex <= 0) return emptySet()
    // Items which were already below the newest event, i.e. the typing notification, are not new
    val previousKeysBelow = previous.subList(0, previousNewestEventIndex).toHashSet()
    return current.subList(0, newestEventIndex)
        .filterNotTo(HashSet()) { it in previousKeysBelow }
}

/**
 * "N unread messages" above the oldest message that was unread when the conversation opened: a line, the
 * words, a line. Signal Android draws it as an item decoration over the first unread message
 * (https://github.com/signalapp/Signal-Android app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ConversationItemDecorations.kt,
 * UnreadViewHolder / isFirstUnread / setUnreadState); here it sits at the top of that message's own row.
 */
@Composable
private fun UnreadDivider(count: Int) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp)
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(accent.copy(alpha = 0.4f)))
        Text(
            if (count == 1) "1 unread message" else "$count unread messages",
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Box(Modifier.weight(1f).height(1.dp).background(accent.copy(alpha = 0.4f)))
    }
}

/**
 * The day of the messages on screen, floating under the header while the list moves. Signal Android's
 * ScrollDateHeaderHelper and ScrollListener in
 * https://github.com/signalapp/Signal-Android app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ConversationFragment.kt
 * (the text bound to the topmost visible message at each scroll, shown while the scroll state is not idle, hidden
 * a moment after it is idle again: SCROLL_HEADER_CLOSE_DELAY, here 1.5 s; the same text as the in-flow date headers
 * of ConversationItemDecorations). The in-flow days of this app are plain text, so this is plain text with a soft
 * shadow, no zone; it takes no touch.
 */
@Composable
private fun FloatingDay(label: () -> String, visible: () -> Boolean, modifier: Modifier = Modifier) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible() && label().isNotEmpty(),
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
        enter = androidx.compose.animation.fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
            androidx.compose.animation.slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { -it / 2 },
        exit = androidx.compose.animation.fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()) +
            androidx.compose.animation.slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { -it / 2 },
        modifier = modifier
    ) {
        // Plain text, no zone (it does nothing): a halo in the page's own colour keeps it readable over the
        // bubbles, light or dark (TextStyle shadow drawn twice, haloShadow in MessageMenu.kt;
        // https://developer.android.com/develop/ui/compose/text/style-text#add-shadow)
        val halo = MaterialTheme.typography.labelMedium.copy(shadow = haloShadow())
        HaloStack(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) { m ->
            Text(label(), m, style = halo, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The topmost day heading below the floating day's line: its key and its top in the list's coordinates. Telegram's
 * minDateChild and its getY() (https://github.com/DrKLO/Telegram/blob/master/TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java,
 * updateMessagesVisiblePart).
 */
private data class DayLine(val key: Any, val top: Int)

/**
 * A tap on a quote: the message that quoted ([from]), the words quoted, and the message found for them when known.
 * The request of Signal's ConversationFragment.onQuoteClicked (https://github.com/signalapp/Signal-Android,
 * app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ConversationFragment.kt) and Element X's inReplyToClick
 * (features/messages/impl/.../timeline/components/TimelineItemEventRow.kt): go to the replied message.
 */
private data class QuoteJump(val from: String, val excerpt: String, val uid: String?)

/** A line of the conversation: a day's heading or a message. */
private sealed class Row(val key: String) {
    class Day(val label: String, day: String) : Row("day/$day")
    // An SMS and a picture message may hold the same number: the kind is part of the key.
    class Bubble(val message: Message, val smsReactions: List<String> = emptyList(), val smsMine: List<String> = emptyList()) : Row("m/${message.uid}")
}

/** A group member's face beside their bubbles, the room it keeps (face and gap): the header's round face, smaller. */
private val GroupFaceSize = 28.dp
private val GroupFaceSlot = GroupFaceSize + 8.dp

/** The conversations opened lately, as they were shown: reopened, one shows at once. */
private val opened = android.util.LruCache<Long, Pair<List<Message>, List<Row>>>(12)

/**
 * The newest conversations made ready while the list shows, as AOSP
 * Messaging has them in its own database before one is opened: their
 * newest messages read and laid out, so a tap shows them at once.
 */
internal object ThreadsAhead {
    suspend fun warm(messages: com.yaz.sms.data.sms.Messages, threads: List<Long>) {
        for (t in threads) {
            if (opened.get(t) != null) continue
            val list = messages.thread(t, FIRST)
            if (list.isEmpty()) continue
            val rows = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { rowsOf(list) }
            opened.put(t, list to rows)
        }
    }

    /** A conversation that changed is read again when opened. */
    fun forget(thread: Long) { opened.remove(thread) }
}

/** How many messages a conversation opened for the first time shows before its first page. */
private const val FIRST = 40

private fun rowsOf(all: List<Message>): List<Row> {
    // Reactions that came as SMS sit under their message, not as messages of their own.
    val folded = com.yaz.sms.core.sms.SmsReactions.fold(all)
    val list = folded.messages
    val out = ArrayList<Row>()
    var day: java.time.LocalDate? = null
    list.forEach { m ->
        val d = Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault()).toLocalDate()
        if (d != day) {
            day = d
            out += Row.Day(dayLabel(d), d.toString())
        }
        // Each message carries its own time in its bubble (MessageBody's footer).
        out += Row.Bubble(m, folded.reactions[m.uid].orEmpty(), folded.mine[m.uid].orEmpty())
    }
    return out
}

/**
 * Each message's place in its run of messages of one sender, by its neighbours (Signal's V2ConversationItemShape,
 * see [Clusters.of]); the neighbours are the messages before and after it, whatever lies between them in the list.
 */
private fun clustersOf(rows: List<Row>, group: Boolean): Map<String, Cluster> {
    val messages = rows.filterIsInstance<Row.Bubble>().map { it.message }
    val zone = ZoneId.systemDefault()
    val out = HashMap<String, Cluster>(messages.size * 2)
    messages.forEachIndexed { i, m ->
        out[m.uid] = Clusters.of(m, messages.getOrNull(i - 1), messages.getOrNull(i + 1), group, zone)
    }
    return out
}

/** A message's time of day in the phone's own format (DateFormat.getTimeFormat, developer.android.com). */
internal fun clockOf(context: android.content.Context, millis: Long): String =
    android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(millis))

/**
 * The ways to call this person: the phone call (Dialer), and with the
 * encrypted chat an encrypted call, or held, an encrypted video call.
 */
@Composable
private fun rememberCallChoices(phone: String, encrypted: Boolean, canCall: Boolean): CallChoices {
    val context = LocalContext.current
    // Dialer shows the encrypted calls: only offered when it is the phone app.
    val line = encrypted && remember { com.yaz.sms.core.call.CallLine.dialerShowsCalls(context) }
    fun encryptedCall(video: Boolean) {
        if (!com.yaz.sms.core.call.CallBook.place(context, phone, video)) {
            android.widget.Toast.makeText(context, "The call cannot be made now.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    var wantVideo by remember { mutableStateOf(false) }
    val askMedia = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[android.Manifest.permission.RECORD_AUDIO] != false) encryptedCall(wantVideo)
    }
    fun call(video: Boolean) {
        wantVideo = video
        val needed = listOfNotNull(android.Manifest.permission.RECORD_AUDIO, if (video) android.Manifest.permission.CAMERA else null)
            .filter { androidx.core.content.ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) encryptedCall(video) else askMedia.launch(needed.toTypedArray())
    }
    if (!canCall) return CallChoices(null, null, null)
    return CallChoices(
        phone = { NumberActions.dial(context, phone) },
        encrypted = if (line) ({ call(video = false) }) else null,
        video = if (line) ({ call(video = true) }) else null
    )
}

/**
 * A message as a pane of glass: received on the left, the user's own on
 * the right in the accent. A code carries a button to copy it; links are
 * opened cleaned of their trackers. Held: copy, delete, try again.
 */
@OptIn(ExperimentalFoundationApi::class)
/**
 * A message in glass, as iOS's bubbles, following its tail, with no border effect (Suite U19): the glass lives
 * inside the bubble's shape; one's own is coloured glass of the accent (a GlassLook with its tint), never a flat
 * wash over it. Internal so that the screenshot tests draw the thread's own bubble.
 */
@Composable
internal fun BubbleGlass(shape: androidx.compose.ui.graphics.Shape, mine: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    // Its two colours are ownBubbleTint and ownBubbleInk below, which ColourPairsTest reads (point 59).
    val look = com.yaz.sms.ui.glass.LocalGlass.current
    val scheme = MaterialTheme.colorScheme
    if (look == null) {
        // Glass off: the accent zone's own fill (ZoneSurface's primaryContainer) is what the faded words are measured on.
        ZoneSurface(shape = shape, accent = mine, modifier = modifier) {
            androidx.compose.runtime.CompositionLocalProvider(LocalBubbleGround provides if (mine) scheme.primaryContainer else null, content = content)
        }
        return
    }
    val glass = if (!mine) look else remember(look, scheme) {
        com.yaz.sms.ui.glass.GlassLook(
            dark = look.dark,
            ground = look.ground,
            halos = look.halos,
            zoneTint = ownBubbleTint(look.dark, scheme),
            floatTint = look.floatTint,
            accentTint = look.accentTint,
            quiet = look.quiet,
            liquidZones = look.liquidZones
        )
    }
    val ink = if (!mine) scheme.onSurface else ownBubbleInk(look, scheme)
    // What the faded words and the read tick of one's own bubble are measured against (fadedInk, signOn).
    val ground = if (!mine) null else com.yaz.sms.ui.component.washedGround(look.ground, look.halos.first().color, ownBubbleTint(look.dark, scheme))
    androidx.compose.material3.Surface(
        modifier = modifier.glassZone(shape, glass, lens = 1f),
        shape = shape,
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = ink,
        content = { androidx.compose.runtime.CompositionLocalProvider(LocalBubbleGround provides ground, content = content) }
    )
}

/** The opaque ground under one's own bubble of glass, null anywhere else. */
internal val LocalBubbleGround = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.ui.graphics.Color?> { null }

/**
 * [ink] at [alpha] without a [background]; on one's own bubble (a [background]) the ink itself while it reaches a label's
 * 4.5:1, else white or black (point 59).
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/ui/component/ZoneSurface.kt#readableOver
 * not ported: readableOver (in app/src/main/java/com/yaz/sms/ui/component/ZoneSurface.kt#readableOver)
 */
internal fun fadedInk(ink: androidx.compose.ui.graphics.Color, alpha: Float, background: androidx.compose.ui.graphics.Color?): androidx.compose.ui.graphics.Color {
    val foreground = ink.copy(alpha = alpha)
    if (background == null) return foreground
    // On one's own bubble nothing is faded: what lies under its glass moves with the light, so the ratio measured on the
    // wash alone would not hold (the pictures gave 3.6 where the measure passed).
    val third = com.yaz.sms.ui.component.readableOn(background, androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color.Black)
    return com.yaz.sms.ui.component.readableOver(background, ink, third, com.yaz.sms.ui.component.LABEL_CONTRAST)
}

/** A sign's own colour while it reaches 3:1 on [background], else the bubble's ink (point 59): readableOver, keep at the sign's bar. */
internal fun signOn(sign: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color, background: androidx.compose.ui.graphics.Color?): androidx.compose.ui.graphics.Color =
    if (background == null) sign
    else com.yaz.sms.ui.component.readableOver(background, sign, ink, com.yaz.sms.ui.component.SIGN_CONTRAST, keep = com.yaz.sms.ui.component.SIGN_CONTRAST)

/**
 * ConversationFragment's mListScrollListener: dragged into the past beyond the touch slop, once per drag, the keyboard
 * and the + tiles go (point 63). A nested scroll from the user is SCROLL_STATE_DRAGGING, the release (onPreFling) is
 * SCROLL_STATE_IDLE; RecyclerView's dy is the pointer's move reversed.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ConversationFragment.java#L231-L268
 * not ported: mWasScrolledToBottom, mConversationComposeDivider, isScrolledToBottom (platform: no compose divider here)
 * not ported: getItemAnimator, endAnimations (platform: Compose animates rows)
 */
internal class ConversationScrollListener(
    private val mScrollToDismissThreshold: Float,
    private val hideAllComposeInputs: () -> Unit
) : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    // Keeps track of cumulative scroll delta during a scroll event, which we may use to hide the media picker & co.
    private var mCumulativeScrollDelta = 0f
    private var mScrollToDismissHandled = false
    private var mScrollState = SCROLL_STATE_IDLE

    fun onScrollStateChanged(newState: Int) {
        if (newState == SCROLL_STATE_IDLE) {
            // Reset scroll states.
            mCumulativeScrollDelta = 0f
            mScrollToDismissHandled = false
        }
        mScrollState = newState
    }

    fun onScrolled(dx: Float, dy: Float) {
        if (mScrollState == SCROLL_STATE_DRAGGING && !mScrollToDismissHandled) {
            mCumulativeScrollDelta += dy
            // Dismiss the keyboard only when the user scroll up (into the past).
            if (mCumulativeScrollDelta < -mScrollToDismissThreshold) {
                hideAllComposeInputs()
                mScrollToDismissHandled = true
            }
        }
    }

    override fun onPostScroll(
        consumed: androidx.compose.ui.geometry.Offset,
        available: androidx.compose.ui.geometry.Offset,
        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
    ): androidx.compose.ui.geometry.Offset {
        if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
            if (mScrollState != SCROLL_STATE_DRAGGING) onScrollStateChanged(SCROLL_STATE_DRAGGING)
            onScrolled(-consumed.x, -consumed.y)
        }
        return androidx.compose.ui.geometry.Offset.Zero
    }

    override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
        onScrollStateChanged(SCROLL_STATE_IDLE)
        return androidx.compose.ui.unit.Velocity.Zero
    }
}

private const val SCROLL_STATE_IDLE = 0
private const val SCROLL_STATE_DRAGGING = 1

/**
 * ComposeMessageView's onBackPressed, the input manager's: the inputs in their order, the first showing takes Back,
 * else the conversation is left (point 64). Here the + tiles, then the search; the keyboard takes its own Back first.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ComposeMessageView.java#onBackPressed
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ConversationInputManager.java#onBackPressed
 */
internal class ConversationInput(val mShowing: Boolean, val hide: () -> Unit) {
    fun onBackPressed(): Boolean {
        if (mShowing) {
            hide()
            return true
        }
        return false
    }
}

internal fun onBackPressed(mInputs: List<ConversationInput>): Boolean {
    for (i in 0 until mInputs.size) {
        if (mInputs[i].onBackPressed()) {
            return true
        }
    }
    return false
}

/** The wash of one's own bubble, the accent: what [ownBubbleInk] is measured against. */
internal fun ownBubbleTint(dark: Boolean, scheme: androidx.compose.material3.ColorScheme): androidx.compose.ui.graphics.Color =
    if (dark) scheme.primary.copy(alpha = 0.36f) else scheme.primaryContainer.copy(alpha = 0.55f)

/**
 * The words on one's own bubble, by their ratio against its wash over the ground (point 59): the site's own colour while
 * it reaches a label's 4.5:1, else the other of the pair, else the scheme's surface.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/ui/component/ZoneSurface.kt#readableOver
 * not ported: readableOver (in app/src/main/java/com/yaz/sms/ui/component/ZoneSurface.kt#readableOver)
 */
internal fun ownBubbleInk(look: com.yaz.sms.ui.glass.GlassLook, scheme: androidx.compose.material3.ColorScheme): androidx.compose.ui.graphics.Color {
    // The glass's light at its strongest under the wash (washedGround's two layers): the hardest for the words.
    val background = com.yaz.sms.ui.component.washedGround(look.ground, look.halos.first().color, ownBubbleTint(look.dark, scheme))
    val foreground = if (look.dark) scheme.onSurface else scheme.onPrimaryContainer
    val other = if (look.dark) scheme.onPrimaryContainer else scheme.onSurface
    val composited = com.yaz.sms.ui.component.readableOver(background, foreground, other, com.yaz.sms.ui.component.LABEL_CONTRAST, third = scheme.surface)
    // A grey wash no role of the pair reaches (monochrome, CMF): white or black, the better of the two, always does.
    return fadedInk(composited, 1f, background)
}

@Composable
private fun Bubble(
    m: Message,
    fresh: Boolean,
    rich: RichRef?,
    onReact: (String?) -> Unit,
    sender: String?,
    smsReactions: List<String> = emptyList(),
    smsMine: List<String> = emptyList(),
    onSmsReact: ((String) -> Unit)? = null,
    /** The six reactions of the long press bar: the user's most used, then the defaults. */
    reactionBar: List<String> = com.yaz.sms.data.settings.ReactionHistory.DEFAULTS,
    /** A reaction the user just sent, to be counted. */
    onReactionUsed: (String) -> Unit = {},
    /** The "+" of the bar: hands the screen what to do with the emoji it picks. */
    onPickEmoji: (((String) -> Unit)) -> Unit = {},
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onQuote: () -> Unit,
    onEdit: (Int) -> Unit,
    onDeleteForAll: (Int) -> Unit,
    onPin: (Int, Boolean) -> Unit,
    chatId: Int?,
    /** Its place in its run of messages of one sender: the corners of its bubble (Signal's V2ConversationItemShape). */
    cluster: Cluster = Cluster.SINGLE,
    stranger: Boolean = false,
    /** Its media wait for a tap: from a stranger, when Settings asks so. */
    holdMedia: Boolean = stranger,
    highlight: String? = null,
    /** The names of a group's members and the user: "@Name" with one of them stands out in the words. */
    mentionWords: List<String> = emptyList(),
    starred: Boolean = false,
    onStar: () -> Unit = {},
    sentEffect: com.yaz.sms.core.sms.Effects.Effect? = null,
    onReplay: (com.yaz.sms.core.sms.Effects.Effect, String) -> Unit = { _, _ -> },
    onPollShown: () -> Unit = {},
    /** "Send again" with a count: null where the conversation cannot send (a group the user left). */
    onSendAgain: ((Int) -> Unit)? = null,
    /** The message this one answers, found by the caller (an SMS «excerpt» line or the chat's quote), and the way to it. */
    quote: QuoteShown? = null,
    onQuoteJump: () -> Unit = {},
    /** A group member's key (their number): the colour of their name. Null outside a group or for the user's own. */
    senderKey: String? = null,
    /** A group member's round face, drawn beside the last bubble of their run; the bubbles of the run are indented to keep room for it. */
    face: (@Composable () -> Unit)? = null,
    /** The name of the SIM this message went through, when the phone has more than one active (null otherwise). */
    simName: String? = null
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    // Held: the message lifts, the reactions and the actions come around it.
    var menuOpen by remember { mutableStateOf(false) }
    var showingDetails by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val mine = m.box != MessageBox.RECEIVED
    // The words without an effect's mark, and the effect: carried, sent from here, or brought by the words.
    val (saidWhole, carried) = remember(m.body) { com.yaz.sms.core.sms.Effects.read(m.body) }
    // A reply sent as SMS or MMS carries «excerpt» and a line break before its words: the block shows the excerpt
    // (the caller found who wrote it and where it is), the bubble the words alone. Over the chat the quote is a field.
    val said = remember(saidWhole, rich == null) { if (rich == null) QuoteForm.split(saidWhole)?.rest ?: saidWhole else saidWhole }
    val bubbleEffect = (carried ?: sentEffect)?.takeIf { !it.screen }
    var replays by remember { mutableStateOf(0) }
    // Only one to three emoji: big, without a bubble, moving once (then on a tap).
    val big = remember(said, m.parts.isEmpty(), quote == null) { if (m.parts.isEmpty() && quote == null) com.yaz.sms.core.sms.BigEmoji.read(said) else null }
    // A poll, over the encrypted chat where votes travel as reactions.
    val poll = remember(said, rich != null) { if (rich != null && m.parts.isEmpty()) com.yaz.sms.core.sms.Polls.read(said) else null }
    LaunchedEffect(poll != null) { if (poll != null) onPollShown() }
    var emojiPlay by remember(m.uid) { mutableStateOf(if (big != null && EmojiPlayed.first(m.uid)) 1 else 0) }
    // Invisible ink: blurred until touched.
    var inked by remember(m.uid) { mutableStateOf(bubbleEffect == com.yaz.sms.core.sms.Effects.Effect.INK) }
    val screenEffect = (carried ?: sentEffect)?.takeIf { it.screen } ?: remember(said) { com.yaz.sms.core.sms.Effects.fromWords(said) }
    // A vanishing message's ring: what is left of its time, emptying as it goes.
    var left by remember { mutableStateOf(1f) }
    val vanishAt = rich?.vanishAt ?: 0L
    LaunchedEffect(vanishAt) {
        val total = (rich?.vanishFor ?: 0) * 1000L
        while (vanishAt > 0 && total > 0) {
            left = ((vanishAt - System.currentTimeMillis()).toFloat() / total).coerceIn(0f, 1f)
            if (left <= 0f) break
            kotlinx.coroutines.delay((total / 200).coerceIn(250L, 60_000L))
        }
    }
    val ringAccent = MaterialTheme.colorScheme.primary
    val ringGround = MaterialTheme.colorScheme.surface
    val ringTrack = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) DeleteDialog(
        m,
        onDeletionCompleted = onDelete,
        deleteForEveryone = { if (chatId != null) onDeleteForAll(chatId) },
        onDismiss = { confirmDelete = false }
    )
    var selecting by remember { mutableStateOf(false) }
    var sendingAgain by remember { mutableStateOf(false) }
    // A reaction chosen in the bar or picked: sent the way this conversation sends one (the chat, or SMS in Google's or
    // Apple's words), a reaction the user already gave taken back. That toggle is Element X's reaction click,
    // TimelineItemReactionsView's onReactionClick and MessagesReactionButton (highlighted = the user's own), in
    // https://github.com/element-hq/element-x-android/blob/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/components/TimelineItemReactionsView.kt
    // ; it is counted for the bar when added, not when taken back (ReactionStore).
    fun react(emoji: String) {
        if (rich == null && onSmsReact != null) {
            if (emoji !in smsMine) onReactionUsed(emoji)
            onSmsReact(emoji)
        } else {
            val taking = emoji in rich?.myReactions.orEmpty()
            if (!taking) onReactionUsed(emoji)
            onReact(if (taking) null else emoji)
        }
    }
    if (selecting) SelectTextDialog(said) { selecting = false }
    if (sendingAgain && onSendAgain != null) SendAgainDialog(
        words = said,
        attachments = m.parts.size,
        onSend = { count ->
            sendingAgain = false
            onSendAgain(count)
        },
        onDismiss = { sendingAgain = false }
    )
    // Translate: the words in the user's language, in the same bubble, with a line to switch to the original. The idea is
    // WhatsApp's and iOS 26 Messages' (the translation in the bubble, a tap shows the original); in memory only, never
    // stored, never sent. Translator is DavidVentura/offline-translator, reached through its AidlTranslationService
    // (https://github.com/DavidVentura/offline-translator/blob/main/app/src/main/java/dev/davidv/translator/AidlTranslationService.kt)
    // by core/translate/Translator.
    var translated by remember(m.uid) { mutableStateOf<String?>(null) }
    var showOriginal by remember(m.uid) { mutableStateOf(false) }
    var translating by remember(m.uid) { mutableStateOf(false) }
    val translatorHere = remember { Translator.installed(context) }
    val shown = translated?.takeIf { !showOriginal } ?: said
    val code = remember(said) { if (mine) null else Codes.find(said) }
    val parcel = remember(said) { if (mine || code != null) null else com.yaz.sms.core.sms.Finds.parcel(said) }
    val appointment = remember(said) { if (code != null) null else com.yaz.sms.core.sms.Finds.appointment(said) }
    val accent = MaterialTheme.colorScheme.primary
    // Links in what was received are looked at for what they may hide; one tapped asks first.
    val danger = cautionColor()
    val listVersion by com.yaz.sms.core.link.BadHosts.version.collectAsState()
    val checks = remember(said, stranger, listVersion, mine) {
        if (mine) emptyMap() else links(said).associateWith { url ->
            com.yaz.sms.core.link.LinkCheck.check(url, stranger) { host -> com.yaz.sms.core.link.BadHosts.listed(context, host) }
        }.filterValues { it != null }.mapValues { it.value!! }
    }
    // A tapped link asks first: where it goes, what it may hide (LinkAsk), whatever the sender.
    var tapped by remember { mutableStateOf<Pair<String, com.yaz.sms.core.link.LinkCheck.Verdict?>?>(null) }
    tapped?.let { (url, verdict) -> LinkAsk(url, verdict, onDismiss = { tapped = null }) }
    val found = MaterialTheme.colorScheme.tertiary
    // A mention stands out: in the accent on a received bubble, in bold on one's own (the accent is its ground).
    val mentionStyle = remember(mine, accent) {
        if (mine) SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        else SpanStyle(color = accent, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, background = accent.copy(alpha = 0.14f))
    }
    val text = remember(shown, accent, checks, highlight, mentionWords, mentionStyle) {
        marked(linked(shown, accent, danger, checks, mentionWords, mentionStyle) { url, verdict ->
            if (verdict != null) haptics.reject() else haptics.tick()
            tapped = url to verdict
        }, highlight, found)
    }
    // A message that just came in drops into place, a ring of glass spreading from it.
    val drop = remember { Animatable(if (fresh) 0f else 1f) }
    // The theme's springs (MotionScheme.expressive()): the bubble's drop a spatial move of a part of the screen
    // (defaultSpatialSpec), the swipe's way back a small one (fastSpatialSpec).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(fresh) { if (fresh) drop.animateTo(1f, motion.defaultSpatialSpec()) }
    val ringColor = MaterialTheme.colorScheme.primary
    // The pictures and films go in the bubble with the words and the time, as Element X's event row holds
    // its media and caption (https://github.com/element-hq/element-x-android, TimelineItemEventRow.kt); sounds,
    // files and cards go in the same bubble above the words (TimelineItemFileView, TimelineItemAudioView, MessageBody).
    // What each part is comes from its first bytes (MediaCheck), all at once.
    val kinds by rememberKinds(remember(m.parts) { m.parts.map { it.uri } })
    val inBubble = m.parts.indices.filter { m.parts[it].let { p -> isPicture(p, kinds.getOrNull(it)) || isFilm(p, kinds.getOrNull(it)) } }
    val visual = remember(m.parts, inBubble) { inBubble.map { m.parts[it] } }
    val visualKinds = remember(kinds, inBubble) { inBubble.map { kinds.getOrNull(it) } }
    val tiles = remember(m.parts, inBubble) { m.parts.filterIndexed { i, _ -> i !in inBubble } }
    // Every message with words or parts has its bubble; a message waiting for its download has none.
    val hasBubble = !m.waiting && (said.isNotEmpty() || visual.isNotEmpty() || tiles.isNotEmpty() || m.parts.isEmpty() || m.subject != null)
    // The corners follow the message's place in its run of messages of one sender (Signal's V2ConversationItemShape).
    val shape = remember(cluster, mine) { Clusters.corners(cluster, mine) }
    val clock = remember(m.date) { clockOf(context, m.date) }
    val deliveryNow = if (!mine) null else when {
        rich?.seen == true -> Delivery.Read
        m.box == MessageBox.FAILED -> Delivery.Failed
        m.box == MessageBox.SENDING -> Delivery.Sending
        m.delivered -> Delivery.Delivered
        else -> Delivery.Sent
    }
    // The ticks only on the last bubble of the user's run, as Signal's presentDeliveryStatus (setNone unless
    // shape.isEndingShape, https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/conversation/v2/items/V2ConversationItemTextOnlyViewHolder.kt)
    // and Element X (the sent icon on the last outgoing event only); a message still leaving or not sent keeps its mark
    // wherever it stands, the user must see it. The time stays on every bubble.
    val delivery = deliveryNow?.takeIf { cluster.isEnding || it == Delivery.Sending || it == Delivery.Failed }
    val footer = @Composable { mismatched: Boolean, onMedia: Boolean ->
        if (translated != null && !showOriginal && !onMedia) {
            // iOS 26 Messages' "Translated" mark before the time; no zone, the switch back is in the long press menu.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Translated",
                    style = MaterialTheme.typography.labelSmall,
                    color = fadedInk(androidx.compose.material3.LocalContentColor.current, 0.66f, LocalBubbleGround.current),
                    modifier = Modifier.padding(end = 6.dp)
                )
                MessageFooter(clock, delivery, starred, onMedia = false, mismatched = mismatched)
            }
        } else MessageFooter(clock, delivery, starred, onMedia = onMedia, mismatched = mismatched)
    }
    // TalkBack: Reply, Copy, Delete and Try again as actions of the bubble, and where a sent message stands.
    val failed = mine && m.box == MessageBox.FAILED
    val accessibilityActions = rememberTimelineItemAccessibilityActions(
        isEnabled = true, canReply = true, canCopy = canBeCopied(said), canRetry = failed,
        onLongClick = { menuOpen = true }, onSwipeToReply = onQuote,
        onCopy = { copy(context, "Message", said) }, onDelete = { confirmDelete = true }, onRetry = onRetry
    )
    val progress = if (failed) "Not sent" else if (mine && m.box == MessageBox.SENDING) "Sending" else null
    Column(
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                customActions = accessibilityActions
                progress?.let { stateDescription = it }
            }
            .graphicsLayer {
                val d = drop.value
                translationY = (1f - d) * -60f
                val sc = 0.85f + 0.15f * d
                scaleX = sc
                scaleY = sc
                alpha = d.coerceIn(0f, 1f)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
            }
            .drawBehind {
                if (fresh && drop.value < 0.999f) {
                    val t = drop.value
                    drawCircle(ringColor.copy(alpha = 0.5f * (1f - t)), radius = 24.dp.toPx() + t * 90.dp.toPx(), center = androidx.compose.ui.geometry.Offset(24.dp.toPx(), size.height - 20.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
            }
            // Room for the member's face at the start of every bubble of their run (Signal keeps the photo's place
            // INVISIBLE on the bubbles that do not end the run, V2ConversationItemTextOnlyViewHolder.presentSenderPhoto).
            .padding(start = if (face != null) GroupFaceSlot else 0.dp)
    ) {
        // A group's sender is named once, over the first of their run of messages (Signal shows the name at the start of a cluster),
        // in a colour picked from their number (Signal's Colorizer.getIncomingGroupSenderColor).
        // A sender that is their number shown left to right (shownName, LineageOS Dialer's nameIsNumber, requests.md point 37).
        // https://github.com/LineageOS/android_packages_apps_Dialer/blob/lineage-22.2/java/com/android/incallui/contactgrid/ContactGridManager.java#updatePrimaryNameAndPhoto
        sender?.takeIf { cluster.isStarting }?.let {
            Text(com.yaz.sms.feature.compose.shownName(it), style = MaterialTheme.typography.labelMedium, color = if (senderKey != null) senderTone(senderKey) else MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 12.dp, bottom = 2.dp))
        }
        // Announced by the network, not here yet: a tap fetches it, as AOSP
        // Messaging's download action on a waiting picture message.
        if (m.waiting) {
            val busy by com.yaz.sms.core.mms.MmsTransport.downloading.collectAsState()
            val fetching = m.id in busy
            ZoneSurface(
                shape = ShapeDefaults.ExtraLarge,
                modifier = Modifier.clip(ShapeDefaults.ExtraLarge).clickable(enabled = !fetching) {
                    haptics.tick()
                    Thread {
                        // An expired announcement is told by downloadStored itself: no second Toast then.
                        val expiry = com.yaz.sms.core.mms.MmsStore.expiryOf(context, m.id)
                        val expired = expiry > 0 && expiry < System.currentTimeMillis() / 1000
                        if (!com.yaz.sms.core.mms.MmsTransport.downloadStored(context, m.id) && !expired) {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                android.widget.Toast.makeText(context, "Could not download", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }.start()
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Icon(AppIcons.Download, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(if (fetching) "Downloading…" else "Picture message, tap to download", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        val scope = rememberCoroutineScope()
        // One Translator.Session per tap, closed after it (Keyboard's TranslateActivity.kt keeps one per panel), into the
        // phone's language, on https://github.com/DavidVentura/offline-translator/blob/main/app/src/main/java/dev/davidv/translator/AidlTranslationService.kt
        // through core/translate; each TranslationResult said plainly.
        fun translate() {
            if (translating) return
            translating = true
            scope.launch {
                try {
                    val to = Translator.codeFor(Locale.getDefault()) ?: "en"
                    when (val r = Translator.Session(context).use { it.translate(said, to) }) {
                        // The same words back: Translator took them for the phone's language (its log: "from English to English").
                        is TranslationResult.Ok -> if (r.text.trim() == said.trim()) {
                            android.widget.Toast.makeText(context, "Already in your language", android.widget.Toast.LENGTH_SHORT).show()
                        } else { haptics.done(); translated = r.text; showOriginal = false }
                        // Language (Translator's app since 2026-11-01) opens on its download page right after.
                        is TranslationResult.NotDownloaded -> {
                            android.widget.Toast.makeText(context, "Download ${r.language} in Language", android.widget.Toast.LENGTH_LONG).show()
                            Translator.launchIntent(context)?.let { runCatching { context.startActivity(it) } }
                        }
                        TranslationResult.NotDetected -> android.widget.Toast.makeText(context, "Language not recognised", android.widget.Toast.LENGTH_SHORT).show()
                        TranslationResult.Failed -> android.widget.Toast.makeText(context, "Could not translate", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } finally {
                    translating = false
                }
            }
        }
        val pull = remember { Animatable(0f) }
        var armed by remember { mutableStateOf(false) }
        val reach = with(LocalDensity.current) { 56.dp.toPx() }
        // The bubble's effect, played as it comes in or is sent, and again on Replay.
        val fx = remember(m.uid) { Animatable(if (bubbleEffect != null && (fresh || sentEffect != null)) 0f else 1f) }
        LaunchedEffect(replays, bubbleEffect) {
            val e = bubbleEffect ?: return@LaunchedEffect
            if (replays == 0 && fx.value >= 1f) return@LaunchedEffect
            fx.snapTo(0f)
            // Kept on its own linear time, not on the theme's springs (MotionScheme.kt#expressive): playBubbleEffect reads
            // fx as the clock of a scripted sequence (the drop, the bounce, the shake), which a spring would warp.
            // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
            fx.animateTo(1f, androidx.compose.animation.core.tween(if (e == com.yaz.sms.core.sms.Effects.Effect.GENTLE) 1700 else 950, easing = androidx.compose.animation.core.LinearEasing))
        }
        LaunchedEffect(fx.value >= 0.35f) { if (bubbleEffect == com.yaz.sms.core.sms.Effects.Effect.SLAM && fx.value in 0.35f..0.5f) haptics.firm() }
        // Media bubbles take 0.78 of the list's width, as Element X's MessageEventBubble (BUBBLE_WIDTH_RATIO).
        if (hasBubble) Box(
            Modifier
                .fillMaxWidth(if (visual.isNotEmpty() || tiles.isNotEmpty()) 0.78f else 0.82f)
                // The effect's own motion, shared with the effect sheet's preview (ConversationTools.kt).
                .graphicsLayer { playBubbleEffect(bubbleEffect, fx.value, mine) }
                // Swiped right, it follows the finger, ticks once past the
                // point where it will be answered, and springs back.
                // Swiped left, nothing: the move is not consumed, so the pager and the back gesture
                // keep it (Compose foundation's detectHorizontalDragGestures,
                // https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/gestures/DragGestureDetector.kt:
                // a touch slop reached without consuming keeps waiting, and the drag starts only when a callback consumes).
                .pointerInput(m.id) {
                    var started = false
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (armed) onQuote()
                            armed = false
                            started = false
                            scope.launch { pull.animateTo(0f, motion.fastSpatialSpec()) }
                        },
                        onDragCancel = {
                            armed = false
                            started = false
                            scope.launch { pull.animateTo(0f, motion.fastSpatialSpec()) }
                        },
                        onHorizontalDrag = { change, dx ->
                            if (!started) {
                                if (dx <= 0f) return@detectHorizontalDragGestures
                                started = true
                            }
                            val give = if (pull.value > reach) 0.35f else 1f
                            val next = (pull.value + dx * give).coerceIn(0f, reach * 1.7f)
                            scope.launch { pull.snapTo(next) }
                            val now = next >= reach
                            if (now != armed) {
                                armed = now
                                haptics.threshold(now)
                            }
                            change.consume()
                        }
                    )
                }
                .offset { IntOffset(pull.value.roundToInt(), 0) },
            contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Icon(
                AppIcons.Reply,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset((-pull.value * 0.6f).roundToInt(), 0) }
                    .graphicsLayer {
                        alpha = (pull.value / reach).coerceIn(0f, 1f)
                        val s = 0.6f + 0.4f * (pull.value / reach).coerceIn(0f, 1f)
                        scaleX = s
                        scaleY = s
                    }
            )
            // The member's face at the start of the run's last bubble, level with its bottom (Signal's presentSenderPhoto:
            // shown when shape.isEndingShape), in the room the column keeps for it.
            if (face != null && cluster.isEnding) Box(Modifier.align(Alignment.BottomStart).offset(x = -GroupFaceSlot)) { face() }
            val held = Modifier
                    .then(if (poll != null) Modifier.fillMaxWidth() else Modifier)
                    // At least 80 dp wide, as Element X's MIN_BUBBLE_WIDTH.
                    .then(if (visual.isNotEmpty()) Modifier.widthIn(min = 80.dp) else Modifier)
                    .onGloballyPositioned { bounds = it.boundsInWindow() }
                    .graphicsLayer { alpha = if (menuOpen) 0f else 1f }
                    .drawWithContent {
                        drawContent()
                        if (vanishAt > 0) {
                            val r = 9.dp.toPx()
                            val c = androidx.compose.ui.geometry.Offset(size.width - r * 0.6f, r * 0.6f)
                            drawCircle(ringGround, radius = r, center = c)
                            drawCircle(ringTrack, radius = r * 0.7f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                            drawArc(
                                ringAccent, startAngle = -90f, sweepAngle = 360f * left, useCenter = false,
                                topLeft = c - androidx.compose.ui.geometry.Offset(r * 0.7f, r * 0.7f),
                                size = androidx.compose.ui.geometry.Size(r * 1.4f, r * 1.4f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            )
                        }
                    }
                    // Big emoji are not clipped: their glow stays round, and a tap shows as their motion.
                    .then(if (big != null) Modifier else Modifier.clip(shape)).combinedClickable(
                    interactionSource = null,
                    indication = if (big != null) null else androidx.compose.foundation.LocalIndication.current,
                    onClick = {
                        if (inked) {
                            haptics.tick()
                            inked = false
                        } else if (m.box == MessageBox.FAILED) onRetry()
                        else if (big != null) {
                            haptics.tick()
                            emojiPlay++
                        }
                    },
                    // A double tap gives a heart, over the rich chat.
                    onDoubleClick = if (rich != null) ({
                        haptics.done()
                        react("❤️")
                    }) else null,
                    onLongClick = {
                        haptics.firm()
                        menuOpen = true
                    },
                    onLongClickLabel = "More"
                )
            if (big != null) BigEmojiRow(big, emojiPlay, if (inked) held.blur(14.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else held)
            else BubbleGlass(shape = shape, mine = mine, modifier = held) {
                MessageBody(
                    words = text, plain = shown, blurred = inked,
                    poll = if (poll != null && rich != null) ({ PollCard(poll, rich.counts, rich.myReactions, onVote = onReact) }) else null,
                    visual = visual, kinds = visualKinds, held = holdMedia && !mine, footer = footer,
                    onMore = {
                        haptics.firm()
                        menuOpen = true
                    },
                    tiles = tiles, mine = mine, subject = m.subject,
                    quote = if (quote != null && poll == null) ({
                        QuoteBlock(quote, mine, onClick = onQuoteJump, onLongClick = {
                            haptics.firm()
                            menuOpen = true
                        })
                    }) else null
                )
            }
        }
        // No bubble to hold the time (big emoji as Signal puts it, a tile alone, a message waiting): its line under it.
        if (!hasBubble || big != null) Box(Modifier.padding(top = if (big != null) 0.dp else 2.dp)) { footer(false, false) }
        if (showingDetails) MessageDetailsDialog(m) { showingDetails = false }
        // Out of the bubble's block: a message of only media opens its menu too.
        if (menuOpen) MessageMenu(
                bounds = bounds,
                reactions = if (rich != null || onSmsReact != null) reactionBar else null,
                chosen = if (rich != null) rich.myReactions else smsMine,
                actions = listOfNotNull(
                    MessageAction(AppIcons.Reply, "Reply") { onQuote() },
                    if (bubbleEffect != null || screenEffect != null) MessageAction(AppIcons.Play, "Replay") {
                        if (bubbleEffect != null) {
                            if (bubbleEffect == com.yaz.sms.core.sms.Effects.Effect.INK) inked = true
                            replays++
                        }
                        screenEffect?.let { onReplay(it, said) }
                    } else null,
                    // Only the user's own messages of the encrypted chat change for both sides.
                    if (chatId != null && rich?.mine == true && said.isNotBlank()) MessageAction(AppIcons.Create, "Edit") { onEdit(chatId) } else null,
                    if (canBeCopied(said)) MessageAction(AppIcons.Copy, "Copy") { copy(context, "Message", said) } else null,
                    if (said.length > 12) MessageAction(AppIcons.SelectAll, "Select") { selecting = true } else null,
                    // Forward for words and for a message with parts too (ActionListPresenter's canBeForwarded).
                    if (canBeForwarded(m, said)) MessageAction(AppIcons.Forward, "Forward") { forward(context, said, m.parts) } else null,
                    // Translate, or switch a translated bubble: WhatsApp's and iOS 26 Messages' long press Translate; the call is
                    // Keyboard's TranslateActivity.kt (Translator.Session) on offline-translator's AidlTranslationService
                    // (https://github.com/DavidVentura/offline-translator/blob/main/app/src/main/java/dev/davidv/translator/AidlTranslationService.kt).
                    if (translatorHere && said.isNotBlank() && big == null && poll == null) {
                        if (translated != null) MessageAction(AppIcons.Translate, if (showOriginal) "Show translation" else "Show original") { showOriginal = !showOriginal }
                        else MessageAction(AppIcons.Translate, "Translate") { translate() }
                    } else null,
                    // Send again x N: the user's own sent messages only (not a poll, which would make a second poll).
                    if (onSendAgain != null && mine && m.box == MessageBox.SENT && poll == null && (said.isNotBlank() || m.parts.isNotEmpty()))
                        MessageAction(AppIcons.Send, "Send again") { sendingAgain = true } else null,
                    // A message's media saved or handed on, as AOSP Messaging offers (save_attachment, share_message_menu).
                    if (m.parts.isNotEmpty()) MessageAction(AppIcons.Download, "Save") {
                        Thread {
                            val n = com.yaz.sms.core.mms.SaveParts.save(context, m.parts)
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                android.widget.Toast.makeText(context, if (n > 0) "Saved" else "Could not save", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }.start()
                    } else null,
                    if (m.parts.size == 1) MessageAction(AppIcons.Share, "Share") { shareOutside(context, m.parts.first()) } else null,
                    // Star and Unstar in the held message's menu, as Google Messages offers
                    // (https://support.google.com/messages/answer/10930955) and Zulip's StarButton
                    // flips its label (zulip-flutter lib/widgets/action_sheet.dart).
                    MessageAction(if (starred) AppIcons.StarOutline else AppIcons.Star, if (starred) "Unstar" else "Star") { onStar() },
                    MessageAction(AppIcons.Info, "Details") { showingDetails = true },
                    if (chatId != null) MessageAction(AppIcons.PushPin, if (rich?.pinned == true) "Unpin" else "Pin") { onPin(chatId, rich?.pinned != true) } else null,
                    if (m.box == MessageBox.FAILED) MessageAction(AppIcons.Send, "Try again") { onRetry() } else null,
                    // One Delete; a chat message of one's own then asks for me or for everyone (deleteChoices).
                    MessageAction(AppIcons.Delete, "Delete", danger = true) { confirmDelete = true }
                ),
                onReact = { emoji -> react(emoji) },
                onDismiss = { menuOpen = false },
                // The picker lives in the screen, not in this list item (see ThreadScreen's emojiPick): the item leaves
                // the composition when the keyboard shrinks the list.
                onMoreReactions = if (rich != null || onSmsReact != null) ({ onPickEmoji { emoji -> react(emoji) } }) else null
            ) {
                if (big != null) BigEmojiRow(big, 0)
                // The bubble's own shape, its cluster corners, with what it holds (tiles that open nothing). Lifted over
                // the blurred screen it floats as a menu does: Material's menu elevation, Level2, drawn only with glass
                // off (a glass zone draws no shadow, Suite U19).
                // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ElevationTokens.kt#Level2
                else ZoneSurface(
                    shape = shape,
                    accent = mine, shadowElevation = com.yaz.sms.ui.glass.ElevationTokens.Level2
                ) {
                    // One's own words whole here too, as on the bubble in the thread (LocalBubbleGround, point 59).
                    val glassLook = com.yaz.sms.ui.glass.LocalGlass.current
                    val under = if (glassLook == null) MaterialTheme.colorScheme.primaryContainer else com.yaz.sms.ui.component.washedGround(glassLook.ground, glassLook.accentTint)
                    androidx.compose.runtime.CompositionLocalProvider(LocalBubbleGround provides if (mine) under else null) {
                    MessageBody(
                        words = text, plain = shown, blurred = false,
                        poll = null,
                        visual = visual, kinds = visualKinds, held = holdMedia && !mine, footer = footer,
                        onMore = null, interactive = false,
                        tiles = tiles, mine = mine, subject = m.subject,
                        quote = if (quote != null && poll == null) ({ QuoteBlock(quote, mine, onClick = null, onLongClick = null) }) else null
                    )
                    }
                }
            }
        // A link not recognized: one capsule of glass just under the message, a tap tells where it goes.
        // Never an accusation (it may be a sound link), except a site on the public list.
        checks.entries.firstOrNull()?.let { (url, verdict) ->
            SuspiciousCapsule(several = checks.size > 1, dangerous = checks.values.any { it.risk == com.yaz.sms.core.link.LinkCheck.Risk.LISTED }) {
                haptics.reject()
                tapped = url to verdict
            }
        }
        // A place: its card, opened in the user's map app; else a sound link: its preview on a tap, never fetched by itself.
        val place = remember(said) { com.yaz.sms.core.sms.Places.find(said) }
        val sound = remember(said, checks) { links(said).firstOrNull { it !in checks } }
        if (place != null && checks.isEmpty()) PlaceCard(place)
        else if (sound != null && checks.isEmpty() && m.parts.isEmpty()) LinkPreviewCapsule(sound)
        // A poll's votes are in its card, not here.
        // Identical reactions gathered in one chip with their count, the user's own in accent glass
        // (Element X's TimelineItemReactionsView, see ReactionChips).
        val chatKeys = rich?.reactions.orEmpty().filter { poll == null || com.yaz.sms.core.sms.Polls.choiceOf(it) < 0 }
        val reactionGroups = com.yaz.sms.core.sms.ReactionGroups.ofCounts(chatKeys, rich?.counts.orEmpty(), rich?.myReactions.orEmpty()) +
            com.yaz.sms.core.sms.ReactionGroups.ofList(smsReactions, smsMine)
        // Signal's placement (ReactionsConversationView.java, https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/reactions/ReactionsConversationView.java
        // and layout/v2_conversation_item_text_only_incoming.xml): 4 dp over the bubble's bottom edge (marginTop -4 dp),
        // OUTER_MARGIN 5 dp from the bubble's side; this column already aligns to that side (end for mine, start otherwise).
        ReactionChips(reactionGroups, mine, Modifier
            .padding(start = if (mine) 0.dp else 5.dp, end = if (mine) 5.dp else 0.dp)
            .layout { measurable, constraints ->
                val up = 4.dp.roundToPx()
                val placeable = measurable.measure(constraints)
                val h = if (placeable.height > 0) placeable.height - up else 0
                layout(placeable.width, h) { placeable.place(0, -up) }
            }, onToggle = { emoji ->
            haptics.tick()
            react(emoji)
        })
        // The SIM's name under the last bubble of a run, small, outside the bubble: AOSP Messaging's simNameVisible
        // (ConversationMessageView.java, https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/ui/conversation/ConversationMessageView.java).
        if (simName != null && cluster.isEnding && hasBubble) {
            Text(
                simName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, start = 12.dp, end = 12.dp)
            )
        }
        // Pinned for both sides, or changed after it was sent.
        if (rich?.pinned == true || rich?.edited == true) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, start = 8.dp, end = 8.dp)) {
                if (rich.pinned) {
                    Icon(AppIcons.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    listOfNotNull(if (rich.pinned) "Pinned" else null, if (rich.edited) "edited" else null).joinToString(", "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // The bubble's action pills at Material's minimum interactive size (48 dp): the node lays out at least that and
        // centres the words in the pane, which takes the size it holds (ReplyChips' way).
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
        // Side by side while they fit, onto the next line when they do not (the 200 % font, a narrow bubble), on the
        // bubble's side; a pill wider than the bubble breaks its words onto a second line, never cut.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/commonMain/kotlin/androidx/compose/foundation/layout/FlowLayout.kt#FlowRow
        if (parcel != null || appointment != null || code != null) {
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, if (mine) Alignment.End else Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 6.dp)
            ) {
                parcel?.let { number ->
                    FloatingPane(shape = CircleShape, accent = true, onClick = {
                        haptics.done()
                        copy(context, "Tracking number", number)
                    }) {
                        Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
                            Text("Copy tracking number", style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
                appointment?.let { at ->
                    FloatingPane(shape = CircleShape, accent = true, onClick = {
                        haptics.tick()
                        val begin = at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI)
                                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, begin + 60 * 60 * 1000)
                                    .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, said)
                            )
                        }
                    }) {
                        Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
                            Text("Add to calendar", style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
                code?.let { digits ->
                    FloatingPane(shape = CircleShape, accent = true, onClick = {
                        haptics.done()
                        copy(context, "Code", digits, sensitive = true)
                    }) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.minimumInteractiveComponentSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Icon(AppIcons.Copy, contentDescription = null, modifier = DefaultIconSizeModifier)
                            Spacer(Modifier.width(8.dp))
                            Text("Copy $digits", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        // Under a message that failed: where it stands, and the way to send it again (its time and status are in its footer).
        if (mine && m.box == MessageBox.FAILED) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, end = 14.dp, bottom = 6.dp)) {
                Icon(AppIcons.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Not sent, tap to try again", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// Signal's isNoteToSelfDelete runs `all` over the records, each isOutgoing; this one asks the same of a chat message.
// https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/util/DeleteDialog.kt#isNoteToSelfDelete
internal fun isValidRemoteDeleteSend(messageRecords: Set<Message>): Boolean =
    messageRecords.all { messageRecord: Message -> messageRecord.rich && messageRecord.box != MessageBox.RECEIVED }

/**
 * Signal's DeleteDialog.show: a title, a message (none when there is nothing to warn of, isNoteToSelfDelete there), the
 * positive button that deletes and a cancel; onDeletionCompleted is [onDeletionCompleted] here. An SMS or an MMS stays on
 * the other phone, a chat message of the user's own also offers Delete for everyone (isValidRemoteDeleteSend).
 * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/util/DeleteDialog.kt#show
 * (and Signal's fragment, https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/conversation/v2/ConversationFragment.kt#onMessageWithErrorClicked)
 * not ported: show (this composable is the dialog itself), onMessageWithErrorClicked (ported in ThreadContent), handleAdminDeleteForEveryone (Signal's remote delete), handleDeleteForEveryone (same), deleteForEveryone (the dialog's parameter, RichChat.deleteForAll answers it), doInBackground (one row, the answer decides)
 */
@Composable
internal fun DeleteDialog(
    messageRecord: Message,
    title: String = "Delete this message?",
    message: String? = if (messageRecord.rich) null else "It stays on their phone",
    onDeletionCompleted: () -> Unit,
    deleteForEveryone: () -> Unit = {},
    onDismiss: () -> Unit
) {
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/util/DeleteDialog.kt#show
    // Signal's show: "Delete for me" the positive button and "Delete for everyone" the neutral one, only when
    // isValidRemoteDeleteSend; here for everyone (red) is the confirm button, for me the other, a tap outside cancels.
    val remote = isValidRemoteDeleteSend(setOf(messageRecord))
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        refuseObscuredTaps = true,
        title = { Text(title) },
        text = message?.let { @Composable { Text(it) } },
        confirmButton = {
            if (remote) BoldButton(filled = true, onClick = { onDismiss(); deleteForEveryone() }) {
                Text("Delete for everyone", color = MaterialTheme.colorScheme.error)
            } else BoldButton(filled = true, onClick = { onDismiss(); onDeletionCompleted() }) { Text("Delete") }
        },
        // Delete for me is the neutral button (AlertController's third), Cancel the dismiss one.
        neutralButton = if (remote) {
            @Composable { QuietButton(onClick = { onDismiss(); onDeletionCompleted() }) { Text("Delete for me") } }
        } else null,
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Without the SMS role nothing is written to the provider: the question to make SMS the messaging app, laid as
 * Frontr's DeleteFolderDialog (a title that asks, one short line, the action and Cancel). Moved out of ThreadScreen
 * so that a picture draws it, as DeleteFolderDialog was moved out of FoldersScreen.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#DeleteFolderDialog
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#RefreshDialog
 * not ported: DeleteFolderDialog (its frame is taken here; a folder's name and count are its own)
 * not ported: RefreshDialog (its slider and Done: an action is pending here, so Cancel)
 */
@Composable
internal fun MissingRoleDialog(onChoose: () -> Unit, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Make SMS your messaging app?") },
        text = { Text("To send, delete and mark read") },
        confirmButton = { BoldButton(filled = true, onClick = onChoose) { Text("Choose SMS") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Element X's rememberTimelineItemAccessibilityActions: the gestures of a message (the long press menu, the swipe to
 * reply) as TalkBack actions, since neither is reachable with a screen reader; here also Copy, Delete and Try again.
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/timeline/components/TimelineItemEventRow.kt#rememberTimelineItemAccessibilityActions
 * not ported: hiddenFromAccessibilityWhile (no selection mode here), TimelineItemEventRow (the rows are ThreadContent's Bubble).
 */
@Composable
private fun rememberTimelineItemAccessibilityActions(
    isEnabled: Boolean,
    canReply: Boolean,
    canCopy: Boolean,
    canRetry: Boolean,
    onLongClick: () -> Unit,
    onSwipeToReply: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit,
): List<CustomAccessibilityAction> {
    val latestOnLongClick by rememberUpdatedState(onLongClick)
    val latestOnSwipeToReply by rememberUpdatedState(onSwipeToReply)
    val latestOnCopy by rememberUpdatedState(onCopy)
    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestOnRetry by rememberUpdatedState(onRetry)
    return remember(isEnabled, canReply, canCopy, canRetry) {
        buildList {
            if (!isEnabled) return@buildList
            add(CustomAccessibilityAction("Message actions") {
                latestOnLongClick()
                true
            })
            if (canReply) {
                add(CustomAccessibilityAction("Reply") {
                    latestOnSwipeToReply()
                    true
                })
            }
            if (canCopy) {
                add(CustomAccessibilityAction("Copy") {
                    latestOnCopy()
                    true
                })
            }
            add(CustomAccessibilityAction("Delete") {
                latestOnDelete()
                true
            })
            if (canRetry) {
                add(CustomAccessibilityAction("Try again") {
                    latestOnRetry()
                    true
                })
            }
        }
    }
}

/**
 * The words and the parts (pictures, films, files) handed to this app's own new message screen, to choose who gets
 * them: ACTION_SEND for one, ACTION_SEND_MULTIPLE for several, each part a copy (sharedCopy) the FileProvider grants to
 * this app only. Copied off the main thread; a word says it when nothing could be handed on.
 */
private fun forward(context: android.content.Context, text: String, parts: List<com.yaz.sms.core.mms.MmsPart> = emptyList()) {
    Thread {
        val copies = parts.mapIndexedNotNull { i, part -> sharedCopy(context, part, "forward-$i") }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching {
                check(copies.isNotEmpty() || text.isNotBlank())
                val intent = android.content.Intent(if (copies.size > 1) android.content.Intent.ACTION_SEND_MULTIPLE else android.content.Intent.ACTION_SEND)
                    .setPackage(context.packageName)
                    .setType(if (copies.size > 1) "*/*" else copies.firstOrNull()?.second ?: "text/plain")
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (text.isNotBlank()) intent.putExtra(android.content.Intent.EXTRA_TEXT, text)
                if (copies.size > 1) intent.putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, ArrayList(copies.map { it.first }))
                else if (copies.isNotEmpty()) intent.putExtra(android.content.Intent.EXTRA_STREAM, copies.first().first)
                context.startActivity(intent)
            }.onFailure {
                android.widget.Toast.makeText(context, "Could not forward it", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }.start()
}

/**
 * A group's name, written by hand; empty gives back the list of its members. Laid out as DocumentsUI's rename: the
 * label floats on the border, the cursor at the start, a rename selects the whole name, the Done key saves.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_DocumentsUI/lineage-23.0/src/com/android/documentsui/dirlist/RenameDocumentFragment.java#RenameDocumentFragment
 * not ported: the file extension kept out of the selection, the name clash check (a group has neither)
 */
@Composable
internal fun GroupNameDialog(current: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    // A name already there is selected whole (RenameDocumentFragment's selectAll), a new one starts empty.
    val state = com.yaz.sms.ui.component.rememberDialogNameState(current, selectAll = current.isNotEmpty())
    // Cut on a whole grapheme at saving (Signal's BreakIteratorCompat, core/common/Graphemes.kt).
    val save: () -> Unit = { onDone(state.text.toString().takeWhole(80)) }
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name the group") },
        text = {
            com.yaz.sms.ui.component.DialogNameField(
                state = state, label = "Group name", onDone = save,
                // Each word capitalised, as Google Messages' group name field.
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                )
            )
        },
        confirmButton = { BoldButton(filled = true, onClick = save) { Text("Save") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** 5 min, 1 hour, 1 day, 1 week, 4 weeks. */
internal fun vanishLabel(seconds: Int): String = when {
    seconds < 3600 -> "${seconds / 60} min"
    seconds < 86_400 -> if (seconds == 3600) "1 hour" else "${seconds / 3600} hours"
    seconds < 604_800 -> if (seconds == 86_400) "1 day" else "${seconds / 86_400} days"
    else -> if (seconds == 604_800) "1 week" else "${seconds / 604_800} weeks"
}

/**
 * How long messages last in this chat, for both sides. The list is Signal-Android's timer choices
 * (off, 5 minutes, 1 hour, 1 day, 1 week, 4 weeks; https://github.com/signalapp/Signal-Android, the
 * disappearing messages timer and the default timer row of PrivacySettingsScreen.kt).
 */
@Composable
internal fun VanishDialog(
    current: Int,
    onPick: (Int) -> Unit,
    title: String = "Vanishing messages",
    text: String = "After they are read, on both phones",
    onDismiss: () -> Unit
) {
    com.yaz.sms.ui.component.ChoiceDialog(
        title = title,
        text = text,
        options = listOf(0, 300, 3600, 86_400, 604_800, 2_419_200).map { seconds -> seconds to (if (seconds == 0) "Off" else vanishLabel(seconds)) },
        selected = current,
        onPick = onPick,
        onDismiss = onDismiss
    )
}

internal fun copy(context: android.content.Context, label: String, text: String, sensitive: Boolean = false) {
    val clip = ClipData.newPlainText(label, text)
    // A code stays out of the clipboard's preview and history where Android offers it.
    if (sensitive) clip.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}

/** Text folded for a search: lower case, without accents. */
private fun fold(text: String): String =
    java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** [text] with every place [words] are found lit in [color], accents and case aside. */
private fun marked(text: AnnotatedString, words: String?, color: androidx.compose.ui.graphics.Color): AnnotatedString {
    if (words.isNullOrBlank()) return text
    val folded = fold(text.text)
    val q = fold(words)
    // Folding keeps one character for each: positions in the folded text are those of the text.
    if (folded.length != text.text.length) return text
    return buildAnnotatedString {
        append(text)
        var from = folded.indexOf(q)
        while (from >= 0 && q.isNotEmpty()) {
            addStyle(SpanStyle(background = color.copy(alpha = 0.35f)), from, from + q.length)
            from = folded.indexOf(q, from + q.length)
        }
    }
}

/** The web links of [body], as they will open: with a scheme, http(s) only. */
internal fun links(body: String): List<String> {
    val matcher = android.util.Patterns.WEB_URL.matcher(body)
    val found = mutableListOf<String>()
    while (matcher.find()) linkOf(matcher.group())?.let { found += it }
    return found
}

/** The address a found piece of text opens, or null when it is no web link. */
private fun linkOf(found: String): String? {
    // Plain words with a dot ("e.g") are not links: a scheme or www. is.
    if (!found.contains("://") && !found.startsWith("www.", ignoreCase = true)) return null
    // Only web pages open from a message, never another kind of link.
    if (found.contains("://") && !found.startsWith("https://", ignoreCase = true) && !found.startsWith("http://", ignoreCase = true)) return null
    return if (found.contains("://")) found else "https://$found"
}

/**
 * The text with its styles (*bold*, _italic_, __underline__, ~struck~, the
 * marks taken away) and its web links tappable: a tap asks first ([onLink],
 * the link sheet shows where it goes) and a doubtful link ([checks]) is in
 * the caution tone.
 */
private fun linked(
    body: String,
    accent: androidx.compose.ui.graphics.Color,
    danger: androidx.compose.ui.graphics.Color = accent,
    checks: Map<String, com.yaz.sms.core.link.LinkCheck.Verdict> = emptyMap(),
    mentions: List<String> = emptyList(),
    mentionStyle: SpanStyle = SpanStyle(),
    onLink: (String, com.yaz.sms.core.link.LinkCheck.Verdict?) -> Unit = { _, _ -> }
): AnnotatedString = buildAnnotatedString {
    val read = com.yaz.sms.core.sms.Markup.read(body)
    append(read.text)
    // The mentions of a group, found by its members' names (Signal draws them with MentionRendererDelegate;
    // here the words "@Name" are all the message carries, core/chat/Mentions.kt).
    if (mentions.isNotEmpty()) com.yaz.sms.core.chat.Mentions.find(read.text, mentions).forEach { addStyle(mentionStyle, it.start, it.end) }
    read.spans.forEach { span ->
        val style = when (span.style) {
            com.yaz.sms.core.sms.Markup.Style.BOLD -> SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            com.yaz.sms.core.sms.Markup.Style.ITALIC -> SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
            com.yaz.sms.core.sms.Markup.Style.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
            com.yaz.sms.core.sms.Markup.Style.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        }
        addStyle(style, span.start, span.end)
    }
    val matcher = android.util.Patterns.WEB_URL.matcher(read.text)
    val sound = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
    val doubtful = TextLinkStyles(SpanStyle(color = danger, textDecoration = TextDecoration.Underline))
    while (matcher.find()) {
        val url = linkOf(matcher.group()) ?: continue
        val verdict = checks[url]
        addLink(LinkAnnotation.Clickable(url, if (verdict == null) sound else doubtful) { onLink(url, verdict) }, matcher.start(), matcher.end())
    }
}

/**
 * Under a message's words: a capsule of red with the warning sign, popping in as the message shows, the sign beating
 * once; a tap says why and where the link goes. No border effect (Suite U19): the red wash alone inside the capsule's
 * shape, no light caught on top nor rim; the pop and the beat on the theme's fast spatial spring.
 * https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
 */
@Composable
private fun SuspiciousCapsule(several: Boolean, dangerous: Boolean, onClick: () -> Unit) {
    val red = if (dangerous) MaterialTheme.colorScheme.error else cautionColor()
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val pop = remember { Animatable(0.6f) }
    val beat = remember { Animatable(1f) }
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(Unit) {
        launch { pop.animateTo(1f, motion.fastSpatialSpec()) }
        delay(160)
        beat.animateTo(1.3f, motion.fastSpatialSpec())
        beat.animateTo(1f, motion.fastSpatialSpec())
    }
    val shape = CircleShape
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(start = 6.dp, end = 6.dp, top = 4.dp)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                alpha = ((pop.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
            }
            .clip(shape)
            // The red through the capsule, inside its shape only.
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(red.copy(alpha = if (dark) 0.30f else 0.20f), red.copy(alpha = if (dark) 0.18f else 0.10f))))
            }
            .clickable(onClickLabel = "Why", onClick = onClick)
            .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Icon(AppIcons.Warning, contentDescription = null, tint = red, modifier = Modifier.size(16.dp).graphicsLayer { scaleX = beat.value; scaleY = beat.value })
        Spacer(Modifier.width(6.dp))
        Text(
            when {
                dangerous -> if (several) "Dangerous links" else "Dangerous link"
                else -> if (several) "Unrecognized links" else "Unrecognized link"
            },
            style = MaterialTheme.typography.labelLarge,
            color = red
        )
    }
}

/** The tone of a link that was not recognized: a warm red, a caution rather than an alarm. */
@Composable
internal fun cautionColor(): Color = androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.error, Color(0xFFE8890C), 0.4f).harmonized()

/**
 * A link tapped, in a message or in the shared tab: the links kit's sheet (LinkSheet, after URLCheck's
 * intermediary, https://github.com/TrianguloY/URLCheck) shows where it goes and what it may hide, with
 * SMS's own finding ([verdict]: a site on the public list, a bare address, a lookalike, a stranger's
 * shortened link) beside the shared ones. Open goes out through Android's view intent, as the links
 * always did here. Expand is not offered: SMS has no redirect resolver (the reader kit's), so a
 * shortened link is not followed.
 */
@Composable
internal fun LinkAsk(url: String, verdict: com.yaz.sms.core.link.LinkCheck.Verdict?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val own = remember(verdict) {
        listOfNotNull(
            verdict?.let {
                com.yaz.sms.core.link.LinkWarnings.Warning(
                    com.yaz.sms.core.link.LinkWarnings.Kind.OTHER,
                    if (it.risk == com.yaz.sms.core.link.LinkCheck.Risk.LISTED) com.yaz.sms.core.link.LinkWarnings.Level.DANGER else com.yaz.sms.core.link.LinkWarnings.Level.CAUTION,
                    it.words
                )
            }
        )
    }
    com.yaz.sms.core.link.LinkSheet(
        url = url,
        onDismiss = onDismiss,
        onOpen = { clean ->
            runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(clean)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
        extraWarnings = own
    )
}

/**
 * The message just written: it flies up from the field into its place as
 * a drop of glass, and a ring on it empties over the seconds it waits; a
 * tap takes it back into the field. Not an undo item ([com.yaz.sms.core.sms.PendingSends.Waiting.undo]
 * false): no ring, no tap, a small sending clock in the ring's place.
 */
@Composable
private fun PendingBubble(p: com.yaz.sms.core.sms.PendingSends.Waiting, modifier: Modifier, onCancel: () -> Unit) {
    val flight = remember { Animatable(0f) }
    // The flight from the field a spatial move of a part of the screen, on the theme's spring (MotionScheme.expressive()'s
    // defaultSpatialSpec).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(Unit) { flight.animateTo(1f, motion.defaultSpatialSpec()) }
    // The ring starts where the countdown is: full for a message just written, shorter for one come back to.
    val ring = remember { Animatable(if (p.undo) p.remaining() / (p.seconds * 1000f).coerceAtLeast(1f) else 0f) }
    // A countdown: the ring keeps the seconds left, linear, never a spring (MotionScheme.kt#expressive, cited above).
    LaunchedEffect(Unit) { if (p.undo) ring.animateTo(0f, androidx.compose.animation.core.tween(p.remaining().toInt(), easing = androidx.compose.animation.core.LinearEasing)) }
    val accent = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.End, modifier = modifier.fillMaxWidth()) {
        Box(
            Modifier
                .graphicsLayer {
                    val f = flight.value
                    translationY = (1f - f) * 160f
                    val sc = 0.6f + 0.4f * f
                    scaleX = sc
                    scaleY = sc
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)
                }
                .then(if (p.undo) Modifier.clickable(onClick = onCancel) else Modifier)
        ) {
            ZoneSurface(shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp), accent = true, modifier = Modifier.widthIn(max = 320.dp)) {
                Text(
                    p.text.ifBlank { p.attachments.firstOrNull()?.let { com.yaz.sms.core.mms.mediaWord(it.contentType) } ?: "" },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 34.dp, top = 10.dp, bottom = 10.dp)
                )
            }
            if (p.undo) {
                androidx.compose.foundation.Canvas(Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)) {
                    drawArc(accent, -90f, 360f * ring.value, false, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
            } else {
                // Signal's pending delivery mark, a small clock where the ring was (DeliveryStatusView, AGPL-3.0):
                // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/components/DeliveryStatusView.kt
                Icon(AppIcons.Schedule, contentDescription = "Sending", modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(14.dp))
            }
        }
        if (p.undo) Text("Tap to take it back", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, end = 6.dp))
    }
}

/**
 * Short answers offered over the field, side by side and onto a second
 * line when they need it, each popping in a moment after the one before;
 * a tap puts it in the field, sending stays the user's. They keep their room in the composer's column, so the message
 * they answer stays in sight above them, and come and go in one glide on the theme's springs: MotionScheme.expressive()'s
 * defaultSpatialSpec for the height, its defaultEffectsSpec for the fade. Each chip at least Material's minimum
 * interactive size (48 dp), its words centred in it; on the page gutter, as the composer under them.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
 * not ported: expressive (the app's theme is MaterialExpressiveTheme: its scheme is read), minimumInteractiveComponentSize (Material's modifier, called as it is)
 */
@Composable
private fun ReplyChips(replies: List<String>, onPick: (String) -> Unit) {
    val motion = MaterialTheme.motionScheme
    androidx.compose.animation.AnimatedVisibility(
        visible = replies.isNotEmpty(),
        enter = androidx.compose.animation.fadeIn(motion.defaultEffectsSpec()) +
            androidx.compose.animation.expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Bottom),
        exit = androidx.compose.animation.fadeOut(motion.defaultEffectsSpec()) +
            androidx.compose.animation.shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Bottom)
    ) {
        var shown by remember { mutableStateOf(replies) }
        if (replies.isNotEmpty()) shown = replies
        // The chips come in one after the other, as Material's FAB menu staggers its items; new replies start again.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/FloatingActionButtonMenu.kt#FloatingActionButtonMenuItemColumn
        // not ported: FloatingActionButtonMenuItemColumn (in ui/component/StaggeredEntrance.kt#rememberVisibleCount)
        val visibleCount = androidx.compose.runtime.key(shown) { com.yaz.sms.ui.component.rememberVisibleCount(true, shown.size) }
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, bottom = 8.dp)
        ) {
            shown.forEachIndexed { i, reply ->
                androidx.compose.runtime.key(shown) {
                    FloatingPane(
                        shape = CircleShape,
                        onClick = { onPick(reply) },
                        modifier = Modifier.staggeredItem(i < visibleCount)
                    ) {
                        // 48 dp at least, the words centred in it (the node lays out at least that and centres its content).
                        Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
                            // Up to two lines, broken between words, when a reply is wider than the row (the 200 % font, a longer language).
                            Text(reply, style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp))
                        }
                    }
                }
            }
        }
    }
}
