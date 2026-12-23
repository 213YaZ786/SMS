package com.yaz.sms

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requests.md point 55 (ui-rules 16): every animation of the screens the point names runs on the theme's
 * MotionScheme (MaterialExpressiveTheme's MotionScheme.expressive()), never on a library default or a hand-set curve:
 * a size or a move on a spatial spec, a fade or a colour on an effects spec.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
 * Read as androidx's animation lint reads a file (ArcAnimationSpecTypeDetector's visitCallExpression: each call taken
 * by its name, then its arguments looked at, a report for each one off the rule), here on the source's text: each call
 * of Compose's animation API in those files (the animate* functions, Crossfade, AnimatedContent and its SizeTransform,
 * AnimatedVisibility, the enter and exit transitions), the comments and the strings left out, must name one of the
 * scheme's six specs; AnimatedVisibility gives its enter and exit, AnimatedContent its transitionSpec with a
 * SizeTransform. A tween, spring or keyframes written by hand fails.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/animation/animation-core-lint/src/main/java/androidx/compose/animation/core/lint/ArcAnimationSpecTypeDetector.kt#ArcAnimationSpecTypeDetector
 * Point 78: every main source file is read, but the kits' (ui/component, ui/glass, ui/effects, ui/icon, ui/theme),
 * which are Modules' files, checked and changed there. What stays off the scheme is named in [kept], with its reason.
 */
class MotionOnSchemeTest {

    private val main = File("src/main/java/com/yaz/sms")

    private val files = main.walkTopDown()
        .filter { it.extension == "kt" && !it.relativeTo(main).invariantSeparatorsPath.startsWith("ui/") }
        .sortedBy { it.path }.toList()

    /** A call kept off the scheme: the file it is in ("*" any), a part of its name and arguments, and why. */
    private val kept = listOf(
        Triple("feature/thread/Voice.kt", "1200", "the dots' loop while a voice message is written out: the scheme's specs are finite"),
        Triple("feature/thread/ThreadScreen.kt", "p.remaining()", "a countdown: the ring runs for the time left before sending"),
        Triple("feature/thread/ThreadScreen.kt", "Effects.Effect.GENTLE", "a message effect's own timeline, its length is the effect"),
        Triple("feature/thread/ConversationTools.kt", "Effects.Effect.GENTLE", "a message effect's own timeline, its length is the effect"),
        Triple("feature/thread/BigEmojiView.kt", "1900", "a big emoji's own timeline, its length is the effect"),
        Triple("feature/thread/BigEmojiView.kt", "900", "a big emoji's own timeline, its length is the effect"),
        Triple("feature/conversations/ConversationsScreen.kt", "animateToMode(", "androidx's action mode's own durations (WindowDecorActionBar)"),
        Triple("feature/conversations/ConversationsScreen.kt", "FADE_IN_DURATION_MS", "androidx's action mode's own durations (WindowDecorActionBar)"),
        Triple("feature/conversations/ConversationsScreen.kt", "FADE_OUT_DURATION_MS", "androidx's action mode's own durations (WindowDecorActionBar)"),
        Triple("feature/conversations/ConversationsScreen.kt", "toActionMode", "androidx's action mode's own durations (WindowDecorActionBar)"),
        Triple("*", "animateScrollToItem(", "a list's scroll: LazyListState takes no spec"),
        Triple("*", "animateScrollToBottom(", "a list's scroll, run by animateScrollToBottom's own spring"),
        Triple("feature/thread/ThreadScreen.kt", "Spring.StiffnessMediumLow", "a list's scroll to the newest message: not a composable, no theme to read there")
    )

    private val call = Regex(
        "\\b(animate[A-Z]\\w*|Crossfade|AnimatedContent|AnimatedVisibility|SizeTransform|fadeIn|fadeOut|scaleIn|scaleOut|" +
            "expandIn|expandVertically|expandHorizontally|shrinkOut|shrinkVertically|shrinkHorizontally|" +
            "slideIn|slideOut|slideInVertically|slideOutVertically|slideInHorizontally|slideOutHorizontally|" +
            "tween|spring|keyframes)\\s*([({])"
    )
    private val schemeSpec = Regex("\\b(fast|default|slow)(Spatial|Effects)Spec\\b")
    private val declaration = Regex("\\bfun\\s+(?:[\\w.<>]+\\.)?$")

    /** The code of a Kotlin file with its comments blanked (nested block comments too) and its strings emptied. */
    private fun code(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        while (i < source.length) {
            val c = source[i]
            when {
                source.startsWith("//", i) -> {
                    while (i < source.length && source[i] != '\n') i++
                }
                source.startsWith("/*", i) -> {
                    var depth = 0
                    while (i < source.length) {
                        if (source.startsWith("/*", i)) { depth++; i += 2; continue }
                        if (source.startsWith("*/", i)) { depth--; i += 2; if (depth == 0) break; continue }
                        if (source[i] == '\n') out.append('\n')
                        i++
                    }
                }
                source.startsWith("\"\"\"", i) -> {
                    val end = source.indexOf("\"\"\"", i + 3).let { if (it < 0) source.length else it + 3 }
                    source.substring(i, end).forEach { if (it == '\n') out.append('\n') }
                    out.append("\"\"")
                    i = end
                }
                c == '"' -> {
                    i++
                    while (i < source.length && source[i] != '"' && source[i] != '\n') i += if (source[i] == '\\') 2 else 1
                    out.append("\"\"")
                    i++
                }
                c == '\'' && i + 2 < source.length && (source[i + 2] == '\'' || source[i + 1] == '\\') -> {
                    // 'a', or an escape: '\'' and '\n' close after the escaped character.
                    val from = if (source[i + 1] == '\\') i + 3 else i + 2
                    val end = source.indexOf('\'', from).let { if (it < 0) source.length else it + 1 }
                    out.append("' '")
                    i = end
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /** What lies between the opening bracket at [open] and its match, of the same kind. */
    private fun inside(code: String, open: Int): String {
        val left = code[open]
        val right = if (left == '(') ')' else '}'
        var depth = 0
        for (i in open until code.length) {
            if (code[i] == left) depth++
            if (code[i] == right) {
                depth--
                if (depth == 0) return code.substring(open + 1, i)
            }
        }
        return code.substring(open + 1)
    }

    /** Each animation call of [source] left off the theme's scheme, as "line: name(arguments)". */
    private fun offScheme(source: String, file: String = ""): List<String> {
        val text = code(source)
        return call.findAll(text).mapNotNull { m ->
            val name = m.groupValues[1]
            val bracket = m.groups[2]!!.range.first
            val lineStart = text.lastIndexOf('\n', m.range.first) + 1
            // A declaration of the app's own (fun LazyListState.animateScrollToBottom()) is no call.
            if (declaration.containsMatchIn(text.substring(lineStart, m.range.first))) return@mapNotNull null
            // Only SizeTransform is written with its lambda alone (SizeTransform { _, _ -> spec }).
            if (text[bracket] == '{' && name != "SizeTransform") return@mapNotNull null
            val args = inside(text, bracket)
            val fine = when (name) {
                "tween", "spring", "keyframes" -> false
                "AnimatedVisibility" -> Regex("\\benter\\s*=").containsMatchIn(args) && Regex("\\bexit\\s*=").containsMatchIn(args)
                "AnimatedContent" -> "transitionSpec" in args && "SizeTransform" in args
                else -> schemeSpec.containsMatchIn(args)
            }
            if (fine || kept.any { (of, part, _) -> (of == "*" || of == file) && part in "$name($args)" }) null
            else "${text.substring(0, m.range.first).count { it == '\n' } + 1}: $name(${args.trim().take(80)})"
        }.toList()
    }

    // The check itself first: it finds each default and hand-set curve, and lets the scheme's specs, comments and strings by.
    @Test
    fun theCheckFindsADefaultAndPassesTheScheme() {
        val defaults = """
            val veil by animateFloatAsState(if (open) 0.35f else 1f, label = "veil") // fadeIn() in a comment
            AnimatedContent(state, transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) }) { }
            Crossfade(open, label = "pane") { }
            AnimatedVisibility(shown) { }
            Modifier.animateItem()
            pull.animateTo(0f, tween(300))
        """.trimIndent()
        assertEquals(
            listOf(
                "animateFloatAsState", "AnimatedContent", "scaleIn", "fadeIn", "scaleOut", "fadeOut", "Crossfade",
                "AnimatedVisibility", "animateItem", "animateTo", "tween"
            ),
            offScheme(defaults).map { it.substringAfter(": ").substringBefore('(') }
        )
        val scheme = """
            val veil by animateFloatAsState(if (open) 0.35f else 1f, motion.defaultEffectsSpec(), label = "veil")
            AnimatedContent(state, transitionSpec = {
                (scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec())) togetherWith
                    (scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) using
                    SizeTransform(sizeAnimationSpec = { _, _ -> motion.fastSpatialSpec() })
            }) { }
            Crossfade(open, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "pane") { }
            AnimatedVisibility(shown, enter = fadeIn(motion.defaultEffectsSpec()), exit = fadeOut(motion.defaultEffectsSpec())) { }
            Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.defaultEffectsSpec())
            val words = "fadeIn() in a string"
        """.trimIndent()
        assertEquals(emptyList<String>(), offScheme(scheme))
    }

    @Test
    // theNamedScreensMoveOnTheScheme with its files widened to the whole source, as a lint detector visits every file.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/animation/animation-core-lint/src/main/java/androidx/compose/animation/core/lint/ArcAnimationSpecTypeDetector.kt#ArcAnimationSpecTypeDetector
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/test/java/com/yaz/sms/MotionOnSchemeTest.kt#theNamedScreensMoveOnTheScheme
    // not ported: ArcAnimationSpecTypeDetector (the check above reads calls; platform: unit test, not lint)
    fun theNamedScreensMoveOnTheScheme() {
        assertTrue("the sources are read", files.size > 50)
        val off = files.flatMap { file ->
            val name = file.relativeTo(main).invariantSeparatorsPath
            offScheme(file.readText(), name).map { "$name:$it" }
        }
        assertTrue("off the theme's MotionScheme:\n" + off.joinToString("\n"), off.isEmpty())
    }
}
