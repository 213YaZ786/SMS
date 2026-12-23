package com.yaz.sms.feature.settings

import android.app.role.RoleManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.yaz.sms.core.backup.BadMessageFile
import com.yaz.sms.core.backup.MessageTotal
import com.yaz.sms.core.backup.exportMessages
import com.yaz.sms.core.backup.importMessages
import com.yaz.sms.ui.component.SettingsActionTile
import com.yaz.sms.ui.icon.AppIcons
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/**
 * "Export messages" and "Import messages": Android's file picker gives the file, the tile counts while it runs, and
 * leaving the screen stops it (nothing in the background, nothing sent anywhere). As sms-ie's two buttons and their
 * pickers (a ZIP).
 * https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/MainActivity.kt#exportMessagesManual
 * https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/MainActivity.kt#importMessagesManual
 */
@Composable
fun messageBackupTiles(): List<SettingsActionTile> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf<String?>(null) }
    fun setStatusReport(statusReport: String) = Toast.makeText(context, statusReport, Toast.LENGTH_LONG).show()
    fun count(total: MessageTotal) = "${total.sms} SMS, ${total.mms} MMS"

    fun launch(state: (String?) -> Unit, done: String, failed: String, action: suspend ((String) -> Unit) -> MessageTotal) {
        state("Starting")
        scope.launch {
            try {
                val total = action { state(it) }
                setStatusReport("$done ${count(total)}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: BadMessageFile) {
                setStatusReport(e.message ?: failed)
            } catch (e: Exception) {
                setStatusReport(failed)
            } finally {
                state(null)
            }
        }
    }

    val requestNewExportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) launch({ exporting = it }, "Exported", "Export failed") { progress ->
            exportMessages(context.applicationContext, context.contentResolver.openOutputStream(uri, "wt")) { progress(count(it)) }
        }
    }
    val requestExistingFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) launch({ importing = it }, "Imported", "Import failed") { progress ->
            importMessages(context.applicationContext, { context.contentResolver.openInputStream(uri) }) { progress(count(it)) }
        }
    }

    fun exportMessagesManual() {
        requestNewExportFile.launch("messages.zip")
    }

    fun importMessagesManual() {
        // Only the messaging app may write messages.
        if (context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) != true) {
            setStatusReport("SMS is not your messaging app")
            return
        }
        //see https://github.com/tmo1/sms-ie/issues/3#issuecomment-900518890
        requestExistingFile.launch(arrayOf("application/zip", "application/octet-stream"))
    }

    val idle = exporting == null && importing == null
    return listOf(
        SettingsActionTile(
            id = "export", name = "Export messages", title = "Export messages", icon = AppIcons.Share,
            value = exporting ?: "SMS and MMS", summary = exporting ?: "SMS and MMS to a ZIP file",
            onClick = if (idle) ({ exportMessagesManual() }) else null
        ),
        SettingsActionTile(
            id = "import", name = "Import messages", title = "Import messages", icon = AppIcons.Download,
            value = importing ?: "From a ZIP", summary = importing ?: "SMS and MMS from a ZIP file",
            onClick = if (idle) ({ importMessagesManual() }) else null
        )
    )
}
