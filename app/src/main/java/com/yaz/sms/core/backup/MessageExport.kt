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

// This file contains the routines that export SMS and MMS messages.
// Ported from sms-ie, with its format, so that its files open here and ours open there.
// https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/ImportExportMessages.kt#exportMessages
// https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/ImportExportMessages.kt#smsToJSON
// https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/ImportExportMessages.kt#mmsToJSON
// https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/ImportExportMessages.kt#isCompressibleContentType
// Left out: the preferences (every SMS and MMS, their binary data, media stored as it is), and "__display_name"
// (contacts are not exported).

package com.yaz.sms.core.backup

import android.content.Context
import android.database.Cursor.FIELD_TYPE_BLOB
import android.net.Uri
import android.provider.Telephony
import android.util.Base64
import android.util.Log
import androidx.core.net.toUri
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val LOG_TAG = "MessageExport"

// PduHeaders.FROM, the type of the sender's row in the MMS address table.
const val PDU_HEADERS_FROM = "137"

data class MessageTotal(var sms: Int = 0, var mms: Int = 0)

data class MmsBinaryPart(val uri: Uri, val filename: String, val compressible: Boolean)

// MMS parts carrying already-compressed payloads (images, audio, video, ...)
// only waste CPU and battery when deflated again, so they are STORED
// uncompressed. Uncompressed media formats (per their MIME types) still
// benefit from deflation.
private val COMPRESSIBLE_MEDIA_TYPES = setOf(
    "image/bmp", "image/x-bmp", "image/x-ms-bmp",
    "image/tiff",
    "audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave",
    "audio/aiff", "audio/x-aiff",
    "audio/midi", "audio/x-midi", "audio/mid",
)

private fun isCompressibleContentType(contentType: String): Boolean {
    val type = contentType.substringBefore(';').trim().lowercase()
    return type.isEmpty() || type.startsWith("text/")
            || type == "application/smil"
            || type == "application/json" || type == "application/xml"
            || type.endsWith("+xml") || type.endsWith("+json") || type.endsWith("+text")
            || type in COMPRESSIBLE_MEDIA_TYPES
}

/** Every SMS and MMS into a ZIP: "messages.ndjson", one message a line, then the parts' files under "data/". */
suspend fun exportMessages(
    appContext: Context, outputStream: OutputStream?, updateProgress: suspend (MessageTotal) -> Unit
): MessageTotal {
    return withContext(Dispatchers.IO) {
        val totals = MessageTotal()
        // the BufferedOutputStream coalesces the small per-message JSON writes
        // into larger writes to the (often slow) SAF-provided file descriptor
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOutputStream ->
            val jsonZipEntry = ZipEntry("messages.ndjson")
            zipOutputStream.putNextEntry(jsonZipEntry)
            totals.sms = smsToJSON(appContext, zipOutputStream) { updateProgress(MessageTotal(it, 0)) }
            val mmsPartList = mutableListOf<MmsBinaryPart>()
            totals.mms = mmsToJSON(appContext, zipOutputStream, mmsPartList) { updateProgress(MessageTotal(totals.sms, it)) }
            zipOutputStream.closeEntry()

            val buffer = ByteArray(1048576)
            mmsPartList.forEach {
                coroutineContext.ensureActive()

                val partZipEntry = ZipEntry(it.filename)
                try {
                    if (!it.compressible) {
                        // STORED entries must declare their size and CRC-32
                        // before they are written, which costs one extra
                        // read pass over the provider stream; still far
                        // cheaper than deflating incompressible data.
                        appContext.contentResolver.openInputStream(it.uri)?.use { inputStream ->
                            var size = 0L
                            val crc = CRC32()
                            var n = inputStream.read(buffer)
                            while (n > -1) {
                                crc.update(buffer, 0, n)
                                size += n
                                n = inputStream.read(buffer)
                            }
                            partZipEntry.method = ZipEntry.STORED
                            partZipEntry.size = size
                            partZipEntry.compressedSize = size
                            partZipEntry.crc = crc.value
                        }
                    }
                    zipOutputStream.putNextEntry(partZipEntry)
                    appContext.contentResolver.openInputStream(it.uri)?.use { inputStream ->
                        var n = inputStream.read(buffer)
                        while (n > -1) {
                            zipOutputStream.write(buffer, 0, n)
                            n = inputStream.read(buffer)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(LOG_TAG, "Error accessing binary data for an MMS message part: " + e.javaClass.simpleName)
                }
                zipOutputStream.closeEntry()
            }
        }
        totals
    }
}

private suspend fun smsToJSON(
    appContext: Context,
    zipOutputStream: ZipOutputStream,
    updateProgress: suspend (Int) -> Unit,
): Int {
    var progress = 0
    val smsCursor = appContext.contentResolver.query(Telephony.Sms.CONTENT_URI, null, null, null, null)
    smsCursor?.use {
        if (it.moveToFirst()) {
            do {
                coroutineContext.ensureActive()
                val smsMessage = JSONObject()
                it.columnNames.forEachIndexed { i, columnName ->
                    val value = it.getString(i)
                    if (value != null) smsMessage.put(columnName, value)
                }
                zipOutputStream.write((smsMessage.toString() + "\n").toByteArray())

                progress++
                updateProgress(progress)
            } while (it.moveToNext())
        }
    }
    return progress
}

private suspend fun mmsToJSON(
    appContext: Context,
    zipOutputStream: ZipOutputStream,
    mmsPartList: MutableList<MmsBinaryPart>,
    updateProgress: suspend (Int) -> Unit,
): Int {
    var progress = 0
    val mmsCursor = appContext.contentResolver.query(Telephony.Mms.CONTENT_URI, null, null, null, null)
    mmsCursor?.use {
        if (it.moveToFirst()) {
            val msgIdIndex = it.getColumnIndexOrThrow("_id")
            // write MMS metadata
            do {
                coroutineContext.ensureActive()
                val mmsMessage = JSONObject()
                it.columnNames.forEachIndexed { i, columnName ->
                    if (it.getType(i) != FIELD_TYPE_BLOB) {
                        val value = it.getString(i)
                        if (value != null) mmsMessage.put(columnName, value)
                    } else {
                        val value = it.getBlob(i)
                        if (value != null) mmsMessage.put(
                            "${columnName}__base64__", Base64.encodeToString(value, Base64.NO_WRAP)
                        )
                    }
                }
                // the addresses, read as sms-ie reads them
                val msgId = it.getString(msgIdIndex)
                val addressCursor = appContext.contentResolver.query(
                    "content://mms/$msgId/addr".toUri(), null, null, null, null
                )
                addressCursor?.use { address ->
                    val addressTypeIndex = address.getColumnIndexOrThrow(Telephony.Mms.Addr.TYPE)
                    // write sender address object
                    if (address.moveToFirst()) {
                        do {
                            if (address.getString(addressTypeIndex) == PDU_HEADERS_FROM) {
                                val mmsSenderAddress = JSONObject()
                                address.columnNames.forEachIndexed { i, columnName ->
                                    val value = address.getString(i)
                                    if (value != null) mmsSenderAddress.put(columnName, value)
                                }
                                mmsMessage.put("__sender_address", mmsSenderAddress)
                                break
                            }
                        } while (address.moveToNext())
                    }
                    // write array of recipient address objects
                    if (address.moveToFirst()) {
                        val mmsRecipientAddresses = JSONArray()
                        do {
                            if (address.getString(addressTypeIndex) != PDU_HEADERS_FROM) {
                                val mmsRecipientAddress = JSONObject()
                                address.columnNames.forEachIndexed { i, columnName ->
                                    val value = address.getString(i)
                                    if (value != null) mmsRecipientAddress.put(columnName, value)
                                }
                                mmsRecipientAddresses.put(mmsRecipientAddress)
                            }
                        } while (address.moveToNext())
                        mmsMessage.put("__recipient_addresses", mmsRecipientAddresses)
                    }
                }
                val partCursor = appContext.contentResolver.query(
                    "content://mms/part".toUri(), null, "mid=?", arrayOf(msgId), "seq ASC"
                )
                // write array of MMS parts
                partCursor?.use { part ->
                    if (part.moveToFirst()) {
                        val mmsParts = JSONArray()
                        val partIdIndex = part.getColumnIndexOrThrow("_id")
                        val dataIndex = part.getColumnIndexOrThrow("_data")
                        do {
                            val mmsPart = JSONObject()
                            part.columnNames.forEachIndexed { i, columnName ->
                                val value = part.getString(i)
                                if (value != null) mmsPart.put(columnName, value)
                            }
                            if (part.getString(dataIndex) != null) {
                                var filename = mmsPart.getString(Telephony.Mms.Part._DATA)
                                    .toUri().lastPathSegment
                                // see MmsProvider in Android's TelephonyProvider
                                if (filename == null) {
                                    filename = "MISSING_FILENAME" + System.currentTimeMillis() +
                                        mmsPart.optString(Telephony.Mms.Part.CONTENT_LOCATION)
                                    mmsPart.put(Telephony.Mms.Part._DATA, filename)
                                }
                                filename = "data/$filename"
                                mmsPartList.add(
                                    MmsBinaryPart(
                                        ("content://mms/part/" + part.getString(partIdIndex)).toUri(),
                                        filename,
                                        isCompressibleContentType(mmsPart.optString(Telephony.Mms.Part.CONTENT_TYPE)),
                                    )
                                )
                            }
                            mmsParts.put(mmsPart)
                        } while (part.moveToNext())
                        mmsMessage.put("__parts", mmsParts)
                    }
                }
                zipOutputStream.write((mmsMessage.toString() + "\n").toByteArray())
                progress++
                updateProgress(progress)
            } while (it.moveToNext())
        }
    }
    return progress
}
