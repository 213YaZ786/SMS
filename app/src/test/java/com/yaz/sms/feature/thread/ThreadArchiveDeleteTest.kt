package com.yaz.sms.feature.thread

// Point 67: the conversation's More menu archives, unarchives and moves to the Trash, as the list does, then back to the
// list. The conversation drawn over the stores and Koin as SendLaterPlaceTest draws it, the menu opened as
// MoreMenuAndPageEndTest opens it.
// https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/SendLaterPlaceTest.kt
// https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/MoreMenuAndPageEndTest.kt
import android.Manifest
import android.app.Application
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.settings.TrashStore
import com.yaz.sms.data.sms.Messages
import com.yaz.sms.di.appModule
import com.yaz.sms.screenshot.PageTopScreenshotTest
import com.yaz.sms.ui.theme.AppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class ThreadArchiveDeleteTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var back = 0

    // Android's conversations view, which PageTopScreenshotTest's stores do not answer: the one conversation, thread 2, as
    // MutablePendingIntentsTest answers its stores with a MatrixCursor.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/core/sms/MutablePendingIntentsTest.kt
    class Threads : android.content.ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(uri: android.net.Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): android.database.Cursor? {
            val cursor = android.database.MatrixCursor(projection ?: return null)
            if (uri.path == "/conversations" && uri.query == null) cursor.addRow(projection.map { column ->
                when (column) {
                    "tid" -> 2L
                    "_id" -> 23L
                    "normalized_date" -> 1_791_000_120_000L
                    Telephony.Sms.BODY -> "On se voit demain"
                    Telephony.Sms.ADDRESS -> "+33612345678"
                    Telephony.Sms.TYPE -> Telephony.Sms.MESSAGE_TYPE_INBOX
                    else -> null
                }
            })
            return cursor
        }

        override fun getType(uri: android.net.Uri): String? = null
        override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
        override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, ContactsContract.AUTHORITY)
        Robolectric.setupContentProvider(Threads::class.java, "mms-sms")
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)
        forget()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
        forget()
    }

    // SendLaterPlaceTest's forgetFileRoots, and the settings and the Trash an earlier test left.
    private fun forget() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
        File(compose.activity.filesDir, "settings.json").delete()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(2_000L)
        compose.waitForIdle()
    }

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun openMore() {
        compose.onNode(hasContentDescription("More") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    // The conversation 2, once the store has its conversations.
    private fun show() {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) { ThreadScreen(threadId = 2, address = "+33612345678", draft = "", onBack = { back++ }) }
        }
        val messages: Messages = GlobalContext.get().get()
        compose.waitUntil(timeoutMillis = 10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            messages.conversations.value.any { it.threadId == 2L }
        }
        settle()
    }

    @Test
    fun archiveLeavesForTheListAndUnarchiveStays() {
        show()
        val store: SettingsStore = GlobalContext.get().get()
        openMore()
        press("Archive")
        assertTrue(2L in store.current.archived)
        assertEquals(1, back)
        openMore()
        press("Unarchive")
        assertTrue(2L !in store.current.archived)
        assertEquals(1, back)
    }

    @Test
    fun deleteAsksThenMovesToTheTrash() {
        show()
        val trash: TrashStore = GlobalContext.get().get()
        openMore()
        press("Delete")
        assertEquals(0, back)
        press("Move to trash")
        assertTrue(2L in trash.items.value)
        assertEquals(1, back)
        trash.restore(listOf(2L))
    }
}
