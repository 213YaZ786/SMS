package com.yaz.sms.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.feature.settings.OwnNumberDialog
import com.yaz.sms.feature.thread.GroupNameDialog
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The name fields of SMS, drawn by the app's own dialogs as their screens call them: GroupNameDialog (ThreadScreen.kt,
 * "Name the group", the kit's DialogNameField with "Group name", Save and Cancel) and OwnNumberDialog (SettingsScreen.kt,
 * "My number", the field holding the SIM's number selected whole). The dialogs are real windows, so their pictures are
 * the window's (ScreenshotBase's window, Roborazzi's captureScreenRoboImage), as Frontr's NameFieldDraftScreenshotTest
 * takes them. A long name is typed through the field's SetText action, as Compose's performTextReplacement sends it,
 * since Robolectric's dialog window never takes focus.
 * Pictures: name_field_draft (empty), name_field_draft_typed (a long name), own_number_dialog (the number selected),
 * each on a phone and a tablet by day and by night, with its 200 % text and 360 dp edges.
 * Ports:
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/NameFieldDraftScreenshotTest.kt#NameFieldDraftScreenshotTest
 * https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/TextActions.kt#performTextReplacement
 * not ported: captureEdgeWindow (ScreenshotBase's captureEdge takes the window itself here), edgePictures and edgeOptions
 * (ScreenshotBase's own), NewFolder (Frontr's folder dialog: SMS's dialogs are GroupNameDialog and OwnNumberDialog)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class NameFieldDraftScreenshotTest : ScreenshotBase() {

    @Test
    fun draft() = capture("name_field_draft", window = true) { GroupName() }

    @Test
    fun draftTyped() = capture("name_field_draft_typed", interact = ::typeName, window = true) { GroupName() }

    @Test
    fun edge() = captureEdge("name_field_draft", window = true) { GroupName() }

    @Test
    fun edgeTyped() = captureEdge("name_field_draft_typed", interact = ::typeName, window = true) { GroupName() }

    @Test
    fun ownNumber() = capture("own_number_dialog", window = true) { OwnNumber() }

    @Test
    fun ownNumberEdge() = captureEdge("own_number_dialog", window = true) { OwnNumber() }

    // The thread's call of Name the group, a group not yet named.
    @Composable
    private fun GroupName() {
        GroupNameDialog(current = "", onDone = {}, onDismiss = {})
    }

    // Settings' call of My number, the SIM's number in the field.
    @Composable
    private fun OwnNumber() {
        OwnNumberDialog(current = "+33 6 12 34 56 78", onSave = {}, onDismiss = {})
    }

    // performTextReplacement's step: the field's SetText action with the new text.
    private fun typeName() {
        compose.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.SetText) {
            it(AnnotatedString("Marie-Christine Delacroix-Beaumont and the Okafor family"))
        }
        compose.waitForIdle()
    }
}
