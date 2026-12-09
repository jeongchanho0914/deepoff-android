package pony.tothemoon.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pony.tothemoon.core.model.EmergencyDismissMission
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.ShortFormPlatform
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.focusguard.core.time.BootSession
import pony.tothemoon.core.safety.EmergencyWait
import pony.tothemoon.focusguard.core.time.ElapsedCheckpoint
import pony.tothemoon.focusguard.ui.theme.HomeCardShape
import pony.tothemoon.focusguard.ui.theme.PaletteId
import pony.tothemoon.focusguard.ui.theme.StoredThemeSettings
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import pony.tothemoon.focusguard.ui.theme.ThemeSettings
import pony.tothemoon.focusguard.ui.theme.ThemeSettingsCodec
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

private val ACTIVE_TIMER_JSON_KEY = stringPreferencesKey("active_timer_json")

private val Context.appSettingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "app_setting",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)
private val Context.timerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "timer_state",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** DataStore keys that persist one [ElapsedCheckpoint] for a lock stored in the app settings. */
internal class CheckpointKeys(prefix: String) {
    private val remaining = longPreferencesKey("${prefix}_cp_remaining_ms")
    private val elapsed = longPreferencesKey("${prefix}_cp_elapsed_ms")
    private val wall = longPreferencesKey("${prefix}_cp_wall_ms")
    private val boot = intPreferencesKey("${prefix}_cp_boot_count")

    fun read(prefs: Preferences): ElapsedCheckpoint? {
        val remainingMs = prefs[remaining] ?: return null
        return ElapsedCheckpoint(
            remainingMs = remainingMs,
            elapsedRealtimeMs = prefs[elapsed] ?: return null,
            wallMs = prefs[wall] ?: return null,
            bootCount = prefs[boot] ?: return null,
        )
    }

    fun write(prefs: MutablePreferences, checkpoint: ElapsedCheckpoint) {
        prefs[remaining] = checkpoint.remainingMs
        prefs[elapsed] = checkpoint.elapsedRealtimeMs
        prefs[wall] = checkpoint.wallMs
        prefs[boot] = checkpoint.bootCount
    }

    fun clear(prefs: MutablePreferences) {
        prefs.remove(remaining)
        prefs.remove(elapsed)
        prefs.remove(wall)
        prefs.remove(boot)
    }
}

data class AppSettingsSnapshot(
    val defaultLockType: LockType = LockType.PHONE_LOCK,
    val ironWallEnabled: Boolean = true,
    val preventEditReservedLock: Boolean = true,
    val preventEditMinutesBefore: Int = 60,
    val emergencyMission: EmergencyDismissMission = EmergencyDismissMission.TOUCH,
    val touchDismissDailyCount: Int = 0,
    val touchDismissLastDate: String = "",
    val lockAgainMinutes: Int = 10,
    val allowedApps: Set<String> = emptySet(),
    val blockedApps: Set<String> = emptySet(),
    val dumbPhoneApps: Set<String> = emptySet(),
    val dumbPhoneModeEnabled: Boolean = false,
    val dumbPhoneEndAtMillis: Long = 0L,
    val dumbPhoneStartWallMs: Long = 0L,
    val dumbPhoneStartElapsedMs: Long = 0L,
    val dumbPhoneDurationMs: Long = 0L,
    val dumbPhoneBootCount: Int = -1,
    val dumbPhoneCheckpoint: ElapsedCheckpoint? = null,
    val blockSettingsLockedUntilMillis: Long = 0L,
    val blockLockStartWallMs: Long = 0L,
    val blockLockStartElapsedMs: Long = 0L,
    val blockLockDurationMs: Long = 0L,
    val blockLockBootCount: Int = -1,
    val blockLockCheckpoint: ElapsedCheckpoint? = null,
    val uiThemeStyle: String = "GLASS", // "GLASS" (현재 DeepOff) or "CLASSIC" (원래 잠글시간)
    val dangerModeEnabled: Boolean = false,
    val blockedShortForms: Set<ShortFormPlatform> = emptySet(),
    val blockedSites: Set<String> = emptySet(),
    val blockedBehaviorPresets: Set<String> = emptySet(),
    val customBehaviorKeywords: Set<String> = emptySet(),
    val blockedInputKeywords: Set<String> = emptySet(),
    val blockIncognitoEnabled: Boolean = false,
    /** 차단 › 앱 안 브라우저에서도 막기: inspect the in-app browsers of KakaoTalk, Instagram, … (default on). */
    val inAppBrowserBlockEnabled: Boolean = true,
    val autoLockOnChargingEnabled: Boolean = false,
    val quoteCategory: String = "CALM", // CALM, HARDCORE, CUSTOM
    val blockedAttemptCount: Int = 0,
    val lockScreenMessage: String = "지금의 1시간이 내일의 격차를 만듭니다.",
    val snsLowStimulusEnabled: Boolean = false,
    val snsLowStimulusLevel: Int = 1, // 0=약(22%), 1=중(38%), 2=강(55%)
    val snsLowStimulusApps: Set<String> = DEFAULT_SNS_LOW_STIMULUS_APPS,
    val shizukuStrictLockEnabled: Boolean = false,
    val studyNudgeEnabled: Boolean = true,
    val studyNudgeTone: String = "SOFT", // "SOFT" (부드럽게) | "HARD" (자극적으로)
    val fullScreenGrayscaleEnabled: Boolean = false,
    val userEnableDumbPhone: Boolean = false,
    val darkThemeEnabled: Boolean = true,
    val lastSeenWhatsNewVersion: Int = 0,
) {
    /**
     * 바보폰 모드 남은 시간(ms): 같은 부팅 세션에서는 단조 시계(elapsedRealtime)로 시간 조작을 차단하고,
     * 재부팅 이후(bootCount 불일치)에는 벽시계로 안전하게 계산한다.
     */
    fun dumbPhoneRemainingMillis(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime(),
        currentBootCount: Int = BootSession.currentBootCount,
    ): Long {
        if (!dumbPhoneModeEnabled || dumbPhoneEndAtMillis <= 0L) return 0L
        return BootSession.computeRemainingMillis(
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
            currentBootCount = currentBootCount,
            startWallMs = dumbPhoneStartWallMs,
            startElapsedMs = dumbPhoneStartElapsedMs,
            startBootCount = dumbPhoneBootCount,
            endWallMs = dumbPhoneEndAtMillis,
            durationMs = dumbPhoneDurationMs,
            checkpoint = dumbPhoneCheckpoint,
        )
    }

    fun isDumbPhoneActive(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime(),
        currentBootCount: Int = BootSession.currentBootCount,
    ): Boolean {
        if (!dumbPhoneModeEnabled) return false
        if (dumbPhoneEndAtMillis <= 0L) return true
        return dumbPhoneRemainingMillis(nowWallMs, nowElapsedMs, currentBootCount) > 0L
    }

    /**
     * 차단 설정 잠금 남은 시간(ms): 같은 부팅 세션에서는 단조 시계(elapsedRealtime)로 시간 조작을 차단하고,
     * 재부팅 이후(bootCount 불일치)에는 벽시계로 안전하게 계산해 1주일 잠금 리셋 버그를 방지한다.
     */
    fun blockSettingsLockRemainingMillis(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime(),
        currentBootCount: Int = BootSession.currentBootCount,
    ): Long {
        if (blockSettingsLockedUntilMillis <= 0L) return 0L
        return BootSession.computeRemainingMillis(
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
            currentBootCount = currentBootCount,
            startWallMs = blockLockStartWallMs,
            startElapsedMs = blockLockStartElapsedMs,
            startBootCount = blockLockBootCount,
            endWallMs = blockSettingsLockedUntilMillis,
            durationMs = blockLockDurationMs,
            checkpoint = blockLockCheckpoint,
        )
    }

    fun isBlockSettingsLocked(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime(),
        currentBootCount: Int = BootSession.currentBootCount,
    ): Boolean = blockSettingsLockRemainingMillis(nowWallMs, nowElapsedMs, currentBootCount) > 0L

    companion object {
        val DEFAULT_SNS_LOW_STIMULUS_APPS: Set<String> = setOf(
            "com.google.android.youtube",
            "com.instagram.android",
            "com.instagram.barcelona",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.facebook.katana",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.snapchat.android",
            "com.pinterest",
        )
    }
}

@Singleton
class AppSettingPreference @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val DEFAULT_LOCK_TYPE = stringPreferencesKey("default_lock_type")
        val IRON_WALL_ENABLED = booleanPreferencesKey("iron_wall_enabled")
        val PREVENT_EDIT_RESERVED = booleanPreferencesKey("prevent_edit_reserved_lock")
        val PREVENT_EDIT_MINUTES = intPreferencesKey("prevent_edit_time")
        val EMERGENCY_MISSION = stringPreferencesKey("emergency_dismiss_mission")
        val TOUCH_DAILY_COUNT = intPreferencesKey("emergency_dismiss_by_touch_daily_count")
        val TOUCH_LAST_DATE = stringPreferencesKey("emergency_dismiss_by_touch_date")
        val LOCK_AGAIN_MINUTES = intPreferencesKey("lock_again_time")
        val WHITE_APPS = stringSetPreferencesKey("white_apps")
        val BLACK_APPS = stringSetPreferencesKey("black_apps")
        val FOOL_APPS = stringSetPreferencesKey("fool_apps")
        val DUMB_PHONE_ENABLED = booleanPreferencesKey("dumb_phone_enabled")
        val DUMB_PHONE_END_AT = longPreferencesKey("dumb_phone_end_at_millis")
        val DUMB_PHONE_START_WALL = longPreferencesKey("dumb_phone_start_wall_ms")
        val DUMB_PHONE_START_ELAPSED = longPreferencesKey("dumb_phone_start_elapsed_ms")
        val DUMB_PHONE_DURATION = longPreferencesKey("dumb_phone_duration_ms")
        val DUMB_PHONE_BOOT_COUNT = intPreferencesKey("dumb_phone_lock_boot_count")
        val BLOCK_SETTINGS_LOCKED_UNTIL = longPreferencesKey("block_settings_locked_until_millis")
        val BLOCK_LOCK_START_WALL = longPreferencesKey("block_lock_start_wall_ms")
        val BLOCK_LOCK_START_ELAPSED = longPreferencesKey("block_lock_start_elapsed_ms")
        val BLOCK_LOCK_DURATION = longPreferencesKey("block_lock_duration_ms")
        val BLOCK_LOCK_BOOT_COUNT = intPreferencesKey("block_settings_lock_boot_count")
        val DUMB_PHONE_CP = CheckpointKeys("dumb_phone")
        val BLOCK_LOCK_CP = CheckpointKeys("block_lock")
        val UI_THEME_STYLE = stringPreferencesKey("ui_theme_style")
        val DANGER_MODE_ENABLED = booleanPreferencesKey("danger_mode_enabled")
        val BLOCK_YOUTUBE_SHORTS = booleanPreferencesKey("block_youtube_shorts")
        val BLOCK_INSTAGRAM_REELS = booleanPreferencesKey("block_instagram_reels")
        val BLOCK_TIKTOK = booleanPreferencesKey("block_tiktok")
        val BLOCK_NAVER_CLIP = booleanPreferencesKey("block_naver_clip")
        val BLOCK_FACEBOOK_REELS = booleanPreferencesKey("block_facebook_reels")
        val BLOCKED_SITES = stringSetPreferencesKey("beta_blocked_sites")
        val BLOCKED_BEHAVIOR_PRESETS = stringSetPreferencesKey("beta_blocked_behavior_presets")
        val CUSTOM_BEHAVIOR_KEYWORDS = stringSetPreferencesKey("beta_custom_behavior_keywords")
        val BLOCKED_INPUT_KEYWORDS = stringSetPreferencesKey("beta_blocked_input_keywords")
        val BLOCK_INCOGNITO = booleanPreferencesKey("beta_block_incognito")
        val IN_APP_BROWSER_BLOCK = booleanPreferencesKey("in_app_browser_block")
        val AUTO_LOCK_CHARGING = booleanPreferencesKey("auto_lock_charging")
        val QUOTE_CATEGORY = stringPreferencesKey("quote_category")
        val BLOCKED_ATTEMPT_COUNT = intPreferencesKey("blocked_attempt_count")
        val LOCK_SCREEN_MESSAGE = stringPreferencesKey("lock_screen_message")
        val SNS_LOW_STIMULUS_ENABLED = booleanPreferencesKey("sns_low_stimulus_enabled")
        val SNS_LOW_STIMULUS_LEVEL = intPreferencesKey("sns_low_stimulus_level")
        val SNS_LOW_STIMULUS_APPS = stringSetPreferencesKey("sns_low_stimulus_apps")
        val SHIZUKU_STRICT_LOCK = booleanPreferencesKey("shizuku_strict_lock_enabled")
        val STUDY_NUDGE_ENABLED = booleanPreferencesKey("study_nudge_enabled")
        val STUDY_NUDGE_TONE = stringPreferencesKey("study_nudge_tone")
        val FULL_SCREEN_GRAYSCALE_ENABLED = booleanPreferencesKey("full_screen_grayscale_enabled")
        val USER_ENABLE_DUMB_PHONE = booleanPreferencesKey("user_enable_dumb_phone")
        val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HOME_CARD_SHAPE = intPreferencesKey("home_card_shape")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val LAST_SEEN_WHATS_NEW_VERSION = intPreferencesKey("last_seen_whats_new_version")
    }

    val settingsFlow: Flow<AppSettingsSnapshot> = context.appSettingDataStore.data.map { prefs ->
        val shortForms = buildSet {
            if (prefs[Keys.BLOCK_YOUTUBE_SHORTS] == true) add(ShortFormPlatform.YOUTUBE)
            if (prefs[Keys.BLOCK_INSTAGRAM_REELS] == true) add(ShortFormPlatform.INSTAGRAM)
            if (prefs[Keys.BLOCK_TIKTOK] == true) add(ShortFormPlatform.TIKTOK)
            if (prefs[Keys.BLOCK_NAVER_CLIP] == true) add(ShortFormPlatform.NAVER_CLIP)
            if (prefs[Keys.BLOCK_FACEBOOK_REELS] == true) add(ShortFormPlatform.FACEBOOK)
        }
        AppSettingsSnapshot(
            defaultLockType = prefs[Keys.DEFAULT_LOCK_TYPE]
                ?.let { runCatching { LockType.valueOf(it) }.getOrNull() }
                ?: LockType.PHONE_LOCK,
            ironWallEnabled = prefs[Keys.IRON_WALL_ENABLED] ?: true,
            preventEditReservedLock = prefs[Keys.PREVENT_EDIT_RESERVED] ?: true,
            preventEditMinutesBefore = prefs[Keys.PREVENT_EDIT_MINUTES] ?: 60,
            emergencyMission = prefs[Keys.EMERGENCY_MISSION]
                ?.let { runCatching { EmergencyDismissMission.valueOf(it) }.getOrNull() }
                ?: EmergencyDismissMission.TOUCH,
            touchDismissDailyCount = prefs[Keys.TOUCH_DAILY_COUNT] ?: 0,
            touchDismissLastDate = prefs[Keys.TOUCH_LAST_DATE] ?: "",
            lockAgainMinutes = prefs[Keys.LOCK_AGAIN_MINUTES] ?: 10,
            allowedApps = prefs[Keys.WHITE_APPS] ?: emptySet(),
            blockedApps = prefs[Keys.BLACK_APPS] ?: emptySet(),
            dumbPhoneApps = prefs[Keys.FOOL_APPS] ?: emptySet(),
            dumbPhoneModeEnabled = prefs[Keys.DUMB_PHONE_ENABLED] ?: false,
            dumbPhoneEndAtMillis = prefs[Keys.DUMB_PHONE_END_AT] ?: 0L,
            dumbPhoneStartWallMs = prefs[Keys.DUMB_PHONE_START_WALL] ?: 0L,
            dumbPhoneStartElapsedMs = prefs[Keys.DUMB_PHONE_START_ELAPSED] ?: 0L,
            dumbPhoneDurationMs = prefs[Keys.DUMB_PHONE_DURATION] ?: 0L,
            dumbPhoneBootCount = prefs[Keys.DUMB_PHONE_BOOT_COUNT] ?: -1,
            dumbPhoneCheckpoint = Keys.DUMB_PHONE_CP.read(prefs),
            blockSettingsLockedUntilMillis = prefs[Keys.BLOCK_SETTINGS_LOCKED_UNTIL] ?: 0L,
            blockLockStartWallMs = prefs[Keys.BLOCK_LOCK_START_WALL] ?: 0L,
            blockLockStartElapsedMs = prefs[Keys.BLOCK_LOCK_START_ELAPSED] ?: 0L,
            blockLockDurationMs = prefs[Keys.BLOCK_LOCK_DURATION] ?: 0L,
            blockLockBootCount = prefs[Keys.BLOCK_LOCK_BOOT_COUNT] ?: -1,
            blockLockCheckpoint = Keys.BLOCK_LOCK_CP.read(prefs),
            uiThemeStyle = prefs[Keys.UI_THEME_STYLE] ?: "GLASS",
            dangerModeEnabled = prefs[Keys.DANGER_MODE_ENABLED] ?: false,
            blockedShortForms = shortForms,
            blockedSites = prefs[Keys.BLOCKED_SITES] ?: emptySet(),
            blockedBehaviorPresets = prefs[Keys.BLOCKED_BEHAVIOR_PRESETS] ?: emptySet(),
            customBehaviorKeywords = prefs[Keys.CUSTOM_BEHAVIOR_KEYWORDS] ?: emptySet(),
            blockedInputKeywords = prefs[Keys.BLOCKED_INPUT_KEYWORDS] ?: emptySet(),
            blockIncognitoEnabled = prefs[Keys.BLOCK_INCOGNITO] ?: false,
            inAppBrowserBlockEnabled = prefs[Keys.IN_APP_BROWSER_BLOCK] ?: true,
            autoLockOnChargingEnabled = prefs[Keys.AUTO_LOCK_CHARGING] ?: false,
            quoteCategory = prefs[Keys.QUOTE_CATEGORY] ?: "CALM",
            blockedAttemptCount = prefs[Keys.BLOCKED_ATTEMPT_COUNT] ?: 0,
            lockScreenMessage = prefs[Keys.LOCK_SCREEN_MESSAGE] ?: "지금의 1시간이 내일의 격차를 만듭니다.",
            snsLowStimulusEnabled = prefs[Keys.SNS_LOW_STIMULUS_ENABLED] ?: false,
            snsLowStimulusLevel = (prefs[Keys.SNS_LOW_STIMULUS_LEVEL] ?: 1).coerceIn(0, 2),
            snsLowStimulusApps = prefs[Keys.SNS_LOW_STIMULUS_APPS] ?: AppSettingsSnapshot.DEFAULT_SNS_LOW_STIMULUS_APPS,
            shizukuStrictLockEnabled = prefs[Keys.SHIZUKU_STRICT_LOCK] ?: false,
            studyNudgeEnabled = prefs[Keys.STUDY_NUDGE_ENABLED] ?: true,
            studyNudgeTone = prefs[Keys.STUDY_NUDGE_TONE] ?: "SOFT",
            fullScreenGrayscaleEnabled = prefs[Keys.FULL_SCREEN_GRAYSCALE_ENABLED] ?: false,
            userEnableDumbPhone = prefs[Keys.USER_ENABLE_DUMB_PHONE] ?: false,
            darkThemeEnabled = prefs[Keys.DARK_THEME_ENABLED] ?: true,
            lastSeenWhatsNewVersion = prefs[Keys.LAST_SEEN_WHATS_NEW_VERSION] ?: 0,
        )
    }

    val fullScreenGrayscaleEnabledFlow: Flow<Boolean> =
        context.appSettingDataStore.data.map { it[Keys.FULL_SCREEN_GRAYSCALE_ENABLED] ?: false }

    val userEnableDumbPhoneFlow: Flow<Boolean> =
        context.appSettingDataStore.data.map { it[Keys.USER_ENABLE_DUMB_PHONE] ?: false }

    val darkThemeEnabledFlow: Flow<Boolean> =
        context.appSettingDataStore.data.map { it[Keys.DARK_THEME_ENABLED] ?: true }

    val lastSeenWhatsNewVersionFlow: Flow<Int> =
        context.appSettingDataStore.data.map { it[Keys.LAST_SEEN_WHATS_NEW_VERSION] ?: 0 }

    suspend fun setFullScreenGrayscaleEnabled(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.FULL_SCREEN_GRAYSCALE_ENABLED] = enabled }
    }

    suspend fun setUserEnableDumbPhone(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.USER_ENABLE_DUMB_PHONE] = enabled }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.appSettingDataStore.edit {
            it[Keys.DARK_THEME_ENABLED] = enabled
            // The old switch now sets an explicit mode in the redesign's theme settings.
            it[Keys.THEME_MODE] = (if (enabled) ThemeMode.DARK else ThemeMode.LIGHT).key
        }
    }

    /** 설정 › 화면: palette, mode (system/dark/light), home card shape, reduce transparency. */
    val themeSettingsFlow: Flow<ThemeSettings> =
        context.appSettingDataStore.data.map { prefs ->
            ThemeSettingsCodec.decode(
                StoredThemeSettings(
                    palette = prefs[Keys.THEME_PALETTE],
                    mode = prefs[Keys.THEME_MODE],
                    homeCardShape = prefs[Keys.HOME_CARD_SHAPE],
                    reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY],
                    legacyDarkTheme = prefs[Keys.DARK_THEME_ENABLED],
                ),
            )
        }

    suspend fun setThemeSettings(settings: ThemeSettings) {
        val stored = ThemeSettingsCodec.encode(settings)
        context.appSettingDataStore.edit {
            it[Keys.THEME_PALETTE] = stored.palette ?: PaletteId.VERMILLION.key
            it[Keys.THEME_MODE] = stored.mode ?: ThemeMode.SYSTEM.key
            it[Keys.HOME_CARD_SHAPE] = stored.homeCardShape ?: HomeCardShape.BAR.number
            it[Keys.REDUCE_TRANSPARENCY] = stored.reduceTransparency ?: false
        }
    }

    suspend fun setLastSeenWhatsNewVersion(version: Int) {
        context.appSettingDataStore.edit { it[Keys.LAST_SEEN_WHATS_NEW_VERSION] = version }
    }

    /**
     * Checks whether a daily app limit update is permitted under anti-bypass rules:
     * when [antiBypassActive] is true, adding a new limit or tightening (lowering) an existing
     * daily limit is allowed, whereas raising or loosening an existing limit is denied.
     */
    fun canTightenDailyAppLimit(
        existingMinutes: Int?,
        newMinutes: Int,
        antiBypassActive: Boolean,
    ): Boolean {
        if (newMinutes <= 0) return false
        if (!antiBypassActive) return true
        return existingMinutes == null || newMinutes <= existingMinutes
    }

    suspend fun setStudyNudgeEnabled(enabled: Boolean) {
        context.getSharedPreferences("deepoff_nudge_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("study_nudge_enabled", enabled).apply()
        context.appSettingDataStore.edit { it[Keys.STUDY_NUDGE_ENABLED] = enabled }
    }

    suspend fun setStudyNudgeTone(tone: String) {
        val normalized = if (tone == "HARD") "HARD" else "SOFT"
        context.getSharedPreferences("deepoff_nudge_prefs", Context.MODE_PRIVATE)
            .edit().putString("study_nudge_tone", normalized).apply()
        context.appSettingDataStore.edit { it[Keys.STUDY_NUDGE_TONE] = normalized }
    }

    suspend fun setShizukuStrictLockEnabled(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.SHIZUKU_STRICT_LOCK] = enabled }
    }

    suspend fun setSnsLowStimulusEnabled(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.SNS_LOW_STIMULUS_ENABLED] = enabled }
    }

    suspend fun setSnsLowStimulusLevel(level: Int) {
        context.appSettingDataStore.edit { it[Keys.SNS_LOW_STIMULUS_LEVEL] = level.coerceIn(0, 2) }
    }

    suspend fun setSnsLowStimulusApps(apps: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.SNS_LOW_STIMULUS_APPS] = apps }
    }

    suspend fun setInAppBrowserBlock(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.IN_APP_BROWSER_BLOCK] = enabled }
    }

    suspend fun setBlockIncognito(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.BLOCK_INCOGNITO] = enabled }
    }

    suspend fun setAutoLockOnCharging(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.AUTO_LOCK_CHARGING] = enabled }
    }

    suspend fun setQuoteCategory(category: String) {
        context.appSettingDataStore.edit { it[Keys.QUOTE_CATEGORY] = category }
    }

    suspend fun incrementBlockedAttemptCount() {
        context.appSettingDataStore.edit {
            it[Keys.BLOCKED_ATTEMPT_COUNT] = (it[Keys.BLOCKED_ATTEMPT_COUNT] ?: 0) + 1
        }
    }

    suspend fun setBlockedSites(sites: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.BLOCKED_SITES] = sites }
    }

    suspend fun setBlockedBehaviorPresets(presets: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.BLOCKED_BEHAVIOR_PRESETS] = presets }
    }

    suspend fun setCustomBehaviorKeywords(keywords: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.CUSTOM_BEHAVIOR_KEYWORDS] = keywords }
    }

    suspend fun setBlockedInputKeywords(keywords: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.BLOCKED_INPUT_KEYWORDS] = keywords }
    }

    suspend fun setIronWall(enabled: Boolean) {
        // 철벽 모드는 필수 시스템 권한에 편입되어 항상 활성화 유지
        context.appSettingDataStore.edit { it[Keys.IRON_WALL_ENABLED] = true }
    }

    suspend fun setPreventEditReservedLock(enabled: Boolean, minutesBefore: Int = 60) {
        context.appSettingDataStore.edit {
            it[Keys.PREVENT_EDIT_RESERVED] = enabled
            it[Keys.PREVENT_EDIT_MINUTES] = minutesBefore.coerceAtLeast(1)
        }
    }

    suspend fun setEmergencyMission(mission: EmergencyDismissMission) {
        context.appSettingDataStore.edit { it[Keys.EMERGENCY_MISSION] = mission.name }
    }

    suspend fun setShortFormBlock(platform: ShortFormPlatform, enabled: Boolean) {
        context.appSettingDataStore.edit { prefs ->
            when (platform) {
                ShortFormPlatform.YOUTUBE -> prefs[Keys.BLOCK_YOUTUBE_SHORTS] = enabled
                ShortFormPlatform.INSTAGRAM -> prefs[Keys.BLOCK_INSTAGRAM_REELS] = enabled
                ShortFormPlatform.TIKTOK -> prefs[Keys.BLOCK_TIKTOK] = enabled
                ShortFormPlatform.NAVER_CLIP -> prefs[Keys.BLOCK_NAVER_CLIP] = enabled
                ShortFormPlatform.FACEBOOK -> prefs[Keys.BLOCK_FACEBOOK_REELS] = enabled
            }
        }
    }

    suspend fun setAllowedApps(packages: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.WHITE_APPS] = packages }
    }

    suspend fun setBlockedApps(packages: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.BLACK_APPS] = packages }
    }

    suspend fun setDumbPhoneApps(apps: Set<String>) {
        context.appSettingDataStore.edit { it[Keys.FOOL_APPS] = apps }
    }

    suspend fun setDumbPhoneMode(enabled: Boolean, apps: Set<String>? = null, endAtMillis: Long? = null) {
        context.appSettingDataStore.edit {
            it[Keys.DUMB_PHONE_ENABLED] = enabled
            if (apps != null) it[Keys.FOOL_APPS] = apps
            if (!enabled) {
                it[Keys.DUMB_PHONE_END_AT] = 0L
                it[Keys.DUMB_PHONE_START_WALL] = 0L
                it[Keys.DUMB_PHONE_START_ELAPSED] = 0L
                it[Keys.DUMB_PHONE_DURATION] = 0L
                it[Keys.DUMB_PHONE_BOOT_COUNT] = -1
                Keys.DUMB_PHONE_CP.clear(it)
            } else if (endAtMillis != null) {
                val nowWall = System.currentTimeMillis()
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                val duration = (endAtMillis - nowWall).coerceAtLeast(0L)
                it[Keys.DUMB_PHONE_END_AT] = endAtMillis
                it[Keys.DUMB_PHONE_START_WALL] = nowWall
                it[Keys.DUMB_PHONE_START_ELAPSED] = nowElapsed
                it[Keys.DUMB_PHONE_DURATION] = duration
                it[Keys.DUMB_PHONE_BOOT_COUNT] = BootSession.currentBootCount
                Keys.DUMB_PHONE_CP.clear(it)
            }
        }
    }

    /**
     * Saves the remaining time of the dumb-phone and block-settings locks on the monotonic clock.
     * After a reboot the first call re-anchors the locks to the new boot, so a later wall-clock change
     * cannot end them.
     */
    suspend fun checkpointProtectionLocks() {
        val bootCount = BootSession.currentBootCount
        if (bootCount < 0) return
        context.appSettingDataStore.edit {
            val nowWall = System.currentTimeMillis()
            val nowElapsed = android.os.SystemClock.elapsedRealtime()
            val dumbEnd = it[Keys.DUMB_PHONE_END_AT] ?: 0L
            if ((it[Keys.DUMB_PHONE_ENABLED] ?: false) && dumbEnd > 0L) {
                val remaining = BootSession.computeRemainingMillis(
                    nowWallMs = nowWall,
                    nowElapsedMs = nowElapsed,
                    currentBootCount = bootCount,
                    startWallMs = it[Keys.DUMB_PHONE_START_WALL] ?: 0L,
                    startElapsedMs = it[Keys.DUMB_PHONE_START_ELAPSED] ?: 0L,
                    startBootCount = it[Keys.DUMB_PHONE_BOOT_COUNT] ?: -1,
                    endWallMs = dumbEnd,
                    durationMs = it[Keys.DUMB_PHONE_DURATION] ?: 0L,
                    checkpoint = Keys.DUMB_PHONE_CP.read(it),
                )
                if (remaining > 0L) {
                    Keys.DUMB_PHONE_CP.write(it, ElapsedCheckpoint(remaining, nowElapsed, nowWall, bootCount))
                }
            }
            val blockEnd = it[Keys.BLOCK_SETTINGS_LOCKED_UNTIL] ?: 0L
            if (blockEnd > 0L) {
                val remaining = BootSession.computeRemainingMillis(
                    nowWallMs = nowWall,
                    nowElapsedMs = nowElapsed,
                    currentBootCount = bootCount,
                    startWallMs = it[Keys.BLOCK_LOCK_START_WALL] ?: 0L,
                    startElapsedMs = it[Keys.BLOCK_LOCK_START_ELAPSED] ?: 0L,
                    startBootCount = it[Keys.BLOCK_LOCK_BOOT_COUNT] ?: -1,
                    endWallMs = blockEnd,
                    durationMs = it[Keys.BLOCK_LOCK_DURATION] ?: 0L,
                    checkpoint = Keys.BLOCK_LOCK_CP.read(it),
                )
                if (remaining > 0L) {
                    Keys.BLOCK_LOCK_CP.write(it, ElapsedCheckpoint(remaining, nowElapsed, nowWall, bootCount))
                }
            }
        }
    }

    suspend fun setBlockSettingsLockedUntil(untilMillis: Long) {
        context.appSettingDataStore.edit {
            val nowWall = System.currentTimeMillis()
            val nowElapsed = android.os.SystemClock.elapsedRealtime()
            val currentBoot = BootSession.currentBootCount
            val existingEndMs = it[Keys.BLOCK_SETTINGS_LOCKED_UNTIL] ?: 0L
            val existingRemaining = if (existingEndMs > 0L) {
                BootSession.computeRemainingMillis(
                    nowWallMs = nowWall,
                    nowElapsedMs = nowElapsed,
                    currentBootCount = currentBoot,
                    startWallMs = it[Keys.BLOCK_LOCK_START_WALL] ?: 0L,
                    startElapsedMs = it[Keys.BLOCK_LOCK_START_ELAPSED] ?: 0L,
                    startBootCount = it[Keys.BLOCK_LOCK_BOOT_COUNT] ?: -1,
                    endWallMs = existingEndMs,
                    durationMs = it[Keys.BLOCK_LOCK_DURATION] ?: 0L,
                    checkpoint = Keys.BLOCK_LOCK_CP.read(it),
                )
            } else {
                0L
            }

            if (untilMillis <= 0L) {
                if (existingRemaining > 0L) return@edit
                it[Keys.BLOCK_SETTINGS_LOCKED_UNTIL] = 0L
                it[Keys.BLOCK_LOCK_START_WALL] = 0L
                it[Keys.BLOCK_LOCK_START_ELAPSED] = 0L
                it[Keys.BLOCK_LOCK_DURATION] = 0L
                it[Keys.BLOCK_LOCK_BOOT_COUNT] = -1
                Keys.BLOCK_LOCK_CP.clear(it)
            } else {
                val maxDurationMs = MAX_BLOCK_SETTINGS_LOCK_MINUTES * 60_000L
                val duration = (untilMillis - nowWall).coerceIn(0L, maxDurationMs)
                val newEndMs = nowWall + duration
                if (existingRemaining > 0L && (newEndMs < existingEndMs || duration < existingRemaining)) return@edit
                it[Keys.BLOCK_SETTINGS_LOCKED_UNTIL] = newEndMs
                it[Keys.BLOCK_LOCK_START_WALL] = nowWall
                it[Keys.BLOCK_LOCK_START_ELAPSED] = nowElapsed
                it[Keys.BLOCK_LOCK_DURATION] = duration
                it[Keys.BLOCK_LOCK_BOOT_COUNT] = currentBoot
                Keys.BLOCK_LOCK_CP.clear(it)
            }
        }
    }

    suspend fun setBlockSettingsLockMinutes(minutes: Int) {
        val clampedMinutes = minutes.coerceIn(1, MAX_BLOCK_SETTINGS_LOCK_MINUTES)
        setBlockSettingsLockedUntil(System.currentTimeMillis() + clampedMinutes * 60_000L)
    }

    /**
     * 원격 긴급 복구(Remote Recovery) 전용: 요청된 대상 보호 잠금을 즉시 해제합니다.
     * 지원 대상: "all", "phone_lock", "app_lock", "block_settings_lock", "dumb_phone".
     */
    suspend fun clearProtectionLocksForRemoteRecovery(targets: Set<String> = setOf("all")) {
        val normalized = targets.map { it.trim().lowercase() }.toSet()
        val clearAll = normalized.isEmpty() || "all" in normalized
        val clearPhoneLock = clearAll || "phone_lock" in normalized
        val clearAppLock = clearAll || "app_lock" in normalized
        val clearBlockSettingsLock = clearAll || "block_settings_lock" in normalized
        val clearDumbPhone = clearAll || "dumb_phone" in normalized

        if (clearPhoneLock || clearAppLock) {
            context.timerDataStore.edit { prefs ->
                if (clearAll) {
                    prefs.remove(ACTIVE_TIMER_JSON_KEY)
                } else {
                    val raw = prefs[ACTIVE_TIMER_JSON_KEY]
                    val storedTimer = raw?.let {
                        runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<TimerInfo>(it) }.getOrNull()
                    }
                    val shouldRemove = when (storedTimer?.lockType) {
                        LockType.PHONE_LOCK -> clearPhoneLock
                        LockType.APP_LOCK -> clearAppLock
                        null -> false
                    }
                    if (shouldRemove) {
                        prefs.remove(ACTIVE_TIMER_JSON_KEY)
                    }
                }
            }
        }
        if (clearBlockSettingsLock || clearDumbPhone) {
            context.appSettingDataStore.edit { prefs ->
                if (clearBlockSettingsLock) {
                    prefs[Keys.BLOCK_SETTINGS_LOCKED_UNTIL] = 0L
                    prefs[Keys.BLOCK_LOCK_START_WALL] = 0L
                    prefs[Keys.BLOCK_LOCK_START_ELAPSED] = 0L
                    prefs[Keys.BLOCK_LOCK_DURATION] = 0L
                    prefs[Keys.BLOCK_LOCK_BOOT_COUNT] = -1
                }
                if (clearDumbPhone) {
                    prefs[Keys.DUMB_PHONE_ENABLED] = false
                    prefs[Keys.DUMB_PHONE_END_AT] = 0L
                    prefs[Keys.DUMB_PHONE_START_WALL] = 0L
                    prefs[Keys.DUMB_PHONE_START_ELAPSED] = 0L
                    prefs[Keys.DUMB_PHONE_DURATION] = 0L
                    prefs[Keys.DUMB_PHONE_BOOT_COUNT] = -1
                }
            }
        }
    }

    suspend fun setUiThemeStyle(style: String) {
        context.appSettingDataStore.edit { it[Keys.UI_THEME_STYLE] = style }
    }

    suspend fun setDangerModeEnabled(enabled: Boolean) {
        context.appSettingDataStore.edit { it[Keys.DANGER_MODE_ENABLED] = enabled }
    }

    suspend fun setLockScreenMessage(message: String) {
        context.appSettingDataStore.edit { it[Keys.LOCK_SCREEN_MESSAGE] = message }
    }

    suspend fun setPreventEdit(enabled: Boolean, minutesBefore: Int = 60) {
        context.appSettingDataStore.edit {
            it[Keys.PREVENT_EDIT_RESERVED] = enabled
            it[Keys.PREVENT_EDIT_MINUTES] = minutesBefore
        }
    }

    /**
     * 터치 연타 긴급 해제 횟수: 최초 400회, 같은 날 해제할 때마다 +400회씩 누적 증가, 다음 날 초기화.
     */
    suspend fun requiredTouchCount(todayIsoDate: String): Int {
        val snap = settingsFlow.first()
        val count = if (snap.touchDismissLastDate == todayIsoDate) snap.touchDismissDailyCount else 0
        return (count + 1) * 400
    }

    suspend fun incrementTouchDismissCount(todayIsoDate: String) {
        context.appSettingDataStore.edit { prefs ->
            val current = if (prefs[Keys.TOUCH_LAST_DATE] == todayIsoDate) {
                prefs[Keys.TOUCH_DAILY_COUNT] ?: 0
            } else {
                0
            }
            prefs[Keys.TOUCH_LAST_DATE] = todayIsoDate
            prefs[Keys.TOUCH_DAILY_COUNT] = current + 1
        }
    }

    companion object {
        const val MAX_BLOCK_SETTINGS_LOCK_MINUTES = 7 * 24 * 60 // 10,080 minutes (7 days)
    }
}

@Singleton
class TimerPreference @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val activeTimerKey = ACTIVE_TIMER_JSON_KEY
    private val timeTamperDetectedKey = longPreferencesKey("last_time_tamper_at")

    val activeTimerFlow: Flow<TimerInfo?> = context.timerDataStore.data.map { prefs ->
        prefs[activeTimerKey]?.let { raw ->
            runCatching { json.decodeFromString<TimerInfo>(raw) }.getOrNull()
        }
    }

    suspend fun saveActiveTimer(timerInfo: TimerInfo?) {
        context.timerDataStore.edit { prefs ->
            if (timerInfo == null) {
                prefs.remove(activeTimerKey)
            } else {
                val toSave = if (
                    timerInfo.startBootCount < 0 &&
                    BootSession.currentBootCount >= 0 &&
                    abs(System.currentTimeMillis() - timerInfo.startWallTimeMs) < 60_000L &&
                    android.os.SystemClock.elapsedRealtime() >= timerInfo.startElapsedRealtimeMs
                ) {
                    timerInfo.copy(startBootCount = BootSession.currentBootCount)
                } else {
                    timerInfo
                }
                prefs[activeTimerKey] = json.encodeToString(toSave)
            }
        }
    }

    /**
     * Saves the active lock's remaining time (and a running emergency wait) on the monotonic clock.
     * After a reboot the first call re-anchors the lock to the new boot. Returns the stored timer.
     */
    suspend fun checkpointActiveTimer(): TimerInfo? {
        val bootCount = BootSession.currentBootCount
        var result: TimerInfo? = null
        context.timerDataStore.edit { prefs ->
            val timer = prefs[activeTimerKey]?.let { raw ->
                runCatching { json.decodeFromString<TimerInfo>(raw) }.getOrNull()
            } ?: return@edit
            result = timer
            if (bootCount < 0) return@edit
            val nowWall = System.currentTimeMillis()
            val nowElapsed = android.os.SystemClock.elapsedRealtime()
            val remaining = timer.remainingMillis(nowWall, nowElapsed, bootCount)
            if (remaining <= 0L) return@edit
            val updated = timer.copy(
                checkpoint = ElapsedCheckpoint(remaining, nowElapsed, nowWall, bootCount),
                emergencyWait = timer.emergencyWait?.withCheckpoint(nowWall, nowElapsed, bootCount),
            )
            prefs[activeTimerKey] = json.encodeToString(updated)
            result = updated
        }
        return result
    }

    /** Applies [transform] to the active lock's emergency wait and returns the stored timer. */
    suspend fun updateEmergencyWait(transform: (EmergencyWait?) -> EmergencyWait?): TimerInfo? {
        var result: TimerInfo? = null
        context.timerDataStore.edit { prefs ->
            val timer = prefs[activeTimerKey]?.let { raw ->
                runCatching { json.decodeFromString<TimerInfo>(raw) }.getOrNull()
            } ?: return@edit
            val updated = timer.copy(emergencyWait = transform(timer.emergencyWait))
            prefs[activeTimerKey] = json.encodeToString(updated)
            result = updated
        }
        return result
    }

    suspend fun recordTimeTamper(timestampMs: Long) {
        context.timerDataStore.edit { it[timeTamperDetectedKey] = timestampMs }
    }
}
