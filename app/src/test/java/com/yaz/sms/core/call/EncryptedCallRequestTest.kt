package com.yaz.sms.core.call

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.di.appModule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * requests.md point 72: what Dialer's ENCRYPTED_CALL intent is read as (the typed getters, one number or nothing), and
 * the activity with the microphone granted and no proven chat link: said in a toast, then finished.
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/sms/ShowMessage.kt#of
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class EncryptedCallRequestTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun stop() {
        runCatching { stopKoin() }
    }

    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/sms/ShowMessage.kt#of
    private fun asked(data: String) = Intent(EncryptedCallRequest.ACTION, Uri.parse(data))

    @Test
    fun `a number and whether video`() {
        assertEquals(EncryptedCallRequest("+33612345678", false), EncryptedCallRequest.of(asked("smsto:+33612345678")))
        assertEquals(EncryptedCallRequest("0612345678", true), EncryptedCallRequest.of(asked("smsto:06%2012%2034%2056%2078").putExtra("video", true)))
    }

    @Test
    fun `nothing else is a request`() {
        assertNull(EncryptedCallRequest.of(null))
        assertNull(EncryptedCallRequest.of(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:+33612345678"))))
        assertNull(EncryptedCallRequest.of(Intent(EncryptedCallRequest.ACTION)))
        assertNull(EncryptedCallRequest.of(asked("tel:+33612345678")))
        assertNull(EncryptedCallRequest.of(asked("smsto:+33612345678,+4915112345678")))
        assertNull(EncryptedCallRequest.of(asked("smsto:")))
    }

    @Test
    fun `a number without the chat is said, and the activity finishes`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        startKoin {
            androidContext(context)
            modules(appModule)
        }
        ActivityScenario.launch<EncryptedCallActivity>(asked("smsto:+33612345678").setClass(context, EncryptedCallActivity::class.java)).use { scenario ->
            assertEquals("No encrypted chat with this number", ShadowToast.getTextOfLatestToast())
            assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, scenario.state)
        }
    }
}
