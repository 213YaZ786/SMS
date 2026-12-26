package com.yaz.sms.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ink on a wash of the glass (the user, 2026-12-26: the add button's icon and the dock's chosen one invisible by
 * day). A container's `on` role (onPrimaryContainer, onSecondaryContainer, onTertiaryContainer) is made for its
 * container drawn opaque; on the phone's own day scheme it is white, and the glass's accent wash stays pale. In a file
 * that paints the glass (accentTint, glassFloating, glassZone, chosenWash, a pane with accent), such a colour read raw
 * fails, unless it goes through readableOver or chosenTint (groundSide too, which gives a wash), sits in the branch
 * where there is no glass, or stands beside its own opaque container in the same call.
 * Read as MotionOnSchemeTest reads the sources: the comments and strings left out, what each read lies in looked at.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/ui/MotionOnSchemeTest.kt#offScheme
 * not ported: offScheme's specs, staggers and scales (in shared/checks/test/ui/MotionOnSchemeTest.kt.tpl#offScheme)
 * What is right for another reason is named with it: the kits' files in [kitKept], the app's own in
 * app/src/test/resources/ink-kept.txt (none without the file).
 */
class InkOnGlassTest {

    private val main = File("src/main/java")
    private val pkg = "com.yaz.sms".replace('.', '/') + "/"

    private val files = main.walkTopDown().filter { it.extension == "kt" }.sortedBy { it.path }.toList()

    private fun name(file: File) = file.relativeTo(main).invariantSeparatorsPath.removePrefix(pkg)

    /** An ink kept raw: the file it is in, a part of its line, why, and from whom. */
    private data class Kept(val file: String, val part: String, val reason: String, val source: String)

    // The kits' own; an entry for a file the app does not have is ignored.
    private val kitKept = listOf(
        Kept("ui/component/GlassMenu.kt", "if (selected)", "a chosen row draws its own opaque primaryContainer", "https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#SelectableDropdownMenuItem"),
        Kept("ui/component/GlassMenu.kt", "if (checked)", "a chosen row draws its own opaque primaryContainer", "https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#SelectableDropdownMenuItem"),
        Kept("ui/component/PillMenu.kt", "isSelected ->", "a chosen row draws its own opaque primaryContainer", "https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#SelectableDropdownMenuItem"),
        Kept("ui/component/GlassVideo.kt", "if (accent)", "over a film, on primaryContainer itself at 90 %", "https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/ColorScheme.kt#contentColorFor")
    )

    private val paint = Regex("\\b(?:accentTint|glassFloating|glassZone|chosenWash)\\b")
    private val accented = Regex("\\b(?:ZoneSurface|FloatingPane|FloatingSurface)\\s*(\\()")
    private val ink = Regex("\\.on(Primary|Secondary|Tertiary)Container\\b")
    private val read = Regex("\\b(?:readableOver|chosenTint|groundSide)\\s*(\\()")
    private val reader = MotionOnSchemeTest()

    // A value that says whether there is glass: LocalGlass.current, look, glass, backdrop.
    private val glassy = "(?:\\w+\\.)*\\w*(?:[gG]lass|[lL]ook|[bB]ackdrop)\\w*(?:\\.current)?"
    private val none = Regex("$glassy\\s*==\\s*null|!\\s*$glassy")
    private val some = Regex("$glassy\\s*!=\\s*null|$glassy")
    private val choice = Regex("\\bif\\s*(\\()")
    private val choices = Regex("\\bwhen\\s*(\\{)")
    private val elvis = Regex("$glassy\\s*\\?\\.[\\w.]+\\s*\\?:")
    private val onward = Regex("\\s*(?:else\\b|\\?|\\.|&&|\\|\\|)")

    /** One ink off the rule: its line and what the line says. */
    private data class Found(val line: Int, val call: String) {
        override fun toString() = "$line: ${call.take(140)}"
    }

    /** True when [condition] holds only without glass, false when it fails only without glass, null when it tells neither. */
    private fun glassless(condition: String): Boolean? {
        val parts = condition.split("&&").map { it.trim().removeSurrounding("(", ")").trim() }
        if (parts.any { part -> part.split("||").all { none.matches(it.trim()) } }) return true
        if (parts.all { some.matches(it) }) return false
        return null
    }

    private fun word(text: String, at: Int, word: String) = text.startsWith(word, at) &&
        (at == 0 || !text[at - 1].isJavaIdentifierPart()) && (at + word.length >= text.length || !text[at + word.length].isJavaIdentifierPart())

    /** The branch that starts at [from]: a block, or an expression up to its end or its own else. */
    private fun expression(text: String, from: Int): IntRange {
        val start = (from until text.length).firstOrNull { !text[it].isWhitespace() } ?: return from until from
        if (text[start] == '{') return start..start + reader.inside(text, start).length + 1
        var depth = 0
        var ifs = 0
        var i = start
        while (i < text.length) {
            val c = text[i]
            if (c in ")]}") {
                if (depth == 0) break
                depth--
            }
            if (depth == 0) {
                if (c == ',' || c == ';') break
                if (c == '\n' && !onward.matchesAt(text, i)) break
                if (word(text, i, "if")) ifs++
                if (word(text, i, "else")) {
                    if (ifs == 0) break
                    ifs--
                }
            }
            if (c in "([{") depth++
            i++
        }
        return start until i
    }

    /** Where there is no glass: the side of an if, a when or an elvis taken when the glass is off. */
    private fun bare(text: String): List<IntRange> {
        val sides = mutableListOf<IntRange>()
        choice.findAll(text).forEach { m ->
            val open = m.groups[1]!!.range.first
            val condition = reader.inside(text, open)
            val off = glassless(condition) ?: return@forEach
            val then = expression(text, open + condition.length + 2)
            if (off) sides += then
            else Regex("\\s*else\\b").matchAt(text, then.last + 1)?.let { sides += expression(text, it.range.last + 1) }
        }
        choices.findAll(text).forEach { m ->
            val open = m.groups[1]!!.range.first
            val end = open + reader.inside(text, open).length + 1
            var at = open + 1
            // Past a branch taken whenever there is glass, the ones after it are without.
            var past = false
            while (true) {
                val arrow = text.indexOf("->", at)
                if (arrow < 0 || arrow >= end) break
                val off = glassless(text.substring(at, arrow).trim())
                val branch = expression(text, arrow + 2)
                if (off == true || past) sides += branch
                if (off == false) past = true
                at = maxOf(branch.last + 1, arrow + 2)
            }
        }
        elvis.findAll(text).forEach { sides += expression(text, it.range.last + 1) }
        return sides
    }

    /** The bracket that holds [at], or -1. */
    private fun around(text: String, at: Int): Int {
        var depth = 0
        for (i in at - 1 downTo 0) {
            if (text[i] in ")]}") depth++
            if (text[i] in "([{") {
                if (depth == 0) return i
                depth--
            }
        }
        return -1
    }

    /** Each container's `on` colour of [source] drawn raw where the glass is painted. */
    private fun offScheme(source: String): List<Found> {
        val text = reader.code(source)
        val painted = paint.containsMatchIn(text) || accented.findAll(text).any {
            Regex("\\baccent\\s*=").containsMatchIn(reader.inside(text, it.range.last))
        }
        if (!painted) return emptyList()
        val reads = read.findAll(text).map { it.range.last..it.range.last + reader.inside(text, it.range.last).length + 1 }.toList()
        val fine = reads + bare(text)

        // Beside its own container, opaque, in the same call: Material's contentColorFor.
        fun paired(m: MatchResult): Boolean {
            val open = around(text, m.range.first)
            return open >= 0 && text[open] == '(' &&
                Regex("\\.${m.groupValues[1].lowercase()}Container\\b(?!\\s*\\.copy)").containsMatchIn(reader.inside(text, open))
        }

        // Kept in a val that only readableOver reads, as MotionOnSchemeTest's boundSpec.
        fun bound(m: MatchResult): Boolean {
            val start = text.lastIndexOf('\n', m.range.first) + 1
            val held = Regex("\\bval\\s+(\\w+)[^=\\n]*=").find(text.substring(start, m.range.first))?.groupValues?.get(1) ?: return false
            val from = text.indexOf('\n', m.range.last).let { if (it < 0) text.length else it }
            val block = around(text, start)
            val to = if (block < 0) text.length else block + reader.inside(text, block).length + 1
            val uses = Regex("\\b$held\\b(?!\\s*=[^=])").findAll(text).map { it.range.first }.filter { it in from until to }.toList()
            return uses.isNotEmpty() && uses.all { use -> reads.any { use in it } }
        }

        return ink.findAll(text).filterNot { m -> fine.any { m.range.first in it } || paired(m) || bound(m) }.map { m ->
            val start = text.lastIndexOf('\n', m.range.first) + 1
            val end = text.indexOf('\n', m.range.last).let { if (it < 0) text.length else it }
            Found(text.substring(0, m.range.first).count { it == '\n' } + 1, text.substring(start, end).trim())
        }.toList()
    }

    // The app's own kept inks, "file | part of the line | reason | https source, or the user and a date" each line.
    // A line without all four fails the test rather than blind the check.
    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/ui/MotionOnSchemeTest.kt#appKept
    private fun appKept(text: String): List<Kept> = text.lines().mapIndexedNotNull { index, line ->
        if (line.isBlank() || line.trimStart().startsWith("#")) return@mapIndexedNotNull null
        fun refused(why: String): Nothing = throw AssertionError("ink-kept.txt line ${index + 1}, $why: $line")
        val parts = line.split("|").map { it.trim() }
        if (parts.size != 4 || parts.any { it.isEmpty() }) refused("malformed")
        val (file, part, reason, source) = parts
        if (!Regex("https://\\S+|the user, \\d{4}-\\d{2}-\\d{2}").matches(source)) refused("no source")
        Kept(file, part, reason, source)
    }

    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/ui/MotionOnSchemeTest.kt#covers
    private fun Kept.covers(name: String, found: Found) = file == name && part in found.call

    // The check itself first: the two faults of 2026-12-26 and their like are found, what reads on its ground is let by.
    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/ui/MotionOnSchemeTest.kt#theCheckFindsADefaultAndPassesTheScheme
    @Test
    fun theCheckFindsADefaultAndPassesTheScheme() {
        val raw = """
            Box(modifier = when {
                look != null && backdrop != null -> base.glassFloating(backdrop, CircleShape, look, tint = look.accentTint)
                else -> base.background(scheme.primaryContainer)
            }) {
                Icon(AppIcons.PersonAdd, contentDescription = null, tint = scheme.onPrimaryContainer)
            }
            Icon(icon, null, tint = if (on) { if (glass != null) scheme.onPrimaryContainer else scheme.onSecondaryContainer } else scheme.onSurface)
            val content = if (accent) scheme.onTertiaryContainer else scheme.onSurface
            FloatingSurface(accent = on) { Icon(icon, null, tint = when { !on -> scheme.onSurface; else -> scheme.onPrimaryContainer }) }
            ZoneSurface(shape, color = scheme.secondaryContainer) { Text(words, color = scheme.onSecondaryContainer) }
            Surface(color = scheme.primaryContainer.copy(alpha = 0.4f), contentColor = scheme.onPrimaryContainer) { }
        """.trimIndent()
        assertEquals(listOf(5, 7, 8, 9, 10, 11), offScheme(raw).map { it.line })
        val fine = """
            Modifier.glassZone(shape, look) // tint = scheme.onPrimaryContainer
            val sign = if (look != null && backdrop != null) {
                readableOver(washedGround(look.ground, look.accentTint), scheme.onPrimaryContainer, scheme.onSurface, SIGN_CONTRAST)
            } else {
                scheme.onPrimaryContainer
            }
            val chosen = if (!glass) scheme.onSecondaryContainer else chosenTint(look, scheme)
            val tint = when {
                !on -> scheme.onSurface
                glass != null -> chosenTint(glass, scheme)
                else -> scheme.onSecondaryContainer
            }
            val lone = when {
                look == null || backdrop == null -> scheme.onPrimaryContainer
                else -> chosenTint(look, scheme)
            }
            val words = look?.headingTint ?: scheme.onTertiaryContainer
            val mark = SpanStyle(background = scheme.tertiaryContainer, color = scheme.onTertiaryContainer)
            val halo = groundSide(scheme.primaryContainer, scheme.onPrimaryContainer, dark)
            fun ink(): Color {
                val foreground = if (look.dark) scheme.onSurface else scheme.onPrimaryContainer
                return readableOver(background, foreground, other, LABEL_CONTRAST)
            }
        """.trimIndent()
        assertEquals(emptyList<String>(), offScheme(fine).map { it.toString() })
        // A file that paints no glass keeps its containers and their inks.
        assertEquals(0, offScheme("Box(Modifier.background(scheme.primaryContainer)) { Icon(icon, null, tint = scheme.onPrimaryContainer) }").size)
        assertEquals(1, offScheme("ZoneSurface(accent = true) { Icon(icon, null, tint = scheme.onPrimaryContainer) }").size)
    }

    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/ui/MotionOnSchemeTest.kt#aKeptLineNeedsItsSource
    @Test
    fun aKeptLineNeedsItsSource() {
        assertEquals(1, appKept("# a note\n\na.kt | part | why | https://example.org/a\n").size)
        assertEquals(1, appKept("a.kt | part | why | the user, 2026-12-26").size)
        assertThrows(AssertionError::class.java) { appKept("a.kt | part | why") }
        assertThrows(AssertionError::class.java) { appKept("a.kt | part | why | because") }
    }

    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/ui/MotionOnSchemeTest.kt#theNamedScreensMoveOnTheScheme
    @Test
    fun everyInkOnTheGlassIsRead() {
        assertTrue("the sources are read", files.size > 20)
        val own = appKept(
            InkOnGlassTest::class.java.classLoader?.getResourceAsStream("ink-kept.txt")
                ?.use { it.bufferedReader().readText() } ?: ""
        )
        val used = mutableSetOf<Kept>()
        val off = files.flatMap { file ->
            val name = name(file)
            offScheme(file.readText()).filter { found ->
                val mine = own.filter { it.covers(name, found) }
                used += mine
                mine.isEmpty() && kitKept.none { it.covers(name, found) }
            }.map { "$name:$it" }
        }
        val stale = (own - used).map { "ink-kept.txt matches no ink: ${it.file} | ${it.part}" }
        val wrong = off + stale
        assertTrue("a container's raw ink on the glass, not read by chosenTint:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }
}
