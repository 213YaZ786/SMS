package com.yaz.sms

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamiccolor.ColorSpec.SpecVersion
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.DynamicScheme.Platform
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeCmf
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import com.yaz.sms.ui.theme.AppDarkColors
import com.yaz.sms.ui.theme.AppLightColors

/*
 * The phone's own schemes, as Android builds them from the wallpaper: SystemUI's monet ColorScheme with
 * SpecVersion.SPEC_2026 on the phone platform, contrast 0, by MaterialKolor's port of Material's color utilities, each
 * role handed to Compose's ColorScheme; beside the app's own baseline (AppLightColors, AppDarkColors). Dialer's
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/PhoneSchemes.kt
 */

/** monet's fallback seed, for a transparent seed or one too grey to colour a scheme. */
internal const val GOOGLE_BLUE = 0xFF1b6ef3.toInt()

/**
 * monet's ThemeStyle values a scheme is built in: the seven a phone may set system-wide, then CMF and CONTENT. Each
 * names Material's Variant it builds (SPRITZ is NEUTRAL, MONOCHROMATIC is MONOCHROME).
 */
internal enum class ThemeStyle(val variant: String) {
    EXPRESSIVE("EXPRESSIVE"), SPRITZ("NEUTRAL"), TONAL_SPOT("TONAL_SPOT"), FRUIT_SALAD("FRUIT_SALAD"),
    RAINBOW("RAINBOW"), VIBRANT("VIBRANT"), MONOCHROMATIC("MONOCHROME"), CMF("CMF"), CONTENT("CONTENT")
}

/**
 * The styles SystemUI lets a phone set as its system-wide theme (Content left out, for the media player), and the one
 * a setting names: its own style when listed, else TONAL_SPOT.
 * https://raw.githubusercontent.com/GrapheneOS/platform_frameworks_base/17/packages/SystemUI/src/com/android/systemui/theme/ThemeOverlayController.java#fetchThemeStyleFromSetting
 * not ported: mSecureSettings, THEME_CUSTOMIZATION_OVERLAY_PACKAGES, JSONObject, Log (platform: no secure settings on the JVM; the style's name is given)
 */
internal val validStyles: List<ThemeStyle> = listOf(
    ThemeStyle.EXPRESSIVE,
    ThemeStyle.SPRITZ, ThemeStyle.TONAL_SPOT, ThemeStyle.FRUIT_SALAD,
    ThemeStyle.RAINBOW, ThemeStyle.VIBRANT,
    ThemeStyle.MONOCHROMATIC
)

internal fun fetchThemeStyleFromSetting(overlayStyle: String?, mThemeStyle: ThemeStyle = ThemeStyle.TONAL_SPOT): ThemeStyle {
    var style = mThemeStyle
    if (!overlayStyle.isNullOrEmpty()) {
        style = ThemeStyle.entries.firstOrNull { it.name == overlayStyle } ?: ThemeStyle.TONAL_SPOT
        if (!validStyles.contains(style)) {
            style = ThemeStyle.TONAL_SPOT
        }
    }
    return style
}

/**
 * The spec a scheme really runs: CMF keeps the one asked; expressive, vibrant, tonal spot and neutral (and content on
 * a watch) take SPEC_2025 for SPEC_2026; every other variant SPEC_2021.
 * https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/DynamicScheme.java#maybeFallbackSpecVersion
 */
internal fun maybeFallbackSpecVersion(specVersion: SpecVersion, variant: String, platform: Platform): SpecVersion {
    if (variant == "CMF") {
        return specVersion
    }
    if (variant == "EXPRESSIVE" ||
        variant == "VIBRANT" ||
        variant == "TONAL_SPOT" ||
        variant == "NEUTRAL" ||
        (platform == Platform.WATCH && variant == "CONTENT")
    ) {
        return if (specVersion == SpecVersion.SPEC_2026) SpecVersion.SPEC_2025 else specVersion
    }
    return SpecVersion.SPEC_2021
}

/**
 * monet's ColorScheme constructor: each seed kept unless transparent or, but for CONTENT, under 5 of chroma
 * (GOOGLE_BLUE then), then Material's scheme of [style] built on the seeds' HCT.
 * https://raw.githubusercontent.com/GrapheneOS/platform_frameworks_libs_systemui/17/monet/src/com/android/systemui/monet/ColorScheme.java#ColorScheme
 * not ported: CLOCK, CLOCK_VIBRANT (platform: no clock schemes here)
 * not ported: mAccent1, mAccent2, mAccent3, mNeutral1, mNeutral2, mError (platform: no system palettes here)
 * not ported: getSeedColors, WallpaperColors (platform: no wallpaper service on the JVM)
 */
internal class PhoneColorScheme(
    seed: Int,
    isDark: Boolean,
    style: ThemeStyle,
    contrastLevel: Double = 0.0,
    specVersion: SpecVersion = SpecVersion.SPEC_2026,
    platform: Platform = Platform.PHONE
) {
    private val mSeeds: List<Int> = listOf(seed)
    val mIsDark: Boolean = isDark
    val mStyle: ThemeStyle = style
    val mContrast: Double = contrastLevel
    val mProposedSeedHcts: List<Hct> = mSeeds.map { Hct.fromInt(it) }

    val mMaterialScheme: DynamicScheme

    init {
        val seedHcts = mSeeds.map { seed ->
            val proposedSeedHct = Hct.fromInt(seed)
            Hct.fromInt(
                if (seed == 0) {
                    GOOGLE_BLUE
                } else if (style != ThemeStyle.CONTENT && proposedSeedHct.chroma < 5) {
                    GOOGLE_BLUE
                } else {
                    seed
                }
            )
        }
        mMaterialScheme = when (style) {
            ThemeStyle.SPRITZ -> SchemeNeutral(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.TONAL_SPOT -> SchemeTonalSpot(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.VIBRANT -> SchemeVibrant(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.EXPRESSIVE -> SchemeExpressive(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.RAINBOW -> SchemeRainbow(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.FRUIT_SALAD -> SchemeFruitSalad(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.CONTENT -> SchemeContent(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.MONOCHROMATIC -> SchemeMonochrome(seedHcts, isDark, contrastLevel, specVersion, platform)
            ThemeStyle.CMF -> SchemeCmf(seedHcts, isDark, contrastLevel, specVersion, platform)
        }
    }

    /** The scheme as Compose's ColorScheme, role by role. */
    val colorScheme: ColorScheme get() = mMaterialScheme.toColorScheme()
}

/** Each role of [this] scheme in Compose's ColorScheme of the same name. */
internal fun DynamicScheme.toColorScheme(): ColorScheme {
    fun c(argb: Int) = Color(argb)
    // Every role given, so the builder's own defaults (light or dark) never show.
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer),
        onPrimaryContainer = c(onPrimaryContainer), inversePrimary = c(inversePrimary),
        secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer),
        onSecondaryContainer = c(onSecondaryContainer),
        tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer),
        onTertiaryContainer = c(onTertiaryContainer),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(surfaceTint),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
        error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
        outline = c(outline), outlineVariant = c(outlineVariant), scrim = c(scrim),
        surfaceBright = c(surfaceBright), surfaceContainer = c(surfaceContainer),
        surfaceContainerHigh = c(surfaceContainerHigh), surfaceContainerHighest = c(surfaceContainerHighest),
        surfaceContainerLow = c(surfaceContainerLow), surfaceContainerLowest = c(surfaceContainerLowest),
        surfaceDim = c(surfaceDim),
        primaryFixed = c(primaryFixed), primaryFixedDim = c(primaryFixedDim), onPrimaryFixed = c(onPrimaryFixed),
        onPrimaryFixedVariant = c(onPrimaryFixedVariant),
        secondaryFixed = c(secondaryFixed), secondaryFixedDim = c(secondaryFixedDim), onSecondaryFixed = c(onSecondaryFixed),
        onSecondaryFixedVariant = c(onSecondaryFixedVariant),
        tertiaryFixed = c(tertiaryFixed), tertiaryFixedDim = c(tertiaryFixedDim), onTertiaryFixed = c(onTertiaryFixed),
        onTertiaryFixedVariant = c(onTertiaryFixedVariant)
    )
}

/**
 * SPEC_2026's primaryContainer tone, as Material's color utilities set it: 90 by day for a grey source, else the
 * source's own tone held in 61 to 90 for a light source, 30 to 49 for a dark one.
 * https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/java/dynamiccolor/ColorSpec2026.java#primaryContainer
 * not ported: setName, setPalette, setIsBackground, setBackground, setContrastCurve, extendSpecVersion (platform: built inside MaterialKolor's ColorSpec2026 scheme)
 */
internal fun primaryContainer(s: DynamicScheme): Double {
    if (!s.isDark && s.sourceColorHct.chroma <= 12) {
        return 90.0
    }
    return if (s.sourceColorHct.tone > 55) {
        s.sourceColorHct.tone.coerceIn(61.0, 90.0)
    } else {
        s.sourceColorHct.tone.coerceIn(30.0, 49.0)
    }
}

/** A wallpaper's seed: a pale yellow (tone 85), a navy (tone 25) and a mid green (tone 50). */
internal enum class Seed(val hue: Double, val chroma: Double, val tone: Double) {
    LIGHT(95.0, 40.0, 85.0),
    DARK(265.0, 40.0, 25.0),
    MID(145.0, 40.0, 50.0);

    val argb: Int get() = Hct.from(hue, chroma, tone).toInt()
}

/** One scheme the tests draw under: its name, its night, its Compose scheme. */
internal class NamedScheme(val name: String, val night: Boolean, val scheme: ColorScheme)

/** Every scheme of the tests: the app's baseline by day and night, then each seed, style and night under SPEC_2026. */
internal fun allSchemes(): List<NamedScheme> =
    listOf(NamedScheme("baseline_day", false, AppLightColors), NamedScheme("baseline_night", true, AppDarkColors)) +
        Seed.entries.flatMap { seed ->
            ThemeStyle.entries.flatMap { style ->
                listOf(false, true).map { night ->
                    NamedScheme(
                        "2026_${seed.name.lowercase()}_${style.name.lowercase()}_${if (night) "night" else "day"}",
                        night,
                        PhoneColorScheme(seed.argb, night, style).colorScheme
                    )
                }
            }
        }
