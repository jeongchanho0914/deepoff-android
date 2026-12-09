package pony.tothemoon.core.datastore

import android.content.Context
import android.content.pm.verify.domain.DomainVerificationManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pony.tothemoon.core.model.ShortFormPlatform
import pony.tothemoon.core.web.ShortFormUrlRules
import pony.tothemoon.core.web.UrlNormalizer
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SiteVisitEntry(
    val host: String,
    val exactPath: String,
    val visitCount: Int,
    val lastVisitedMs: Long,
)

@Serializable
data class AppIndividualLock(
    val packageName: String,
    val appName: String,
    val lockUntilEpochMs: Long = 0L,
    val dailyStartMinute: Int = -1,
    val dailyEndMinute: Int = -1,
) {
    fun hasDailySchedule(): Boolean =
        dailyStartMinute in 0..1439 && dailyEndMinute in 0..1439 && dailyStartMinute != dailyEndMinute

    fun dailyScheduleDurationMinutes(): Int {
        if (!hasDailySchedule()) return 0
        return if (dailyEndMinute > dailyStartMinute) {
            dailyEndMinute - dailyStartMinute
        } else {
            (1440 - dailyStartMinute) + dailyEndMinute
        }
    }

    fun isDailyScheduleActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!hasDailySchedule()) return false
        val localTime = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalTime()
        val nowMinute = localTime.hour * 60 + localTime.minute
        return if (dailyStartMinute < dailyEndMinute) {
            nowMinute in dailyStartMinute until dailyEndMinute
        } else {
            // Overnight schedule (e.g. 23:00 ~ 07:00)
            nowMinute >= dailyStartMinute || nowMinute < dailyEndMinute
        }
    }

    fun isTimedLockActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        lockUntilEpochMs > nowMs

    fun isLockedNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        isTimedLockActive(nowMs) || isDailyScheduleActive(nowMs)
}

@Singleton
class WebsiteBlockStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val lock = Any()

    private val _blockedHostsFlow = MutableStateFlow(loadStringSet(KEY_BLOCKED_HOSTS))
    val blockedHostsFlow: StateFlow<Set<String>> = _blockedHostsFlow.asStateFlow()

    private val _blockedExactPathsFlow = MutableStateFlow(loadStringSet(KEY_BLOCKED_EXACT_PATHS))
    val blockedExactPathsFlow: StateFlow<Set<String>> = _blockedExactPathsFlow.asStateFlow()

    private val _appIndividualLocksFlow = MutableStateFlow(loadAppLocks())
    val appIndividualLocksFlow: StateFlow<List<AppIndividualLock>> = _appIndividualLocksFlow.asStateFlow()

    private val _siteBlockCountsFlow = MutableStateFlow(loadBlockCounts())
    val siteBlockCountsFlow: StateFlow<Map<String, Int>> = _siteBlockCountsFlow.asStateFlow()

    private val _recentVisitsFlow = MutableStateFlow(loadVisitsPruned(System.currentTimeMillis()))
    val recentVisitsFlow: StateFlow<List<SiteVisitEntry>> = _recentVisitsFlow.asStateFlow()

    fun recordVisit(rawUrl: String, nowMs: Long = System.currentTimeMillis()) {
        val (host, exactPath) = normalizeUrl(rawUrl) ?: return
        synchronized(lock) {
            val cutoff = nowMs - SEVEN_DAYS_MS
            val current = _recentVisitsFlow.value
                .filter { it.lastVisitedMs >= cutoff }
                .associateBy { it.exactPath }
                .toMutableMap()

            val existing = current[exactPath]
            current[exactPath] = if (existing != null) {
                existing.copy(
                    visitCount = existing.visitCount + 1,
                    lastVisitedMs = maxOf(existing.lastVisitedMs, nowMs),
                )
            } else {
                SiteVisitEntry(
                    host = host,
                    exactPath = exactPath,
                    visitCount = 1,
                    lastVisitedMs = nowMs,
                )
            }

            val updated = current.values
                .sortedByDescending { it.lastVisitedMs }
                .take(MAX_VISIT_ENTRIES)

            saveVisits(updated)
            _recentVisitsFlow.value = updated
        }
    }

    fun getRecent7DayVisits(nowMs: Long = System.currentTimeMillis()): List<SiteVisitEntry> {
        val cutoff = nowMs - SEVEN_DAYS_MS
        return _recentVisitsFlow.value
            .filter { it.lastVisitedMs >= cutoff }
            .sortedByDescending { it.lastVisitedMs }
    }

    fun getRecent7DayHostsAggregated(nowMs: Long = System.currentTimeMillis()): List<SiteVisitEntry> {
        val cutoff = nowMs - SEVEN_DAYS_MS
        return _recentVisitsFlow.value
            .filter { it.lastVisitedMs >= cutoff }
            .groupBy { it.host }
            .map { (host, entries) ->
                SiteVisitEntry(
                    host = host,
                    exactPath = host,
                    visitCount = entries.sumOf { it.visitCount },
                    lastVisitedMs = entries.maxOf { it.lastVisitedMs },
                )
            }
            .sortedWith(compareByDescending<SiteVisitEntry> { it.visitCount }.thenByDescending { it.lastVisitedMs })
    }

    fun addBlockedHost(host: String) {
        val normalized = normalizeHostOnly(host) ?: return
        synchronized(lock) {
            val updated = _blockedHostsFlow.value + normalized
            saveStringSet(KEY_BLOCKED_HOSTS, updated)
            _blockedHostsFlow.value = updated
        }
    }

    fun removeBlockedHost(host: String, antiBypassActive: Boolean): Boolean {
        if (antiBypassActive) return false
        val normalized = normalizeHostOnly(host) ?: host.trim().lowercase()
        synchronized(lock) {
            val updated = _blockedHostsFlow.value - normalized
            saveStringSet(KEY_BLOCKED_HOSTS, updated)
            _blockedHostsFlow.value = updated
            return true
        }
    }

    fun addBlockedExactPath(exact: String) {
        val normalized = normalizeUrl(exact)?.second ?: return
        synchronized(lock) {
            val updated = _blockedExactPathsFlow.value + normalized
            saveStringSet(KEY_BLOCKED_EXACT_PATHS, updated)
            _blockedExactPathsFlow.value = updated
        }
    }

    fun removeBlockedExactPath(exact: String, antiBypassActive: Boolean): Boolean {
        if (antiBypassActive) return false
        val normalized = normalizeUrl(exact)?.second ?: exact.trim().lowercase()
        synchronized(lock) {
            val updated = _blockedExactPathsFlow.value - normalized
            saveStringSet(KEY_BLOCKED_EXACT_PATHS, updated)
            _blockedExactPathsFlow.value = updated
            return true
        }
    }

    fun upsertAppIndividualLock(lockEntry: AppIndividualLock, antiBypassActive: Boolean): Boolean {
        val pkg = lockEntry.packageName.trim()
        if (pkg.isBlank()) return false
        synchronized(lock) {
            val current = _appIndividualLocksFlow.value
            val existing = current.firstOrNull { it.packageName == pkg }
            if (antiBypassActive && existing != null) {
                val nowMs = System.currentTimeMillis()
                // Cannot shorten an active timed lock
                if (existing.isTimedLockActive(nowMs) && lockEntry.lockUntilEpochMs < existing.lockUntilEpochMs) {
                    return false
                }
                // Cannot remove or shorten an existing daily schedule
                if (existing.hasDailySchedule()) {
                    if (!lockEntry.hasDailySchedule()) return false
                    if (lockEntry.dailyScheduleDurationMinutes() < existing.dailyScheduleDurationMinutes()) {
                        return false
                    }
                    // Cannot shift an active daily schedule window to escape an active lock
                    if (existing.isDailyScheduleActive(nowMs) && !lockEntry.isDailyScheduleActive(nowMs)) {
                        return false
                    }
                }
            }
            val updated = current.filterNot { it.packageName == pkg } + lockEntry.copy(packageName = pkg)
            saveAppLocks(updated)
            _appIndividualLocksFlow.value = updated
            return true
        }
    }

    fun removeAppIndividualLock(packageName: String, antiBypassActive: Boolean): Boolean {
        if (antiBypassActive) return false
        val pkg = packageName.trim()
        synchronized(lock) {
            val updated = _appIndividualLocksFlow.value.filterNot { it.packageName == pkg }
            saveAppLocks(updated)
            _appIndividualLocksFlow.value = updated
            return true
        }
    }

    fun isUrlBlocked(rawUrl: String): String? {
        val url = UrlNormalizer.normalize(rawUrl) ?: return null
        // Path rules first so the more specific rule is reported.
        for (blocked in _blockedExactPathsFlow.value) {
            val rule = UrlNormalizer.parseRule(blocked) ?: continue
            if (UrlNormalizer.matches(url, rule)) return blocked
        }
        for (blocked in _blockedHostsFlow.value) {
            val rule = UrlNormalizer.parseRule(blocked) ?: continue
            if (UrlNormalizer.matches(url, rule)) return blocked
        }
        return null
    }

    fun getLinkedBlockedDomains(blockedPackages: Set<String>): Set<String> =
        Companion.getLinkedBlockedDomains(blockedPackages)

    fun getLinkedBlockedDomains(context: Context, blockedPackages: Set<String>): Set<String> =
        Companion.getLinkedBlockedDomains(context, blockedPackages)

    fun getDynamicAppDomains(context: Context, packageName: String): Set<String> =
        Companion.getDynamicAppDomains(context, packageName)

    fun getLinkedDomainPairs(context: Context, blockedPackages: Set<String>): List<Pair<String, String>> =
        Companion.getLinkedDomainPairs(context, blockedPackages)

    fun findLinkedBlockedDomain(rawUrl: String, blockedPackages: Set<String>): String? {
        if (blockedPackages.isEmpty()) return null
        return matchLinkedDomain(rawUrl, getLinkedBlockedDomains(blockedPackages))
    }

    fun findLinkedBlockedDomain(
        context: Context,
        rawUrl: String,
        blockedPackages: Set<String>,
    ): String? {
        if (blockedPackages.isEmpty()) return null
        return matchLinkedDomain(rawUrl, getLinkedBlockedDomains(context, blockedPackages))
    }

    private fun matchLinkedDomain(rawUrl: String, linkedDomains: Set<String>): String? {
        val url = UrlNormalizer.normalize(rawUrl) ?: return null
        for (domain in linkedDomains) {
            val rule = UrlNormalizer.parseRule(domain) ?: continue
            if (UrlNormalizer.matches(url, rule)) return rule.host
        }
        return null
    }

    fun getShortFormBlockedRules(blockedShortForms: Set<ShortFormPlatform>): List<Pair<String, String>> =
        Companion.getShortFormBlockedRules(blockedShortForms)

    fun findBlockedShortFormUrl(
        rawUrl: String,
        blockedShortForms: Set<ShortFormPlatform>,
    ): Pair<String, String>? = Companion.findBlockedShortFormUrl(rawUrl, blockedShortForms)

    fun isUrlBlockedWithLinkedApps(url: String, blockedPackages: Set<String>): Boolean =
        isUrlBlocked(url) != null || findLinkedBlockedDomain(url, blockedPackages) != null

    fun isAppIndividuallyLockedNow(
        packageName: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val entry = _appIndividualLocksFlow.value.firstOrNull { it.packageName == packageName }
            ?: return false
        return entry.isLockedNow(nowMs)
    }

    fun incrementSiteBlockCount(target: String) {
        val key = target.trim().lowercase()
        if (key.isBlank()) return
        synchronized(lock) {
            val updated = _siteBlockCountsFlow.value.toMutableMap()
            updated[key] = (updated[key] ?: 0) + 1
            saveBlockCounts(updated)
            _siteBlockCountsFlow.value = updated
        }
    }

    private fun loadStringSet(key: String): Set<String> =
        prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()

    private fun saveStringSet(key: String, set: Set<String>) {
        prefs.edit().putStringSet(key, set.toSet()).apply()
    }

    private fun loadAppLocks(): List<AppIndividualLock> {
        val raw = prefs.getString(KEY_APP_LOCKS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AppIndividualLock>>(raw) }.getOrDefault(emptyList())
    }

    private fun saveAppLocks(locks: List<AppIndividualLock>) {
        val encoded = runCatching { json.encodeToString(locks) }.getOrNull() ?: return
        prefs.edit().putString(KEY_APP_LOCKS, encoded).apply()
    }

    private fun loadBlockCounts(): Map<String, Int> {
        val raw = prefs.getString(KEY_BLOCK_COUNTS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Int>>(raw) }.getOrDefault(emptyMap())
    }

    private fun saveBlockCounts(counts: Map<String, Int>) {
        val encoded = runCatching { json.encodeToString(counts) }.getOrNull() ?: return
        prefs.edit().putString(KEY_BLOCK_COUNTS, encoded).apply()
    }

    private fun loadVisitsPruned(nowMs: Long): List<SiteVisitEntry> {
        val raw = prefs.getString(KEY_RECENT_VISITS, null) ?: return emptyList()
        val cutoff = nowMs - SEVEN_DAYS_MS
        return runCatching { json.decodeFromString<List<SiteVisitEntry>>(raw) }
            .getOrDefault(emptyList())
            .filter { it.lastVisitedMs >= cutoff }
    }

    private fun saveVisits(entries: List<SiteVisitEntry>) {
        val encoded = runCatching { json.encodeToString(entries) }.getOrNull() ?: return
        prefs.edit().putString(KEY_RECENT_VISITS, encoded).apply()
    }

    companion object {
        private const val PREFS_NAME = "deepoff_web_block_v6"
        private const val KEY_BLOCKED_HOSTS = "blocked_hosts"
        private const val KEY_BLOCKED_EXACT_PATHS = "blocked_exact_paths"
        private const val KEY_APP_LOCKS = "app_individual_locks_json"
        private const val KEY_BLOCK_COUNTS = "site_block_counts_json"
        private const val KEY_RECENT_VISITS = "recent_visits_7d_json"

        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
        private const val MAX_VISIT_ENTRIES = 500

        private val dynamicDomainCache = ConcurrentHashMap<String, Set<String>>()

        private val GENERIC_EXCLUDED_DOMAINS = setOf(
            "google.com",
            "googleapis.com",
            "page.link",
            "onelink.me",
            "app.link",
            "adj.st",
            "bit.ly",
            "t.co",
            "goo.gl",
            "firebaseapp.com",
            "googleusercontent.com",
            "android.com",
        )

        val APP_LINKED_DOMAINS: Map<String, Set<String>> = mapOf(
            // OTT / Video / Streaming
            "com.google.android.youtube" to setOf("youtube.com", "m.youtube.com", "youtu.be", "music.youtube.com"),
            "app.revanced.android.youtube" to setOf("youtube.com", "m.youtube.com", "youtu.be", "music.youtube.com"),
            "com.google.android.apps.youtube.music" to setOf("music.youtube.com"),
            "com.netflix.mediaclient" to setOf("netflix.com"),
            "com.disney.disneyplus" to setOf("disneyplus.com"),
            "net.cj.cjhv.gs.tving" to setOf("tving.com"),
            "kr.co.captv.pooqV2" to setOf("wavve.com"),
            "com.coupang.mobile.play" to setOf("coupangplay.com"),
            "com.frograms.wplay" to setOf("watcha.com", "pedia.watcha.com"),
            "net.laftel.android" to setOf("laftel.net"),
            "kr.co.nowcom.mobile.afreeca" to setOf("sooplive.co.kr", "afreecatv.com"),
            "com.navercorp.game.android.community" to setOf("chzzk.naver.com"),
            "tv.twitch.android.app" to setOf("twitch.tv", "m.twitch.tv"),
            "tv.danmaku.bili" to setOf("bilibili.com", "b23.tv"),
            "com.bilibili.app.in" to setOf("bilibili.tv", "bilibili.com"),

            // SNS / Community
            "com.instagram.android" to setOf("instagram.com"),
            "com.instagram.barcelona" to setOf("threads.net", "threads.com"),
            "com.zhiliaoapp.musically" to setOf("tiktok.com", "vm.tiktok.com"),
            "com.ss.android.ugc.trill" to setOf("tiktok.com", "vm.tiktok.com"),
            "com.twitter.android" to setOf("x.com", "twitter.com"),
            "com.facebook.katana" to setOf("facebook.com", "m.facebook.com", "fb.com"),
            "com.facebook.lite" to setOf("facebook.com", "m.facebook.com", "fb.com"),
            "com.reddit.frontpage" to setOf("reddit.com", "old.reddit.com"),
            "com.pinterest" to setOf("pinterest.com", "pinterest.co.kr", "pin.it"),
            "com.tumblr" to setOf("tumblr.com"),
            "xyz.blueskyweb.app" to setOf("bsky.app"),
            "com.dcinside.app" to setOf("dcinside.com", "m.dcinside.com"),
            "com.fmkorea.m.fmk" to setOf("fmkorea.com", "m.fmkorea.com"),
            "com.teamblind.blind" to setOf("teamblind.com"),
            "com.everytime.v2" to setOf("everytime.kr"),
            "com.nhn.android.navercafe" to setOf("cafe.naver.com", "m.cafe.naver.com"),
            "com.nhn.android.band" to setOf("band.us"),
            "net.daum.android.cafe" to setOf("cafe.daum.net", "m.cafe.daum.net"),

            // Webtoon / Webnovel
            "com.nhn.android.webtoon" to setOf("comic.naver.com", "m.comic.naver.com"),
            "com.nhn.android.nstore" to setOf("series.naver.com", "m.series.naver.com"),
            "com.kakao.webtoon" to setOf("webtoon.kakao.com"),
            "com.kakao.page" to setOf("page.kakao.com"),
            "com.initialcoms.ridi" to setOf("ridibooks.com"),
            "kr.co.munpia.forandroid" to setOf("munpia.com", "m.munpia.com"),
            "com.novelpia.app" to setOf("novelpia.com"),
            "com.lezhin.comics.plus" to setOf("lezhin.com"),

            // Shopping / Delivery
            "com.coupang.mobile" to setOf("coupang.com", "m.coupang.com"),
            "com.musinsa.store" to setOf("musinsa.com"),
            "com.the29cm.app29cm" to setOf("29cm.co.kr"),
            "com.croquis.zigzag" to setOf("zigzag.kr"),
            "com.ably.android" to setOf("a-bly.com", "m.a-bly.com"),
            "com.alibaba.aliexpresshd" to setOf("aliexpress.com", "ko.aliexpress.com"),
            "com.einnovation.temu" to setOf("temu.com"),
            "com.towneers.www" to setOf("daangn.com"),
            "com.sampleapp" to setOf("baemin.com"),
            "com.fineapp.yogiyo" to setOf("yogiyo.co.kr"),

            // Messenger / Music / Games / Portals
            "com.discord" to setOf("discord.com", "discord.gg"),
            "org.telegram.messenger" to setOf("t.me", "web.telegram.org", "telegram.org"),
            "com.spotify.music" to setOf("open.spotify.com", "spotify.com"),
            "com.iloen.melon" to setOf("melon.com", "m2.melon.com"),
            "com.soundcloud.android" to setOf("soundcloud.com", "m.soundcloud.com"),
            "com.valvesoftware.android.steam.community" to setOf("store.steampowered.com", "steamcommunity.com"),
            "com.roblox.client" to setOf("roblox.com"),
            "com.nhn.android.search" to setOf("naver.com", "m.naver.com"),
            "net.daum.android.daum" to setOf("daum.net", "m.daum.net"),
        )

        fun getDynamicAppDomains(context: Context, packageName: String): Set<String> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptySet()
            if (packageName.isBlank()) return emptySet()
            dynamicDomainCache[packageName]?.let { return it }

            val discovered = runCatching {
                val manager = context.getSystemService(DomainVerificationManager::class.java)
                    ?: return emptySet()
                val userState = manager.getDomainVerificationUserState(packageName)
                    ?: return emptySet()
                userState.hostToStateMap.keys.mapNotNull { rawHost ->
                    val cleaned = normalizeHostOnly(
                        rawHost.trim().lowercase().removePrefix("*."),
                    ).orEmpty()
                    when {
                        cleaned.isBlank() || !cleaned.contains('.') -> null
                        cleaned.startsWith('.') || cleaned.endsWith('.') || cleaned.contains('*') -> null
                        GENERIC_EXCLUDED_DOMAINS.any { excluded ->
                            cleaned == excluded || cleaned.endsWith(".$excluded")
                        } -> null
                        else -> cleaned
                    }
                }.toSet()
            }.getOrNull() ?: return emptySet()

            dynamicDomainCache[packageName] = discovered
            return discovered
        }

        fun getLinkedBlockedDomains(blockedPackages: Set<String>): Set<String> {
            if (blockedPackages.isEmpty()) return emptySet()
            val result = mutableSetOf<String>()
            for (pkg in blockedPackages) {
                APP_LINKED_DOMAINS[pkg]?.let { result.addAll(it) }
            }
            return result
        }

        fun getLinkedBlockedDomains(context: Context, blockedPackages: Set<String>): Set<String> {
            if (blockedPackages.isEmpty()) return emptySet()
            val result = mutableSetOf<String>()
            for (pkg in blockedPackages) {
                APP_LINKED_DOMAINS[pkg]?.let { result.addAll(it) }
                result.addAll(getDynamicAppDomains(context, pkg))
            }
            return result
        }

        fun getLinkedDomainPairs(
            context: Context,
            blockedPackages: Set<String>,
        ): List<Pair<String, String>> {
            if (blockedPackages.isEmpty()) return emptyList()
            val byDomain = LinkedHashMap<String, String>()
            for (pkg in blockedPackages) {
                val staticDomains = APP_LINKED_DOMAINS[pkg].orEmpty().mapNotNull { normalizeHostOnly(it) }
                val dynamicDomains = getDynamicAppDomains(context, pkg)
                for (domain in staticDomains + dynamicDomains) {
                    if (domain.isNotBlank() && domain !in byDomain) {
                        byDomain[domain] = pkg
                    }
                }
            }
            return byDomain.entries.map { (domain, pkg) -> domain to pkg }
        }

        fun getShortFormBlockedRules(blockedShortForms: Set<ShortFormPlatform>): List<Pair<String, String>> =
            ShortFormUrlRules.rulesFor(blockedShortForms).map { it.rule to it.label }

        fun findBlockedShortFormUrl(
            rawUrl: String,
            blockedShortForms: Set<ShortFormPlatform>,
        ): Pair<String, String>? =
            ShortFormUrlRules.find(rawUrl, blockedShortForms)?.let { it.rule to it.label }

        /**
         * Normalizes a raw URL or address bar text into (host, exactPath) where exactPath is
         * `host/seg1/seg2`. See [UrlNormalizer] for the full rules.
         */
        fun normalizeUrl(rawUrl: String): Pair<String, String>? =
            UrlNormalizer.normalize(rawUrl)?.let { it.host to it.key }

        fun normalizeHostOnly(rawHost: String): String? = normalizeUrl(rawHost)?.first
    }
}
