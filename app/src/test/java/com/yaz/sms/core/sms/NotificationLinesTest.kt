package com.yaz.sms.core.sms

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.dial.Numbers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * requests.md point 41: the two notifications of what did not go through each say it in one line, as Signal's failed
 * message has a title and one line (https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/notifications/v2/NotificationFactory.kt#notifyMessageDeliveryFailed):
 * a message not sent, the person's name over "Not sent, tap to try again" (the count before it when more failed, the line
 * alone as the title when nobody is named), and a picture message not downloaded, the sender's name over "Picture message
 * waiting for mobile data" (the line alone when the sender is unknown). The notifications are read from Robolectric's
 * notification manager as MutablePendingIntentsTest reads them
 * (https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowNotificationManager.java#getAllNotifications),
 * Android's SMS, MMS and conversation stores providers of the test, as that test registers them (Robolectric.setupContentProvider).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class NotificationLinesTest {

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val marie = "+33612345678"

    @Before
    fun stores() {
        shadowOf(app as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(Stores::class.java, Telephony.MmsSms.CONTENT_URI.authority)
    }

    @After
    fun forget() {
        Stores.failed = 1
        Stores.people = emptyList()
    }

    private fun posted(): Notification = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
    private fun Notification.title(): String? = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun Notification.line(): String? = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    // Nothing that reads as two sentences: no full stop, no second line.
    private fun assertOneLine(words: String?) {
        if (words == null) return
        assertFalse(words, '.' in words || '\n' in words)
    }

    @Test
    fun `a message not sent names the person over one line`() {
        Stores.people = listOf(marie)
        MessageNotifier(app).failed(Uri.parse("content://sms/41"))
        val note = posted()
        assertEquals(Numbers.format(app, marie), note.title())
        assertEquals("Not sent, tap to try again", note.line())
        assertOneLine(note.title())
        assertOneLine(note.line())
    }

    @Test
    fun `three not sent are counted on the line`() {
        Stores.people = listOf(marie)
        Stores.failed = 3
        MessageNotifier(app).failed(Uri.parse("content://sms/41"))
        assertEquals("3 not sent, tap to try again", posted().line())
    }

    @Test
    fun `nobody to name makes the line the title`() {
        MessageNotifier(app).failed(Uri.parse("content://sms/41"))
        val note = posted()
        assertEquals("Not sent, tap to try again", note.title())
        assertNull(note.line())
    }

    @Test
    fun `a picture message waiting names its sender`() {
        MessageNotifier(app).pictureFailed(marie)
        val note = posted()
        assertEquals(Numbers.format(app, marie), note.title())
        assertEquals("Picture message waiting for mobile data", note.line())
        assertOneLine(note.line())
    }

    @Test
    fun `a picture message from nobody known is the line alone`() {
        MessageNotifier(app).pictureFailed(null)
        val note = posted()
        assertEquals("Picture message waiting for mobile data", note.title())
        assertNull(note.line())
    }

    /**
     * Android's stores as MessageNotifier.failed reads them: content://sms/41 in thread 2, the thread's recipients in
     * mms-sms's conversations and canonical addresses ([people]), [failed] failed SMS rows, no failed picture message.
     */
    class Stores : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (projection == null) return null
            val cursor = MatrixCursor(projection)
            val path = uri.pathSegments
            when (uri.authority) {
                Telephony.MmsSms.CONTENT_URI.authority -> when (path.firstOrNull()) {
                    "conversations" -> cursor.addRow(arrayOf(people.indices.joinToString(" ") { (it + 5).toString() }))
                    "canonical-address" -> people.getOrNull((path.getOrNull(1)?.toIntOrNull() ?: 0) - 5)?.let { cursor.addRow(arrayOf(it)) }
                }
                Telephony.Sms.CONTENT_URI.authority ->
                    if (path.isNotEmpty()) cursor.addRow(arrayOf(2L)) else repeat(failed) { cursor.addRow(arrayOf(40L + it)) }
            }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

        companion object {
            var failed = 1
            var people: List<String> = emptyList()
        }
    }
}
