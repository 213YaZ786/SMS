package com.yaz.sms.core.chat

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.BlockedNumberContract
import android.provider.OpenableColumns
import android.telephony.SmsManager
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.yaz.sms.core.common.writeTextAtomically
import com.yaz.sms.core.dial.ContactLookup
import com.yaz.sms.core.dial.T9
import com.yaz.sms.core.mms.Attachment
import com.yaz.sms.core.mms.ContentType
import android.provider.Telephony
import com.yaz.sms.core.mms.MmsStore
import com.yaz.sms.core.sms.SmsSender
import com.yaz.sms.core.sms.SmsStore
import com.yaz.sms.core.sms.MessageNotifier
import com.yaz.sms.data.settings.SettingsStore
import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * A phone number known to have SMS too, and its encrypted chat; or a person
 * with no number, met by an invite link or code: then [phone] is their chat
 * address, which is also the address of their conversation.
 */
@Serializable
data class ChatLink(
    val phone: String,
    val address: String = "",
    val chatId: Int = 0,
    /** Our nonce sent to that number, waiting to come back over the chat. */
    val myNonce: String = "",
    /** The chat proved to be the person holding the number. */
    val proven: Boolean = false,
    /** When the invite was last sent, not to ask again and again. */
    val askedAt: Long = 0,
    /** For a person met without a number (an invite link or code): the name they go by. */
    val name: String = ""
)

/** A person's card as the chat brought it: their chosen name, their photo's file, their status. */
data class SharedCard(val name: String, val photo: String?, val status: String)

/** When the relays were last looked at, and how many days each has not answered. */
@Serializable
data class RelayHealth(val checkedAt: Long = 0, val fails: Map<String, Int> = emptyMap())

class HealthFile(private val file: File, private val json: Json) {
    fun load(): RelayHealth = runCatching { json.decodeFromString<RelayHealth>(file.readText()) }.getOrDefault(RelayHealth())
    fun save(health: RelayHealth) {
        runCatching { file.writeTextAtomically(json.encodeToString(health)) }
    }
}

/** What the engine says of a call: one rings here, ours was taken, one ended. */
sealed class CallSignal {
    data class Incoming(val msgId: Int, val phone: String, val offer: String, val video: Boolean) : CallSignal()
    data class Accepted(val msgId: Int, val answer: String) : CallSignal()
    data class Ended(val msgId: Int) : CallSignal()
    /** Taken on another of the user's devices: this one stops ringing. */
    data class TakenElsewhere(val msgId: Int) : CallSignal()
}

/**
 * An encrypted group of several proven numbers, and its chat. [phones] are the people of its
 * conversation in Android's store (they never change, or the conversation would become another
 * thread); [gone] are those since removed from the chat or who left it, and [left] says the user
 * left it, which Delta Chat Android shows as a chat that can no longer send
 * (https://github.com/deltachat/deltachat-android, ConversationActivity.handleLeaveGroup).
 * [complete] is false from the moment the chat is made until every member is added: a midway failure
 * leaves a group the next send finishes, never a second chat.
 */
@Serializable
data class ChatGroup(
    val chatId: Int,
    val phones: List<String>,
    val gone: List<String> = emptyList(),
    val left: Boolean = false,
    val complete: Boolean = true
)

/** A message of Android's store that went over the rich chat: where it is, what the chat says of it. */
@Serializable
data class RichRef(
    val mms: Boolean,
    val id: Long,
    val seen: Boolean = false,
    val reactions: List<String> = emptyList(),
    val edited: Boolean = false,
    val pinned: Boolean = false,
    /** Ours: we may edit it or delete it for everyone. */
    val mine: Boolean = false,
    /** The chat it belongs to. */
    val chat: Int = 0,
    /** When it vanishes, in milliseconds, and how long it was given; 0 when it stays. */
    val vanishAt: Long = 0,
    val vanishFor: Int = 0,
    /** How many gave each reaction, and the user's own: a poll's votes. */
    val counts: Map<String, Int> = emptyMap(),
    val myReactions: List<String> = emptyList()
)

/**
 * What a chat message answers (chatmail core's MessageQuote,
 * https://github.com/chatmail/core/blob/main/deltachat-jsonrpc/src/api/types/message.rs): the quoted words, who
 * wrote them when the engine says, and the quoted message's row ("sms/12", "mms/3") when the chat holds it.
 */
data class ChatQuote(val text: String, val author: String?, val uid: String?)

private val NO_QUOTE = ChatQuote("", null, null)

/**
 * The rich chat between SMS users, over chatmail: end-to-end encrypted,
 * read receipts, reactions, full quality pictures. Found by phone number:
 * an unseen data SMS carries the invite and a nonce, the nonce comes back
 * over the chat, and from then on messages to that number go this way;
 * SMS and MMS stay for everyone else and when there is no connection.
 */
class RichChat(private val context: Context, private val scope: CoroutineScope, private val settings: SettingsStore) {

    private val engine = Engine(context, scope)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val file = File(context.filesDir, "chat-links.json")
    private val lock = Mutex()
    private var account = 0
    private val random = SecureRandom()

    /** Nonces to send back once a joined chat can carry encrypted messages, by chat. */
    private val proofs = java.util.concurrent.ConcurrentHashMap<Int, ByteArray>()
    /** Invites received in person, by the chat they open: the number they bind once the keys are exchanged. */
    private val inPerson = java.util.concurrent.ConcurrentHashMap<Int, String>()
    // Chats joined by an invite link or code, with no number: chat id to when.
    private val noNumber = java.util.concurrent.ConcurrentHashMap<Int, Long>()

    private val _links = MutableStateFlow(load())
    val links: StateFlow<Map<String, ChatLink>> = _links.asStateFlow()

    private val refsFile = File(context.filesDir, "chat-messages.json")
    private val groupsFile = File(context.filesDir, "chat-groups.json")

    /** The encrypted groups, by their members' numbers. */
    private val _groups = MutableStateFlow(loadGroups())

    /** The same, read by the screens (who is still in a group, whether the user left it). */
    val groups: StateFlow<Map<String, ChatGroup>> = _groups.asStateFlow()

    /** The rich chat's messages in Android's store, by the chat's message id. */
    private val refStore = RefStore(context)
    private val _refs = MutableStateFlow(loadRefs())
    val refs: StateFlow<Map<Int, RichRef>> = _refs.asStateFlow()

    /** The chat's id of each row of the store it holds, to find one at once. */
    @Volatile private var byRow: Map<Pair<Boolean, Long>, Int> = index(_refs.value)

    private fun index(refs: Map<Int, RichRef>) = HashMap<Pair<Boolean, Long>, Int>(refs.size * 2).apply {
        refs.forEach { (msg, r) -> put(r.mms to r.id, msg) }
    }

    /** The in-memory list and its index after a change. */
    private fun publish(updated: Map<Int, RichRef>) {
        byRow = index(updated)
        _refs.value = updated
    }

    /** The chat side of a message of the store, when it went over the chat. */
    fun refOf(mms: Boolean, id: Long): RichRef? = byRow[mms to id]?.let { _refs.value[it] }

    /** The chat's own id of a message of the store, when it went over the chat. */
    fun chatIdOf(mms: Boolean, id: Long): Int? = byRow[mms to id]

    /** The quotes already read from the engine, by chat message id; [NO_QUOTE] for a message that quotes nothing. */
    private val quotes = java.util.concurrent.ConcurrentHashMap<Int, ChatQuote>()

    /**
     * The message a chat message answers, read only: the engine's `quote` field of get_message
     * (chatmail core, deltachat-jsonrpc/src/api/types/message.rs, MessageQuote: kind JustText { text } or
     * WithMessage { text, messageId, authorDisplayName, ... }, https://github.com/chatmail/core/blob/main/deltachat-jsonrpc/src/api/types/message.rs).
     * Null when it quotes nothing or the engine does not answer yet (asked again later). [ChatQuote.uid] is the
     * quoted message's row in Android's store when the engine knows which message it was and the chat holds it.
     */
    suspend fun quoteOf(msgId: Int): ChatQuote? {
        quotes[msgId]?.let { return it.takeIf { q -> q !== NO_QUOTE } }
        val message = runCatching { engine.call("get_message", account, msgId).jsonObject }.getOrNull() ?: return null
        val quote = message["quote"] as? JsonObject
        val text = quote?.get("text")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        if (quote == null || text == null) {
            quotes[msgId] = NO_QUOTE
            return null
        }
        val uid = quote["messageId"]?.jsonPrimitive?.intOrNull?.let { _refs.value[it] }?.let { (if (it.mms) "mms/" else "sms/") + it.id }
        val author = quote["overrideSenderName"]?.jsonPrimitive?.contentOrNull ?: quote["authorDisplayName"]?.jsonPrimitive?.contentOrNull
        return ChatQuote(text, author?.takeIf { it.isNotBlank() }, uid).also { quotes[msgId] = it }
    }

    /** How long messages last in each chat, in seconds, as last heard. */
    private val timers = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    /**
     * When the engine will delete a message, as it says itself: its timer
     * and, once the countdown has started (sent, or read when received),
     * the moment it ends.
     */
    private suspend fun withExpiry(msgId: Int, ref: RichRef): RichRef {
        val info = runCatching { engine.call("get_message_info_object", account, msgId).jsonObject }.getOrNull() ?: return ref
        val duration = (info["ephemeralTimer"] as? JsonObject)?.get("duration")?.jsonPrimitive?.intOrNull ?: return ref.copy(vanishAt = 0, vanishFor = 0)
        val at = info["ephemeralTimestamp"]?.jsonPrimitive?.longOrNull ?: 0L
        return ref.copy(vanishAt = at * 1000, vanishFor = duration)
    }

    /** Messages whose countdown was asked of the engine in this run. */
    private val expiryKnown = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Int, Boolean>())

    private val _calls = kotlinx.coroutines.flow.MutableSharedFlow<CallSignal>(extraBufferCapacity = 16)
    /** The calls' signals, for the call machinery. */
    val calls: kotlinx.coroutines.flow.SharedFlow<CallSignal> = _calls

    /** Bumped on every change of the chats, for open screens to read again. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /** Where the chat stands, for Settings: off, connecting, connected or failed. */
    private val _status = MutableStateFlow("Off")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _statusDetail = MutableStateFlow<String?>(null)
    /** The engine's message for the last start that failed, null when the chat is up (for Settings). */
    val statusDetail: StateFlow<String?> = _statusDetail.asStateFlow()

    private val _connectivity = MutableStateFlow(0)
    /** The engine's connectivity as last heard (DC_CONNECTIVITY_*, 1000 to 4000); 0 while the engine is off. */
    val connectivity: StateFlow<Int> = _connectivity.asStateFlow()

    /** Why a message failed, as the engine said it, by chat message id. */
    private val failures = java.util.concurrent.ConcurrentHashMap<Int, String>()

    /** One message in at a time: the events and the catch-up both bring them. */
    private val incoming = Mutex()

    /** The engine reaches its servers, or is at work on it (DC_CONNECTIVITY_WORKING and above). */
    val serverConnected: Boolean get() = _connectivity.value >= DC_CONNECTIVITY_WORKING

    private val _outgoing = MutableStateFlow<Set<Int>>(emptySet())
    /** Messages handed to the engine and not yet sent or failed. */
    val outgoing: StateFlow<Set<Int>> = _outgoing.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    val enabled: Boolean get() = settings.current.richChat

    init {
        scope.launch { engine.events.collect { handleEvent(it) } }
        // A call coming in rings through Telecom; when it cannot (another call), it is missed and ended.
        scope.launch {
            calls.collect { signal ->
                if (signal is CallSignal.Incoming && !com.yaz.sms.core.call.CallBook.ring(context, signal.msgId, signal.phone, signal.offer, signal.video)) {
                    com.yaz.sms.core.call.CallNotices.missed(context, signal.phone, signal.video)
                    endCall(signal.msgId)
                }
            }
        }
    }

    /** The profile on the relay made and connected; false when off or unreachable. */
    suspend fun start(): Boolean = lock.withLock {
        if (!enabled) return false
        // Started off screen (a reply from a notification, an invite): it stops again once done.
        ChatLife.settle()
        if (_ready.value && engine.running) return true
        _status.value = "Connecting"
        runCatching {
            val ids = engine.call("get_all_account_ids").jsonArray
            account = ids.firstOrNull()?.jsonPrimitive?.int ?: engine.call("add_account").jsonPrimitive.int
            if (!engine.call("is_configured", account).jsonPrimitive.boolean()) {
                val chosen = settings.current.relay
                // Automatic: the relay that answers fastest, then backups added in the background.
                if (chosen.isBlank()) engine.call("init_transports", account, null)
                else engine.call("add_transport_from_qr", account, "dcaccount:$chosen")
            }
            // Read receipts as the user chose, at each start (Delta Chat Android keeps it in the engine's config).
            engine.call("set_config", account, ReadReceipts.KEY, ReadReceipts.value(settings.current.readReceipts))
            // SMS uses no webxdc app and no backup transfer: the engine's peer-to-peer channel (iroh) stays off,
            // and with it the DNS resolver, QUIC and the older certificate checker that carry this engine's
            // known flaws (hickory, quinn-proto, rustls-webpki 0.102; osv-scanner on core's Cargo.lock).
            // Core 2.66 removed the switch (commit f3bb558ac3 "api!: remove webxdc_realtime_enabled config"):
            // iroh now starts only from get_or_try_init_peer_channel, which send_webxdc_realtime_advertisement,
            // send_webxdc_realtime_data and the IrohNodeAddr message they send (src/mimefactory.rs) call; a
            // received gossip header (add_gossip_peer_from_header) only stores the peer, and adds it when iroh
            // already runs. SMS never calls those, so iroh stays off.
            // chatmail core src/peer_channels.rs, https://github.com/chatmail/core/blob/v2.66.0/src/peer_channels.rs
            engine.call("start_io", account)
            _ready.value = true
            _statusDetail.value = null
            // A network that comes back or is unblocked tells the running engine (ChatLife.watchNetwork).
            ChatLife.watchNetwork()
            scope.launch {
                trimRelays()
                tend()
            }
            scope.launch { prune() }
            // What came in while no engine ran is read from its database, as after an overflow of its events.
            scope.launch { _process_messages() }
            // Where the connection stands now; ConnectivityChanged keeps it up to date.
            _status.value = runCatching { getConnectivitySummary("Connected") }.getOrDefault("Connecting")
        }.onFailure { error ->
            _status.value = "Not connected"
            // The engine's own words for the failure, for Settings.
            _statusDetail.value = (error.message ?: error.javaClass.simpleName).take(300)
            // Debug builds keep the engine's last error in the app's own files, never in a log.
            if (com.yaz.sms.BuildConfig.DEBUG) runCatching { File(context.filesDir, "chat-error.txt").writeText(error.toString()) }
        }.isSuccess
    }

    /**
     * The words for the engine's connectivity, as Delta Chat's getConnectivitySummary maps them: connected
     * (4000 and above, [connectedString]), updating (3000, the engine is fetching or sending), connecting
     * (2000), else not connected.
     * https://github.com/deltachat/deltachat-android/blob/main/src/main/java/org/thoughtcrime/securesms/connect/DcHelper.java#getConnectivitySummary
     */
    private suspend fun getConnectivitySummary(connectedString: String): String {
        // DcHelper's getContext(context).getConnectivity(), kept for those who watch it.
        val connectivity = engine.call("get_connectivity", account).jsonPrimitive.int
        _connectivity.value = connectivity
        if (connectivity >= DC_CONNECTIVITY_CONNECTED) {
            return connectedString
        } else if (connectivity >= DC_CONNECTIVITY_WORKING) {
            return "Updating"
        } else if (connectivity >= DC_CONNECTIVITY_CONNECTING) {
            return "Connecting"
        } else {
            return "Not connected"
        }
    }

    private var debugOnBlockedStatusChangedCount = 0

    /**
     * A network unblocked under the running engine: it tries its connections again, as the network callback
     * of Delta Chat's ApplicationContext does (getDcAccounts().maybeNetwork(), jsonrpc maybe_network). The
     * callback itself is ChatLife's.
     * https://github.com/deltachat/deltachat-android/blob/main/src/main/java/org/thoughtcrime/securesms/ApplicationContext.java#onBlockedStatusChanged
     * not ported: getInstance (Koin)
     * not ported: ensureInitialized (no Delta Chat accounts object)
     * not ported: getDcAccounts (the engine)
     * not ported: getRpc (the engine)
     * not ported: getDcContext (one account)
     * not ported: setDcContext (one account)
     * not ported: getEventCenter (Engine.events)
     * not ported: getNotificationCenter (MessageNotifier)
     * not ported: onCreate (Application's own)
     * not ported: onAvailable (ChatLife)
     * not ported: onCapabilitiesChanged (it only logs)
     * not ported: onLinkPropertiesChanged (it only logs)
     * not ported: onReceive (the old CONNECTIVITY_ACTION receiver)
     * not ported: registerReceiver (the old CONNECTIVITY_ACTION receiver)
     * not ported: onTerminate (never called on a phone)
     * not ported: getJobManager (no background jobs)
     * not ported: initializeLogging (nothing is logged)
     * not ported: initializeJobManager (no background jobs)
     */
    fun onBlockedStatusChanged(network: android.net.Network, blocked: Boolean) {
        Log.i("DeltaChat", "++++++++++++++++++ NetworkCallback.onBlockedStatusChanged(" + blocked + ") #" + debugOnBlockedStatusChangedCount++)
        if (!blocked && _ready.value && engine.running) {
            scope.launch { runCatching { engine.call("maybe_network") } }
        }
    }

    /** The relays the profile receives through, the one it sends through first. */
    suspend fun relays(): List<String> {
        if (!_ready.value) return emptyList()
        return runCatching {
            engine.call("list_transports", account).jsonArray.mapNotNull { (it as? JsonObject)?.get("addr")?.jsonPrimitive?.contentOrNull?.substringAfter('@') }
        }.getOrDefault(emptyList())
    }

    /**
     * Keeps the relays alive over the years, once a day: the list of
     * public relays is read again each week; a relay of the profile that
     * has not answered for three days while another one did is let
     * go (the engine then sends through another), and in automatic mode
     * the profile always keeps two, the newcomer being the known relay
     * that answers fastest.
     */
    suspend fun tend() = withContext(Dispatchers.IO) { tending.withLock { tendNow() } }

    private val tending = Mutex()

    private suspend fun tendNow() {
        if (!_ready.value) return
        val state = health.load()
        if (System.currentTimeMillis() - state.checkedAt < 20 * 60 * 60 * 1000L) return
        Relays.refresh(context)
        val transports = runCatching {
            engine.call("list_transports", account).jsonArray.mapNotNull { (it as? JsonObject)?.get("addr")?.jsonPrimitive?.contentOrNull }
        }.getOrDefault(emptyList())
        val answers = transports.associate { addr -> addr.substringAfter('@') to Relays.answerTime(addr.substringAfter('@')) }
        // A silent day counts against a relay only when the network was
        // working: another of them, or a known relay, answered that day.
        val networkWorked = answers.values.any { it != null } ||
            Relays.known(context).filter { it !in answers.keys }.take(3).any { Relays.answerTime(it) != null }
        if (!networkWorked) return
        val fails = answers.mapValues { (host, time) -> if (time == null) (state.fails[host] ?: 0) + 1 else 0 }
        // Written now: adding a relay below may take minutes.
        health.save(RelayHealth(System.currentTimeMillis(), fails))
        val alive = transports.toMutableList()
        transports.filter { (fails[it.substringAfter('@')] ?: 0) >= 3 }.forEach { addr ->
            if (alive.size > 1 && runCatching { engine.call("delete_transport", account, addr) }.isSuccess) alive -= addr
        }
        if (settings.current.relay.isBlank() && alive.size < 2) {
            val have = alive.map { it.substringAfter('@') }.toSet()
            val ranked = coroutineScope {
                Relays.known(context).filter { it !in have }.map { host -> async { host to Relays.answerTime(host) } }
                    .mapNotNull { it.await().let { (h, t) -> t?.let { h to it } } }.sortedBy { it.second }.map { it.first }
            }
            for (host in ranked.take(3)) {
                val ok = runCatching { engine.call("add_transport_from_qr", account, "dcaccount:$host") }
                if (ok.isSuccess) break
            }
        }
        _changes.value++
    }

    /**
     * Two relays at most: the one the profile sends through and one backup.
     * Every message comes to each relay of the profile and the engine keeps
     * a connection open to each, renewed every five minutes: more relays are
     * more of the phone's radio woken for the same messages. The engine's
     * own additions (up to three) are turned off; removed relays are told to
     * the contacts by the engine, who then stop writing there.
     */
    private suspend fun trimRelays() = withContext(Dispatchers.IO) {
        tending.withLock {
            runCatching { engine.call("set_config", account, "autorelay", "0") }
            val transports = runCatching {
                engine.call("list_transports", account).jsonArray.mapNotNull { (it as? JsonObject)?.get("addr")?.jsonPrimitive?.contentOrNull }
            }.getOrDefault(emptyList())
            if (transports.size <= MAX_RELAYS) return@withLock
            // Core 2.66 removed the "configured_addr" config: the sending address is get_primary_self_addr,
            // "SELECT addr FROM transports ORDER BY id LIMIT 1" (chatmail core src/config.rs,
            // https://github.com/chatmail/core/blob/v2.66.0/src/config.rs); list_transports reads the same
            // table without ORDER BY (src/configure.rs, https://github.com/chatmail/core/blob/v2.66.0/src/configure.rs).
            val sending = transports.firstOrNull()
            // The backup kept: the one answering fastest now, else the first listed.
            val backups = transports.filter { it != sending }
            val times = coroutineScope { backups.map { addr -> async { addr to Relays.answerTime(addr.substringAfter('@')) } }.map { it.await() } }
            val keep = setOfNotNull(sending) +
                (times.filter { it.second != null }.minByOrNull { it.second!! }?.first ?: backups.first())
            transports.filter { it !in keep }.forEach { addr -> runCatching { engine.call("delete_transport", account, addr) } }
            _changes.value++
        }
    }

    private val health = HealthFile(File(context.filesDir, "relay-health.json"), json)

    /**
     * Forgets the chat side of messages no longer in Android's store
     * (deleted here), before their number is given to another message.
     */
    suspend fun prune() = withContext(Dispatchers.IO) {
        val gone = _refs.value.filter { (_, r) ->
            val uri = Uri.parse(if (r.mms) "content://mms/${r.id}" else "content://sms/${r.id}")
            runCatching { context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { it.count == 0 } }.getOrNull() ?: false
        }.keys
        if (gone.isEmpty()) return@withContext
        publish(_refs.value - gone)
        runCatching { refStore.remove(gone) }
    }

    /** The relays' meeting points for calls (TURN), as the engine gives them, in WebRTC's JSON. */
    /** Throws [RpcException] with the engine's own words when they cannot be read: no call goes on without them. */
    suspend fun iceServers(): String {
        if (!start()) throw RpcException(statusDetail.value ?: "The chat is not connected.")
        return engine.call("ice_servers", account).jsonPrimitive.content
    }

    /** Calls [phone] with our [offer]; the call's id. Throws [RpcException] with the engine's own words when it cannot go. */
    suspend fun placeCall(phone: String, offer: String, video: Boolean): Int {
        val link = linkFor(phone) ?: throw RpcException("No encrypted chat with this number.")
        if (!start()) throw RpcException(statusDetail.value ?: "The chat is not connected.")
        return engine.call("place_outgoing_call", account, link.chatId, offer, video).jsonPrimitive.int
    }

    /** Sends our answer to the call [msgId]. Throws [RpcException] with the engine's own words when it cannot. */
    suspend fun acceptCall(msgId: Int, answer: String) {
        if (!start()) throw RpcException(statusDetail.value ?: "The chat is not connected.")
        engine.call("accept_incoming_call", account, msgId, answer)
    }

    suspend fun endCall(msgId: Int) {
        if (!start()) return
        runCatching { engine.call("end_call", account, msgId) }
    }

    /** One more relay for the profile, chosen by hand. */
    suspend fun addRelay(host: String): Boolean {
        if (!start()) return false
        return runCatching { engine.call("add_transport_from_qr", account, "dcaccount:$host") }.isSuccess.also { if (it) _changes.value++ }
    }

    fun stop() {
        ChatLife.unwatchNetwork()
        engine.stop()
        _ready.value = false
        _connectivity.value = 0
    }

    /** The proven chat of [phone], or null: then SMS. */
    fun linkFor(phone: String): ChatLink? = _links.value[key(phone)]?.takeIf { it.proven && it.chatId > 0 }

    /**
     * How the chat with [phone] is protected, as the engine tells it: both
     * keys' fingerprints, to compare on the two phones, and the relays.
     */
    suspend fun encryptionInfo(phone: String): EncryptionInfo? {
        val link = linkFor(phone) ?: return null
        return runCatching {
            val contact = engine.call("get_chat_contacts", account, link.chatId).jsonArray.map { it.jsonPrimitive.int }.first { it != SELF }
            EncryptionInfo.parse(engine.call("get_contact_encryption_info", account, contact).jsonPrimitive.content)
        }.getOrNull()
    }

    /**
     * The user's own card for the people of the chat: the engine carries the
     * name, the photo and the status with the messages, end-to-end encrypted.
     * Null and empty take them back.
     */
    suspend fun shareCard(name: String?, avatar: String?, status: String) {
        if (!start()) return
        runCatching {
            engine.call("set_config", account, "displayname", name)
            engine.call("set_config", account, "selfavatar", avatar)
            engine.call("set_config", account, "selfstatus", status)
        }
    }

    /** What a proven person shares of themselves: the name they chose, their photo's file, their status. */
    suspend fun cardOf(phone: String): SharedCard? {
        val link = linkFor(phone) ?: return null
        if (!start()) return null
        return runCatching {
            val contact = engine.call("get_chat_contacts", account, link.chatId).jsonArray.map { it.jsonPrimitive.int }.first { it != SELF }
            val o = engine.call("get_contact", account, contact).jsonObject
            SharedCard(
                name = o["authName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                photo = o["profileImage"]?.jsonPrimitive?.contentOrNull,
                status = o["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }.getOrNull()
    }

    /** Every member proven: the group goes over the encrypted chat. */
    fun groupReady(phones: List<String>): Boolean = phones.size > 1 && phones.all { linkFor(it) != null }

    /** The chat of one number or of a group, made for the group the first time. */
    private suspend fun chatOf(phones: List<String>): Int? {
        if (phones.size == 1) return linkFor(phones[0])?.chatId
        if (!groupReady(phones)) return null
        val kept = _groups.value[groupKey(phones)]
        // A group whose members were not all added (a failure midway) is finished, never made a second time.
        if (kept != null && kept.complete) return kept.chatId
        return runCatching {
            val named = runCatching { Telephony.Threads.getOrCreateThreadId(context, phones.toSet()) }.getOrNull()?.let { settings.current.groupNames[it] }
            // Saved before its members are added: a failure midway leaves this group to finish, not an orphan chat.
            val chat = kept?.chatId ?: engine.call("create_group_chat", account, named ?: DEFAULT_GROUP_NAME, false).jsonPrimitive.int
                .also { saveGroup(ChatGroup(it, phones, complete = false)) }
            phones.forEach { phone ->
                val one = linkFor(phone)!!.chatId
                val contact = engine.call("get_chat_contacts", account, one).jsonArray.map { it.jsonPrimitive.int }.first { it != SELF }
                engine.call("add_contact_to_chat", account, chat, contact)
            }
            saveGroup((_groups.value[groupKey(phones)] ?: ChatGroup(chat, phones)).copy(complete = true))
            chat
        }.getOrNull()
    }

    /**
     * A group someone else made: known when each of its other members is a
     * proven number, so its messages join that group's conversation.
     */
    /**
     * A chat of one person whose keys were just checked by an invite (theirs
     * joined by us, or ours joined by them), with no number bound: kept under
     * their chat address with the name they chose. Called only at the end of
     * such a handshake, never for someone merely writing. Their address.
     */
    private suspend fun bindNoNumber(chat: Int, contactId: Int?): String? = runCatching {
        val id = contactId ?: engine.call("get_chat_contacts", account, chat).jsonArray.map { it.jsonPrimitive.int }.single { it != SELF }
        val contact = engine.call("get_contact", account, id).jsonObject
        val address = contact["address"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
        val name = contact["displayName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != address }.orEmpty()
        // Kept under the address the conversation was opened with (a person with
        // several relays has several addresses): one conversation per person.
        val kept = _links.value.values.firstOrNull { '@' in it.phone && it.chatId == chat }?.phone ?: address
        _links.value.values.filter { '@' in it.phone && it.chatId == chat && it.phone != kept }.forEach { drop(it.phone) }
        save(kept) { (it ?: ChatLink(kept)).copy(address = address, chatId = chat, proven = true, myNonce = "", name = name.ifBlank { it?.name.orEmpty() }) }
        kept
    }.getOrNull()

    private suspend fun adopt(chat: Int): ChatGroup? = runCatching {
        val contacts = engine.call("get_chat_contacts", account, chat).jsonArray.map { it.jsonPrimitive.int }.filter { it != SELF }
        val phones = contacts.map { id ->
            val address = engine.call("get_contact", account, id).jsonObject["address"]?.jsonPrimitive?.contentOrNull
            _links.value.values.firstOrNull { it.proven && it.address == address }?.phone ?: return@runCatching null
        }
        if (phones.size < 2) null else ChatGroup(chat, phones).also(::saveGroup)
    }.getOrNull()

    /**
     * Asks [phone] whether it has SMS too, at most once a month (unless
     * [force]d): a data SMS with our invite and a fresh nonce. A phone
     * without SMS drops it unseen.
     */
    suspend fun hello(phone: String, force: Boolean = false) {
        if (!enabled || T9.clean(phone).count(Char::isDigit) < 7) return
        val known = _links.value[key(phone)]
        if (known?.proven == true && !force) return
        if (!force && known != null && System.currentTimeMillis() - known.askedAt < ASK_AGAIN_MS) return
        if (!start()) return
        val nonce = ByteArray(Hello.NONCE_BYTES).also(random::nextBytes)
        val link = runCatching { engine.call("get_chat_securejoin_qr_code", account, null).jsonPrimitive.content }.getOrNull() ?: return
        val hello = Hello.fromLink(link, nonce) ?: return
        // Saved, to be asked again only a month later, once the radio says it left (sentIntent, RESULT_OK).
        val sent = SendStatusReceiver.sent(context, INVITE_SENT_WAIT_MS) { sentIntent ->
            context.getSystemService(SmsManager::class.java).sendDataMessage(phone, null, PORT, hello.encode(), sentIntent, null)
        }
        if (sent) save(phone) { (it ?: ChatLink(phone)).copy(myNonce = hex(nonce), askedAt = System.currentTimeMillis()) }
    }

    /** An invite from [from]: joined, and its nonce sent back over the chat as proof. */
    suspend fun onHello(from: String, hello: Hello) {
        if (!enabled) return
        val known = _links.value[key(from)]
        // A stranger's invite is ignored (Signal's message requests, InviteGate): nothing started, nothing sent.
        if (!withContext(Dispatchers.IO) { invitedBy(from, known) }) return
        if (!start()) return
        // The key exchange takes a few round trips over the relay.
        ChatLife.hold(2 * 60 * 1000L)
        val chat = runCatching { engine.call("secure_join", account, hello.link()).jsonPrimitive.int }.getOrNull() ?: return
        // The proof waits until the keys are exchanged: relays take only encrypted mail.
        proofs[chat] = hello.nonce
        if (known?.proven == true) {
            // An SMS sender can be faked: a proven number is not touched by an
            // invite alone, whether its address is the known one or another (an
            // equal address can be sent by anyone too, and the join may have
            // made a chat of its own). Our own nonce goes to the number; whoever
            // really holds it proves it, and only then does the chat change.
            answer(from, known)
            return
        }
        save(from) { (it ?: ChatLink(from)).copy(address = hello.address, chatId = chat) }
        // Our own invite back, so they can prove this side too.
        if (known == null || known.myNonce.isEmpty()) answer(from, known)
    }

    /**
     * One event to its observer, inside try/catch: under some circumstances a handler fails, and one that
     * does must not stop the next. Delta Chat's sendToObservers wraps each observer.handleEvent(event) so:
     * https://github.com/deltachat/deltachat-android/blob/main/src/main/java/org/thoughtcrime/securesms/connect/DcEventCenter.java#handleEvent
     * Only the event's kind and the error's class are logged (a message may carry addresses).
     * not ported: sendToObservers (its observer lists, only its try/catch is taken, below)
     * not ported: addObserver (one observer, the flow)
     * not ported: addMultiAccountObserver (one account)
     * not ported: removeObserver (one observer)
     * not ported: removeObservers (one observer)
     * not ported: sendToMultiAccountObservers (one account)
     * not ported: sendToCurrentAccountObservers (one account)
     * not ported: runOnMain (the observer runs on the scope's thread)
     * not ported: captureNextError (no toast to hold back)
     * not ported: endCaptureNextError (no toast to hold back)
     * not ported: handleLogging (nothing the engine says is logged, it may carry addresses)
     * (handleError is ported below, for ErrorSelfNotInGroup)
     */
    private suspend fun handleEvent(event: ChatEvent) {
        try {
            onEvent(event)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error calling observer.handleEvent() " + event.kind + " " + e.javaClass.simpleName)
        }
    }

    /**
     * An error the user is told of, only while SMS is on screen (Delta Chat shows the toast only when its
     * ForegroundDetector says the app is in the foreground). The engine's own text is never shown: the words are ours,
     * as Delta Chat's are its own string (R.string.group_self_not_in_group), one short line.
     * https://github.com/deltachat/deltachat-android/blob/main/src/main/java/org/thoughtcrime/securesms/connect/DcEventCenter.java#handleError
     * (its string argument, the engine's text, is only logged there: not taken, it may carry addresses)
     */
    private fun handleError(event: String) {
        var toastString: String? = null
        if (event == "ErrorSelfNotInGroup") {
            toastString = "You are no longer in this group"
        }
        if (toastString != null && ChatLife.isShown) {
            val shown: String = toastString
            Handler(Looper.getMainLooper()).post { Toast.makeText(context, shown, Toast.LENGTH_LONG).show() }
        }
    }

    /**
     * The old messages processed before the events, and again whenever events were lost: the chatmail client
     * (Client.run_until) starts the I/O, then processes the messages that came while it was away, then loops
     * over the events. Each fresh message of the engine (get_fresh_msgs, the replacement of the deprecated
     * get_next_msgs) goes to _on_new_msg, here the handler of IncomingMsg, which skips our own messages as the
     * client skips SpecialContactId.SELF and DEVICE, and the ones already kept.
     * https://github.com/chatmail/core/blob/v2.66.0/deltachat-rpc-client/src/deltachat_rpc_client/client.py#_process_messages
     * not ported: _handle_info_msg (a bot's commands)
     * not ported: get_snapshot (the handler reads the message)
     * not ported: mark_seen (the open conversation marks them seen, markSeen)
     */
    private suspend fun _process_messages() {
        val _should_process_messages = enabled && _ready.value
        if (_should_process_messages) {
            for (message in engine.call("get_fresh_msgs", account).jsonArray) {
                val snapshot = ChatEvent(account, "IncomingMsg", buildJsonObject { put("msgId", message.jsonPrimitive.int) })
                _on_new_msg(snapshot)
            }
        }
    }

    private suspend fun _on_new_msg(snapshot: ChatEvent) = handleEvent(snapshot)

    /** Whether the invite of [from] is acted on: InviteGate, with Android's contacts and the messages sent. */
    private fun invitedBy(from: String, known: ChatLink?): Boolean {
        return InviteGate.accepted(
            asked = InviteGate.asked(known),
            contact = { ContactLookup.isContact(context, from) }, sent = { InviteGate.sentTo(context, from) },
            // BlockedNumberContract: this app may read the blocked numbers as the default SMS app.
            blocked = { runCatching { BlockedNumberContract.isBlocked(context, from) }.getOrDefault(false) }
        )
    }

    /** Our invite back to [from], at most once a day per number. */
    private suspend fun answer(from: String, known: ChatLink?) {
        if (InviteGate.mayAnswer(known, System.currentTimeMillis())) hello(from, force = true)
    }

    /** Our invite link, for the Contacts app to hand over in person (phones touched); null when the chat is off. */
    suspend fun inviteLink(): String? {
        if (!enabled || !start()) return null
        return runCatching { engine.call("get_chat_securejoin_qr_code", account, null).jsonPrimitive.content }.getOrNull()
    }

    /**
     * An invite link or code from someone, with no number involved: joined,
     * and once the keys are exchanged (and checked: the link carries the
     * key's fingerprint) the person has a conversation of their own, under
     * their chat address. Their address, or null when it cannot be joined.
     */
    suspend fun joinByLink(link: String): String? {
        if (!enabled) return null
        // Rebuilt from its checked parts: nothing else in the link reaches the engine.
        val hello = Hello.fromLink(link.trim(), ByteArray(Hello.NONCE_BYTES)) ?: return null
        if (!start()) return null
        val chat = runCatching { engine.call("secure_join", account, hello.link()).jsonPrimitive.int }.getOrNull() ?: return null
        noNumber[chat] = System.currentTimeMillis()
        // A conversation at once, so the user can write while the keys are exchanged.
        save(hello.address) { (it ?: ChatLink(hello.address)).copy(address = hello.address, chatId = chat, proven = it?.proven == true) }
        return hello.address
    }

    /** The name a person without a number goes by, or null. */
    fun nameFor(address: String): String? = if ('@' !in address) null else _links.value[key(address)]?.name?.takeIf { it.isNotBlank() }

    /**
     * An invite received in person: the phones touched and the user saved the
     * card in the Contacts app. Joined, and [phone] bound to that chat once the
     * keys are exchanged, proven as by an SMS. A number proven to someone else
     * stays theirs: it changes only through the SMS proof.
     */
    suspend fun joinInPerson(link: String, phone: String): Boolean {
        if (!enabled || T9.clean(phone).count(Char::isDigit) < 7) return false
        // Rebuilt from its checked parts: nothing in the card adds to the link the engine joins.
        val hello = Hello.fromLink(link, ByteArray(Hello.NONCE_BYTES)) ?: return false
        val known = _links.value[key(phone)]
        if (known?.proven == true && known.address != hello.address) return false
        if (!start()) return false
        val chat = runCatching { engine.call("secure_join", account, hello.link()).jsonPrimitive.int }.getOrNull() ?: return false
        inPerson[chat] = phone
        return true
    }

    private suspend fun onEvent(event: ChatEvent) {
        val msgId = event.data["msgId"]?.jsonPrimitive?.intOrNull
        when (event.kind) {
            "IncomingMsg" -> if (msgId != null) onIncoming(msgId)
            "SecurejoinJoinerProgress" -> {
                val progress = event.data["progress"]?.jsonPrimitive?.intOrNull ?: 0
                val contact = event.data["contactId"]?.jsonPrimitive?.intOrNull
                if (progress >= 400 && contact != null) {
                    val chat = runCatching { engine.call("get_chat_id_by_contact_id", account, contact).jsonPrimitive.intOrNull }.getOrNull()
                    val nonce = chat?.let { proofs.remove(it) }
                    if (nonce != null) runCatching { engine.call("misc_send_text_message", account, chat, Hello.proofText(nonce)) }
                    // Joined by a link with no number: the keys are checked, the chat theirs.
                    if (progress >= 1000 && chat != null && noNumber.remove(chat) != null) bindNoNumber(chat, contact)
                    // Met in person: the number is theirs, and the Contacts app may say so.
                    val phone = if (progress >= 1000) chat?.let { inPerson.remove(it) } else null
                    if (phone != null && chat != null) {
                        val address = runCatching { engine.call("get_contact", account, contact).jsonObject["address"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                        if (address != null) {
                            save(phone) { (it ?: ChatLink(phone)).copy(address = address, chatId = chat, proven = true, myNonce = "") }
                            withContext(Dispatchers.IO) { ContactsCards.verified(context, phone, true) }
                        }
                    }
                }
            }
            // Someone joined our invite (our code or link, no number): the keys are checked.
            "SecurejoinInviterProgress" -> {
                val progress = event.data["progress"]?.jsonPrimitive?.intOrNull ?: 0
                val contact = event.data["contactId"]?.jsonPrimitive?.intOrNull
                if (progress >= 1000 && contact != null) {
                    val chat = runCatching { engine.call("get_chat_id_by_contact_id", account, contact).jsonPrimitive.intOrNull }.getOrNull()
                    // Not when a number's proof by SMS is under way for this chat: that one binds the number.
                    // A number's proof follows its join within seconds: kept by address only if none came.
                    if (chat != null) scope.launch {
                        kotlinx.coroutines.delay(15_000)
                        if (_links.value.values.none { it.chatId == chat && it.proven }) { bindNoNumber(chat, contact); _changes.value++ }
                    }
                }
            }
            "MsgDelivered", "MsgFailed" -> if (msgId != null) {
                _outgoing.update { it - msgId }
                val ref = _refs.value[msgId]
                if (ref != null) {
                    mark(ref, failed = event.kind == "MsgFailed")
                    // Sent, its media is in Android's store: the engine's copy goes.
                    if (ref.mms && event.kind == "MsgDelivered") runCatching { engine.call("get_message", account, msgId).jsonObject["file"]?.jsonPrimitive?.contentOrNull?.let { f -> File(f).delete() } }
                }
                // Why it failed, in the engine's words: the message's error field (jsonrpc Message.error).
                if (event.kind == "MsgFailed") {
                    runCatching { engine.call("get_message", account, msgId).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                        ?.takeIf { it.isNotBlank() }?.let { failures[msgId] = it.take(300) }
                }
            }
            // DC_EVENT_CONNECTIVITY_CHANGED: the words in Settings follow (DcHelper.getConnectivitySummary).
            "ConnectivityChanged" -> if (_ready.value) _status.value = getConnectivitySummary("Connected")
            // DC_EVENT_ERROR_SELF_NOT_IN_GROUP: DcEventCenter.handleError tells the user, who is then no longer in
            // the group (the groups are read again, so the conversation stops sending).
            "ErrorSelfNotInGroup" -> {
                handleError(event.kind)
                _groups.value.values.forEach { syncGroup(it) }
            }
            // Events were pushed out of a queue: the fresh messages are read again from the engine's database.
            Engine.OVERFLOW -> _process_messages()
            "MsgRead" -> if (msgId != null) _refs.value[msgId]?.let { saveRef(msgId, it.copy(seen = true)) }
            // Edited or pinned on the other side, or a vanishing message gone.
            "MsgsChanged" -> if (msgId != null) _refs.value[msgId]?.let { refresh(msgId, it) }
            "MsgDeleted" -> if (msgId != null) _refs.value[msgId]?.let { forget(msgId, it) }
            // Calls: the engine's fields here are in snake case.
            "IncomingCall" -> {
                val id = event.data["msg_id"]?.jsonPrimitive?.intOrNull
                val chat = event.data["chat_id"]?.jsonPrimitive?.intOrNull
                val offer = event.data["place_call_info"]?.jsonPrimitive?.contentOrNull
                val video = event.data["has_video"]?.jsonPrimitive?.booleanOrNull == true
                // Only from a proven number: the call shows who it is.
                val phone = _links.value.values.firstOrNull { it.proven && it.chatId == chat }?.phone
                if (id != null && offer != null && phone != null) _calls.tryEmit(CallSignal.Incoming(id, phone, offer, video))
            }
            "OutgoingCallAccepted" -> {
                val id = event.data["msg_id"]?.jsonPrimitive?.intOrNull
                val answer = event.data["accept_call_info"]?.jsonPrimitive?.contentOrNull
                if (id != null && answer != null) _calls.tryEmit(CallSignal.Accepted(id, answer))
            }
            "IncomingCallAccepted" -> {
                val id = event.data["msg_id"]?.jsonPrimitive?.intOrNull
                if (id != null && event.data["from_this_device"]?.jsonPrimitive?.booleanOrNull != true) _calls.tryEmit(CallSignal.TakenElsewhere(id))
            }
            "CallEnded" -> {
                event.data["msg_id"]?.jsonPrimitive?.intOrNull?.let { _calls.tryEmit(CallSignal.Ended(it)) }
            }
            // A group renamed by one of its members: the name here follows.
            "ChatModified" -> event.data["chatId"]?.jsonPrimitive?.intOrNull?.let { chat ->
                val group = _groups.value.values.firstOrNull { it.chatId == chat } ?: return@let
                // Members added, taken out, or the user taken out by another: the group follows.
                syncGroup(group)
                val name = runCatching { engine.call("get_basic_chat_info", account, chat).jsonObject["name"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                if (!name.isNullOrBlank() && name != DEFAULT_GROUP_NAME) {
                    val thread = runCatching { Telephony.Threads.getOrCreateThreadId(context, group.phones.toSet()) }.getOrNull() ?: return@let
                    if (settings.current.groupNames[thread] != name) settings.update { it.copy(groupNames = it.groupNames + (thread to name)) }
                }
            }
            "ChatEphemeralTimerModified" -> {
                val chat = event.data["chatId"]?.jsonPrimitive?.intOrNull
                val timer = event.data["timer"]?.jsonPrimitive?.intOrNull
                if (chat != null && timer != null) timers[chat] = timer
            }
            "ReactionsChanged", "IncomingReaction" -> if (msgId != null) readReactions(msgId)
            // Someone else's location moved (our own set_location raises it with the user as contact): only the cards read again.
            "LocationChanged" -> if (event.data["contactId"]?.jsonPrimitive?.intOrNull != SELF) _locations.value++
        }
        // Only what a screen shows: the engine's own logs and connections redrew every open conversation.
        if (event.kind in SHOWN) _changes.value++
    }

    /**
     * A message in: a proof binds a number; anything else is kept in
     * Android's store with the number's conversation and shown as usual.
     */
    private suspend fun onIncoming(msgId: Int) { incoming.withLock {
        // The same message may come by its event and by the catch-up: once kept, it is not kept again.
        if (_refs.value.containsKey(msgId)) return@withLock
        val message = runCatching { engine.call("get_message", account, msgId).jsonObject }.getOrNull() ?: return@withLock
        // Our own message (sent here or on another device of ours) is not an incoming one.
        if (message["fromId"]?.jsonPrimitive?.intOrNull == SELF) return@withLock
        // Nothing of a blocked number is answered, kept or shown, as InviteGate refuses its invite; a person
        // met without a number has an address, which cannot be blocked.
        val isBlocked: suspend (String) -> Boolean = { phone ->
            '@' !in phone && withContext(Dispatchers.IO) { runCatching { BlockedNumberContract.isBlocked(context, phone) }.getOrDefault(false) }
        }
        val text = message["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val chat = message["chatId"]?.jsonPrimitive?.int ?: return@withLock
        val proof = Hello.proofOf(text)
        if (proof != null) {
            // Whoever proves our nonce holds the number we sent it to.
            val from = (message["sender"] as? JsonObject)?.get("address")?.jsonPrimitive?.contentOrNull.orEmpty()
            val match = _links.value.values.firstOrNull { it.myNonce == hex(proof) } ?: return@withLock
            // A blocked number is heard no more, even to prove (Signal's RecipientUtil: a blocked recipient is never accepted).
            if (isBlocked(match.phone)) {
                runCatching { engine.call("delete_messages", account, listOf(msgId)) }
                return@withLock
            }
            save(match.phone) { it!!.copy(address = from, chatId = chat, proven = true, myNonce = "") }
            runCatching { engine.call("delete_messages", account, listOf(msgId)) }
            return@withLock
        }
        if (message["isInfo"]?.jsonPrimitive?.booleanOrNull == true) return@withLock
        val file = message["file"]?.jsonPrimitive?.contentOrNull
        val mime = message["fileMime"]?.jsonPrimitive?.contentOrNull ?: "application/octet-stream"
        // A number bound to the chat wins over the same person kept by their address.
        val link = _links.value.values.filter { it.proven && it.chatId == chat }.minByOrNull { if ('@' in it.phone) 1 else 0 }
        // Nothing of a blocked number is kept or shown: no message, no notification (Signal's RecipientUtil).
        if (link != null && isBlocked(link.phone)) {
            runCatching { engine.call("delete_messages", account, listOf(msgId)) }
            return@withLock
        }
        val stored = (if (link != null) withContext(Dispatchers.IO) {
            if (file != null) {
                val data = File(file).takeIf { it.canRead() } ?: return@withContext null
                MmsStore.saveReceivedParts(context, link.phone, text, mime, data)?.let { RichRef(true, it.second, chat = chat) to it.first }
            } else {
                SmsStore.saveReceived(context, link.phone, text)?.let { RichRef(false, it.second, chat = chat) to it.first }
            }
        } else {
            // A group: kept as a group message from its sender, to the others.
            val group = _groups.value.values.firstOrNull { it.chatId == chat } ?: adopt(chat) ?: return@withLock
            val from = (message["sender"] as? JsonObject)?.get("address")?.jsonPrimitive?.contentOrNull
            val sender = _links.value.values.firstOrNull { it.proven && it.address == from }?.phone ?: return@withLock
            if (isBlocked(sender)) {
                runCatching { engine.call("delete_messages", account, listOf(msgId)) }
                return@withLock
            }
            val others = group.phones.filter { key(it) != key(sender) }
            withContext(Dispatchers.IO) {
                val data = file?.let { File(it).takeIf { f -> f.canRead() } }
                MmsStore.saveReceivedParts(context, sender, text, if (data != null) mime else null, data, others)?.let { RichRef(true, it.second, chat = chat) to it.first }
            }
        }) ?: return@withLock
        saveRef(msgId, stored.first)
        // Kept in Android's store now, the media need not stay twice on the phone.
        if (file != null) runCatching { File(file).delete() }
        MessageNotifier(context).show(stored.second)
    } }

    private fun mark(ref: RichRef, failed: Boolean) {
        if (ref.mms) {
            MmsStore.setBox(context, Uri.parse("content://mms/${ref.id}"), if (failed) Telephony.Mms.MESSAGE_BOX_FAILED else Telephony.Mms.MESSAGE_BOX_SENT)
        } else {
            SmsSender.mark(context, Uri.parse("content://sms/${ref.id}"), if (failed) Telephony.Sms.MESSAGE_TYPE_FAILED else Telephony.Sms.MESSAGE_TYPE_SENT)
        }
    }

    /**
     * The default timer for new chats, applied once, at the first message the user sends in a one-to-one
     * chat whose timer is 0 and that holds no message from a person yet (system messages do not count).
     * Never on a chat with messages, never over a timer the user set, never fails the send.
     * Signal-Android, RecipientUtil.setAndSendUniversalExpireTimerIfNecessary, which sets the universal
     * timer when the thread is new and the recipient's own timer is 0
     * (https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/recipients/RecipientUtil.java);
     * the chat's messages from jsonrpc get_message_ids and get_message (isInfo), the timer from
     * get_chat_ephemeral_timer and set_chat_ephemeral_timer
     * (https://github.com/chatmail/core/blob/v2.66.0/deltachat-jsonrpc/src/api.rs).
     */
    private suspend fun applyDefaultTimer(chatId: Int) {
        val seconds = settings.current.vanishDefault
        if (seconds <= 0) return
        runCatching {
            if (engine.call("get_chat_ephemeral_timer", account, chatId).jsonPrimitive.int != 0) return@runCatching
            val ids = engine.call("get_message_ids", account, chatId, false, false).jsonArray.map { it.jsonPrimitive.int }
            val spoken = ids.any { id ->
                engine.call("get_message", account, id).jsonObject["isInfo"]?.jsonPrimitive?.booleanOrNull != true
            }
            if (spoken) return@runCatching
            engine.call("set_chat_ephemeral_timer", account, chatId, seconds)
            timers[chatId] = seconds
            _changes.value++
        }
    }

    /**
     * Sends over the chat, the text and each attachment in full quality,
     * each kept in Android's store as going out; the chat's reports turn
     * it sent, read or failed.
     */
    suspend fun send(phones: List<String>, text: String, attachments: List<Attachment>, quote: String?, wire: String? = null): Boolean {
        // A group the user left sends nothing (Delta Chat's chat that can no longer send); [wire] is the
        // words as the others must read them (their mentions), [text] as kept here.
        if (groupOf(phones)?.left == true) return false
        if (phones.isEmpty() || (phones.size == 1 && linkFor(phones[0]) == null) || (phones.size > 1 && !groupReady(phones))) return false
        if (!start()) return false
        val chatId = chatOf(phones) ?: return false
        val phone = phones[0]
        if (phones.size == 1) applyDefaultTimer(chatId)
        // Each attachment alone: one that cannot be copied in or sent is skipped and the others still go, so a part
        // that went is never lost with the rest (the caller sends nothing again by SMS). True only when all went.
        var wentAll = true
        return runCatching {
            if (attachments.isEmpty()) {
                val id = engine.call("send_msg", account, chatId, mapOf("text" to (wire ?: text), "quotedText" to quote)).jsonPrimitive.int
                _outgoing.update { it + id }
                if (phones.size == 1) {
                    SmsStore.saveSending(context, phone, text)?.let { saveRef(id, withExpiry(id, RichRef(false, it, mine = true, chat = chatId))) }
                } else {
                    MmsStore.saveSendingParts(context, phones, text, null, null)?.let { saveRef(id, withExpiry(id, RichRef(true, it, mine = true, chat = chatId))) }
                }
            } else {
                // The text and the quote ride on the first attachment that goes.
                var first = true
                attachments.forEach { a ->
                    val copy = copyIn(a)
                    if (copy == null) {
                        wentAll = false
                        return@forEach
                    }
                    val went = runCatching {
                        val viewtype = when {
                            ContentType.isImageType(a.contentType) -> "Image"
                            ContentType.isVideoType(a.contentType) -> "Video"
                            a.contentType.contains("vcard") -> "Vcard"
                            // Recorded in the composer: a voice message; any other sound stays audio.
                            ContentType.isAudioType(a.contentType) -> if (copy.name.startsWith("voice-")) "Voice" else "Audio"
                            else -> "File"
                        }
                        val caption = if (first) text else ""
                        val sentCaption = if (first) (wire ?: text) else ""
                        val id = engine.call(
                            "send_msg", account, chatId,
                            mapOf("text" to sentCaption.ifBlank { null }, "file" to copy.path, "viewtype" to viewtype, "quotedText" to if (first) quote else null)
                        ).jsonPrimitive.int
                        first = false
                        _outgoing.update { it + id }
                        MmsStore.saveSendingParts(context, phones, caption, a.contentType, copy)?.let { saveRef(id, withExpiry(id, RichRef(true, it, mine = true, chat = chatId))) }
                    }.isSuccess
                    if (!went) wentAll = false
                    // The engine keeps its own copy.
                    copy.parentFile?.deleteRecursively()
                }
            }
            _changes.value++
            wentAll
        }.getOrDefault(false)
    }

    /**
     * The read receipts switch given to a running engine; a stopped one takes it at its next start.
     * Delta Chat Android, preferences/ChatsPreferenceFragment.java ReadReceiptToggleListener
     * (set_config "mdns_enabled"); the call is deltachat-jsonrpc api.rs set_config.
     */
    fun applyReadReceipts(on: Boolean) {
        if (!_ready.value || !engine.running) return
        scope.launch { runCatching { engine.call("set_config", account, ReadReceipts.KEY, ReadReceipts.value(on)) } }
    }

    private val _locations = MutableStateFlow(0)

    /** Bumped when another person's location changed (the engine's LocationChanged event, jsonrpc types/events.rs v2.62.0). */
    val locations: StateFlow<Int> = _locations.asStateFlow()

    /** The chat a conversation goes over when it does: one proven number, or a group of them (as markSeen finds it). */
    fun liveChat(phones: List<String>): Int? = when {
        phones.size == 1 -> linkFor(phones[0])?.chatId
        groupReady(phones) -> _groups.value[groupKey(phones)]?.chatId
        else -> null
    }

    /**
     * Shares the live location with a conversation for [seconds]: the engine keeps the period
     * (api.rs send_locations_to_chat); the end is kept here to show it. Delta Chat Android,
     * geolocation/LocationStreamingService.startSharing and DcLocationManager.shareLocation.
     */
    suspend fun shareLocation(phones: List<String>, seconds: Int): Boolean {
        if (seconds <= 0 || groupOf(phones)?.left == true) return false
        if (!start()) return false
        val chatId = chatOf(phones) ?: return false
        return runCatching {
            engine.call("send_locations_to_chat", account, chatId, seconds.toLong())
            settings.update { it.copy(liveUntil = it.liveUntil + (chatId to LiveLocation.endsAt(System.currentTimeMillis(), seconds))) }
        }.isSuccess
    }

    /** Stops the sharing with a conversation (send_locations_to_chat with 0 seconds); Delta Chat Android LocationStreamingService.stopSharing. */
    suspend fun stopLocation(phones: List<String>): Boolean {
        val chatId = liveChat(phones) ?: return false
        if (!start()) return false
        return runCatching {
            engine.call("send_locations_to_chat", account, chatId, 0L)
            settings.update { it.copy(liveUntil = it.liveUntil - chatId) }
        }.isSuccess
    }

    /**
     * A reading of the phone handed to the engine, which sends it to the chats sharing; false once
     * none shares any more (api.rs set_location). Delta Chat Android, DcLocationManager.writeDcLocationUpdateMessage
     * and LocationStreamingService.publishAndWrite.
     */
    suspend fun pushLocation(lat: Double, lon: Double, accuracy: Double): Boolean {
        // A number that cannot be a place never reaches the engine (and NaN is not JSON).
        if (!LiveLocation.valid(lat, lon) || !_ready.value) return true
        val metres = if (accuracy.isFinite() && accuracy >= 0) accuracy else 0.0
        val keep = runCatching { engine.call("set_location", lat, lon, metres).jsonPrimitive.boolean() }.getOrDefault(true)
        if (!keep && settings.current.liveUntil.isNotEmpty()) settings.update { it.copy(liveUntil = emptyMap()) }
        return keep
    }

    /**
     * Whether a sharing is still going on, asked of the engine (api.rs is_sending_locations_to_chat);
     * the ones that ended or were stopped elsewhere leave the list. Delta Chat Android, LocationStreamingService.isAnySharingActive.
     */
    suspend fun syncLive(): Boolean {
        val kept = settings.current.liveUntil
        if (kept.isEmpty() || !enabled || !start()) return false
        val now = System.currentTimeMillis()
        val live = kept.filter { (chatId, until) ->
            until > now && runCatching { engine.call("is_sending_locations_to_chat", account, chatId).jsonPrimitive.boolean() }.getOrDefault(false)
        }
        if (live != kept) settings.update { it.copy(liveUntil = live) }
        return live.isNotEmpty()
    }

    /** Every sharing stopped (api.rs stop_sending_locations), as Delta Chat Android does when the location permission is gone (LocationStreamingService.ensureRunning). */
    suspend fun stopAllLocations() {
        if (start()) runCatching { engine.call("stop_sending_locations") }
        settings.update { it.copy(liveUntil = emptyMap()) }
    }

    /** A person's latest shared point, with the name they go by in the chat. */
    data class LiveSpot(val name: String, val lat: Double, val lon: Double, val at: Long)

    /**
     * What the others of a conversation share now: the newest valid point of each, read from the
     * engine (api.rs get_locations for the chat, over the last 24 hours, the longest sharing).
     */
    suspend fun liveSpots(phones: List<String>): List<LiveSpot> {
        val chatId = liveChat(phones) ?: return emptyList()
        if (!_ready.value) return emptyList()
        val now = System.currentTimeMillis()
        return runCatching {
            val answer = engine.call("get_locations", account, chatId, null, now / 1000 - LiveLocation.WINDOW_S, 0L)
            LiveLocation.latest(answer, now).map { s ->
                val name = runCatching { engine.call("get_contact", account, s.contactId).jsonObject["displayName"]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
                LiveSpot(name.take(60), s.lat, s.lon, s.at)
            }
        }.getOrDefault(emptyList())
    }

    /** What the user has seen, so the other side gets its read receipt. */
    suspend fun markSeen(phones: List<String>) {
        val chatId = when {
            phones.size == 1 -> linkFor(phones[0])?.chatId
            groupReady(phones) -> _groups.value[groupKey(phones)]?.chatId
            else -> null
        } ?: return
        if (!start()) return
        runCatching {
            val ids = engine.call("get_message_ids", account, chatId, false, false).jsonArray.map { it.jsonPrimitive.int }
            if (ids.isNotEmpty()) engine.call("markseen_msgs", account, ids)
            // Read now: the received ones of a vanishing chat start their
            // countdown; the engine says when each one ends.
            ids.takeLast(60).forEach { id ->
                val ref = _refs.value[id] ?: return@forEach
                if (ref.vanishAt > 0 && id in expiryKnown) return@forEach
                val now = withExpiry(id, ref.copy(chat = chatId))
                if (now.vanishAt > 0 || ref.vanishAt == 0L) expiryKnown += id
                if (now != ref) saveRef(id, now)
            }
        }
    }

    /** The reaction sent (null takes it back); false when the engine refused it or does not run, for the screen to say so. */
    suspend fun react(messageId: Long, emoji: String?): Boolean {
        if (!start()) return false
        val done = runCatching { engine.call("send_reaction", account, messageId.toInt(), listOfNotNull(emoji)) }.isSuccess
        // The user's own reaction counts at once, a vote included.
        readReactions(messageId.toInt())
        _changes.value++
        return done
    }

    /** A poll shown: its votes read again from the engine, which keeps them whatever happened here. */
    suspend fun recount(mms: Boolean, id: Long) {
        val msgId = byRow[mms to id] ?: return
        if (!start()) return
        readReactions(msgId)
        _changes.value++
    }

    /** The reactions on [msgId] as the engine has them now: which, how many, and the user's own. */
    private suspend fun readReactions(msgId: Int) {
        val ref = _refs.value[msgId] ?: return
        val all = runCatching { engine.call("get_message_reactions", account, msgId).jsonObject["reactions"]?.jsonArray }
            .getOrNull()?.mapNotNull { it as? JsonObject }.orEmpty()
        val emojis = all.mapNotNull { it["emoji"]?.jsonPrimitive?.contentOrNull }
        val counts = all.mapNotNull { r -> r["emoji"]?.jsonPrimitive?.contentOrNull?.let { it to (r["count"]?.jsonPrimitive?.intOrNull ?: 1) } }.toMap()
        val mine = all.filter { it["isFromSelf"]?.jsonPrimitive?.booleanOrNull == true }.mapNotNull { it["emoji"]?.jsonPrimitive?.contentOrNull }
        saveRef(msgId, ref.copy(reactions = emojis, counts = counts, myReactions = mine))
    }

    /** A group's name, for all its members when it goes over the encrypted chat. */
    suspend fun nameGroup(phones: List<String>, name: String) {
        if (!groupReady(phones) || !start()) return
        val chat = chatOf(phones) ?: return
        runCatching { engine.call("set_chat_name", account, chat, name.take(80)) }
    }

    /** The group of these numbers, once it has a chat (the first message makes it). */
    fun groupOf(phones: List<String>): ChatGroup? = _groups.value[groupKey(phones)]

    /** The numbers of a group still in it: its people less those removed or gone. */
    fun membersOf(phones: List<String>): List<String> {
        val gone = groupOf(phones)?.gone.orEmpty().map(::key).toSet()
        return phones.filter { key(it) !in gone }
    }

    /**
     * The group's picture as the chat has it (a file of the engine's, the member's own or ours), or
     * null. Delta Chat Android's ProfileActivity reads dcChat.getProfileImage(); chatmail core
     * deltachat-jsonrpc get_full_chat_by_id, field profileImage. Shown only through the isolated decoder.
     */
    suspend fun groupPicture(phones: List<String>): String? {
        val chat = groupOf(phones)?.chatId ?: return null
        if (!start()) return null
        return runCatching {
            engine.call("get_full_chat_by_id", account, chat).jsonObject["profileImage"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /**
     * A new picture for the group, for all its members, or none (null takes it away). Delta Chat
     * Android's AvatarHelper.setGroupAvatar: the JPEG written to a file of the cache, its path handed to
     * the chat (deltachat-jsonrpc set_chat_profile_image copies it into the engine and recodes it), the
     * file deleted.
     */
    suspend fun setGroupPicture(phones: List<String>, jpeg: ByteArray?): Boolean {
        if (!groupReady(phones) || groupOf(phones)?.left == true || !start()) return false
        val chat = chatOf(phones) ?: return false
        val file = jpeg?.let {
            withContext(Dispatchers.IO) { File.createTempFile("groupavatar", ".jpg", context.cacheDir).also { f -> f.writeBytes(it) } }
        }
        return try {
            runCatching { engine.call("set_chat_profile_image", account, chat, file?.path) }.isSuccess.also { if (it) _changes.value++ }
        } finally {
            file?.delete()
        }
    }

    /**
     * Takes [phone] out of the group, for all its members. Delta Chat Android's ProfileFragment
     * (ActionMode delete: the question "Remove %1$s from group?", then dcContext.removeContactFromChat);
     * chatmail core's remove_contact_from_chat tells the others by a message of the group.
     */
    suspend fun removeMember(phones: List<String>, phone: String): Boolean {
        val group = groupOf(phones)
        if (!groupReady(phones) || group?.left == true || !start()) return false
        val chat = chatOf(phones) ?: return false
        val listed = (groupOf(phones) ?: return false).phones.firstOrNull { key(it) == key(phone) } ?: return false
        return runCatching {
            val contact = contactOf(listed) ?: return@runCatching false
            engine.call("remove_contact_from_chat", account, chat, contact)
            val now = groupOf(phones) ?: return@runCatching false
            saveGroup(now.copy(gone = (now.gone + listed).distinct()))
            _changes.value++
            true
        }.getOrDefault(false)
    }

    /**
     * The user leaves the group: the others are told and nothing more comes from it. Delta Chat
     * Android's ConversationActivity.handleLeaveGroup (removeContactFromChat of the user themselves,
     * after the question "Are you sure you want to leave?"); chatmail core's leave_group does the same.
     * The conversation stays to be read and no longer sends.
     */
    suspend fun leaveGroup(phones: List<String>): Boolean {
        if (!groupReady(phones) || !start()) return false
        val chat = chatOf(phones) ?: return false
        return runCatching {
            engine.call("leave_group", account, chat)
            val now = groupOf(phones) ?: return@runCatching false
            saveGroup(now.copy(left = true))
            _changes.value++
            true
        }.getOrDefault(false)
    }

    /** The engine's id of a proven number's contact: the other person of their chat of two. */
    private suspend fun contactOf(phone: String): Int? {
        val one = linkFor(phone)?.chatId ?: return null
        return engine.call("get_chat_contacts", account, one).jsonArray.map { it.jsonPrimitive.int }.firstOrNull { it != SELF }
    }

    /**
     * The names the members chose for themselves, by number: what they are called in the chat, which
     * is what a mention must say for them to be named on their own phone (chatmail core has no
     * mention field: the words "@Name" are the mention).
     */
    suspend fun chatNames(phones: List<String>): Map<String, String> {
        if (!start()) return emptyMap()
        return phones.mapNotNull { p -> cardOf(p)?.name?.takeIf { it.isNotBlank() }?.let { p to it } }.toMap()
    }

    /**
     * Who is in the group and whether the user is, as the engine says it now, after a change by
     * anyone (Delta Chat Android's ProfileFragment shows the members of dcContext.getChatContacts and
     * refreshes on DC_EVENT_CHAT_MODIFIED; deltachat-jsonrpc FullChat contactIds, selfInGroup).
     */
    private suspend fun syncGroup(group: ChatGroup) {
        val full = runCatching { engine.call("get_full_chat_by_id", account, group.chatId).jsonObject }.getOrNull() ?: return
        val inside = (full["contactIds"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }?.toSet() ?: return
        val self = full["selfInGroup"]?.jsonPrimitive?.booleanOrNull ?: true
        val here = inside.mapNotNull { id ->
            runCatching { engine.call("get_contact", account, id).jsonObject["address"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        }.toSet()
        // A number whose address is unknown is left as it was.
        val gone = group.phones.filter { p -> _links.value[key(p)]?.address?.takeIf { it.isNotBlank() }?.let { it !in here } == true }
        val now = _groups.value[groupKey(group.phones)] ?: return
        if (now.gone.toSet() != gone.toSet() || now.left != !self) saveGroup(now.copy(gone = gone, left = !self))
    }

    /** Our own message, changed for both sides. */
    suspend fun edit(msgId: Int, text: String): Boolean {
        val ref = _refs.value[msgId]?.takeIf { it.mine } ?: return false
        if (text.isBlank() || !start()) return false
        val done = runCatching { engine.call("send_edit_request", account, msgId, text) }.isSuccess
        if (done) {
            withContext(Dispatchers.IO) { rewrite(ref, text) }
            saveRef(msgId, ref.copy(edited = true))
            _changes.value++
        }
        return done
    }

    /** Our own message, deleted here and on the other side. */
    suspend fun deleteForAll(msgId: Int): Boolean {
        val ref = _refs.value[msgId]?.takeIf { it.mine } ?: return false
        if (!start()) return false
        val done = runCatching { engine.call("delete_messages_for_all", account, listOf(msgId)) }.isSuccess
        if (done) forget(msgId, ref)
        return done
    }

    /** Pinned for both sides, to find it again at the top of the conversation. */
    suspend fun pin(msgId: Int, on: Boolean): Boolean {
        val ref = _refs.value[msgId] ?: return false
        if (!start()) return false
        val done = runCatching { engine.call("set_pinned_message_state", account, msgId, on) }.isSuccess
        if (done) {
            saveRef(msgId, ref.copy(pinned = on))
            _changes.value++
        }
        return done
    }

    /**
     * Why a message failed, in the engine's own words, or null when it did not fail or the engine gives none.
     * Delta Chat's DcMsg.isFailed: failed when getState() is DC_STATE_OUT_FAILED or getError() is not empty;
     * the words are getError() (jsonrpc Message.error). Kept when the MsgFailed event came, asked otherwise.
     * https://github.com/deltachat/deltachat-android/blob/main/src/main/java/com/b44t/messenger/DcMsg.java#isFailed
     */
    suspend fun failureOf(msgId: Int): String? {
        val getError = failures[msgId] ?: runCatching { engine.call("get_message", account, msgId).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        val getState = if (TextUtils.isEmpty(getError)) runCatching { engine.call("get_message", account, msgId).jsonObject["state"]?.jsonPrimitive?.intOrNull }.getOrNull() else null
        val isFailed = getState == DC_STATE_OUT_FAILED || !TextUtils.isEmpty(getError)
        return if (isFailed) getError?.take(300) else null
    }

    /** How long messages with [phones] last before they vanish, in seconds; 0 for always. */
    suspend fun timer(phones: List<String>): Int {
        if (!start()) return 0
        val chatId = chatOf(phones) ?: return 0
        return runCatching { engine.call("get_chat_ephemeral_timer", account, chatId).jsonPrimitive.int }.getOrDefault(0).also { timers[chatId] = it }
    }

    /** Messages with [phones] vanish [seconds] after they are read, on both sides; 0 turns it off. */
    suspend fun setTimer(phones: List<String>, seconds: Int): Boolean {
        if (!start()) return false
        val chatId = chatOf(phones) ?: return false
        return runCatching { engine.call("set_chat_ephemeral_timer", account, chatId, seconds) }.isSuccess.also {
            if (it) {
                timers[chatId] = seconds
                _changes.value++
            }
        }
    }

    /** What the chat now says of a message: its text after an edit, its pin. */
    private suspend fun refresh(msgId: Int, ref: RichRef) {
        val message = runCatching { engine.call("get_message", account, msgId).jsonObject }.getOrNull() ?: return
        val edited = message["isEdited"]?.jsonPrimitive?.booleanOrNull == true
        val pinned = message["isPinned"]?.jsonPrimitive?.booleanOrNull == true
        if (edited) {
            message["text"]?.jsonPrimitive?.contentOrNull?.let { text -> withContext(Dispatchers.IO) { rewrite(ref, text) } }
        }
        if (edited != ref.edited || pinned != ref.pinned) saveRef(msgId, ref.copy(edited = edited || ref.edited, pinned = pinned))
    }

    /** A message gone from the chat leaves Android's store too. */
    private suspend fun forget(msgId: Int, ref: RichRef) {
        withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.delete(Uri.parse(if (ref.mms) "content://mms/${ref.id}" else "content://sms/${ref.id}"), null, null) }
        }
        publish(_refs.value - msgId)
        runCatching { refStore.remove(listOf(msgId)) }
        _changes.value++
    }

    /** The text of a message in Android's store replaced, after an edit. */
    private fun rewrite(ref: RichRef, text: String) {
        runCatching {
            if (ref.mms) {
                val values = android.content.ContentValues().apply { put(Telephony.Mms.Part.TEXT, text) }
                context.contentResolver.update(
                    Uri.parse("content://mms/part"), values,
                    "${Telephony.Mms.Part.MSG_ID} = ? AND ${Telephony.Mms.Part.CONTENT_TYPE} = ?", arrayOf(ref.id.toString(), "text/plain")
                )
            } else {
                val values = android.content.ContentValues().apply { put(Telephony.Sms.BODY, text) }
                context.contentResolver.update(Uri.parse("content://sms/${ref.id}"), values, null, null)
            }
        }
    }

    /** A picked file copied where the engine may read it. */
    private suspend fun copyIn(a: Attachment): File? = withContext(Dispatchers.IO) {
        runCatching {
            val name = context.contentResolver.query(a.uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: if (a.contentType.contains("vcard")) "contact.vcf" else "file"
            // A folder of its own, so the file keeps its name as the other side sees it.
            val dir = File(File(context.cacheDir, "outgoing"), System.nanoTime().toString()).apply { mkdirs() }
            File(dir, name.replace('/', '_')).also { out ->
                context.contentResolver.openInputStream(a.uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
            }
        }.getOrNull()
    }

    private fun save(phone: String, change: (ChatLink?) -> ChatLink) {
        val k = key(phone)
        val link = change(_links.value[k]).copy(phone = phone)
        // A number proven for a chat takes the place of the same person kept without one.
        val others = if ('@' !in phone && link.proven) _links.value.filterValues { '@' !in it.phone || it.chatId != link.chatId } else _links.value
        val updated = others + (k to link)
        _links.value = updated
        runCatching { file.writeTextAtomically(json.encodeToString(updated)) }
        ChatDoor.changed(context)
    }

    private fun drop(phone: String) {
        val updated = _links.value - key(phone)
        _links.value = updated
        runCatching { file.writeTextAtomically(json.encodeToString(updated)) }
        ChatDoor.changed(context)
    }

    private fun saveRef(msgId: Int, ref: RichRef) {
        // Android reuses a deleted message's number: the newest message holding it wins.
        val stale = byRow[ref.mms to ref.id]?.takeIf { it != msgId }
        publish((if (stale != null) _refs.value - stale else _refs.value) + (msgId to ref))
        runCatching { refStore.put(msgId, ref) }
    }

    private fun saveGroup(group: ChatGroup) {
        val updated = _groups.value + (groupKey(group.phones) to group)
        _groups.value = updated
        runCatching { groupsFile.writeTextAtomically(json.encodeToString(updated)) }
    }

    private fun loadGroups(): Map<String, ChatGroup> =
        runCatching { json.decodeFromString<Map<String, ChatGroup>>(groupsFile.readText()) }.getOrDefault(emptyMap())

    private fun groupKey(phones: List<String>) = phones.map(::key).sorted().joinToString(",")

    /** From the database; the JSON file of older versions is moved into it once. */
    private fun loadRefs(): Map<Int, RichRef> {
        if (refsFile.exists()) {
            runCatching { json.decodeFromString<Map<Int, RichRef>>(refsFile.readText()) }.getOrNull()?.let { old ->
                runCatching { refStore.putAll(old) }.onSuccess { refsFile.delete() }
            }
        }
        return runCatching { refStore.all() }.getOrDefault(emptyMap())
    }

    private fun load(): Map<String, ChatLink> =
        runCatching { json.decodeFromString<Map<String, ChatLink>>(file.readText()) }.getOrDefault(emptyMap())

    /** A link's key, the same the other apps' door reads by (ChatDoor.key, requests.md point 71).
     * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/chat/RichChat.kt#key */
    private fun key(phone: String) = ChatDoor.key(phone)

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    companion object {
        private const val TAG = "RichChat"
        /** The engine's connectivity levels (deltachat.h DC_CONNECTIVITY_*). */
        private const val DC_CONNECTIVITY_CONNECTING = 2000
        private const val DC_CONNECTIVITY_WORKING = 3000
        private const val DC_CONNECTIVITY_CONNECTED = 4000
        /** The engine's message states, as Delta Chat's DcMsg names them; jsonrpc Message.state. */
        private const val DC_STATE_OUT_FAILED = 24
        /** How long the radio has to say an invite SMS left. */
        private const val INVITE_SENT_WAIT_MS = 2 * 60 * 1000L
        /** The port the data SMS carrying an invite go to. */
        const val PORT: Short = 18471
        /** What a group is called in the chat until someone names it. */
        private const val DEFAULT_GROUP_NAME = "SMS"
        /** The engine's id for the user themselves among a chat's contacts. */
        private const val SELF = 1
        /** The relays a profile keeps: the sending one and one backup. */
        private const val MAX_RELAYS = 2
        /** A number without SMS is asked again only a month later. */
        private const val ASK_AGAIN_MS = 30L * 24 * 60 * 60 * 1000
        /** The engine's events that change what a screen shows. */
        private val SHOWN = setOf(
            "IncomingMsg", "MsgDelivered", "MsgFailed", "MsgRead", "MsgsChanged", "MsgDeleted",
            "ReactionsChanged", "IncomingReaction", "ChatModified", "ChatEphemeralTimerModified",
            "SecurejoinJoinerProgress", "SecurejoinInviterProgress", "TransportsModified"
        )
    }
}

private fun kotlinx.serialization.json.JsonPrimitive.boolean(): Boolean = booleanOrNull ?: false

/**
 * The radio's report on a data SMS, read as AOSP Messaging's SendStatusReceiver.onReceive reads a sent intent: the
 * action, then getResultCode(); Activity.RESULT_OK is out, anything else failed.
 * https://github.com/LineageOS/android_packages_apps_Messaging/blob/lineage-23.0/src/com/android/messaging/receiver/SendStatusReceiver.java#onReceive
 * not ported: setResult (one part, no tally)
 * not ported: processMmsSent (the invite is a data SMS)
 * not ported: processMessageDownloaded (the invite is a data SMS)
 * not ported: getSmsMessageFromDeliveryReport (no delivery report asked)
 * not ported: deliveryReportReceived (no delivery report asked)
 */
private class SendStatusReceiver(private val MESSAGE_SENT_ACTION: String, private val done: (Int) -> Unit) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // This will be called on the main thread (so it should exit quickly)
        val action = intent.action
        val resultCode = getResultCode()
        if (MESSAGE_SENT_ACTION == action) {
            done(resultCode)
        }
    }

    companion object {
        /**
         * AOSP Messaging's SmsSender.sendMessage: the message sent with a sent intent, then a wait of
         * smsSendTimeoutInMillis for the intent to come back, then the result. One part here, so the pending
         * result is the one report; false when it is not RESULT_OK, when [send] fails, or when none came in time.
         * https://github.com/LineageOS/android_packages_apps_Messaging/blob/lineage-23.0/src/com/android/messaging/sms/SmsSender.java#sendMessage
         * not ported: setResult (one part, no tally)
         * not ported: getSendErrorToastMessage (the invite is silent)
         * not ported: sendInternal (SmsManager's sendDataMessage, called by [send])
         * not ported: getSendStatusIntent (built here, explicit and immutable)
         * not ported: sendMessage (ported as sent, without the email gateway, the dividing of the text and the number cleaning: a data SMS)
         * not ported: hasPending (one part)
         * not ported: setPartResult (one part)
         * not ported: highestFailureLevel (one part)
         * not ported: failureLevel (one part)
         * not ported: toString (nothing is logged)
         */
        suspend fun sent(context: Context, smsSendTimeoutInMillis: Long, send: (PendingIntent) -> Unit): Boolean {
            val MESSAGE_SENT_ACTION = "${context.packageName}.MESSAGE_SENT.${System.nanoTime()}"
            val pendingResult = CompletableDeferred<Boolean>()
            val receiver = SendStatusReceiver(MESSAGE_SENT_ACTION) { resultCode -> pendingResult.complete(resultCode == Activity.RESULT_OK) }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(MESSAGE_SENT_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                val intent = Intent(MESSAGE_SENT_ACTION).setPackage(context.packageName)
                runCatching { send(PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)) }
                    .onFailure { pendingResult.complete(false) }
                return withTimeoutOrNull(smsSendTimeoutInMillis) { pendingResult.await() } == true
            } finally {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }
}

/** What the engine says of a chat's encryption, without its random addresses. */
data class EncryptionInfo(
    val encrypted: Boolean,
    val mine: String?,
    val theirs: String?,
    val relays: List<String>,
    /** The engine's own text (get_contact_encryption_info), as it says it. */
    val text: String = ""
) {
    companion object {
        fun parse(text: String): EncryptionInfo {
            val lines = text.lines().map { it.trim() }
            val fingerprints = mutableListOf<Pair<Boolean, String>>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.removeSuffix(":").endsWith(")") && line.contains("(") && i + 1 < lines.size && lines[i + 1].matches(Regex("[0-9A-F ]{4,}"))) {
                    val print = lines.drop(i + 1).takeWhile { it.matches(Regex("[0-9A-F ]{4,}")) }.joinToString(" ")
                    fingerprints += line.startsWith("Me ") to print
                }
                i++
            }
            val relays = lines.dropWhile { it != "Relays:" }.drop(1).takeWhile { it.isNotEmpty() }
                .map { it.substringAfter('@') }.distinct()
            return EncryptionInfo(
                encrypted = text.contains("end-to-end encrypted", ignoreCase = true),
                mine = fingerprints.firstOrNull { it.first }?.second,
                theirs = fingerprints.firstOrNull { !it.first }?.second,
                relays = relays,
                text = text
            )
        }
    }
}
