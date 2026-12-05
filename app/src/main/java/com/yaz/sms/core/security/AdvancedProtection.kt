package com.yaz.sms.core.security

import android.content.Context
import android.os.Build
import android.security.advancedprotection.AdvancedProtectionManager
import com.yaz.sms.data.settings.Settings

/**
 * Android's Advanced Protection (Android 16 and later), the switch for people who may be targeted. While it is on, SMS
 * keeps three settings at their safest whatever their switches say: Screen security on, Check links on, media from
 * unknown numbers waiting for a tap. Read when an activity starts (MainActivity, BubbleActivity), never through a
 * callback: nothing listens while the app is in the background.
 *
 * [isOn] asks Android's manager, under QUERY_ADVANCED_PROTECTION_MODE:
 * https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.0/core/java/android/security/advancedprotection/AdvancedProtectionManager.java#isAdvancedProtectionEnabled
 * as ReFra's monitor reads it (Apache-2.0): Android 16 first, the application's manager, any failure leaving it off.
 * https://github.com/IacobIonut01/ReFra/blob/main/app/core/domain/src/androidMain/kotlin/com/dot/gallery/core/security/AdvancedProtectionMonitor.kt#AdvancedProtectionMonitor
 * not ported: isAdvancedProtectionEnabled (Android's own method, called as it is from isOn)
 * not ported: register, onAdvancedProtectionChanged, registerAdvancedProtectionCallback (the callback: nothing listens in the background)
 * not ported: enabled, isEnabled, initialized (ReFra's state for the app's life: SettingsStore keeps what the last activity read)
 * not ported: printDebug (no log of it)
 */
object AdvancedProtection {

    // ReFra's init and register in one read: the version, the application's manager, its answer.
    fun isOn(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        return runCatching {
            val manager = context.applicationContext.getSystemService(AdvancedProtectionManager::class.java) ?: return false
            manager.isAdvancedProtectionEnabled
        }.getOrDefault(false)
    }

    /**
     * The settings in effect: [settings] as stored, the three held at their safest while [aapm] is on; the stored values
     * are left untouched and are back once it is off. ReFra's getSandboxedDecode, the stored preference combined with the
     * monitor's state (pref || aapm):
     * https://github.com/IacobIonut01/ReFra/blob/main/app/core/ui/src/androidMain/kotlin/com/dot/gallery/core/Settings.kt#getSandboxedDecode
     * not ported: getSandboxedDecode (a DataStore flow combined with the monitor's: SettingsStore applies this to its own state)
     */
    fun effective(settings: Settings, aapm: Boolean): Settings =
        if (!aapm) settings
        else settings.copy(
            screenSecurity = settings.screenSecurity || aapm,
            checkLinks = settings.checkLinks || aapm,
            showStrangerMedia = settings.showStrangerMedia && !aapm
        )
}
