package com.yaz.sms.core.chat

import android.app.KeyguardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.yaz.sms.core.dial.T9
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Who has the encrypted chat, for the user's other apps (requests.md point 71): Dialer asks which of a page's numbers
 * have a proven link, to offer the chat there. Method "links": extras "numbers", at most MAX_NUMBERS of them; the reply
 * is the BooleanArray "chat", in their order. Answered from chat-links.json alone, the chat engine not started, under our
 * own signature permission checked inside call(), and only while the phone is unlocked (an answer says whom the user
 * writes to). A link saved or dropped is announced on the door's uri ([changed]).
 * The door as SMS's PeopleDoor answers the Contacts app.
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/dial/PeopleDoor.kt#call
 */
class ChatDoor : ContentProvider() {

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        if (context.checkCallingPermission(context.packageName + ".permission.CHAT") != PackageManager.PERMISSION_GRANTED) throw SecurityException("Not allowed")
        if (context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false) return null
        return when (method) {
            "links" -> links(context, extras?.getStringArrayList("numbers").orEmpty().take(MAX_NUMBERS))
            else -> null
        }
    }

    private fun links(context: Context, numbers: List<String>): Bundle {
        val saved = load(context)
        return Bundle().apply {
            putBooleanArray("chat", BooleanArray(numbers.size) { i -> saved[key(numbers[i])]?.let { it.proven && it.chatId > 0 } == true })
        }
    }

    // The links as RichChat keeps them.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/chat/RichChat.kt#load
    private fun load(context: Context): Map<String, ChatLink> =
        runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, ChatLink>>(File(context.filesDir, "chat-links.json").readText()) }.getOrDefault(emptyMap())

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val MAX_NUMBERS = 400

        /** A number by its last nine digits; a person without a number by their chat address: RichChat's key of a link.
         * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/chat/RichChat.kt#key */
        fun key(phone: String) = if ('@' in phone) phone.trim().lowercase() else T9.clean(phone).removePrefix("+").takeLast(9)

        /** Told to whoever watches the door, when a link is saved or dropped. */
        fun changed(context: Context) = context.contentResolver.notifyChange(Uri.parse("content://" + context.packageName + ".chat"), null)
    }
}
