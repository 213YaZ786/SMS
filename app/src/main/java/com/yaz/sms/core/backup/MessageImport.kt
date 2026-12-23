/*
 * SMS Import / Export: a simple Android app for importing and exporting SMS and MMS messages,
 * call logs, and contacts, from and to JSON / NDJSON files.
 *
 * Copyright (c) 2021-2026 Thomas More
 *
 * This file is part of SMS Import / Export.
 *
 * SMS Import / Export is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SMS Import / Export is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with SMS Import / Export.  If not, see <https://www.gnu.org/licenses/>
 *
 */

// This file contains the routines that import SMS and MMS messages.
// Ported from sms-ie; duplicates are skipped as it does with its "deduplication" preference.
// https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/ImportExportMessages.kt#importMessages
// The file is hostile input, which sms-ie does not assume: it is read once whole before anything is written, with
// caps on a line, a part, the total and the entries; a name in the ZIP is never a path; only the providers' own
// columns are written; nothing imported is left waiting to be sent or downloaded; a part's type must be one.
// Left out: the preferences and excluded addresses.

package com.yaz.sms.core.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Log
import androidx.core.net.toUri
import com.yaz.sms.core.mms.OwnNumbers
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val LOG_TAG = "MessageImport"

/** A file that is not taken, with the few words that say why. */
class BadMessageFile(message: String) : Exception(message)

/** What a file may hold at most; [items] is the parts or the addresses of one message. */
data class ImportLimits(
    val line: Int = 2 * 1024 * 1024,
    val part: Long = 128L * 1024 * 1024,
    val total: Long = 4L * 1024 * 1024 * 1024,
    val entries: Int = 100_000,
    val messages: Int = 500_000,
    val items: Int = 200
)

private val CONTENT_TYPE = Regex("[A-Za-z0-9!#$&^_.+-]{1,64}/[A-Za-z0-9!#$&^_.+*-]{1,100}")

suspend fun importMessages(
    appContext: Context,
    inputStream: () -> InputStream?,
    limits: ImportLimits = ImportLimits(),
    updateProgress: suspend (MessageTotal) -> Unit
): MessageTotal = withContext(Dispatchers.IO) {
    try {
        // The whole file first: a bad one writes nothing.
        readFile(inputStream, limits, onMessage = {}, onData = { _, _ -> false })
        writeMessages(appContext, inputStream, limits, updateProgress)
    } catch (e: IOException) {
        throw BadMessageFile("Could not read this file")
    } catch (e: JSONException) {
        throw BadMessageFile("This file is damaged")
    } catch (e: StackOverflowError) {
        throw BadMessageFile("This file is damaged")
    }
}

/**
 * The ZIP walked as importMessages walks it: to "messages.ndjson", its lines, then the "data/" entries after it.
 * [onData] reads the entry itself (true) or leaves it to be counted and skipped (false).
 */
private suspend fun readFile(
    inputStream: () -> InputStream?,
    limits: ImportLimits,
    onMessage: suspend (JSONObject) -> Unit,
    onData: suspend (String, InputStream) -> Boolean
) {
    var total = 0L
    var entries = 0
    fun count(n: Int) {
        total += n
        if (total > limits.total) throw BadMessageFile("This file is too large")
    }
    ZipInputStream(inputStream() ?: throw BadMessageFile("Could not read this file")).use { zipInputStream ->
        fun nextEntry() = zipInputStream.nextEntry?.also {
            if (++entries > limits.entries) throw BadMessageFile("This file has too many entries")
            if (it.name.startsWith("/") || it.name.split('/', '\\').contains("..")) throw BadMessageFile("This file is not safe")
        }
        var zipEntry = nextEntry()
        while (zipEntry != null) {
            if (zipEntry.name == "messages.ndjson") break
            zipEntry = nextEntry()
        }
        if (zipEntry == null) throw BadMessageFile("Not a messages file")
        val lines = BufferedInputStream(zipInputStream)
        val line = ByteArrayOutputStream()
        var messages = 0
        while (true) {
            val byte = lines.read()
            if (byte >= 0) count(1)
            if (byte >= 0 && byte != '\n'.code) {
                if (line.size() >= limits.line) throw BadMessageFile("This file has a line too long")
                line.write(byte)
                continue
            }
            if (line.size() > 0) {
                coroutineContext.ensureActive()
                if (++messages > limits.messages) throw BadMessageFile("This file has too many messages")
                val messageJSON = JSONObject(line.toString(Charsets.UTF_8.name()))
                val messageParts = messageJSON.optJSONArray("__parts")?.length() ?: 0
                val recipientAddresses = messageJSON.optJSONArray("__recipient_addresses")?.length() ?: 0
                if (messageParts > limits.items || recipientAddresses > limits.items) throw BadMessageFile("This file is damaged")
                onMessage(messageJSON)
                line.reset()
            }
            if (byte < 0) break
        }
        zipEntry = nextEntry()
        while (zipEntry != null) {
            coroutineContext.ensureActive()
            var size = 0L
            val bounded = object : java.io.FilterInputStream(zipInputStream) {
                override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { n ->
                    if (n > 0) {
                        size += n
                        if (size > limits.part) throw BadMessageFile("This file has an attachment too large")
                        count(n)
                    }
                }
            }
            if (!(zipEntry.name.startsWith("data/") && onData(zipEntry.name.substring(5), bounded))) {
                val buffer = ByteArray(65536)
                while (bounded.read(buffer, 0, buffer.size) > -1) coroutineContext.ensureActive()
            }
            zipEntry = nextEntry()
        }
    }
}

private suspend fun writeMessages(
    appContext: Context,
    inputStream: () -> InputStream?,
    limits: ImportLimits,
    updateProgress: suspend (MessageTotal) -> Unit
): MessageTotal {
    val totals = MessageTotal()
    // get column names of local SMS, MMS, MMS address, and MMS part tables
    fun columnNames(uri: Uri, removed: Set<String>): Set<String> {
        val columns = mutableSetOf<String>()
        appContext.contentResolver.query(uri, null, null, null, null)?.use { columns.addAll(it.columnNames) }
        columns.removeAll(removed)
        return columns
    }
    val never = setOf("_id", "thread_id", "deleted", "sync_state", "need_download", "_data")
    val smsColumns = columnNames(Telephony.Sms.CONTENT_URI, never)
    val mmsColumns = columnNames(Telephony.Mms.CONTENT_URI, never)
    // I don't know if there's a way to query the MMS address table without supplying a
    // dummy message ID, but this seems to work:
    val addressColumns = columnNames("content://mms/0/addr".toUri(), setOf(Telephony.Mms.Addr.MSG_ID, "_id", "_count"))
    val partColumns = columnNames("content://mms/part".toUri(), setOf(Telephony.Mms.Part.MSG_ID, "_id", "_data", "_count"))
    val own = OwnNumbers.of(appContext)
    // A thread is found by its people, never by the file's thread number.
    val threadIdMap = HashMap<Set<String>, Long>()
    fun getOrCreateThreadId(people: Set<String>): Long =
        threadIdMap.getOrPut(people) { Telephony.Threads.getOrCreateThreadId(appContext, people) }
    // The following line assumes that no binary data file is ever referenced by more than one message part
    val mmsPartMap = mutableMapOf<String, Uri>()
    // The messages whose data has not arrived yet, by the data's name.
    val pending = mutableMapOf<String, Uri>()

    suspend fun importLine(messageJSON: JSONObject) {
        val messageMetadata = ContentValues()
        // See sms-ie's issue 128
        messageJSON.put("sub_id", "-1")
        if (!messageJSON.has("m_type")) { // it's SMS
            val address = messageJSON.optString(Telephony.Sms.ADDRESS)
            if (address.isBlank()) return
            // Nothing from a file waits to be sent: outbox and queued come in as failed.
            val type = messageJSON.optString(Telephony.Sms.TYPE).toIntOrNull()
            if (type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED) {
                messageJSON.put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED.toString())
            }
            val smsDuplicatesCursor = appContext.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                "${Telephony.Sms.ADDRESS}=? AND ${Telephony.Sms.TYPE}=? AND ${Telephony.Sms.DATE}=? AND ${Telephony.Sms.BODY}=?",
                arrayOf(
                    address,
                    messageJSON.optString(Telephony.Sms.TYPE),
                    messageJSON.optString(Telephony.Sms.DATE),
                    messageJSON.optString(Telephony.Sms.BODY)
                ),
                null
            )
            smsDuplicatesCursor?.use { if (it.moveToFirst()) return }
            messageJSON.keys().forEach { key ->
                if (key in smsColumns) messageMetadata.put(key, messageJSON.getString(key))
            }
            messageMetadata.put("thread_id", getOrCreateThreadId(setOf(address)))
            val insertUri = appContext.contentResolver.insert(Telephony.Sms.CONTENT_URI, messageMetadata)
            if (insertUri == null) {
                Log.e(LOG_TAG, "SMS insert failed!")
            } else {
                totals.sms++
                updateProgress(totals.copy())
            }
        } else { // it's MMS
            // Only messages sent or retrieved: an announcement would have a file's address downloaded.
            val messageType = messageJSON.optString(Telephony.Mms.MESSAGE_TYPE).toIntOrNull()
            if (messageType != 128 && messageType != 132) return
            if (messageJSON.optString(Telephony.Mms.MESSAGE_BOX).toIntOrNull() == Telephony.Mms.MESSAGE_BOX_OUTBOX) {
                messageJSON.put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_FAILED.toString())
            }
            val messageParts = messageJSON.optJSONArray("__parts")
            val parts = (0 until (messageParts?.length() ?: 0)).map { messageParts!!.getJSONObject(it) }
            if (parts.any { !CONTENT_TYPE.matches(it.optString(Telephony.Mms.Part.CONTENT_TYPE)) }) return

            val messageID = messageJSON.optString(Telephony.Mms.MESSAGE_ID)
            val contentLocation = messageJSON.optString(Telephony.Mms.CONTENT_LOCATION)
            var selection = "${Telephony.Mms.DATE}=? AND ${Telephony.Mms.MESSAGE_BOX}=?"
            var selectionArgs = arrayOf(
                messageJSON.optString(Telephony.Mms.DATE),
                messageJSON.optString(Telephony.Mms.MESSAGE_BOX)
            )
            if (messageID != "") {
                selection = "$selection AND ${Telephony.Mms.MESSAGE_ID}=?"
                selectionArgs += messageID
            } else if (contentLocation != "") {
                selection = "$selection AND ${Telephony.Mms.CONTENT_LOCATION}=?"
                selectionArgs += contentLocation
            }
            val mmsDuplicatesCursor = appContext.contentResolver.query(
                Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), selection, selectionArgs, null
            )
            mmsDuplicatesCursor?.use { if (it.moveToFirst()) return }
            messageJSON.keys().forEach { key ->
                if (key in mmsColumns) messageMetadata.put(key, messageJSON.getString(key))
            }
            val addresses = mutableListOf<JSONObject>()
            messageJSON.optJSONObject("__sender_address")?.let { addresses.add(it) }
            val recipientAddresses = messageJSON.optJSONArray("__recipient_addresses")
            recipientAddresses?.let {
                for (i in 0 until recipientAddresses.length()) {
                    addresses.add(recipientAddresses.getJSONObject(i))
                }
            }
            val all = addresses.map { it.optString(Telephony.Mms.Addr.ADDRESS) }
                .filter { it.isNotBlank() && it != "insert-address-token" }.toSet()
            val people = all.filterNot { OwnNumbers.isOwn(it, own) }.toSet().ifEmpty { all }
            // A message with nobody has no conversation to go in.
            if (people.isEmpty()) return
            messageMetadata.put("thread_id", getOrCreateThreadId(people))
            val insertUri = appContext.contentResolver.insert(Telephony.Mms.CONTENT_URI, messageMetadata)
            if (insertUri == null) {
                Log.e(LOG_TAG, "MMS insert failed!")
                return
            }
            val messageId = insertUri.lastPathSegment.orEmpty()
            var whole = false
            try {
                val addressUri = "content://mms/$messageId/addr".toUri()
                addresses.forEach { address ->
                    val addressContentValues = ContentValues()
                    for (addressKey in address.keys()) {
                        if (addressKey in addressColumns) addressContentValues.put(addressKey, address.getString(addressKey))
                    }
                    // Attempting to import "sub_id"s can cause address import to fail: sms-ie's issue 213
                    if (addressContentValues.containsKey("sub_id")) addressContentValues.put("sub_id", "-1")
                    addressContentValues.put(Telephony.Mms.Addr.MSG_ID, messageId)
                    appContext.contentResolver.insert(addressUri, addressContentValues) ?: throw IOException("address")
                }
                val partUri = "content://mms/$messageId/part".toUri()
                parts.forEach { messagePart ->
                    val part = ContentValues()
                    part.put(Telephony.Mms.Part.MSG_ID, messageId)
                    for (partKey in messagePart.keys()) {
                        if (partKey in partColumns) part.put(partKey, messagePart.getString(partKey))
                    }
                    // sms-ie's issue 142
                    if (part.containsKey("sub_id")) part.put("sub_id", "-1")
                    val insertPartUri = appContext.contentResolver.insert(partUri, part) ?: throw IOException("part")
                    val filename = messagePart.optString(Telephony.Mms.Part._DATA)
                    if (filename != "") {
                        val name = filename.toUri().lastPathSegment.toString()
                        mmsPartMap[name] = insertPartUri
                        pending[name] = insertUri
                    }
                }
                whole = true
            } finally {
                // Never half a message.
                if (!whole) appContext.contentResolver.delete(insertUri, null, null)
            }
            totals.mms++
            updateProgress(totals.copy())
        }
    }

    val inFile = mutableSetOf<String>()
    var done = false
    try {
        readFile(inputStream, limits, onMessage = ::importLine) { name, data ->
            val partUri = mmsPartMap[name] ?: return@readFile false
            inFile.add(name)
            val buffer = ByteArray(1048576)
            appContext.contentResolver.openOutputStream(partUri, "wt")?.use { outputStream ->
                var n = data.read(buffer, 0, buffer.size)
                while (n > -1) {
                    outputStream.write(buffer, 0, n)
                    n = data.read(buffer, 0, buffer.size)
                }
                pending.remove(name)
            } ?: Log.e(LOG_TAG, "Error opening OutputStream to write MMS binary data")
            true
        }
        done = true
    } finally {
        // Stopped or failed on the way: a message whose data did not all arrive goes. In a file read to its end, a
        // data entry that was never there is left as sms-ie leaves it.
        val half = if (done) pending.filterKeys { it in inFile } else pending
        half.values.toSet().forEach { appContext.contentResolver.delete(it, null, null) }
    }
    return totals
}
