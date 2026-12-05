package com.yaz.sms.feature.compose

// A phone number shown in text is wrapped left to right as LineageOS Dialer wraps the callback number
// (https://github.com/LineageOS/android_packages_apps_Dialer/blob/lineage-22.2/java/com/android/incallui/contactgrid/ContactGridManager.java#updateDeviceNumberRow:
// BidiFormatter.unicodeWrap with TextDirectionHeuristics.LTR), for display only (requests.md point 37): in Arabic the shown
// text holds the number inside a left-to-right embedding (LRE ... PDF), in English it is the number itself, and what the
// person page copies stays the bare number. The page drawn and its Copy tile tapped as Compose's testing finders and
// actions do (https://developer.android.com/develop/ui/compose/testing#finders), the clipboard read back.
import android.app.Application
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.feature.thread.CallChoices
import com.yaz.sms.feature.thread.PersonPage
import com.yaz.sms.ui.theme.AppTheme
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class ShownNumberTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var before: Locale

    @Before
    fun keepLocale() {
        before = Locale.getDefault()
    }

    @After
    fun putLocaleBack() = Locale.setDefault(before)

    // The marks BidiFormatter may add: LRM, RLM, LRE, RLE, PDF, by their code points.
    private val lre = Char(0x202A)
    private val pdf = Char(0x202C)
    private val marks = listOf(0x200E, 0x200F, 0x202A, 0x202B, 0x202C).map { Char(it) }
    private fun bare(shown: String) = shown.filterNot { it in marks }

    @Test
    fun arabicWrapsTheNumberLeftToRight() {
        Locale.setDefault(Locale.forLanguageTag("ar"))
        val shown = shownNumber("+33612345678")
        assertTrue(shown, "$lre+33612345678$pdf" in shown)
        assertNotEquals("+33612345678", shown)
        assertEquals("+33612345678", bare(shown))
    }

    @Test
    fun englishLeavesTheNumberAsItIs() {
        Locale.setDefault(Locale.US)
        assertEquals("+33 6 12 34 56 78", shownNumber("+33 6 12 34 56 78"))
    }

    @Test
    fun onlyANameThatIsTheNumberIsWrapped() {
        Locale.setDefault(Locale.forLanguageTag("ar"))
        assertEquals("Marie-Christine Delacroix-Beaumont", shownName("Marie-Christine Delacroix-Beaumont"))
        assertEquals("فاطمة الزهراء", shownName("فاطمة الزهراء"))
        assertEquals("AMAZON", shownName("AMAZON"))
        assertEquals(shownNumber("+33 7 99 88 77 66"), shownName("+33 7 99 88 77 66"))
        assertEquals(shownNumber("38600"), shownName("38600"))
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w411dp-h914dp-420dpi")
    fun thePersonPageShowsItWrappedAndCopiesItBare() {
        Locale.setDefault(Locale.forLanguageTag("ar"))
        val name = "+33 7 99 88 77 66"
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                PersonPage(
                    name = name, number = name, address = "+33799887766",
                    photo = null, contactId = null, group = false, encrypted = false,
                    messages = emptyList(), stranger = { true },
                    calls = CallChoices(phone = {}, encrypted = null, video = null),
                    onBackground = null, onEncryption = {}, onName = {}, onClose = {}
                )
            }
        }
        compose.waitForIdle()
        val shown = shownNumber(name)
        assertNotEquals(name, shown)
        assertTrue(compose.onAllNodesWithText(shown, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        compose.onAllNodesWithText("Copy", useUnmergedTree = true).onFirst().performClick()
        compose.waitForIdle()
        val clip = compose.activity.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals("+33799887766", clip?.getItemAt(0)?.text?.toString())
    }
}
