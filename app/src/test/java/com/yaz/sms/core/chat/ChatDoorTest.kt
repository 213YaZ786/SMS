package com.yaz.sms.core.chat

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder
import java.io.File

/**
 * requests.md point 71: the door Dialer asks who has the chat. call() reached with and without the signature permission
 * (ShadowBinder gives a caller other than the process itself), the lock from ShadowKeyguardManager, the links in
 * chat-links.json as RichChat writes them, the chat engine never started.
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/dial/PeopleDoor.kt#call
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class ChatDoorTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val door = Robolectric.setupContentProvider(ChatDoor::class.java, context.packageName + ".chat")
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    @Before
    fun links() {
        val links = listOf(
            ChatLink("+33612345678", "friend@relay.example", chatId = 12, proven = true),
            ChatLink("+212661234567", "asked@relay.example", chatId = 13, proven = false),
            ChatLink("+7916123456", "joining@relay.example", chatId = 0, proven = true),
            ChatLink("noor@relay.example", "noor@relay.example", chatId = 14, proven = true)
        ).associateBy { ChatDoor.key(it.phone) }
        File(context.filesDir, "chat-links.json").writeText(Json.encodeToString(links))
    }

    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/dial/PeopleDoor.kt#call
    private fun asked(vararg numbers: String) = Bundle().apply { putStringArrayList("numbers", arrayListOf(*numbers)) }

    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/core/dial/PeopleDoor.kt#call
    private fun asACaller(granted: Boolean) {
        ShadowBinder.setCallingPid(android.os.Process.myPid() + 1)
        ShadowBinder.setCallingUid(android.os.Process.myUid() + 1)
        if (granted) shadowOf(context as Application).grantPermissions(context.packageName + ".permission.CHAT")
    }

    @Test
    fun `a caller without the permission is refused`() {
        asACaller(granted = false)
        try {
            door.call("links", null, asked("+33612345678"))
            fail("the door answered a caller without the permission")
        } catch (e: SecurityException) {
            // Refused, as PeopleDoor refuses.
        }
    }

    @Test
    fun `a caller with the permission is told which numbers have a proven link`() {
        asACaller(granted = true)
        shadowOf(keyguard).setIsDeviceLocked(true)
        assertNull(door.call("links", null, asked("+33612345678")))
        shadowOf(keyguard).setIsDeviceLocked(false)
        // Proven and joined; asked but not proven; proven with no chat yet; no number at all; someone unknown.
        val answer = door.call("links", null, asked("06 12 34 56 78", "+212661234567", "+7916123456", "Noor@relay.example", "+81901234567"))!!
        assertArrayEquals(booleanArrayOf(true, false, false, true, false), answer.getBooleanArray("chat"))
        assertNull(door.call("other", null, asked()))
    }

    @Test
    fun `at most four hundred numbers are answered`() {
        asACaller(granted = true)
        shadowOf(keyguard).setIsDeviceLocked(false)
        val many = door.call("links", null, asked(*Array(1000) { "+33612345678" }))!!
        org.junit.Assert.assertEquals(400, many.getBooleanArray("chat")!!.size)
    }
}
