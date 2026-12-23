package com.yaz.sms.feature.thread

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.yaz.sms.ui.component.DropdownMenuGroup
import com.yaz.sms.ui.component.DropdownMenuItem
import com.yaz.sms.ui.component.GlassMenu
import com.yaz.sms.ui.component.TopActionSize
import com.yaz.sms.ui.icon.AppIcons
import com.yaz.sms.ui.theme.rememberCustomColor

/** The green of a phone call. */
val CallGreen = Color(0xFF1E9E4A)

/** The ways to call this person: by phone, and over the encrypted chat by voice or video. */
class CallChoices(val phone: (() -> Unit)?, val encrypted: (() -> Unit)?, val video: (() -> Unit)?)

/**
 * The conversation's own archive, unarchive and delete (point 67): the action_archive, action_unarchive and action_delete
 * items of AOSP Messaging's ConversationFragment.onOptionsItemSelected, offered by the More menu.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-24.0/src/com/android/messaging/ui/conversation/ConversationFragment.java#onOptionsItemSelected
 * not ported: action_people_and_options (in PersonPage.kt#PersonPage)
 * not ported: action_call, action_add_contact (in CallButtons.kt#CallButtons)
 * not ported: action_settings (platform: the item does nothing)
 * not ported: isReadyForDeleteAction (platform: the Trash writes no message)
 */
class ConversationActions(
    val archived: Boolean,
    val archiveConversation: () -> Unit,
    val unarchiveConversation: () -> Unit,
    val deleteConversation: () -> Unit
)

/**
 * The conversation's menu at the top right, in the order of Signal's
 * ConversationOptionsMenu.kt (https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/conversation/ConversationOptionsMenu.kt):
 * the calls and Add contact, then Search, Silence and Vanishing messages.
 */
@Composable
fun CallButtons(
    choices: CallChoices,
    onAddContact: (() -> Unit)? = null,
    onSearch: () -> Unit,
    silenced: Boolean = false,
    onSilence: (() -> Unit)? = null,
    vanish: Int? = null,
    onVanish: () -> Unit = {},
    conversation: ConversationActions? = null
) {
    // The ways to reach the person first, the conversation's tools after; only Call's icon keeps its green.
    val actions = buildList {
        choices.phone?.let { add(Reach(AppIcons.Call, "Call", it, green = true, person = true)) }
        choices.encrypted?.let { add(Reach(AppIcons.CallLocked, "Encrypted call", it, person = true)) }
        choices.video?.let { add(Reach(AppIcons.Videocam, "Video call", it, person = true)) }
        onAddContact?.let { add(Reach(AppIcons.PersonAdd, "Add contact", it, person = true)) }
        add(Reach(AppIcons.Search, "Search", onSearch))
        onSilence?.let { add(Reach(if (silenced) AppIcons.NotificationsOn else AppIcons.NotificationsOff, if (silenced) "Silenced" else "Silence", it)) }
        if (vanish != null) add(Reach(AppIcons.Timer, if (vanish > 0) "Vanish after ${vanishLabel(vanish)}" else "Vanishing messages", onVanish))
        conversation?.let {
            add(if (it.archived) Reach(AppIcons.Unarchive, "Unarchive", it.unarchiveConversation) else Reach(AppIcons.Archive, "Archive", it.archiveConversation))
            add(Reach(AppIcons.Delete, "Delete", it.deleteConversation, danger = true))
        }
    }
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val call = rememberCustomColor(CallGreen)
    Box {
        com.yaz.sms.ui.component.FloatingAction(if (open) AppIcons.Close else AppIcons.GridView, if (open) "Close" else "More", { open = !open })
        // The panes kit's GlassMenu, as the list's filter menu and Frontr's menus: Material 3 Expressive's grouped menu in a
        // window of its own over its scrim, 8 dp under the button. Its rows as Frontr's HoldPalette lays a held item's
        // actions: GlassMenu.kt's DropdownMenuGroup and DropdownMenuItem, the groups by their index and count, each row its
        // icon then its words, in the caller's order (the dangerous one, Delete, last in red).
        // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/HoldMenu.kt#HoldPalette
        // not ported: HoldPalette (its groups and rows are written here inside GlassMenu, which scrolls a tall menu itself)
        GlassMenu(expanded = open, onDismissRequest = { open = false }, contentOffset = MoreMenuOffset) {
            val groups = listOf(actions.filter { it.person }, actions.filterNot { it.person }).filter { it.isNotEmpty() }
            groups.forEachIndexed { index, group ->
                DropdownMenuGroup(index = index, count = groups.size) {
                    group.forEach { action ->
                        DropdownMenuItem(
                            text = action.label,
                            color = if (action.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                open = false
                                action.onTap()
                            },
                            leadingIcon = {
                                Icon(
                                    action.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (action.green) call.color else if (action.danger) MaterialTheme.colorScheme.error else LocalContentColor.current
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

private class Reach(val icon: ImageVector, val label: String, val onTap: () -> Unit, val green: Boolean = false, val person: Boolean = false, val danger: Boolean = false)

/**
 * Where the More menu opens (GlassMenu's `contentOffset`), Frontr's CapsuleMenuOffset rule with the button as its own row:
 * GlassMenu anchors on the round button, which is the whole pane it opens from, so (row - anchor) / 2 is nothing and the
 * menu sits the 8 dp gap under the button.
 * https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/ui/component/FeedBanner.kt#CapsuleMenuOffset
 */
private val MoreMenuOffset: DpOffset = run {
    val row = TopActionSize
    val pill = TopActionSize
    DpOffset(0.dp, (row - pill) / 2 + 8.dp)
}
