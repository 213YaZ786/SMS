package com.yaz.sms.core.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import java.io.File

class LinkCleanerTest {

    // JUnit 4's fixture, https://github.com/junit-team/junit4/wiki/Test-fixtures: the catalog left in place is emptied.
    @After
    fun forgetCatalog() = ClearUrls.install(null)

    // The file shipped in the assets, as URLCheck's getBuiltIn reads it:
    // https://github.com/TrianguloY/URLCheck/blob/master/app/src/main/java/com/trianguloy/urlchecker/modules/companions/ClearUrlCatalog.java#getBuiltIn
    private fun installCatalog() = ClearUrls.install(ClearUrls.parse(
        listOf("src/main/assets/links/clearurls.json", "app/src/main/assets/links/clearurls.json")
            .map(::File).first { it.exists() }.readText()
    ))

    // The results below hold when the ClearURLs catalog (see ClearUrlsTest) is in place too: it cleans first.
    // Cases of the catalog's own providers, https://github.com/ClearURLs/Rules/blob/master/data.min.json
    @Test
    fun `the catalog cleans first and the own rules finish`() {
        installCatalog()
        assertEquals("https://www.amazon.com/dp/B08N5WRWNW", LinkCleaner.clean("https://www.amazon.com/dp/B08N5WRWNW/ref=sr_1_1?tag=x-20&utm_source=y"))
        assertEquals("https://example.org/in/someone", LinkCleaner.clean("https://www.google.com/url?sa=t&source=web&url=https%3A%2F%2Fexample.org%2Fin%2Fsomeone&ved=2ah"))
        assertEquals("https://example.org/p", LinkCleaner.clean("https://www.google.fr/url?q=https://example.org/p&sa=U"))
        assertEquals("https://example.org/b", LinkCleaner.clean("https://www.bing.com/ck/a?!&&p=abc&u=a1aHR0cHM6Ly9leGFtcGxlLm9yZy9i&ntb=1"))
        assertEquals("https://example.org/d", LinkCleaner.clean("https://duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.org%2Fd&rut=x"))
        // The catalog unwraps Facebook's detour, the own rules drop the tracking left in its target.
        assertEquals("https://example.org/f", LinkCleaner.clean("https://l.facebook.com/l.php?u=https%3A%2F%2Fexample.org%2Ff%3Ffbclid%3Dzz&h=AT0"))
        assertEquals("https://example.org/a?id=4#top", LinkCleaner.clean("https://example.org/a?utm_source=x&id=4&fbclid=1#top"))
        assertEquals("https://x.com/someone/status/1", LinkCleaner.clean("https://x.com/someone/status/1?s=20&t=abc"))
        assertEquals("https://example.org/a?s=20", LinkCleaner.clean("https://example.org/a?s=20"))
        assertEquals("someone", LinkCleaner.clean("someone"))
        // A Google link that hides its address goes to the resolver as it came, usg and all.
        val coded = "https://www.google.com/url?sa=t&source=web&rct=j&url=CAESYgHrOzAV&usg=AOvVaw0"
        assertEquals(coded, LinkCleaner.clean(coded))
        assertTrue(LinkCleaner.needsResolving(LinkCleaner.clean(coded)))
    }

    @Test
    fun `reads the page out of a Google result link`() {
        assertEquals(
            "https://example.org/in/someone",
            LinkCleaner.clean("https://www.google.com/url?sa=t&source=web&url=https%3A%2F%2Fexample.org%2Fin%2Fsomeone&ved=2ah")
        )
        assertEquals("https://example.org/p", LinkCleaner.clean("https://www.google.fr/url?q=https://example.org/p&sa=U"))
    }

    @Test
    fun `reads Bing, DuckDuckGo and Facebook detours`() {
        // "https://example.org/b" in URL safe base64, after Bing's a1 prefix.
        assertEquals("https://example.org/b", LinkCleaner.clean("https://www.bing.com/ck/a?!&&p=abc&u=a1aHR0cHM6Ly9leGFtcGxlLm9yZy9i&ntb=1"))
        assertEquals("https://example.org/d", LinkCleaner.clean("https://duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.org%2Fd&rut=x"))
        assertEquals("https://example.org/f", LinkCleaner.clean("https://l.facebook.com/l.php?u=https%3A%2F%2Fexample.org%2Ff%3Ffbclid%3Dzz&h=AT0"))
    }

    @Test
    fun `drops tracking and keeps what the page needs`() {
        assertEquals("https://example.org/a?id=4#top", LinkCleaner.clean("https://example.org/a?utm_source=x&id=4&fbclid=1#top"))
        assertEquals("https://x.com/someone/status/1", LinkCleaner.clean("https://x.com/someone/status/1?s=20&t=abc"))
        assertEquals("https://example.org/a?s=20", LinkCleaner.clean("https://example.org/a?s=20"))
    }

    // RFC 3986 section 3.4 (https://www.rfc-editor.org/rfc/rfc3986#section-3.4): the query ends at the first "#", so a
    // "?" past it belongs to the fragment.
    @Test
    fun `a question mark in the fragment is no query`() {
        listOf(false, true).forEach { withCatalog ->
            if (withCatalog) installCatalog()
            assertEquals("https://a.com/#/route?x=1", LinkCleaner.clean("https://a.com/#/route?x=1"))
            assertEquals("https://a.com/p#?x=1&y=2", LinkCleaner.clean("https://a.com/p#?x=1&y=2"))
            assertEquals("https://a.com/p?id=4#/route?x=1", LinkCleaner.clean("https://a.com/p?utm_source=n&id=4#/route?x=1"))
            assertEquals("https://a.com/p#/route?x=1", LinkCleaner.clean("https://a.com/p?fbclid=n#/route?x=1"))
            assertEquals("https://a.com/p#top", LinkCleaner.clean("https://a.com/p#top"))
        }
    }

    @Test
    fun `a detour is read in the path and the query, never in the fragment`() {
        val fragmentQuery = "https://www.google.com/url#?q=https://example.org/p"
        assertEquals(fragmentQuery, LinkCleaner.clean(fragmentQuery))
        assertFalse(LinkCleaner.needsResolving("https://www.google.com/goto#?url=CAESbAHrOzAV"))
        assertFalse(LinkCleaner.needsResolving("https://www.google.com?url=CAESbAHrOzAV&next=/goto"))
        assertFalse(LinkCleaner.needsResolving("https://www.google.com?url=CAESbAHrOzAV#/goto"))
    }

    @Test
    fun `a parameter of one site stays on the others`() {
        val names = listOf("si", "trk", "trkinfo", "trackingid", "lipi", "rcm", "ref_src", "ref_url", "igsh", "igshid")
        listOf(false, true).forEach { withCatalog ->
            if (withCatalog) installCatalog()
            names.forEach { assertEquals("https://example.org/a?$it=1", LinkCleaner.clean("https://example.org/a?$it=1")) }
            // Not the site, only a name that ends like it.
            assertEquals("https://notlinkedin.com/a?rcm=1", LinkCleaner.clean("https://notlinkedin.com/a?rcm=1"))
        }
    }

    @Test
    fun `each site's own parameters go on that site`() {
        installCatalog()
        listOf(
            "https://youtu.be/dQw4w9WgXcQ" to "si=a",
            "https://m.youtube.com/shorts/abc" to "si=a",
            "https://www.youtube-nocookie.com/embed/abc" to "si=a",
            "https://open.spotify.com/track/1" to "si=a",
            "https://www.linkedin.com/posts/someone_1" to "trk=a&trkInfo=b&trackingId=c&lipi=d&rcm=e",
            "https://fr.linkedin.com/in/someone" to "trk=a&trkInfo=b&trackingId=c&lipi=d&rcm=e",
            "https://x.com/someone/status/1" to "ref_src=twsrc%5Etfw&ref_url=https%3A%2F%2Fexample.org&s=20&t=a",
            "https://mobile.twitter.com/someone/status/1" to "ref_src=twsrc%5Etfw&ref_url=https%3A%2F%2Fexample.org&s=20&t=a",
            "https://www.instagram.com/p/ABC/" to "igsh=a&igshid=b",
            "https://www.threads.net/@someone/post/ABC" to "igsh=a&igshid=b",
            "https://www.threads.com/@someone/post/ABC" to "igsh=a&igshid=b"
        ).forEach { (page, tracking) ->
            assertEquals(page, LinkCleaner.clean("$page?$tracking"))
            assertEquals("$page?id=4#top", LinkCleaner.clean("$page?$tracking&id=4#top"))
        }
    }

    @Test
    fun `the general parameters go everywhere`() {
        listOf(
            "utm_source", "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "mc_cid", "mc_eid", "_hsenc", "_hsmi", "yclid"
        ).forEach { assertEquals(it, "https://example.org/a?id=4", LinkCleaner.clean("https://example.org/a?$it=1&id=4")) }
    }

    @Test
    fun `leaves plain links and plain words alone`() {
        assertEquals("https://fr.example.org/in/someone", LinkCleaner.clean("https://fr.example.org/in/someone"))
        assertEquals("someone", LinkCleaner.clean("someone"))
    }

    @Test
    fun `knows which Google links hide their address`() {
        assertTrue(LinkCleaner.needsResolving("https://www.google.com/goto?url=CAESbAHrOzAV"))
        assertTrue(LinkCleaner.needsResolving("https://share.google/abc123"))
        assertTrue(LinkCleaner.needsResolving("https://www.google.com/url?sa=t&source=web&rct=j&url=CAESYgHrOzAV&usg=AOvVaw0"))
        assertFalse(LinkCleaner.needsResolving("https://www.google.com/url?q=https://example.org"))
        assertFalse(LinkCleaner.needsResolving("https://example.org/goto?url=x"))
    }
}
