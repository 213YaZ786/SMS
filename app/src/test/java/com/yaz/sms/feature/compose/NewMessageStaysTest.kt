package com.yaz.sms.feature.compose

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
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import com.yaz.sms.screenshot.PageTopScreenshotTest
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * New message holds still (requests.md points 48 and 53), on NewMessageScreen itself over a phone book of thirty people:
 * - in a group, the first pick brings the chips and the second the two ways (Group (MMS), One SMS each): the contact under
 *   the finger stays at the same height on the screen each time;
 * - with the keyboard up, the list's last row ends 16 dp above it;
 * - every tap target, the chips and the two ways among them, at least Material's minimum interactive size.
 * Drawn as PageTopScreenshotTest draws the page (Koin with the app's module, the stores as providers of the test), in
 * ScreenshotBase's frame; the keyboard sent as ListStaysTest sends the navigation bar (WindowInsetsPaddingTest's sendInsets).
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/PageTopScreenshotTest.kt#newMessage
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/conversations/ListStaysTest.kt#sendInsets
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class NewMessageStaysTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var least: Dp = 0.dp

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(Book::class.java, ContactsContract.AUTHORITY)
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() = stopKoin()

    private fun show() {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    least = LocalMinimumInteractiveComponentSize.current
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            NewMessageScreen(onBack = {}, onPick = {})
                        }
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(PEOPLE.first().second, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
    }

    // Every frame of the change over.
    private fun settle() {
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    private fun dp(value: Float): Float = value * compose.density.density

    // A person's line in the list (its name and number, one tap).
    private fun line(name: String): Rect = compose.onNode(hasText(name) and hasClickAction()).fetchSemanticsNode().boundsInRoot

    private fun tap(name: String) {
        compose.onNode(hasText(name) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun group() {
        compose.onNode(hasContentDescription("A group") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    @Test
    fun theContactUnderTheFingerStaysOnEachPick() {
        show()
        group()
        val first = PEOPLE[6].second
        val second = PEOPLE[8].second
        val firstTop = line(first).top
        tap(first)
        assertTrue("the chip came", compose.onAllNodesWithText(first.substringBefore(' ')).fetchSemanticsNodes().isNotEmpty())
        assertEquals("$first moved on the first pick", firstTop, line(first).top, 0.5f)
        val secondTop = line(second).top
        tap(second)
        assertTrue("the two ways came", compose.onAllNodesWithText("One SMS each").fetchSemanticsNodes().isNotEmpty())
        assertEquals("$second moved on the second pick", secondTop, line(second).top, 0.5f)
        assertEquals("$first moved on the second pick", firstTop, line(first).top, 0.5f)
    }

    // Ported from https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#sendInsets
    // through ListStaysTest: the insets go to the activity's content view.
    private fun sendInsets(type: Int, sentInsets: Insets): WindowInsetsCompat {
        val insets = WindowInsetsCompat.Builder().setInsets(type, sentInsets).build()
        return compose.runOnIdle {
            val windowInsets = insets.toWindowInsets()!!
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val returnedInsets = view.dispatchApplyWindowInsets(windowInsets)
            WindowInsetsCompat.toWindowInsetsCompat(returnedInsets, view)
        }
    }

    @Test
    fun theLastRowEndsAboveTheKeyboard() {
        show()
        val keyboard = 320f
        sendInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, dp(keyboard).roundToInt()))
        settle()
        // To the list's end.
        val list = compose.onAllNodes(hasScrollToIndexAction()).onFirst()
        repeat(3) {
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dp(4_000f)) }
            settle()
        }
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val last = line(PEOPLE.last().second)
        assertEquals("the last row 16 dp above the keyboard", dp(16f), window.bottom - dp(keyboard) - last.bottom, 1f)
    }

    @Test
    fun everyTargetIsLargeEnough() {
        show()
        group()
        tap(PEOPLE[6].second)
        tap(PEOPLE[8].second)
        val px = with(compose.density) { least.toPx() }
        val nodes = compose.onAllNodes(hasClickAction() and !hasSetTextAction()).fetchSemanticsNodes()
        listOf(PEOPLE[6].second.substringBefore(' '), PEOPLE[8].second.substringBefore(' '), "Group (MMS)", "One SMS each").forEach { words ->
            assertTrue("$words is a target", nodes.any { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == words } == true })
        }
        val small = nodes.filter { it.size.width < px - 0.5f || it.size.height < px - 0.5f }
        assertTrue("under $least ($px px): " + small.joinToString { n ->
            (n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")) +
                " ${n.size.width} x ${n.size.height}"
        }, small.isEmpty())
    }

    /**
     * The phone book of the test: thirty people of many countries, one number each, in the columns PhoneBook asks for,
     * sorted by name as it asks; nothing else (a contact's look, the private people) is there. PageTopScreenshotTest's
     * Stores, its contacts alone, longer.
     */
    class Book : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (projection == null || !uri.path.orEmpty().startsWith(Phone.CONTENT_URI.path.orEmpty())) return null
            val cursor = MatrixCursor(projection)
            PEOPLE.forEachIndexed { i, (number, name) ->
                cursor.addRow(projection.map { column ->
                    when (column) {
                        Phone.CONTACT_ID -> 100L + i
                        Phone.DISPLAY_NAME_PRIMARY -> name
                        Phone.NUMBER -> number
                        Phone.PHOTO_URI -> null
                        Phone.STARRED -> 0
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

// Thirty people, by name.
private val PEOPLE = listOf(
    "+212661234567" to "Ahmed Benali",
    "+81901234567" to "Akira Tanaka",
    "+4915123456789" to "Anna Schmidt",
    "+5511912345678" to "Camila Souza",
    "+33611223344" to "Claire Dubois",
    "+201001234567" to "Omar Haddad",
    "+34612345678" to "Diego Fernández",
    "+905321234567" to "Elif Yılmaz",
    "+390612345678" to "Giulia Rossi",
    "+31612345678" to "Hendrik de Vries",
    "+447911123456" to "Isabella Turner",
    "+33699887766" to "Joëlle Martin",
    "+4915223456789" to "Jürgen Weber",
    "+254712345678" to "Kamau Njoroge",
    "+353851234567" to "Liam O'Connor",
    "+33612345678" to "Marie-Christine Delacroix-Beaumont",
    "+5215512345678" to "Mateo López",
    "+41791234567" to "Nina Keller",
    "+4790123456" to "Ola Nordmann",
    "+351912345678" to "Pedro Almeida",
    "+919876543210" to "Priya Nair",
    "+48501234567" to "Piotr Nowak",
    "+46701234567" to "Sara Lindqvist",
    "+34698765432" to "Sofía García",
    "+61412345678" to "Thomas Wright",
    "+79161234567" to "Valentina Ivanova",
    "+84912345678" to "Văn Nguyễn",
    "+380501234567" to "Yulia Shevchenko",
    "+27821234567" to "Zanele Dlamini",
    "+966501234567" to "فاطمة الزهراء"
).sortedBy { it.second }
