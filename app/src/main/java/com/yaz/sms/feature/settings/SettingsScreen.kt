package com.yaz.sms.feature.settings

import com.yaz.sms.core.dial.SalesCalls
import com.yaz.sms.core.update.StoreLink
import com.yaz.sms.ui.component.FloatingFrame
import com.yaz.sms.ui.component.FloatingTop
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import org.koin.compose.koinInject
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.ChoiceDialog
import com.yaz.sms.ui.component.GlassRadio
import com.yaz.sms.ui.component.GlassSwitch
import com.yaz.sms.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yaz.sms.BuildConfig
import com.yaz.sms.core.update.UpdateMode
import com.yaz.sms.core.update.Updates
import com.yaz.sms.data.settings.ThemeMode
import com.yaz.sms.feature.main.rememberSetupTiles
import com.yaz.sms.navigation.LocalReadableInset
import com.yaz.sms.navigation.WidthClass
import com.yaz.sms.ui.component.SettingsActionTile
import com.yaz.sms.ui.component.SettingsFoldedSections
import com.yaz.sms.ui.component.SettingsHeaderSpacer
import com.yaz.sms.ui.component.SettingsListDetail
import com.yaz.sms.ui.component.SettingsSection
import com.yaz.sms.ui.component.SettingsSectionTitle
import com.yaz.sms.ui.component.SettingsSwitchTile
import com.yaz.sms.ui.component.SettingsTile
import com.yaz.sms.ui.component.SettingsTileGrid
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.leftText
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons
import com.yaz.sms.ui.theme.TEXT_SCALES
import com.yaz.sms.ui.theme.textScaleLabel
import org.koin.androidx.compose.koinViewModel

private enum class OpenDialog { NONE, THEME, TEXT_SIZE, UPDATES, RELAY, UNDO, VANISH, SWIPE_LEFT, SWIPE_RIGHT, OWN_NUMBER, REACTION_FORMAT, OLD_CODES, LOCK }

/** The groups of settings: one page after another on a phone, a list and the chosen one's page on a wide window. */
private val CHAT = SettingsSection("chat", "Encrypted chat", AppIcons.Lock)
private val MESSAGES = SettingsSection("messages", "Messages", AppIcons.Message)
private val APPEARANCE = SettingsSection("appearance", "Appearance", AppIcons.Palette)
private val ABOUT = SettingsSection("about", "About", AppIcons.Info)
private val SECTIONS = listOf(CHAT, MESSAGES, APPEARANCE, ABOUT)

// Appearance's switches, as Frontr's appearanceTiles, a function of its own there because its SettingsScreen is at the limit of
// what Robolectric's instrumentation can rewrite (SettingsScreen here is as long). Pure black is left out of the grid while Light
// is chosen (enabled false: the kit's isVisible), then Glass effects.
// https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#appearanceTiles
// not ported: the "counts", "compact" and "square" tiles (Frontr's posts and avatars: SMS draws neither)
private fun appearanceTiles(settings: com.yaz.sms.data.settings.Settings, viewModel: SettingsViewModel) = listOf(
    SettingsSwitchTile(
        id = "black", name = "Pure black", title = "Pure black", icon = AppIcons.Night,
        summary = "Black background in dark mode.",
        checked = settings.pureBlack, enabled = settings.themeMode != ThemeMode.LIGHT,
        onChange = viewModel::setPureBlack
    ),
    SettingsSwitchTile(
        id = "glass", name = "Glass effects", title = "Glass effects", icon = AppIcons.AutoAwesome,
        summary = "Buttons and panes in liquid glass.",
        checked = settings.glass, onChange = viewModel::setGlass
    ),
    SettingsSwitchTile(
        id = "leftHanded", name = "Left-handed", title = "Left-handed", icon = AppIcons.SwipeLeft,
        summary = "Buttons on the left.",
        checked = settings.oneHandedMode == com.yaz.sms.ui.component.OneHandedMode.START, onChange = viewModel::setLeftHanded
    )
)

// A switch Android's Advanced Protection can hold at its safest (SettingsStore.advancedProtection), a function of its own as
// appearanceTiles above, SettingsScreen being at the limit of what Robolectric's instrumentation can rewrite; its tile built as
// Store's switch tiles are:
// https://github.com/213YaZ786/Store/blob/main/app/src/main/java/com/yaz/store/feature/settings/SettingsScreen.kt#L168-L194
// While held, the tile shows the value in effect, says why on its second line as "Update by itself" says "Store is not
// installed", and a tap changes nothing, as ReFra's sandboxed decoding under AAPM (isChecked = effectiveSandboxedDecode,
// onCheckedChange = { if (!advancedProtection) ... }):
// https://github.com/IacobIonut01/ReFra/blob/main/app/feature/settings/src/commonMain/kotlin/com/dot/gallery/feature/settings/ui/SettingsSecurityContent.kt#L127-L200
private fun heldTile(
    id: String, name: String, title: String, icon: ImageVector, summary: String,
    checked: Boolean, advancedProtection: Boolean, onChange: (Boolean) -> Unit
) = SettingsSwitchTile(
    id = id, name = name, title = title, icon = icon,
    summary = if (advancedProtection) HELD else summary,
    checked = checked,
    stateText = if (advancedProtection) HELD else null,
    onChange = { on -> if (!advancedProtection) onChange(on) }
)

private const val HELD = "Advanced Protection"

// The tiles of Unknown senders, Voice to text and Old codes, functions of their own as appearanceTiles above
// (SettingsScreen is at the limit of what Robolectric's instrumentation can rewrite), built as its tiles and heldTile.
// https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/settings/SettingsScreen.kt#appearanceTiles
private fun unknownTile(settings: com.yaz.sms.data.settings.Settings, viewModel: SettingsViewModel, messages: com.yaz.sms.data.sms.Messages) = SettingsSwitchTile(
    id = "unknown", name = "Filter unknown senders", title = "Filter unknown senders", icon = AppIcons.Person,
    summary = "Numbers not in your contacts go apart, without sound.",
    checked = settings.filterUnknown,
    // Read again at once, for the sent counts the filter works from.
    onChange = { on ->
        viewModel.setFilterUnknown(on)
        messages.refresh()
    }
)

// https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/settings/SettingsScreen.kt#appearanceTiles
private fun voiceToTextTile(settings: com.yaz.sms.data.settings.Settings, viewModel: SettingsViewModel) = SettingsSwitchTile(
    id = "voiceToText", name = "Voice to text", title = "Voice to text", icon = AppIcons.Mic,
    summary = "A voice recording is written out by Language, to edit before sending.",
    checked = settings.voiceToText, onChange = viewModel::setVoiceToText
)

// https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/settings/SettingsScreen.kt#appearanceTiles
private fun oldCodesTile(settings: com.yaz.sms.data.settings.Settings, onClick: () -> Unit) = SettingsActionTile(
    id = "oldCodes", name = "Delete old codes", title = "Delete old codes", icon = AppIcons.Delete,
    value = settings.otpAutoDeletePolicy.label, summary = "Old codes go to the Trash.", onClick = onClick
)

// The lock's tiles, a function of their own as appearanceTiles above: the switch, then the delay while the lock is on.
// Without a screen lock the switch is off and says why, a tap changing nothing, as "Update by itself" without Store.
// https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/settings/SettingsScreen.kt#L156-L160
// https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/settings/SettingsScreen.kt#L172-L176
// https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/settings/SettingsScreen.kt#L253-L258
private fun lockTiles(
    settings: com.yaz.sms.data.settings.Settings, canLock: Boolean, viewModel: SettingsViewModel, onClick: () -> Unit
): List<SettingsTile> {
    val lockAfter = when (settings.lockAfterSeconds) {
        0 -> "As soon as you leave"
        60 -> "1 minute after you leave"
        else -> "${settings.lockAfterSeconds / 60} minutes after you leave"
    }
    return listOfNotNull(
        SettingsSwitchTile(
            id = "lock", name = "Lock SMS", title = "Lock SMS", icon = AppIcons.Lock,
            summary = if (canLock) "Fingerprint, face or PIN" else "Needs a screen lock",
            checked = settings.lock && canLock,
            stateText = if (canLock) null else "Needs a screen lock",
            onChange = { on -> if (canLock) viewModel.setLock(on) }
        ),
        if (settings.lock && canLock) SettingsActionTile(
            id = "lockAfter", name = "Lock again", title = "Lock again", icon = AppIcons.Timer,
            value = lockAfter, summary = lockAfter, onClick = onClick
        ) else null
    )
}

@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = koinViewModel()) {
    val settings by viewModel.settings.collectAsState()
    // Android's Advanced Protection as the activity read it when it started: three tiles held at their safest (heldTile).
    val advancedProtection by viewModel.store.advancedProtection.collectAsState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var dialog by rememberSaveable { mutableStateOf(OpenDialog.NONE) }
    var sectionId by rememberSaveable { mutableStateOf(CHAT.id) }
    val section = SECTIONS.first { it.id == sectionId }
    // On a phone every section starts folded; the one open stays open across a turn of the screen.
    var openId by rememberSaveable { mutableStateOf("") }
    val openSection = SECTIONS.firstOrNull { it.id == openId }
    // The page's scroll, held here so a drag on the header drives it (FloatingFrame's `scroll`): the folded
    // list on a phone, the chosen section's page on a wide window (it starts at the top again for each section).
    val compactScroll = rememberScrollState()
    val detailScroll = rememberSaveable(sectionId, saver = androidx.compose.foundation.ScrollState.Saver) {
        androidx.compose.foundation.ScrollState(0)
    }
    // What Android gives as the SIM's number, read once (OwnNumbers.sim): shown under "My number" and prefilled in its field.
    val simNumber = remember { com.yaz.sms.core.mms.OwnNumbers.sim(context).firstOrNull() }

    val chat: com.yaz.sms.core.chat.RichChat = org.koin.compose.koinInject()
    val messagesRepository: com.yaz.sms.data.sms.Messages = org.koin.compose.koinInject()
    val chatStatus by chat.status.collectAsState()
    val changes by chat.changes.collectAsState()
    // Element X's NotificationSettingsView reads the system's notifications again on each ON_RESUME
    // (RefreshSystemNotificationsEnabled) and, when they are off, shows an item that opens Android's notification settings
    // (SystemNotificationOffItem, startNotificationSettingsIntent): the Notifications tile below does the same.
    // https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/preferences/impl/src/main/kotlin/io/element/android/features/preferences/impl/notifications/NotificationSettingsView.kt#NotificationSettingsView
    var systemNotificationsEnabled by remember { mutableStateOf(context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        systemNotificationsEnabled = context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    val relays by androidx.compose.runtime.produceState(emptyList<String>(), chatStatus, changes) { value = chat.relays() }
    // https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/settings/SettingsScreen.kt#L134
    val canLock = remember { com.yaz.sms.core.security.AppLock.possible(context) }
    // Only where the country keeps ranges for sales.
    val country = remember { SalesCalls.country(context) }
    // Shown only where the Language app is on the phone (a button whose target app is missing hides).
    val transcriber: com.yaz.sms.core.voice.Transcriber = org.koin.compose.koinInject()
    // The guide's tile says how many steps are left, read from the system as the guide reads them
    // (Language's SettingsScreen, guideValue = setup.leftText()):
    // https://github.com/213YaZ786/Language/blob/main/app/src/main/java/com/yaz/language/feature/settings/SettingsScreen.kt#SettingsScreen
    val guideValue = rememberSetupTiles().leftText()
    // "Update by itself", the logic of the kit's UpdateSourceRow in a tile, as Frontr's "self" tile carries it: Store can be
    // installed while the app is away, so both are read again when the app comes back (ProcessLifecycleOwner's ON_START).
    // https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/ui/component/UpdateSourceRow.kt#UpdateSourceRow
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#L260-L273
    // not ported: UpdateSourceRow (the kit's ListItem row and its GlassSwitch: a tile of the grid here); haptics.toggle (the kit's tile gives it)
    var present by remember { mutableStateOf(StoreLink.present(context)) }
    var own by remember { mutableStateOf(StoreLink.selfUpdates(context)) }
    DisposableEffect(Unit) {
        val lifecycle = ProcessLifecycleOwner.get().lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                present = StoreLink.present(context)
                own = StoreLink.selfUpdates(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Without Store the app always updates itself: the switch says so and is locked. The kit leaves a switch tile whose enabled
    // is false out of the grid, so the lock is the tile on, "Store is not installed" its line, a tap changing nothing.
    val change = { on: Boolean ->
        if (present) {
            StoreLink.setSelfUpdates(context, on)
            own = on
        }
    }

    val tiles: Map<SettingsSection, List<SettingsTile>> = mapOf(
        CHAT to listOf(
            // A switch tile (accent wash, switch role); its second line reads "On, connected", "On, connecting"
            // or "Off" (the engine's status, lower-cased) in place of On / Off. "On" alone while the engine has given no
            // state yet (RichChat's status starts at "Off" until it starts), never "On, off".
            SettingsSwitchTile(
                id = "chat", name = "Encrypted chat", title = "Encrypted chat with SMS users", icon = AppIcons.Lock,
                // The status in our words only: the engine's own text (RichChat.statusDetail) is never shown.
                summary = if (settings.richChat) chatStatus else "Messages go as SMS and MMS only.",
                checked = settings.richChat,
                stateText = when {
                    !settings.richChat -> "Off"
                    chatStatus == "Off" -> "On"
                    else -> "On, ${chatStatus.lowercase()}"
                },
                onChange = { on ->
                    viewModel.setRichChat(on)
                    if (on) com.yaz.sms.core.chat.ChatLife.wake() else chat.stop()
                }
            ),
            SettingsSwitchTile(
                id = "card", name = "Name and photo", title = "Share your name and photo", icon = AppIcons.Person,
                summary = "Your card in Android's contacts (Me) goes with your encrypted messages.",
                checked = settings.shareCard, enabled = settings.richChat, onChange = viewModel::setShareCard
            ),
            // Delta Chat Android's pref_read_receipts and its explanation, in the engine's meaning
            // (Config::MdnsEnabled: receipts "sent and requested"): off, none are sent and none are seen.
            SettingsSwitchTile(
                id = "receipts", name = "Read receipts", title = "Send read receipts", icon = AppIcons.DoneAll,
                summary = "Off: you stop seeing others' receipts too.",
                checked = settings.readReceipts, enabled = settings.richChat,
                onChange = { on ->
                    viewModel.setReadReceipts(on)
                    chat.applyReadReceipts(on)
                }
            ),
            // Signal's AdvancedPrivacySettingsFragment: one switch for the calls' privacy ("Always relay calls").
            SettingsSwitchTile(
                id = "webcalls", name = "Calls in WebView", title = "Calls in the system WebView", icon = AppIcons.Call,
                summary = "Encrypted calls run in Android's WebView, kept up to date with the system.",
                checked = settings.callsInWebView, enabled = settings.richChat,
                onChange = viewModel::setCallsInWebView
            )
        ),
        MESSAGES to listOfNotNull(
            SettingsSwitchTile(
                id = "spam", name = "Spam protection", title = "Spam protection", icon = AppIcons.Report,
                summary = "Spam goes to Spam, without a notification.",
                checked = settings.spamProtection,
                // The list is read again at once, so the spam judge works from the sent counts as they stand.
                onChange = { on ->
                    viewModel.setSpamProtection(on)
                    messagesRepository.refresh()
                }
            ),
            unknownTile(settings, viewModel, messagesRepository),
            if (country in SalesCalls.countries) SettingsSwitchTile(
                id = "sales", name = "Quiet sales", title = "Quiet sales messages", icon = AppIcons.NotificationsOff,
                summary = "Messages from numbers reserved for sales come without a notification, unless saved in your contacts.",
                checked = settings.quietSales, onChange = viewModel::setQuietSales
            ) else null,
            heldTile(
                id = "links", name = "Check links", title = "Check links", icon = AppIcons.Link,
                summary = "Links in messages are also looked up in a public list of dangerous sites, downloaded once a day. No link leaves the phone.",
                checked = settings.checkLinks, advancedProtection = advancedProtection, onChange = viewModel::setCheckLinks
            ),
            if (transcriber.available) SettingsSwitchTile(
                id = "voice", name = "Transcribe voice", title = "Transcribe voice messages", icon = AppIcons.Mic,
                summary = "By Language, on the phone.",
                checked = settings.transcribeVoice, onChange = viewModel::setTranscribeVoice
            ) else null,
            if (transcriber.available) voiceToTextTile(settings, viewModel) else null,
            SettingsSwitchTile(
                id = "reports", name = "Delivery reports", title = "Delivery reports", icon = AppIcons.DoneAll,
                summary = "Ask the network to say when each SMS and picture message arrives.",
                checked = settings.deliveryReports, onChange = viewModel::setDeliveryReports
            ),
            SettingsSwitchTile(
                id = "mms", name = "Download pictures", title = "Download picture messages", icon = AppIcons.Download,
                summary = "A picture message downloads itself when it arrives; off, it waits for a tap in the conversation.",
                checked = settings.autoMmsDownload, onChange = viewModel::setAutoMmsDownload
            ),
            SettingsSwitchTile(
                id = "roaming", name = "When roaming", title = "Also when roaming", icon = AppIcons.Language,
                summary = "Abroad too, where data can cost more.",
                checked = settings.autoMmsRoaming, enabled = settings.autoMmsDownload, onChange = viewModel::setAutoMmsRoaming
            ),
            heldTile(
                id = "strangers", name = "Unknown media", title = "Show media from unknown numbers", icon = AppIcons.Image,
                summary = "Off, a photo, a video or a sound from a number in no contact waits for a tap.",
                checked = settings.showStrangerMedia, advancedProtection = advancedProtection, onChange = viewModel::setShowStrangerMedia
            )
        ),
        // Frontr's Appearance: its switches (appearanceTiles), then Theme and Text size, each opening the kit's ChoiceDialog; then
        // SMS's own Screen security, Signal's one switch (the windows apply it: applyScreenSecurity).
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#L447-L459
        APPEARANCE to appearanceTiles(settings, viewModel) + listOf(
            SettingsActionTile(
                id = "theme", name = "Theme", title = "Theme", icon = AppIcons.Brightness,
                value = themeLabel(settings.themeMode), summary = themeLabel(settings.themeMode),
                onClick = { dialog = OpenDialog.THEME }
            ),
            SettingsActionTile(
                id = "textSize", name = "Text size", title = "Text size", icon = AppIcons.FormatSize,
                value = textScaleLabel(settings.textScale),
                summary = textScaleLabel(settings.textScale) + ", on top of Android's font size",
                onClick = { dialog = OpenDialog.TEXT_SIZE }
            ),
            heldTile(
                id = "screenSecurity", name = "Screen security", title = "Screen security", icon = AppIcons.VisibilityOff,
                summary = "Blocks screenshots in recent apps and inside the app.",
                checked = settings.screenSecurity, advancedProtection = advancedProtection, onChange = viewModel::setScreenSecurity
            )
        ) + lockTiles(settings, canLock, viewModel) { dialog = OpenDialog.LOCK },
        // Frontr's About: Guide first, then the "self" switch, Updates, the version (no tile: its name and one line on the page,
        // the kit's SettingsTileText), SMS's chat engine and animated emoji, and Source code.
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#L426-L443
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#L554-L581
        // not ported: the "thanks" tile (Frontr thanks Reddit's communities, whose posts it reads; SMS reads no one's)
        ABOUT to listOf(
            // Dialer's Guide tile (YAZ/Dialer/app/src/main/java/com/yaz/dialer/feature/settings/SettingsScreen.kt).
            SettingsActionTile(
                id = "guide", name = "Guide", title = "Guide", icon = AppIcons.Play,
                value = guideValue, summary = "See the welcome guide again",
                onClick = {
                    viewModel.replayGuide()
                    onBack()
                }
            ),
            SettingsSwitchTile(
                id = "self", name = "Update by itself", title = "Update by itself", icon = AppIcons.Update,
                summary = when {
                    !present -> "Store is not installed"
                    !own -> "Store updates this app"
                    else -> "Turn off to let Store update SMS."
                },
                checked = !present || own,
                stateText = if (!present) "Store is not installed" else null,
                onChange = change
            ),
            SettingsActionTile(
                id = "updates", name = "Updates", title = "Updates", icon = AppIcons.Update,
                value = updatesLabel(settings.updates), summary = updatesLabel(settings.updates),
                onClick = { dialog = OpenDialog.UPDATES }
            ),
            SettingsActionTile(
                id = "version", name = "SMS", title = "SMS ${BuildConfig.VERSION_NAME}", icon = AppIcons.Info,
                value = BuildConfig.VERSION_NAME, summary = "SMS, MMS and encrypted chat"
            ),
            SettingsActionTile(
                id = "engine", name = "Chat engine", title = "Encrypted chat engine", icon = AppIcons.Memory,
                value = "chatmail core", summary = "chatmail core, Mozilla Public License 2.0",
                onClick = { uriHandler.openUri("https://github.com/chatmail/core") }
            ),
            SettingsActionTile(
                id = "emoji", name = "Animated emoji", title = "Animated emoji", icon = AppIcons.Mood,
                value = "Noto, CC BY 4.0", summary = "Noto Animated Emoji by Google, CC BY 4.0",
                onClick = { uriHandler.openUri("https://googlefonts.github.io/noto-emoji-animation/") }
            ),
            SettingsActionTile(
                id = "source", name = "Source code", title = "Source code", icon = AppIcons.Code,
                value = "github.com/213YaZ786/SMS", summary = "github.com/213YaZ786/SMS",
                onClick = { uriHandler.openUri("https://github.com/213YaZ786/SMS") }
            )
        )
    )

    // Export and import of the SMS and MMS (BackupTiles.kt).
    val backup = messageBackupTiles()

    // What opens a choice, a page or a link: tiles of the same grid, the value as the second line.
    val actions: Map<SettingsSection, List<SettingsActionTile>> = mapOf(
        CHAT to listOfNotNull(
            // Signal's "Default timer for new chats" row (app-settings PrivacySettingsScreen.kt DefaultTimerRow,
            // https://github.com/signalapp/Signal-Android); hidden with the encrypted chat off, as Relays.
            if (settings.richChat) SettingsActionTile(
                id = "vanish", name = "Vanishing messages", title = "Vanishing messages", icon = AppIcons.Timer,
                value = if (settings.vanishDefault == 0) "Off" else com.yaz.sms.feature.thread.vanishLabel(settings.vanishDefault),
                summary = "For new encrypted chats you start. Each chat can change it.",
                onClick = { dialog = OpenDialog.VANISH }
            ) else null,
            if (settings.richChat) SettingsActionTile(
                id = "relays", name = "Relays", title = "Relays", icon = AppIcons.Dns,
                value = relays.firstOrNull() ?: settings.relay.ifBlank { "Automatic" },
                summary = when {
                    relays.isEmpty() -> if (settings.relay.isBlank()) "Automatic" else settings.relay
                    relays.size == 1 -> relays[0]
                    else -> relays[0] + ", backups " + relays.drop(1).joinToString(", ")
                },
                onClick = { dialog = OpenDialog.RELAY }
            ) else null
        ),
        MESSAGES to run {
            val left = com.yaz.sms.core.sms.SwipeAction.of(settings.swipeLeft, com.yaz.sms.core.sms.SwipeAction.ARCHIVE).label
            val right = com.yaz.sms.core.sms.SwipeAction.of(settings.swipeRight, com.yaz.sms.core.sms.SwipeAction.DELETE).label
            val number = settings.ownNumber.ifBlank { simNumber ?: "Not set" }
            val reaction = reactionFormatLabel(settings.reactionFormat)
            listOf(
                SettingsActionTile(
                    id = "swipeLeft", name = "Swipe left", title = "Swipe left", icon = AppIcons.SwipeLeft,
                    value = left, summary = left, onClick = { dialog = OpenDialog.SWIPE_LEFT }
                ),
                SettingsActionTile(
                    id = "swipeRight", name = "Swipe right", title = "Swipe right", icon = AppIcons.SwipeRight,
                    value = right, summary = right, onClick = { dialog = OpenDialog.SWIPE_RIGHT }
                ),
                SettingsActionTile(
                    id = "undo", name = "Undo send", title = "Undo send", icon = AppIcons.Undo,
                    value = if (settings.undoSeconds == 0) "Off" else "${settings.undoSeconds} s",
                    summary = if (settings.undoSeconds == 0) "Off" else "Time to take a message back",
                    onClick = { dialog = OpenDialog.UNDO }
                ),
                // The number Android may not give: a group never splits for want of it (OwnNumbers).
                oldCodesTile(settings) { dialog = OpenDialog.OLD_CODES },
                SettingsActionTile(
                    id = "number", name = "My number", title = "My number", icon = AppIcons.Smartphone,
                    value = number, summary = number, onClick = { dialog = OpenDialog.OWN_NUMBER }
                ),
                SettingsActionTile(
                    id = "reactions", name = "Reactions", title = "Reactions sent to others", icon = AppIcons.Mood,
                    value = reaction, summary = reaction, onClick = { dialog = OpenDialog.REACTION_FORMAT }
                ),
                SettingsActionTile(
                    id = "notifications", name = "Notifications", title = "Notifications",
                    icon = if (systemNotificationsEnabled) AppIcons.NotificationsOn else AppIcons.NotificationsOff,
                    value = if (systemNotificationsEnabled) "Sound, vibration" else "Turned off",
                    summary = if (systemNotificationsEnabled) "Sound, vibration and how they show"
                    else "Android blocks the notifications of SMS. Turn them on to see new messages.",
                    iconTint = if (systemNotificationsEnabled) null else MaterialTheme.colorScheme.error,
                    onClick = { open(context, Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                ),
                SettingsActionTile(
                    id = "blocked", name = "Blocked numbers", title = "Blocked numbers", icon = AppIcons.Block,
                    value = "Android's list", summary = "The list Android keeps for every app",
                    onClick = { open(context, context.getSystemService(TelecomManager::class.java).createManageBlockedNumbersIntent()) }
                ),
                SettingsActionTile(
                    id = "default", name = "Messaging app", title = "Messaging app", icon = AppIcons.Message,
                    value = "Default apps", summary = "The app Android uses for messages",
                    onClick = { open(context, Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                )
            ) + backup
        }
    )

    // One section's page: its name, then its tiles: the switches first, then what opens something.
    val page: @Composable ColumnScope.(SettingsSection) -> Unit = { which ->
        SettingsSectionTitle(which.title)
        val list: List<SettingsTile> = tiles[which].orEmpty() + actions[which].orEmpty()
        if (list.isNotEmpty()) SettingsTileGrid(list)
    }

    // The window decides: a list and a page side by side from Medium up, as a phone held upright
    // keeps one page. The panes take the whole width, so the readable inset is dropped.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = WidthClass.of(maxWidth) != WidthClass.COMPACT
        CompositionLocalProvider(LocalReadableInset provides if (wide) 0.dp else LocalReadableInset.current) {
            // Frontr's point 50: the title never moves (no scroll behaviour), the sections fade under it (softEdge); "Settings"
            // small and centred on the top line, no large title, no back arrow (the system's Back leaves): the sections start
            // 16 dp under it.
            // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#L599-L639
            // not ported: dockRoom, SideDockClearance and LocalDockPadding (Frontr's floating dock; SMS's Settings has none,
            // the last section clears the navigation bar instead)
            FloatingFrame(
                bottom = 0.dp,
                scroll = if (wide) detailScroll else compactScroll,
                softEdge = true,
                top = { FloatingTop("Settings") }
            ) { padding ->
                if (wide) {
                    SettingsListDetail(
                        // SettingsListDetail adds its own 24 dp: 8 dp less in the header gives the 16.
                        padding = PaddingValues(top = (padding.calculateTopPadding() - 8.dp).coerceAtLeast(0.dp)),
                        sections = SECTIONS,
                        section = section,
                        onSection = { sectionId = it.id },
                        detailScroll = detailScroll,
                        detail = { page(section) }
                    )
                } else {
                    // Scrolls at full width, rows pushed in by the readable inset, so the
                    // margins of a tablet scroll like the rest. See ReadableScroll.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(compactScroll)
                            .padding(horizontal = LocalReadableInset.current)
                    ) {
                        SettingsHeaderSpacer(padding)
                        Spacer(Modifier.height(16.dp))
                        SettingsFoldedSections(SECTIONS, open = openSection, onOpen = { openId = it?.id.orEmpty() }) { which ->
                            val list: List<SettingsTile> = tiles[which].orEmpty() + actions[which].orEmpty()
                            if (list.isNotEmpty()) SettingsTileGrid(list)
                        }
                        Spacer(Modifier.height(24.dp))
                        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                    }
                }
            }
        }
    }

    // Each dialog as Frontr's (the user, 2026-12-02): a title, at most one short line, the choices and Cancel; no host,
    // no second sentence (the relay's Toast says only that it was not added).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#DeleteFolderDialog
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#RefreshDialog
    when (dialog) {
        OpenDialog.THEME -> ChoiceDialog(
            title = "Theme",
            options = ThemeMode.entries.map { it to themeLabel(it) },
            selected = settings.themeMode,
            onPick = viewModel::setTheme,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.TEXT_SIZE -> ChoiceDialog(
            title = "Text size",
            options = TEXT_SCALES.map { it to textScaleLabel(it) },
            selected = settings.textScale,
            onPick = viewModel::setTextScale,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        // https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/settings/SettingsScreen.kt#L420-L427
        OpenDialog.LOCK -> ChoiceDialog(
            title = "Lock again",
            options = listOf(0 to "As soon as you leave", 60 to "1 minute after you leave", 300 to "5 minutes after you leave"),
            selected = settings.lockAfterSeconds,
            onPick = viewModel::setLockAfter,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.UPDATES -> ChoiceDialog(
            title = "Updates",
            options = UpdateMode.entries.map { it to updatesLabel(it) },
            selected = settings.updates,
            onPick = { mode ->
                viewModel.setUpdates(mode)
                // Installing needs Android's leave, asked when chosen.
                if (mode == UpdateMode.INSTALL && !Updates.canInstall(context)) Updates.allowInstalls(context)
            },
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.RELAY -> {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            ChoiceDialog(
                title = "Relays",
                // The ones the chat uses now are marked.
                options = run {
                    val used by androidx.compose.runtime.produceState(emptyList<String>()) { value = chat.relays() }
                    listOf("" to "Automatic") + com.yaz.sms.core.chat.Relays.known(context).map { host ->
                        host to if (used.any { it.endsWith(host) || it == host }) "$host (in use)" else host
                    }
                },
                selected = settings.relay,
                onPick = { host ->
                    viewModel.setRelay(host)
                    // A relay picked by hand joins the profile at once.
                    // addRelay's answer is told: false when the relay could not be added (offline, refused).
                    if (host.isNotBlank()) scope.launch {
                        if (!chat.addRelay(host)) android.widget.Toast.makeText(context, "Could not add this relay", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { dialog = OpenDialog.NONE }
            )
        }
        OpenDialog.UNDO -> ChoiceDialog(
            title = "Undo send",
            options = listOf(0, 2, 4, 6, 10).map { it to if (it == 0) "Off" else "$it seconds" },
            selected = settings.undoSeconds,
            onPick = viewModel::setUndoSeconds,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        // The thread's own choice list, reused for the default of new chats (Signal's DefaultTimerRow dialog).
        OpenDialog.VANISH -> com.yaz.sms.feature.thread.VanishDialog(
            settings.vanishDefault,
            title = "Vanishing messages",
            text = "For new encrypted chats",
            onPick = viewModel::setVanishDefault,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.SWIPE_LEFT -> ChoiceDialog(
            title = "Swipe left",
            options = com.yaz.sms.core.sms.SwipeAction.entries.map { it.name to it.label },
            selected = settings.swipeLeft,
            onPick = viewModel::setSwipeLeft,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.SWIPE_RIGHT -> ChoiceDialog(
            title = "Swipe right",
            options = com.yaz.sms.core.sms.SwipeAction.entries.map { it.name to it.label },
            selected = settings.swipeRight,
            onPick = viewModel::setSwipeRight,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.OWN_NUMBER -> OwnNumberDialog(
            current = settings.ownNumber.ifBlank { simNumber.orEmpty() },
            onSave = viewModel::setOwnNumber,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.REACTION_FORMAT -> ChoiceDialog(
            title = "Reactions sent to others",
            options = com.yaz.sms.data.settings.ReactionFormat.entries.map { it to reactionFormatLabel(it) },
            selected = settings.reactionFormat,
            onPick = viewModel::setReactionFormat,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.OLD_CODES -> ChoiceDialog(
            title = "Delete old codes",
            options = com.yaz.sms.core.sms.OtpAutoDeletePolicy.entries.map { it to it.label },
            selected = settings.otpAutoDeletePolicy,
            onPick = viewModel::setOldCodes,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.NONE -> Unit
    }
}

/**
 * The user's number written by hand, as AOSP Messaging's "Phone number" preference (an EditTextPreference
 * of its MMS settings, mms_phone_number_pref_key, https://android.googlesource.com/platform/packages/apps/Messaging/):
 * the field holds the SIM's number until changed; saved empty, only the SIMs' numbers count. Laid out as
 * GroupNameDialog (feature/thread/ThreadScreen.kt): a zone dialog, one field, Save and Cancel.
 */
// Internal so that NameFieldDraftScreenshotTest draws the app's own dialog, as Frontr's NameDialog is.
@Composable
internal fun OwnNumberDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    // The number already there is selected whole, as DocumentsUI's rename does
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_DocumentsUI/lineage-23.0/src/com/android/documentsui/dirlist/RenameDocumentFragment.java#RenameDocumentFragment
    val state = com.yaz.sms.ui.component.rememberDialogNameState(current, selectAll = current.isNotEmpty())
    // Only the characters of a number are kept, 24 at most, when it is read (the kit's field takes any text).
    val number = state.text.toString().filter { c -> c.isDigit() || c in "+ ()-." }.take(24)
    val valid = number.isBlank() || number.count { it.isDigit() } >= MIN_DIGITS
    val save: () -> Unit = {
        if (valid) {
            onSave(number.trim())
            onDismiss()
        }
    }
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("My number") },
        text = {
            com.yaz.sms.ui.component.DialogNameField(
                state = state, label = "Phone number", onDone = save,
                // A phone keypad (Google Messages' number field); the digit filter above stays.
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                )
            )
        },
        confirmButton = {
            BoldButton(filled = true, enabled = valid, onClick = save) { Text("Save") }
        },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Fewest digits a number written by hand has (a shorter one would match short codes). */
private const val MIN_DIGITS = 6

private fun reactionFormatLabel(format: com.yaz.sms.data.settings.ReactionFormat): String = when (format) {
    com.yaz.sms.data.settings.ReactionFormat.AUTOMATIC -> "Automatic"
    com.yaz.sms.data.settings.ReactionFormat.GOOGLE -> "Google Messages"
    com.yaz.sms.data.settings.ReactionFormat.IPHONE -> "iPhone (readable text)"
}


/** The first of these Android screens the phone has: newer ones first, the general one last. */
private fun openFirst(context: Context, vararg actions: String) {
    for (action in actions) {
        if (runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

/** An Android settings screen; some phones leave one out, then nothing happens. */
private fun open(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "Same as the system"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

// Frontr's words: "Install", one short word that never breaks inside a tile at 200 %.
// https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#updatesLabel
private fun updatesLabel(mode: UpdateMode): String = when (mode) {
    UpdateMode.OFF -> "Off"
    UpdateMode.NOTIFY -> "Notify me"
    UpdateMode.INSTALL -> "Install"
}

/** Public chatmail relays to choose from; the profile lives on one, chats work across all. */
