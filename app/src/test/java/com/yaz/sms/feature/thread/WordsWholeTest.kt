package com.yaz.sms.feature.thread

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.Places
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.conversations.CodeChip
import com.yaz.sms.feature.conversations.Peek
import com.yaz.sms.feature.conversations.PinnedFace
import com.yaz.sms.feature.conversations.PinnedFaces
import com.yaz.sms.feature.conversations.ServicesStack
import com.yaz.sms.screenshot.PageTopScreenshotTest
import com.yaz.sms.screenshot.ScreenshotBase
import com.yaz.sms.ui.component.PageGutter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requests.md point 54 (ui-rules 6, 7, 10): no word cut or squeezed at 200 % text and on a 360 dp phone, each place drawn
 * by its own composable in ScreenshotBase's frame, read in the semantics tree (every Text's TextLayoutResult, Compose's
 * GetTextLayoutResult action, as TouchTargetsTest reads its nodes) and drawn in ScreenshotBase's edge pictures:
 * - a bubble's action pills (Copy tracking number, Add to calendar, Copy code) wrap in their FlowRow, none past the
 *   window, none over another, none cut;
 * - names on two lines broken between words where the second line is free: Peek's title, a pinned face's name,
 *   "Code from" a sender, a place, a quote's sender; and the services stack's back panes sized after its front card;
 * - Send again's count: its field at least 72 dp and as wide as its digits.
 * Each place is read at ScreenshotBase's two edges (200 % on the 411 dp phone, the 360 dp phone at 100 %) and at both at
 * once (the 360 dp phone at 200 %), where a pinned face's name and "Code from" take their second line.
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/TouchTargetsTest.kt#TouchTargetsTest
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the app's own starts the chat engine, none of the screen's business.
@Config(application = Application::class, sdk = [36])
class WordsWholeTest : ScreenshotBase() {

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(ParcelStore::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, ContactsContract.AUTHORITY)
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

    // PageTopScreenshotTest's forgetFileRoots (FileProvider.java#getPathStrategy keeps an earlier test's folder).
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    // The page settled once [text] is shown (a store read off the main thread), then frames pass.
    private fun until(text: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    // The Text nodes showing [text], each with its layout.
    private fun texts(text: String): List<SemanticsNode> = compose.onAllNodes(
        hasText(text, substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and !hasSetTextAction(),
        useUnmergedTree = true
    ).fetchSemanticsNodes()

    // Shown whole: no line past its maxLines nor its height (TextLayoutResult.hasVisualOverflow), inside the window.
    private fun assertWhole(where: String, vararg shown: String) {
        val width = compose.activity.resources.displayMetrics.widthPixels
        shown.forEach { text ->
            val nodes = texts(text)
            assertTrue("$where: \"$text\" is shown", nodes.isNotEmpty())
            nodes.forEach { node ->
                val layout = layoutOf(node)
                // Cut: past its maxLines or its height (didOverflowHeight, MultiParagraph.didExceedMaxLines), or a line
                // ended with an ellipsis. didOverflowWidth is left: a wrapped Text is as wide as its words, its paragraph
                // as wide as the room it was given.
                val ellipsized = (0 until layout.lineCount).filter { layout.isLineEllipsized(it) }
                assertFalse(
                    "$where: \"$text\" cut on ${layout.lineCount} lines (${layout.size} in ${layout.layoutInput.constraints}, " +
                        "paragraph ${layout.multiParagraph.height}, ellipsis on $ellipsized)",
                    layout.didOverflowHeight || ellipsized.isNotEmpty()
                )
                val box = node.boundsInWindow
                assertTrue("$where: \"$text\" past the window ($box in $width px)", box.left >= -0.5f && box.right <= width + 0.5f)
            }
        }
    }

    private fun assertTwoLines(where: String, text: String) {
        texts(text).forEach { assertEquals("$where: \"$text\" on its second line", 2, layoutOf(it).lineCount) }
    }

    // Both edges with their pictures, then the 360 dp phone at 200 % read alone ([both] true): ScreenshotBase's captureEdge
    // and its frame (draw) under the two qualifiers at once.
    private fun everyEdge(name: String, window: Boolean = false, check: (both: Boolean) -> Unit, body: @Composable () -> Unit) {
        captureEdge(name, interact = { check(false) }, window = window, body = body)
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            RuntimeEnvironment.setQualifiers("w360dp-h760dp-xhdpi")
            RuntimeEnvironment.setFontScale(2f)
            draw(night = false, plain = false, body = body)
            check(true)
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    @Test
    fun aBubblesPillsWrapWhole() = everyEdge("bubble_pills", check = {
        until("Copy tracking number")
        assertWhole("the pills", "Copy tracking number", "Add to calendar", "Copy 482913")
        val tracking = texts("Copy tracking number").first().boundsInWindow
        val calendar = texts("Add to calendar").first().boundsInWindow
        assertFalse("the two pills of one bubble over each other: $tracking, $calendar", tracking.overlaps(calendar))
    }) {
        ThreadScreen(threadId = THREAD, address = JOELLE, draft = "", onBack = {})
    }

    @Test
    fun namesOnTwoLines() = everyEdge("names_whole", check = { both ->
        compose.waitForIdle()
        assertWhole("the names", "Joëlle Martin", "Ahmed Benali", "Leila", "Code from Google", "Services", "Gare de Lyon, Paris", "Valentina Ivanova")
        if (both) {
            assertTwoLines("a pinned face", "Joëlle Martin")
            assertTwoLines("the code's sender", "Code from Google")
        }
    }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = PageGutter),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val faces = listOf(
                Conversation(51, JOELLE, "Ok", 1_791_000_000_000L, 0, fromMe = false, failed = false) to "Joëlle Martin",
                Conversation(52, "+212661234567", "Ok", 1_791_000_000_000L, 0, fromMe = false, failed = false) to "Ahmed Benali",
                Conversation(53, "+33611223344", "Ok", 1_791_000_000_000L, 0, fromMe = false, failed = false) to "Leila"
            )
            PinnedFaces(faces.map { it.first }, face = { c -> PinnedFace(faces.first { it.first == c }.second, null, null) }, selected = { null }, onOpen = {}, onPeek = {})
            CodeChip(Conversation(54, "Google", "G-482913 est votre code Google", System.currentTimeMillis(), 1, fromMe = false, failed = false), "482913", "Google")
            ServicesStack(listOf(Conversation(55, "AMAZON", "Votre colis arrive demain", 1_791_000_000_000L, 2, fromMe = false, failed = false)), open = false, onToggle = {})
            PlaceCard(Places.Place(48.8443, 2.3743, "Gare de Lyon, Paris"))
            Box(Modifier.fillMaxWidth(0.82f)) {
                QuoteBlock(QuoteShown("Valentina Ivanova", "On se voit demain à 14h devant la gare", null), mine = false, onClick = null, onLongClick = null)
            }
        }
    }

    @Test
    fun peeksTitleOnTwoLines() = everyEdge("peek_title", window = true, check = {
        until("Le code de la porte")
        assertWhole("Peek", "Valentina Ivanova")
    }) {
        Peek(
            Conversation(THREAD, JOELLE, "Le code de la porte est 482913", 1_791_000_060_000L, 0, fromMe = false, failed = false),
            title = "Valentina Ivanova", photo = null, look = null, pinned = false, archived = false,
            onDismiss = {}, onOpen = {}, onPin = {}, onArchive = {}, onRead = {}, onDelete = {}
        )
    }

    @Test
    fun sendAgainsCountGrowsWithItsDigits() = everyEdge("send_again_count", window = true, check = {
        compose.waitForIdle()
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("10")
        compose.waitForIdle()
        val node = field.fetchSemanticsNode()
        val digits = layoutOf(node)
        // The field's zone: its layout node whole, its 8 dp sides and background included (the node's own size lies inside
        // them), in the dialog window's own density (the node's, not the activity's).
        val density = node.layoutInfo.density
        val sides = with(density) { 16.dp.toPx() }
        val zone = node.layoutInfo.width
        val least = with(density) { 72.dp.toPx() }
        assertTrue("the count at least 72 dp: $zone px (node ${node.size.width}, density ${density.density})", zone >= least - 0.5f)
        assertTrue("the count as wide as its digits: ${digits.size.width} in ${node.size.width} px", digits.size.width <= node.size.width)
        // Never BasicTextField's ten letters: no wider than its two digits and their sides, or 72 dp.
        val most = maxOf(least, digits.size.width + sides)
        assertTrue("the count no wider than its digits: $zone px, $most at most", zone <= most + 1f)
        assertFalse("the digits cut", digits.hasVisualOverflow)
    }) {
        SendAgainDialog(words = "On se voit demain à 14h devant la gare", attachments = 0, onSend = {}, onDismiss = {})
    }

    /**
     * Android's SMS store for one conversation with Joëlle Martin, thread 4: a parcel coming with a time (Copy tracking
     * number and Add to calendar in one bubble), then a door code (Copy code); the rows Messages.rowsWhere asks for, in the
     * columns of its projection, newest first, none unread, no draft. PageTopScreenshotTest's Stores, its SMS part.
     */
    class ParcelStore : ContentProvider() {
        private class Row(val id: Long, val body: String, val date: Long)

        private val rows = listOf(
            Row(41, "Votre colis 6A12345678901 sera livré demain à 14h", 1_791_000_000_000L),
            Row(42, "Le code de la porte est 482913", 1_791_000_060_000L)
        )

        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (projection == null) return null
            val cursor = MatrixCursor(projection)
            val shown = when {
                selection == null -> rows
                "${Telephony.Sms.READ} = 0" in selection -> emptyList()
                "${Telephony.Sms.TYPE} = ${Telephony.Sms.MESSAGE_TYPE_DRAFT}" in selection -> emptyList()
                "${Telephony.Sms._ID} IN" in selection -> rows.filter { r -> selectionArgs.orEmpty().any { it == r.id.toString() } }
                "${Telephony.Sms.THREAD_ID} = ?" in selection -> rows.filter { THREAD.toString() == selectionArgs?.firstOrNull() }
                else -> rows
            }
            shown.sortedByDescending { it.date }.forEach { r ->
                cursor.addRow(projection.map { column ->
                    when (column) {
                        Telephony.Sms._ID -> r.id
                        Telephony.Sms.ADDRESS -> JOELLE
                        Telephony.Sms.BODY -> r.body
                        Telephony.Sms.DATE -> r.date
                        Telephony.Sms.TYPE -> Telephony.Sms.MESSAGE_TYPE_INBOX
                        Telephony.Sms.READ -> 1
                        Telephony.Sms.STATUS -> Telephony.Sms.STATUS_NONE
                        Telephony.Sms.SUBSCRIPTION_ID -> 1
                        Telephony.Sms.THREAD_ID -> THREAD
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

private const val THREAD = 4L
// Joëlle Martin in PageTopScreenshotTest's contacts.
private const val JOELLE = "+33699887766"
