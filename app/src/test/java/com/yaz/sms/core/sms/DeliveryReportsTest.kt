package com.yaz.sms.core.sms

// Point 68: the "Delivery reports" tile, read where the SMS leaves: what Robolectric's ShadowSmsManager was handed.
// https://robolectric.org/javadoc/latest/org/robolectric/shadows/ShadowSmsManager.html
// The stores and Koin as SettingsBothWaysTest starts them.
// https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/settings/SettingsBothWaysTest.kt
import android.app.Application
import android.content.Context
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.di.appModule
import java.io.File
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class DeliveryReportsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(MutablePendingIntentsTest.Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        File(context.filesDir, "settings.json").delete()
        startKoin {
            androidContext(context)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() = stopKoin()

    // The delivery intent of the last part handed to the network.
    private fun deliveryIntentOfASend(): Any? {
        // Subscription 1, as MutablePendingIntentsTest names it (none on the JVM).
        assertNotNull(SmsSender.send(context, "+33612345678", "Hello", subId = 1, inThread = 2L))
        val sms = shadowOf(context.getSystemService(SmsManager::class.java).createForSubscriptionId(1))
        return sms.lastSentMultipartTextMessageParams.deliveryIntents?.last()
    }

    @Test
    fun askedByDefault() {
        assertNotNull(deliveryIntentOfASend())
    }

    @Test
    fun notAskedOnceTurnedOff() {
        GlobalContext.get().get<SettingsStore>().update { it.copy(deliveryReports = false) }
        assertNull(deliveryIntentOfASend())
    }
}
