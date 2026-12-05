package com.yaz.sms.screenshot

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Telephony
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.Filter
import com.yaz.sms.core.sms.SwipeAction
import com.yaz.sms.data.settings.StarStore
import com.yaz.sms.data.sms.Box as MessageBox
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.data.sms.Message
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.compose.NewMessageScreen
import com.yaz.sms.feature.conversations.ComposeButtonRoom
import com.yaz.sms.feature.conversations.ConversationLine
import com.yaz.sms.feature.conversations.FilterCapsule
import com.yaz.sms.feature.conversations.LINE_WIDTH
import com.yaz.sms.feature.conversations.ListTopRow
import com.yaz.sms.feature.main.TabFrame
import com.yaz.sms.feature.thread.SharedPage
import com.yaz.sms.feature.thread.StarredPage
import com.yaz.sms.feature.thread.ThreadScreen
import com.yaz.sms.ui.component.PageGutter
import org.junit.After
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
import org.robolectric.annotation.GraphicsMode

/**
 * Requests.md point 36 (Suite U10): the pages without a back arrow, each title bare and pinned, every row on the page
 * gutter, drawn by their real composables on a phone and a tablet, by day and by night, with "Glass effects" off, right to
 * left, at 200 % text and on a 360 dp phone (ScreenshotBase):
 * - thread: ThreadScreen, the face at the centre and the calls at the end, a short conversation of five bubbles;
 * - starred and starred_empty: StarredPage, "Starred messages" alone at its top;
 * - shared: SharedPage, "Shared with ..." alone at its top, the kinds under it;
 * - new_message: NewMessageScreen, "New message" with the group button at its end;
 * - list_archive: the list in the Archive as ConversationsScreen lays it, TabFrame with no arrow, the filter capsule on
 *   Archive, the archived cards on the page gutter.
 * Android's SMS store and the contacts are providers of the test registered under their authorities, as this app's
 * PeekDraftScreenshotTest feeds Peek (Robolectric's setupContentProvider), the permissions to read them granted, and Koin
 * started with the app's own module, as SettingsScreenshotTest does. The Archive is drawn from ConversationsScreen's own
 * pieces (TabFrame, FilterCapsule, ConversationLine, its gutter): the screen itself keeps its filter in saved state, which
 * a test cannot set to Archive without the menu's window.
 *
 * Ports:
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostPageScreenshotTest.kt#PostPageScreenshotTest
 * (a page drawn by its real composable over fixed data, Koin started with the app's module)
 * https://github.com/robolectric/robolectric/blob/master/robolectric/src/main/java/org/robolectric/Robolectric.java#setupContentProvider
 * (a provider created and registered under an authority, so a ContentResolver query reaches it)
 * not ported: scrolled, statusBarThenSwipe, sendInsets, dispatchApplyWindowInsets (no page here scrolls under the status bar)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the app's own starts the chat engine, none of the screen's business.
@Config(application = Application::class, sdk = [36])
class PageTopScreenshotTest : ScreenshotBase() {

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(Stores::class.java, ContactsContract.AUTHORITY)
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)
        forgetFileRoots()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
        forgetFileRoots()
    }

    // FileProvider keeps each authority's roots in a static cache (sCache, filled by getPathStrategy) made from the files
    // folder of the first test that asked; Robolectric gives every test a folder of its own, so the cache is emptied before
    // the composer asks for its camera file (Composer.kt's getTemporaryUri) and again after, for the tests that follow.
    // https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    // Every variant of one page: the four pictures, Glass effects off, right to left, then the two edges.
    private fun every(name: String, window: Boolean = false, interact: () -> Unit = {}, body: @Composable () -> Unit) {
        capture(name, interact = interact, window = window) { body() }
        capture(name, interact = interact, window = window, plain = true) { body() }
        capture(name, interact = interact, window = window, rtl = true) { body() }
        captureEdge(name, interact = interact, window = window) { body() }
    }

    // The page reads its stores off the main thread: the picture waits until [text] is shown, then frames pass to settle,
    // as PeekDraftScreenshotTest's capture.
    private fun until(text: String): () -> Unit = {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    @Test
    fun thread() = every("thread", interact = until("devant la gare")) {
        ThreadScreen(threadId = 2, address = MARIE, draft = "", onBack = {})
    }

    @Test
    fun starred() {
        val stars = GlobalContext.get().get<StarStore>()
        listOf("sms/23" to 2L, "sms/25" to 2L, "sms/31" to 3L).forEach { (uid, thread) -> stars.toggle(uid, thread) }
        every("starred", window = true, interact = until("devant la gare")) {
            StarredPage(thread = null, titleOf = { m -> NAMES[m.address] ?: m.address }, onOpen = {}, onClose = {})
        }
    }

    @Test
    fun starredEmpty() = every("starred_empty", window = true, interact = until("No starred messages")) {
        StarredPage(thread = null, titleOf = { m -> m.address }, onOpen = {}, onClose = {})
    }

    // What Marie-Christine and the user shared: a link, a date and a code, so the kinds show under the title.
    private val talk = Stores.ROWS.filter { it.thread == 2L }.map { r ->
        Message(r.id, r.thread, r.address, r.body, r.date, if (r.type == Telephony.Sms.MESSAGE_TYPE_SENT) MessageBox.SENT else MessageBox.RECEIVED, read = true, delivered = true, subId = 1)
    }

    @Test
    fun shared() = every("shared", window = true) {
        SharedPage(NAMES.getValue(MARIE), talk, stranger = { false }) {}
    }

    @Test
    fun newMessage() = every("new_message", interact = until("Valentina Ivanova")) {
        NewMessageScreen(onBack = {}, onPick = {})
    }

    // The archived conversations, the longest name, an Arabic one and a short code among them.
    private val archived = listOf(
        Conversation(4, "+2348031234567", "Call me back when you can, it is about the contract and the signature", 1_791_000_000_000L, 0, fromMe = false, failed = false) to "Marie-Christine Delacroix-Beaumont and her whole family",
        Conversation(5, FATIMA, "العشاء محجوز للساعة السابعة", 1_790_900_000_000L, 0, fromMe = false, failed = false) to "فاطمة الزهراء",
        Conversation(6, "+34612345678", "Meeting moved to Friday", 1_790_800_000_000L, 0, fromMe = true, failed = false) to "Sofía García",
        Conversation(7, "38600", "Your parcel is on its way", 1_790_700_000_000L, 0, fromMe = false, failed = false) to null
    )

    // ConversationsScreen in the Archive: TabFrame as it is called there (the title, no leading, the filter capsule in the
    // centre), and the list's column of cards on the page gutter (its LazyColumn, one column on a phone, LINE_WIDTH wide).
    @Composable
    private fun Archive() {
        val listState = rememberLazyListState()
        TabFrame(
            title = "Archive",
            onOpenSettings = {},
            scroll = listState,
            center = {
                ListTopRow(open = false, query = "", onQuery = {}, autoFocus = false, onClose = {}) { widthStyle ->
                    FilterCapsule(filter = Filter.ARCHIVED, unreadCount = 0, spamCount = 0, spamOn = true, onFilter = {}, onSearch = {}, modifier = widthStyle)
                }
            }
        ) { padding ->
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + ComposeButtonRoom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(archived, key = { it.first.threadId }) { (c, name) ->
                    Row(Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth().height(IntrinsicSize.Min)) {
                        ConversationLine(
                            c, name = name, holdMedia = false, photo = null, look = null, pinned = false,
                            onOpen = {}, onPeek = {}, encrypted = false,
                            left = SwipeAction.NONE, right = SwipeAction.NONE, archived = true,
                            note = null, onSwipe = {},
                            modifier = Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth().fillMaxHeight()
                        )
                    }
                }
            }
        }
    }

    @Test
    fun archive() = every("list_archive") { Box(Modifier.fillMaxSize()) { Archive() } }

    /**
     * Android's SMS store and the contacts, answered by the test: the SMS rows Messages.rowsWhere asks for, in the columns
     * of its projection, newest first, by thread or by id as asked, none unread; the phone numbers PhoneBook reads. Any
     * other address (the MMS store, a contact's look) has nothing. PeekDraftScreenshotTest's ThreadStore with a second
     * conversation and the contacts.
     */
    class Stores : ContentProvider() {
        class Row5(val id: Long, val thread: Long, val address: String, val body: String, val date: Long, val type: Int)

        companion object {
            val ROWS = listOf(
                Row5(21, 2, MARIE, "Bonjour, tu es libre demain ?", 1_791_000_000_000L, Telephony.Sms.MESSAGE_TYPE_INBOX),
                Row5(22, 2, MARIE, "Oui, après le travail", 1_791_000_060_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
                Row5(23, 2, MARIE, "On se voit demain à 14h devant la gare", 1_791_000_120_000L, Telephony.Sms.MESSAGE_TYPE_INBOX),
                Row5(24, 2, MARIE, "Parfait, le plan https://www.openstreetmap.org/#map=18/48.8443/2.3743", 1_791_000_180_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
                Row5(25, 2, MARIE, "Le code de la porte est 482913", 1_791_000_240_000L, Telephony.Sms.MESSAGE_TYPE_INBOX),
                Row5(31, 3, FATIMA, "العشاء محجوز للساعة السابعة", 1_790_900_000_000L, Telephony.Sms.MESSAGE_TYPE_INBOX)
            )
        }

        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (projection == null) return null
            val cursor = MatrixCursor(projection)
            when {
                uri.authority == Telephony.Sms.CONTENT_URI.authority -> {
                    val shown = when {
                        selection == null -> ROWS
                        // Nothing is unread, no draft is waiting (Drafts asks for its rows by their type).
                        "${Telephony.Sms.READ} = 0" in selection -> emptyList()
                        "${Telephony.Sms.TYPE} = ${Telephony.Sms.MESSAGE_TYPE_DRAFT}" in selection -> emptyList()
                        "${Telephony.Sms._ID} IN" in selection -> ROWS.filter { r -> selectionArgs.orEmpty().any { it == r.id.toString() } }
                        "${Telephony.Sms.THREAD_ID} = ?" in selection -> ROWS.filter { it.thread.toString() == selectionArgs?.firstOrNull() }
                        else -> ROWS
                    }
                    shown.sortedByDescending { it.date }.forEach { r ->
                        cursor.addRow(projection.map { column ->
                            when (column) {
                                Telephony.Sms._ID -> r.id
                                Telephony.Sms.ADDRESS -> r.address
                                Telephony.Sms.BODY -> r.body
                                Telephony.Sms.DATE -> r.date
                                Telephony.Sms.TYPE -> r.type
                                Telephony.Sms.READ -> 1
                                Telephony.Sms.STATUS -> Telephony.Sms.STATUS_NONE
                                Telephony.Sms.SUBSCRIPTION_ID -> 1
                                Telephony.Sms.THREAD_ID -> r.thread
                                else -> null
                            }
                        })
                    }
                }
                uri.authority == ContactsContract.AUTHORITY && uri.path.orEmpty().startsWith(Phone.CONTENT_URI.path.orEmpty()) ->
                    NAMES.entries.forEachIndexed { i, (number, name) ->
                        cursor.addRow(projection.map { column ->
                            when (column) {
                                Phone.CONTACT_ID -> 12L + i
                                Phone.DISPLAY_NAME_PRIMARY -> name
                                Phone.NUMBER -> number
                                Phone.PHOTO_URI -> null
                                Phone.STARRED -> 0
                                else -> null
                            }
                        })
                    }
                else -> return null
            }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}

private const val MARIE = "+33612345678"
private const val FATIMA = "+966501234567"

// The contacts of the test, by number: the longest name first, an Arabic one, an "O'" and a Russian one.
private val NAMES = linkedMapOf(
    MARIE to "Marie-Christine Delacroix-Beaumont",
    FATIMA to "فاطمة الزهراء",
    "+33699887766" to "Joëlle Martin",
    "+212661234567" to "Ahmed Benali",
    "+79161234567" to "Valentina Ivanova",
    "+353851234567" to "Liam O'Connor"
)
