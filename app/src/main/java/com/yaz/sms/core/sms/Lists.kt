package com.yaz.sms.core.sms

import com.yaz.sms.data.settings.Trashed
import com.yaz.sms.data.sms.Conversation

/** Which conversations the list shows. */
enum class Filter { ALL, UNREAD, SPAM, UNKNOWN, ARCHIVED, TRASH }

/** How the list of conversations is put together, apart from the screen. */
object Lists {

    /**
     * DeleteConversationAction deletes messages up to a cutoffTimestamp "to prevent us deleting new
     * messages": a conversation with a message past it is back in use, its entry in the trash is stale.
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/datamodel/action/DeleteConversationAction.java#L82-L120
     */
    fun cameBack(conversationId: Conversation, trashed: Map<Long, Trashed>): Boolean {
        val cutoffTimestamp = trashed[conversationId.threadId]?.cutoff ?: return false
        return conversationId.date > cutoffTimestamp
    }

    /** Archived: put away after its last message. A newer message brings it back. */
    fun isArchived(c: Conversation, archived: Map<Long, Long>): Boolean = archived[c.threadId]?.let { c.date <= it } == true

    /**
     * In the Trash: only the messages up to the date of the newest one when it was trashed are
     * trashed, as AOSP Messaging's DeleteConversationAction deletes up to a cutoffTimestamp
     * and leaves newer messages (https://android.googlesource.com/platform/packages/apps/Messaging/+/refs/heads/main/src/com/android/messaging/datamodel/action/DeleteConversationAction.java).
     * A newer message shows the conversation in the inbox again, as Google Messages does.
     */
    fun isTrashed(c: Conversation, trashed: Map<Long, Trashed>): Boolean = trashed[c.threadId]?.let { c.date <= it.cutoff } == true

    /**
     * The conversations of [filter], pinned ones first, then newest first. The threads in [spam]
     * leave the main list and the unread ones for Spam, as Google Messages keeps its Spam & blocked
     * apart from the inbox (https://support.google.com/messages/answer/9061432). The threads in [unknown]
     * (Unknown senders) leave them the same way; one that is also spam stays in Spam.
     */
    fun shown(
        all: List<Conversation>, filter: Filter, pinned: List<Long>, archived: Map<Long, Long>,
        trashed: Map<Long, Trashed> = emptyMap(),
        spam: Set<Long> = emptySet(),
        unknown: Set<Long> = emptySet()
    ): List<Conversation> {
        val kept = all.filter { c ->
            val gone = isTrashed(c, trashed)
            val strange = c.threadId in unknown && c.threadId !in spam
            val away = c.threadId in spam || strange
            when (filter) {
                Filter.ALL -> !isArchived(c, archived) && !gone && !away
                Filter.UNREAD -> c.unread > 0 && !isArchived(c, archived) && !gone && !away
                Filter.SPAM -> c.threadId in spam && !isArchived(c, archived) && !gone
                Filter.UNKNOWN -> strange && !isArchived(c, archived) && !gone
                Filter.ARCHIVED -> isArchived(c, archived) && !gone
                Filter.TRASH -> gone
            }
        }
        return kept.sortedWith(compareByDescending<Conversation> { it.threadId in pinned }.thenByDescending { it.date })
    }

    /**
     * The cards of To answer: conversations with a message not read yet,
     * newest first, each card once: one already shown (its [key] in
     * [seen]) stays away until a newer message makes a new card.
     */
    fun toAnswer(all: List<Conversation>, archived: Map<Long, Long>, seen: Set<String>, limit: Int = 8): List<Conversation> =
        all.filter { it.unread > 0 && !it.fromMe && !isArchived(it, archived) && !isService(it) && key(it) !in seen }
            .sortedByDescending { it.date }
            .take(limit)

    /** A card's key: the conversation and its newest message, so a new message is a new card. */
    fun key(c: Conversation): String = "${c.threadId}:${c.date}"

    /**
     * A service rather than a person: a sender written in letters (a bank,
     * a delivery company) or a short number of 3 to 6 digits.
     */
    fun isService(c: Conversation): Boolean = !c.group && isServiceAddress(c.address)

    /**
     * The same test on an address alone, for a message that has just arrived (the rule of
     * isService above; sender ids of letters and short codes as AOSP Messaging's
     * PhoneUtils / Android's PhoneNumberUtils.isAlphaNumeric treat them,
     * https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/telephony/java/android/telephony/PhoneNumberUtils.java).
     */
    fun isServiceAddress(raw: String): Boolean {
        val address = raw.trim()
        // A person met without a number, by their chat address: a person, not a service.
        if ('@' in address) return false
        if (address.any(Char::isLetter)) return true
        val digits = address.count(Char::isDigit)
        return digits in 3..6
    }

    /** The newest code received in the last [minutes] minutes, with its conversation. */
    fun latestCode(all: List<Conversation>, now: Long, minutes: Int = 10): Pair<Conversation, String>? =
        all.asSequence()
            .filter { !it.fromMe && it.date >= now - minutes * 60_000L }
            .sortedByDescending { it.date }
            .firstNotNullOfOrNull { c -> Codes.find(c.snippet)?.let { c to it } }
}

/** What a swipe on a conversation does, chosen for each side in Settings. */
enum class SwipeAction(val label: String) {
    ARCHIVE("Archive"), DELETE("Move to trash"), READ("Mark as read"), PIN("Pin"), REPLY("Reply"), NONE("Nothing");

    companion object {
        fun of(name: String, fallback: SwipeAction): SwipeAction = entries.firstOrNull { it.name == name } ?: fallback
    }
}
