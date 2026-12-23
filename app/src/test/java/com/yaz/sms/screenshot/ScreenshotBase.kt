package com.yaz.sms.screenshot

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.sms.navigation.ReadableScroll
import com.yaz.sms.ui.checkScreen
import com.yaz.sms.ui.glass.LocalGlass
import com.yaz.sms.ui.glass.glassGround
import com.yaz.sms.ui.glass.rememberGlassLook
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Rule
import org.robolectric.RuntimeEnvironment

/**
 * What the screenshot tests of whole screens share: a screen drawn on a phone and a tablet, by day and by night, with
 * "Glass effects" off, at 200 % text and on a 360 dp phone, and right to left, compared with the pictures kept in
 * src/test/screenshots (the variants of Modules' ui-rules.md, 18). Ported from Frontr's ScreenshotBase
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#ScreenshotBase
 * itself written as this app's PersonPageScreenshotTest (Now in Android's captureForDevice: the qualifiers first, inspection
 * mode on, one picture each). The frame around the screen is AppSurface's (the theme, the quiet glass look and the ground),
 * which needs an activity's window bars, so it is rebuilt here without them, as Frontr's.
 * The right to left picture takes the qualifiers "ar-ldrtl-" before the phone's, as the suite's Launcher takes its own.
 * [window] takes the picture with Roborazzi's captureScreenRoboImage, which draws a dialog's window too (a dialog is a
 * window of its own: onRoot finds two roots), as Frontr's capture takes it
 * https://github.com/takahirom/roborazzi/blob/main/sample-android/src/test/java/com/github/takahirom/roborazzi/sample/WindowCaptureTest.kt#WindowCaptureTest
 * not ported: FIXED_NOW and fixedClock (a dialog test sets its own time zone when it shows a time)
 */
abstract class ScreenshotBase {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    // Now in Android's DefaultTestDevices, phone and tablet.
    private val devices = listOf(
        "phone" to "w411dp-h914dp-420dpi",
        "tablet" to "w1280dp-h800dp-320dpi"
    )

    private var pictures = 0

    private val options = RoborazziOptions(
        // Pixel-perfect, as Now in Android's DefaultRoborazziOptions: a word changed is a change.
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    // As captureForDevice: the qualifiers first, then the content set on the activity again; [interact] taps what the
    // picture should show opened, once the screen has settled. [plain] is Settings' "Glass effects" off, as AppSurface
    // passes settings.glass to rememberGlassLook: the look is null and every screen is stock Material 3 (Suite U19), drawn
    // on the phone only, as `<name>_plain_phone_*`. [rtl] draws the phone by day in Arabic, right to left, as `<name>_rtl_phone_light`.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#capture
    protected fun capture(
        name: String,
        interact: () -> Unit = {},
        window: Boolean = false,
        plain: Boolean = false,
        rtl: Boolean = false,
        body: @Composable () -> Unit
    ) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        try {
            (if (plain || rtl) devices.take(1) else devices).forEach { (device, qualifiers) ->
                RuntimeEnvironment.setQualifiers(if (rtl) "ar-ldrtl-$qualifiers" else qualifiers)
                (if (rtl) listOf(false) else listOf(false, true)).forEach { night ->
                    draw(night, plain, body)
                    interact()
                    val variant = if (plain) "_plain" else if (rtl) "_rtl" else ""
                    val path = "src/test/screenshots/${name}${variant}_${device}_${if (night) "dark" else "light"}.png"
                    if (window) {
                        captureScreenRoboImage(path, roborazziOptions = options)
                    } else {
                        compose.onRoot().captureRoboImage(path, roborazziOptions = options)
                    }
                    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/ScreenshotBase.kt#checkScreen
                    checkScreen(path)
                }
            }
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
        }
    }

    // Edge pictures, phone and day only: the screen at 200 % text and on a 360 dp phone. The font scale is set before the
    // content and put back after, as captureRoboImage does with its fontScale, and the device by qualifiers.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#captureEdge
    // [window] as capture's: a dialog's window drawn too (Frontr's AlertDraftScreenshotTest#captureEdgeWindow).
    protected fun captureEdge(name: String, interact: () -> Unit = {}, window: Boolean = false, body: @Composable () -> Unit) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            listOf(
                Triple("font200", "w411dp-h914dp-420dpi", 2f),
                Triple("narrow", "w360dp-h760dp-xhdpi", 1f)
            ).forEach { (edge, qualifiers, fontScale) ->
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
                draw(night = false, plain = false, body = body)
                interact()
                val path = "src/test/screenshots/${name}_edge_${edge}.png"
                if (window) {
                    captureScreenRoboImage(path, roborazziOptions = options)
                } else {
                    compose.onRoot().captureRoboImage(path, roborazziOptions = options)
                }
                // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/ScreenshotBase.kt#checkScreen
                checkScreen(path)
            }
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    // The frame both take: the theme, the app's quiet glass look (none when [plain]), the ground, the readable column of a wide
    // window as SmsApp wraps its routes, and a key per picture so a tap in one does not decide the next. Open to a test that
    // reads the screen in this frame under qualifiers of its own (WordsWholeTest's 360 dp phone at 200 %).
    protected fun draw(night: Boolean, plain: Boolean, body: @Composable () -> Unit) {
        val picture = pictures++
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = night, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, !plain, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        key(picture) {
                            Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                                ReadableScroll { body() }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }
}
