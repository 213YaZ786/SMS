package com.yaz.sms.screenshot

import android.Manifest
import android.app.Application
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.graphics.Bitmap
import com.yaz.sms.core.scene.PhotoLight
import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.di.appModule
import com.yaz.sms.feature.thread.PHOTO
import com.yaz.sms.feature.thread.ThreadScreen
import com.yaz.sms.feature.thread.pictureFile
import org.koin.core.context.GlobalContext
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Requests.md point 45: the composer with words in it, drawn by ThreadScreen itself over the conversation of
 * PageTopScreenshotTest's stores, on a phone and a tablet, by day and by night, with "Glass effects" off, right to left
 * (an Arabic draft), at 200 % text and on a 360 dp phone (ScreenshotBase):
 * - composer_words: over SMS, Send later's clock and Send;
 * - composer_words_chat: over the encrypted chat (the person's number proven in the app's own chat-links.json, as
 *   RichChat keeps it), Aa, the clock and Send;
 * - composer_styles_chat: the same after a tap on Aa, the four styles shown on MentionLine's row.
 *
 * Ports:
 * https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/PageTopScreenshotTest.kt#PageTopScreenshotTest
 * (the stores registered, the permissions, Koin with the app's module, FileProvider's roots forgotten, every variant)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the app's own starts the chat engine, none of the screen's business.
@Config(application = Application::class, sdk = [36])
class ComposerWordsScreenshotTest : ScreenshotBase() {

    @Before
    fun startStoresAndKoin() {
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Sms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, Telephony.Mms.CONTENT_URI.authority)
        Robolectric.setupContentProvider(PageTopScreenshotTest.Stores::class.java, ContactsContract.AUTHORITY)
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)
        forgetFileRoots()
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() {
        stopKoin()
        forgetFileRoots()
        File(compose.activity.filesDir, "chat-links.json").delete()
    }

    // PageTopScreenshotTest's forgetFileRoots: FileProvider's static roots of an earlier test's folder emptied.
    // https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
    private fun forgetFileRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as HashMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    // Every variant of one page: the four pictures, Glass effects off, right to left, then the two edges.
    private fun every(name: String, interact: () -> Unit, body: @Composable () -> Unit) {
        capture(name, interact = interact) { body() }
        capture(name, interact = interact, plain = true) { body() }
        capture(name, interact = interact, rtl = true) { body() }
        captureEdge(name, interact = interact) { body() }
    }

    // The page reads its stores off the main thread: the picture waits for the conversation, then frames pass to settle.
    private fun until(text: String): () -> Unit = {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    // The person's number proven for a chat, as RichChat's save() writes chat-links.json (key: the last nine digits),
    // before the screen asks Koin for RichChat, which reads the file once.
    private fun chatWithMarie() {
        File(compose.activity.filesDir, "chat-links.json").writeText(
            """{"612345678": {"phone": "$MARIE", "chatId": 7, "proven": true}}"""
        )
    }

    // The draft in the reader's language: French, or Arabic right to left.
    @Composable
    private fun Thread(french: String, arabic: String) {
        val words = if (LocalLayoutDirection.current == LayoutDirection.Rtl) arabic else french
        ThreadScreen(threadId = 2, address = MARIE, draft = words, onBack = {})
    }

    // The + tapped: the tiles' names over the conversation behind them, which every variant's contrast check reads. As
    // stylesInChat below taps Aa before its picture.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ComposerWordsScreenshotTest.kt#stylesInChat
    private val openTiles: () -> Unit = {
        until("devant la gare")()
        compose.onNode(hasContentDescription("Add a photo, a file or a contact") and hasClickAction()).performClick()
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    // https://github.com/213YaZ786/SMS/blob/main/app/src/test/java/com/yaz/sms/screenshot/ComposerWordsScreenshotTest.kt#words
    @Test
    fun tiles() = every("composer_tiles", interact = openTiles) {
        ThreadScreen(threadId = 2, address = MARIE, draft = "", onBack = {})
    }

    // The same over a photo chosen for the conversation (BackgroundSheet's PHOTO code and file, PictureGround): dark and
    // light blocks, the hardest ground for words. The photo's code made as Backgrounds.kt's own reading of a photo does.
    // https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/feature/thread/Backgrounds.kt
    @Test
    fun tilesOverAPhoto() {
        val photo = Bitmap.createBitmap(64, 128, Bitmap.Config.ARGB_8888)
        for (x in 0 until photo.width) for (y in 0 until photo.height) {
            photo.setPixel(x, y, if ((x / 8 + y / 8) % 2 == 0) android.graphics.Color.rgb(20, 40, 90) else android.graphics.Color.rgb(250, 230, 120))
        }
        pictureFile(compose.activity, 2).apply { parentFile?.mkdirs() }.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val pixels = IntArray(photo.width * photo.height)
        photo.getPixels(pixels, 0, photo.width, 0, 0, photo.width, photo.height)
        val code = PHOTO + PhotoLight.encode(PhotoLight.of(pixels, photo.width, photo.height))
        GlobalContext.get().get<SettingsStore>().update { it.copy(backgrounds = it.backgrounds + (2L to code)) }
        every("composer_tiles_photo", interact = openTiles) {
            ThreadScreen(threadId = 2, address = MARIE, draft = "", onBack = {})
        }
    }

    @Test
    fun words() = every("composer_words", interact = until("devant la gare")) {
        Thread("On arrive dans dix minutes", "سنصل بعد عشر دقائق")
    }

    @Test
    fun wordsInChat() {
        chatWithMarie()
        every("composer_words_chat", interact = until("devant la gare")) {
            Thread(LONG_FRENCH, LONG_ARABIC)
        }
    }

    @Test
    fun stylesInChat() {
        chatWithMarie()
        every("composer_styles_chat", interact = {
            until("devant la gare")()
            compose.onNode(hasContentDescription("Text styles") and hasClickAction()).performClick()
            repeat(30) { compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
        }) {
            Thread(LONG_FRENCH, LONG_ARABIC)
        }
    }
}

private const val MARIE = "+33612345678"
private const val LONG_FRENCH = "On arrive dans dix minutes, garde-nous deux places près de la fenêtre"
private const val LONG_ARABIC = "سنصل بعد عشر دقائق، احجز لنا مكانين قرب النافذة"
