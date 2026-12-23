package com.yaz.sms.core.backup

// Point 57: a round trip through the export and the import, and hostile files. Android's SMS and MMS provider is
// stood in by rows in memory, registered as ShadowContentResolver.registerProviderInternal, a provider of its own as
// MutablePendingIntentsTest's Stores.
// https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/core/sms/MutablePendingIntentsTest.kt#L133-L153
// https://raw.githubusercontent.com/tmo1/sms-ie/master/app/src/main/java/com/github/tmo1/sms_ie/ImportExportMessages.kt#L456-L470
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class MessageBackupTest {

    class Stores : ContentProvider() {
        val tables = HashMap<String, MutableList<ContentValues>>()
        private var next = 1L
        private val columns = mapOf(
            "sms" to listOf("_id", "thread_id", "address", "body", "date", "type", "read", "sub_id"),
            "mms" to listOf("_id", "thread_id", "date", "msg_box", "m_type", "m_id", "ct_l", "read", "sub_id", "sub"),
            "addr" to listOf("_id", "msg_id", "address", "type", "charset"),
            "part" to listOf("_id", "mid", "seq", "ct", "name", "cl", "text", "_data")
        )

        fun rows(table: String) = tables.getOrPut(table) { mutableListOf() }

        private fun table(uri: Uri): String = when {
            uri.authority == "sms" -> "sms"
            uri.pathSegments.lastOrNull() == "addr" -> "addr"
            uri.pathSegments.contains("part") -> "part"
            else -> "mms"
        }

        override fun onCreate() = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            if (uri.authority == "mms-sms") return MatrixCursor(arrayOf("_id")).apply { addRow(arrayOf<Any>(1L)) }
            val table = table(uri)
            val names = projection?.toList() ?: columns.getValue(table)
            val wanted = selection?.split(" AND ")?.map { it.substringBefore("=").trim() }.orEmpty()
            val cursor = MatrixCursor(names.toTypedArray())
            rows(table).filter { row ->
                wanted.withIndex().all { (i, column) -> row.getAsString(column).orEmpty() == selectionArgs?.get(i) } &&
                    (table != "addr" || row.getAsString("msg_id") == uri.pathSegments[0])
            }.forEach { row -> cursor.addRow(names.map { row.getAsString(it) }) }
            return cursor
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val table = table(uri)
            val row = ContentValues(values)
            val id = next++
            row.put("_id", id)
            if (table == "part" && row.getAsString("ct")?.startsWith("image/") == true) row.put("_data", "/data/app_parts/PART_$id")
            rows(table) += row
            return Uri.parse(if (table == "part") "content://mms/part/$id" else "content://$table/$id")
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            rows(table(uri)).removeAll { it.getAsString("_id") == uri.lastPathSegment }
            return 1
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(
            file(uri.lastPathSegment!!),
            if (mode == "r") ParcelFileDescriptor.MODE_READ_ONLY
            else ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        )

        fun file(part: String) = File(context!!.cacheDir, "part-$part")

        override fun getType(uri: Uri): String? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val stores = Stores()
    private val picture = ByteArray(5000) { (it % 251).toByte() }

    @Before
    fun standInForTheProvider() {
        stores.attachInfo(context, android.content.pm.ProviderInfo().apply { authority = "sms;mms;mms-sms" })
        listOf("sms", "mms", "mms-sms").forEach { ShadowContentResolver.registerProviderInternal(it, stores) }
    }

    private fun values(vararg pairs: Pair<String, String>) = ContentValues().apply { pairs.forEach { put(it.first, it.second) } }

    private fun zip(lines: String, vararg data: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("messages.ndjson"))
            zip.write(lines.toByteArray())
            data.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
            }
        }
        return out.toByteArray()
    }

    private fun import(file: ByteArray, limits: ImportLimits = ImportLimits()) =
        runBlocking { importMessages(context, { ByteArrayInputStream(file) }, limits) {} }

    private fun sms(body: String, extra: String = "") =
        """{"address":"+33600000001","body":"$body","date":"1700000000000","type":"1"$extra}""" + "\n"

    private fun refused(file: ByteArray, limits: ImportLimits = ImportLimits()) {
        assertThrows(BadMessageFile::class.java) { import(file, limits) }
        assertTrue(stores.rows("sms").isEmpty() && stores.rows("mms").isEmpty() && stores.rows("part").isEmpty())
    }

    @Test
    fun whatIsExportedComesBack() {
        stores.rows("sms") += values("_id" to "90", "thread_id" to "4", "address" to "+33600000001", "body" to "Hello\nthere", "date" to "1700000000000", "type" to "1")
        stores.rows("mms") += values("_id" to "91", "thread_id" to "4", "date" to "1700000001", "msg_box" to "1", "m_type" to "132", "m_id" to "abc", "sub" to "Lunch")
        stores.rows("addr") += values("_id" to "92", "msg_id" to "91", "address" to "+33600000001", "type" to "137")
        stores.rows("part") += values("_id" to "93", "mid" to "91", "seq" to "0", "ct" to "text/plain", "text" to "Look")
        stores.rows("part") += values("_id" to "94", "mid" to "91", "seq" to "1", "ct" to "image/png", "_data" to "/data/app_parts/PART_94")
        stores.file("94").writeBytes(picture)

        val out = ByteArrayOutputStream()
        assertEquals(MessageTotal(1, 1), runBlocking { exportMessages(context, out) {} })
        stores.tables.clear()

        assertEquals(MessageTotal(1, 1), import(out.toByteArray()))
        assertEquals("Hello\nthere", stores.rows("sms").single().getAsString("body"))
        assertEquals("Lunch", stores.rows("mms").single().getAsString("sub"))
        assertEquals("+33600000001", stores.rows("addr").single().getAsString("address"))
        val image = stores.rows("part").single { it.getAsString("ct") == "image/png" }
        assertArrayEquals(picture, stores.file(image.getAsString("_id")).readBytes())

        // Again: everything is there already.
        assertEquals(MessageTotal(0, 0), import(out.toByteArray()))
        assertEquals(1, stores.rows("sms").size)
        assertEquals(1, stores.rows("mms").size)
    }

    @Test
    fun aNameThatClimbsOutIsRefused() = refused(zip(sms("a"), "data/../../shared_prefs/x" to ByteArray(3)))

    @Test
    fun aHugeLineIsRefused() = refused(zip(sms("a") + sms("b".repeat(500))), ImportLimits(line = 200))

    @Test
    fun badJsonWritesNothing() = refused(zip(sms("a") + "{not json\n"))

    @Test
    fun aDeeplyNestedLineIsRefused() = refused(zip(sms("a") + "{\"a\":" + "[".repeat(200_000) + "\n"))

    @Test
    fun anOversizedPartIsRefused() = refused(zip(sms("a"), "data/PART_1" to picture), ImportLimits(part = 100))

    @Test
    fun aFileThatIsNotOneIsRefused() = refused("not a zip at all".toByteArray())

    @Test
    fun onlyKnownColumnsAreWrittenAndNothingWaitsToBeSent() {
        val line = sms("a", ""","evil":"1","_data":"/etc/x","thread_id":"999","_id":"5"""").replace("\"type\":\"1\"", "\"type\":\"6\"")
        assertEquals(MessageTotal(1, 0), import(zip(line)))
        val row = stores.rows("sms").single()
        assertTrue(!row.containsKey("evil") && !row.containsKey("_data"))
        assertEquals("1", row.getAsString("thread_id"))
        assertEquals("5", row.getAsString("type"))
    }

    @Test
    fun anAnnouncementAndAPartWithoutATypeAreLeftOut() {
        val announcement = """{"m_type":"130","msg_box":"1","date":"1","ct_l":"http://x/","__sender_address":{"address":"+33600000001","type":"137"}}"""
        val untyped = """{"m_type":"132","msg_box":"1","date":"2","__sender_address":{"address":"+33600000001","type":"137"},"__parts":[{"ct":"../../x","_data":"a"}]}"""
        assertEquals(MessageTotal(0, 0), import(zip(announcement + "\n" + untyped + "\n")))
        assertTrue(stores.rows("mms").isEmpty())
    }
}
