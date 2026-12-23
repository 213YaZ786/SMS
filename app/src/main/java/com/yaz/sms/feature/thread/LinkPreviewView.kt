package com.yaz.sms.feature.thread

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yaz.sms.core.link.LinkCleaner
import com.yaz.sms.core.link.LinkPreview
import com.yaz.sms.ui.component.FloatingPane
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.icon.AppIcons
import kotlinx.coroutines.launch

/**
 * Under a message with a sound link: a small capsule, Preview; a tap and
 * this phone fetches the page (the site sees this phone then, so never by
 * itself) and the capsule opens into a card with its picture and title,
 * a tap on which opens the link.
 */
@Composable
internal fun LinkPreviewCapsule(url: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clean = remember(url) { LinkCleaner.clean(url) }
    var preview by remember(clean) { mutableStateOf(LinkPreview.cached(clean)) }
    var loading by remember(clean) { mutableStateOf(false) }
    var failed by remember(clean) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    // The card opens the link through the link sheet, as a tap on it in the message does (LinkAsk).
    var asking by remember(clean) { mutableStateOf(false) }
    if (asking) LinkAsk(clean, null) { asking = false }
    // The capsule opening into a card, a part of the screen: its scale and its size on defaultSpatialSpec, its fades on
    // defaultEffectsSpec (MotionScheme.expressive()), as the capsule's own pop reads the scheme.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    // The 0.92 it starts from is AnimatedContent's own default.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/animation/animation/src/commonMain/kotlin/androidx/compose/animation/AnimatedContent.kt#AnimatedContent
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = preview,
        transitionSpec = {
            (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f)) togetherWith
                fadeOut(motion.defaultEffectsSpec()) using SizeTransform(sizeAnimationSpec = { _, _ -> motion.defaultSpatialSpec() })
        },
        label = "preview"
    ) { shown ->
        if (shown == null) {
            if (failed) {
                // Said, not hidden: the link stays in the message above.
                Text(
                    "No preview",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp)
                )
                return@AnimatedContent
            }
            val pop = remember { Animatable(0.6f) }
            // A capsule popping in, a small component's spatial move: MotionScheme.expressive()'s fastSpatialSpec.
            // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
            LaunchedEffect(Unit) { pop.animateTo(1f, motion.fastSpatialSpec()) }
            FloatingPane(
                shape = CircleShape,
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp).graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                    alpha = ((pop.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                },
                onClick = {
                    if (loading) return@FloatingPane
                    haptics.tick()
                    loading = true
                    scope.launch {
                        val got = LinkPreview.fetch(context, clean)
                        loading = false
                        if (got == null) {
                            failed = true
                            haptics.reject()
                        } else {
                            preview = got
                            haptics.done()
                        }
                    }
                }
            ) {
                // At Material's minimum interactive size (48 dp; the node lays out at least that and centres the row), the
                // pane taking the size it holds; the link's icon at Material's 24 dp, the wait in the same room so the
                // capsule keeps its width.
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.minimumInteractiveComponentSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, modifier = DefaultIconSizeModifier)
                    else Icon(AppIcons.Link, contentDescription = null, modifier = DefaultIconSizeModifier, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("Preview", style = MaterialTheme.typography.labelLarge)
                }
            }
        } else {
            // Material 3's shape scale; the picture takes the card's top corners, as Shapes.kt's top():
            // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Shapes.kt
            FloatingPane(
                shape = ShapeDefaults.ExtraLarge,
                modifier = Modifier.padding(top = 4.dp).widthIn(max = 300.dp),
                onClick = {
                    haptics.tick()
                    asking = true
                }
            ) {
                Column {
                    shown.picture?.let { picture ->
                        Image(
                            picture.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1.91f).clip(ShapeDefaults.ExtraLarge.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize))
                        )
                    }
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(shown.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        shown.description?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(shown.site, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

/**
 * A place shared in a message: a card of glass with a pin that drops in,
 * its name or "Shared place" and the coordinates; a tap opens the user's
 * own map app there. Nothing is fetched.
 */
@Composable
internal fun PlaceCard(place: com.yaz.sms.core.sms.Places.Place, subtitle: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = rememberHaptics()
    val drop = remember { Animatable(-14f) }
    // The pin dropping in, a small component's spatial move: MotionScheme.expressive()'s fastSpatialSpec.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(Unit) { drop.animateTo(0f, motion.fastSpatialSpec()) }
    FloatingPane(
        shape = ShapeDefaults.ExtraLarge,
        modifier = Modifier.padding(top = 4.dp).widthIn(max = 300.dp),
        onClick = {
            haptics.tick()
            runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(place.geo())))
            }.onFailure { haptics.reject() }
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Icon(
                AppIcons.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp).graphicsLayer { translationY = drop.value * density }
            )
            Spacer(Modifier.width(10.dp))
            Column {
                // The place's name on two lines before the ellipsis, broken between words, as the conversation card's
                // name (ConversationLine, point 54).
                // https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/Hyphens.kt#Hyphens
                Text(place.label ?: "Shared place", style = MaterialTheme.typography.titleSmall.copy(hyphens = Hyphens.Auto), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    // A live location says how fresh it is instead of the coordinates (LiveCard). The coordinates read left
                    // to right in right-to-left text, wrapped as a number is (shownNumber, LineageOS Dialer's
                    // ContactGridManager.updateDeviceNumberRow; requests.md point 37), never "2.37430 ,48.84430".
                    // https://github.com/LineageOS/android_packages_apps_Dialer/blob/lineage-22.2/java/com/android/incallui/contactgrid/ContactGridManager.java#updateDeviceNumberRow
                    subtitle ?: com.yaz.sms.feature.compose.shownNumber("%.5f, %.5f".format(java.util.Locale.ROOT, place.lat, place.lon)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // The action on its own line, not after a sign (the user's rule, 2026-10-28).
                Text("Open in maps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
