package com.yaz.sms.ui.component

import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A changed photo shows, although Android keeps the address of a contact's thumbnail (contacts/<id>/photo): the same
 * address answers other bytes, as Robolectric's own test gives a resolver its streams, and the face drawn is read from its
 * pixels. The old one stays until the new one is read, never the letter between them.
 * https://github.com/robolectric/robolectric/blob/master/robolectric/src/test/java/org/robolectric/shadows/ShadowContentResolverTest.java#registerInputStreamSupplier_shouldReturnStream
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/ContactPhotoManager.java#refreshCache
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ContactPhotoManagerTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val photo = "content://com.android.contacts/contacts/7/photo"
    @Volatile private var bytes = picture(Color.Red)
    @Volatile private var gate = CountDownLatch(0)
    private val asked = AtomicInteger()

    private fun picture(colour: Color): ByteArray {
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(colour.toArgb()) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun show() {
        shadowOf(rule.activity.contentResolver).registerInputStreamSupplier(Uri.parse(photo)) {
            asked.incrementAndGet()
            gate.await(10, TimeUnit.SECONDS)
            ByteArrayInputStream(bytes)
        }
        rule.setContent { MaterialTheme { ContactAvatar("Amina", photo, 64.dp, Modifier.testTag("face"), flat = true) } }
        rule.waitUntil(5_000) { face() == Color.Red }
    }

    private fun face(): Color = rule.onNodeWithTag("face").captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }

    @Test
    fun aChangedPhotoShowsAtTheSameAddress() {
        show()
        bytes = picture(Color.Green)
        rule.runOnUiThread { ContactPhotoManager.refreshCache() }
        rule.waitUntil("The old photo is still shown", 5_000) { face() == Color.Green }
    }

    @Test
    fun theOldPhotoStaysUntilTheNewOneIsRead() {
        show()
        bytes = picture(Color.Green)
        gate = CountDownLatch(1)
        val before = asked.get()
        rule.runOnUiThread { ContactPhotoManager.refreshCache() }
        rule.waitUntil("The photo is not read again", 5_000) { shadowOf(Looper.getMainLooper()).idle(); asked.get() > before }
        repeat(5) {
            rule.mainClock.advanceTimeByFrame()
            assertEquals("Something else shown while the new photo is read", Color.Red, face())
        }
        gate.countDown()
        rule.waitUntil("The old photo is still shown", 5_000) { face() == Color.Green }
    }
}
