package com.yaz.sms.screenshot

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.core.chat.EncryptionInfo
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.data.sms.Box as MessageBox
import com.yaz.sms.data.sms.Message
import com.yaz.sms.feature.compose.InviteCodeDialog
import com.yaz.sms.feature.compose.JoinQuestionDialog
import com.yaz.sms.feature.compose.qr
import com.yaz.sms.feature.conversations.BlockDialog
import com.yaz.sms.feature.conversations.DeleteFailedDialog
import com.yaz.sms.feature.conversations.DeleteForeverDialog
import com.yaz.sms.feature.conversations.ReportSpamDialog
import com.yaz.sms.feature.conversations.RestoreDialog
import com.yaz.sms.feature.conversations.TrashDialog
import com.yaz.sms.feature.thread.EncryptionInfoDialog
import com.yaz.sms.feature.thread.GroupDialogs
import com.yaz.sms.feature.thread.GroupMember
import com.yaz.sms.feature.thread.GroupTools
import com.yaz.sms.feature.thread.GroupUi
import com.yaz.sms.feature.thread.LiveDurationSheet
import com.yaz.sms.feature.thread.MessageDetailsDialog
import com.yaz.sms.feature.thread.MissingRoleDialog
import com.yaz.sms.feature.thread.SilenceDialog
import com.yaz.sms.feature.thread.VanishDialog
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.ui.component.PermissionBlockedDialog
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every dialog requests.md point 31 cut down to a title, at most one short line and the buttons, drawn by the app's own
 * composables as their screens call them: the keys of a chat (ConversationTools.kt's EncryptionInfoDialog), Silence,
 * Vanishing messages (the thread's and Settings' default), Make SMS your messaging app (ThreadScreen.kt), the list's
 * Trash, Delete forever, Empty Trash, Restore, Block and a deletion refused (ConversationsScreen.kt), Report spam, the
 * group's Remove, Leave and Remove the picture (GroupSection.kt's GroupDialogs on its GroupUi), the invite's code and
 * its question (Invite.kt), a permission Android stops asking (PermissionHelp.kt), a message's details and the live
 * location's durations. The dialogs are real windows, so their pictures are the window's (ScreenshotBase's window,
 * Roborazzi's captureScreenRoboImage), as Frontr's DialogLinesScreenshotTest takes them; the time zone is UTC while a
 * dialog shows a time. Each on a phone and a tablet by day and by night with its 200 % text and 360 dp edges; the
 * other states of a dialog (one conversation, a line of trouble) on a phone by day.
 * Ports:
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/DialogLinesScreenshotTest.kt#DialogLinesScreenshotTest
 * not ported: errorOffline, errorRefused, errorRefusedEdge, Panel (Frontr's error panel of a sub's page), newFolder,
 * settingsClearSavedPosts, openSection, startKoinOnce, stopKoinAgain (Frontr's folder dialog and Settings drawn with
 * Koin: no dialog here reads Koin), deleteFolder, deleteFolderPlain, deleteFolderOneAndEmpty, deleteFolderEdge (Frontr's
 * own dialog: SMS's dialogs take their places below)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class DialogLinesScreenshotTest : ScreenshotBase() {

    private var zone: TimeZone? = null

    // A dialog showing a time shows the same one on every machine.
    @Before
    fun utc() {
        zone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun zoneBack() = TimeZone.setDefault(zone)

    // 2026-12-05 09:30 UTC.
    private val at = 1_796_463_000_000L

    private val keys = EncryptionInfo(
        encrypted = true,
        mine = "8A3F 21C4 9E07 B5D2 6F18 0C93 E4A1 7B2D 5C60 F9E8",
        theirs = "1D72 C08B 4A3E 96F5 B21C 7E04 D8A9 3F61 0B5E C2D7",
        relays = listOf("nine.testrun.org")
    )

    @Test
    fun encryption() = capture("encryption_dialog", window = true) { EncryptionInfoDialog(keys, asked = true, onDismiss = {}) }

    @Test
    fun encryptionEdge() = captureEdge("encryption_dialog", window = true) { EncryptionInfoDialog(keys, asked = true, onDismiss = {}) }

    @Test
    fun encryptionRtl() = capture("encryption_dialog", window = true, rtl = true) { EncryptionInfoDialog(keys, asked = true, onDismiss = {}) }

    @Test
    fun encryptionStates() = onPhone {
        drawn { EncryptionInfoDialog(null, asked = true, onDismiss = {}) }
        shot("encryption_dialog_unread_phone_light")
        drawn { EncryptionInfoDialog(EncryptionInfo(false, null, null, emptyList()), asked = true, onDismiss = {}) }
        shot("encryption_dialog_plain_chat_phone_light")
    }

    @Test
    fun silence() = capture("silence_dialog", window = true) { SilenceDialog(until = at, onPick = {}, onDismiss = {}) }

    @Test
    fun silenceEdge() = captureEdge("silence_dialog", window = true) { SilenceDialog(until = at, onPick = {}, onDismiss = {}) }

    @Test
    fun vanish() = capture("vanish_dialog", window = true) { VanishDialog(86_400, onPick = {}, onDismiss = {}) }

    @Test
    fun vanishEdge() = captureEdge("vanish_dialog", window = true) { VanishDialog(86_400, onPick = {}, onDismiss = {}) }

    // Settings' call: the default of new chats.
    @Test
    fun vanishDefault() = onPhone {
        drawn { VanishDialog(2_419_200, onPick = {}, title = "Vanishing messages", text = "For new encrypted chats", onDismiss = {}) }
        shot("vanish_default_dialog_phone_light")
    }

    @Test
    fun missingRole() = capture("missing_role_dialog", window = true) { MissingRoleDialog(onChoose = {}, onDismiss = {}) }

    @Test
    fun missingRoleEdge() = captureEdge("missing_role_dialog", window = true) { MissingRoleDialog(onChoose = {}, onDismiss = {}) }

    @Test
    fun trash() = capture("trash_dialog", window = true) { TrashDialog(3, onDelete = {}, onDismiss = {}) }

    @Test
    fun trashEdge() = captureEdge("trash_dialog", window = true) { TrashDialog(3, onDelete = {}, onDismiss = {}) }

    @Test
    fun trashRtl() = capture("trash_dialog", window = true, rtl = true) { TrashDialog(3, onDelete = {}, onDismiss = {}) }

    @Test
    fun deleteForever() = capture("delete_forever_dialog", window = true) { DeleteForeverDialog(2, emptying = false, onDelete = {}, onDismiss = {}) }

    @Test
    fun deleteForeverEdge() = captureEdge("delete_forever_dialog", window = true) { DeleteForeverDialog(2, emptying = false, onDelete = {}, onDismiss = {}) }

    @Test
    fun deleteForeverStates() = onPhone {
        drawn { DeleteForeverDialog(1, emptying = false, onDelete = {}, onDismiss = {}) }
        shot("delete_forever_dialog_one_phone_light")
        drawn { DeleteForeverDialog(12, emptying = true, onDelete = {}, onDismiss = {}) }
        shot("empty_trash_dialog_phone_light")
        drawn { TrashDialog(1, onDelete = {}, onDismiss = {}) }
        shot("trash_dialog_one_phone_light")
    }

    @Test
    fun restore() = capture("restore_dialog", window = true) { RestoreDialog("Marie-Christine Delacroix-Beaumont", onRestore = {}, onDismiss = {}) }

    @Test
    fun restoreEdge() = captureEdge("restore_dialog", window = true) { RestoreDialog("Marie-Christine Delacroix-Beaumont", onRestore = {}, onDismiss = {}) }

    @Test
    fun block() = capture("block_dialog", window = true) { BlockDialog(1, onBlock = {}, onDismiss = {}) }

    @Test
    fun blockEdge() = captureEdge("block_dialog", window = true) { BlockDialog(1, onBlock = {}, onDismiss = {}) }

    @Test
    fun deleteFailed() = capture("delete_failed_dialog", window = true) {
        DeleteFailedDialog(2, isDefaultSmsApp = false, onChooseSms = {}, onDismiss = {})
    }

    @Test
    fun deleteFailedEdge() = captureEdge("delete_failed_dialog", window = true) {
        DeleteFailedDialog(2, isDefaultSmsApp = false, onChooseSms = {}, onDismiss = {})
    }

    @Test
    fun deleteFailedDefault() = onPhone {
        drawn { DeleteFailedDialog(1, isDefaultSmsApp = true, onChooseSms = {}, onDismiss = {}) }
        shot("delete_failed_default_dialog_phone_light")
    }

    @Test
    fun reportSpam() = capture("report_spam_dialog", window = true) { ReportSpamDialog("Joëlle Martin", canBlock = true, onDismiss = {}, onConfirm = {}) }

    @Test
    fun reportSpamEdge() = captureEdge("report_spam_dialog", window = true) { ReportSpamDialog("Joëlle Martin", canBlock = true, onDismiss = {}, onConfirm = {}) }

    @Test
    fun groupRemove() = capture("group_remove_dialog", window = true) { Group { removing = GroupMember("+33612345678", "Joëlle Martin") } }

    @Test
    fun groupRemoveEdge() = captureEdge("group_remove_dialog", window = true) { Group { removing = GroupMember("+33612345678", "Joëlle Martin") } }

    @Test
    fun groupLeave() = capture("group_leave_dialog", window = true) { Group { leaving = true } }

    @Test
    fun groupLeaveEdge() = captureEdge("group_leave_dialog", window = true) { Group { leaving = true } }

    @Test
    fun groupPicture() = capture("group_picture_dialog", window = true) { Group { clearing = true } }

    @Test
    fun groupPictureEdge() = captureEdge("group_picture_dialog", window = true) { Group { clearing = true } }

    @Test
    fun invite() = capture("invite_dialog", window = true) { Invite(problem = null) }

    @Test
    fun inviteEdge() = captureEdge("invite_dialog", window = true) { Invite(problem = null) }

    @Test
    fun inviteProblem() = onPhone {
        drawn { Invite(problem = "Copy their link first") }
        shot("invite_dialog_problem_phone_light")
    }

    @Test
    fun join() = capture("join_dialog", window = true) { JoinQuestionDialog(joining = false, problem = null, onStart = {}, onDismiss = {}) }

    @Test
    fun joinEdge() = captureEdge("join_dialog", window = true) { JoinQuestionDialog(joining = false, problem = null, onStart = {}, onDismiss = {}) }

    @Test
    fun joinProblem() = onPhone {
        drawn { JoinQuestionDialog(joining = false, problem = "The chat is not running", onStart = {}, onDismiss = {}) }
        shot("join_dialog_problem_phone_light")
    }

    @Test
    fun permission() = capture("permission_dialog", window = true) {
        PermissionBlockedDialog("Microphone is off", "To record a voice message", onOpenSettings = {}, onDismiss = {})
    }

    @Test
    fun permissionEdge() = captureEdge("permission_dialog", window = true) {
        PermissionBlockedDialog("Microphone is off", "To record a voice message", onOpenSettings = {}, onDismiss = {})
    }

    @Test
    fun details() = capture("message_details_dialog", window = true) { MessageDetailsDialog(sent, onClose = {}) }

    @Test
    fun detailsEdge() = captureEdge("message_details_dialog", window = true) { MessageDetailsDialog(sent, onClose = {}) }

    @Test
    fun live() = capture("live_duration_dialog", window = true) { LiveDurationSheet(onPick = {}, onDismiss = {}) }

    @Test
    fun liveEdge() = captureEdge("live_duration_dialog", window = true) { LiveDurationSheet(onPick = {}, onDismiss = {}) }

    // A message the user sent over the encrypted chat that failed: "Not sent", never the engine's words.
    private val sent = Message(
        id = 7, threadId = 3, address = "+33612345678", body = "On my way", date = at, box = MessageBox.FAILED,
        read = true, delivered = false, subId = -1, rich = true
    )

    // The group's page, as ThreadScreen calls GroupDialogs: an encrypted group, the question set on its GroupUi.
    @Composable
    private fun Group(set: GroupUi.() -> Unit) {
        val ui = remember { GroupUi().apply(set) }
        val tools = GroupTools(
            members = listOf(GroupMember("+33612345678", "Joëlle Martin"), GroupMember("+4915123456789", "Ahmed")),
            chat = true, left = false, picture = null, mentionsOn = true, onMentions = {},
            onPicture = {}, onRemove = {}, onLeave = {}
        )
        GroupDialogs(tools, ui)
    }

    // InviteDialog's call, the link already read and its code drawn by the app's own qr.
    @Composable
    private fun Invite(problem: String?) {
        val link = "https://i.delta.chat/#8A3F21C49E07B5D26F180C93E4A17B2D5C60F9E8&a=abc%40nine.testrun.org&n=&i=Xy7Kp2Qr9Lm&s=Vb3Nf8Hd1Zt"
        val code = remember { qr(link) }
        InviteCodeDialog(code = code, link = link, joining = false, problem = problem, onShare = {}, onPaste = {}, onDismiss = {})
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
