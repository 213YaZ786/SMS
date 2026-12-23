package com.yaz.sms

// Left-handed (requests.md point 74): SMS's own buttons read on the screen, the setting on and off. Positions read from the
// semantics' bounds, as MovableActionTest reads the compose button's.
// https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/navigation/MovableActionTest.kt
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.sms.feature.conversations.MenuItemImpl
import com.yaz.sms.feature.conversations.SelectionBar
import com.yaz.sms.navigation.MovableAction
import com.yaz.sms.ui.component.LocalLeftHanded
import com.yaz.sms.ui.icon.AppIcons
import com.yaz.sms.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class LeftHandedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val leftHanded = mutableStateOf(false)

    // SendLaterPlaceTest's forgetFileRoots: the composer's camera file is kept by FileProvider for this test's folder only.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/feature/thread/SendLaterPlaceTest.kt#forgetFileRoots
    @org.junit.After
    fun forgetFileRoots() {
        val cache = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalLeftHanded provides leftHanded.value) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun centre(label: String): Float =
        compose.onNode(hasContentDescription(label)).fetchSemanticsNode().boundsInRoot.center.x

    private val middle: Float get() = compose.activity.window.decorView.width / 2f

    @Test
    fun theComposeButtonStartsOnTheThumbsSide() {
        show { MovableAction(AppIcons.NewChat, "New message", snapFraction = null, onSnapFraction = {}, onClick = {}) }
        assertTrue(centre("New message") > middle)
        leftHanded.value = true
        compose.waitForIdle()
        assertTrue(centre("New message") < middle)
    }

    // Composer alone, as MovableActionTest draws its button: the words typed, so Send shows.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/navigation/MovableActionTest.kt
    @Test
    fun theComposerPutsSendOnTheLeftAndThePlusOnTheRight() {
        show {
            com.yaz.sms.feature.thread.Composer(
                initial = "Hello", quote = null, onClearQuote = {}, modifier = Modifier,
                tiles = com.yaz.sms.feature.thread.AttachTilesState(), onSend = { _, _, _ -> false }
            )
        }
        val plus = "Add a photo, a file or a contact"
        assertTrue(centre("Send") > centre(plus))
        leftHanded.value = true
        compose.waitForIdle()
        assertTrue(centre("Send") < centre(plus))
    }

    @Test
    fun theSelectionPillIsLaidTheOtherWayRound() {
        show {
            SelectionBar(2, listOf(MenuItemImpl(AppIcons.Delete, "Move to trash", requiresActionButton = true, onMenuItemClick = {}))) {}
        }
        assertTrue(centre("Leave the selection") < centre("Move to trash"))
        leftHanded.value = true
        compose.waitForIdle()
        assertTrue(centre("Leave the selection") > centre("Move to trash"))
    }
}
