package com.yaz.sms.feature.thread

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.yaz.sms.ui.component.staggeredItem
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaz.sms.core.scene.PhotoLight
import com.yaz.sms.ui.component.ZoneSurface
import com.yaz.sms.ui.component.softBottomEdge
import com.yaz.sms.ui.component.softTopEdge
import com.yaz.sms.ui.component.rememberHaptics
import com.yaz.sms.ui.glass.GlassLook
import com.yaz.sms.ui.glass.Halo
import com.yaz.sms.ui.glass.drawGround
import com.yaz.sms.ui.icon.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.max

/**
 * A conversation's background: the light the glass lies on, in other
 * colours. Every pane, bubble and button keeps reading it as it does the
 * app's own light, so nothing costs more and everything stays legible.
 */
internal enum class Scene(val code: String, val label: String) {
    YOURS("yours", "Your colours"),
    DOODLES("doodle", "Doodles"),
    SKY("sky", "Sky now"),
    DAWN("dawn", "Dawn"),
    LAGOON("lagoon", "Lagoon"),
    FOREST("forest", "Forest"),
    DUSK("dusk", "Dusk"),
    ROSE("rose", "Rose"),
    SAND("sand", "Sand"),
    NIGHT("night", "Night")
}

private class Palette(val day: Long, val night: Long, val lights: List<Long>)

private val palettes = mapOf(
    Scene.DAWN to Palette(0xFFFFF4EE, 0xFF1E1720, listOf(0xFFFFB59A, 0xFFF7A1C4, 0xFFC9B6FF, 0xFFFFD58A)),
    Scene.LAGOON to Palette(0xFFEEF9F8, 0xFF0F1C1E, listOf(0xFF7FDCD3, 0xFF4FB3BF, 0xFF9AD0FF, 0xFFB8F0D8)),
    Scene.FOREST to Palette(0xFFF1F6EE, 0xFF121A14, listOf(0xFFA8D58C, 0xFF5FA374, 0xFFD8EBA0, 0xFF9CC3B0)),
    Scene.DUSK to Palette(0xFFF7F0F8, 0xFF17131F, listOf(0xFFA78BFA, 0xFFFFA36B, 0xFFE879B9, 0xFF7C8CF8)),
    Scene.ROSE to Palette(0xFFFFF1F3, 0xFF1F1316, listOf(0xFFFF9FB2, 0xFFFFB4A2, 0xFFF5C2E7, 0xFFD46A8A)),
    Scene.SAND to Palette(0xFFFBF6EC, 0xFF1C1812, listOf(0xFFF2D2A0, 0xFFE7A27C, 0xFFCFC28A, 0xFFFFE7B8)),
    Scene.NIGHT to Palette(0xFFE9EDF8, 0xFF0B1020, listOf(0xFF4F6BD8, 0xFF5CC8F0, 0xFF8F7BEA, 0xFFB9D4FF))
)

/** The sky by day, for Sky now between morning and evening. */
private val daySky = Palette(0xFFEAF4FF, 0xFF0F1A2A, listOf(0xFF8EC5FF, 0xFFFFE6A0, 0xFFB5DBFF, 0xFF7FB2F0))

/** Where the four lights sit, as the app's own do: x, y and radius in fractions of the window. */
private val spots = listOf(Triple(0.15f, 0.18f, 0.55f), Triple(0.95f, 0.45f, 0.60f), Triple(0.25f, 0.85f, 0.55f), Triple(0.80f, 0.95f, 0.40f))
private val dayStrength = listOf(0.55f, 0.45f, 0.60f, 0.35f)
private val nightStrength = listOf(0.32f, 0.26f, 0.38f, 0.22f)

/** Sky now at [hour]: dawn, day, dusk or night, by the phone's clock. */
private fun skyAt(hour: Int): Palette = when (hour) {
    in 5..7 -> palettes.getValue(Scene.DAWN)
    in 8..16 -> daySky
    in 17..20 -> palettes.getValue(Scene.DUSK)
    else -> palettes.getValue(Scene.NIGHT)
}

/** The light of the background [code] over [base], the app's own when none or unknown. */
internal fun sceneLook(code: String?, base: GlassLook, hour: Int, surface: Color): GlassLook {
    if (code == null || code == Scene.YOURS.code) return base
    val dark = base.dark
    if (code.startsWith(PHOTO)) {
        val lights = PhotoLight.decode(code.removePrefix(PHOTO)).take(4)
        if (lights.isEmpty()) return base
        val total = lights.sumOf { it.share.toDouble() }.toFloat().coerceAtLeast(0.01f)
        var r = 0f; var g = 0f; var b = 0f
        lights.forEach { l ->
            r += ((l.rgb shr 16) and 0xFF) / 255f * l.share / total
            g += ((l.rgb shr 8) and 0xFF) / 255f * l.share / total
            b += (l.rgb and 0xFF) / 255f * l.share / total
        }
        val mean = Color(r, g, b)
        val ground = lerp(mean, surface, 0.86f)
        val halos = lights.map { l ->
            Halo(l.x, l.y, 0.35f + 0.45f * l.share, Color(0xFF000000 or l.rgb.toLong()).copy(alpha = if (dark) 0.40f else 0.62f))
        }
        return GlassLook(dark, ground, halos, base.zoneTint, base.floatTint, base.accentTint, quiet = base.quiet, liquidZones = base.liquidZones)
    }
    if (code.startsWith(COLOR)) {
        // A person's colour: its light, with two neighbours of its hue around it.
        val c = Color(code.removePrefix(COLOR).toLongOrNull(16)?.toInt() ?: return base)
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
        fun hue(shift: Float, sat: Float, value: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf((hsv[0] + shift + 360f) % 360f, (hsv[1] * sat).coerceIn(0f, 1f), (hsv[2] * value).coerceIn(0f, 1f))))
        val lights = listOf(c, hue(28f, 0.9f, 1.05f), hue(-22f, 0.7f, 1.1f), hue(0f, 0.5f, 1.15f))
        val halos = lights.mapIndexed { i, l ->
            val (x, y, radius) = spots[i]
            Halo(x, y, radius, l.copy(alpha = (if (dark) nightStrength else dayStrength)[i]))
        }
        val ground = lerp(c, surface, if (dark) 0.88f else 0.9f)
        return GlassLook(dark, ground, halos, base.zoneTint, base.floatTint, base.accentTint, quiet = base.quiet, liquidZones = base.liquidZones)
    }
    val scene = Scene.entries.firstOrNull { it.code == code } ?: return base
    val palette = if (scene == Scene.SKY) skyAt(hour) else palettes[scene] ?: return base
    val halos = palette.lights.mapIndexed { i, c ->
        val (x, y, radius) = spots[i]
        Halo(x, y, radius, Color(c).copy(alpha = (if (dark) nightStrength else dayStrength)[i]))
    }
    return GlassLook(dark, Color(if (dark) palette.night else palette.day), halos, base.zoneTint, base.floatTint, base.accentTint, quiet = base.quiet, liquidZones = base.liquidZones)
}

internal const val PHOTO = "photo:"
internal const val COLOR = "color:"

/** The background code of a person's colour (ARGB). */
internal fun colorCode(argb: Int) = COLOR + "%08x".format(argb)

private fun hourNow() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

/**
 * The conversation's light for [code], following the hour for Sky now
 * (one wake of a coroutine an hour, while the conversation is shown).
 */
@Composable
internal fun rememberSceneLook(code: String?, base: GlassLook?): GlassLook? {
    base ?: return null
    var hour by remember { mutableIntStateOf(hourNow()) }
    if (code == Scene.SKY.code) LaunchedEffect(Unit) {
        while (true) {
            val now = Calendar.getInstance()
            val left = (60 - now.get(Calendar.MINUTE)) * 60_000L - now.get(Calendar.SECOND) * 1000L
            delay(left.coerceAtLeast(1000L))
            hour = hourNow()
        }
    }
    val surface = MaterialTheme.colorScheme.surface
    return remember(code, base, hour, surface) { sceneLook(code, base, hour, surface) }
}

/** Where a conversation's own photo is kept: the app's private files, never shared. */
internal fun pictureFile(context: Context, thread: Long) = java.io.File(context.filesDir, "backgrounds/$thread.jpg")

/**
 * A photo as a conversation's background: kept small (1440 pixels at most)
 * in [save], and its main colours for the glass, read 40 pixels across.
 */
private suspend fun photoLight(context: Context, uri: Uri, save: java.io.File): String? = runCatching {
    // A photo chosen on the phone may be any file: decoded in the isolated decoder.
    val picture = com.yaz.sms.core.security.SafeImages.decode(context, uri, 1440) ?: return@runCatching null
    save.parentFile?.mkdirs()
    // Only the pixels: no place, camera or date comes along.
    save.outputStream().use { picture.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
    val small = max(picture.width, picture.height).let { side -> 40f / side }
    val bitmap = android.graphics.Bitmap.createScaledBitmap(picture, max(1, (picture.width * small).toInt()), max(1, (picture.height * small).toInt()), true)
    picture.recycle()
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val lights = PhotoLight.of(pixels, bitmap.width, bitmap.height)
    bitmap.recycle()
    if (lights.isEmpty()) null else PHOTO + PhotoLight.encode(lights)
}.getOrNull()

/** The conversation's photo, drawn under everything: softened and veiled in its light so words stay easy to read. */
@Composable
internal fun PictureGround(picture: androidx.compose.ui.graphics.ImageBitmap, veil: Color) {
    val show = remember { Animatable(0f) }
    // The photo fading in over the whole screen, an effect: MotionScheme.expressive()'s slowEffectsSpec, read from the theme.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(picture) { show.animateTo(1f, motion.slowEffectsSpec()) }
    androidx.compose.foundation.Image(
        picture,
        contentDescription = null,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = show.value }.blur(6.dp)
            .drawWithContent {
                drawContent()
                drawRect(veil.copy(alpha = 0.38f))
            }
    )
}

/**
 * The backgrounds to choose from, each a small picture of a conversation
 * in its light; a photo is kept for this conversation, its colours for the glass.
 */
@Composable
internal fun BackgroundSheet(current: String?, base: GlassLook, theirPhoto: String?, theirColor: Int?, picture: java.io.File, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val surface = MaterialTheme.colorScheme.surface
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    fun fromPhoto(uri: Uri) {
        reading = true
        scope.launch {
            val code = withContext(Dispatchers.IO) { photoLight(context, uri, picture) }
            reading = false
            if (code != null) {
                haptics.done()
                onPick(code)
            } else haptics.reject()
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::fromPhoto) }
    val hour = remember { hourNow() }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        com.yaz.sms.ui.component.DialogPane {
            // Both cut edges fade while more waits beyond them (point 78), never a hard clip, as ChoiceDialog's.
            // https://raw.githubusercontent.com/android/snippets/main/compose/snippets/src/main/java/com/example/compose/snippets/graphics/GraphicsModifiersSnippets.kt#FadedEdgeBox
            val scrollState = androidx.compose.foundation.rememberScrollState()
            Column(
                Modifier
                    .softTopEdge({ 0.dp }, { if (scrollState.canScrollBackward) 1f else 0f })
                    .softBottomEdge({ 0.dp }, { if (scrollState.canScrollForward) 1f else 0f })
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Background", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
                // The tiles listed first, so their names can be measured and the rows balanced (BalancedFlow, MessageMenu.kt).
                val tiles = buildList<SceneChoice> {
                    // Their colour, from the Contacts app: what the conversation shows unless chosen here.
                    theirColor?.let { argb ->
                        add(SceneChoice(sceneLook(colorCode(argb), base, hour, surface), "Their colour", current == null) {
                            haptics.tick()
                            onPick(null)
                        })
                    }
                    Scene.entries.forEach { scene ->
                        val chosen = (current ?: if (theirColor == null) Scene.YOURS.code else null) == scene.code
                        add(SceneChoice(sceneLook(scene.code, base, hour, surface), scene.label, chosen, doodles = scene == Scene.DOODLES) {
                            haptics.tick()
                            onPick(if (scene == Scene.YOURS && theirColor == null) null else scene.code)
                        })
                    }
                    val photoChosen = current?.startsWith(PHOTO) == true
                    add(SceneChoice(if (photoChosen) sceneLook(current, base, hour, surface) else null, if (reading) "Reading…" else "From a photo", photoChosen) {
                        haptics.tick()
                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                    theirPhoto?.let { photo ->
                        add(SceneChoice(null, "Their photo", false, icon = false) {
                            haptics.tick()
                            fromPhoto(Uri.parse(photo))
                        })
                    }
                }
                // The tiles come in one after the other, the count held here, over them all, as Material's FAB menu holds its own.
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/FloatingActionButtonMenu.kt#FloatingActionButtonMenuItemColumn
                // not ported: FloatingActionButtonMenuItemColumn (in ui/component/StaggeredEntrance.kt#rememberVisibleCount)
                val visibleCount = com.yaz.sms.ui.component.rememberVisibleCount(true, tiles.size)
                BalancedFlow(
                    labels = tiles.map { it.label },
                    style = MaterialTheme.typography.labelMedium,
                    floor = 84.dp,
                    gap = 10.dp,
                    maxPerRow = 3
                ) { i, tileModifier ->
                    val t = tiles[i]
                    SceneTile(t.look, t.label, t.chosen, i < visibleCount, t.icon, t.doodles, tileModifier, t.onClick)
                }
            }
        }
    }
}

// What a background tile shows and does, listed before it is drawn so the names can be measured: the shape of
// PersonActionSpec in ui/component/PersonActions.kt, feeding a FlowRow as in
// https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation-layout/src/commonMain/kotlin/androidx/compose/foundation/layout/FlowLayout.kt
private class SceneChoice(val look: GlassLook?, val label: String, val chosen: Boolean, val icon: Boolean = true, val doodles: Boolean = false, val onClick: () -> Unit)

/** One background as a small conversation in its light; [look] null shows a photo's place. */
@Composable
private fun SceneTile(look: GlassLook?, label: String, chosen: Boolean, visible: Boolean, icon: Boolean, doodles: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val bubble = if (look?.dark ?: false) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
    // Material 3's shape scale: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Shapes.kt
    val shape = ShapeDefaults.Large
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.staggeredItem(visible)
    ) {
        Box(
            Modifier
                .size(84.dp, 112.dp)
                .clip(shape)
                // Functional, not a glass edge (Suite U19): the chosen swatch's ring is the selection mark; the others keep
                // an outlined card's 1 dp outlineVariant, so a pale ground stays seen on a pale page.
                .then(if (chosen) Modifier.border(2.5.dp, accent, shape) else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
                .clickable(onClick = onClick)
                // The swatch is drawn: its name, under it, is what a screen reader says.
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/semantics/SemanticsProperties.kt#contentDescription
                .semantics { contentDescription = label }
                .drawBehind {
                    if (look != null) {
                        drawGround(look, look.ground)
                        // Two bubbles, one each side.
                        drawRoundRect(bubble, Offset(size.width * 0.12f, size.height * 0.30f), Size(size.width * 0.55f, size.height * 0.14f), CornerRadius(20f))
                        drawRoundRect(accent.copy(alpha = 0.35f), Offset(size.width * 0.36f, size.height * 0.55f), Size(size.width * 0.52f, size.height * 0.14f), CornerRadius(20f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (doodles) DoodleGround(doodleInk(look?.dark == true, MaterialTheme.colorScheme.onSurface), cell = 26f)
            if (look == null) Icon(if (icon) AppIcons.Photo else AppIcons.Image, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
        }
        TileLabel(label, MaterialTheme.typography.labelMedium, MaterialTheme.colorScheme.onSurface, Modifier.padding(top = 4.dp))
    }
}

/**
 * A short wash of the new light over the conversation when its
 * background changes, so the change is seen rather than snapped.
 */
@Composable
internal fun SceneWash(look: GlassLook?) {
    val wash = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(look) }
    // A wash over the whole screen, an effect: MotionScheme.expressive()'s slowEffectsSpec, read from the theme.
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(look) {
        if (look == null || shown == null || look === shown) { shown = look; return@LaunchedEffect }
        shown = look
        wash.snapTo(0.55f)
        wash.animateTo(0f, motion.slowEffectsSpec())
    }
    val ground = look?.ground ?: return
    if (wash.value > 0f) Box(Modifier.fillMaxSize().drawBehind { drawRect(ground.copy(alpha = wash.value)) })
}

/** The doodles' ink: faint over the light, darker by day, lighter by night. */
internal fun doodleInk(dark: Boolean, onSurface: Color) = onSurface.copy(alpha = if (dark) 0.07f else 0.075f)
