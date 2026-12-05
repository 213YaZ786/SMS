package com.yaz.sms.feature.thread

import androidx.compose.runtime.Composable
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.sms.Box
import com.yaz.sms.data.sms.Message
import com.yaz.sms.screenshot.ScreenshotBase
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The person page as drawn on a phone and a tablet, by day and by night,
 * compared with the pictures kept in src/test/screenshots: a block moved
 * or cut in two fails the build. Drawn through the app's own root (requests.md point 56): ScreenshotBase's AppSurface
 * frame (the theme, the quiet glass look given as LocalGlass, onBackground, the glass ground), which the page's own
 * dialog inherits, as Now in Android's captureMultiTheme draws through NiaTheme and its background; so the page shows
 * the glass the phone shows.
 * https://raw.githubusercontent.com/android/nowinandroid/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureMultiTheme
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the app's own starts the chat engine, none of the screen's business.
@Config(application = android.app.Application::class, sdk = [36])
class PersonPageScreenshotTest : ScreenshotBase() {

    // The phone by day right to left in Arabic, then at 200 % text and on a 360 dp phone, ScreenshotBase's variants
    // (requests.md point 37: a number reads left to right, nothing under 14 sp, the name whole).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#captureEdge
    private fun edges(name: String, body: @Composable () -> Unit) {
        capture(name, rtl = true, body = body)
        captureEdge(name, body = body)
    }

    private fun said(id: Long, body: String, box: Box = Box.RECEIVED) =
        Message(id, 1, "+33612345678", body, 1_791_000_000_000L + id * 60_000, box, read = true, delivered = true, subId = 1)

    private val talk = listOf(
        said(1, "Le code est 482913"),
        said(2, "Regarde https://www.example.com/?utm_source=x&id=3"),
        said(3, "On se voit demain à 14h", Box.SENT)
    )

    private val contactPage: @Composable () -> Unit = {
        PersonPage(
            name = "Marie-Christine Delacroix-Beaumont", number = "0612345678", address = "+33612345678",
            photo = null, contactId = 12, group = false, encrypted = false,
            messages = talk, stranger = { false },
            calls = CallChoices(phone = {}, encrypted = null, video = null),
            onBackground = {}, onEncryption = {}, onName = {}, onClose = {}
        )
    }

    @Test
    fun contact() {
        capture("person_contact", body = contactPage)
        edges("person_contact", contactPage)
    }

    // A group over the encrypted chat and one by SMS: the picture, the members, leaving, mentions
    // (Delta Chat Android's group profile, https://github.com/deltachat/deltachat-android, ProfileFragment).
    private fun group(chat: Boolean, left: Boolean = false) = GroupTools(
        members = listOf(
            GroupMember("+33612345678", "Marie-Christine Delacroix-Beaumont"),
            GroupMember("+33699887766", "Ahmed"),
            GroupMember("+33611223344", "Joëlle Martin")
        ),
        chat = chat, left = left, picture = null, mentionsOn = true,
        onMentions = {}, onPicture = {}, onRemove = {}, onLeave = {}
    )

    @Test
    fun groupChat() {
        val page: @Composable () -> Unit = {
            PersonPage(
                name = "Marie-Christine, Ahmed, Joëlle", number = null, address = "+33612345678",
                photo = null, contactId = null, group = true, encrypted = true,
                messages = talk, stranger = { false },
                calls = CallChoices(phone = null, encrypted = null, video = null),
                onBackground = {}, onEncryption = {}, onName = {},
                groupTools = group(chat = true), onClose = {}
            )
        }
        capture("person_group_chat", body = page)
        edges("person_group_chat", page)
    }

    @Test
    fun groupSms() = capture("person_group_sms") {
        PersonPage(
            name = "Marie-Christine, Ahmed, Joëlle", number = null, address = "+33612345678",
            photo = null, contactId = null, group = true, encrypted = false,
            messages = talk, stranger = { false },
            calls = CallChoices(phone = null, encrypted = null, video = null),
            onBackground = {}, onEncryption = {}, onName = {},
            groupTools = group(chat = false), onClose = {}
        )
    }

    private val strangerPage: @Composable () -> Unit = {
        PersonPage(
            name = "+33 7 99 88 77 66", number = null, address = "+33799887766",
            photo = null, contactId = null, group = false, encrypted = false,
            messages = talk, stranger = { true },
            calls = CallChoices(phone = {}, encrypted = null, video = null),
            onBackground = null, onEncryption = {}, onName = {}, onClose = {}
        )
    }

    @Test
    fun stranger() {
        capture("person_stranger", body = strangerPage)
        edges("person_stranger", strangerPage)
    }
}
