package pony.tothemoon.focusguard.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val hash = "a".repeat(64)

    private fun asset(name: String, url: String = "https://github.com/x/y/releases/download/v1/$name") =
        ReleaseAsset(name, url)

    @Test
    fun `updateAvailableOnlyWhenReleaseVersionIsHigherAndHasApk`() {
        assertTrue(UpdatePolicy.isNewerVersion(64004, 64005, "https://x/a.apk"))
        assertFalse(UpdatePolicy.isNewerVersion(64004, 64004, "https://x/a.apk"))
        assertFalse(UpdatePolicy.isNewerVersion(64004, 63000, "https://x/a.apk"))
        assertFalse(UpdatePolicy.isNewerVersion(64004, 64005, ""))
        assertFalse(UpdatePolicy.isNewerVersion(64004, 64005, "  "))
    }

    @Test
    fun `apkAssetPrefersStableNameThenAnyHttpsApk`() {
        val other = asset("Other.apk")
        val stable = asset("DeepOff.apk")
        assertEquals(stable, UpdatePolicy.selectApkAsset(listOf(other, asset("notes.txt"), stable)))
        assertEquals(other, UpdatePolicy.selectApkAsset(listOf(asset("notes.txt"), other)))
        assertNull(UpdatePolicy.selectApkAsset(listOf(asset("notes.txt"), asset("version.json"))))
        assertNull(UpdatePolicy.selectApkAsset(listOf(asset("DeepOff.apk", "http://insecure/DeepOff.apk"))))
        assertNull(UpdatePolicy.selectApkAsset(emptyList()))
    }

    @Test
    fun `versionJsonAssetIsFoundCaseInsensitively`() {
        val v = asset("Version.JSON")
        assertEquals(v, UpdatePolicy.selectVersionAsset(listOf(asset("DeepOff.apk"), v)))
        assertNull(UpdatePolicy.selectVersionAsset(listOf(asset("DeepOff.apk"))))
    }

    @Test
    fun `sha256MatchesWhenDeclaredHashEqualsDownloadedHash`() {
        assertEquals(Sha256Verdict.MATCH, UpdatePolicy.sha256Verdict(listOf(hash.uppercase()), hash))
        val digest = UpdatePolicy.sha256FromDigest("sha256:$hash")
        assertEquals(Sha256Verdict.MATCH, UpdatePolicy.sha256Verdict(listOf(hash, digest), hash))
        assertEquals(Sha256Verdict.MISMATCH, UpdatePolicy.sha256Verdict(listOf("b".repeat(64)), hash))
        assertEquals(Sha256Verdict.MISMATCH, UpdatePolicy.sha256Verdict(listOf(hash, "b".repeat(64)), hash))
        assertNull(UpdatePolicy.sha256FromDigest("sha512:abcd"))
    }

    @Test
    fun `sha256IsSkippedWhenNoHashIsPublished`() {
        assertEquals(Sha256Verdict.NOT_PUBLISHED, UpdatePolicy.sha256Verdict(emptyList(), hash))
        assertEquals(Sha256Verdict.NOT_PUBLISHED, UpdatePolicy.sha256Verdict(listOf(null, "", "  "), hash))
    }

    @Test
    fun `malformedSha256IsRejectedNotIgnored`() {
        assertEquals(Sha256Verdict.MISMATCH, UpdatePolicy.sha256Verdict(listOf("not-a-hash"), hash))
        assertEquals(Sha256Verdict.MISMATCH, UpdatePolicy.sha256Verdict(listOf("abc"), "abc"))
    }

    @Test
    fun `apkSignedWithSameCertificateIsTrusted`() {
        assertTrue(UpdatePolicy.isTrustedSignature(setOf("AA", "BB"), setOf("CC", "BB")))
    }

    @Test
    fun `apkSignedWithDifferentOrMissingCertificateIsRejected`() {
        assertFalse(UpdatePolicy.isTrustedSignature(setOf("AA"), setOf("BB")))
        assertFalse(UpdatePolicy.isTrustedSignature(emptySet(), setOf("BB")))
        assertFalse(UpdatePolicy.isTrustedSignature(setOf("AA"), emptySet()))
        assertFalse(UpdatePolicy.isTrustedSignature(emptySet(), emptySet()))
    }

    @Test
    fun `updateRequestsCarryNoAuthorizationHeader`() {
        for (api in listOf(true, false)) for (first in listOf(true, false)) {
            val h = UpdatePolicy.requestHeaders(api, "application/vnd.github+json", "DeepOff-Updater/1", "etag", first)
            assertFalse(h.keys.any { it.equals("Authorization", ignoreCase = true) })
        }
        assertEquals(
            "https://api.github.com/repos/jeongchanho0914/deepoff-android/releases/latest",
            UpdatePolicy.RELEASES_LATEST_API,
        )
    }
}
