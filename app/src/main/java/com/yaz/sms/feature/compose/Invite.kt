package com.yaz.sms.feature.compose

import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import com.yaz.sms.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.yaz.sms.core.chat.Hello
import com.yaz.sms.core.chat.RichChat
import com.yaz.sms.core.security.ScreenGuard
import com.yaz.sms.core.security.isSensitiveData
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.yaz.sms.ui.component.BoldButton
import kotlinx.coroutines.withTimeoutOrNull
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Chatting with someone without any phone number: they scan this code, or
 * open the link, and the two phones exchange keys over the encrypted chat.
 * Their code read by the phone's camera, or their link, opens SMS the same
 * way. The code is the chat's own (a fingerprint, an address, two tokens):
 * no number, no name in it.
 */
@Composable
fun InviteDialog(onDismiss: () -> Unit, onJoined: (String) -> Unit) {
    val context = LocalContext.current
    val chat: RichChat = koinInject()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val link by produceState<String?>(null) { value = chat.inviteLink() }
    val code by produceState<ImageBitmap?>(null, link) { value = link?.let(::qr) }
    var joining by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    // The reasons told apart, in the order RichChat.joinByLink meets them: the chat off (enabled), a link that is not an
    // invite (Hello.fromLink), the engine not started (start, ready), the join itself refused (secure_join); a wait over
    // 20 seconds ends the spinner. Not ported: engine.call("secure_join") and the noNumber / save steps (RichChat does them).
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/chat/RichChat.kt#joinByLink
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/compose/Invite.kt#join
    fun join(text: String) {
        if (!chat.enabled) {
            haptics.reject()
            problem = "Encrypted chat is off"
            return
        }
        if (!looksLikeInvite(text) || Hello.fromLink(text.trim(), ByteArray(Hello.NONCE_BYTES)) == null) {
            haptics.reject()
            problem = "Not an invite link"
            return
        }
        joining = true
        problem = null
        scope.launch {
            var reached = false
            val address = withTimeoutOrNull(JOIN_WAIT) { chat.joinByLink(text).also { reached = true } }
            joining = false
            if (address != null) {
                haptics.done()
                onJoined(address)
            } else {
                haptics.reject()
                problem = when {
                    !reached -> "Could not reach the chat"
                    !chat.ready.value -> "The chat is not running"
                    else -> "Could not join"
                }
            }
        }
    }

    InviteCodeDialog(
        code = code,
        link = link,
        joining = joining,
        problem = problem,
        onShare = share@{
            val text = link ?: return@share
            haptics.tick()
            context.startActivity(
                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share your link")
            )
        },
        onPaste = {
            val pasted = context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (pasted.isBlank()) {
                haptics.reject()
                problem = "Copy their link first"
            } else join(pasted)
        },
        onDismiss = onDismiss
    )
}

/**
 * The user's code and link, laid as Frontr's dialogs (the user, 2026-12-02): the title names it, one short line above
 * the data (the code), the two ways to share, the state of a join in a few words, and Done alone, nothing being
 * pending, as RefreshDialog closes. Moved out of InviteDialog so that a picture draws it, as DeleteFolderDialog was
 * moved out of FoldersScreen.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#DeleteFolderDialog
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#RefreshDialog
 * not ported: DeleteFolderDialog (its frame is taken; a folder's name and count are its own)
 * not ported: RefreshDialog (its frame and Done are taken; its slider is its own)
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun InviteCodeDialog(
    code: ImageBitmap?,
    link: String?,
    joining: Boolean,
    problem: String?,
    onShare: () -> Unit,
    onPaste: () -> Unit,
    onDismiss: () -> Unit
) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        // The code is not for a screenshot, a recording or another app's overlay.
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        refuseObscuredTaps = true,
        icon = { Icon(AppIcons.Lock, null) },
        title = { Text("Without a number") },
        text = {
            ScreenGuard()
            // The code reaches only an accessibility tool (TalkBack), as Compose's createNodeInfo gives sensitive data.
            Column(Modifier.isSensitiveData(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Scan to chat, no number given", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                // Material 3's shape scale by role: ExtraLarge for a pane on the page.
                Box(
                    Modifier.size(220.dp).clip(ShapeDefaults.ExtraLarge).background(Color.White).padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bitmap = code
                    if (bitmap != null) Image(bitmap, contentDescription = "Your code", filterQuality = FilterQuality.None, modifier = Modifier.size(196.dp))
                    else if (link == null) CircularProgressIndicator()
                }
                // The two buttons wrap under each other at 200 % text or a narrow window (Compose's FlowRow).
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BoldButton(filled = true, onClick = onShare) { Text("Share my link") }
                    BoldButton(filled = false, onClick = onPaste) { Text("Paste theirs") }
                }
                when {
                    joining -> Text("Joining…", style = MaterialTheme.typography.bodyMedium)
                    problem != null -> Text(problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = { QuietButton(onClick = onDismiss) { Text("Done") } }
    )
}

/** How long a join may wait before the spinner stops (milliseconds). */
private const val JOIN_WAIT = 20_000L

/** A chat invite link: the engine's own form, nothing else. */
fun looksLikeInvite(text: String): Boolean {
    val t = text.trim()
    return t.length in 20..2000 && t.none(Char::isWhitespace) && t.startsWith("https://i.delta.chat/#")
}

/** A QR code of [text], one pixel per module, black on white. Internal so that a picture draws the real code. */
internal fun qr(text: String): ImageBitmap? = runCatching {
    val matrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 1)
    )
    val w = matrix.width
    val h = matrix.height
    val pixels = IntArray(w * h) { i -> if (matrix.get(i % w, i / w)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()

/**
 * An invite link that came from outside (a code read by the camera, a link
 * tapped elsewhere): never joined on its own, the user says yes first.
 */
@Composable
fun JoinQuestion(link: String, onDismiss: () -> Unit, onJoined: (String) -> Unit) {
    val chat: RichChat = koinInject()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var joining by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    JoinQuestionDialog(
        joining = joining,
        problem = problem,
        onStart = start@{
            // The same reasons told apart as InviteDialog.join, from RichChat.joinByLink's order of checks.
            if (!chat.enabled) {
                haptics.reject()
                problem = "Encrypted chat is off"
                return@start
            }
            if (Hello.fromLink(link.trim(), ByteArray(Hello.NONCE_BYTES)) == null) {
                haptics.reject()
                problem = "Not an invite link"
                return@start
            }
            joining = true
            problem = null
            scope.launch {
                var reached = false
                val address = withTimeoutOrNull(JOIN_WAIT) { chat.joinByLink(link).also { reached = true } }
                joining = false
                if (address != null) {
                    haptics.done()
                    onJoined(address)
                } else {
                    haptics.reject()
                    problem = when {
                        !reached -> "Could not reach the chat"
                        !chat.ready.value -> "The chat is not running"
                        else -> "Could not join"
                    }
                }
            }
        },
        onDismiss = onDismiss
    )
}

/**
 * An invite from outside, joined only on a yes: laid as Frontr's DeleteFolderDialog (a title that asks, one short line,
 * the action and Cancel), the line taken by what went wrong when a join fails. Its window drops touches while another
 * app's window covers it (refuseObscuredTaps). Moved out of JoinQuestion so that a picture draws it.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#DeleteFolderDialog
 * not ported: DeleteFolderDialog (its frame is taken; a folder's name and count are its own)
 */
@Composable
internal fun JoinQuestionDialog(joining: Boolean, problem: String?, onStart: () -> Unit, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        refuseObscuredTaps = true,
        icon = { Icon(AppIcons.Lock, null) },
        title = { Text("Start an encrypted chat?") },
        text = {
            Text(
                problem ?: "No number given on either side",
                color = if (problem != null) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = { BoldButton(filled = true, enabled = !joining, onClick = onStart) { Text(if (joining) "Joining…" else "Start") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
