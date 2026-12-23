package com.yaz.sms.screenshot

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Binder
import android.os.Parcel
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.core.mms.MmsPart
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.core.security.DecoderService
import com.yaz.sms.core.sms.Polls
import com.yaz.sms.data.sms.Box as MessageBox
import com.yaz.sms.data.sms.Message
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.conversations.TimeChoice
import com.yaz.sms.feature.settings.SettingsScreen
import com.yaz.sms.feature.thread.BackgroundSheet
import com.yaz.sms.feature.thread.BubbleGlass
import com.yaz.sms.feature.thread.Cluster
import com.yaz.sms.feature.thread.Clusters
import com.yaz.sms.feature.thread.DeleteDialog
import com.yaz.sms.feature.thread.Delivery
import com.yaz.sms.feature.thread.MessageBody
import com.yaz.sms.feature.thread.MessageFooter
import com.yaz.sms.feature.thread.PictureViewer
import com.yaz.sms.feature.thread.PollCard
import com.yaz.sms.feature.thread.PollDialog
import com.yaz.sms.feature.thread.SelectTextDialog
import com.yaz.sms.feature.thread.SendAgainDialog
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.math.abs
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requests.md point 39: the sheets, dialogs and views of SMS that had no picture, each drawn by the app's own composable as
 * its screen calls it, over fixed data, in the suite's variants (ScreenshotBase: a phone and a tablet by day and by night,
 * "Glass effects" off, right to left, at 200 % text and on a 360 dp phone); their other states on a phone by day.
 * - background_sheet: the thread's BackgroundSheet (Backgrounds.kt), their colour from Contacts and their photo offered. The
 *   thread opens it only with the glass on (ThreadScreen: appLook != null), so it has no "plain" picture.
 * - delete_dialog (an SMS), delete_for_everyone_dialog (the user's own chat message: for everyone, for me, Cancel) and
 *   delete_chat_received_dialog: ThreadScreen.kt's DeleteDialog.
 * - poll_results_bubble and poll_vote_bubble: PollViews.kt's PollCard in the thread's own bubble (BubbleGlass and
 *   MessageBody, as ThreadScreen's Bubble lays a poll), a friend's poll voted on and the user's own not yet.
 * - poll_dialog (empty) and poll_dialog_filled (the user's own poll typed in, a third choice added): PollViews.kt's
 *   PollDialog, its fields the kit's DialogNameField (state-based, so Compose idles in its window, requests.md point 41).
 *   The words go in through each field's SetText action, as NameFieldDraftScreenshotTest types its name.
 * - relay_dialog: SettingsScreen's Relays (the Encrypted chat section opened, the Relays tile tapped).
 * - select_text_dialog: ConversationTools.kt's SelectTextDialog.
 * - send_again_dialog and send_again_attachments_dialog: MessageMenu.kt's SendAgainDialog.
 * - send_later_dialog: TimeChoice as the thread's "Send later" calls it (its day and time pickers show the month of the day
 *   the test runs: not drawn).
 * - picture_viewer: Media.kt's PictureViewer over a picture of the repository (fastlane's icon), decoded through SafeImages.
 * The dialogs and the viewer are windows of their own, so their pictures are the window's (captureScreenRoboImage). Koin is
 * started with the app's module, as SettingsScreen reads it. Taps go through each node's own OnClick action, as Frontr's
 * openSection: a touch leaves a ripple the framework animates off Compose's clock.
 * The hour is held: the default time zone is the one whose local time is 10:30 when the test starts, so the "Sky now"
 * background (Calendar's HOUR_OF_DAY) and Send later's choices (Timed.choices offers "This evening" before 19:30 only) are the
 * same at every run.
 * Ports:
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostMenuScreenshotTest.kt#PostMenuScreenshotTest
 * (the app's own composable over fixed data, Koin started and stopped around each test, the window's picture through
 * ScreenshotBase's capture with window = true, the 200 % picture through captureEdge)
 * not ported: now, first, second, third, posts (Frontr's posts), holdPost, menu, menuFont200, edgeOptions and Home (a post
 * held in Home: SMS's sheets open without a long press; ScreenshotBase's captureEdge takes the 200 % window itself)
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/DialogLinesScreenshotTest.kt#onPhone
 * (onPhone, drawn, shot, edgePictures, edgeOptions and openSection, below)
 * not ported: the rest of that file (Frontr's dialogs; SMS's are in this app's DialogLinesScreenshotTest)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the app's own starts the chat engine, none of the sheets' business.
@Config(application = Application::class, sdk = [36])
class SheetsScreenshotTest : ScreenshotBase() {

    private var zone: TimeZone? = null
    private var decoder: Decoder? = null

    @Before
    fun startKoinOnce() {
        holdTheHour()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
        TimeZone.setDefault(zone)
        // SafeImages keeps its binder while it is alive: dead, the next test binds again.
        decoder?.alive = false
    }

    // The zone whose clock reads 10:30 now, in whole minutes between GMT-12:00 and GMT+14:00, as TimeZone reads a custom id.
    private fun holdTheHour() {
        zone = TimeZone.getDefault()
        val utc = LocalTime.now(ZoneOffset.UTC)
        var minutes = (10 * 60 + 30) - (utc.hour * 60 + utc.minute)
        if (minutes > 14 * 60) minutes -= 24 * 60
        if (minutes < -12 * 60) minutes += 24 * 60
        val sign = if (minutes < 0) "-" else "+"
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%s%02d:%02d".format(sign, abs(minutes) / 60, abs(minutes) % 60)))
    }

    // Every variant of one view: the four pictures, Glass effects off, right to left, then the two edges.
    private fun every(name: String, window: Boolean = true, plain: Boolean = true, interact: () -> Unit = {}, body: @Composable () -> Unit) {
        capture(name, interact = interact, window = window) { body() }
        if (plain) capture(name, interact = interact, window = window, plain = true) { body() }
        capture(name, interact = interact, window = window, rtl = true) { body() }
        captureEdge(name, interact = interact, window = window) { body() }
    }

    // 2026-12-05 09:30 UTC.
    private val at = 1_796_463_000_000L

    // The background picker as ThreadScreen opens it over a conversation with Marie-Christine: no background chosen yet
    // (their colour shows), their photo offered.
    @Test
    fun background() {
        // The file a photo's background would be kept in, named outside the composition (the rule's activity is not
        // reached while measuring).
        val kept = File(compose.activity.cacheDir, "background.jpg")
        every("background_sheet", plain = false) {
            val base = LocalGlass.current ?: return@every
            BackgroundSheet(
                current = null, base = base, theirPhoto = "content://com.android.contacts/display_photo/12",
                theirColor = 0xFF00897B.toInt(), picture = kept,
                onPick = {}, onDismiss = {}
            )
        }
    }

    private val sms = Message(
        id = 23, threadId = 2, address = MARIE, body = "On se voit demain à 14h devant la gare", date = at,
        box = MessageBox.SENT, read = true, delivered = true, subId = 1
    )
    private val ownChat = sms.copy(rich = true)
    private val theirChat = sms.copy(box = MessageBox.RECEIVED, rich = true)

    @Test
    fun delete() = every("delete_dialog") { DeleteDialog(sms, onDeletionCompleted = {}, onDismiss = {}) }

    @Test
    fun deleteForEveryone() = every("delete_for_everyone_dialog") { DeleteDialog(ownChat, onDeletionCompleted = {}, onDismiss = {}) }

    @Test
    fun deleteReceived() = onPhone {
        drawn { DeleteDialog(theirChat, onDeletionCompleted = {}, onDismiss = {}) }
        shot("delete_chat_received_dialog_phone_light")
    }

    // A friend's poll, three of the group's votes in and the user's on Tajine: BubbleScreenshotTest's words, a picture of
    // bubbles in a column.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/BubbleScreenshotTest.kt#words
    @Test
    fun pollResults() = every("poll_results_bubble", window = false) {
        PollBubbles {
            PollBubble(
                Polls.Poll("Dîner samedi ?", listOf("Couscous chez Mama", "Tajine", "Pizza près de la gare")), mine = false,
                counts = mapOf(Polls.keys[0] to 2, Polls.keys[1] to 4, Polls.keys[2] to 1), voted = listOf(Polls.keys[1]), delivery = null
            )
        }
    }

    // The user's own poll, no vote yet. A picture each: at 200 % the two would not fit one phone's height.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/BubbleScreenshotTest.kt#words
    @Test
    fun pollToVote() = every("poll_vote_bubble", window = false) {
        PollBubbles {
            PollBubble(
                Polls.Poll("Which day suits everyone for the move, the van is booked for the whole week?", listOf("Monday", "Wednesday evening", "Saturday morning, early")),
                mine = true, counts = emptyMap(), voted = emptyList(), delivery = Delivery.Read
            )
        }
    }

    // The thread's call of a new poll, nothing typed yet.
    @Test
    fun poll() = every("poll_dialog") { PollDialog(onSend = { _, _ -> }, onDismiss = {}) }

    // The same dialog with pollToVote's poll typed in: the question, a third choice added, the three choices.
    @Test
    fun pollFilled() = every("poll_dialog_filled", interact = ::typePoll) { PollDialog(onSend = { _, _ -> }, onDismiss = {}) }

    // performTextReplacement's step on each field in turn (NameFieldDraftScreenshotTest's typeName): its SetText action with
    // the words. "Add a choice" is tapped through its own OnClick action first (openSection).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/TextActions.kt#performTextReplacement
    private fun typePoll() {
        openSection("Add a choice")
        val words = listOf(
            "Which day suits everyone for the move, the van is booked for the whole week?",
            "Monday", "Wednesday evening", "Saturday morning, early"
        )
        words.forEachIndexed { i, text ->
            compose.onAllNodes(hasSetTextAction())[i].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }
            compose.waitForIdle()
        }
    }

    // The thread's column, a bubble in it (BubbleScreenshotTest's words: Column, padding, spacedBy).
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/BubbleScreenshotTest.kt#words
    @Composable
    private fun PollBubbles(bubble: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 56.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { bubble() }
    }

    // BubbleScreenshotTest's Bubble, a poll in it as ThreadScreen's Bubble lays one: the thread's BubbleGlass, MessageBody with
    // the PollCard in its poll slot and the footer under it.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/BubbleScreenshotTest.kt#Bubble
    @Composable
    private fun PollBubble(poll: Polls.Poll, mine: Boolean, counts: Map<String, Int>, voted: List<String>, delivery: Delivery?, share: Float = 0.82f, cluster: Cluster = Cluster.SINGLE) {
        val words = Polls.write(poll.question, poll.options)
        Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(
                Modifier.fillMaxWidth(share).padding(top = cluster.top, bottom = cluster.bottom),
                contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                BubbleGlass(shape = Clusters.corners(cluster, mine), mine = mine, modifier = Modifier) {
                    MessageBody(
                        words = AnnotatedString(words), plain = words, blurred = false,
                        poll = { PollCard(poll, counts, voted, onVote = {}) },
                        visual = emptyList(), kinds = emptyList(), held = false,
                        footer = { mismatched, onMedia -> MessageFooter("10:42", delivery, false, onMedia = onMedia, mismatched = mismatched) },
                        onMore = null, mine = mine
                    )
                }
            }
        }
    }

    // Settings opened on the Encrypted chat (folded on a phone, open beside the list on a tablet), then its Relays tile.
    private fun openRelays() {
        if (compose.onAllNodes(hasText("Relays")).fetchSemanticsNodes().isEmpty()) openSection("Encrypted chat")
        openSection("Relays")
    }

    @Test
    fun relays() = every("relay_dialog", interact = ::openRelays) { SettingsScreen(onBack = {}) }

    @Test
    fun selectText() = every("select_text_dialog") {
        SelectTextDialog("Le code de la porte est 482913, au 12 rue de la Gare, 75012 Paris. Appelle-moi au +33 6 12 34 56 78 en arrivant.", onDismiss = {})
    }

    @Test
    fun sendAgain() = every("send_again_dialog") {
        SendAgainDialog(words = "On se voit demain à 14h devant la gare, je t'attends à l'entrée principale", attachments = 0, onSend = {}, onDismiss = {})
    }

    @Test
    fun sendAgainAttachments() = onPhone {
        drawn { SendAgainDialog(words = "", attachments = 2, onSend = {}, onDismiss = {}) }
        shot("send_again_attachments_dialog_phone_light")
    }

    @Test
    fun sendLater() = every("send_later_dialog") { TimeChoice("Send later", onPick = {}, onDismiss = {}) }

    // A picture of the repository as a received MMS part: the app's icon, 512 px square.
    private val picture = File("../fastlane/metadata/android/en-US/images/icon.png")

    // The isolated decoder answers through the test's binder (Decoder below), bound in DecoderService's place.
    private fun decoderIn() {
        val app = compose.activity.application
        decoder = Decoder(picture, app.cacheDir).also {
            shadowOf(app).setComponentNameAndServiceForBindService(ComponentName(app, DecoderService::class.java), it)
        }
        shadowOf(app).setBindServiceCallsOnServiceConnectedDirectly(true)
    }

    // The viewer decodes off the main thread: the picture waits until the photo is drawn, then frames pass to settle, as
    // PageTopScreenshotTest's until.
    private fun untilPhoto() {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription("Photo", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    @Test
    fun viewer() {
        decoderIn()
        val part = MmsPart(Uri.fromFile(picture.absoluteFile), "image/png", "icon.png")
        every("picture_viewer", interact = ::untilPhoto) { PictureViewer(part.uri, onClose = {}, part = part) }
    }

    /**
     * DecoderService as the test plays it. SafeImages binds DecoderService, which Robolectric runs in no process of its own,
     * and passes pictures through ParcelFileDescriptor.createPipe, which Robolectric makes of plain files that the reader may
     * reach before the writer has filled them; so the binding answers with this binder, which replies to DECODE as
     * DecoderService's binder does (the flag 1, then a file descriptor carrying decode's reply), the reply written whole
     * before it is handed over: writePixels' width, height and ARGB_8888 pixels of [picture], decoded here by BitmapFactory.
     * https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/core/security/DecoderService.kt#writePixels
     * not ported: onBind, onUnbind, onDestroy, decodePicture and argb (BitmapFactory decodes here, in ARGB_8888),
     * decodeHdr, hdrOf, writeHdr, writeHdrExtra, frames, regionCall, openRegion, decodeRegion, closeRegion,
     * closeAllRegions, read and the input's checks (the viewer asks DECODE only; the input's pipe is left unread: its file
     * may not be whole), enforceInterface (the token is the app's own)
     */
    class Decoder(private val picture: File, private val folder: File) : Binder() {
        @Volatile
        var alive = true

        override fun isBinderAlive(): Boolean = alive

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != DecoderService.DECODE) return super.onTransact(code, data, reply, flags)
            val output = File(folder, "decoded-${System.nanoTime()}")
            val bitmap = BitmapFactory.decodeFile(picture.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
            DataOutputStream(output.outputStream().buffered()).use { out -> writePixels(out, bitmap) }
            bitmap.recycle()
            // Kept open for the life of the test JVM: the reader closes its descriptor, and a stream let go would close the
            // same number again once collected.
            val input = FileInputStream(output).also { OPEN += it }
            if (reply != null) {
                reply.writeInt(1)
                reply.writeFileDescriptor(input.fd)
            }
            return true
        }

        /** DECODE's reply body: width, height, the pixels as the bitmap holds them. */
        private fun writePixels(out: DataOutputStream, bitmap: Bitmap) {
            out.writeInt(bitmap.width)
            out.writeInt(bitmap.height)
            val pixels = ByteBuffer.allocate(bitmap.byteCount)
            bitmap.copyPixelsToBuffer(pixels)
            out.write(pixels.array())
        }

        companion object {
            private val OPEN = mutableListOf<FileInputStream>()
        }
    }

    // Frontr's openSection: a row found by its text, tapped through its own OnClick action.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/DialogLinesScreenshotTest.kt#openSection
    private fun openSection(name: String) {
        compose.onAllNodes(hasText(name) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    // Frontr's onPhone: a phone by day at [fontScale], the qualifiers and the font scale put back after.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/DialogLinesScreenshotTest.kt#onPhone
    private fun onPhone(fontScale: Float = 1f, block: () -> Unit) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
            RuntimeEnvironment.setFontScale(fontScale)
            block()
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    // Frontr's drawn: ScreenshotBase's frame, by day, the glass on.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/DialogLinesScreenshotTest.kt#drawn
    private fun drawn(body: @Composable () -> Unit) {
        val picture = edgePictures++
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        key(picture) {
                            Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                                ReadableScroll { body() }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        val path = "src/test/screenshots/$name.png"
        captureScreenRoboImage(path, roborazziOptions = edgeOptions)
        checkScreen(path)
    }

    // ScreenshotBase's pictures counter, for these pictures: a key per picture gives each its own saved state.
    private var edgePictures = 1000

    // ScreenshotBase's options: pixel-perfect, recorded at half size.
    private val edgeOptions = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )
}

private const val MARIE = "+33612345678"
