package com.yaz.sms.core.sms

import android.app.Application
import android.content.Context
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The words of a carrier's refusal (SmsStatusReceiver.getSendErrorToastMessage, AOSP Messaging's
 * getSendErrorToastMessage naming the carrier): one short line, the carrier's name kept, never the error code (the
 * user, 2026-12-02: no code shown). The carrier's name is set as Robolectric's ShadowTelephonyManager gives it
 * (setNetworkOperatorName, https://robolectric.org/javadoc/latest/org/robolectric/shadows/ShadowTelephonyManager.html).
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/sms/SmsSender.java#getSendErrorToastMessage
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class SendErrorToastTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val telephony = shadowOf(context.getSystemService(TelephonyManager::class.java))
    private val none = SubscriptionManager.INVALID_SUBSCRIPTION_ID

    @Test
    fun `the carrier is named and its code left out`() {
        telephony.setNetworkOperatorName("Orange F")
        listOf(0, 1, 38, 41, 255, 65535).forEach { code ->
            val words = SmsStatusReceiver.getSendErrorToastMessage(context, none, code)
            assertEquals("Not sent: refused by Orange F", words)
            assertFalse(words, words.any(Char::isDigit))
        }
    }

    @Test
    fun `an unknown carrier is yours`() {
        telephony.setNetworkOperatorName("")
        val words = SmsStatusReceiver.getSendErrorToastMessage(context, none, 38)
        assertEquals("Not sent: refused by your carrier", words)
        assertFalse(words, words.any(Char::isDigit))
    }
}
