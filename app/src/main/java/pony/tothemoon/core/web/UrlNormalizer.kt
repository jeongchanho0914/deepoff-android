package pony.tothemoon.core.web

import java.io.ByteArrayOutputStream
import java.net.IDN
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.util.Locale

/**
 * A URL reduced to what blocking needs: a lowercase ASCII host without `www.`/`m.` prefixes, the
 * registrable domain of that host, and the decoded, dot-resolved path segments.
 */
data class NormalizedUrl(
    val host: String,
    val registrableDomain: String,
    val segments: List<String>,
) {
    /** `host` or `host/seg1/seg2`: the key persisted by the block lists. */
    val key: String get() = if (segments.isEmpty()) host else host + "/" + segments.joinToString("/")
}

/**
 * Pure URL normalization and rule matching (no Android classes, JVM-testable).
 *
 * Rules are plain strings: `youtube.com` blocks the registrable domain and all its subdomains,
 * `youtube.com/shorts` blocks that path prefix on that host (mobile and `www` spellings included).
 */
object UrlNormalizer {
    private const val MAX_DECODE_ROUNDS = 8
    private val SCHEME_REGEX = Regex("^[a-z][a-z0-9+.-]*://")
    /** "word:" not followed by a digit; a digit means "host:port". */
    private val OPAQUE_SCHEME_REGEX = Regex("^[a-z][a-z0-9+.-]*:(?![0-9])")
    private val STRIPPED_PREFIXES = listOf("www.", "m.", "mobile.")
    private val PORT_REGEX = Regex(":[0-9]*$")

    /**
     * Second-level public suffixes that need three labels to form a registrable domain. This is a
     * deliberately small subset of the Public Suffix List covering the markets DeepOff targets.
     */
    private val TWO_LEVEL_SUFFIXES: Set<String> = buildSet {
        addAll("co or go ne re pe ac hs ms es sc kg mil".split(' ').map { "$it.kr" })
        addAll("co org ac gov me ltd plc net sch".split(' ').map { "$it.uk" })
        addAll("com net org edu gov asn id".split(' ').map { "$it.au" })
        addAll("co ne or ac go ed gr lg".split(' ').map { "$it.jp" })
        addAll("com net org gov edu".split(' ').map { "$it.br" })
        addAll("co net org".split(' ').map { "$it.nz" })
        addAll("com net org gov edu".split(' ').map { "$it.cn" })
        addAll("com org edu gov".split(' ').map { "$it.tw" })
        addAll("com org edu gov net".split(' ').map { "$it.hk" })
        addAll("com edu gov".split(' ').map { "$it.sg" })
        addAll("co net org ac gov".split(' ').map { "$it.in" })
        addAll("co or ac go".split(' ').map { "$it.id" })
        addAll("com org gov".split(' ').map { "$it.mx" })
        addAll("com org gov net".split(' ').map { "$it.tr" })
        addAll("com org gov net".split(' ').map { "$it.ua" })
        addAll("co org gov ac".split(' ').map { "$it.za" })
        addAll("com org gov net".split(' ').map { "$it.ar" })
        addAll("com org gov net".split(' ').map { "$it.my" })
        addAll("com org gov net".split(' ').map { "$it.ph" })
        addAll("com org gov net".split(' ').map { "$it.vn" })
        addAll("co or ac go in".split(' ').map { "$it.th" })
    }

    /** Returns null when [raw] is not a URL or bare `host[/path]` with a usable host. */
    fun normalize(raw: String): NormalizedUrl? {
        // Browsers drop tab/CR/LF anywhere in a URL; any other whitespace means this is search text.
        var s = raw.trim().filterNot { it == '\t' || it == '\r' || it == '\n' }
        if (s.isEmpty() || s.any { it.isWhitespace() || it.isISOControl() }) return null
        s = s.replace('\\', '/')
        s = s.lowercase(Locale.ROOT).removePrefix("view-source:")
        s = s.substringBefore('#').substringBefore('?')
        val scheme = SCHEME_REGEX.find(s)
        if (scheme != null) {
            s = s.substring(scheme.value.length)
        } else if (s.startsWith("//")) {
            s = s.removePrefix("//")
        } else if (!s.substringBefore('/').contains('@') && OPAQUE_SCHEME_REGEX.containsMatchIn(s)) {
            return null // "mailto:x", "javascript:..." and friends are not web addresses
        }
        if (s.isEmpty()) return null

        val slash = s.indexOf('/')
        val authority = if (slash >= 0) s.substring(0, slash) else s
        val rawPath = if (slash >= 0) s.substring(slash) else ""

        val host = normalizeHost(authority) ?: return null
        val registrable = registrableDomain(host) ?: return null
        return NormalizedUrl(host, registrable, normalizeSegments(rawPath))
    }

    /** Parses a block-list rule with the same normalization as a URL. */
    fun parseRule(rule: String): NormalizedUrl? = normalize(rule)

    /**
     * Whether [url] falls under [rule].
     * - Host-only rule: the URL host is the rule host or one of its subdomains.
     * - Path rule: the URL host equals the rule host (after `www.`/`m.` stripping) and the rule's
     *   path segments are a prefix of the URL's segments, so `/shorts` never matches `/shortsx`.
     */
    fun matches(url: NormalizedUrl, rule: NormalizedUrl): Boolean {
        if (url.registrableDomain != rule.registrableDomain) return false
        if (rule.segments.isEmpty()) {
            return url.host == rule.host || url.host.endsWith("." + rule.host)
        }
        if (url.host != rule.host) return false
        if (url.segments.size < rule.segments.size) return false
        return rule.segments.indices.all { url.segments[it] == rule.segments[it] }
    }

    fun matches(rawUrl: String, rawRule: String): Boolean {
        val url = normalize(rawUrl) ?: return false
        val rule = parseRule(rawRule) ?: return false
        return matches(url, rule)
    }

    /** Registrable domain (eTLD+1) of an already normalized host, or null for a bare public suffix. */
    fun registrableDomain(host: String): String? {
        val labels = host.split('.')
        if (labels.size < 2 || labels.any { it.isEmpty() }) return null
        if (labels.all { l -> l.all { it.isDigit() } }) return host // IPv4
        val lastTwo = labels.takeLast(2).joinToString(".")
        if (lastTwo in TWO_LEVEL_SUFFIXES) {
            return if (labels.size >= 3) labels.takeLast(3).joinToString(".") else null
        }
        return lastTwo
    }

    private fun normalizeHost(authority: String): String? {
        var a = authority.substringAfterLast('@')
        if (a.startsWith("[")) return null // IPv6 literals are never short-form hosts
        a = a.replace(PORT_REGEX, "")
        a = percentDecode(a)
        if (a.any { it == '/' || it == '?' || it == '#' || it == '@' || it == ':' || it == '%' }) return null
        val ascii = runCatching { IDN.toASCII(a, IDN.ALLOW_UNASSIGNED) }.getOrNull() ?: return null
        var host = ascii.lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty() || host.startsWith('.') || host.contains("..")) return null
        if (host.any { !(it.isLetterOrDigit() || it == '-' || it == '.' || it == '_') }) return null
        var stripped = true
        while (stripped) {
            stripped = false
            for (prefix in STRIPPED_PREFIXES) {
                if (host.startsWith(prefix)) {
                    val rest = host.removePrefix(prefix)
                    if (registrableDomain(rest) != null) {
                        host = rest
                        stripped = true
                    }
                }
            }
        }
        return host
    }

    private fun normalizeSegments(rawPath: String): List<String> {
        if (rawPath.isEmpty()) return emptyList()
        var path = rawPath
        for (round in 0 until MAX_DECODE_ROUNDS) {
            val decoded = percentDecode(path)
            if (decoded == path) break
            path = decoded
        }
        path = Normalizer.normalize(path, Normalizer.Form.NFKC).lowercase(Locale.ROOT).replace('\\', '/')
        val out = ArrayList<String>()
        for (part in path.split('/')) {
            val seg = part.substringBefore(';').trim()
            when (seg) {
                "", "." -> Unit
                ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
                else -> out.add(seg)
            }
        }
        return out
    }

    /** Decodes valid `%XX` UTF-8 sequences; malformed escapes are kept literally. */
    internal fun percentDecode(input: String): String {
        if (!input.contains('%')) return input
        val out = StringBuilder(input.length)
        val bytes = ByteArrayOutputStream()
        fun flush() {
            if (bytes.size() == 0) return
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)
            out.append(decoder.decode(ByteBuffer.wrap(bytes.toByteArray())))
            bytes.reset()
        }
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '%' && i + 2 < input.length && hex(input[i + 1]) >= 0 && hex(input[i + 2]) >= 0) {
                bytes.write(hex(input[i + 1]) * 16 + hex(input[i + 2]))
                i += 3
            } else {
                flush()
                out.append(c)
                i++
            }
        }
        flush()
        return out.toString()
    }

    private fun hex(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> -1
    }
}
