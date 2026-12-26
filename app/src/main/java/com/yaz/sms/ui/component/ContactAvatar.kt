package com.yaz.sms.ui.component

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.yaz.sms.core.dial.ContactLook
import com.yaz.sms.ui.icon.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The photos read before a change of the contacts are no longer fresh: Android keeps the address of a thumbnail
 * (contacts/<id>/photo) when the picture behind it changes, so whoever draws one keys its load on [refreshes], raised
 * where the contacts are read again. AOSP Contacts marks each holder of its cache as not fresh and loads it again,
 * drawing the old one meanwhile; here each face holds its own bitmap, so one count for the process does it.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/ContactPhotoManager.java#refreshCache
 */
object ContactPhotoManager {

    var refreshes by mutableIntStateOf(0)
        private set

    /** The contacts were read again: every photo on screen is read again too. */
    @Synchronized
    fun refreshCache() {
        refreshes++
    }
}

/**
 * A person as a round pane of glass: their photo when the contact has one,
 * else the monogram chosen in the Contacts app ([look]: an emoji, one or
 * two letters in a font, on their colour), else the first letter of their
 * name, else the outline of a person.
 *
 * [flat] is for a face that is not a tap (the call screen's): no glass, no rim,
 * no shadow, a flat circle as AOSP Dialer's LetterTileDrawable draws it, a
 * letter or the default avatar on a plain colour
 * (https://android.googlesource.com/platform/packages/apps/Dialer/+/refs/heads/main/java/com/android/contacts/common/lettertiles/LetterTileDrawable.java,
 * Apache-2.0). The photo is clipped to a circle the same way.
 */
@Composable
fun ContactAvatar(name: String?, photo: String?, size: Dp, modifier: Modifier = Modifier, look: ContactLook.Look? = null, flat: Boolean = false) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val px = with(density) { size.roundToPx() }
    // Read again when the contacts change, their address staying the same (ContactPhotoManager); produceState keeps the
    // old face until the new one is read, as the model draws a bitmap that is not fresh while it loads.
    val image by produceState<ImageBitmap?>(null, photo, px, ContactPhotoManager.refreshes) {
        value = photo?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching {
                    // The full photo, sampled down only to the size shown: sharp, never wasteful.
                    val u = Uri.parse(uri)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val face: @Composable () -> Unit = {
        val bitmap = image
        val tone = look?.color?.let { Color(it) }
        // On their colour the letters take white or black, whichever reads.
        val ink = when {
            tone == null -> if (flat) MaterialTheme.colorScheme.primary else ItemLeadingAvatarLabelColor
            tone.luminance() > 0.5f -> Color.Black.copy(alpha = 0.8f)
            else -> Color.White
        }
        // Flat: the colour is plain (nothing behind it to show through), else the neutral tonal circle.
        // A tap's disc without a photo or a colour of its own is a list item's avatar: on the card's zone
        // tone the neutral disc was lost, the primary container stands out from it.
        val ground = when {
            bitmap != null -> null
            tone != null -> if (flat) tone else tone.copy(alpha = 0.85f)
            flat -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> ItemLeadingAvatarColor
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = if (ground != null) Modifier.fillMaxSize().clip(CircleShape).background(ground) else Modifier
        ) {
            // The name's first letter or digit; a name of symbols alone keeps the person glyph.
            val letter = look?.letters?.takeIf { it.isNotBlank() } ?: name?.firstOrNull { it.isLetterOrDigit() }?.uppercase()
            when {
                bitmap != null -> Image(
                    bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape)
                )
                // The circle is fixed by design and the letters are a picture in it: sized from the circle in dp
                // (Density.toSp divides by the font scale, https://developer.android.com/reference/kotlin/androidx/compose/ui/unit/Density),
                // so a 200 % font does not push them out of it.
                !look?.emoji.isNullOrBlank() -> Text(look?.emoji.orEmpty(), fontSize = with(density) { (size * 0.5f).toSp() })
                letter != null -> Text(
                    letter,
                    fontSize = with(density) { (size * (if (letter.length > 1) 0.36f else 0.42f)).toSp() },
                    color = ink,
                    fontFamily = when (look?.font) {
                        "serif" -> FontFamily.Serif
                        "mono" -> FontFamily.Monospace
                        "rounded" -> FontFamily.SansSerif
                        else -> FontFamily.Default
                    },
                    fontWeight = when (look?.font) {
                        "bold" -> FontWeight.Black
                        "rounded" -> FontWeight.Medium
                        "serif" -> FontWeight.Normal
                        else -> null
                    }
                )
                else -> Icon(AppIcons.Person, contentDescription = null, tint = ink, modifier = Modifier.size(size * 0.5f))
            }
        }
    }
    if (flat) Box(modifier.size(size), contentAlignment = Alignment.Center) { face() }
    else ZoneSurface(shape = CircleShape, modifier = modifier.size(size)) { face() }
}

// Material's list item avatar roles, read from the theme's scheme as the tokens name them.
// https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ListTokens.kt#ItemLeadingAvatarColor
// not ported: ItemLeadingAvatarLabelFont, ItemLeadingAvatarShape, ItemLeadingAvatarSize (the letters are
// sized from the circle so a 200 % font stays inside it, the circle is already CornerFull, each caller
// gives its size) and the other list item tokens (no list item is drawn here).
private val ItemLeadingAvatarColor: Color
    @Composable get() = MaterialTheme.colorScheme.primaryContainer

private val ItemLeadingAvatarLabelColor: Color
    @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
