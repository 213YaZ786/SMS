package com.yaz.sms.feature.thread

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A tap on a group's member, as AOSP Messaging's ContactUtil.showOrAddContact: a stranger is asked to be added,
 * then handed to the contacts app; a contact's card opens. The contacts are a ContentProvider of the test's own.
 * https://developer.android.com/develop/ui/compose/testing
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class GroupMemberTapTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    class Contacts : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor =
            MatrixCursor(projection ?: arrayOf("_id")).apply { if (uri.lastPathSegment == KNOWN) addRow(arrayOf<Any>(7L, "key")) }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
    }

    private fun show(phone: String) {
        Robolectric.setupContentProvider(Contacts::class.java, ContactsContract.AUTHORITY)
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS)
        compose.setContent { MaterialTheme { MemberLine(GroupMember(phone, "Someone"), "", null) } }
        compose.onNodeWithText("Someone").performClick()
    }

    @Test
    fun `a stranger is asked to be added, then handed to the contacts app`() {
        show(STRANGER)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Add to Contacts?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Add Contact").performClick()
        compose.waitForIdle()
        val started = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_INSERT_OR_EDIT, started.action)
        assertEquals(STRANGER, started.getStringExtra(ContactsContract.Intents.Insert.PHONE))
    }

    @Test
    fun `a contact's card opens`() {
        show(KNOWN)
        var started: Intent? = null
        compose.waitUntil(5_000) { started = started ?: shadowOf(compose.activity.application).nextStartedActivity; started != null }
        assertEquals("android.provider.action.QUICK_CONTACT", started?.action)
    }

    private companion object {
        const val STRANGER = "0612345678"
        const val KNOWN = "0699999999"
    }
}
