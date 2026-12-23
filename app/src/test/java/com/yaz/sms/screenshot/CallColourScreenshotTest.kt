package com.yaz.sms.screenshot

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot
import com.yaz.sms.feature.thread.CallButtons
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.feature.thread.CallChoices
import com.yaz.sms.ui.component.FloatingFrame
import com.yaz.sms.ui.component.FloatingTop
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTypography
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requests.md point 25 (the call green a full Material colour) on the wallpapers of two phones: the conversation's menu as
 * the thread's header holds it, CallButtons opened by a tap on its button, over the scheme Android's Material You makes of
 * a teal and of an orange wallpaper (SchemeTonalSpot, the system's default style), by day and by night. The menu is the
 * panes kit's GlassMenu, each row its icon then its words; Call's icon in rememberCustomColor(CallGreen), the custom colour
 * group harmonized with that primary. The menu is a Popup, a window of its own, so the picture is the window's
 * (captureScreenRoboImage). AppTheme takes its scheme from the system's wallpaper colours, which Robolectric does not
 * have, so the theme is AppTheme's MaterialExpressiveTheme with the seed's scheme and the app's typography.
 * Pictures: call_colour_{teal,orange}_phone_{light,dark}. Replaces ColourDraftScreenshotTest and
 * CallColourDraftScreenshotTest, whose "Today" and "Proposed" columns drew copies of the button.
 *
 * Ports:
 * https://raw.githubusercontent.com/android/nowinandroid/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureForDevice
 * (device name, spec, dark mode, RuntimeEnvironment.setQualifiers, setContent with LocalInspectionMode, the picture)
 * not ported: the accessibility checks (checkRoboAccessibility, ATF options), extractSpecs (the qualifiers are given whole),
 * DeviceConfigurationOverride (the scheme is passed to the theme directly), captureMultiDevice, captureMultiTheme,
 * generateDescription (one device here)
 * https://raw.githubusercontent.com/jordond/MaterialKolor/main/material-kolor-material3/src/commonMain/kotlin/com/materialkolor/material3/DynamicColorScheme.kt#toColorScheme
 * (the roles of a DynamicScheme read through MaterialDynamicColors into a Compose ColorScheme)
 * not ported: isAmoled and modifyColorScheme (no pure black here), rememberDynamicColorScheme and its overloads (the
 * scheme is built once per seed), the Fixed roles (left to their defaults)
 * https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/feature/thread/CallButtons.kt#CallButtons
 * (called as ThreadScreen calls it in the header of an encrypted chat with a contact: calls, Search, Silence, Vanishing)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class CallColourScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var pictures = 0

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    // DynamicColorScheme.kt#toColorScheme: the roles of the DynamicScheme, one by one.
    private fun DynamicScheme.toColorScheme(): ColorScheme {
        val colors = MaterialDynamicColors()
        fun role(c: com.materialkolor.dynamiccolor.DynamicColor) = Color(c.getArgb(this))
        return if (isDark) darkColorScheme(
            background = role(colors.background),
            error = role(colors.error),
            errorContainer = role(colors.errorContainer),
            inverseOnSurface = role(colors.inverseOnSurface),
            inversePrimary = role(colors.inversePrimary),
            inverseSurface = role(colors.inverseSurface),
            onBackground = role(colors.onBackground),
            onError = role(colors.onError),
            onErrorContainer = role(colors.onErrorContainer),
            onPrimary = role(colors.onPrimary),
            onPrimaryContainer = role(colors.onPrimaryContainer),
            onSecondary = role(colors.onSecondary),
            onSecondaryContainer = role(colors.onSecondaryContainer),
            onSurface = role(colors.onSurface),
            onSurfaceVariant = role(colors.onSurfaceVariant),
            onTertiary = role(colors.onTertiary),
            onTertiaryContainer = role(colors.onTertiaryContainer),
            outline = role(colors.outline),
            outlineVariant = role(colors.outlineVariant),
            primary = role(colors.primary),
            primaryContainer = role(colors.primaryContainer),
            scrim = role(colors.scrim),
            secondary = role(colors.secondary),
            secondaryContainer = role(colors.secondaryContainer),
            surface = role(colors.surface),
            surfaceTint = role(colors.surfaceTint),
            surfaceBright = role(colors.surfaceBright),
            surfaceDim = role(colors.surfaceDim),
            surfaceContainer = role(colors.surfaceContainer),
            surfaceContainerHigh = role(colors.surfaceContainerHigh),
            surfaceContainerHighest = role(colors.surfaceContainerHighest),
            surfaceContainerLow = role(colors.surfaceContainerLow),
            surfaceContainerLowest = role(colors.surfaceContainerLowest),
            surfaceVariant = role(colors.surfaceVariant),
            tertiary = role(colors.tertiary),
            tertiaryContainer = role(colors.tertiaryContainer)
        ) else lightColorScheme(
            background = role(colors.background),
            error = role(colors.error),
            errorContainer = role(colors.errorContainer),
            inverseOnSurface = role(colors.inverseOnSurface),
            inversePrimary = role(colors.inversePrimary),
            inverseSurface = role(colors.inverseSurface),
            onBackground = role(colors.onBackground),
            onError = role(colors.onError),
            onErrorContainer = role(colors.onErrorContainer),
            onPrimary = role(colors.onPrimary),
            onPrimaryContainer = role(colors.onPrimaryContainer),
            onSecondary = role(colors.onSecondary),
            onSecondaryContainer = role(colors.onSecondaryContainer),
            onSurface = role(colors.onSurface),
            onSurfaceVariant = role(colors.onSurfaceVariant),
            onTertiary = role(colors.onTertiary),
            onTertiaryContainer = role(colors.onTertiaryContainer),
            outline = role(colors.outline),
            outlineVariant = role(colors.outlineVariant),
            primary = role(colors.primary),
            primaryContainer = role(colors.primaryContainer),
            scrim = role(colors.scrim),
            secondary = role(colors.secondary),
            secondaryContainer = role(colors.secondaryContainer),
            surface = role(colors.surface),
            surfaceTint = role(colors.surfaceTint),
            surfaceBright = role(colors.surfaceBright),
            surfaceDim = role(colors.surfaceDim),
            surfaceContainer = role(colors.surfaceContainer),
            surfaceContainerHigh = role(colors.surfaceContainerHigh),
            surfaceContainerHighest = role(colors.surfaceContainerHighest),
            surfaceContainerLow = role(colors.surfaceContainerLow),
            surfaceContainerLowest = role(colors.surfaceContainerLowest),
            surfaceVariant = role(colors.surfaceVariant),
            tertiary = role(colors.tertiary),
            tertiaryContainer = role(colors.tertiaryContainer)
        )
    }

    private fun schemeOf(seed: Int, night: Boolean): ColorScheme =
        SchemeTonalSpot(Hct.fromInt(seed), night, 0.0).toColorScheme()

    // ScreenshotHelper.kt#captureForDevice: device name, spec, dark mode, qualifiers, content, then the menu opened by its
    // button's own OnClick action (a touch would leave a ripple off Compose's clock) and the window's picture.
    private fun captureForDevice(
        deviceName: String,
        deviceSpec: String,
        screenshotName: String,
        scheme: ColorScheme,
        darkMode: Boolean,
        body: @Composable () -> Unit
    ) {
        RuntimeEnvironment.setQualifiers(deviceSpec)
        // ScreenshotBase's key per picture: the menu opened in one picture would be restored open in the next.
        val picture = pictures++
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive(), typography = AppTypography) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        key(picture) {
                            Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) { body() }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onAllNodes(hasContentDescription("More") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val path = "src/test/screenshots/${screenshotName}.png"
        captureScreenRoboImage(path, roborazziOptions = options)
        checkScreen(path)
    }

    private fun capture(seedName: String, seed: Int) {
        listOf(false, true).forEach { night ->
            captureForDevice(
                deviceName = "phone",
                deviceSpec = "w411dp-h914dp-420dpi",
                screenshotName = "call_colour_${seedName}_phone_${if (night) "dark" else "light"}",
                scheme = schemeOf(seed, night),
                darkMode = night
            ) { Header() }
        }
    }

    // The thread's frame and top row, CallButtons at its end as ThreadScreen gives it for an encrypted chat with a contact.
    @Composable
    private fun Header() {
        FloatingFrame(
            bottom = 0.dp,
            top = {
                FloatingTop(
                    title = null,
                    trailing = {
                        CallButtons(
                            CallChoices(phone = {}, encrypted = {}, video = {}),
                            onAddContact = null,
                            onSearch = {},
                            silenced = false,
                            onSilence = {},
                            vanish = 2_419_200,
                            onVanish = {}
                        )
                    }
                )
            }
        ) { }
    }

    @Test fun teal() = capture("teal", 0xFF006A6A.toInt())

    @Test fun orange() = capture("orange", 0xFFE8710A.toInt())
}
