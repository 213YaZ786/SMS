package com.yaz.sms.core.call

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.yaz.sms.core.chat.RichChat
import com.yaz.sms.core.sms.OpenRequests
import org.koin.android.ext.android.inject

/**
 * A sister app's request for an encrypted call with a number (requests.md point 72): Dialer's action on a page whose
 * number has the chat (ChatDoor). Data smsto:, extra "video" (Boolean). Only apps holding SMS's signature permission
 * CHAT may start it (the manifest). Read as ShowMessage reads a request: the typed getters, one number or nothing.
 */
data class EncryptedCallRequest(val number: String, val video: Boolean) {

    companion object {
        const val ACTION = "com.yaz.sms.action.ENCRYPTED_CALL"
        const val EXTRA_VIDEO = "video"

        /** The request an intent carries, or null when it is another one, or names no single number.
         * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/sms/ShowMessage.kt#of */
        fun of(intent: Intent?): EncryptedCallRequest? {
            if (intent?.action != ACTION) return null
            return runCatching {
                val data = intent.data
                val number = if (data?.scheme != "smsto") null else OpenRequests.addressesOf(data.schemeSpecificPart).singleOrNull()
                if (number == null) null else EncryptedCallRequest(number, intent.getBooleanExtra(EXTRA_VIDEO, false))
            }.getOrNull()
        }
    }
}

/**
 * The call asked for from outside, with no screen of its own but the permission asks, placed as the conversation places
 * one (ThreadScreen's rememberCallChoices): the microphone, and the camera for video, asked where missing; the number's
 * proven link checked; then CallBook.place, Dialer showing the call; then it finishes.
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/thread/ThreadScreen.kt#rememberCallChoices
 * not ported: rememberCallChoices (point 72)
 */
class EncryptedCallActivity : ComponentActivity() {

    private val chat: RichChat by inject()
    private var request: EncryptedCallRequest? = null

    private val askMedia = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val asked = request
        if (asked != null && granted[Manifest.permission.RECORD_AUDIO] != false) encryptedCall(asked)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val asked = EncryptedCallRequest.of(intent)
        request = asked
        if (asked == null) finish()
        else if (savedInstanceState == null) call(asked)
    }

    private fun call(asked: EncryptedCallRequest) {
        val needed = listOfNotNull(Manifest.permission.RECORD_AUDIO, if (asked.video) Manifest.permission.CAMERA else null)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) {
            encryptedCall(asked)
            finish()
        } else askMedia.launch(needed.toTypedArray())
    }

    private fun encryptedCall(asked: EncryptedCallRequest) {
        if (chat.linkFor(asked.number) == null) toast("No encrypted chat with this number")
        else if (!CallBook.place(applicationContext, asked.number, asked.video)) toast("The call cannot be made now.")
    }

    private fun toast(words: String) = Toast.makeText(applicationContext, words, Toast.LENGTH_LONG).show()
}
