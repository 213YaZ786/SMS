package com.yaz.sms.core.link

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * OurReaders' table: a link goes to the reader of its registrable domain (the Public Suffix List the app ships), a
 * subdomain included, a look-alike never: a domain inside a longer host, a name before an @, a punycode host, an IP
 * address, a host that is itself a public suffix. Plain JUnit 4, the list read from the app's assets as LinkWarningsTest
 * does. The certificate check and the intents are tested under Robolectric in each app.
 */
class OurReadersTest {

    // JUnit 4's fixture, https://github.com/junit-team/junit4/wiki/Test-fixtures.
    @Before
    fun listInPlace() = PublicSuffix.install(PublicSuffix.parse(
        listOf("src/main/assets/links/public_suffix_list.txt", "app/src/main/assets/links/public_suffix_list.txt")
            .map(::File).first { it.exists() }.readText()
    ))

    @After
    fun listOut() = PublicSuffix.install(null)

    private fun packageOf(url: String) = OurReaders.readerFor(url)?.packageName

    @Test
    fun `each reader's own hosts`() {
        assertEquals("com.mtga.app", packageOf("https://x.com/user/status/1"))
        assertEquals("com.mtga.app", packageOf("https://twitter.com/user"))
        assertEquals("com.yid.app", packageOf("https://bsky.app/profile/someone.bsky.social"))
        assertEquals("com.linkedout.app", packageOf("https://linkedin.com/in/someone"))
        assertEquals("com.frontr.app", packageOf("https://reddit.com/r/Android"))
    }

    @Test
    fun `subdomains are the reader's`() {
        assertEquals("com.mtga.app", packageOf("https://mobile.twitter.com/user"))
        assertEquals("com.linkedout.app", packageOf("https://www.linkedin.com/in/someone"))
        assertEquals("com.frontr.app", packageOf("https://old.reddit.com/r/Android"))
        assertEquals("com.frontr.app", packageOf("https://WWW.Reddit.com/r/Android"))
    }

    @Test
    fun `the reader's name is the one users read`() {
        assertEquals("Yiḍ", OurReaders.readerFor("https://bsky.app/")?.name)
    }

    @Test
    fun `a look-alike host is nobody's`() {
        assertNull(packageOf("https://bsky.app.example.com/profile/a"))
        assertNull(packageOf("https://x.com.evil.net/user"))
        assertNull(packageOf("https://evilx.com/user"))
        assertNull(packageOf("https://reddit.com.co/r/a"))
        // The host is what follows the @.
        assertNull(packageOf("https://x.com@evil.net/user"))
    }

    @Test
    fun `a punycode host is nobody's`() {
        // Cyrillic a in place of the Latin one, written and in punycode.
        assertNull(packageOf("https://bsky.аpp/profile/a"))
        assertNull(packageOf("https://xn--bsky-9ve.app/profile/a"))
        assertNull(packageOf("https://xn--x-6ia.com/user"))
    }

    @Test
    fun `an IP address or a bare suffix is nobody's`() {
        assertNull(packageOf("https://192.168.1.10/x.com"))
        assertNull(packageOf("https://[::1]/bsky.app"))
        assertNull(packageOf("https://com/"))
        assertNull(packageOf("https://app/"))
        assertNull(packageOf("https://localhost/"))
    }

    @Test
    fun `only an https link`() {
        assertNull(packageOf("http://x.com/user"))
        assertNull(packageOf("ftp://bsky.app/"))
        assertNull(packageOf("x.com/user"))
    }

    @Test
    fun `a debug build looks for the debug package after the release one`() {
        assertEquals(listOf("com.yid.app"), OurReaders.packages("com.yid.app", debug = false))
        assertEquals(listOf("com.yid.app", "com.yid.app.debug"), OurReaders.packages("com.yid.app", debug = true))
    }

    @Test
    fun `every certificate is a SHA-256 digest`() {
        OurReaders.readers.forEach { assertEquals(it.name, 64, it.certificate.length) }
    }
}
