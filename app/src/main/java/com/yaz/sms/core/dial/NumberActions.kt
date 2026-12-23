package com.yaz.sms.core.dial

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import android.provider.ContactsContract
import android.widget.Toast

/**
 * What can be done with a number, by the app the user chose for it: the
 * phone app calls, the messaging app writes, the contacts app keeps people.
 * Blocking writes Android's own list, which the default phone and
 * messaging apps may do and every app respects.
 */
object NumberActions {

    /** The phone app with [number] ready: the user presses Call there. */
    fun dial(context: Context, number: String) = open(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    /** Dialer's page of the calls with [number]: it only shows them, and only our Dialer is asked. */
    fun showCalls(context: Context, number: String) {
        Sisters.explicit(context, callsIntent(number))?.let { open(context, it) }
    }

    /** Whether our Dialer is there to show the calls with a number. */
    fun canShowCalls(context: Context): Boolean = Sisters.explicit(context, callsIntent("0")) != null

    private fun callsIntent(number: String) = Intent(ACTION_SHOW_NUMBER, Uri.fromParts("tel", number, null))

    /** The action Dialer answers with a number's page, whichever app asks. */
    const val ACTION_SHOW_NUMBER = "com.dialer.app.action.SHOW_NUMBER"

    fun message(context: Context, number: String) = open(context, messageIntent(number))

    /** Android's contacts app, asking whether to make a new contact or add to one. */
    fun addContact(context: Context, number: String) = open(context, addIntent(number))

    fun openContact(context: Context, contactId: Long) = open(context, openIntent(contactId))

    // The intents of the actions above, moved here from ../../ui/component/PersonActions.kt so a menu or a tile asks
    // first whether an app answers them (isIntentRegistered) and hides its row when none does, as PersonActions hides
    // its tiles and AOSP Contacts' QuickContactActivity its entries (Apache-2.0, The Android Open Source Project).
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/util/PhoneCapabilityTester.java#isIntentRegistered
    fun dialIntent(number: String) = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))

    fun messageIntent(number: String) = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))

    fun openIntent(id: Long) =
        Intent(Intent.ACTION_VIEW, Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id.toString()))

    fun addIntent(number: String) =
        Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            .putExtra(ContactsContract.Intents.Insert.PHONE, number)

    /** AOSP Contacts' PhoneCapabilityTester.isIntentRegistered, with its MATCH_DEFAULT_ONLY. */
    fun isIntentRegistered(context: Context, intent: Intent): Boolean =
        runCatching { context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty() }
            .getOrDefault(false)

    /** A favourite or not, saved on the contact itself, so every app agrees. */
    fun star(context: Context, contactId: Long, on: Boolean): Boolean = runCatching {
        context.contentResolver.update(
            Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId.toString()),
            ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (on) 1 else 0) },
            null, null
        ) > 0
    }.getOrDefault(false)

    fun copy(context: Context, number: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Phone number", number))
    }

    fun canBlock(context: Context): Boolean = runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(context) }.getOrDefault(false)

    fun isBlocked(context: Context, number: String): Boolean =
        runCatching { BlockedNumberContract.isBlocked(context, number) }.getOrDefault(false)

    fun block(context: Context, number: String): Boolean = runCatching {
        context.contentResolver.insert(
            BlockedNumbers.CONTENT_URI,
            ContentValues().apply { put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }
        ) != null
    }.getOrDefault(false)

    fun unblock(context: Context, number: String): Boolean =
        runCatching { BlockedNumberContract.unblock(context, number) > 0 }.getOrDefault(false)

    private fun open(context: Context, intent: Intent) {
        startActivityWithErrorToast(context, intent)
    }

    /** The model's activity_not_available, the kit's words written here as its other texts. */
    const val activity_not_available = "No app for that on this device"

    /**
     * Attempts to start an activity and displays a toast with the default error message, or a provided one, if the
     * activity is not found, instead of throwing an exception: DialerUtils' two startActivityWithErrorToast in one, the
     * message optional. The activity starts in a task of its own (FLAG_ACTIVITY_NEW_TASK), as the kit's open always did:
     * the context may be the application's.
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/util/DialerUtils.java#startActivityWithErrorToast
     * not ported: the ACTION_CALL branch with TouchPointManager, shouldWarnForOutgoingWps and placeCallOrMakeToast (platform: the kit never places a call through open, Telecom's placeCall stays the app's own)
     */
    fun startActivityWithErrorToast(context: Context, intent: Intent, msg: String = activity_not_available) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }
}
