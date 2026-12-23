package com.yaz.sms.feature.thread

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.yaz.sms.core.mms.Attachment
import com.yaz.sms.ui.component.FloatingPane
import androidx.compose.foundation.clickable
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons
import com.yaz.sms.ui.component.LABEL_CONTRAST
import com.yaz.sms.ui.component.calculateContrast
import com.yaz.sms.ui.component.rememberCrossWindowBlur
import com.yaz.sms.ui.component.washedGround
import com.yaz.sms.ui.glass.LocalGlass
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import kotlinx.coroutines.delay

/** What the + offers to send with the text. */
enum class Drop(val icon: ImageVector, val label: String) {
    EFFECTS(AppIcons.AutoAwesome, "Effects"),
    PHOTOS(AppIcons.Image, "Photos"),
    CAMERA(AppIcons.PhotoCamera, "Camera"),
    VIDEO(AppIcons.Videocam, "Video"),
    FILE(AppIcons.AttachFile, "File"),
    CONTACT(AppIcons.ContactPage, "Contact"),
    PLACE(AppIcons.Place, "Place"),
    LIVE(AppIcons.MyLocation, "Live location"),
    POLL(AppIcons.Poll, "Poll"),
    SUBJECT(AppIcons.Create, "Subject")
}

private val ButtonSize = 52.dp

/**
 * The + tiles' state, a plain state holder hoisted to the lowest common ancestor of the composer that opens them and the
 * screen that draws them (Compose's state hoisting: "Plain state holder class as state owner", @Stable as LazyListState),
 * as Element X's MessageComposerState holds showAttachmentSourcePicker and the composer's eventSink and MessagesViewContent
 * draws AttachmentsBottomSheet from it (state.composerState) in the timeline's Box while the composer keeps its size. The
 * composer opens the tiles, says what they offer and acts on a pick (its pickers are registered there); ThreadScreen draws
 * them over the conversation, so they never count in the composer's height.
 * https://developer.android.com/develop/ui/compose/state-hoisting#L9990-L10060
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/messagecomposer/MessageComposerState.kt
 * https://raw.githubusercontent.com/element-hq/element-x-android/develop/features/messages/impl/src/main/kotlin/io/element/android/features/messages/impl/messagecomposer/AttachmentsBottomSheet.kt#AttachmentsBottomSheet
 * not ported: AttachmentsBottomSheet (the tiles are AttachTiles below, drawn by ThreadScreen; no bottom sheet)
 */
@Stable
class AttachTilesState {
    /** The + is open: its tiles show and the field is veiled. */
    var showAttachmentSourcePicker by mutableStateOf(false)
    /** What the + offers in this conversation, set by the composer (Element X's canShareLocation and its poll). */
    var drops by mutableStateOf(emptyList<Drop>())
    /** A voice message is being recorded: the tiles stand aside. */
    var recording by mutableStateOf(false)
    /** What a pick does, set by the composer where the pickers are registered. */
    val pickDrop = mutableStateOf<((Drop) -> Unit)?>(null)
    /** The tiles are over the conversation. */
    val isVisible: Boolean get() = showAttachmentSourcePicker && !recording

    /** A tile tapped: the tiles close and the composer acts on the pick (state.eventSink(PickAttachmentSource)). */
    fun eventSink(drop: Drop) {
        showAttachmentSourcePicker = false
        pickDrop.value?.invoke(drop)
    }
}

/**
 * The + of the composer: a tap shows, above it, what can go with a message
 * ([AttachTiles], drawn by the screen over the conversation, [AttachTilesState]); a tap again puts them away.
 * [open] tells the composer to veil its field while they are out.
 */
@Composable
fun AttachArc(open: Boolean, onOpen: (Boolean) -> Unit, drops: List<Drop> = Drop.entries.filter { it != Drop.POLL && it != Drop.LIVE }, onPick: (Drop) -> Unit) {
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    // The + turning, a small component's spatial move: MotionScheme.expressive()'s fastSpatialSpec, read from the theme.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val turn by animateFloatAsState(if (open) 45f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "turn")

    Box {
        // A tap opens the panel of tiles above the message bar, a tap again closes it.
        FloatingPane(
            shape = CircleShape,
            onClick = {
                haptics.tick()
                onOpen(!open)
            },
            modifier = Modifier.size(ButtonSize)
        ) {
            Box(Modifier.size(ButtonSize), contentAlignment = Alignment.Center) {
                Icon(
                    AppIcons.Add,
                    contentDescription = if (open) "Close" else "Add a photo, a file or a contact",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.graphicsLayer { rotationZ = turn }
                )
            }
        }
    }
}

/**
 * What the + offers, over the conversation: standalone round buttons of
 * glass, each with its name under it, in rows above the +, popping in one
 * after the other. Drawn by the screen above the composer (not a popup) so
 * the glass bends what lies under it, and the composer keeps its height.
 */
@Composable
fun AttachTiles(drops: List<Drop>, onPick: (Drop) -> Unit) {
    val haptics = rememberHaptics()
    // Four to a row at most, as even as the count allows (7: 4 and 3, 6: 3 and 3), measured from the names, the
    // font and the width (BalancedFlow, MessageMenu.kt, from PersonActions), each row spread over the whole width.
    BalancedFlow(
        labels = drops.map { it.label },
        style = MaterialTheme.typography.labelMedium,
        floor = 64.dp,
        gap = 10.dp,
        modifier = Modifier.padding(bottom = 10.dp),
        fill = true
    ) { i, tileModifier ->
        val drop = drops[i]
        Tile(drop, order = i, tileModifier) {
            haptics.firm()
            onPick(drop)
        }
    }
}

/** One of them: a round of glass with the icon, its name under it; pops in a little after the one before. */
@Composable
private fun Tile(drop: Drop, order: Int, modifier: Modifier, onClick: () -> Unit) {
    val pop = remember { Animatable(0f) }
    // A tile popping in, a small component's spatial move: MotionScheme.expressive()'s fastSpatialSpec.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(Unit) {
        delay(35L * order)
        pop.animateTo(1f, motion.fastSpatialSpec())
    }
    androidx.compose.foundation.layout.Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.graphicsLayer {
            scaleX = 0.5f + 0.5f * pop.value
            scaleY = 0.5f + 0.5f * pop.value
            alpha = pop.value.coerceIn(0f, 1f)
            translationY = (1f - pop.value) * 30f
        }
    ) {
        FloatingPane(shape = CircleShape, onClick = onClick, modifier = Modifier.size(58.dp)) {
            Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                Icon(drop.icon, contentDescription = drop.label, tint = MaterialTheme.colorScheme.primary)
            }
        }
        // The name as plain text under its round (the user, 2026-10-30), as the labels under Dialer's call
        // buttons; a tap on it does what its icon does, without a pane of its own. A halo in the page's colour
        // keeps it readable over a bubble behind it (TextStyle shadow, see haloShadow in MessageMenu.kt).
        TileLabel(
            drop.label,
            MaterialTheme.typography.labelMedium,
            androidx.compose.material3.LocalContentColor.current,
            modifier = Modifier
                .padding(top = 6.dp)
                .clickable(interactionSource = null, indication = null, onClick = onClick),
            halo = true
        )
    }
}

/**
 * How far what lies behind the tiles is put back, 0 to 1: it follows the tiles on the theme's effects spring, the one
 * their own fade out takes.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
 * not ported: expressive (platform: the Material library supplies it, the app's theme reads it)
 */
@Composable
internal fun behindTilesProgress(tiles: AttachTilesState): State<Float> =
    animateFloatAsState(if (tiles.isVisible) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "behind")

/**
 * The conversation blurred while the tiles are out, with the radius of the long press menus, BlurBehind's: 16 dp by day,
 * 8 by night, nothing below Android 12. Modifier.blur's bounded edge treatment, clamped and clipped, its radius times
 * [progress] read in the layer block; at 0 there is no effect and no clip.
 * Named apart from androidx's blur, which the screen imports.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/draw/Blur.kt#blur
 * not ported: the Unbounded, two radius, BlurRadiusSpec and BlurScope forms of blur (platform: one clamped uniform radius)
 */
@Composable
internal fun Modifier.blurBehindTiles(progress: () -> Float): Modifier {
    val radius = if (LocalGlass.current?.dark != true) 16.dp else 8.dp
    val supported = rememberCrossWindowBlur()
    return graphicsLayer {
        val blurPixels = if (supported) radius.toPx() * progress().coerceIn(0f, 1f) else 0f
        // Only non-zero blur radii are valid BlurEffect parameters
        this.renderEffect = if (blurPixels > 0f) BlurEffect(blurPixels, blurPixels, TileMode.Clamp) else null
        this.shape = RectangleShape
        this.clip = blurPixels > 0f
    }
}

private const val MIN_ALPHA_SEARCH_MAX_ITERATIONS = 10
private const val MIN_ALPHA_SEARCH_PRECISION = 1

/**
 * ColorUtils.calculateMinimumAlpha, the alpha searched being the veil's: the lowest opacity of a veil of [background]'s
 * colour at which [foreground] keeps [minContrastRatio] over the worst ground the veil can lie on, black under a light
 * veil and white under a dark one. -1 when even the opaque veil does not reach it. Its contrast is this app's
 * calculateContrast on washedGround.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#L199-L237
 */
internal fun calculateMinimumAlpha(foreground: Color, background: Color, minContrastRatio: Double): Int {
    require(background.alpha >= 1f) { "background can not be translucent" }
    val worstGround = if (foreground.luminance() < background.luminance()) Color.Black else Color.White

    fun ratioAt(testAlpha: Int): Double =
        calculateContrast(foreground, washedGround(worstGround, background.copy(alpha = testAlpha / 255f)))

    // First lets check that a fully opaque veil has sufficient contrast
    var testRatio = ratioAt(255)
    if (testRatio < minContrastRatio) {
        // Fully opaque veil does not have sufficient contrast, return error
        return -1
    }

    // Binary search to find a value with the minimum value which provides sufficient contrast
    var numIterations = 0
    var minAlpha = 0
    var maxAlpha = 255

    while (numIterations <= MIN_ALPHA_SEARCH_MAX_ITERATIONS &&
        (maxAlpha - minAlpha) > MIN_ALPHA_SEARCH_PRECISION
    ) {
        val testAlpha = (minAlpha + maxAlpha) / 2

        testRatio = ratioAt(testAlpha)

        if (testRatio < minContrastRatio) {
            minAlpha = testAlpha
        } else {
            maxAlpha = testAlpha
        }

        numIterations++
    }

    // Conservatively return the max of the range of possible alphas, which is known to pass.
    return maxAlpha
}

/** The veil's opacity for the tiles' names in [text] on the page's colour [ground]; opaque when nothing else reads. */
internal fun veilOpacity(text: Color, ground: Color): Float {
    val alpha = calculateMinimumAlpha(text, ground.copy(alpha = 1f), LABEL_CONTRAST)
    return if (alpha < 0) 1f else alpha / 255f
}

/**
 * The veil over the conversation, under the tiles: Material's Scrim in the page's own colour, as opaque as the tiles'
 * names need. While the tiles are out a touch on it puts them away; going, it takes no touch; gone, it is not there.
 */
@Composable
internal fun AttachVeil(tiles: AttachTilesState, progress: State<Float>) {
    val visible = tiles.isVisible
    val drawn by remember(visible) { derivedStateOf { visible || progress.value > 0f } }
    if (!drawn) return
    val color = LocalGlass.current?.ground ?: MaterialTheme.colorScheme.background
    val text = MaterialTheme.colorScheme.onBackground
    val opacity = remember(text, color) { veilOpacity(text, color) }
    Scrim(
        contentDescription = "Close",
        onClick = if (visible) ({ tiles.showAttachmentSourcePicker = false }) else null,
        alpha = { opacity * progress.value },
        color = color
    )
}

/**
 * Material 3's Scrim, dismissing at the finger's down as PopupWindow does on a touch outside its content.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Scrim.kt#Scrim
 */
@Composable
private fun Scrim(
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = {},
    alpha: () -> Float = { 1f },
    color: Color
) {
    if (color.isSpecified) {
        val dismissEnabled = onClick != null
        val dismissModifier =
            if (dismissEnabled) {
                Modifier.pointerInput(onClick) { onTouchEvent(onClick) }
                    .semantics(mergeDescendants = true) {
                        traversalIndex = 1f
                        if (contentDescription != null) {
                            this.contentDescription = contentDescription
                        }
                        onClick {
                            onClick()
                            true
                        }
                    }
            } else {
                Modifier
            }
        Canvas(modifier = modifier.fillMaxSize().then(dismissModifier)) {
            drawRect(color = color, alpha = alpha().coerceIn(0f, 1f))
        }
    }
}

/**
 * PopupWindow's decor view on a touch outside: dismissed on ACTION_DOWN, the event consumed.
 * https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/widget/PopupWindow.java#L2572-L2586
 * not ported: ACTION_OUTSIDE (platform: one window here), super.onTouchEvent (platform: the tiles take their own touches)
 */
private suspend fun PointerInputScope.onTouchEvent(dismiss: () -> Unit) {
    awaitEachGesture {
        val event = awaitFirstDown(requireUnconsumed = false)
        event.consume()
        dismiss()
    }
}

// What goes in the message, kept as AOSP Messaging's DraftMessageData keeps its attachments:
// https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/datamodel/data/DraftMessageData.java#addOneAttachmentNoNotify
// not ported: addAttachment (isSinglePartOnly clears the others; none of our attachments stands alone),
// addPendingAttachment and addOnePendingAttachmentNoNotify (nothing is pending: a pick is a Uri at once),
// hasPendingAttachments, removeExistingAttachments, destroyAsync (the files are the cache's, not ours to delete).

/** DraftMessageData.getAttachmentLimit: how many the message holds (AOSP's default is 10; this app keeps 5). */
internal fun getAttachmentLimit(): Int = 5

/** MmsUtils.MAX_VIDEO_ATTACHMENT_COUNT of AOSP's sms/MmsUtils.java: one film in a picture message. */
internal const val MAX_VIDEO_ATTACHMENT_COUNT = 1

/** What is said when the limit is reached, AOSP's onDraftAttachmentLimitReached. */
internal const val LIMIT_REACHED_SAID = "Up to 5 at a time"

/** What is said when a second film is refused (DraftMessageData.checkDraftForSend, at pick time here). */
internal const val VIDEO_LIMIT_SAID = "Only one video in a message"

/** DraftMessageData.getAttachmentCount. */
internal fun getAttachmentCount(mAttachments: List<Attachment>): Int = mAttachments.size

/** DraftMessageData.getVideoAttachmentCount. */
internal fun getVideoAttachmentCount(mAttachments: List<Attachment>): Int =
    mAttachments.count { it.contentType.startsWith("video/", ignoreCase = true) }

/** DraftMessageData.containsAttachment. */
internal fun containsAttachment(mAttachments: List<Attachment>, contentUri: android.net.Uri): Boolean =
    mAttachments.any { it.uri == contentUri }

/** DraftMessageData.removeAttachment. */
internal fun removeAttachment(mAttachments: MutableList<Attachment>, attachment: Attachment) {
    val existingAttachment = mAttachments.firstOrNull { it.uri == attachment.uri } ?: return
    mAttachments.remove(existingAttachment)
}

/** How many more can come in before the limit. */
internal fun attachmentRoom(mAttachments: List<Attachment>): Int = (getAttachmentLimit() - getAttachmentCount(mAttachments)).coerceAtLeast(0)

/**
 * Tries to add one attachment, guarding against duplicates and going over the limit; [oneVideoOnly] is true outside
 * the encrypted chat, where a picture message holds one film. Returns what to say when it was refused (the limit or
 * the second film), null when it came in. A duplicate replaces the earlier one in its place, as AOSP does.
 */
internal fun addOneAttachmentNoNotify(mAttachments: MutableList<Attachment>, attachment: Attachment, oneVideoOnly: Boolean): String? {
    // Check duplication.
    val existingAttachment = mAttachments.indexOfFirst { it.uri == attachment.uri }
    if (existingAttachment >= 0) {
        mAttachments[existingAttachment] = attachment
        return null
    }
    val reachedLimit = getAttachmentCount(mAttachments) >= getAttachmentLimit()
    if (reachedLimit) {
        // Never go over the limit.
        return LIMIT_REACHED_SAID
    }
    if (oneVideoOnly && attachment.contentType.startsWith("video/", ignoreCase = true) &&
        getVideoAttachmentCount(mAttachments) >= MAX_VIDEO_ATTACHMENT_COUNT
    ) return VIDEO_LIMIT_SAID
    mAttachments.add(attachment)
    return null
}

// https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/util/UriUtil.java#getContentSize
// https://raw.githubusercontent.com/LineageOS/android_packages_apps_Messaging/lineage-23.0/src/com/android/messaging/datamodel/data/DraftMessageData.java#getIsMessageOverLimit
// not ported: UriUtil's isLocalResourceUri (any Uri the pickers returned is read here), getMediaDurationMs (the sender
// reads the length), persistContent and copyContent (nothing is copied at pick time), and DraftMessageData's
// CheckDraftForSendTask (the sender checks again; this is the same test made when the file is picked).

/**
 * UriUtil.getContentSize: the size in bytes of what [uri] holds, 0 when it cannot be told. The provider's own
 * OpenableColumns.SIZE first (no open needed), else the file descriptor's stat size as AOSP reads it.
 */
internal fun getContentSize(context: Context, uri: Uri): Long {
    val fromColumn = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
        }
    }.getOrNull() ?: 0L
    if (fromColumn > 0) return fromColumn
    return runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd -> Math.max(pfd.statSize, 0) }
    }.getOrNull() ?: 0L
}

/**
 * DraftMessageData.getIsMessageOverLimit: the size the attachments could be made as small as before sending, added
 * up, against the carrier's [maxMessageSize]. A picture is shrunk and a film cut down by the sender, so these count
 * for nothing here; a sound, a file or a card goes as it is, so it counts whole (getMinimumSizeInBytesForSending).
 */
internal fun getIsMessageOverLimit(context: Context, mAttachmentsCopy: List<Attachment>, maxMessageSize: Int): Boolean {
    if (mAttachmentsCopy.size > getAttachmentLimit()) {
        return true
    }
    // Aggregate the size from all the attachments.
    var totalSize = 0L
    for (attachment in mAttachmentsCopy) {
        totalSize += getMinimumSizeInBytesForSending(context, attachment)
    }
    return totalSize > maxMessageSize
}

/** MessagePartData.getMinimumSizeInBytesForSending: nothing for what the sender shrinks, the whole size otherwise. */
internal fun getMinimumSizeInBytesForSending(context: Context, attachment: Attachment): Long =
    if (attachment.contentType.startsWith("image/") || attachment.contentType.startsWith("video/")) 0L
    else getContentSize(context, attachment.uri)
