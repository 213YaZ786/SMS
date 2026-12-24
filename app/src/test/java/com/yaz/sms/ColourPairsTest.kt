package com.yaz.sms

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamiccolor.ColorSpec.SpecVersion
import com.materialkolor.dynamiccolor.DynamicScheme.Platform
import com.materialkolor.hct.Hct
import com.yaz.sms.feature.thread.fadedInk
import com.yaz.sms.feature.thread.ownBubbleInk
import com.yaz.sms.feature.thread.ownBubbleTint
import com.yaz.sms.feature.thread.signOn
import com.yaz.sms.ui.component.LABEL_CONTRAST
import com.yaz.sms.ui.component.SIGN_CONTRAST
import com.yaz.sms.ui.component.calculateContrast
import com.yaz.sms.ui.component.groundSide
import com.yaz.sms.ui.component.readableOn
import com.yaz.sms.ui.component.readableOver
import com.yaz.sms.ui.component.washedGround
import androidx.compose.ui.graphics.toArgb
import com.yaz.sms.ui.glass.ContrastColorUtil
import com.yaz.sms.ui.glass.GlassLook
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.yaz.sms.ui.glass.glassLookOf
import com.yaz.sms.ui.theme.AppDarkColors
import com.yaz.sms.ui.theme.AppLightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every content colour SMS draws on a translucent accent wash, against the composite really under it (requests.md point
 * 59), under the app's baseline palette and the phone's SPEC_2026 schemes (PhoneSchemes): a label reaches 4.5:1, a sign
 * 3:1, in the app's quiet glass. "before" is the site's expression as it stood before the point. Dialer's ColourPairsTest
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/ColourPairsTest.kt#ColourPairsTest
 * not ported: oldAccentTint (point 59)
 * not ported: dialpadSignMonochromeNightBefore, dialpadSignLightSeedNightBefore (point 59)
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [36])
class ColourPairsTest {

    /** One pairing: where, the bar, the composite under it, the colour drawn now and the one drawn before the point. */
    private class Pairing(val site: String, val ratio: Double, val under: Color, val after: Color, val before: Color)

    private fun pairs(s: ColorScheme): List<Pairing> {
        val look: GlassLook = glassLookOf(s, quiet = true)
        val dark = look.dark
        val ground = look.ground
        val list = mutableListOf<Pairing>()

        // ThreadScreen.kt BubbleGlass: one's own bubble, its words, its time, its quote, its read tick and star.
        run {
            val under = washedGround(ground, look.halos.first().color, ownBubbleTint(dark, s))
            val ink = ownBubbleInk(look, s)
            val old = if (dark) s.onSurface else s.onPrimaryContainer
            list += Pairing("Own bubble words", LABEL_CONTRAST, under, ink, old)
            // Footer.kt MessageFooter: the ink at 0.66.
            list += Pairing("Own bubble time", LABEL_CONTRAST, under, fadedInk(ink, 0.66f, under), old.copy(alpha = 0.66f))
            // QuoteBlock.kt: the quoted words at 0.8 on the ink's 0.08.
            val quote = washedGround(under, ink.copy(alpha = 0.08f))
            list += Pairing("Own bubble quote", LABEL_CONTRAST, quote, fadedInk(ink, 0.8f, quote), old.copy(alpha = 0.8f))
            list += Pairing("Own bubble read tick and star", SIGN_CONTRAST, under, signOn(s.primary, ink, under), s.primary)
        }
        // SmsApp.kt MovableAction: the compose button's sign on the accent tinted glass.
        run {
            val under = washedGround(ground, look.accentTint)
            val today = if (dark) s.onSurface else s.onPrimaryContainer
            val other = if (dark) s.onPrimaryContainer else s.onSurface
            list += Pairing("Compose button sign", SIGN_CONTRAST, under, readableOver(under, today, other, SIGN_CONTRAST), s.onPrimaryContainer)
        }
        // ZoneSurface(accent = true): the zone's text over the accent wash, chosen where the ground's halos read worst
        // (haloGround), then held to its ratio on the bare ground; the kit's InksOnGroundTest reads it on every halo.
        run {
            val under = washedGround(ground, look.accentTint)
            val halo = washedGround(look.haloGround!!, look.accentTint)
            val words = if (dark) s.onSurface else groundSide(s.onSurface, s.onPrimaryContainer, true)
            val ink = Color(ContrastColorUtil.ensureTextContrast(words.toArgb(), halo.toArgb(), dark))
            list += Pairing("ZoneSurface accent text", LABEL_CONTRAST, under, ink, ink)
        }
        // FloatingPane.kt accent: the pane's text on the accent wash.
        run {
            val under = washedGround(ground, look.accentTint)
            val today = if (!dark) s.onPrimaryContainer else s.onSurface
            // The ink is chosen where the ground's halos read worst (haloGround), then held to its ratio on the bare ground.
            val halo = washedGround(look.haloGround!!, look.accentTint)
            val words = if (dark) s.onSurface else groundSide(s.onSurface, s.onPrimaryContainer, true)
            val ink = Color(ContrastColorUtil.ensureTextContrast(words.toArgb(), halo.toArgb(), dark))
            list += Pairing("FloatingPane accent text", LABEL_CONTRAST, under, ink, today)
        }
        // BoldButtons.kt BoldButton(filled): the floating tint, then the wash, the label.
        run {
            val wash = if (dark) groundSide(s.primaryContainer, s.onPrimaryContainer, true).copy(alpha = 0.45f) else look.accentTint.copy(alpha = 0.45f)
            val under = washedGround(ground, look.floatTint, wash)
            list += Pairing("BoldButton filled label", LABEL_CONTRAST, under, readableOver(under, s.onPrimaryContainer, s.onSurface, LABEL_CONTRAST), s.onPrimaryContainer)
        }
        // BoldButtons.kt BoldButton(tonal) and BoldIconButton: secondaryContainer washed.
        run {
            val under = washedGround(ground, s.secondaryContainer.copy(alpha = if (dark) 0.30f else 0.42f))
            list += Pairing("BoldButton tonal label", LABEL_CONTRAST, under, readableOver(under, s.onSecondaryContainer, s.onSurface, LABEL_CONTRAST), s.onSecondaryContainer)
        }
        // GlassSlider.kt: an active tick on the primary washed track.
        run {
            val under = washedGround(ground, look.zoneTint, s.primary.copy(alpha = 0.85f))
            val today = if (dark) s.onSurface else s.onPrimaryContainer
            list += Pairing("GlassSlider active tick", SIGN_CONTRAST, under, readableOver(under, today, s.onPrimary, SIGN_CONTRAST), today)
        }
        // ScreenBanner.kt BannerAction: the icon on the zone's glass.
        run {
            val under = washedGround(ground, look.zoneTint)
            list += Pairing("BannerAction sign", SIGN_CONTRAST, under, readableOver(under, s.primary, s.onSurface, SIGN_CONTRAST), s.primary)
        }
        // ScrollUpButton.kt FloatingRoundButton: the icon and its text on the floating tint.
        run {
            val under = washedGround(ground, look.floatTint)
            list += Pairing("FloatingRoundButton label", LABEL_CONTRAST, under, readableOver(under, s.primary, s.onSurface, LABEL_CONTRAST), s.primary)
        }
        return list
    }

    private fun ratio(color: Color, under: Color) = calculateContrast(color, under)

    /** The table of every pairing, before and after, per scheme; the bar held after the point by every one. */
    @Test
    fun everyPairingReachesItsRatio() {
        val failures = mutableListOf<String>()
        val table = StringBuilder("scheme | site | bar | before | after\n")
        for (named in allSchemes()) {
            for (p in pairs(named.scheme)) {
                val before = ratio(p.before, p.under)
                val after = ratio(p.after, p.under)
                table.append("${named.name} | ${p.site} | ${p.ratio} | ${"%.2f".format(before)} | ${"%.2f".format(after)}\n")
                if (after < p.ratio) failures += "${named.name}: ${p.site} ${"%.2f".format(after)} < ${p.ratio}"
            }
        }
        println(table)
        assertTrue("Pairings under their ratio:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /** The fault seen: words on one's own bubble drawn with the container's role fall under 4.5:1 under some style. */
    @Test
    fun ownBubbleWordsBefore() {
        val seen = allSchemes().filter { named ->
            val s = named.scheme
            val look = glassLookOf(s, quiet = true)
            val under = washedGround(look.ground, look.halos.first().color, ownBubbleTint(look.dark, s))
            ratio(if (look.dark) s.onSurface else s.onPrimaryContainer, under) < LABEL_CONTRAST
        }
        println("Own bubble words under 4.5:1 before: " + seen.joinToString { it.name })
        assertTrue("the fault is seen", seen.isNotEmpty())
    }

    /**
     * On the app's baseline palette one's own bubble keeps the colour it drew before, but where that one does not reach
     * a label's 4.5:1 over the ground's halo (the change is then the fix), as Dialer's test reads it.
     * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/ColourPairsTest.kt#baselineKeepsEveryColour
     */
    @Test
    fun baselineKeepsEveryColour() {
        for (s in listOf(AppLightColors, AppDarkColors)) {
            val look = glassLookOf(s, quiet = true)
            val p = pairs(s).first { it.site == "Own bubble words" }
            assertEquals(if (look.dark) s.onSurface else s.onPrimaryContainer, p.before)
            if (p.before == p.after) continue
            val before = ratio(p.before, p.under)
            assertTrue("${p.site} moved on the baseline while it held %.2f".format(before), before < LABEL_CONTRAST)
            println("Moved on the baseline (dark = ${look.dark}): ${p.site} %.2f -> %.2f".format(before, ratio(p.after, p.under)))
        }
    }

    /** MaterialKolor's SPEC_2026 primaryContainer is the spec's (ColorSpec2026#primaryContainer, PhoneSchemes.kt). */
    @Test
    fun schemesAreTheSpecs() {
        for (seed in Seed.entries) for (style in ThemeStyle.entries) for (night in listOf(false, true)) {
            val scheme = PhoneColorScheme(seed.argb, night, style).mMaterialScheme
            val tone = Hct.fromInt(scheme.primaryContainer).tone
            assertEquals("$style", maybeFallbackSpecVersion(SpecVersion.SPEC_2026, style.variant, Platform.PHONE), scheme.specVersion)
            if (style == ThemeStyle.CMF) assertEquals("$seed $style night=$night", primaryContainer(scheme), tone, 1.0)
        }
        assertEquals(ThemeStyle.MONOCHROMATIC, fetchThemeStyleFromSetting("MONOCHROMATIC"))
        assertEquals(ThemeStyle.TONAL_SPOT, fetchThemeStyleFromSetting("CONTENT"))
    }
}
