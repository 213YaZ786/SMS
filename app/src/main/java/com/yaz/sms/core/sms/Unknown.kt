package com.yaz.sms.core.sms

/**
 * "Filter unknown senders": ClearSMS's chain (Apache-2.0). A message with a code is OTP, a contact is PERSONAL, the
 * rest UNKNOWN. A sender the user sent something to counts as PERSONAL.
 * https://raw.githubusercontent.com/itsluminous/ClearSMS/main/app/src/main/kotlin/app/clearsms/domain/categorizer/MessageCategorizer.kt#rawCategorize
 */
enum class Category { OTP, PERSONAL, UNKNOWN }

fun interface ContactLookup {
    fun isContact(sender: String): Boolean
}

// https://raw.githubusercontent.com/itsluminous/ClearSMS/main/app/src/main/kotlin/app/clearsms/domain/categorizer/MessageCategorizer.kt#rawCategorize
fun rawCategorize(sender: String, evalBody: String, contactLookup: ContactLookup, sentToSender: Boolean = false): Category {
    if (Codes.isCode(evalBody)) return Category.OTP
    if (contactLookup.isContact(sender) || sentToSender) return Category.PERSONAL
    return Category.UNKNOWN
}
