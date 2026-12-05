package com.yaz.sms.feature.conversations

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.ui.theme.AppTheme
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The row's two small rules, as Dialer's CallLine takes them (an empty name falls back to the formatted number,
 * then "Unknown"; AOSP Dialer's CallLogEntryText.java) and as Signal's ConversationListItem.java sets the unread
 * indicator's text from the count (https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/conversationlist/ConversationListItem.java),
 * capped at "9+". The cap reads left to right in a right-to-left layout (requests.md point 41): "9+" is wrapped as
 * LineageOS Dialer wraps the callback number (BidiFormatter.unicodeWrap with TextDirectionHeuristics.LTR,
 * https://github.com/LineageOS/android_packages_apps_Dialer/blob/lineage-22.2/java/com/android/incallui/contactgrid/ContactGridManager.java#updateDeviceNumberRow),
 * so in Arabic it sits inside a left-to-right embedding (LRE ... PDF) and in English it is "9+" itself, while TalkBack's
 * words stay the bare ones: the list's badge says "12 unread", the pinned face "9+" (as ShownNumberTest reads its marks).
 * Run under Robolectric: BidiFormatter is Android's own. The badges drawn and read as Compose's testing finders do
 * (https://developer.android.com/develop/ui/compose/testing#finders).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class ConversationRowTest {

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
    fun unreadCountShowsTheNumberUpToNine() {
        assertEquals("1", unreadLabel(1))
        assertEquals("9", unreadLabel(9))
    }

    @Test
    fun unreadCountCapsAtNinePlus() {
        Locale.setDefault(Locale.US)
        assertEquals("9+", unreadLabel(10))
        assertEquals("9+", unreadLabel(99))
        assertEquals("9+", unreadLabel(100_000))
    }

    @Test
    fun arabicKeepsNinePlusLeftToRight() {
        Locale.setDefault(Locale.forLanguageTag("ar"))
        val shown = unreadLabel(12)
        assertTrue(shown, "${lre}9+$pdf" in shown)
        assertEquals("9+", bare(shown))
        // A single digit has no direction to keep.
        assertEquals("3", unreadLabel(3))
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w411dp-h914dp-420dpi")
    fun talkBackReadsTheBareWordsInArabic() {
        Locale.setDefault(Locale.forLanguageTag("ar"))
        val marie = Conversation(2, "+33612345678", "On se voit demain à 14h devant la gare", 1_796_463_000_000L, 12, fromMe = false, failed = false)
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                androidx.compose.foundation.layout.Column {
                    UnreadBadge(12)
                    PinnedFaces(
                        pinned = listOf(marie), face = { PinnedFace("Marie-Christine", null, null) },
                        selected = { null }, onOpen = {}, onPeek = {}
                    )
                }
            }
        }
        compose.waitForIdle()
        // The list's badge: its own words, never the label.
        assertEquals(1, compose.onAllNodesWithContentDescription("12 unread", useUnmergedTree = true).fetchSemanticsNodes().size)
        // The pinned face's badge: "9+" as before, no mark in what TalkBack reads.
        val nine = compose.onAllNodesWithText("9+", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(1, nine.size)
        val read = nine.single().config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
        assertFalse(read, read.any { it in marks })
    }

    @Test
    fun aNameIsKept() {
        assertEquals("Marie", conversationTitle("Marie", "+33 6 12 34 56 78"))
    }

    @Test
    fun anEmptyOrBlankNameFallsBackToTheNumber() {
        assertEquals("+33 6 12 34 56 78", conversationTitle(null, "+33 6 12 34 56 78"))
        assertEquals("+33 6 12 34 56 78", conversationTitle("", "+33 6 12 34 56 78"))
        assertEquals("(415) 555-1234", conversationTitle("   ", "(415) 555-1234"))
    }

    @Test
    fun noNameAndNoNumberIsUnknown() {
        assertEquals("Unknown", conversationTitle(null, ""))
        assertEquals("Unknown", conversationTitle(" ", "  "))
    }
}
