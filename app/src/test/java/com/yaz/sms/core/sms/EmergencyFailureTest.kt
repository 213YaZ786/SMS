package com.yaz.sms.core.sms

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemProperties

/**
 * A message to an emergency number that fails is told at once, with the advice to call.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/datamodel/action/ProcessSentMessageAction.java#processResult
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class EmergencyFailureTest {

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val row = Uri.parse("content://sms/84")

    @Before
    fun stores() {
        shadowOf(app as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Robolectric.setupContentProvider(NotificationLinesTest.Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(NotificationLinesTest.Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(NotificationLinesTest.Stores::class.java, Telephony.MmsSms.CONTENT_URI.authority)
        // The list the radio reads its emergency numbers from, which Robolectric's ShadowTelephonyManager reads too.
        ShadowSystemProperties.override("ril.ecclist", "112")
        SmsStatusReceiver.forget(row)
    }

    @After
    fun forget() {
        NotificationLinesTest.Stores.people = emptyList()
    }

    private fun send(result: Int) =
        SmsStatusReceiver.setResult(app, row, result, SmsStatusReceiver.NO_ERROR_CODE, 0, 1, SubscriptionManager.INVALID_SUBSCRIPTION_ID)

    private fun titles(): List<String> = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        .map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }

    @Test
    fun `a failure to an emergency number says to call`() {
        NotificationLinesTest.Stores.people = listOf("112")
        send(SmsManager.RESULT_ERROR_NO_SERVICE)
        assertTrue(titles().toString(), "Message to 112 not sent" in titles())
    }

    @Test
    fun `another number says nothing of emergencies`() {
        NotificationLinesTest.Stores.people = listOf("+33612345678")
        send(SmsManager.RESULT_ERROR_NO_SERVICE)
        assertEquals(1, titles().size)
        assertTrue(titles().none { it.startsWith("Message to") })
    }
}
