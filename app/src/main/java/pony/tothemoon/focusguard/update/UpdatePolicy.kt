package pony.tothemoon.focusguard.update

/** A downloadable file attached to a GitHub release (public, unauthenticated). */
data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    /** GitHub's `digest` field, e.g. `sha256:<hex>`, when the API provides it. */
    val digest: String? = null,
)

enum class Sha256Verdict { NOT_PUBLISHED, MATCH, MISMATCH }

/**
 * Pure decisions of the self-update channel (no Android framework), so they run in JVM unit tests.
 * The update channel is the public GitHub Releases API: no token, no Authorization header.
 */
object UpdatePolicy {
    const val APK_ASSET_NAME = "DeepOff.apk"
    const val VERSION_ASSET_NAME = "version.json"
    const val RELEASES_LATEST_API =
        "https://api.github.com/repos/jeongchanho0914/deepoff-android/releases/latest"

    private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

    fun isNewerVersion(installedVersionCode: Int, latestVersionCode: Int, apkUrl: String): Boolean =
        apkUrl.isNotBlank() && latestVersionCode > installedVersionCode

    fun selectApkAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
        val candidates = assets.filter { it.isHttps() && it.name.endsWith(".apk", ignoreCase = true) }
        return candidates.firstOrNull { it.name.equals(APK_ASSET_NAME, ignoreCase = true) }
            ?: candidates.firstOrNull()
    }

    fun selectVersionAsset(assets: List<ReleaseAsset>): ReleaseAsset? =
        assets.firstOrNull { it.isHttps() && it.name.equals(VERSION_ASSET_NAME, ignoreCase = true) }

    /** Extracts the hex part of a `sha256:<hex>` digest; other algorithms are ignored. */
    fun sha256FromDigest(digest: String?): String? {
        val value = digest?.trim().orEmpty()
        if (!value.startsWith("sha256:", ignoreCase = true)) return null
        return value.substring("sha256:".length).trim().ifBlank { null }
    }

    /**
     * Compares every published hash (version.json `sha256`, GitHub asset digest) with the
     * downloaded file's hash. Blank values mean "not published"; a malformed value is a mismatch.
     */
    fun sha256Verdict(published: List<String?>, actualHex: String): Sha256Verdict {
        val declared = published.mapNotNull { it?.trim()?.takeIf { v -> v.isNotEmpty() } }
        if (declared.isEmpty()) return Sha256Verdict.NOT_PUBLISHED
        val ok = declared.all { SHA256_HEX.matches(it) && it.equals(actualHex, ignoreCase = true) }
        return if (ok) Sha256Verdict.MATCH else Sha256Verdict.MISMATCH
    }

    /** True when the archive and the installed app share at least one signing certificate. */
    fun isTrustedSignature(installedCerts: Set<String>, archiveCerts: Set<String>): Boolean {
        if (installedCerts.isEmpty() || archiveCerts.isEmpty()) return false
        return installedCerts.any { it in archiveCerts }
    }

    /** Request headers of the update channel. Never contains credentials. */
    fun requestHeaders(
        isGithubApi: Boolean,
        accept: String,
        userAgent: String,
        ifNoneMatch: String?,
        isFirstRequest: Boolean,
    ): Map<String, String> = buildMap {
        put("Accept", if (isGithubApi) accept else "*/*")
        put("User-Agent", userAgent)
        if (!ifNoneMatch.isNullOrBlank() && isFirstRequest) put("If-None-Match", ifNoneMatch) else put("Cache-Control", "no-cache")
        if (isGithubApi) put("X-GitHub-Api-Version", "2022-11-28")
    }

    private fun ReleaseAsset.isHttps(): Boolean = downloadUrl.startsWith("https://", ignoreCase = true)
}
