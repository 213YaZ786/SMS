package com.yaz.sms.core.call

import android.app.Application
import android.content.Context
import android.telecom.DisconnectCause
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * requests.md point 70: the cause the encrypted line's connection ends with when the other side ends the call, as
 * Delta Chat's CallCoordinator.onCallEnded decides shouldNotifyMissed. A call still ringing ends MISSED, so Telecom
 * logs it missed; a call answered ends REMOTE.
 * https://raw.githubusercontent.com/deltachat/deltachat-android/main/src/main/java/org/thoughtcrime/securesms/calls/CallCoordinator.java#onCallEnded
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class MissedCauseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun forget() {
        CallBook.connection = null
        CallBook.set(null)
    }

    // https://raw.githubusercontent.com/deltachat/deltachat-android/main/src/main/java/org/thoughtcrime/securesms/calls/CallCoordinator.java#onCallEnded
    private fun endedWith(incoming: Boolean, phase: Phase): Int {
        CallBook.set(ChatCall(phone = "+33612345678", video = false, incoming = incoming, phase = phase, msgId = 70))
        val connection = ChatConnection(context)
        CallBook.connection = connection
        CallLine.onCallEnded(context, 70)
        return connection.disconnectCause.code
    }

    @Test
    fun `a call left ringing ends missed`() {
        assertEquals(DisconnectCause.MISSED, endedWith(incoming = true, phase = Phase.RINGING))
    }

    @Test
    fun `a call answered ends as the other side's`() {
        assertEquals(DisconnectCause.REMOTE, endedWith(incoming = true, phase = Phase.ACTIVE))
    }

    @Test
    fun `a call we made and nobody took is not a missed one`() {
        assertEquals(DisconnectCause.REMOTE, endedWith(incoming = false, phase = Phase.CONNECTING))
    }
}
