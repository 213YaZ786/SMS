package com.yaz.sms.core.link

import java.net.IDN

/**
 * What an address may be hiding, read from the address alone: nothing is sent anywhere, no list
 * is fetched. Each warning is a few words for the link sheet (LinkSheet).
 *
 * Port of URLCheck's built-in patterns, https://github.com/TrianguloY/URLCheck/blob/master/app/src/main/java/com/trianguloy/urlchecker/modules/companions/PatternCatalog.java
 * (TrianguloY, licence CC BY 4.0) as PatternModule matches them,
 * https://github.com/TrianguloY/URLCheck/blob/master/app/src/main/java/com/trianguloy/urlchecker/modules/list/PatternModule.java:
 * "http" (^http://), "non-ASCII" (read on the host here: an accented path is no warning), the capital
 * letters of a domain (^.*?://[^/?#]*[A-Z]) and the Rickroll (youtu\.?be.*dQw4w9WgXcQ). The others are
 * the semantic attacks of RFC 3986 section 7.6 (https://www.rfc-editor.org/rfc/rfc3986#section-7.6):
 * a name before an @, a number for a host and look-alike letters, the last as Chromium's IDN rules
 * restrict a label that mixes Latin with Cyrillic or Greek
 * (https://chromium.googlesource.com/chromium/src/+/main/docs/idn.md), with the decoded name shown, and as its
 * whole-script check restricts a label written whole in letters that look Latin (idn_spoof_checker.cc, BSD-3-Clause,
 * cited beside each function).
 * The ClearURLs catalog's tracking domains ([ClearUrls.Cleaned.tracker]) are the last one.
 * The authority ends at a backslash as in browsers (https://url.spec.whatwg.org/#authority-state).
 *
 * Shared across the apps of this base: edit Modules/shared, then run sync.sh.
 */
object LinkWarnings {

    enum class Kind { HTTP, USER_INFO, IP_HOST, OTHER_LETTERS, MIXED_LETTERS, LOOKALIKE_LETTERS, CAPITALS, RICKROLL, TRACKER, OTHER }

    enum class Level { NOTE, CAUTION, DANGER }

    class Warning(val kind: Kind, val level: Level, val label: String)

    /** The host of an address split for display: [subdomain] ends with a dot, [domain] is the registrable one. */
    class Host(val subdomain: String, val domain: String, val encoded: String)

    /** Warnings for [url], the worst first. [cleaned] is what ClearUrls found, for its tracking domains. */
    fun of(url: String, cleaned: ClearUrls.Cleaned? = null): List<Warning> {
        val parsed = parse(url) ?: return emptyList()
        val out = ArrayList<Warning>()
        // PatternCatalog "http", worded as Firefox names that state ("Your connection is not secure."):
        // https://github.com/mozilla-firefox/firefox/blob/main/mobile/android/fenix/app/src/main/res/values/strings.xml#protection_panel_banner_not_secure_description
        if (parsed.scheme == "http") out += Warning(Kind.HTTP, Level.CAUTION, "Not secure")
        // RFC 3986 7.6: a name before an @ is not where the link goes.
        if (parsed.userInfo != null) out += Warning(Kind.USER_INFO, Level.DANGER, "A name before @ is not the site")
        val host = parsed.host
        if (isNumber(host)) out += Warning(Kind.IP_HOST, Level.CAUTION, "An address with no site name")
        val decoded = decode(host)
        if (decoded.any { it.code > 127 }) {
            // PatternCatalog "non-ASCII", on the host, and the punycode that hides it.
            out += when {
                mixesLetters(decoded) -> Warning(Kind.MIXED_LETTERS, Level.DANGER, "Letters of several alphabets: $decoded")
                // Chromium's whole-script check: every letter is of one alphabet, and all of them look Latin.
                decoded.split('.').any { isWholeScriptConfusable(it, decoded.substringAfterLast('.', "")) } ->
                    Warning(Kind.LOOKALIKE_LETTERS, Level.DANGER, "Letters that imitate Latin ones: $decoded")
                else -> Warning(Kind.OTHER_LETTERS, Level.CAUTION, "Written with other letters: $decoded")
            }
        }
        // PatternCatalog "uppercase domain".
        if (host.any { it in 'A'..'Z' }) out += Warning(Kind.CAPITALS, Level.NOTE, "Capital letters in the site name")
        // PatternCatalog "Rickroll".
        if (RICKROLL.containsMatchIn(url)) out += Warning(Kind.RICKROLL, Level.NOTE, "Rickroll")
        // ClearURLs' complete providers: domains made only to track or advertise.
        if (cleaned?.tracker != null) out += Warning(Kind.TRACKER, Level.CAUTION, "A tracking or advertising site")
        return out.sortedByDescending { it.level.ordinal }
    }

    /** The host of [url] for display, its registrable domain apart (PublicSuffix), or null for a non-web address. */
    fun host(url: String): Host? {
        val parsed = parse(url) ?: return null
        val written = parsed.host
        if (isNumber(written)) return Host("", written, written)
        // Each label by itself: one that cannot be converted leaves the others converted.
        val ascii = written.split('.').joinToString(".") { label ->
            runCatching { IDN.toASCII(label, IDN.ALLOW_UNASSIGNED) }.getOrDefault(label)
        }.lowercase()
        val topLevelDomain = ascii.substringAfterLast('.', "")
        // A host mixing alphabets is shown as written in ASCII (its punycode), never in the letters that
        // imitate another site: Chromium's IDN display policy
        // (https://chromium.googlesource.com/chromium/src/+/main/docs/idn.md, "fall back to punycode"). A label
        // written whole in letters that look Latin is too, that label alone: each one is judged by itself, under
        // the top level domain of the whole host.
        val show: (String) -> String = if (mixesLetters(decode(written))) { s -> s } else { s ->
            s.split('.').joinToString(".") { label ->
                decode(label).let { if (isWholeScriptConfusable(it, topLevelDomain)) label else it }
            }
        }
        val domain = PublicSuffix.registrable(ascii)
        if (domain == null || !ascii.endsWith(domain)) return Host("", show(ascii), ascii)
        val prefix = ascii.removeSuffix(domain)
        return Host(show(prefix), show(domain), ascii)
    }

    private class Parsed(val scheme: String, val userInfo: String?, val host: String)

    private fun parse(url: String): Parsed? {
        val end = url.indexOf("://")
        if (end < 1) return null
        val scheme = url.substring(0, end).lowercase()
        if (scheme != "http" && scheme != "https") return null
        // A backslash ends the authority as a slash does (WHATWG URL, special schemes).
        val authority = url.substring(end + 3).takeWhile { it != '/' && it != '\\' && it != '?' && it != '#' }
        val at = authority.lastIndexOf('@')
        val userInfo = if (at >= 0) authority.substring(0, at) else null
        val hostPort = authority.substring(at + 1)
        val host = if (hostPort.startsWith("[")) hostPort.substringBefore(']') + "]" else hostPort.substringBefore(':')
        if (host.isEmpty()) return null
        return Parsed(scheme, userInfo, host.trimEnd('.'))
    }

    /** The host in its readable letters; as written when it cannot be converted. */
    private fun decode(host: String): String =
        runCatching { IDN.toUnicode(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host).lowercase()

    /** An IPv6 address, a dotted or whole number, or a hexadecimal one: no site name (RFC 3986 3.2.2). */
    private fun isNumber(host: String): Boolean =
        host.startsWith("[") || host.all { it.isDigit() || it == '.' } || HEX_NUMBER.matches(host)

    /** A name that puts Latin letters with Cyrillic or Greek ones in one label, or the last two together. */
    private fun mixesLetters(decoded: String): Boolean = decoded.split('.').any { label ->
        val scripts = HashSet<Character.UnicodeScript>()
        label.codePoints().filter { Character.isLetter(it) }.forEach { scripts += Character.UnicodeScript.of(it) }
        val look = scripts.count {
            it == Character.UnicodeScript.LATIN || it == Character.UnicodeScript.CYRILLIC || it == Character.UnicodeScript.GREEK
        }
        look > 1
    }

    /**
     * Chromium's WholeScriptConfusableData: a written [script] (its ISO 15924 code), its letters that look Latin, and
     * the top level domains where a name made of them is an ordinary one. ICU's set of the script's letters is
     * Character.UnicodeScript here.
     * https://raw.githubusercontent.com/chromium/chromium/main/components/url_formatter/spoof_checks/idn_spoof_checker.cc#L98-L104
     */
    private class WholeScriptConfusable(script: String, latinLookalikeLetters: String, vararg val allowedTlds: String) {
        private val allLetters = Character.UnicodeScript.forName(script)
        val latinLookalikeLetters = latinLookalikeLetters.codePoints().toArray().toSet()

        fun contains(c: Int): Boolean = Character.UnicodeScript.of(c) == allLetters
        fun containsSome(label: String): Boolean = label.codePoints().toArray().any(::contains)
    }

    /**
     * Whether [label], in its readable letters, is a whole-script confusable under the top level domain [tld] of its
     * whole host: that step of Chromium's SafeToDisplayAsUnicode. Chromium takes it for a label of one script only, and
     * refuses before it every mix of these scripts with another: a mix that answers yes here is refused there too.
     * https://raw.githubusercontent.com/chromium/chromium/main/components/url_formatter/spoof_checks/idn_spoof_checker.cc#L430-L438
     */
    private fun isWholeScriptConfusable(label: String, tld: String): Boolean {
        for (script in kWholeScriptConfusables) {
            if (isLabelWholeScriptConfusableForScript(script, label) &&
                !isWholeScriptConfusableAllowedForTLD(script, tld, decode(tld)) &&
                !kAllowedWholeScriptConfusableWords.contains(label)
            ) return true
        }
        return false
    }

    /**
     * Chromium's IsLabelWholeScriptConfusableForScript: whether the characters of [label] that belong to [script] are
     * all among its Latin look-alikes. Digits, hyphens and marks shared between scripts belong to none.
     * https://raw.githubusercontent.com/chromium/chromium/main/components/url_formatter/spoof_checks/idn_spoof_checker.cc#L819-L840
     */
    private fun isLabelWholeScriptConfusableForScript(script: WholeScriptConfusable, label: String): Boolean {
        val labelCharactersBelongingToScript = HashSet<Int>()
        val it = label.codePoints().iterator()
        while (it.hasNext()) {
            val c = it.next()
            if (script.contains(c)) labelCharactersBelongingToScript.add(c)
        }
        return !labelCharactersBelongingToScript.isEmpty() &&
            script.latinLookalikeLetters.containsAll(labelCharactersBelongingToScript)
    }

    /**
     * Chromium's IsWholeScriptConfusableAllowedForTLD: whether [script] is at home under [tld], [tldUnicode] in its
     * readable letters.
     * https://raw.githubusercontent.com/chromium/chromium/main/components/url_formatter/spoof_checks/idn_spoof_checker.cc#L803-L817
     */
    private fun isWholeScriptConfusableAllowedForTLD(script: WholeScriptConfusable, tld: String, tldUnicode: String): Boolean {
        // Allow if the TLD contains any letter from the script, in which case it is likely a TLD in that script.
        if (script.containsSome(tldUnicode)) return true
        return script.allowedTlds.contains(tld)
    }

    /**
     * Chromium's table, its scripts, letters and top level domains as they are. Thai has two lists there: the longer
     * one is for Linux and ChromeOS alone, whose font draws more of its letters like Latin ones, Android takes the other.
     * https://raw.githubusercontent.com/chromium/chromium/main/components/url_formatter/spoof_checks/idn_spoof_checker.cc#L239-L319
     */
    private val kWholeScriptConfusables = listOf(
        // Armenian
        WholeScriptConfusable("Armn", "ագզէլհյոսւօՙ", "am"),
        // Cyrillic, with the TLDs containing most of the Cyrillic domains.
        WholeScriptConfusable("Cyrl", "аысԁеԍһіюкјӏморԗԛѕтџԝхуъьҽпгѵѡ", "bg", "by", "kz", "ru", "su", "ua", "uz"),
        // Ethiopic (Ge'ez): the more obvious characters only, to keep the list short and false positives rare.
        WholeScriptConfusable("Ethi", "ሀሠሰስበነተከዐዕዘጠፐꬅ", "er", "et"),
        // Georgian
        WholeScriptConfusable("Geor", "იოყძხჽჿ", "ge"),
        // Greek, without the variants that carry an accent.
        WholeScriptConfusable("Grek", "αικνρυωηοτ", "gr"),
        // Hebrew, with the TLD containing most of the Hebrew domains.
        WholeScriptConfusable("Hebr", "דוחיןסװײ׳ﬦ", "il"),
        // Indic scripts in the recommended set. No ccTLDs are allowlisted.
        WholeScriptConfusable("Beng", "০৭"),
        WholeScriptConfusable("Deva", "ऽ०ॱ"),
        WholeScriptConfusable("Gujr", "ડટ૦૧"),
        WholeScriptConfusable("Guru", "੦੧"),
        WholeScriptConfusable("Knda", "ಽ೦೧"),
        WholeScriptConfusable("Mlym", "ടഠധനറ൦"),
        WholeScriptConfusable("Orya", "ଠ୦୮"),
        WholeScriptConfusable("Taml", "டப௦"),
        WholeScriptConfusable("Telu", "౦౧"),
        // Lao
        WholeScriptConfusable("Laoo", "ບພຟຣຮ໐", "la"),
        // Myanmar, its Shan digits encoded.
        WholeScriptConfusable("Mymr", "ခဂငထပဝ၀၂ၔၜ\u1090\u1091\u1095\u1096\u1097", "mm"),
        // Thai
        WholeScriptConfusable("Thai", "บพเแ๐", "th")
    )

    /**
     * Common words that are whole script confusables and are not confusable with any word in Latin scripts.
     * https://raw.githubusercontent.com/chromium/chromium/main/components/url_formatter/spoof_checks/idn_spoof_checker.cc#L157-L162
     */
    private val kAllowedWholeScriptConfusableWords = setOf(
        "секс", "как", "коса", "курс", "парк", "такий",
        "укроп", "сахарок", "покраска", "театр", "астро", "пхукет",
        "мотокар"
    )

    private val RICKROLL = Regex("youtu\\.?be.*dQw4w9WgXcQ")
    private val HEX_NUMBER = Regex("0x[0-9a-fA-F.x]+")
}
