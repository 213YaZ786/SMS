package com.yaz.sms.feature.thread

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.mms.Attachment
import com.yaz.sms.di.appModule
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The + tile Video, as Fossify Messages' launchCaptureVideoIntent: the phone's camera app is asked for a film,
 * and the one it answers with goes with the message. The camera's answer is Robolectric's receiveResult.
 * https://robolectric.org/javadoc/latest/org/robolectric/shadows/ShadowActivity.html
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class RecordVideoTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    class Films : ContentProvider() {
        private fun film() = File(context!!.cacheDir, "film.mp4").apply {
            writeBytes(byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray() + ByteArray(12))
        }
        override fun onCreate() = true
        override fun getType(uri: Uri) = "video/mp4"
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(film(), ParcelFileDescriptor.MODE_READ_ONLY)
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor =
            MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { addRow(arrayOf<Any>("film.mp4", 24L)) }
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
    }

    private val tiles = AttachTilesState()
    private var sent: List<Attachment>? = null

    // PageTopScreenshotTest's forgetFileRoots (FileProvider keeps an earlier test's folder).
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/screenshot/PageTopScreenshotTest.kt#forgetFileRoots
    private fun forgetFileRoots() {
        val cache = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    @Before
    fun startKoinAndComposer() {
        forgetFileRoots()
        Robolectric.setupContentProvider(Films::class.java, "films.test")
        // The camera app's provider, known to Android by its package, as SistersTest sets one up.
        // https://robolectric.org/javadoc/latest/org/robolectric/shadows/ShadowPackageManager.html
        val packages = shadowOf(compose.activity.packageManager)
        packages.installPackage(android.content.pm.PackageInfo().apply { packageName = "films.app" })
        packages.addOrUpdateProvider(android.content.pm.ProviderInfo().apply {
            packageName = "films.app"
            authority = "films.test"
            name = Films::class.java.name
        })
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.CAMERA)
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
        compose.setContent {
            MaterialTheme {
                Composer(
                    initial = "", quote = null, onClearQuote = {}, modifier = Modifier, tiles = tiles,
                    onSend = { _, _, attachments -> sent = attachments; true }
                )
            }
        }
        compose.waitForIdle()
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
        forgetFileRoots()
    }

    private fun recordAnswering(result: Int, film: Uri?) {
        compose.runOnUiThread { tiles.eventSink(Drop.VIDEO) }
        compose.waitForIdle()
        val asked = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals(MediaStore.ACTION_VIDEO_CAPTURE, asked.action)
        compose.runOnUiThread { shadowOf(compose.activity).receiveResult(asked, result, Intent().setData(film)) }
        compose.waitForIdle()
    }

    @Test
    fun `the film recorded goes with the message`() {
        val film = Uri.parse("content://films.test/1")
        recordAnswering(Activity.RESULT_OK, film)
        compose.onNode(hasContentDescription("Send") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf(Attachment(film, "video/mp4")), sent)
    }

    @Test
    fun `a file address adds nothing`() = addsNothing(Activity.RESULT_OK, Uri.parse("file:///data/data/com.yaz.sms/files/settings.json"))

    // This app's own provider behind a user id: ContentResolver opens it (here Robolectric's setupContentProvider
    // under that authority), PackageManager resolves no owner.
    // https://raw.githubusercontent.com/robolectric/robolectric/master/robolectric/src/test/java/org/robolectric/android/controller/ContentProviderControllerTest.java#contentProviderShouldBeCreatedBeforeBeingRegistered
    @Test
    fun `an address whose owner Android does not resolve adds nothing`() {
        val authority = "0@${compose.activity.packageName}.mms"
        Robolectric.setupContentProvider(Films::class.java, authority)
        addsNothing(Activity.RESULT_OK, Uri.parse("content://$authority/1"))
    }

    @Test
    fun `a camera left without recording adds nothing`() = addsNothing(Activity.RESULT_CANCELED, Uri.parse("content://films.test/1"))

    // One answer per test: Robolectric's receiveResult, then the composer read back, no Send while nothing is attached.
    // https://robolectric.org/javadoc/latest/org/robolectric/shadows/ShadowActivity.html#receiveResult
    private fun addsNothing(result: Int, film: Uri) {
        recordAnswering(result, film)
        compose.onNode(hasContentDescription("Send") and hasClickAction()).assertDoesNotExist()
    }
}
