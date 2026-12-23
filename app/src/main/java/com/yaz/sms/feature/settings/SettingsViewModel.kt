package com.yaz.sms.feature.settings

import androidx.lifecycle.ViewModel
import com.yaz.sms.core.update.UpdateMode
import com.yaz.sms.data.settings.Settings
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.settings.ThemeMode
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(val store: SettingsStore) : ViewModel() {

    val settings: StateFlow<Settings> = store.settings

    fun setTheme(mode: ThemeMode) = store.update { it.copy(themeMode = mode) }
    fun setPureBlack(on: Boolean) = store.update { it.copy(pureBlack = on) }
    fun setGlass(on: Boolean) = store.update { it.copy(glass = on) }
    // Dialer's setLeftHanded, the two sides kept as FlorisBoard's OneHandedMode (Settings.oneHandedMode):
    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/settings/SettingsViewModel.kt#setLeftHanded
    fun setLeftHanded(on: Boolean) = store.update { it.copy(oneHandedMode = if (on) com.yaz.sms.ui.component.OneHandedMode.START else com.yaz.sms.ui.component.OneHandedMode.END) }
    fun setTextScale(scale: Float) = store.update { it.copy(textScale = scale) }
    fun setUpdates(mode: UpdateMode) = store.update { it.copy(updates = mode) }
    // Signal's Screen security setting, one switch kept in the settings store; the windows apply it (applyScreenSecurity):
    // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/components/settings/app/privacy/PrivacySettingsEntry.kt#applyScreenSecurity
    fun setScreenSecurity(enabled: Boolean) = store.update { it.copy(screenSecurity = enabled) }
    // https://raw.githubusercontent.com/signalapp/Signal-Android/main/app/src/main/java/org/thoughtcrime/securesms/components/settings/app/privacy/advanced/AdvancedPrivacySettingsFragment.kt#AdvancedPrivacySettingsFragment
    fun setCallsInWebView(on: Boolean) = store.update { it.copy(callsInWebView = on) }
    // https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/settings/SettingsViewModel.kt#setLock
    fun setLock(on: Boolean) = store.update { it.copy(lock = on) }
    // https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/settings/SettingsViewModel.kt#setLockAfter
    fun setLockAfter(seconds: Int) = store.update { it.copy(lockAfterSeconds = seconds) }
    fun setQuietSales(on: Boolean) = store.update { it.copy(quietSales = on) }
    // A Boolean preference set from a switch, as Fossify Messages' blockUnknownNumbers
    // (https://github.com/FossifyOrg/Messages, helpers/Config.kt and SettingsActivity.kt).
    fun setSpamProtection(on: Boolean) = store.update { it.copy(spamProtection = on) }
    // Setters as setSpamProtection, for the unknown senders, the old codes and the voice written out.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/settings/SettingsViewModel.kt#setSpamProtection
    fun setFilterUnknown(on: Boolean) = store.update { it.copy(filterUnknown = on) }
    fun setOldCodes(policy: com.yaz.sms.core.sms.OtpAutoDeletePolicy) = store.update { it.copy(otpAutoDeletePolicy = policy) }
    fun setVoiceToText(on: Boolean) = store.update { it.copy(voiceToText = on) }
    fun setAutoMmsDownload(on: Boolean) = store.update { it.copy(autoMmsDownload = on) }
    fun setAutoMmsRoaming(on: Boolean) = store.update { it.copy(autoMmsRoaming = on) }
    // AOSP Messaging's delivery reports preference, saved from its switch (PerSubscriptionSettingsActivity):
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/sms/MmsUtils.java#isDeliveryReportRequired
    fun setDeliveryReports(on: Boolean) = store.update { it.copy(deliveryReports = on) }
    // The same setter as the ones above, for Signal-Android's media auto-download choice.
    fun setShowStrangerMedia(on: Boolean) = store.update { it.copy(showStrangerMedia = on) }
    fun setRichChat(on: Boolean) = store.update { it.copy(richChat = on) }
    fun setRelay(relay: String) = store.update { it.copy(relay = relay) }
    fun setUndoSeconds(seconds: Int) = store.update { it.copy(undoSeconds = seconds) }
    // The same setter as setUndoSeconds, for Signal-Android's default timer for new chats
    // (https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/keyvalue/SettingsValues.kt, universalExpireTimer).
    fun setVanishDefault(seconds: Int) = store.update { it.copy(vanishDefault = seconds) }
    fun setSwipeLeft(name: String) = store.update { it.copy(swipeLeft = name) }
    fun setSwipeRight(name: String) = store.update { it.copy(swipeRight = name) }
    fun setCheckLinks(on: Boolean) = store.update { it.copy(checkLinks = on) }
    fun setTranscribeVoice(on: Boolean) = store.update { it.copy(transcribeVoice = on) }
    // Settings > Guide: the welcome pages again. Taken from Dialer's replayGuide
    // (https://github.com/213YaZ786/Dialer/blob/main/app/src/main/java/com/yaz/dialer/feature/settings/SettingsViewModel.kt).
    fun replayGuide() = store.update { it.copy(welcomeSeen = false) }
    fun setShareCard(on: Boolean) = store.update { it.copy(shareCard = on) }
    // The same setter as the ones above; the engine takes it through RichChat.applyReadReceipts.
    // Delta Chat Android: ChatsPreferenceFragment.ReadReceiptToggleListener.
    fun setReadReceipts(on: Boolean) = store.update { it.copy(readReceipts = on) }
    // A text preference saved as written, cleaned to a phone number's characters
    // (AOSP Messaging's "Phone number" preference, EditTextPreference of its MMS settings).
    fun setOwnNumber(number: String) = store.update { it.copy(ownNumber = number) }
    // A choice kept by name, as the swipe actions above; Quik's reactionSendFormat (PR #846, Preferences.kt).
    fun setReactionFormat(format: com.yaz.sms.data.settings.ReactionFormat) = store.update { it.copy(reactionFormat = format) }
}
