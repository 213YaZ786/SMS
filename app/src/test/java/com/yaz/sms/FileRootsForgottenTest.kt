package com.yaz.sms

import com.yaz.sms.ui.MotionOnSchemeTest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FileProvider keeps each authority's roots in a static map (sCache, filled by getPathStrategy), made from the data folder
 * of the test that asked: the next test of the same process fails on it. Every class of app/src/test that gets there
 * (Composer or ThreadScreen drawn, an activity that draws them started, a message given to MmsTransport, getUriForFile)
 * empties the map in an @After, as SendLaterPlaceTest's forgetFileRoots.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/content/FileProvider.java#getPathStrategy
 * Read as MotionOnSchemeTest reads the sources: each call taken by its name in the code, comments and strings left out.
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/ui/MotionOnSchemeTest.kt#offScheme
 * not ported: offScheme's specs, staggers and scales (in shared/checks/test/ui/MotionOnSchemeTest.kt.tpl#offScheme)
 */
class FileRootsForgottenTest {

    private val main = File("src/test/java")
    private val pkg = "com.yaz.sms".replace('.', '/') + "/"

    private val files = main.walkTopDown().filter { it.extension == "kt" }.sortedBy { it.path }.toList()

    private fun name(file: File) = file.relativeTo(main).invariantSeparatorsPath.removePrefix(pkg)

    private val call = Regex(
        "\\b(?:(?:Composer|ThreadScreen|getUriForFile|MmsTransport\\.(?:send|downloadStored))\\s*\\(|" +
            "(?:buildActivity|setClass)\\s*\\([^)]*\\b(?:BubbleActivity|MainActivity)\\b)"
    )
    private val declaration = Regex("((?:@[\\w.]+\\s+)*)(?:private\\s+)?fun\\s+(\\w+)\\(\\)\\s*\\{")
    private val reader = MotionOnSchemeTest()

    /** One call off the rule: its line and its name. */
    private data class Found(val line: Int, val call: String) {
        override fun toString() = "$line: ${call.take(100)}"
    }

    /** Each call of [source] that fills the map, when no @After of its own empties it. */
    private fun offScheme(source: String): List<Found> {
        // The field's name is a string, which the reader empties: kept as a word.
        val text = reader.code(source.replace("\"sCache\"", "sCache"))
        fun line(at: Int) = text.substring(0, at).count { it == '\n' } + 1
        val held = declaration.findAll(text).map { m ->
            Triple(m.groupValues[1], m.groupValues[2], reader.inside(text, m.range.last))
        }.toList()
        val forgets = held.filter { "sCache" in it.third }.map { it.second }
        val fine = held.any { (annotations, name, body) ->
            Regex("\\bAfter\\b").containsMatchIn(annotations) &&
                (name in forgets || forgets.any { Regex("\\b$it\\(\\)").containsMatchIn(body) })
        }
        if (fine) return emptyList()
        return call.findAll(text).map { m -> Found(line(m.range.first), m.value) }.toList()
    }

    // The check itself first: a map left filled is found, one emptied after and what never fills it are let by.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/ui/MotionOnSchemeTest.kt#theCheckFindsADefaultAndPassesTheScheme
    @Test
    fun theCheckFindsADefaultAndPassesTheScheme() {
        val forget = "fun forgetFileRoots() { FileProvider::class.java.getDeclaredField(\"sCache\") }"
        val before = """
            private $forget
            @Before
            fun startKoin() { forgetFileRoots() }
            @After
            fun stopKoinAgain() { stopKoin() }
            fun show() { Composer(initial = "") }
        """.trimIndent()
        assertEquals(listOf("Composer("), offScheme(before).map { it.call })
        val never = """
            // @After $forget
            fun show() { ThreadScreen(threadId = 2) }
            val bubble = Robolectric.buildActivity(BubbleActivity::class.java, Intent()).setup()
            val sent = MmsTransport.send(context, listOf("1"))
        """.trimIndent()
        assertEquals(
            listOf("ThreadScreen(", "buildActivity(BubbleActivity", "MmsTransport.send("),
            offScheme(never).map { it.call }
        )
        val after = """
            @After
            fun stopKoinAgain() { stopKoin(); forgetFileRoots() }
            private $forget
            fun show() { Composer(initial = "") }
        """.trimIndent()
        assertEquals(emptyList<String>(), offScheme(after).map { it.call })
        val itself = """
            @Before
            @org.junit.After
            $forget
            fun show() { ThreadScreen(threadId = 2) }
        """.trimIndent()
        assertEquals(emptyList<String>(), offScheme(itself).map { it.call })
        val fine = """
            // Composer(initial = "")
            val words = "ThreadScreen(threadId = 2)"
            val reason = MmsTransport.getFailureReason(0, 0, 0)
            val launcher = ComponentName(context, MainActivity::class.java)
        """.trimIndent()
        assertEquals(emptyList<String>(), offScheme(fine).map { it.call })
    }

    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/ui/MotionOnSchemeTest.kt#theNamedScreensMoveOnTheScheme
    @Test
    fun everyTestThatFillsTheFileRootsForgetsThem() {
        assertTrue("the sources are read", files.size > 20)
        val wrong = files.flatMap { file ->
            val name = name(file)
            offScheme(file.readText()).map { "$name:$it" }
        }
        assertTrue("FileProvider's sCache left filled for the next test:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }
}
