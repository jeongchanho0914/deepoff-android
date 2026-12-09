package pony.tothemoon.focusguard.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import org.json.JSONObject
import pony.tothemoon.focusguard.BuildConfig
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ResolvedFeatureAccess(
    val allowReservation: Boolean = false,
    val allowStats: Boolean = false,
    val allowGrayscale: Boolean = false,
)

data class FeatureAccessConfig(
    val allowAllReservation: Boolean = false,
    val allowAllStats: Boolean = false,
    val allowAllGrayscale: Boolean = false,
    val approvedDevices: Map<String, Set<String>> = emptyMap(),
) {
    fun resolveForDevice(deviceCode: String): ResolvedFeatureAccess {
        val deviceGrants = approvedDevices[deviceCode.uppercase()].orEmpty()
        val hasAll = "all" in deviceGrants
        val canReservation = allowAllReservation || hasAll || "reservation" in deviceGrants
        val canStats = allowAllStats || hasAll || "stats" in deviceGrants
        val canGrayscale = allowAllGrayscale || hasAll || "grayscale" in deviceGrants
        return ResolvedFeatureAccess(
            allowReservation = canReservation,
            allowStats = canStats,
            allowGrayscale = canGrayscale,
        )
    }
}

data class WhatsNewSlide(
    val title: String,
    val description: String,
    val highlights: List<String>,
)

data class ChangelogEntry(
    val versionName: String,
    val date: String,
    val summary: String,
    val items: List<String>,
)

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    /** Hex SHA-256 of the APK from version.json or the GitHub asset digest; blank when not published. */
    val apkSha256: String = "",
    val releaseNotes: String = "",
    val forceUpdate: Boolean = false,
    val minSupportedVersionCode: Int = 0,
    val servicePaused: Boolean = false,
    val pauseTitle: String = "",
    val pauseMessage: String = "",
    val featureAccess: FeatureAccessConfig = FeatureAccessConfig(),
    val showWhatsNew: Boolean = false,
    val whatsNewSlides: List<WhatsNewSlide> = emptyList(),
    val changelogHistory: List<ChangelogEntry> = emptyList(),
)

data class UpdateUiState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0, // 0..100
    val latestInfo: AppUpdateInfo? = null,
    val hasUpdate: Boolean = false,
    val isUpdateReadyToInstall: Boolean = false,
    val isForceUpdateRequired: Boolean = false,
    val isServicePaused: Boolean = false,
    val pauseTitle: String = "",
    val pauseMessage: String = "",
    val deviceCode: String = "",
    val allowReservation: Boolean = true,
    val allowStats: Boolean = true,
    val allowGrayscale: Boolean = true,
    val userEnableReservation: Boolean = false,
    val userEnableStats: Boolean = false,
    val userEnableGrayscale: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String? = null,
) {
    val effectiveReservation: Boolean get() = userEnableReservation
    val effectiveStats: Boolean get() = userEnableStats
    val effectiveGrayscale: Boolean get() = userEnableGrayscale
}

/**
 * APK 직접 설치형(공개 GitHub Releases / Google Drive / 일반 JSON) 자체 업데이트 엔진.
 * - 공개 GitHub Releases API(`api.github.com/repos/.../releases/latest`)를 토큰 없이 읽어
 *   version.json & .apk 에셋을 받습니다. (Authorization 헤더·토큰 없음)
 * - 다운로드한 APK는 SHA-256(공개된 경우)과 설치된 앱과 같은 서명 인증서인지 확인한 뒤에만 사용합니다.
 * - Google Drive 공유 링크 자동 직접 다운로드 변환도 함께 지원
 */
object AppUpdateManager {

    private val DRIVE_FILE_REGEX = Regex("drive\\.google\\.com/file/d/([a-zA-Z0-9_-]+)")
    private val DRIVE_ID_QUERY_REGEX = Regex("[?&]id=([a-zA-Z0-9_-]+)")
    private const val ETAG_PREFS_NAME = "deepoff_update_etag_cache"
    private const val KEY_ETAG = "release_etag"
    private const val KEY_CACHED_JSON = "cached_version_json"
    private const val KEY_CACHED_APK_URL = "cached_apk_url"
    private const val KEY_CACHED_APK_SHA256 = "cached_apk_sha256"
    private const val KEY_CACHED_MANIFEST_URL = "cached_manifest_url"

    @Volatile
    private var memEtag: String? = null
    @Volatile
    private var memCachedInfo: AppUpdateInfo? = null
    @Volatile
    private var memManifestUrl: String? = null

    val DEFAULT_V6_WHATS_NEW_SLIDES: List<WhatsNewSlide> = listOf(
        WhatsNewSlide(
            title = "친구 리더보드 & 실시간 집중 현황",
            description = "구글 또는 이메일 계정으로 로그인하고 친구 코드를 공유해 서로의 집중 시간을 응원하세요.",
            highlights = listOf(
                "고유 친구 코드(DO-XXXXXX)로 간편하게 친구 추가",
                "오늘/이번 주 집중 시간·연속 달성일 실시간 비교",
                "오프라인에서도 기존 로그인과 잠금 기능 100% 유지",
            ),
        ),
        WhatsNewSlide(
            title = "더 가볍고 집중에 특화된 v6.0 경험",
            description = "불필요한 AI 상담 탭을 덜어내고, 폰 잠금·앱 잠금·뽀모도로·덤폰 모드의 완성도를 끌어올렸습니다.",
            highlights = listOf(
                "핵심 집중 도구 중심의 깔끔한 내비게이션",
                "잠금 중에도 Shizuku 무음 업데이트 및 백그라운드 사전 다운로드 지원",
                "설정에서 버전별 업데이트 내역(Changelog) 언제든 확인",
            ),
        ),
        WhatsNewSlide(
            title = "강력한 잠금 & 보안 업데이트 엔진",
            description = "긴급 패치나 필수 업데이트가 배포되면 잠금 세션 중에도 안전하게 최신 버전을 준비합니다.",
            highlights = listOf(
                "Shizuku 연동 기기는 잠금 중에도 백그라운드 즉시 무음 설치",
                "일반 기기는 잠금 중 사전 다운로드 후 잠금 해제 시 바로 설치",
                "강제 업데이트 설치 시 시스템 설치 화면만 일시 허용",
            ),
        ),
    )

    val DEFAULT_CHANGELOG_HISTORY: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            versionName = "6.0.0-pro",
            date = "2026-12-02",
            summary = "친구 리더보드, Firebase 계정 연동, 잠금 중 강제 OTA 및 UX 전면 개편",
            items = listOf(
                "Google / 이메일 로그인(Firebase Auth) 및 오프라인 캐시 로그인 지원",
                "친구 코드(DO-XXXXXX) 기반 친구 추가 및 오늘/주간 집중 리더보드 신설",
                "AI 상담사 기능 제거 및 핵심 집중 기능 중심으로 UI 경량화",
                "잠금 중 강제 업데이트 지원 (Shizuku 무음 설치 + 비-Shizuku 백그라운드 사전 다운로드)",
                "새 기능 안내(What's New) 슬라이드 및 설정 내 업데이트 내역 추가",
            ),
        ),
        ChangelogEntry(
            versionName = "5.0.4-pro",
            date = "2026-11-29",
            summary = "잠금 안정성 개선 및 Shizuku 흑백/저채도 모드 고도화",
            items = listOf(
                "Shizuku 1회 연동 기반 시스템 흑백/저채도 모드 안정화",
                "GitHub Private Releases 기반 자체 OTA 업데이트 및 무음 설치 개선",
                "덤폰 모드 및 홈 위젯 반응성 개선",
            ),
        ),
    )

    fun normalizeDirectDownloadUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val fileMatch = DRIVE_FILE_REGEX.find(trimmed)
        if (fileMatch != null) {
            val id = fileMatch.groupValues[1]
            return "https://drive.google.com/uc?export=download&confirm=t&id=$id"
        }
        if (trimmed.contains("drive.google.com")) {
            val idMatch = DRIVE_ID_QUERY_REGEX.find(trimmed)
            if (idMatch != null) {
                val id = idMatch.groupValues[1]
                return "https://drive.google.com/uc?export=download&confirm=t&id=$id"
            }
        }
        return trimmed
    }

    private fun openWithRedirects(
        startUrl: String,
        accept: String,
        ifNoneMatch: String? = null,
    ): HttpURLConnection {
        var currentUrl = startUrl
        var redirects = 0
        while (true) {
            val parsed = runCatching { URL(currentUrl) }.getOrNull()
            val isGithubApi = parsed?.protocol.equals("https", true) &&
                parsed?.host.equals("api.github.com", true)
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                UpdatePolicy.requestHeaders(
                    isGithubApi = isGithubApi,
                    accept = accept,
                    userAgent = "DeepOff-Updater/${BuildConfig.VERSION_NAME}",
                    ifNoneMatch = ifNoneMatch,
                    isFirstRequest = redirects == 0,
                ).forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308) && redirects < 6) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("업데이트 리다이렉트 오류")
                // 상대 경로 Location 리다이렉트도 안전하게 해석
                currentUrl = URL(URL(currentUrl), loc).toString()
                redirects++
                continue
            }
            return conn
        }
    }

    private fun loadCachedEtagAndInfo(context: Context?, manifestUrl: String): Pair<String?, AppUpdateInfo?> {
        if (memManifestUrl == manifestUrl && memCachedInfo != null && !memEtag.isNullOrBlank()) {
            return memEtag to memCachedInfo
        }
        val prefs = context?.getSharedPreferences(ETAG_PREFS_NAME, Context.MODE_PRIVATE) ?: return null to null
        val savedUrl = prefs.getString(KEY_CACHED_MANIFEST_URL, null)
        if (savedUrl != manifestUrl) return null to null
        val etag = prefs.getString(KEY_ETAG, null)?.takeIf { it.isNotBlank() } ?: return null to null
        val jsonStr = prefs.getString(KEY_CACHED_JSON, null)?.takeIf { it.isNotBlank() } ?: return null to null
        val cachedApkUrl = prefs.getString(KEY_CACHED_APK_URL, null).orEmpty()
        val cachedSha = prefs.getString(KEY_CACHED_APK_SHA256, null).orEmpty()
        val parsed = runCatching {
            val base = parseVersionJson(JSONObject(jsonStr))
            base.copy(
                apkUrl = cachedApkUrl.ifBlank { base.apkUrl },
                apkSha256 = base.apkSha256.ifBlank { cachedSha },
            )
        }.getOrNull() ?: return null to null
        memManifestUrl = manifestUrl
        memEtag = etag
        memCachedInfo = parsed
        return etag to parsed
    }

    private fun saveCachedEtagAndInfo(
        context: Context?,
        manifestUrl: String,
        etag: String?,
        rawVersionJson: String,
        resolvedInfo: AppUpdateInfo,
    ) {
        if (etag.isNullOrBlank()) return
        memManifestUrl = manifestUrl
        memEtag = etag
        memCachedInfo = resolvedInfo
        val prefs = context?.getSharedPreferences(ETAG_PREFS_NAME, Context.MODE_PRIVATE) ?: return
        prefs.edit()
            .putString(KEY_CACHED_MANIFEST_URL, manifestUrl)
            .putString(KEY_ETAG, etag)
            .putString(KEY_CACHED_JSON, rawVersionJson)
            .putString(KEY_CACHED_APK_URL, resolvedInfo.apkUrl)
            .putString(KEY_CACHED_APK_SHA256, resolvedInfo.apkSha256)
            .apply()
    }

    suspend fun fetchLatestInfo(
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
        context: Context? = null,
        force: Boolean = false,
    ): AppUpdateInfo? =
        withContext(Dispatchers.IO) {
            val directUrl = normalizeDirectDownloadUrl(manifestUrl)
            if (directUrl.isBlank()) return@withContext null

            val (savedEtag, cachedInfo) = if (force) {
                null to null
            } else {
                loadCachedEtagAndInfo(context, directUrl)
            }

            // 공개 GitHub Releases API 경로 지원 (ETag 304 캐시로 Rate Limit 0 소모)
            val parsedDirect = runCatching { URL(directUrl) }.getOrNull()
            if (parsedDirect != null &&
                parsedDirect.protocol.equals("https", true) &&
                parsedDirect.host.equals("api.github.com", true) &&
                parsedDirect.path.contains("/releases/latest")
            ) {
                return@withContext fetchFromGithubLatestRelease(
                    releaseApiUrl = directUrl,
                    context = context,
                    savedEtag = savedEtag,
                    cachedInfo = cachedInfo,
                )
            }

            val conn = openWithRedirects(
                startUrl = directUrl,
                accept = "application/json",
                ifNoneMatch = savedEtag,
            )
            try {
                if (conn.responseCode == HttpURLConnection.HTTP_NOT_MODIFIED && cachedInfo != null) {
                    return@withContext cachedInfo
                }
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("업데이트 서버 응답 오류 (${conn.responseCode})")
                }
                val etag = conn.getHeaderField("ETag")?.trim()
                val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                val parsed = parseVersionJson(JSONObject(body))
                saveCachedEtagAndInfo(context, directUrl, etag, body, parsed)
                parsed
            } finally {
                conn.disconnect()
            }
        }

    private fun fetchFromGithubLatestRelease(
        releaseApiUrl: String,
        context: Context?,
        savedEtag: String?,
        cachedInfo: AppUpdateInfo?,
    ): AppUpdateInfo? {
        val conn = openWithRedirects(
            startUrl = releaseApiUrl,
            accept = "application/vnd.github+json",
            ifNoneMatch = savedEtag,
        )
        val (releaseJson, releaseEtag) = try {
            if (conn.responseCode == HttpURLConnection.HTTP_NOT_MODIFIED && cachedInfo != null) {
                return cachedInfo
            }
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("업데이트 확인 실패 (${conn.responseCode})")
            }
            val etag = conn.getHeaderField("ETag")?.trim()
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            JSONObject(body) to etag
        } finally {
            conn.disconnect()
        }

        val assetsJson = releaseJson.optJSONArray("assets") ?: return null
        val assets = (0 until assetsJson.length()).mapNotNull { i ->
            val a = assetsJson.optJSONObject(i) ?: return@mapNotNull null
            ReleaseAsset(
                name = a.optString("name", ""),
                downloadUrl = a.optString("browser_download_url", ""),
                digest = a.optString("digest", "").ifBlank { null },
            )
        }
        val versionAsset = UpdatePolicy.selectVersionAsset(assets)
        val apkAsset = UpdatePolicy.selectApkAsset(assets)

        if (versionAsset != null) {
            val vConn = openWithRedirects(versionAsset.downloadUrl, accept = "application/octet-stream")
            try {
                if (vConn.responseCode in 200..299) {
                    val vBody = BufferedReader(InputStreamReader(vConn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    val parsed = parseVersionJson(JSONObject(vBody))
                    // 공개 저장소: 로그인 없이 받을 수 있는 브라우저 다운로드 URL을 그대로 사용
                    val resolved = parsed.copy(
                        apkUrl = apkAsset?.downloadUrl ?: parsed.apkUrl,
                        apkSha256 = parsed.apkSha256.ifBlank { UpdatePolicy.sha256FromDigest(apkAsset?.digest).orEmpty() },
                    )
                    saveCachedEtagAndInfo(context, releaseApiUrl, releaseEtag, vBody, resolved)
                    return resolved
                }
            } finally {
                vConn.disconnect()
            }
        }

        return null
    }

    private fun parseVersionJson(json: JSONObject): AppUpdateInfo {
        val faObj = json.optJSONObject("featureAccess")
        val approvedMap = mutableMapOf<String, Set<String>>()
        if (faObj != null) {
            val devicesObj = faObj.optJSONObject("approvedDevices")
            if (devicesObj != null) {
                val keys = devicesObj.keys()
                while (keys.hasNext()) {
                    val devKey = keys.next().trim().uppercase()
                    val arr = devicesObj.optJSONArray(devKey)
                    if (devKey.isNotBlank() && arr != null) {
                        val grants = mutableSetOf<String>()
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i, "").trim().lowercase()
                            if (item.isNotBlank()) grants.add(item)
                        }
                        approvedMap[devKey] = grants
                    }
                }
            }
        }
        val featureAccess = FeatureAccessConfig(
            allowAllReservation = faObj?.optBoolean("allowAllReservation", false) ?: false,
            allowAllStats = faObj?.optBoolean("allowAllStats", false) ?: false,
            allowAllGrayscale = faObj?.optBoolean("allowAllGrayscale", false) ?: false,
            approvedDevices = approvedMap,
        )

        val whatsNewSlides = mutableListOf<WhatsNewSlide>()
        val slidesArr = json.optJSONArray("whatsNewSlides")
        if (slidesArr != null) {
            for (i in 0 until slidesArr.length()) {
                val obj = slidesArr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim()
                val description = obj.optString("description", "").trim()
                val highlights = mutableListOf<String>()
                val hArr = obj.optJSONArray("highlights")
                if (hArr != null) {
                    for (j in 0 until hArr.length()) {
                        val h = hArr.optString(j, "").trim()
                        if (h.isNotBlank()) highlights.add(h)
                    }
                }
                if (title.isNotBlank()) {
                    whatsNewSlides.add(
                        WhatsNewSlide(
                            title = title,
                            description = description,
                            highlights = highlights,
                        ),
                    )
                }
            }
        }

        val changelogHistory = mutableListOf<ChangelogEntry>()
        val changelogArr = json.optJSONArray("changelogHistory")
        if (changelogArr != null) {
            for (i in 0 until changelogArr.length()) {
                val obj = changelogArr.optJSONObject(i) ?: continue
                val ver = obj.optString("versionName", "").trim()
                val date = obj.optString("date", "").trim()
                val summary = obj.optString("summary", "").trim()
                val items = mutableListOf<String>()
                val itemsArr = obj.optJSONArray("items")
                if (itemsArr != null) {
                    for (j in 0 until itemsArr.length()) {
                        val item = itemsArr.optString(j, "").trim()
                        if (item.isNotBlank()) items.add(item)
                    }
                }
                if (ver.isNotBlank()) {
                    changelogHistory.add(
                        ChangelogEntry(
                            versionName = ver,
                            date = date,
                            summary = summary,
                            items = items,
                        ),
                    )
                }
            }
        }

        return AppUpdateInfo(
            versionCode = json.optInt("versionCode", BuildConfig.VERSION_CODE),
            versionName = json.optString("versionName", BuildConfig.VERSION_NAME),
            apkUrl = json.optString("apkUrl", "").trim(),
            apkSha256 = json.optString("sha256", "").trim(),
            releaseNotes = json.optString("releaseNotes", "").trim(),
            forceUpdate = json.optBoolean("forceUpdate", false),
            minSupportedVersionCode = json.optInt("minSupportedVersionCode", 0),
            servicePaused = json.optBoolean("servicePaused", false),
            pauseTitle = json.optString("pauseTitle", "").trim(),
            pauseMessage = json.optString("pauseMessage", "").trim(),
            featureAccess = featureAccess,
            showWhatsNew = json.optBoolean("showWhatsNew", false),
            whatsNewSlides = whatsNewSlides,
            changelogHistory = changelogHistory,
        )
    }

    /**
     * 기기 고유 식별 코드 (예: DSM-A3F9K2).
     * 업데이트 후에도 동일한 코드가 유지되도록 ANDROID_ID 기반 해시 + SharedPreferences 영구 보관.
     */
    fun getDeviceCode(context: Context): String {
        val prefs = context.getSharedPreferences("deepoff_feature_access_prefs", Context.MODE_PRIVATE)
        val cached = prefs.getString("device_code", null)
        if (!cached.isNullOrBlank()) return cached

        val rawId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.onFailure { e ->
            if (e is CancellationException) throw e
        }.getOrNull().orEmpty().ifBlank { java.util.UUID.randomUUID().toString() }

        val hash = java.security.MessageDigest.getInstance("SHA-256")
            .digest("deepoff-dsm-$rawId".toByteArray(Charsets.UTF_8))
        val hex = hash.take(3).joinToString("") { "%02X".format(it) }
        val code = "DSM-$hex"
        prefs.edit().putString("device_code", code).apply()
        return code
    }

    private fun extractSigningCertDigests(pkgInfo: android.content.pm.PackageInfo?): Set<String> {
        if (pkgInfo == null) return emptySet()
        val signatures: Array<android.content.pm.Signature> =
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo
                if (signingInfo != null) {
                    if (signingInfo.hasMultipleSigners()) {
                        signingInfo.apkContentsSigners
                    } else {
                        signingInfo.signingCertificateHistory
                    }
                } else {
                    @Suppress("DEPRECATION")
                    pkgInfo.signatures
                }
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.signatures
            } ?: return emptySet()

        val md = java.security.MessageDigest.getInstance("SHA-256")
        return signatures.mapNotNull { sig ->
            runCatching {
                md.reset()
                md.digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
            }.getOrNull()
        }.toSet()
    }

    fun isValidApkFile(context: Context, file: File): Boolean {
        if (!file.exists() || file.length() <= 5_000_000L) return false
        val hasManifest = runCatching {
            java.util.zip.ZipFile(file).use { zip ->
                zip.getEntry("AndroidManifest.xml") != null
            }
        }.getOrDefault(false)
        if (!hasManifest) return false

        val pm = context.packageManager
        val flags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            android.content.pm.PackageManager.GET_SIGNATURES
        }

        @Suppress("DEPRECATION")
        val archiveInfo = runCatching {
            pm.getPackageArchiveInfo(file.absolutePath, flags)
        }.onFailure { e ->
            if (e is CancellationException) throw e
        }.getOrNull() ?: return false

        if (archiveInfo.packageName != context.packageName) return false

        @Suppress("DEPRECATION")
        val installedInfo = runCatching {
            pm.getPackageInfo(context.packageName, flags)
        }.onFailure { e ->
            if (e is CancellationException) throw e
        }.getOrNull() ?: return false

        return UpdatePolicy.isTrustedSignature(
            installedCerts = extractSigningCertDigests(installedInfo),
            archiveCerts = extractSigningCertDigests(archiveInfo),
        )
    }

    private fun sha256Hex(file: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** SHA-256(공개된 경우) + 서명 인증서 + 패키지명 검사를 모두 통과해야 true. */
    private fun isTrustedDownload(context: Context, file: File, expectedSha256: String?): Boolean {
        val verdict = UpdatePolicy.sha256Verdict(listOf(expectedSha256), sha256Hex(file))
        if (verdict == Sha256Verdict.MISMATCH) return false
        return isValidApkFile(context, file)
    }

    fun getCachedApkIfReady(context: Context, versionCode: Int): File? {
        val updatesDir = File(context.cacheDir, "updates")
        val apkFile = File(updatesDir, "deepoff-v$versionCode.apk")
        if (!apkFile.exists()) return null
        if (!isValidApkFile(context, apkFile)) {
            runCatching { apkFile.delete() }
            return null
        }
        return apkFile
    }

    suspend fun downloadApk(
        context: Context,
        versionCode: Int,
        rawApkUrl: String,
        expectedSha256: String? = null,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        getCachedApkIfReady(context, versionCode)?.let { cached ->
            onProgress(100)
            return@withContext cached
        }

        val directUrl = normalizeDirectDownloadUrl(rawApkUrl)
        require(directUrl.isNotBlank()) { "다운로드 링크가 비어 있습니다." }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // 이전 버전 캐시 파일 정리
        updatesDir.listFiles()?.forEach { f ->
            if (f.name != "deepoff-v$versionCode.apk") runCatching { f.delete() }
        }
        val tmpFile = File(updatesDir, "deepoff-v$versionCode.apk.tmp")
        val apkFile = File(updatesDir, "deepoff-v$versionCode.apk")
        if (tmpFile.exists()) tmpFile.delete()

        val conn = openWithRedirects(
            startUrl = directUrl,
            accept = "application/octet-stream",
        )

        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("APK 다운로드 실패 (${conn.responseCode})")
            }
            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            onProgress(((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100))
                        }
                    }
                    output.flush()
                }
            }
            if (totalBytes > 0L && downloaded != totalBytes) {
                throw IllegalStateException("다운로드가 완료되지 않았습니다 (${downloaded}/${totalBytes})")
            }
            if (!isTrustedDownload(context, tmpFile, expectedSha256)) {
                runCatching { tmpFile.delete() }
                throw IllegalStateException("다운로드된 설치 파일이 손상되었거나 서명이 달라요. 다시 시도해 주세요.")
            }
            if (apkFile.exists()) apkFile.delete()
            check(tmpFile.renameTo(apkFile)) { "APK 파일 저장 실패" }
            onProgress(100)
            apkFile
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 비-Shizuku 기기에서 잠금 중 강제 업데이트 APK를 백그라운드로 사전 다운로드합니다.
     * 다운로드 실패 시 예외를 던지지 않고 null을 반환합니다.
     */
    suspend fun preDownloadForPendingInstall(
        context: Context,
        apkUrl: String,
        versionCode: Int = 0,
        expectedSha256: String? = null,
    ): File? = withContext(Dispatchers.IO) {
        val directUrl = normalizeDirectDownloadUrl(apkUrl)
        if (directUrl.isBlank()) return@withContext null
        runCatching {
            if (versionCode > 0) {
                downloadApk(
                    context = context,
                    versionCode = versionCode,
                    rawApkUrl = directUrl,
                    expectedSha256 = expectedSha256,
                    onProgress = {},
                )
            } else {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val targetFile = File(updatesDir, "deepoff-pending.apk")
                if (targetFile.exists()) {
                    if (isValidApkFile(context, targetFile)) {
                        return@runCatching targetFile
                    } else {
                        runCatching { targetFile.delete() }
                    }
                }
                val tmpFile = File(updatesDir, "deepoff-pending.apk.tmp")
                if (tmpFile.exists()) tmpFile.delete()
                val conn = openWithRedirects(
                    startUrl = directUrl,
                    accept = "application/octet-stream",
                )
                try {
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException("APK 사전 다운로드 실패 (${conn.responseCode})")
                    }
                    val totalBytes = conn.contentLengthLong
                    var downloaded = 0L
                    conn.inputStream.use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                            }
                            output.flush()
                        }
                    }
                    if (totalBytes > 0L && downloaded != totalBytes) {
                        throw IllegalStateException("다운로드가 완료되지 않았습니다 (${downloaded}/${totalBytes})")
                    }
                    if (!isTrustedDownload(context, tmpFile, expectedSha256)) {
                        runCatching { tmpFile.delete() }
                        throw IllegalStateException("다운로드된 설치 파일이 손상되었거나 서명이 달라요. 다시 시도해 주세요.")
                    }
                    if (targetFile.exists()) targetFile.delete()
                    check(tmpFile.renameTo(targetFile)) { "APK 사전 저장 실패" }
                    targetFile
                } catch (e: Exception) {
                    runCatching { tmpFile.delete() }
                    throw e
                } finally {
                    conn.disconnect()
                }
            }
        }.onFailure { e ->
            if (e is CancellationException) throw e
        }.getOrNull()
    }

    fun launchSystemInstaller(
        context: Context,
        apkFile: File,
        onBeforeLaunch: (() -> Unit)? = null,
    ): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            onBeforeLaunch?.invoke()
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return false
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        onBeforeLaunch?.invoke()
        context.startActivity(installIntent)
        return true
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean =
        launchSystemInstaller(context, apkFile, onBeforeLaunch = null)

    suspend fun installApkSmart(
        context: Context,
        apkFile: File,
        onBeforeLaunch: (() -> Unit)? = null,
    ): String {
        val shizukuInstalled = withContext(Dispatchers.IO) {
            if (pony.tothemoon.feature.timer.service.ShizukuGrayscaleController.hasShizukuPermission()) {
                pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
                    .installApkSilentlyViaShizuku(context, apkFile)
            } else {
                false
            }
        }
        if (shizukuInstalled) return "SHIZUKU_INSTALLED"

        return withContext(Dispatchers.Main) {
            if (launchSystemInstaller(context, apkFile, onBeforeLaunch)) {
                "SYSTEM_INSTALLER"
            } else {
                "NEED_UNKNOWN_SOURCES"
            }
        }
    }
}
