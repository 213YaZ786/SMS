package com.yaz.sms.core.mms

import android.content.ContentValues
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * The subject written in the composer reaches the outbox row, cleansed (MmsSubject); a filler subject is not written.
 */
@RunWith(AndroidJUnit4::class)
@org.robolectric.annotation.Config(application = android.app.Application::class, sdk = [36])
class SubjectSendTest {

    // The insert statements the shadow resolver tracks.
    // https://raw.githubusercontent.com/robolectric/robolectric/master/robolectric/src/test/java/org/robolectric/shadows/ShadowContentResolverTest.java#insert_shouldTrackInsertStatements
    private fun insert_shouldTrackInsertStatements(subject: String?): ContentValues {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val contentResolver = context.contentResolver
        val shadowContentResolver = shadowOf(contentResolver)
        MmsTransport.send(context, listOf("+33600000001"), "words", emptyList(), 1, inThread = 7L, subject = subject)
        return shadowContentResolver.insertStatements
            .map { it.contentValues }
            .first { it.containsKey(Telephony.Mms.MESSAGE_BOX) }
    }

    @Test
    fun theSubjectIsWrittenCleansed() {
        assertEquals("Lunch today", insert_shouldTrackInsertStatements("  Lunch\ntoday ").getAsString(Telephony.Mms.SUBJECT))
    }

    @Test
    fun aFillerSubjectIsNotWritten() {
        assertNull(insert_shouldTrackInsertStatements("no subject").getAsString(Telephony.Mms.SUBJECT))
    }
}
