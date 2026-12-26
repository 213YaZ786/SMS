package com.yaz.sms.core.link

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * LinkWarnings on addresses of the kinds a scam text uses: URLCheck's patterns (http, a non-ASCII
 * host, capitals, the Rickroll; PatternCatalog.java) and the semantic attacks of RFC 3986 section 7.6
 * (https://www.rfc-editor.org/rfc/rfc3986#section-7.6). URLCheck has no tests of its own.
 */
class LinkWarningsTest {

    // JUnit 4's fixture, https://github.com/junit-team/junit4/wiki/Test-fixtures.
    @Before
    fun listInPlace() = PublicSuffix.install(PublicSuffix.parse(
        listOf("src/main/assets/links/public_suffix_list.txt", "app/src/main/assets/links/public_suffix_list.txt")
            .map(::File).first { it.exists() }.readText()
    ))

    @After
    fun listOut() = PublicSuffix.install(null)

    private fun kinds(url: String) = LinkWarnings.of(url).map { it.kind }

    // Cyrillic small a, the letter that stands for Latin a in "paypal".
    private val cyrillicA = "а"

    @Test
    fun `a plain https address has nothing to say`() {
        assertEquals(emptyList<LinkWarnings.Kind>(), kinds("https://example.org/in/someone?q=1"))
        assertEquals(emptyList<LinkWarnings.Kind>(), kinds("https://fr.wikipedia.org/wiki/%C3%89t%C3%A9"))
        assertEquals(emptyList<LinkWarnings.Kind>(), kinds("https://fr.wikipedia.org/wiki/Été"))
    }

    @Test
    fun `http is not encrypted`() {
        assertEquals(listOf(LinkWarnings.Kind.HTTP), kinds("http://example.org/"))
        assertEquals(listOf(LinkWarnings.Kind.HTTP), kinds("HTTP://example.org/"))
    }

    @Test
    fun `a name before the at sign is not the site`() {
        val found = LinkWarnings.of("https://paypal.com@evil.example/login")
        assertEquals(listOf(LinkWarnings.Kind.USER_INFO), found.map { it.kind })
        assertEquals(LinkWarnings.Level.DANGER, found.single().level)
        assertEquals("evil.example", LinkWarnings.host("https://paypal.com@evil.example/login")?.domain)
        // A backslash ends the host in a browser: this goes to evil.example, not paypal.com.
        assertEquals("evil.example", LinkWarnings.host("https://evil.example\\@paypal.com/")?.domain)
        assertEquals(emptyList<LinkWarnings.Kind>(), kinds("https://evil.example\\@paypal.com/"))
    }

    @Test
    fun `a number for a host has no site name`() {
        assertTrue(LinkWarnings.Kind.IP_HOST in kinds("https://192.168.0.1/admin"))
        assertTrue(LinkWarnings.Kind.IP_HOST in kinds("https://[2001:db8::1]/"))
        assertTrue(LinkWarnings.Kind.IP_HOST in kinds("https://3232235777/"))
        assertTrue(LinkWarnings.Kind.IP_HOST in kinds("https://0x7f000001/"))
        assertEquals(listOf(LinkWarnings.Kind.HTTP, LinkWarnings.Kind.IP_HOST).toSet(), kinds("http://10.0.0.1:8080/x").toSet())
        assertTrue(LinkWarnings.Kind.IP_HOST !in kinds("https://example.org:8443/"))
    }

    @Test
    fun `letters of another alphabet show the decoded name`() {
        val punycode = LinkWarnings.of("https://xn--e1adhj9a.com/").single()
        assertEquals(LinkWarnings.Kind.OTHER_LETTERS, punycode.kind)
        assertEquals(LinkWarnings.Level.CAUTION, punycode.level)
        assertTrue(punycode.label, punycode.label.endsWith("музей.com"))
        assertEquals("музей.com", LinkWarnings.host("https://xn--e1adhj9a.com/")?.domain)
        val raw = LinkWarnings.of("https://münchen.de/").single()
        assertEquals(LinkWarnings.Kind.OTHER_LETTERS, raw.kind)
        assertTrue(raw.label, raw.label.endsWith("münchen.de"))
    }

    @Test
    fun `latin mixed with cyrillic is dangerous`() {
        val found = LinkWarnings.of("https://p${cyrillicA}ypal.com/signin").single()
        assertEquals(LinkWarnings.Kind.MIXED_LETTERS, found.kind)
        assertEquals(LinkWarnings.Level.DANGER, found.level)
        assertTrue(found.label, found.label.endsWith("p${cyrillicA}ypal.com"))
        assertEquals("xn--pypal-4ve.com", LinkWarnings.host("https://p${cyrillicA}ypal.com/signin")?.domain)
        // The top level domain of a script never allows a mix.
        assertEquals(LinkWarnings.Kind.MIXED_LETTERS, LinkWarnings.of("https://p${cyrillicA}ypal.ru/").single().kind)
    }

    // The whole name as host() splits it, for the cases below.
    private fun shown(host: String) = LinkWarnings.host("https://$host/")!!.let { it.subdomain + it.domain }

    // The cases of the three tests below are Chromium's own, one script after the other, and its xn--80ak6aa92e.com:
    // https://raw.githubusercontent.com/chromium/chromium/main/components/url_formatter/spoof_checks/idn_spoof_checker_unittest.cc#kIdnCases
    // Thai is its case for the platforms that are not Linux.
    @Test
    fun `a name written whole in letters that look Latin stays in ASCII and is dangerous`() {
        listOf(
            // Cyrillic, the first one reads like apple.com.
            "xn--80ak6aa92e.com" to "\u0430\u0440\u0440\u04cf\u0435.com",
            "xn--e1argc3h.com" to "\u0455\u0441\u043e\u0440\u0435.com",
            "xn--123-qdd8bmf3n.com" to "\u0455\u0441\u043e\u0440\u0435123.com",
            "xn----8sbn9akccw8m.com" to "\u0455\u0441\u043e\u0440\u0435-\u0440\u0430\u0443.com",
            "xn--1-8sbn9akccw8m.com" to "\u0455\u0441\u043e\u0440\u0435\u0031\u0440\u0430\u0443.com",
            "xn--j1an.com" to "\u0441\u043a.com",
            "xn--e1azb9e.com" to "\u0442\u0435\u0455\u0442.com",
            "xn--e1anqp.com" to "\u043c\u0435\u0445\u0441.com",
            "xn--e1ari3f61c.com" to "\u0455\u0441\u043e\u0517\u0435.com",
            "xn--n1az74c.com" to "\u044b\u043e\u050d.com",
            "xn--q1a0a.com" to "\u0441\u044e.com",
            "xn--80a8a6a.com" to "\u0430\u044c\u0441.com",
            "xn--p1a6b2a.com" to "\u045f\u0440\u0455.com",
            // Armenian, Ethiopic, Greek, Hebrew, Lao, Myanmar, Thai.
            "xn--mbbkpm.com" to "\u0578\u057d\u0582\u0585.com",
            "xn--6xd66aa62c.com" to "\u1220\u12d0\u12d0\u1350.com",
            "xn--mxapd.com" to "\u03b9\u03ba\u03b1.com",
            "xn--7dbh4a.com" to "\u05d7\u05e1\u05d3.com",
            "xn--f7cidq9c2l.com" to "\u0e9a\u0e9e\u0e9f\u0ea3\u0eae\u0ed0.com",
            "xn--oidbbf41a.com" to "\u1004\u1040\u1002\u1001\u1002.com",
            "xn--r3ch7hsc.com" to "\u0e1e\u0e1a\u0e40\u0e50.com"
        ).forEach { (ascii, decoded) ->
            val found = LinkWarnings.of("https://$ascii/").single()
            assertEquals(ascii, LinkWarnings.Kind.LOOKALIKE_LETTERS, found.kind)
            assertEquals(ascii, LinkWarnings.Level.DANGER, found.level)
            assertTrue(found.label, found.label.endsWith(decoded))
            assertEquals(ascii, shown(ascii))
            // Written in its own letters it is the same name.
            assertEquals(ascii, shown(decoded))
            assertEquals(ascii, LinkWarnings.Kind.LOOKALIKE_LETTERS, LinkWarnings.of("https://$decoded/").single().kind)
        }
        // Georgian and Myanmar's Shan digits, decoded in no case of Chromium's.
        listOf("xn--gpd3ag.com", "xn--rmdcmef.com").forEach { ascii ->
            assertEquals(ascii, LinkWarnings.Kind.LOOKALIKE_LETTERS, LinkWarnings.of("https://$ascii/").single().kind)
            assertEquals(ascii, shown(ascii))
        }
    }

    @Test
    fun `the same letters are an ordinary name under a top level domain of their script`() {
        listOf(
            "xn--e1anqp.ru" to "\u043c\u0435\u0445\u0441.ru",
            "xn--e1anqp.xn--p1ai" to "\u043c\u0435\u0445\u0441.\u0440\u0444",
            "xn--e1anqp.xn--p1acf" to "\u043c\u0435\u0445\u0441.\u0440\u0443\u0441",
            "xn--123-qdd8bmf3n.ru" to "\u0455\u0441\u043e\u0440\u0435123.ru",
            "xn--mbbkpm.am" to "\u0578\u057d\u0582\u0585.am",
            "xn--mbbkpm.xn--y9a3aq" to "\u0578\u057d\u0582\u0585.\u0570\u0561\u0575",
            "xn--6xd66aa62c.et" to "\u1220\u12d0\u12d0\u1350.et",
            "xn--mxapd.gr" to "\u03b9\u03ba\u03b1.gr",
            "xn--mxapd.xn--qxam" to "\u03b9\u03ba\u03b1.\u03b5\u03bb",
            "xn--7dbh4a.il" to "\u05d7\u05e1\u05d3.il",
            "xn--9dbq2a.xn--7dbh4a" to "\u05e7\u05d5\u05dd.\u05d7\u05e1\u05d3",
            "xn--f7cidq9c2l.la" to "\u0e9a\u0e9e\u0e9f\u0ea3\u0eae\u0ed0.la",
            "xn--oidbbf41a.mm" to "\u1004\u1040\u1002\u1001\u1002.mm",
            "xn--r3ch7hsc.th" to "\u0e1e\u0e1a\u0e40\u0e50.th",
            // Not in Chromium's test: the name that reads like apple, under two domains of its table.
            "xn--80ak6aa92e.ru" to "\u0430\u0440\u0440\u04cf\u0435.ru",
            "xn--80ak6aa92e.su" to "\u0430\u0440\u0440\u04cf\u0435.su"
        ).forEach { (ascii, decoded) ->
            val found = LinkWarnings.of("https://$ascii/").single()
            assertEquals(ascii, LinkWarnings.Kind.OTHER_LETTERS, found.kind)
            assertEquals(ascii, LinkWarnings.Level.CAUTION, found.level)
            assertEquals(ascii, decoded, shown(ascii))
        }
    }

    @Test
    fun `an ordinary word made of look-alike letters is allowed everywhere`() {
        assertEquals("\u043a\u0443\u0440\u0441.com", shown("xn--j1amdg.com"))
        assertEquals(LinkWarnings.Kind.OTHER_LETTERS, LinkWarnings.of("https://xn--j1amdg.com/").single().kind)
    }

    @Test
    fun `each label is judged alone, under the top level domain of the whole host`() {
        LinkWarnings.host("https://xn--80ak6aa92e.xn--e1adhj9a.com/")!!.let {
            assertEquals("xn--80ak6aa92e.", it.subdomain)
            assertEquals("музей.com", it.domain)
        }
        LinkWarnings.host("https://xn--e1adhj9a.xn--80ak6aa92e.com/")!!.let {
            assertEquals("музей.", it.subdomain)
            assertEquals("xn--80ak6aa92e.com", it.domain)
        }
        // The subdomain alone has no top level domain: the host's, .ru, allows it.
        assertEquals("аррӏе.", LinkWarnings.host("https://xn--80ak6aa92e.example.ru/")?.subdomain)
        // A public suffix of two labels is not the top level domain.
        assertEquals("xn--80ak6aa92e.github.io", LinkWarnings.host("https://xn--80ak6aa92e.github.io/")?.domain)
        assertEquals(LinkWarnings.Level.DANGER, LinkWarnings.of("https://xn--80ak6aa92e.xn--e1adhj9a.com/").single().level)
        // A label with no ASCII form (Hebrew ending with a digit, RFC 3454 section 6) does not keep the others in their letters.
        assertEquals("xn--80ak6aa92e.com", LinkWarnings.host("https://\u05d01.аррӏе.com/")?.domain)
    }

    @Test
    fun `capitals, the rickroll and a tracking domain are noted`() {
        assertEquals(listOf(LinkWarnings.Kind.CAPITALS), kinds("https://Example.COM/Path"))
        assertEquals(listOf(LinkWarnings.Kind.RICKROLL), kinds("https://youtu.be/dQw4w9WgXcQ"))
        val tracker = ClearUrls.Cleaned("https://ads.example/", redirected = false, stripped = false, tracker = "adtech")
        assertEquals(listOf(LinkWarnings.Kind.TRACKER), LinkWarnings.of("https://ads.example/", tracker).map { it.kind })
    }

    @Test
    fun `the worst warning comes first and other schemes have none`() {
        val found = LinkWarnings.of("http://paypal.com@Evil.example/")
        assertEquals(LinkWarnings.Kind.USER_INFO, found.first().kind)
        assertEquals(found.sortedByDescending { it.level.ordinal }.map { it.kind }, found.map { it.kind })
        assertEquals(emptyList<LinkWarnings.Kind>(), kinds("ftp://example.org/"))
        assertEquals(emptyList<LinkWarnings.Kind>(), kinds("mailto:someone@example.org"))
        assertEquals(emptyList<LinkWarnings.Kind>(), kinds("someone"))
    }

    @Test
    fun `the host is split at its registrable domain`() {
        LinkWarnings.host("https://mail.example.co.uk/x")!!.let {
            assertEquals("mail.", it.subdomain)
            assertEquals("example.co.uk", it.domain)
        }
        LinkWarnings.host("https://example.com")!!.let {
            assertEquals("", it.subdomain)
            assertEquals("example.com", it.domain)
        }
        LinkWarnings.host("https://evil.github.io:8080/")!!.let {
            assertEquals("", it.subdomain)
            assertEquals("evil.github.io", it.domain)
        }
        LinkWarnings.host("https://www.xn--80ak6aa92e.com/")!!.let {
            assertEquals("www.", it.subdomain)
            assertEquals("xn--80ak6aa92e.com", it.domain)
        }
        LinkWarnings.host("https://localhost/")!!.let {
            assertEquals("", it.subdomain)
            assertEquals("localhost", it.domain)
        }
        assertEquals("192.168.0.1", LinkWarnings.host("http://192.168.0.1/")?.domain)
        assertNull(LinkWarnings.host("ftp://example.org/"))
    }
}
