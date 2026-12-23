package com.yaz.sms

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.OpenRequests
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * requests.md point 77: the static shortcut "New message" of the launcher activity, in this build's package (the debug
 * build's .debug), as Android's ShortcutParser reads it from the activity's meta-data: its intent resolves to
 * MainActivity, and names nobody, so MainActivity opens New message.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/shortcuts/res/xml/shortcuts.xml
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class ShortcutTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val android = "http://schemas.android.com/apk/res/android"

    @Test
    fun `the launcher activity's shortcut writes to nobody yet, in this package`() {
        val launcher = context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java), PackageManager.GET_META_DATA
        )
        val parser = launcher.loadXmlMetaData(context.packageManager, "android.app.shortcuts")
        assertNotNull("no android.app.shortcuts meta-data", parser)
        var shortcuts = 0
        var intent: Intent? = null
        while (parser!!.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "shortcut" -> {
                    shortcuts++
                    assertEquals("new_message", parser.getAttributeValue(android, "shortcutId"))
                }
                "intent" -> intent = Intent(parser.getAttributeValue(android, "action"), Uri.parse(parser.getAttributeValue(android, "data")))
                    .setClassName(parser.getAttributeValue(android, "targetPackage"), parser.getAttributeValue(android, "targetClass"))
            }
        }
        assertEquals(1, shortcuts)
        val asked = intent!!
        assertEquals(context.packageName, asked.component!!.packageName)
        assertNotNull(context.packageManager.resolveActivity(asked, 0))
        assertEquals(Intent.ACTION_SENDTO, asked.action)
        assertTrue(OpenRequests.addressesOf(asked.data?.schemeSpecificPart).isEmpty())
    }
}
