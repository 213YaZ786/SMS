package com.yaz.sms.core.sms

import android.Manifest
import android.app.Application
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
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.settings.TrashStore
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.data.sms.Messages
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.thread.getDefaultSelfParticipant
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// Unknown senders, old codes and the SIM a composer starts on, each with its setting on and off. The store is a provider of
// the test and the notification read from the shadow manager, as MutablePendingIntentsTest does:
// https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/core/sms/MutablePendingIntentsTest.kt
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class SendersAndOldCodesTest {

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val store: SettingsStore get() = GlobalContext.get().get()

    @Before
    fun start() {
        listOf("settings.json", "trash.json").forEach { File(app.filesDir, it).delete() }
        Stores.rows = emptyList()
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        startKoin {
            androidContext(app)
            modules(appModule)
        }
    }

    @After
    fun stop() = stopKoin()

    private fun talk(thread: Long, address: String) = Conversation(thread, address, "hi", thread, 1, false, false)

    @Test
    fun `a code is told apart, a contact and a sender written to are personal`() {
        val nobody = ContactLookup { false }
        assertEquals(Category.UNKNOWN, rawCategorize("+33600000000", "Call me back", nobody))
        assertEquals(Category.OTP, rawCategorize("+33600000000", "Your code is 482913", nobody))
        assertEquals(Category.PERSONAL, rawCategorize("+33600000000", "Call me back", { true }))
        assertEquals(Category.PERSONAL, rawCategorize("+33600000000", "Call me back", nobody, sentToSender = true))
    }

    @Test
    fun `unknown senders leave the list for their own place, only when there are some`() {
        val all = listOf(talk(2, "+33600000002"), talk(1, "+33600000001"))
        fun ids(filter: Filter, unknown: Set<Long>, spam: Set<Long> = emptySet()) =
            Lists.shown(all, filter, emptyList(), emptyMap(), spam = spam, unknown = unknown).map { it.threadId }
        // Off: the set is empty.
        assertEquals(listOf(2L, 1L), ids(Filter.ALL, emptySet()))
        assertEquals(emptyList<Long>(), ids(Filter.UNKNOWN, emptySet()))
        assertEquals(listOf(1L), ids(Filter.ALL, setOf(2L)))
        assertEquals(listOf(1L), ids(Filter.UNREAD, setOf(2L)))
        assertEquals(listOf(2L), ids(Filter.UNKNOWN, setOf(2L)))
        // Spam wins.
        assertEquals(listOf(2L), ids(Filter.SPAM, setOf(2L), spam = setOf(2L)))
        assertEquals(emptyList<Long>(), ids(Filter.UNKNOWN, setOf(2L), spam = setOf(2L)))
    }

    private fun notify(body: String, on: Boolean): String? {
        store.update { it.copy(filterUnknown = on, spamProtection = false) }
        Stores.rows = listOf(Line(1, 2, body, 1_700_000_000_000L, read = false))
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        MessageNotifier(app).show(2L)
        return shadowOf(manager).allNotifications.single().group
    }

    @Test
    fun `an unknown sender notifies without sound, but not with a code`() {
        shadowOf(app as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS)
        // NotificationCompat's setSilent puts the notification in the group "silent".
        assertEquals("silent", notify("Call me back", on = true))
        assertNotEquals("silent", notify("Call me back", on = false))
        assertNotEquals("silent", notify("Your code is 482913", on = true))
        shadowOf(app as Application).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertNotEquals("silent", notify("Call me back", on = true))
    }

    private fun run(now: Long) {
        val trash: TrashStore = GlobalContext.get().get()
        OtpAutoDeleteWorker({ Messages.messagesOlderThan(app, it, setOf("sms/7")) }, trash, store).doWork(now)
    }

    @Test
    fun `old codes go to the Trash only when asked, and only conversations of nothing else`() {
        val now = 1_800_000_000_000L
        val old = now - 10L * 24 * 60 * 60 * 1000
        val code = "Your code is 482913"
        Stores.rows = listOf(
            Line(1, 1, code, old),
            Line(2, 2, code, old), Line(3, 2, "Thanks", old, type = Telephony.Sms.MESSAGE_TYPE_SENT),
            Line(4, 3, code, old, read = false),
            Line(5, 4, code, now - 1000),
            Line(6, 5, "See you", old),
            Line(7, 6, code, old)
        )
        val trash: TrashStore = GlobalContext.get().get()
        run(now)
        assertEquals("Never by default", emptySet<Long>(), trash.items.value.keys)
        store.update { it.copy(otpAutoDeletePolicy = OtpAutoDeletePolicy.DAYS_3) }
        run(now)
        assertEquals(setOf(1L), trash.items.value.keys)
        // Restored by hand: it stays.
        trash.restore(listOf(1L))
        run(now)
        assertEquals(emptySet<Long>(), trash.items.value.keys)
    }

    @Test
    fun `a composer starts on the SIM picked, else the last message's, else the default`() {
        val two = listOf(4, 9)
        assertEquals(1, getDefaultSelfParticipant(two, selfId = 9, subId = 4, defaultSubId = 4))
        assertEquals(1, getDefaultSelfParticipant(two, selfId = null, subId = 9, defaultSubId = 4))
        assertEquals(1, getDefaultSelfParticipant(two, selfId = null, subId = null, defaultSubId = 9))
        // A SIM since taken out.
        assertEquals(1, getDefaultSelfParticipant(two, selfId = 7, subId = 9, defaultSubId = 4))
        assertEquals(0, getDefaultSelfParticipant(listOf(4), selfId = 9, subId = 9, defaultSubId = 4))
    }

    class Line(val id: Long, val thread: Long, val body: String, val date: Long, val type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX, val read: Boolean = true)

    class Stores : ContentProvider() {
        companion object {
            var rows: List<Line> = emptyList()
        }

        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (projection == null) return null
            val cursor = MatrixCursor(projection)
            // No picture message, nothing sent.
            if (uri.authority == Telephony.Mms.CONTENT_URI.authority || uri.path.orEmpty().startsWith("/sent")) return cursor
            rows.forEach { r ->
                cursor.addRow(projection.map { column ->
                    when (column) {
                        Telephony.Sms._ID -> r.id
                        Telephony.Sms.THREAD_ID -> r.thread
                        Telephony.Sms.ADDRESS -> "+33600000000"
                        Telephony.Sms.BODY -> r.body
                        Telephony.Sms.DATE -> r.date
                        Telephony.Sms.TYPE -> r.type
                        Telephony.Sms.READ -> if (r.read) 1 else 0
                        else -> null
                    }
                })
            }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
