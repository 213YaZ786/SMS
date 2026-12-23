package com.yaz.sms.data.settings

import android.content.Context
import com.yaz.sms.core.common.writeTextAtomically
import com.yaz.sms.core.security.AdvancedProtection
import com.yaz.sms.core.update.UpdateMode
import com.yaz.sms.ui.component.OneHandedMode
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class Settings(
    /**
     * What happens when a newer version is out, checked once when the app
     * opens. Installing by default: the first launch page says so, and that
     * this one request is the app's only use of the internet.
     */
    val updates: UpdateMode = UpdateMode.INSTALL,
    /** A picture message announced by the network downloads itself: off by default since 2026-11-25, each waits for a tap. */
    val autoMmsDownload: Boolean = false,
    /** It downloads itself abroad too (roaming data can cost). */
    val autoMmsRoaming: Boolean = false,
    /** A delivery report is asked for each SMS and MMS sent (point 68), on by default. */
    val deliveryReports: Boolean = true,
    /**
     * Photos, films and sounds from a number in no contact shown at once,
     * as from a contact (still decoded in the isolated process); off, each
     * waits for a tap. Off by default since 2026-11-25, also for a file saved before without
     * the key (security pass: a sender nobody knows reaches no decoder before a tap). Why off:
     * Signal's AttachmentUtil.isAutoDownloadPermitted, nothing automatic from an untrusted sender
     * ("Not allowing download due to untrusted conversation"):
     * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/util/AttachmentUtil.kt#isAutoDownloadPermitted
     */
    val showStrangerMedia: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** True black instead of dark grey in dark mode. */
    val pureBlack: Boolean = false,
    /** Zones and floating controls in liquid glass, over a soft light in the wallpaper's colours. */
    val glass: Boolean = true,
    /** Multiplier on every text style, one of the steps in ui.theme.TEXT_SCALES. */
    val textScale: Float = 1f,
    /**
     * Left-handed (point 74): START puts SMS's main buttons on the left thumb's side, END (the default) on the right.
     * FlorisBoard's one-handed side; the buttons move, never a gesture or the text.
     * https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/ime/onehanded/OneHandedMode.kt#OneHandedMode
     */
    val oneHandedMode: OneHandedMode = OneHandedMode.END,
    /** The first launch page was closed. */
    val welcomeSeen: Boolean = false,
    /**
     * Screen security, Signal's one switch: FLAG_SECURE on every window of the app, so no screenshot or screen recording
     * shows it and the recent apps screen keeps its picture blank. On by default; it took the place of "Hide in recents"
     * and "Block screenshots" (Version.SCREEN_SECURITY), on when either was.
     * https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/components/settings/app/privacy/PrivacySettingsEntry.kt#applyScreenSecurity
     */
    val screenSecurity: Boolean = true,
    /**
     * SMS behind the phone's own lock (core/security/AppLock), off by default.
     * https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/data/settings/SettingsStore.kt#L53-L55
     */
    val lock: Boolean = false,
    /** How long the app stays open after leaving it, in seconds (0: locked at once). */
    val lockAfterSeconds: Int = 60,
    /** Where the user left the new message button, fractions of its room; below 0, its usual place. */
    val composeX: Float = -1f,
    val composeY: Float = -1f,
    /** What a conversation swiped to the left, and to the right, does (SwipeAction names). */
    val swipeLeft: String = "ARCHIVE",
    val swipeRight: String = "DELETE",
    /** A vibration of their own for some people, by the last nine digits of their number. */
    val signatures: Map<String, String> = emptyMap(),
    /** Seconds a message waits before it goes, to take it back with a tap; 0 sends at once. */
    val undoSeconds: Int = 4,
    /** Seconds new encrypted chats' messages last after they are read (Signal's default timer for new chats); 0 keeps them. */
    val vanishDefault: Int = 2_419_200,
    /** Encrypted chat with other SMS users, over a chatmail relay. */
    val richChat: Boolean = true,
    /**
     * The chatmail relay chosen by hand; empty for automatic: the one that
     * answers fastest, and others added behind it in case it fails.
     */
    val relay: String = "",
    /** Messages from the ranges kept for sales are kept apart, without a notification. */
    val quietSales: Boolean = false,
    /**
     * Spam goes to Spam, away from the list and silent: a sender the user reported, or a message
     * the classifier trained on the user's labels judges spam (SpamJudge); Google Messages'
     * Spam protection.
     */
    val spamProtection: Boolean = true,
    /** A number in no contact that the user never wrote to goes apart and notifies without sound (Unknown). */
    val filterUnknown: Boolean = false,
    /** When code messages go to the Trash (OldCodes). */
    val otpAutoDeletePolicy: com.yaz.sms.core.sms.OtpAutoDeletePolicy = com.yaz.sms.core.sms.OtpAutoDeletePolicy.NEVER,
    /** The old codes already moved, thread id to the date of its newest message: one restored stays. */
    val oldCodesMoved: Map<Long, Long> = emptyMap(),
    /** The SIM last picked in a conversation, thread id to subscription id. */
    val simPicks: Map<Long, Int> = emptyMap(),
    /** A recorded voice message is written out into the composer instead of being sent as sound (Language). */
    val voiceToText: Boolean = false,
    /** Conversations pinned on top, by thread id. */
    val pinned: List<Long> = emptyList(),
    /** Conversations put away, thread id to when: out of the list until a newer message comes. */
    val archived: Map<Long, Long> = emptyMap(),
    /** Names given to group conversations, by thread id. */
    val groupNames: Map<Long, String> = emptyMap(),
    /** Links are also looked up in a public list of dangerous sites, fetched once a day. */
    val checkLinks: Boolean = true,
    /** Conversations without notifications, by thread id, until when (Long.MAX_VALUE: until turned back on). */
    val silenced: Map<Long, Long> = emptyMap(),
    /** A conversation's background, by thread id: a scene's code or a photo's colours. */
    val backgrounds: Map<Long, String> = emptyMap(),
    /** Voice messages written out under them, on the phone only. */
    val transcribeVoice: Boolean = true,
    /** The user's name, photo and look go with the encrypted chat's messages (Android's "Me" contact): off by default since 2026-11-25. */
    val shareCard: Boolean = false,
    /**
     * Read receipts of the encrypted chat: sent, and so seen from the others (the engine's
     * mdns_enabled; Delta Chat Android's pref_read_receipts, see ReadReceipts): off by default since 2026-11-25.
     */
    val readReceipts: Boolean = false,
    /** Live locations being shared: the engine's chat id to when the sharing ends (ms). The engine keeps the period itself. */
    val liveUntil: Map<Int, Long> = emptyMap(),
    /**
     * The user's own number when the SIM gives none or a wrong one, written by hand: kept out of a
     * group's people so that a group never splits (OwnNumbers). AOSP Messaging's "Phone number"
     * setting (PhoneUtils.getSelfRawNumber(allowOverride)), Google Messages' Settings, Advanced.
     * Empty: only the SIMs' numbers.
     */
    val ownNumber: String = "",
    /**
     * How a reaction to a message goes out by SMS or MMS: as Google Messages writes it, as the iPhone's words,
     * or in the format last received in that conversation (Quik's "Reaction send format", PR #846).
     */
    val reactionFormat: ReactionFormat = ReactionFormat.AUTOMATIC,
    /**
     * The encrypted call's media runs in the system WebView (Vanadium on GrapheneOS, kept current by the OS) on
     * Delta Chat's call page, instead of the native WebRTC library in this process (core/call/WebCallMedia).
     * On by default, the safer engine; off falls back to the native library in this process.
     */
    val callsInWebView: Boolean = true,
    /**
     * The last step of the secure defaults run on this file (Signal's ApplicationMigrations lastSeenVersion):
     * 0 for a file written before the steps existed; each step runs once, in order.
     */
    val defaultsVersion: Int = 0
)

@Serializable
enum class ReactionFormat { AUTOMATIC, GOOGLE, IPHONE }

/**
 * Small preference file, plain JSON written atomically, like the other apps.
 * Nothing here is a secret, and none of it leaves the device. A key no longer in [Settings] (speechModel,
 * composeHintSeen, answerSeen, hideInRecents, blockScreenshots of older versions) is skipped on reading
 * (ignoreUnknownKeys) and gone from the file once it is written again.
 */
class SettingsStore(context: Context) {

    companion object {
        /**
         * Signal's ApplicationMigrations.CURRENT_VERSION: the last step of the secure defaults.
         * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/migrations/ApplicationMigrations.java#ApplicationMigrations
         * Not ported: MigrationJob classes and the Version constants, JobManager and its queue, the
         * ApplicationMigrationService and its progress screen, isUpdate, onApplicationInitialized,
         * getMigrationJobForVersion, resolveMigrationJobFor, getMigrationsToRun, runMigrations (jobs,
         * a lot of them: ours is one step on a small file read at once, no service or job queue).
         */
        const val CURRENT_VERSION = 2

        /**
         * One number per step, as Signal's Version.
         * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/migrations/ApplicationMigrations.java#L46-L47
         */
        object Version {
            const val SECURE_DEFAULTS = 1
            const val SCREEN_SECURITY = 2
        }

        /**
         * The steps of getMigrationJobs, each run once, in order, as Signal's
         * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/migrations/ApplicationMigrations.java#getMigrationJobs
         * Step 1: the most secure value of each. Step 2: "Hide in recents" and "Block screenshots" become the one Screen
         * security, on when either was on. Their keys are no longer in [Settings], so they are read from [old], the file
         * as written (kotlinx.serialization's JsonObject, a value read with booleanOrNull); a key the file lacks had its
         * default then, on.
         * https://github.com/Kotlin/kotlinx.serialization/blob/master/formats/json/commonMain/src/kotlinx/serialization/json/JsonElement.kt#booleanOrNull
         */
        fun getMigrationJobs(settings: Settings, lastSeenVersion: Int, old: JsonObject = JsonObject(emptyMap())): Settings {
            var migrationJobs = settings
            val hideInRecents = (old["hideInRecents"] as? JsonPrimitive)?.booleanOrNull ?: true
            var blockScreenshots = (old["blockScreenshots"] as? JsonPrimitive)?.booleanOrNull ?: true
            if (lastSeenVersion < Version.SECURE_DEFAULTS) {
                blockScreenshots = true
                migrationJobs = migrationJobs.copy(
                    autoMmsDownload = false,
                    shareCard = false,
                    readReceipts = false,
                    showStrangerMedia = false,
                    vanishDefault = 2_419_200
                )
            }
            if (lastSeenVersion < Version.SCREEN_SECURITY) {
                migrationJobs = migrationJobs.copy(screenSecurity = hideInRecents || blockScreenshots)
            }
            return migrationJobs
        }
    }

    private val file = File(context.filesDir, "settings.json")
    // Defaults are written, so a choice that equals today's default stays written if the default moves.
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    // The settings as written in the file. [settings] and [current] are the ones in effect: the stored ones with Android's
    // Advanced Protection applied (AdvancedProtection.effective), as ReFra's getSandboxedDecode combines the stored preference
    // with the monitor's state and leaves the stored one untouched:
    // https://github.com/IacobIonut01/ReFra/blob/main/app/core/ui/src/androidMain/kotlin/com/dot/gallery/core/Settings.kt#getSandboxedDecode
    // not ported: getSandboxedDecode (its DataStore flow: this store's own state)
    private val stored = MutableStateFlow(load())
    private val _settings = MutableStateFlow(stored.value)
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    val current: Settings get() = _settings.value

    // Android's Advanced Protection as the last activity to start read it (AdvancedProtection.isOn), ReFra's monitor state:
    // https://github.com/IacobIonut01/ReFra/blob/main/app/core/domain/src/androidMain/kotlin/com/dot/gallery/core/security/AdvancedProtectionMonitor.kt#enabled
    private val _advancedProtection = MutableStateFlow(false)
    val advancedProtection: StateFlow<Boolean> = _advancedProtection.asStateFlow()

    /** What Android says now, as an activity starts: the settings in effect follow it. */
    @Synchronized
    fun setAdvancedProtection(enabled: Boolean) {
        _advancedProtection.value = enabled
        _settings.value = AdvancedProtection.effective(stored.value, enabled)
    }

    private fun load(): Settings {
        if (!file.exists()) return Settings(defaultsVersion = CURRENT_VERSION)
        val text = runCatching { file.readText() }.getOrDefault("")
        val read = runCatching { json.decodeFromString<Settings>(text) }
            .getOrDefault(Settings(defaultsVersion = CURRENT_VERSION))
        // The file as written, for the keys a step reads that Settings no longer has (Json.parseToJsonElement).
        val old = runCatching { json.parseToJsonElement(text).jsonObject }.getOrDefault(JsonObject(emptyMap()))
        val migrated = onApplicationCreate(read, old)
        if (migrated != read) runCatching { file.writeTextAtomically(json.encodeToString(migrated)) }
        return migrated
    }

    /**
     * Each step runs once, in order, from the lastSeenVersion; a file at CURRENT_VERSION runs none.
     * https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/migrations/ApplicationMigrations.java#L233-L320
     * Not ported: onApplicationCreate's JobManager, UI blocking and MigrationCompleteEvent parts, getUiBlockingMigrationStatus,
     * isUiBlockingMigrationRunning, isUpdate, isLegacyUpdate (jobs and a service: ours is one step on a small file).
     */
    private fun onApplicationCreate(settings: Settings, old: JsonObject): Settings {
        val migrationJobs = getMigrationJobs(settings, settings.defaultsVersion, old)
        return migrationJobs.copy(defaultsVersion = CURRENT_VERSION)
    }

    // A change is made to the stored settings, never to the ones in effect: a switch held by Advanced Protection keeps the
    // user's own value for when it is off.
    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        val updated = transform(stored.value)
        stored.value = updated
        _settings.value = AdvancedProtection.effective(updated, _advancedProtection.value)
        runCatching { file.writeTextAtomically(json.encodeToString(updated)) }
    }
}
