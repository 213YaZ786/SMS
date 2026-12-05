package com.yaz.sms.core.mms

import android.app.Application
import android.telephony.SmsManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.mms.pdu.PduHeaders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The words a failed picture message is told with (MmsTransport.getFailureReason, after AOSP Messaging's
 * ProcessSentMessageAction.processResult): a few words for every answer Android and the carrier can give, never a code
 * or an HTTP status (the user, 2026-12-02), so the Toast "Not sent: <reason>" holds no digit. The result codes are
 * SmsManager's MMS_ERROR_* (https://developer.android.com/reference/android/telephony/SmsManager#MMS_ERROR_HTTP_FAILURE),
 * the response statuses those of OMA-MMS-ENC (PduHeaders).
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/datamodel/action/ProcessSentMessageAction.java#L201-L289
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class MmsFailureReasonTest {

    private val results = listOf(
        0,
        SmsManager.MMS_ERROR_UNSPECIFIED,
        SmsManager.MMS_ERROR_INVALID_APN,
        SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS,
        SmsManager.MMS_ERROR_HTTP_FAILURE,
        SmsManager.MMS_ERROR_IO_ERROR,
        SmsManager.MMS_ERROR_RETRY,
        SmsManager.MMS_ERROR_CONFIGURATION_ERROR,
        SmsManager.MMS_ERROR_NO_DATA_NETWORK,
        SmsManager.MMS_ERROR_INVALID_SUBSCRIPTION_ID,
        SmsManager.MMS_ERROR_INACTIVE_SUBSCRIPTION,
        SmsManager.MMS_ERROR_DATA_DISABLED,
        SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER
    )
    private val statuses = listOf(
        0,
        -2,
        PduHeaders.RESPONSE_STATUS_ERROR_TRANSIENT_FAILURE,
        PduHeaders.RESPONSE_STATUS_ERROR_CONTENT_NOT_ACCEPTED,
        PduHeaders.RESPONSE_STATUS_ERROR_PERMANENT_FAILURE,
        PduHeaders.RESPONSE_STATUS_ERROR_PERMANENT_CONTENT_NOT_ACCEPTED
    )
    private val https = listOf(0, 400, 403, 404, 413, 500, 503)

    @Test
    fun `every reason is a few words without a digit`() {
        for (raw in statuses) for (result in results) for (http in https) {
            val reason = MmsTransport.getFailureReason(raw, result, http)
            val shown = "Not sent: $reason"
            assertTrue(shown, reason.isNotBlank() && reason.length <= 32)
            assertFalse(shown, shown.any(Char::isDigit))
        }
    }

    @Test
    fun `the known answers read as before`() {
        assertEquals("too large for your carrier", MmsTransport.getFailureReason(-2, 0, 0))
        assertEquals("too large for your carrier", MmsTransport.getFailureReason(0, SmsManager.MMS_ERROR_HTTP_FAILURE, 413))
        assertEquals("no connection", MmsTransport.getFailureReason(0, SmsManager.MMS_ERROR_NO_DATA_NETWORK, 0))
        assertEquals("no MMS settings for your carrier", MmsTransport.getFailureReason(0, SmsManager.MMS_ERROR_INVALID_APN, 0))
        assertEquals("refused by your carrier", MmsTransport.getFailureReason(0, SmsManager.MMS_ERROR_HTTP_FAILURE, 500))
    }
}
