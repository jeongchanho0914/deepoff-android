package pony.tothemoon.focusguard.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

private const val MAX_AVATAR_DIMENSION = 256
private const val MAX_FAVICON_DIMENSION = 128
private const val MAX_FAVICON_BYTES = 512 * 1024
private const val MAX_FAILED_HOSTS = 200

private object ProfileAvatarMemoryCache {
    private const val MAX_ENTRIES = 64
    private val bitmapCache = LruCache<Int, ImageBitmap>(MAX_ENTRIES)

    fun get(key: Int): ImageBitmap? = synchronized(bitmapCache) {
        bitmapCache.get(key)
    }

    fun put(key: Int, bitmap: ImageBitmap) {
        synchronized(bitmapCache) {
            bitmapCache.put(key, bitmap)
        }
    }
}

private object FaviconMemoryCache {
    private const val MAX_ENTRIES = 120
    private const val FAIL_RETRY_MS = 60_000L
    private val bitmapCache = LruCache<String, ImageBitmap>(MAX_ENTRIES)
    private val failedHostsAt = ConcurrentHashMap<String, Long>()

    fun get(host: String): ImageBitmap? = synchronized(bitmapCache) {
        bitmapCache.get(host)
    }

    fun put(host: String, bitmap: ImageBitmap) {
        failedHostsAt.remove(host)
        synchronized(bitmapCache) {
            bitmapCache.put(host, bitmap)
        }
    }

    fun isRecentlyFailed(host: String): Boolean {
        val failedAt = failedHostsAt[host] ?: return false
        return (System.currentTimeMillis() - failedAt) < FAIL_RETRY_MS
    }

    fun markFailed(host: String) {
        val now = System.currentTimeMillis()
        if (failedHostsAt.size >= MAX_FAILED_HOSTS) {
            failedHostsAt.entries.removeIf { (_, ts) -> (now - ts) >= FAIL_RETRY_MS }
            if (failedHostsAt.size >= MAX_FAILED_HOSTS) {
                failedHostsAt.clear()
            }
        }
        failedHostsAt[host] = now
    }
}

private fun decodeSampledImageBitmap(bytes: ByteArray, maxDimension: Int): ImageBitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val rawWidth = bounds.outWidth
    val rawHeight = bounds.outHeight
    if (rawWidth <= 0 || rawHeight <= 0) return null

    var sampleSize = 1
    while (
        sampleSize < (1 shl 20) &&
        (rawWidth / sampleSize > maxDimension || rawHeight / sampleSize > maxDimension)
    ) {
        sampleSize *= 2
    }

    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)?.asImageBitmap()
}

private fun isBlockedHost(rawHost: String): Boolean {
    val host = rawHost.trim().lowercase().removeSurrounding("[", "]")
    if (host.isEmpty()) return true
    if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
    // Reject IPv6 literals (including ::1, link-local, unique-local)
    if (host == "::1" || host.contains(':')) return true
    // Explicitly reject private / loopback / link-local prefixes
    if (host.startsWith("127.") ||
        host.startsWith("10.") ||
        host.startsWith("192.168.") ||
        host.startsWith("169.254.") ||
        host.startsWith("0.")
    ) return true
    val parts = host.split('.')
    if (parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.all { it.isDigit() } }) {
        // Reject all raw IPv4 literals (including 172.16-31.*)
        return true
    }
    // Reject integer or hex IP literals
    if (host.all { it.isDigit() } ||
        (host.startsWith("0x") && host.length > 2 && host.drop(2).all { it in '0'..'9' || it in 'a'..'f' })
    ) {
        return true
    }
    return false
}

private fun parseSafeHttpsUrl(rawUrl: String): URL? {
    val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return null
    if (!parsed.protocol.equals("https", ignoreCase = true)) return null
    val host = parsed.host?.trim().orEmpty()
    if (isBlockedHost(host)) return null
    return parsed
}

private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var totalRead = 0
    while (true) {
        val count = input.read(buffer)
        if (count == -1) break
        totalRead += count
        if (totalRead > maxBytes) return null
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

private fun fetchBitmapWithRedirects(initialUrl: String): ImageBitmap? {
    var currentUrl = parseSafeHttpsUrl(initialUrl) ?: return null
    repeat(4) {
        val conn = (currentUrl.openConnection() as? HttpURLConnection ?: return null).apply {
            connectTimeout = 5_000
            readTimeout = 5_000
            instanceFollowRedirects = false
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
            setRequestProperty("Accept", "image/webp,image/png,image/*,*/*;q=0.8")
        }
        try {
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")?.takeIf { it.isNotBlank() } ?: return null
                val resolved = runCatching { URL(currentUrl, loc).toString() }.getOrNull() ?: return null
                currentUrl = parseSafeHttpsUrl(resolved) ?: return null
            } else if (code in 200..299) {
                val contentType = conn.contentType?.lowercase().orEmpty()
                if (contentType.startsWith("text/html")) return null
                val contentLength = conn.contentLengthLong
                if (contentLength > MAX_FAVICON_BYTES) return null
                val bytes = conn.inputStream.use { readBoundedBytes(it, MAX_FAVICON_BYTES) } ?: return null
                if (bytes.isEmpty()) return null
                return decodeSampledImageBitmap(bytes, MAX_FAVICON_DIMENSION)
            } else {
                return null
            }
        } finally {
            conn.disconnect()
        }
    }
    return null
}

private fun normalizeFaviconHost(raw: String): String {
    return raw.trim()
        .lowercase()
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringBefore(':')
        .trim()
}

@Composable
fun ProfileAvatar(
    photoBase64: String,
    fallbackName: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    characterId: String? = null,
) {
    val palette = LocalDeepOffPalette.current
    // A chosen profile character wins over a photo: it is the user's explicit pick and what friends should see.
    val character = remember(characterId) { pony.tothemoon.core.friendalarm.ProfileCharacter.fromIdOrNull(characterId) }
    if (character != null) {
        CharacterAvatar(character, size = size, modifier = modifier)
        return
    }
    val trimmed = remember(photoBase64) { photoBase64.trim() }
    val cacheKey = remember(trimmed) { trimmed.hashCode() }
    var decodedBitmap by remember(trimmed) {
        mutableStateOf(if (trimmed.isNotEmpty()) ProfileAvatarMemoryCache.get(cacheKey) else null)
    }

    LaunchedEffect(trimmed) {
        if (trimmed.isEmpty()) {
            decodedBitmap = null
            return@LaunchedEffect
        }
        val cached = ProfileAvatarMemoryCache.get(cacheKey)
        if (cached != null) {
            decodedBitmap = cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.Default) {
            runCatching {
                val payload = trimmed.substringAfter("base64,", trimmed)
                val bytes = Base64.decode(payload, Base64.DEFAULT)
                decodeSampledImageBitmap(bytes, MAX_AVATAR_DIMENSION)
            }.getOrNull()
        }
        if (decoded != null) {
            ProfileAvatarMemoryCache.put(cacheKey, decoded)
            decodedBitmap = decoded
        } else {
            decodedBitmap = null
        }
    }

    val avatarBitmap = decodedBitmap
    if (avatarBitmap != null) {
        Image(
            bitmap = avatarBitmap,
            contentDescription = fallbackName.ifBlank { "프로필 사진" },
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(0.75.dp, palette.divider, CircleShape),
        )
    } else {
        val initial = remember(fallbackName) {
            fallbackName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
        }
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(palette.accentSoft)
                .border(0.75.dp, palette.accent.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                color = palette.accent,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun WebsiteFavicon(
    host: String,
    size: Dp = 30.dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current
    val cleanHost = remember(host) { normalizeFaviconHost(host) }
    var bitmap by remember(cleanHost) {
        mutableStateOf(if (cleanHost.isNotEmpty()) FaviconMemoryCache.get(cleanHost) else null)
    }

    LaunchedEffect(cleanHost) {
        if (cleanHost.isEmpty()) return@LaunchedEffect
        val cached = FaviconMemoryCache.get(cleanHost)
        if (cached != null) {
            bitmap = cached
            return@LaunchedEffect
        }
        if (FaviconMemoryCache.isRecentlyFailed(cleanHost)) return@LaunchedEffect

        val loaded = withContext(Dispatchers.IO) {
            val candidates = listOf(
                "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://${Uri.encode(cleanHost)}&size=64",
                "https://icons.duckduckgo.com/ip3/${Uri.encode(cleanHost)}.ico",
                "https://${cleanHost}/favicon.ico",
            )
            var decoded: ImageBitmap? = null
            for (candidateUrl in candidates) {
                decoded = runCatching { fetchBitmapWithRedirects(candidateUrl) }.getOrNull()
                if (decoded != null) break
            }
            decoded
        }

        if (loaded != null) {
            FaviconMemoryCache.put(cleanHost, loaded)
            bitmap = loaded
        } else {
            FaviconMemoryCache.markFailed(cleanHost)
        }
    }

    val shape = RoundedCornerShape(8.dp)
    val loadedBitmap = bitmap
    if (loadedBitmap != null) {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Color(0xFFF5F6F8))
                .border(0.5.dp, palette.divider, shape)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = loadedBitmap,
                contentDescription = cleanHost,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        val letter = remember(cleanHost) {
            cleanHost.removePrefix("www.").removePrefix("m.")
                .firstOrNull()?.uppercaseChar()?.toString() ?: "W"
        }
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(palette.accentSoft)
                .border(0.5.dp, palette.accent.copy(alpha = 0.28f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = letter,
                color = palette.accent,
                fontSize = (size.value * 0.44f).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
