package pony.tothemoon.core.web

import java.net.IDN
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlNormalizerTest {
    private fun key(raw: String) = UrlNormalizer.normalize(raw)?.key

    private fun assertKey(expected: String, vararg raws: String) {
        for (raw in raws) assertEquals("input: $raw", expected, key(raw))
    }

    @Test
    fun `scheme, www, m, case, port, userinfo and trailing dot are removed`() {
        assertKey(
            "youtube.com/shorts/abc",
            "https://www.youtube.com/shorts/abc",
            "HTTP://M.YouTube.COM/Shorts/ABC",
            "youtube.com:443/shorts/abc",
            "https://user:pw@mobile.youtube.com./shorts/abc/",
            "//www.youtube.com/shorts/abc",
            "user:pw@youtube.com/shorts/abc",
            "www.m.youtube.com/shorts/abc",
        )
        assertEquals("youtube.com", UrlNormalizer.normalize("https://youtube.com")?.host)
    }

    @Test
    fun `query and fragment never change the match`() {
        assertKey("youtube.com/shorts", "youtube.com/shorts?x=/watch", "youtube.com/shorts#/watch", "youtube.com/shorts/?a=1#b")
        assertFalse(UrlNormalizer.matches("youtube.com/watch?next=/shorts", "youtube.com/shorts"))
        assertFalse(UrlNormalizer.matches("youtube.com/watch#/shorts/x", "youtube.com/shorts"))
        assertTrue(UrlNormalizer.matches("youtube.com/shorts/x?feature=share", "youtube.com/shorts"))
    }

    @Test
    fun `dot segments and repeated slashes are resolved`() {
        assertKey(
            "youtube.com/shorts/x",
            "youtube.com/./shorts/x",
            "youtube.com/watch/../shorts/x",
            "youtube.com//shorts///x/",
            "youtube.com/../../shorts/x",
            "youtube.com/a/b/../../shorts/./x",
            "youtube.com/%2e/shorts/x",
            "youtube.com/%2E%2E/shorts/x",
        )
        assertKey("youtube.com/watch", "youtube.com/shorts/../watch")
    }

    @Test
    fun `percent-encoded and double-encoded paths are decoded`() {
        assertKey(
            "youtube.com/shorts/abc",
            "youtube.com/%73horts/%41bc",
            "youtube.com/%2573horts/abc",
            "youtube.com/sh%6Frts/abc",
            "youtube.com/shorts%2Fabc",
            "youtube.com/shorts;jsessionid=1/abc",
        )
        assertKey("example.com/%zz", "example.com/%ZZ")
    }

    @Test
    fun `percent-encoded and full-width hosts are decoded`() {
        assertKey(
            "youtube.com/shorts",
            "https://%79outube.com/shorts",
            "https://ｙｏｕｔｕｂｅ.com/shorts",
            "https://youtube。com/shorts",
            "https://YOUTUBE.com./shorts",
        )
        assertNull(UrlNormalizer.normalize("https://%2579outube.com/shorts"))
        assertNull(UrlNormalizer.normalize("https://youtube.com%2fshorts"))
    }

    @Test
    fun `internationalized hosts become punycode`() {
        val n = UrlNormalizer.normalize("https://bücher.de/Café")
        assertNotNull(n)
        assertEquals("xn--bcher-kva.de", n!!.host)
        assertEquals(IDN.toASCII("bücher.de"), n.host)
        assertEquals(listOf("café"), n.segments)
        assertEquals(n.host, UrlNormalizer.normalize("https://xn--bcher-kva.de")!!.host)
    }

    @Test
    fun `country second-level domains keep their registrable domain`() {
        assertEquals("naver.co.kr", UrlNormalizer.normalize("https://www.naver.co.kr")!!.registrableDomain)
        assertEquals("bar.co.kr", UrlNormalizer.normalize("https://foo.bar.co.kr/x")!!.registrableDomain)
        assertEquals("example.co.uk", UrlNormalizer.normalize("a.b.example.co.uk")!!.registrableDomain)
        assertEquals("naver.com", UrlNormalizer.normalize("cafe.naver.com")!!.registrableDomain)
        assertTrue(UrlNormalizer.matches("https://m.example.co.kr/a", "example.co.kr"))
        assertFalse(UrlNormalizer.matches("https://other.co.kr/a", "example.co.kr"))
        assertFalse(UrlNormalizer.matches("https://example.co.kr.evil.com/a", "example.co.kr"))
    }

    @Test
    fun `a public suffix alone is not a valid rule`() {
        assertNull(UrlNormalizer.normalize("co.kr"))
        assertNull(UrlNormalizer.normalize("https://com.au/x"))
        assertNull(UrlNormalizer.normalize("localhost"))
        assertNull(UrlNormalizer.normalize("com"))
        assertFalse(UrlNormalizer.matches("https://anything.co.kr", "co.kr"))
    }

    @Test
    fun `path rule matches mobile host and deeper paths but not a different path`() {
        val rule = "youtube.com/shorts"
        assertTrue(UrlNormalizer.matches("https://m.youtube.com/shorts/abc", rule))
        assertTrue(UrlNormalizer.matches("youtube.com/shorts", rule))
        assertTrue(UrlNormalizer.matches("https://www.youtube.com/Shorts/abc?feature=share", rule))
        assertFalse(UrlNormalizer.matches("https://youtube.com/watch?v=abc", rule))
        assertFalse(UrlNormalizer.matches("https://youtube.com/", rule))
        assertFalse(UrlNormalizer.matches("https://music.youtube.com/shorts/abc", rule))
        assertFalse(UrlNormalizer.matches("https://youtube.com/@channel/shorts", rule))
    }

    @Test
    fun `path rule does not match a longer first segment`() {
        assertFalse(UrlNormalizer.matches("youtube.com/shortsx", "youtube.com/shorts"))
        assertFalse(UrlNormalizer.matches("instagram.com/reelsabc", "instagram.com/reels"))
        assertFalse(UrlNormalizer.matches("youtube.com/shorts-guide", "youtube.com/shorts"))
    }

    @Test
    fun `host rule matches subdomains but not look-alike hosts`() {
        assertTrue(UrlNormalizer.matches("https://music.youtube.com/x", "youtube.com"))
        assertTrue(UrlNormalizer.matches("https://a.b.youtube.com", "youtube.com"))
        assertFalse(UrlNormalizer.matches("https://notyoutube.com", "youtube.com"))
        assertFalse(UrlNormalizer.matches("https://youtube.com.evil.com/shorts", "youtube.com"))
        assertFalse(UrlNormalizer.matches("https://evil.com/youtube.com", "youtube.com"))
        assertFalse(UrlNormalizer.matches("https://naver.com", "cafe.naver.com"))
        assertTrue(UrlNormalizer.matches("https://m.cafe.naver.com/ca-fe/web", "cafe.naver.com"))
    }

    @Test
    fun `backslashes tabs and view-source prefix do not bypass`() {
        assertKey(
            "youtube.com/shorts/x",
            "youtube.com\\shorts\\x",
            "https:\\\\youtube.com\\shorts\\x",
            "you\ttube.com/sho\nrts/x",
            "view-source:https://youtube.com/shorts/x",
        )
        assertNull(UrlNormalizer.normalize("javascript:alert(1)"))
        assertNull(UrlNormalizer.normalize("youtube shorts"))
        assertNull(UrlNormalizer.normalize(""))
    }

    // ---- property tests: seeded loops, deterministic ----

    private val hosts = listOf(
        "youtube.com", "instagram.com", "tiktok.com", "cafe.naver.com", "naver.co.kr",
        "a-b.example.co.uk", "facebook.com", "clip.naver.com",
    )
    private val segmentPool = listOf("shorts", "watch", "reels", "reel", "a", "b1", "video", "x_y", "feed", "v-2")

    private fun randomSegments(r: Random): List<String> =
        List(r.nextInt(5)) { if (r.nextInt(4) == 0) randomAlnum(r, 1 + r.nextInt(6)) else segmentPool[r.nextInt(segmentPool.size)] }

    private fun randomAlnum(r: Random, n: Int): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return String(CharArray(n) { chars[r.nextInt(chars.length)] })
    }

    private fun mangleCase(r: Random, s: String): String =
        s.map { if (r.nextBoolean()) it.uppercaseChar() else it }.joinToString("")

    private fun percentEncodeSome(r: Random, s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            if (c.isLetterOrDigit() && r.nextInt(3) == 0) {
                val digits = String.format("%02x", c.code)
                sb.append('%').append(if (r.nextBoolean()) digits.uppercase() else digits)
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun decorate(r: Random, host: String, segs: List<String>): String {
        val scheme = listOf("", "http://", "https://", "HTTPS://", "//")[r.nextInt(5)]
        val userinfo = if (r.nextInt(5) == 0) "user:pw@" else ""
        val prefix = listOf("", "www.", "m.", "www.m.", "mobile.", "WWW.")[r.nextInt(6)]
        var h = prefix + host
        if (r.nextBoolean()) h = mangleCase(r, h)
        if (r.nextInt(6) == 0) h += "."
        if (r.nextInt(5) == 0) h += ":443"
        val path = StringBuilder()
        for (seg in segs) {
            path.append(listOf("/", "/", "//", "\\")[r.nextInt(4)])
            if (r.nextInt(6) == 0) path.append(listOf("./", "x/../", "a/b/../../")[r.nextInt(3)])
            var s = seg
            if (r.nextBoolean()) s = mangleCase(r, s)
            if (r.nextInt(3) == 0) s = percentEncodeSome(r, s)
            path.append(s)
        }
        if (r.nextInt(3) == 0) path.append('/')
        val tail = (if (r.nextInt(3) == 0) "?a=1&b=/shorts" else "") + (if (r.nextInt(4) == 0) "#/watch" else "")
        return scheme + userinfo + h + path + tail
    }

    @Test
    fun `decorated variants of one url all normalize identically for 500 seeded random urls`() {
        val r = Random(20261209L)
        repeat(500) { i ->
            val host = hosts[r.nextInt(hosts.size)]
            val segs = randomSegments(r)
            val expected = UrlNormalizer.normalize(host + segs.joinToString("") { "/$it" })
            assertNotNull("canonical #$i", expected)
            repeat(3) {
                val decorated = decorate(r, host, segs)
                assertEquals("variant of #$i: $decorated", expected, UrlNormalizer.normalize(decorated))
            }
        }
    }

    @Test
    fun `normalization is idempotent for 500 seeded random urls`() {
        val r = Random(7L)
        repeat(500) { i ->
            val raw = decorate(r, hosts[r.nextInt(hosts.size)], randomSegments(r))
            val once = UrlNormalizer.normalize(raw)
            assertNotNull("#$i $raw", once)
            assertEquals("#$i $raw", once, UrlNormalizer.normalize(once!!.key))
        }
    }

    @Test
    fun `rule matching follows segment prefixes for 500 seeded random urls`() {
        val r = Random(99L)
        repeat(500) { i ->
            val host = hosts[r.nextInt(hosts.size)]
            val segs = randomSegments(r)
            val url = decorate(r, host, segs)
            val k = r.nextInt(segs.size + 1)
            val rule = host + segs.take(k).joinToString("") { "/$it" }
            assertTrue("#$i $url should match $rule", UrlNormalizer.matches(url, rule))
            // extending the last rule segment must not match
            if (k > 0) {
                val longer = host + segs.take(k - 1).joinToString("") { "/$it" } + "/" + segs[k - 1] + "x"
                assertFalse("#$i $url must not match $longer", UrlNormalizer.matches(url, longer))
            }
            // a rule deeper than the URL must not match
            val deeper = host + segs.joinToString("") { "/$it" } + "/zzz-deeper"
            assertFalse("#$i $url must not match $deeper", UrlNormalizer.matches(url, deeper))
            // look-alike hosts must not match the host rule
            assertFalse(UrlNormalizer.matches("not$host/x", host))
            assertFalse(UrlNormalizer.matches("$host.evil.com/" + segs.joinToString("/"), host))
        }
    }

    @Test
    fun `random garbage never throws and never yields an invalid host`() {
        val r = Random(4242L)
        val alphabet = "abcXYZ019./:?#@%\\-_ \t;=&+é한ｙ。[]"
        repeat(1500) {
            val raw = String(CharArray(r.nextInt(60)) { alphabet[r.nextInt(alphabet.length)] })
            val n = UrlNormalizer.normalize(raw) ?: return@repeat
            assertTrue(raw, n.host.isNotEmpty())
            assertTrue(raw, n.host == n.host.lowercase())
            assertTrue(raw, n.host.none { it in "/?#@:%\\ " })
            assertTrue(raw, n.host.endsWith(n.registrableDomain))
            assertTrue(raw, n.segments.none { it.isEmpty() || it == "." || it == ".." || it.contains('/') })
            assertEquals(raw, n, UrlNormalizer.normalize(n.key))
        }
    }
}
