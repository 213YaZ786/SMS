package com.yaz.sms

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.yaz.sms.data.sms.Conversation
import com.yaz.sms.feature.compose.onMenuItemClick
import com.yaz.sms.feature.conversations.MenuItemImpl
import com.yaz.sms.feature.conversations.OnScrollListener
import com.yaz.sms.feature.conversations.flagActionItems
import com.yaz.sms.feature.conversations.updateActionIconsVisiblity
import com.yaz.sms.feature.thread.ConversationInput
import com.yaz.sms.feature.thread.ConversationScrollListener
import com.yaz.sms.feature.thread.onBackPressed
import com.yaz.sms.ui.icon.AppIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * requests.md points 61 to 64 and 66, the ported decisions read on their own, as androidx's ActionMenuPresenter and
 * AOSP Messaging state them.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/appcompat/appcompat/src/main/java/androidx/appcompat/widget/ActionMenuPresenter.java#flagActionItems
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/ui/conversation/ConversationFragment.java#L231-L268
 */
class ListBehaviourTest {

    private fun item(title: String, required: Boolean = false) =
        MenuItemImpl(AppIcons.Close, title, requiresActionButton = required, onMenuItemClick = {})

    // Point 61: actions beyond the width go to More, never off the screen; a required one stays.
    @Test
    fun `actions that do not fit overflow and the required one stays`() {
        val items = listOf(item("a"), item("b"), item("c"), item("d"), item("keep", required = true))
        flagActionItems(items, widthLimit = 150, mMinCellSize = 50)
        assertEquals(listOf("a", "keep"), items.filter { it.isActionButton }.map { it.title })
        flagActionItems(items, widthLimit = 250, mMinCellSize = 50)
        assertTrue("all five fit", items.all { it.isActionButton })
    }

    private fun talk(address: String) = Conversation(1L, address, "hi", 0L, 0, false, false)

    // Point 61: Add contact for one stranger only.
    @Test
    fun `add contact is offered for one number not yet in the contacts`() {
        val stranger = talk("+33612345678")
        assertNotNull(updateActionIconsVisiblity(listOf(stranger), { false }, { false }).mAddContactMenuItem)
        assertNull(updateActionIconsVisiblity(listOf(stranger), { false }, { true }).mAddContactMenuItem)
        assertNull(updateActionIconsVisiblity(listOf(talk("BANK")), { false }, { false }).mAddContactMenuItem)
    }

    // Point 62: the keyboard goes as the list is scrolled, not when it moves on its own.
    @Test
    fun `the list scrolled by the finger hides the keyboard`() {
        var hidden = 0
        val listener = OnScrollListener { hidden++ }
        listener.onScrolled(0f, 10f)
        assertEquals("at rest nothing", 0, hidden)
        listener.onPostScroll(Offset(0f, -10f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(1, hidden)
    }

    // Point 63: only dragging into the past beyond the slop, once per drag.
    @Test
    fun `dragging the conversation into the past puts the keyboard away once`() {
        var hidden = 0
        val listener = ConversationScrollListener(20f) { hidden++ }
        listener.onScrollStateChanged(1)
        listener.onScrolled(0f, -10f)
        assertEquals("under the slop", 0, hidden)
        listener.onScrolled(0f, -30f)
        listener.onScrolled(0f, -30f)
        assertEquals("once per drag", 1, hidden)
        listener.onScrollStateChanged(0)
        listener.onScrolled(0f, -30f)
        assertEquals("released", 1, hidden)
    }

    // Point 64: Back closes what is open before it leaves the conversation.
    @Test
    fun `back closes the first input that is showing`() {
        val closed = mutableListOf<String>()
        assertTrue(onBackPressed(listOf(ConversationInput(false) { closed += "tiles" }, ConversationInput(true) { closed += "search" })))
        assertEquals(listOf("search"), closed)
        assertFalse(onBackPressed(listOf(ConversationInput(false) { closed += "tiles" })))
    }

    // Point 66: the recipient field's button swaps letters and the phone's pad.
    @Test
    fun `the recipient field turns from letters to numbers and back`() {
        val text = android.text.InputType.TYPE_CLASS_TEXT
        val phone = android.text.InputType.TYPE_CLASS_PHONE
        val numbers = onMenuItemClick(text)
        assertEquals(phone, numbers and android.text.InputType.TYPE_MASK_CLASS)
        assertEquals(text, onMenuItemClick(numbers) and android.text.InputType.TYPE_MASK_CLASS)
    }
}
