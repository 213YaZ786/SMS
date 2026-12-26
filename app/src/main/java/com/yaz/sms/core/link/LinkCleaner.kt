package com.yaz.sms.core.link

import java.net.URLDecoder
import java.util.Base64

/**
 * Turns the address a reader copied into the address it stands for. Pure, no
 * Android, no network.
 *
 * Links copied from a search engine or from another site are often not the
 * page itself but a detour through the site that showed them: Google's
 * /url?q=, Bing's click tracker, DuckDuckGo's, Facebook's and others. The real
 * address is written inside, so it is read out here, and the tracking
 * parameters that ride along are dropped. Google's newer /goto and /url links
 * with a coded address and share.google short links hide it; [needsResolving] says so, and
 * RedirectResolver asks Google where they lead.
 *
 * Shared across the apps of this base: edit Modules/shared, then run sync.sh.
 */
object LinkCleaner {

    /** The address behind [url], unwrapped and without tracking; [url] itself when it is not a link. */
    fun clean(url: String): String {
        // The ClearURLs catalog first (ClearUrls), then this object's own rules for what it does not know.
        var current = catalog(url.trim())
        repeat(MAX_WRAPPERS) {
            val inner = unwrap(current) ?: return stripTracking(current)
            current = catalog(inner)
        }
        return stripTracking(current)
    }

    /**
     * What the ClearURLs catalog makes of [url] (URLCheck's ClearUrlModule, see ClearUrls,
     * https://github.com/TrianguloY/URLCheck). A link whose address Google keeps to itself goes
     * on untouched: the resolver asks Google with it as it came, tokens (usg) included.
     */
    private fun catalog(url: String): String = if (needsResolving(url)) url else ClearUrls.clean(url)

    /** Whether [url] is a detour whose target cannot be read without asking its site. */
    fun needsResolving(url: String): Boolean {
        val link = parse(url) ?: return false
        return (isGoogle(link.host) && link.path == "/goto" && "url" in link.query) ||
            // Google's results now write the address coded in /url too.
            (isGoogle(link.host) && link.path == "/url" && (link.query["q"] ?: link.query["url"])?.let { !it.startsWith("http") } == true) ||
            link.host == "share.google"
    }

    private fun unwrap(url: String): String? {
        val link = parse(url) ?: return null
        val q = link.query
        val inner = when {
            isGoogle(link.host) && link.path == "/url" -> q["q"] ?: q["url"]
            link.host.endsWith("bing.com") && link.path.startsWith("/ck/") ->
                q["u"]?.takeIf { it.startsWith("a1") }?.let { decodeBase64(it.substring(2)) }
            link.host.endsWith("duckduckgo.com") && link.path.startsWith("/l/") -> q["uddg"]
            link.host in FACEBOOK_REDIRECTS -> q["u"]
            link.host.endsWith("youtube.com") && link.path == "/redirect" -> q["q"]
            link.host.endsWith("linkedin.com") && link.path.startsWith("/redir/") -> q["url"]
            link.host == "out.reddit.com" -> q["url"]
            else -> null
        }
        return inner?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }

    private fun stripTracking(url: String): String {
        val link = parse(url) ?: return url
        // The query is between the first "?" and the first "#", a "?" past that "#" is the fragment's:
        // RFC 3986 section 3.4, https://www.rfc-editor.org/rfc/rfc3986#section-3.4
        val cut = url.substringBefore('#').indexOf('?')
        if (cut < 0) return url
        val fragment = url.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }
        val siteTracking = SITE_TRACKING.filterKeys { link.host == it || link.host.endsWith(".$it") }.values.flatten()
        val kept = url.substring(cut + 1).substringBefore('#').split('&').filter { pair ->
            val name = pair.substringBefore('=').lowercase()
            name.isNotEmpty() && name !in TRACKING && !name.startsWith("utm_") && name !in siteTracking &&
                !(isX(link.host) && name in X_SHARE)
        }
        return url.substring(0, cut) + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + fragment
    }

    private class Link(val host: String, val path: String, val query: Map<String, String>)

    private fun parse(url: String): Link? {
        val scheme = url.substringBefore("://", "").lowercase()
        if (scheme != "http" && scheme != "https") return null
        // Without the fragment, which starts at the first "#", then without the query for the host and the path:
        // a "/" or a "?" past them is no part of the address read here (RFC 3986 sections 3.3 to 3.5).
        val rest = url.substringAfter("://").substringBefore('#')
        val host = rest.substringBefore('?').substringBefore('/').lowercase()
        val path = rest.substringBefore('?').substringAfter('/', "").let { "/$it" }
        val query = rest.substringAfter('?', "").split('&').mapNotNull { pair ->
            val name = pair.substringBefore('=')
            if (name.isEmpty()) null else name to decode(pair.substringAfter('=', ""))
        }.toMap()
        return Link(host, path, query)
    }

    private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun decodeBase64(value: String): String? =
        runCatching { String(Base64.getUrlDecoder().decode(value.trimEnd('=')), Charsets.UTF_8) }.getOrNull()

    private fun isGoogle(host: String) = host.removePrefix("www.").let { it.startsWith("google.") }

    private fun isX(host: String) = host.removePrefix("www.").removePrefix("mobile.").let { it == "x.com" || it == "twitter.com" }

    private const val MAX_WRAPPERS = 3
    private val FACEBOOK_REDIRECTS = setOf("l.facebook.com", "lm.facebook.com", "l.instagram.com", "l.threads.net")
    /** Tracking on every site. A name of one site alone is not here: another site may need its own "si" or "trk". */
    private val TRACKING = setOf(
        "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "mc_cid", "mc_eid", "_hsenc", "_hsmi", "yclid"
    )
    /**
     * What a site adds to its own links, dropped there alone (its subdomains included), where the ClearURLs catalog
     * (assets/links/clearurls.json) has no rule: it takes si on YouTube and Spotify, trk, lipi and trackingId on
     * LinkedIn, ref_src and ref_url on X, igsh and igshid on Instagram.
     */
    private val SITE_TRACKING = mapOf(
        "linkedin.com" to setOf("rcm", "trkinfo"),
        "threads.net" to setOf("igsh", "igshid"),
        "threads.com" to setOf("igsh", "igshid"),
        "youtube-nocookie.com" to setOf("si")
    )
    /** X's share tokens: they say who shared, not what is shared. */
    private val X_SHARE = setOf("s", "t")
}
