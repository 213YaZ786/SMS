package com.yaz.sms

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.yaz.sms.core.security.AdvancedProtection
import com.yaz.sms.core.security.AppLock
import com.yaz.sms.feature.main.Locked
import com.yaz.sms.core.security.applyScreenSecurity
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.feature.thread.ThreadScreen
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.ui.theme.AppSurface
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** A conversation in a floating bubble, over the other apps. Not exported: only its own notification opens it. */
class BubbleActivity : ComponentActivity() {
    private val settings: SettingsStore by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val thread = intent.getLongExtra(MainActivity.EXTRA_THREAD, -1L).takeIf { it >= 0 }
        val address = intent.getStringExtra(MainActivity.EXTRA_ADDRESS).orEmpty()
        // The bubble shows messages too: Screen security as MainActivity, Signal's
        // https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/components/settings/app/privacy/PrivacySettingsEntry.kt#applyScreenSecurity
        // and from Android 13 the recent apps screen told to keep no picture of it, as MainActivity tells it.
        lifecycleScope.launch {
            // Held on too while the app lock is.
            settings.settings.map { it.screenSecurity || (it.lock && AppLock.possible(this@BubbleActivity)) }.distinctUntilChanged().collect { enabled ->
                applyScreenSecurity(this@BubbleActivity, enabled)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!enabled)
            }
        }
        setContent {
            // The bubble shows messages too: behind the app lock as MainActivity.
            // https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/feature/main/Locked.kt#Locked
            AppSurface {
                Locked {
                    ReadableScroll { ThreadScreen(threadId = thread, address = address, draft = "", onBack = { finish() }, bubble = true) }
                }
            }
        }
    }

    // Android's Advanced Protection read as MainActivity reads it, each time the bubble opens: Android's manager, asked again
    // rather than followed by a callback (core/security/AdvancedProtection).
    // https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.0/core/java/android/security/advancedprotection/AdvancedProtectionManager.java#isAdvancedProtectionEnabled
    override fun onStart() {
        super.onStart()
        settings.setAdvancedProtection(AdvancedProtection.isOn(this))
    }
}
