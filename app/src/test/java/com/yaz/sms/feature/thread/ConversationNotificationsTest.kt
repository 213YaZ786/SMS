package com.yaz.sms.feature.thread

import android.app.Activity
import android.app.Application
import org.robolectric.Robolectric
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.core.sms.MessageNotifier
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A conversation's Notifications row makes its channel, once, and opens Android's page of the app's notifications.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/ui/conversationsettings/PeopleAndOptionsFragment.java#onOptionsItemViewClicked
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class ConversationNotificationsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `the channel is made and the settings open`() {
        onOptionsItemViewClicked(Robolectric.buildActivity(Activity::class.java).setup().get(), 12, listOf("Marie", "Paul"))
        val channel = MessageNotifier.getNotificationChannel(context, "12")!!
        assertEquals("Marie, Paul", channel.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(MessageNotifier.CONVERSATION_GROUP_NAME, channel.group)
        val started = shadowOf(context as Application).nextStartedActivity
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, started.action)
        assertEquals(context.packageName, started.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }
}
