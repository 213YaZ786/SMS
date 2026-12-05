package com.yaz.sms.feature.thread

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.QuietButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.yaz.sms.core.dial.NumberActions
import com.yaz.sms.ui.component.HoldAction
import com.yaz.sms.ui.component.HoldMenu
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yaz.sms.ui.component.ContactAvatar
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons

/** One person of a group: their number, the name shown for them and their photo. */
data class GroupMember(val phone: String, val name: String, val photo: String? = null)

/**
 * What a group's page needs and can do. [chat] says the group goes over the encrypted chat: the picture,
 * taking someone out and leaving exist only there (an SMS or MMS group has no server to carry them).
 */
class GroupTools(
    val members: List<GroupMember>,
    val chat: Boolean,
    val left: Boolean,
    /** The engine's file of the group's picture, shown only through the isolated decoder. */
    val picture: String?,
    val mentionsOn: Boolean,
    val onMentions: (Boolean) -> Unit,
    /** The clean JPEG of a new picture, or null to take the picture away. */
    val onPicture: (ByteArray?) -> Unit,
    val onRemove: (GroupMember) -> Unit,
    val onLeave: () -> Unit
)

/**
 * What the group page has open: its questions and the picture being chosen. The ways are Delta Chat
 * Android's (GPL-3.0, https://github.com/deltachat/deltachat-android): the group picture chosen from the
 * gallery or taken away (GroupCreateActivity, AvatarSelector ADD_GALLERY / REMOVE_PHOTO), a member taken
 * out after "Remove %1$s from group?" (ProfileFragment), leaving after "Are you sure you want to leave?"
 * (ConversationActivity.handleLeaveGroup).
 */
@Stable
class GroupUi {
    var removing by mutableStateOf<GroupMember?>(null)
    var leaving by mutableStateOf(false)
    var clearing by mutableStateOf(false)
    var chatOnly by mutableStateOf(false)
    var cropping by mutableStateOf<Uri?>(null)
    /** Opens the gallery; set where the launcher lives. */
    var pick: (() -> Unit)? = null

    /** Runs [action] when the group can do it; else says why not. */
    fun needsChat(tools: GroupTools, action: () -> Unit) {
        if (tools.chat && !tools.left) action() else chatOnly = true
    }
}

/** The questions and the cropper of [ui], drawn over the page. */
@Composable
fun GroupDialogs(tools: GroupTools, ui: GroupUi) {
    val haptics = rememberHaptics()
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) ui.cropping = uri }
    ui.pick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    ui.cropping?.let { photo ->
        GroupPictureCrop(photo, onDone = { jpeg ->
            ui.cropping = null
            tools.onPicture(jpeg)
        }, onDismiss = { ui.cropping = null })
    }
    // Each question as Frontr's DeleteFolderDialog: a title that asks, at most one short line, the action and Cancel, its
    // window dropping touches while another app's window covers it (refuseObscuredTaps), the action's words plain.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#DeleteFolderDialog
    ui.removing?.let { who ->
        ZoneAlertDialog(
            onDismissRequest = { ui.removing = null },
            refuseObscuredTaps = true,
            title = { Text("Remove ${who.name}?") },
            text = { Text("They keep what they received") },
            confirmButton = {
                BoldButton(filled = true, onClick = {
                    ui.removing = null
                    haptics.firm()
                    tools.onRemove(who)
                }) { Text("Remove") }
            },
            dismissButton = { QuietButton(onClick = { ui.removing = null }) { Text("Cancel") } }
        )
    }
    if (ui.leaving) ZoneAlertDialog(
        onDismissRequest = { ui.leaving = false },
        refuseObscuredTaps = true,
        title = { Text("Leave this group?") },
        text = { Text("Its messages stay here") },
        confirmButton = {
            BoldButton(filled = true, onClick = {
                ui.leaving = false
                haptics.firm()
                tools.onLeave()
            }) { Text("Leave") }
        },
        dismissButton = { QuietButton(onClick = { ui.leaving = false }) { Text("Cancel") } }
    )
    if (ui.clearing) ZoneAlertDialog(
        onDismissRequest = { ui.clearing = false },
        refuseObscuredTaps = true,
        title = { Text("Remove the group picture?") },
        text = { Text("For every member") },
        confirmButton = {
            BoldButton(filled = true, onClick = {
                ui.clearing = false
                haptics.firm()
                tools.onPicture(null)
            }) { Text("Remove") }
        },
        dismissButton = { QuietButton(onClick = { ui.clearing = false }) { Text("Cancel") } }
    )
    // What only an encrypted group can do, asked of another: a short event in a Toast, as Frontr's Settings says a refusal
    // (Toast.makeText(context, ..., Toast.LENGTH_SHORT)), never a pane that only explains with OK.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#RefreshDialog
    // not ported: RefreshDialog (its slider and Done: no pane is left here)
    // not ported: DeleteFolderDialog (its frame is the three questions above; a folder's count is its own)
    if (ui.chatOnly) {
        val context = LocalContext.current
        androidx.compose.runtime.LaunchedEffect(Unit) {
            android.widget.Toast.makeText(
                context,
                if (tools.left) "You left this group" else "Only in an encrypted group",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            ui.chatOnly = false
        }
    }
}

/**
 * The group's picture in its circle: the engine's file through the isolated decoder (a member's picture
 * is anyone's file), the letters of its name until there is one.
 */
@Composable
fun GroupFace(path: String?, name: String, size: Dp) {
    val picture = path?.let { rememberPicture(Uri.fromFile(java.io.File(it)), with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }) }?.value
    if (picture == null) ContactAvatar(name, null, size)
    else Image(
        picture,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).clip(CircleShape)
    )
}

/**
 * A member of the group, with a swipe left that asks to take them out (when [onRemove] is given). Swiping to dismiss
 * is Material 3's SwipeToDismissBox; the row springs back, the question decides. Held, the line opens the suite's long
 * press menu instead of asking at once (point 30): the line lifted over the blurred page, Copy number, then Remove alone
 * in red, as Frontr's FolderZone opens HoldMenu: a flag, the line's bounds, the line drawn again as `held`, the original
 * hidden while the menu is open.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FolderZone
 * not ported: editable (a member's line has its menu only when [onRemove] is given), Rename (a member's name is theirs)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MemberLine(member: GroupMember, number: String, onRemove: (() -> Unit)?) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var menuOpen by remember { mutableStateOf(false) }
    if (menuOpen && onRemove != null) {
        val widthDp = with(LocalDensity.current) { bounds.width.toDp() }
        HoldMenu(
            bounds = bounds,
            actions = listOfNotNull(
                if (number.isNotBlank()) HoldAction(AppIcons.Copy, "Copy number") { NumberActions.copy(context, number) } else null,
                HoldAction(AppIcons.PersonRemove, "Remove", danger = true, run = onRemove)
            ),
            onDismiss = { menuOpen = false }
        ) {
            Box(Modifier.width(widthDp)) { MemberBody(member, number, null, {}) }
        }
    }
    // The line's bounds and its hiding while lifted on the whole of it, the swipe's red ground included (FolderZone's
    // Box around FolderBody): hidden, nothing of it shows under the menu.
    val zone = Modifier
        .onGloballyPositioned { bounds = it.boundsInWindow() }
        .graphicsLayer { alpha = if (menuOpen) 0f else 1f }
    val body = @Composable {
        MemberBody(member, number, if (onRemove != null) ({ haptics.firm(); menuOpen = true }) else null, onRemove?.let { remove -> { haptics.tick(); remove() } })
    }
    if (onRemove == null) {
        Box(zone) { body() }
        return
    }
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart) {
            haptics.firm()
            onRemove()
        }
        false
    })
    SwipeToDismissBox(
        state = state,
        modifier = zone,
        enableDismissFromStartToEnd = false,
        // The red ground only while the line is swiped, as the official TodoListItem draws it by dismissDirection: at
        // rest nothing lies under the line, so its glass never shows red through.
        // https://github.com/android/snippets/blob/main/compose/snippets/src/main/java/com/example/compose/snippets/components/SwipeToDismissBox.kt#TodoListItem
        // not ported: StartToEnd (no swipe right here), ListItem (MemberBody is the line)
        backgroundContent = {
            when (state.dismissDirection) {
                SwipeToDismissBoxValue.EndToStart -> Box(
                    Modifier.fillMaxSize().clip(ShapeDefaults.ExtraLarge).background(MaterialTheme.colorScheme.errorContainer).padding(end = 20.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(AppIcons.PersonRemove, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                }
                else -> {}
            }
        },
        content = { body() }
    )
}

/**
 * A member's line, drawn in the list and again, lifted, in its menu, as Frontr's FolderBody beside FolderZone: the
 * zone with its long press ([onHold], none in the lifted copy), the face, the name and the number, the remove button
 * when [onRemove] is given.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FolderBody
 * not ported: count, turn and the folder's rows (a member has none), onToggle, onRename, onDelete, onFile
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemberBody(member: GroupMember, number: String, onHold: (() -> Unit)?, onRemove: (() -> Unit)?) {
    ZoneSurface(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
                .then(if (onHold != null) Modifier.combinedClickable(onClick = {}, onLongClick = onHold, onLongClickLabel = "More options") else Modifier)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            ContactAvatar(member.name, member.photo, 40.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                // The name never cut before its second line (Suite U1, requests.md point 37), a word wider than the line
                // hyphenated; a name that is the number and the number shown left to right (shownName, shownNumber, LineageOS
                // Dialer's ContactGridManager), Copy number keeps the bare one.
                // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/Hyphens.kt#Hyphens
                // not ported: None, Unspecified, valueOf, toString (Hyphens' other values and its serialisation: a name takes Auto alone)
                // https://github.com/LineageOS/android_packages_apps_Dialer/blob/lineage-22.2/java/com/android/incallui/contactgrid/ContactGridManager.java#updateDeviceNumberRow
                Text(
                    com.yaz.sms.feature.compose.shownName(member.name),
                    style = MaterialTheme.typography.titleSmall.copy(hyphens = androidx.compose.ui.text.style.Hyphens.Auto),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (number.isNotBlank() && number != member.name) {
                    Text(com.yaz.sms.feature.compose.shownNumber(number), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // Material's minimum interactive size (48 dp) inside the clickable, round as IconButton clips it, the icon at its
            // 24 dp (RoundIcon's way, ConversationTools.kt).
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
            if (onRemove != null) Box(
                Modifier.clip(CircleShape).combinedClickable(onClickLabel = "Remove ${member.name}", onClick = onRemove).minimumInteractiveComponentSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.PersonRemove, contentDescription = "Remove ${member.name}", tint = MaterialTheme.colorScheme.error, modifier = DefaultIconSizeModifier)
            }
        }
    }
}

/** The arrangement of the members' lines. */
val MemberSpacing = Arrangement.spacedBy(8.dp)
