package com.yaz.sms.screenshot

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.core.chat.RichChat
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.core.sms.PendingSends
import com.yaz.sms.core.sms.SwipeAction
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.data.sms.Messages
import com.yaz.sms.feature.conversations.ConversationLine
import com.yaz.sms.feature.conversations.LINE_WIDTH
import com.yaz.sms.feature.conversations.Peek
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * DRAFT for requests.md point 30: a pinned face held opens Peek, a glance at the conversation without leaving the list:
 * its last messages, a field to answer on the spot, and what can be done with it (Pin, Mark read, Archive, Call,
 * Select, Report spam, Trash). Drawn by the real Peek over the list's cards, the app blurring its own screen behind it
 * (BlurBehind); its last messages read by Messages from Android's SMS store, here a provider of the test registered
 * under the store's authority, and Koin started with what Peek injects (Messages, PendingSends, SettingsStore). Peek
 * is a Dialog, so the picture is the window's (captureScreenRoboImage).
 * Picture: peek_draft (Joëlle Martin, pinned, three unread).
 *
 * Ports:
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ListHoldDraftScreenshotTest.kt#ListHoldDraftScreenshotTest
 * (its people, its Card and its capture, the list behind)
 * https://github.com/takahirom/roborazzi/blob/main/sample-android/src/test/java/com/github/takahirom/roborazzi/sample/WindowCaptureTest.kt#WindowCaptureTest
 * (captureScreenRoboImage: every window of the screen in one picture, a dialog's included)
 * https://github.com/robolectric/robolectric/blob/master/robolectric/src/main/java/org/robolectric/Robolectric.java#setupContentProvider
 * (a provider created and registered under an authority, so a ContentResolver query reaches it)
 * https://insert-koin.io/docs/reference/koin-core/start-koin/ (startKoin and stopKoin, as SavedDoorTest here)
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class PeekDraftScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    private var pictures = 0

    // Android's SMS store answered by the test, and Koin with the four objects Peek and its reply need, as AppModule
    // makes them.
    @Before
    fun startStoreAndKoin() {
        Robolectric.setupContentProvider(ThreadStore::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(ThreadStore::class.java, Telephony.Mms.CONTENT_URI.authority)
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(module {
                single { SettingsStore(androidContext()) }
                single { Messages(androidContext(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }
                single { RichChat(androidContext(), CoroutineScope(SupervisorJob() + Dispatchers.IO), get()) }
                single { PendingSends(androidContext(), CoroutineScope(SupervisorJob() + Dispatchers.Default), get()) }
            })
        }
    }

    @After
    fun stopKoinAgain() = stopKoin()

    // A phone by day and by night and a tablet; a key per picture. Peek reads its messages off the main thread: the
    // picture waits until the newest is shown, then frames pass for the rise and the blur to settle.
    private fun capture(name: String, shown: String, body: @Composable () -> Unit) {
        listOf(Triple("phone", "w411dp-h914dp-420dpi", false), Triple("phone", "w411dp-h914dp-420dpi", true), Triple("tablet", "w1280dp-h800dp-320dpi", false)).forEach { (device, qualifiers, night) ->
            RuntimeEnvironment.setQualifiers(qualifiers)
            val picture = pictures++
            compose.activity.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    AppTheme(darkTheme = night, dynamicColor = false) {
                        val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                        CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                            key(picture) {
                                Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) { body() }
                            }
                        }
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText(shown, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            repeat(30) { compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
            val path = "src/test/screenshots/${name}_${device}_${if (night) "dark" else "light"}.png"
            captureScreenRoboImage(path, roborazziOptions = options)
            checkScreen(path)
        }
    }

    private fun talk(id: Long, snippet: String, address: String, unread: Int = 0, fromMe: Boolean = false) =
        Conversation(id, address, snippet, 1_600_000_000_000L + id * 86_400_000L, unread, fromMe, failed = false)

    private val people: List<Pair<Conversation, String>> = listOf(
        talk(1, "See you at eight", "+212661234567") to "Ahmed Benali",
        talk(2, "The documents are ready, I left them at the reception desk, please come and take them before noon", "+33612345678", unread = 3) to "Joëlle Martin",
        talk(3, "Thanks a lot", "+7916123456", unread = 1) to "Valentina Ivanova",
        talk(4, "On my way", "+81901234567", fromMe = true) to "Akira Tanaka",
        talk(5, "Call me back when you can, it is about the contract and the signature, I need it today", "+2348031234567", unread = 12) to "Marie-Christine Delacroix-Beaumont and her whole family",
        talk(6, "Dinner is booked for seven, bring the children and the cake", "+966501234567") to "فاطمة الزهراء",
        talk(7, "Meeting moved to Friday", "+34612345678") to "Sofía García"
    )

    @Composable
    private fun Card(c: Conversation, name: String, modifier: Modifier = Modifier) {
        Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ConversationLine(
                c, name = name, holdMedia = false, photo = null, look = null, pinned = c.threadId == 2L,
                onOpen = {}, onPeek = {}, encrypted = false,
                left = SwipeAction.NONE, right = SwipeAction.NONE, archived = false,
                note = null, onSwipe = {},
                modifier = Modifier.widthIn(max = LINE_WIDTH).fillMaxWidth().fillMaxHeight()
            )
        }
    }

    // The list behind, and Peek for Joëlle Martin as ConversationsScreen opens it for a pinned face (peeking).
    @Composable
    private fun Peeking() {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = LINE_WIDTH).fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = com.yaz.sms.ui.component.PageGutter,vertical = 8.dp)) {
                people.forEach { (c, name) -> Card(c, name, Modifier.padding(vertical = 4.dp)) }
            }
        }
        val (c, name) = people[1]
        Peek(
            c,
            title = name,
            photo = null,
            look = null,
            pinned = true,
            archived = false,
            onDismiss = {},
            onOpen = {},
            onPin = {},
            onArchive = {},
            onRead = {},
            onUnread = {},
            onDelete = {},
            onSelect = {},
            onReportSpam = {},
            onNotSpam = null,
            onBlock = null
        )
    }

    @Test
    fun peek() = capture("peek_draft", shown = "Leaving in ten minutes") { Peeking() }

    /**
     * Android's SMS store for one conversation, thread 2: the rows Messages.rowsWhere asks for, in the columns of its
     * projection, newest first as the store sorts them. Any other address (the MMS store) has nothing.
     */
    class ThreadStore : ContentProvider() {
        private val rows = listOf(
            Row4(21, "Are you still at the office?", 1_700_000_000_000L, Telephony.Sms.MESSAGE_TYPE_INBOX),
            Row4(22, "Leaving in ten minutes", 1_700_000_060_000L, Telephony.Sms.MESSAGE_TYPE_SENT),
            Row4(23, "Great, I will wait for you at the entrance", 1_700_000_120_000L, Telephony.Sms.MESSAGE_TYPE_INBOX),
            Row4(24, "The documents are ready, I left them at the reception desk, please come and take them before noon", 1_700_000_180_000L, Telephony.Sms.MESSAGE_TYPE_INBOX)
        )

        private class Row4(val id: Long, val body: String, val date: Long, val type: Int)

        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (uri.authority != Telephony.Sms.CONTENT_URI.authority || projection == null) return null
            val cursor = MatrixCursor(projection)
            rows.sortedByDescending { it.date }.forEach { r ->
                cursor.addRow(projection.map { column ->
                    when (column) {
                        Telephony.Sms._ID -> r.id
                        Telephony.Sms.ADDRESS -> "+33612345678"
                        Telephony.Sms.BODY -> r.body
                        Telephony.Sms.DATE -> r.date
                        Telephony.Sms.TYPE -> r.type
                        Telephony.Sms.READ -> if (r.type == Telephony.Sms.MESSAGE_TYPE_SENT) 1 else 0
                        Telephony.Sms.STATUS -> Telephony.Sms.STATUS_NONE
                        Telephony.Sms.SUBSCRIPTION_ID -> 1
                        Telephony.Sms.THREAD_ID -> 2L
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
