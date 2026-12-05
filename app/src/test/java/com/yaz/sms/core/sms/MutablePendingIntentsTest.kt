package com.yaz.sms.core.sms

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.BubbleActivity
import com.yaz.sms.core.mms.MmsResultReceiver
import com.yaz.sms.core.mms.MmsTransport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

// requests.md point 38: every PendingIntent of SMS that Android fills in (FLAG_MUTABLE: the sent and delivered reports of an SMS,
// the result of an MMS, the reply typed in a notification, a bubble) names its receiver, so no other app can take it or redirect it.
// Each is judged by Android's own test, PendingIntent.isNewMutableDisallowedImplicitPendingIntent (@hide, called by reflection on
// Robolectric's real PendingIntent): mutable with neither a component nor a package is refused from Android 14 for an app targeting it.
// https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.0/core/java/android/app/PendingIntent.java#isNewMutableDisallowedImplicitPendingIntent
// The PendingIntents are the ones the app's own paths make: SmsSender.send and MmsTransport.downloadStored hand theirs to
// SmsManager, whose shadow keeps the last ones, and MessageNotifier.show posts its notification to the shadow manager:
// https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowSmsManager.java#getLastSentMultipartTextMessageParams
// https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowNotificationManager.java#getAllNotifications
// Android's SMS and MMS stores are providers of the test, as PeekDraftScreenshotTest registers them (Robolectric.setupContentProvider).
// The update kit's install session (core/update/Updates.kt, a shared copy) names its receiver by package: Modules' own test.
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class MutablePendingIntentsTest {

    private val app: Context = ApplicationProvider.getApplicationContext()

    // MmsTransport hands the download's file to Android through FileProvider, whose roots stay in a static cache made from the
    // files folder of the first test that asked; Robolectric gives every test a folder of its own, so the cache is emptied before
    // and after, as PageTopScreenshotTest does:
    // https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
    @Before
    @After
    fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    private fun isNewMutableDisallowedImplicitPendingIntent(flags: Int, intent: Intent): Boolean =
        ReflectionHelpers.callStaticMethod(
            PendingIntent::class.java, "isNewMutableDisallowedImplicitPendingIntent",
            ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType, flags),
            ReflectionHelpers.ClassParameter.from(Intent::class.java, intent),
            ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, false)
        )

    // Mutable, allowed by Android's test, and aimed at [receiver] of this app.
    private fun assertExplicit(pending: PendingIntent?, receiver: Class<*>) {
        assertNotNull(pending)
        val shadow = shadowOf(pending)
        assertTrue((shadow.flags and PendingIntent.FLAG_MUTABLE) != 0)
        assertFalse(isNewMutableDisallowedImplicitPendingIntent(shadow.flags, shadow.savedIntent))
        assertEquals(ComponentName(app, receiver), shadow.savedIntent.component)
        // The test itself refuses an implicit one.
        assertTrue(isNewMutableDisallowedImplicitPendingIntent(shadow.flags, Intent(shadow.savedIntent).setComponent(null)))
    }

    // A message long enough for two parts: a sent report for each, a delivery report for the last. Sent on the SIM of
    // subscription 1, as a phone with a SIM picks it: without a subscription SmsManager asks Android's SMS service (none on the
    // JVM) which one is preferred (SmsManager.getSubscriptionId), and SmsManager keeps one instance per context and subscription,
    // the one whose shadow holds the parts:
    // https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.0/telephony/java/android/telephony/SmsManager.java#getSmsManagerForContextAndSubscriptionId
    @Test
    fun `an SMS's reports name SmsStatusReceiver`() {
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        val text = "The documents are ready, I left them at the reception desk on the ground floor. " +
            "Please come and take them before noon tomorrow, the office closes early for the holidays."
        assertNotNull(SmsSender.send(app, "+33612345678", text, subId = 1, inThread = 2L))
        val sim = app.getSystemService(SmsManager::class.java).createForSubscriptionId(1)
        val params = shadowOf(sim).lastSentMultipartTextMessageParams
        assertNotNull(params)
        assertEquals(2, params.sentIntents.size)
        params.sentIntents.forEach { assertExplicit(it, SmsStatusReceiver::class.java) }
        val delivery = params.deliveryIntents.filterNotNull()
        assertEquals(1, delivery.size)
        delivery.forEach { assertExplicit(it, SmsStatusReceiver::class.java) }
    }

    // The download of a picture message kept as an announcement (the sent one takes the same report).
    @Test
    fun `an MMS's result names MmsResultReceiver`() {
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        assertTrue(MmsTransport.downloadStored(app, 7L))
        val params = shadowOf(app.getSystemService(SmsManager::class.java)).lastDownloadedMultimediaMessageParams
        assertNotNull(params)
        assertExplicit(params.downloadedIntent, MmsResultReceiver::class.java)
    }

    // The notification of an unread message: its Reply names NotificationActions, its bubble BubbleActivity; the others are immutable.
    @Test
    fun `a notification's reply and bubble name their receivers`() {
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        shadowOf(app as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        MessageNotifier(app).show(2L)
        val notification = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        val reply = notification.actions.single { it.remoteInputs?.isNotEmpty() == true }
        assertExplicit(reply.actionIntent, NotificationActions::class.java)
        assertExplicit(notification.bubbleMetadata?.intent, BubbleActivity::class.java)
        val others = notification.actions.filter { it !== reply }.map { it.actionIntent } + notification.contentIntent
        others.forEach { assertTrue((shadowOf(it).flags and PendingIntent.FLAG_IMMUTABLE) != 0) }
    }

    /**
     * Android's SMS and MMS stores as the three paths read them: an unread message in thread 2, a new row for each SMS written,
     * and the announcement 7 of a picture message (its location, no subscription, its transaction, its sender), each column of
     * the projection asked filled by name.
     */
    class Stores : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (projection == null) return null
            val cursor = MatrixCursor(projection)
            val mms = uri.authority == Telephony.Mms.CONTENT_URI.authority
            cursor.addRow(projection.map { column ->
                when (column) {
                    Telephony.Sms.ADDRESS -> "+33612345678"
                    Telephony.Sms.BODY -> "Leaving in ten minutes"
                    Telephony.Sms.DATE -> 1_700_000_000_000L
                    Telephony.Sms.TYPE -> Telephony.Sms.MESSAGE_TYPE_INBOX
                    Telephony.Mms.CONTENT_LOCATION -> "https://mms.example.org/m/7"
                    Telephony.Mms.SUBSCRIPTION_ID -> -1
                    Telephony.Mms.TRANSACTION_ID -> "T7"
                    Telephony.Mms.EXPIRY -> 0L
                    else -> null
                }
            })
            // The MMS store answers only the rows asked by id (content://mms/7, its addr): no unread picture message.
            return if (mms && uri.pathSegments.firstOrNull()?.toLongOrNull() == null) MatrixCursor(projection) else cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = Uri.withAppendedPath(uri, "41")
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 1
    }
}
