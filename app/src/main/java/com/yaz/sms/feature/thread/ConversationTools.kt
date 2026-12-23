package com.yaz.sms.feature.thread

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.yaz.sms.ui.component.BoldButton
import com.yaz.sms.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.yaz.sms.core.chat.EncryptionInfo
import com.yaz.sms.core.chat.RichChat
import com.yaz.sms.core.security.ScreenGuard
import com.yaz.sms.core.security.isSensitiveData
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.yaz.sms.ui.component.FloatingPane
import com.yaz.sms.ui.component.softBottomEdge
import com.yaz.sms.ui.component.softTopEdge
import com.yaz.sms.ui.component.ZoneAlertDialog
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin
import org.koin.compose.koinInject

/**
 * How the chat with [phone] is protected: the engine's answer read once, then drawn by [EncryptionInfoDialog].
 */
@Composable
fun EncryptionDialog(phone: String, onDismiss: () -> Unit) {
    val chat: RichChat = koinInject()
    // Null before the engine answers and null if it could not (no chat, no keys): [asked] tells which.
    var asked by remember(phone) { mutableStateOf(false) }
    val info by produceState<EncryptionInfo?>(null, phone) {
        value = chat.encryptionInfo(phone)
        asked = true
    }
    EncryptionInfoDialog(info, asked, onDismiss)
}

/**
 * The keys of a chat, as Frontr's dialogs are laid (the user, 2026-12-02: a title and one short line): the title names
 * the state, one line above the data, both fingerprints to compare on the two phones, and Done alone, nothing being
 * pending, as RefreshDialog closes. Moved out of EncryptionDialog so that a picture draws it, as DeleteFolderDialog was
 * moved out of FoldersScreen. The engine's own text and the relays' hosts are not shown.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#DeleteFolderDialog
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#RefreshDialog
 * not ported: DeleteFolderDialog (its frame is taken here; a folder's count and Delete are its own)
 * not ported: RefreshDialog (its frame and Done are taken here; the slider of its stops is its own)
 */
@Composable
internal fun EncryptionInfoDialog(info: EncryptionInfo?, asked: Boolean, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        // The keys are not for a screenshot, a recording or another app's overlay.
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        refuseObscuredTaps = true,
        icon = { Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                when {
                    info?.encrypted == true -> "End-to-end encrypted"
                    info != null -> "Not end-to-end encrypted"
                    else -> "Encryption"
                }
            )
        },
        text = {
            ScreenGuard()
            // The keys reach only an accessibility tool (TalkBack), as Compose's createNodeInfo gives sensitive data.
            Column(Modifier.isSensitiveData(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Keys the engine could not read are said so, in our words.
                if (asked && info == null) Text("Could not read the keys")
                info?.let { i ->
                    if (i.mine == null || i.theirs == null) {
                        if (i.encrypted) Text("Could not read the keys")
                    } else {
                        Text("Compare on both phones", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        Fingerprint("Yours", i.mine)
                        Fingerprint("Theirs", i.theirs)
                    }
                }
            }
        },
        confirmButton = { QuietButton(onClick = onDismiss) { Text("Done") } }
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Fingerprint(whose: String, print: String) {
    Column {
        Text(whose, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Five groups a line, as the engine writes them; a larger text puts fewer on a line, a group never cut (FlowRow).
        // Always left to right, as the engine writes them: in Arabic the groups keep the order the other phone shows.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
        ) {
            androidx.compose.foundation.layout.FlowRow(maxItemsInEachRow = 5, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                print.split(' ').filter { it.isNotEmpty() }.forEach { group ->
                    Text(group, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

/**
 * Notifications of this conversation off: for an hour, until tomorrow
 * morning, or until turned back on; [until] when they are off already.
 */
@Composable
fun SilenceDialog(until: Long?, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    val now = System.currentTimeMillis()
    val morning = LocalDate.now().plusDays(1).atTime(LocalTime.of(8, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val timeFormat = android.text.format.DateFormat.getTimeFormat(androidx.compose.ui.platform.LocalContext.current)
    com.yaz.sms.ui.component.ChoiceDialog<Long?>(
        title = if (until != null) "Silenced" else "Silence",
        icon = AppIcons.NotificationsOff,
        // One short line, the time they come back (the title says they are off).
        text = when (until) {
            null, Long.MAX_VALUE -> null
            else -> "Until ${timeFormat.format(java.util.Date(until))}"
        },
        options = listOfNotNull(
            "For an hour" to now + 60 * 60 * 1000L,
            "Until tomorrow morning" to morning,
            "Until I turn it back on" to Long.MAX_VALUE,
            if (until != null) "Notifications back on" to null else null
        ).map { (label, at) -> at to label },
        onPick = onPick,
        onDismiss = onDismiss
    )
}

/**
 * Searching the conversation: a pill of glass under the top, the field,
 * how many messages hold the words, and the way from one to the next.
 */
@Composable
fun SearchBar(query: String, onQuery: (String) -> Unit, found: Int, at: Int, onOlder: () -> Unit, onNewer: () -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FloatingPane(shape = CircleShape, modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
            Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                if (query.isEmpty()) Text("Search this conversation", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    query,
                    onQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    // The Search key: the matches already follow the typing, so it only puts the keyboard away, as
                    // Google Messages' search does (Compose's KeyboardActions + LocalSoftwareKeyboardController,
                    // https://developer.android.com/develop/ui/compose/text/user-input#keyboard-actions).
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
            }
            if (query.isNotBlank()) Text(
                if (found == 0) "None" else "${at + 1}/$found",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            RoundIcon(AppIcons.ArrowUp, "Older", enabled = found > 0, onClick = onOlder)
            RoundIcon(AppIcons.ArrowDown, "Newer", enabled = found > 0, onClick = onNewer)
            RoundIcon(AppIcons.Close, "Close search", enabled = true, onClick = onClose)
        }
    }
    }
}

// The entry to the starred messages: a filter chip (Jetpack Compose,
// https://developer.android.com/develop/ui/compose/components/chip) made as a pill of glass with
// a star and its name, drawn as the conversation list's Unread toggle
// (feature/conversations/ConversationsScreen.kt); the list's Starred chip.
@Composable
internal fun StarredEntry(onClick: () -> Unit) {
    val haptics = rememberHaptics()
    FloatingPane(shape = CircleShape, onClick = {
        haptics.tick()
        onClick()
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Icon(AppIcons.Star, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Starred", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Material's default icon size (IconButtonSmallTokens.IconSize, 24 dp, internal to Material): the size Icon gives an
 * icon that brings none, and an icon button's. Every tap target's icon in the conversation takes it (requests.md point 53).
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Icon.kt#DefaultIconSizeModifier
 * not ported: defaultSizeFor, isInfinite (Icon's own, for a painter of no size: the app's icons are vectors of 24 dp)
 */
internal val DefaultIconSizeModifier = Modifier.size(24.dp)

/**
 * A round icon target of the search pill (Older, Newer, Close): the clickable at Material's minimum interactive size
 * (LocalMinimumInteractiveComponentSize, 48 dp; its node lays out at least that and centres the icon), inside the
 * clickable so all of it is the target and TalkBack's; the icon at Material's 24 dp, the ripple round as IconButton clips it.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
 * not ported: MinimumInteractiveModifier, MinimumInteractiveModifierNode, updateAlignmentLines (Material's own, called
 * through its modifier), MinimumInteractiveTopAlignmentLine, MinimumInteractiveLeftAlignmentLine (nothing aligns to the
 * icon's drawn edge), LocalMinimumInteractiveComponentEnforcement (deprecated)
 */
@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.clip(CircleShape).clickable(enabled = enabled, onClickLabel = label) {
            haptics.tick()
            onClick()
        }.minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.35f), modifier = DefaultIconSizeModifier)
    }
}

/** Android's own emoji picker in a pane of glass: the one chosen is the reaction. */
@Composable
fun EmojiPickerDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    // A View of Android's: its words take the light or dark of the app, not the window's.
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        com.yaz.sms.ui.component.DialogPane {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { context ->
                    val themed = android.view.ContextThemeWrapper(context, if (dark) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light)
                    androidx.emoji2.emojipicker.EmojiPickerView(themed).apply {
                        emojiGridColumns = 8
                        setOnEmojiPickedListener { onPick(it.emoji) }
                    }
                },
                // 380 dp at most and never past the dialog's window (a phone on its side): the window's height caps it,
                // the picker filling what is left of the two.
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).fillMaxHeight().padding(8.dp)
            )
        }
    }
}

/** A message's words, free to select a part of and copy (an address, a number). */
@Composable
fun SelectTextDialog(text: String, onDismiss: () -> Unit) {
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select text") },
        text = {
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = { BoldButton(filled = true, onClick = onDismiss) { Text("Done") } }
    )
}

/**
 * Back to the newest messages, when reading further up: a round pane of
 * glass with an arrow down, and how many unseen incoming messages lie below. As Signal's ConversationScrollToView
 * (https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/conversation/ConversationScrollToView.kt):
 * a round button with the unread count on its corner.
 */
@Composable
fun LatestButton(newCount: Int, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box {
        FloatingPane(shape = CircleShape, onClick = {
            haptics.tick()
            onClick()
        }) {
            // Material's minimum interactive size around its 24 dp icon (the pane takes the size of what it holds).
            Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
                Icon(AppIcons.ArrowDown, contentDescription = "Newest messages", tint = MaterialTheme.colorScheme.primary, modifier = DefaultIconSizeModifier)
            }
        }
        if (newCount > 0) Box(
            // A round of 20 dp that grows with its text into a pill (the 200 % font, "99+"): a minimum, never a size.
            Modifier.align(Alignment.TopEnd).defaultMinSize(20.dp, 20.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(horizontal = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(if (newCount > 99) "99+" else "$newCount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/**
 * The colour of a group member's name: one of a few tones picked from the member's key, the same each time.
 * Signal gives each member a name colour from a fixed set (Colorizer.getIncomingGroupSenderColor, NameColor,
 * https://github.com/signalapp/Signal-Android/blob/main/app/src/main/java/org/thoughtcrime/securesms/conversation/colors/Colorizer.kt).
 * The set here comes from the theme: the primary, tertiary and secondary roles and the primary and tertiary turned
 * round the colour wheel (Android's Color.colorToHSV and HSVToColor, which keep each one's saturation and value, so they
 * read on the glass by day and by night as the roles do).
 */
@Composable
internal fun senderTone(key: String): androidx.compose.ui.graphics.Color {
    val scheme = MaterialTheme.colorScheme
    val tones = remember(scheme.primary, scheme.secondary, scheme.tertiary) {
        fun turned(c: androidx.compose.ui.graphics.Color, degrees: Float): androidx.compose.ui.graphics.Color {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
            hsv[0] = (hsv[0] + degrees) % 360f
            return androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor(hsv))
        }
        listOf(
            scheme.primary, scheme.tertiary, scheme.secondary,
            turned(scheme.primary, 120f), turned(scheme.primary, 240f), turned(scheme.tertiary, 180f)
        )
    }
    return tones[Math.floorMod(key.hashCode(), tones.size)]
}

/** How each effect is offered: its sign and its name. */
internal val effectFaces = listOf(
    com.yaz.sms.core.sms.Effects.Effect.SLAM to ("💥" to "Slam"),
    com.yaz.sms.core.sms.Effects.Effect.LOUD to ("📣" to "Loud"),
    com.yaz.sms.core.sms.Effects.Effect.GENTLE to ("🍃" to "Gentle"),
    com.yaz.sms.core.sms.Effects.Effect.INK to ("🫥" to "Invisible ink"),
    com.yaz.sms.core.sms.Effects.Effect.FIREWORKS to ("🎆" to "Fireworks"),
    com.yaz.sms.core.sms.Effects.Effect.CONFETTI to ("🎊" to "Confetti"),
    com.yaz.sms.core.sms.Effects.Effect.BALLOONS to ("🎈" to "Balloons"),
    com.yaz.sms.core.sms.Effects.Effect.LOVE to ("❤️" to "Love"),
    com.yaz.sms.core.sms.Effects.Effect.LASERS to ("🔆" to "Lasers"),
    com.yaz.sms.core.sms.Effects.Effect.STARS to ("🌠" to "Shooting star"),
    com.yaz.sms.core.sms.Effects.Effect.CELEBRATION to ("✨" to "Celebration"),
    com.yaz.sms.core.sms.Effects.Effect.ECHO to ("🔁" to "Echo"),
    com.yaz.sms.core.sms.Effects.Effect.SPOTLIGHT to ("🔦" to "Spotlight")
)

/**
 * A bubble's effect at [k] from 0 to 1, drawn on its layer: slammed down from above with a bounce, big and shaking, or
 * small and quiet growing into place. The thread's bubble and the effect sheet's preview play the same one. Moved out
 * of ThreadScreen's Bubble, where it stood inline
 * (https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/thread/ThreadScreen.kt#Bubble).
 */
internal fun androidx.compose.ui.graphics.GraphicsLayerScope.playBubbleEffect(bubbleEffect: com.yaz.sms.core.sms.Effects.Effect?, k: Float, mine: Boolean) {
    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (mine) 1f else 0f, 1f)
    when (bubbleEffect) {
        // Slammed down from above, the last bit with a bounce.
        com.yaz.sms.core.sms.Effects.Effect.SLAM -> {
            val drop = if (k < 0.4f) 1f - (k / 0.4f) * (k / 0.4f) else 0f
            val bounce = if (k >= 0.4f) sin(((k - 0.4f) / 0.6f) * 3 * PI).toFloat() * (1f - (k - 0.4f) / 0.6f) * 0.08f else 0f
            val sc = 1f + 1.3f * drop + bounce
            scaleX = sc; scaleY = sc
            translationY = -drop * 60.dp.toPx()
        }
        // Big and shaking, then settling.
        com.yaz.sms.core.sms.Effects.Effect.LOUD -> {
            val big = if (k < 0.65f) 1f else 1f - (k - 0.65f) / 0.35f
            val sc = 1f + 0.55f * big
            scaleX = sc; scaleY = sc
            rotationZ = sin(k * 70f) * 4f * big
        }
        // Small and quiet, growing slowly into place.
        com.yaz.sms.core.sms.Effects.Effect.GENTLE -> {
            val sc = 0.55f + 0.45f * (if (k < 0.5f) 0f else (k - 0.5f) / 0.5f)
            scaleX = sc; scaleY = sc
            alpha = 0.6f + 0.4f * k
        }
        else -> Unit
    }
}

/**
 * Send with an effect, or later, as Telegram's MessageSendPreview: over the blurred conversation the typed [words] as
 * a bubble at the top playing the effect chosen (a screen effect plays behind it), under it the effects as tiles in
 * two groups, at the bottom Send later and the round Send. A tile only previews (setEffectId); Send sends.
 * [carried]: the other side sees it too (the encrypted chat); an SMS shows it to the user alone, unless its words
 * bring one. [canSend]: there is something to send.
 *
 * Ports:
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/thread/ConversationTools.kt#EffectSheet
 * (this sheet's own tiles, groups, Send later and SMS line, kept; the single sheet of tiles that sent at once becomes the preview)
 * https://raw.githubusercontent.com/DrKLO/Telegram/master/TMessagesProj/src/main/java/org/telegram/ui/MessageSendPreview.java#setEffectId
 * (effectId kept, the chosen effect selected in effectSelector)
 * https://raw.githubusercontent.com/DrKLO/Telegram/master/TMessagesProj/src/main/java/org/telegram/ui/MessageSendPreview.java#getSelectedEffect
 * (the effect chosen, its sentEffect guard against a second send)
 */
@Composable
fun EffectSheet(carried: Boolean, words: String, canSend: Boolean, onLater: (() -> Unit)?, onSend: (com.yaz.sms.core.sms.Effects.Effect) -> Unit, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    val context = androidx.compose.ui.platform.LocalContext.current
    var effectId by remember { mutableStateOf<com.yaz.sms.core.sms.Effects.Effect?>(null) }
    var replays by remember { mutableStateOf(0) }
    var inked by remember { mutableStateOf(false) }
    var sentEffect by remember { mutableStateOf(false) }
    // setEffectId: the tile chosen is selected and plays again on the message, nothing is sent.
    fun setEffectId(effect: com.yaz.sms.core.sms.Effects.Effect) {
        haptics.tick()
        effectId = effect
        inked = effect == com.yaz.sms.core.sms.Effects.Effect.INK
        replays++
    }
    // getSelectedEffect: the effect to send, once (sentEffect), none when nothing is chosen or there is nothing to send.
    fun getSelectedEffect(): com.yaz.sms.core.sms.Effects.Effect? {
        if (sentEffect || !canSend) return null
        val chosen = effectId ?: return null
        sentEffect = true
        return chosen
    }
    val fx = remember { androidx.compose.animation.core.Animatable(1f) }
    val bubbleEffect = effectId?.takeIf { !it.screen }
    val screenEffect = effectId?.takeIf { it.screen }
    LaunchedEffect(replays) {
        val e = bubbleEffect ?: return@LaunchedEffect
        fx.snapTo(0f)
        // Kept on its own linear time, not on the theme's springs (MotionScheme.kt#expressive): playBubbleEffect reads
        // fx as the clock of a scripted sequence (the drop, the bounce, the shake), which a spring would warp.
        // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
        fx.animateTo(1f, tween(if (e == com.yaz.sms.core.sms.Effects.Effect.GENTLE) 1700 else 950, easing = LinearEasing))
    }
    LaunchedEffect(fx.value >= 0.35f) { if (bubbleEffect == com.yaz.sms.core.sms.Effects.Effect.SLAM && fx.value in 0.35f..0.5f) haptics.firm() }
    // Back closes the window and sends nothing. Blur and dim behind it as MessageMenu (BlurBehind).
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        com.yaz.sms.ui.component.BlurBehind(radiusDp = 24, blur = com.yaz.sms.ui.component.rememberCrossWindowBlur())
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss)
        ) {
            // The screen effect plays behind the message and the tiles, the effects kit's own.
            if (screenEffect != null) androidx.compose.runtime.key(replays) {
                com.yaz.sms.ui.effects.ScreenEffect(com.yaz.sms.ui.effects.ScreenKind.valueOf(screenEffect.name), words, null) {}
            }
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // The message and the effectSelector scroll together when the words are long or the font is large.
                // Both cut edges fade while more waits beyond them (point 78), never a hard clip, as ChoiceDialog's.
                // https://raw.githubusercontent.com/android/snippets/main/compose/snippets/src/main/java/com/example/compose/snippets/graphics/GraphicsModifiersSnippets.kt#FadedEdgeBox
                val scrollState = rememberScrollState()
                Column(
                    Modifier
                        .weight(1f)
                        .softTopEdge({ 0.dp }, { if (scrollState.canScrollBackward) 1f else 0f })
                        .softBottomEdge({ 0.dp }, { if (scrollState.canScrollForward) 1f else 0f })
                        .verticalScroll(scrollState),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.CenterEnd) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.82f)
                                .graphicsLayer { playBubbleEffect(bubbleEffect, fx.value, true) }
                                .then(
                                    if (inked) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { inked = false }
                                    else Modifier
                                ),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            com.yaz.sms.ui.component.ZoneSurface(shape = Clusters.corners(Cluster.SINGLE, true), accent = true) {
                                // One's own words whole, as on the bubble in the thread (LocalBubbleGround, point 59).
                                val glassLook = com.yaz.sms.ui.glass.LocalGlass.current
                                val under = if (glassLook == null) MaterialTheme.colorScheme.primaryContainer else com.yaz.sms.ui.component.washedGround(glassLook.ground, glassLook.accentTint)
                                androidx.compose.runtime.CompositionLocalProvider(LocalBubbleGround provides under) {
                                MessageBody(
                                    words = androidx.compose.ui.text.AnnotatedString(words), plain = words, blurred = inked, poll = null,
                                    visual = emptyList(), kinds = emptyList<com.yaz.sms.core.security.MediaCheck.Kind?>(), held = true,
                                    footer = { mismatched, onMedia -> MessageFooter(clockOf(context, System.currentTimeMillis()), Delivery.Sending, false, onMedia = onMedia, mismatched = mismatched) },
                                    onMore = null, interactive = false, mine = true
                                )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(36.dp))
                    ShowEffectSelector(carried, effectId) { setEffectId(it) }
                }
                // The quiet Send later, then the round Send, at the end.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    if (onLater != null) {
                        QuietButton(onClick = {
                            haptics.tick()
                            onLater()
                        }) {
                            Icon(AppIcons.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send later", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.width(16.dp))
                    }
                    FloatingPane(
                        shape = CircleShape, accent = true,
                        modifier = Modifier.graphicsLayer { alpha = if (effectId != null && canSend && !sentEffect) 1f else 0.4f },
                        onClick = {
                            getSelectedEffect()?.let {
                                haptics.done()
                                onSend(it)
                            }
                        }
                    ) {
                        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The effects as tiles in two groups, the chosen one accented: Telegram's showEffectSelector shows its effectSelector
 * under the message cell
 * (https://raw.githubusercontent.com/DrKLO/Telegram/master/TMessagesProj/src/main/java/org/telegram/ui/MessageSendPreview.java#showEffectSelector).
 * [carried] false adds the line saying only the user sees it.
 */
@Composable
internal fun ShowEffectSelector(carried: Boolean, effectId: com.yaz.sms.core.sms.Effects.Effect?, setEffectId: (com.yaz.sms.core.sms.Effects.Effect) -> Unit) {
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        listOf("Bubble" to false, "Screen" to true).forEach { (title, screen) ->
            Text(
                title, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
            )
            // Names measured and balanced, wrapping between words, a tile at least 78 dp (BalancedFlow, MessageMenu.kt).
            val these = effectFaces.filter { it.first.screen == screen }
            BalancedFlow(
                labels = these.map { it.second.second },
                style = MaterialTheme.typography.labelMedium,
                floor = 78.dp,
                gap = 6.dp,
                rowGap = 6.dp,
                maxPerRow = if (screen) 3 else 2
            ) { i, tileModifier ->
                val (effect, face) = these[i]
                com.yaz.sms.ui.component.ZoneSurface(
                    shape = ShapeDefaults.Large, accent = effect == effectId, modifier = tileModifier,
                    onClick = { setEffectId(effect) }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                        Text(face.first, style = MaterialTheme.typography.headlineMedium)
                        TileLabel(face.second, MaterialTheme.typography.labelMedium, MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        if (!carried) Text(
            "By SMS only you see it, unless the words bring one.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}
