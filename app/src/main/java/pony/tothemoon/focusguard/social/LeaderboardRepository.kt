package pony.tothemoon.focusguard.social

import pony.tothemoon.core.friendalarm.ProfileCharacter
import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

object ActivityStatus {
    const val FOCUSING = "FOCUSING"
    const val SNS = "SNS"
    const val VIDEO = "VIDEO"
    const val GAME = "GAME"
    const val WEB = "WEB"
    const val STUDY = "STUDY"
    const val IDLE = "IDLE"

    private val VALID_CODES = setOf(FOCUSING, SNS, VIDEO, GAME, WEB, STUDY, IDLE)

    fun normalize(raw: String?): String {
        val upper = raw?.trim()?.uppercase(Locale.US).orEmpty()
        return if (upper in VALID_CODES) upper else IDLE
    }

    fun toKoreanLabel(code: String): String = when (code.trim().uppercase(Locale.US)) {
        FOCUSING -> "집중 중"
        SNS -> "SNS"
        VIDEO -> "영상 시청"
        GAME -> "게임"
        WEB -> "웹 서핑"
        STUDY -> "학습/업무"
        else -> "대기 중"
    }

    /**
     * 포그라운드 패키지명을 7개 프라이버시 안전 카테고리로만 매핑합니다.
     * 원본 앱 이름이나 패키지명은 절대 서버에 저장·전송하지 않습니다.
     */
    fun categorizePackage(pkg: String?, isFocusing: Boolean): String {
        if (isFocusing) return FOCUSING
        val p = pkg?.trim()?.lowercase(Locale.US).orEmpty()
        if (p.isBlank()) return IDLE
        if (p == "pony.tothemoon.focusguard" ||
            p == "com.android.systemui" ||
            p.contains("launcher") ||
            p.contains("trebuchet")
        ) {
            return IDLE
        }

        // VIDEO
        if (p.startsWith("com.google.android.youtube") ||
            p.startsWith("com.zhiliaoapp.musically") ||
            p.startsWith("com.ss.android.ugc.trill") ||
            p.startsWith("com.netflix.") ||
            p.startsWith("com.disney.") ||
            p.startsWith("tv.twitch.") ||
            p == "com.navercorp.game.android.community" ||
            p.startsWith("kr.co.nowcom.") ||
            p.startsWith("net.cj.cjhv.gs.tving") ||
            p.startsWith("kr.co.captv.pooq") ||
            p.startsWith("com.coupang.mobile.play") ||
            p.startsWith("com.frograms.wplay") ||
            p.startsWith("com.bilibili.") ||
            p.startsWith("com.nhn.android.webtoon") ||
            p.startsWith("com.kakao.page") ||
            p.startsWith("com.kakao.webtoon")
        ) {
            return VIDEO
        }

        // SNS
        if (p.startsWith("com.instagram.") ||
            p.startsWith("com.facebook.") ||
            p.startsWith("com.twitter.") ||
            p.startsWith("com.x.") ||
            p == "com.kakao.talk" ||
            p.startsWith("jp.naver.line") ||
            p.startsWith("com.discord") ||
            p.startsWith("com.reddit.") ||
            p.startsWith("com.snapchat.") ||
            p.startsWith("org.telegram.") ||
            p.startsWith("com.whatsapp") ||
            p.startsWith("com.nhn.android.navercafe") ||
            p.startsWith("com.nhn.android.band") ||
            p.startsWith("com.everytime.") ||
            p.startsWith("com.teamblind.") ||
            p.startsWith("com.pinterest")
        ) {
            return SNS
        }

        // GAME
        if (p.startsWith("com.supercell.") ||
            p.startsWith("com.riotgames.") ||
            p.startsWith("com.nexon.") ||
            p.startsWith("com.netmarble.") ||
            p.startsWith("com.ncsoft.") ||
            p.startsWith("com.com2us.") ||
            p.startsWith("com.krafton.") ||
            p.startsWith("com.pubg.") ||
            p.startsWith("com.mihoyo.") ||
            p.startsWith("com.hoyoverse.") ||
            p.startsWith("com.mojang.") ||
            p.startsWith("com.roblox.") ||
            p.startsWith("com.nianticlabs.") ||
            p.startsWith("com.ea.game") ||
            p.startsWith("com.gameloft.") ||
            p.startsWith("com.king.") ||
            p.startsWith("com.blizzard.") ||
            p.startsWith("com.valve.") ||
            p.startsWith("com.devsisters.") ||
            p.startsWith("com.kakaogames.") ||
            p.startsWith("com.smilegate.") ||
            p.startsWith("com.pearlabyss.") ||
            p.startsWith("com.shiftup.") ||
            p.startsWith("com.neowiz.") ||
            p.startsWith("com.gravity.") ||
            p.startsWith("com.bandainamcoent.") ||
            p.startsWith("com.square_enix.") ||
            p.startsWith("com.nintendo.") ||
            p.startsWith("com.activision.") ||
            p.startsWith("com.epicgames.") ||
            p.startsWith("com.garena.") ||
            p.startsWith("jp.konami.") ||
            p.startsWith("com.tencent.ig") ||
            p.contains(".game.") ||
            p.contains(".games.")
        ) {
            return GAME
        }

        // WEB
        if (p == "com.android.chrome" ||
            p.startsWith("com.sec.android.app.sbrowser") ||
            p.startsWith("org.mozilla.") ||
            p.startsWith("com.microsoft.emmx") ||
            p.startsWith("com.naver.whale") ||
            p.startsWith("com.brave.browser") ||
            p.startsWith("com.opera.") ||
            p.startsWith("com.duckduckgo.") ||
            p == "com.nhn.android.search" ||
            p.startsWith("net.daum.android.daum") ||
            p == "com.google.android.googlequicksearchbox"
        ) {
            return WEB
        }

        // STUDY
        if (p.startsWith("notion.id") ||
            p.startsWith("md.obsidian") ||
            p.startsWith("com.samsung.android.app.notes") ||
            p.startsWith("com.google.android.apps.docs") ||
            p.startsWith("com.google.android.apps.classroom") ||
            p.startsWith("com.microsoft.office.") ||
            p.startsWith("com.microsoft.teams") ||
            p == "com.slack" ||
            p.startsWith("us.zoom.") ||
            p.startsWith("com.ichi2.anki") ||
            p.startsWith("com.quizlet.") ||
            p.startsWith("com.duolingo") ||
            p.startsWith("com.mathpresso.qanda") ||
            p.startsWith("com.pallo.passiontimerscoped") ||
            p.startsWith("cc.forestapp") ||
            p.startsWith("com.ebs.") ||
            p.startsWith("net.megastudy.") ||
            p.startsWith("com.etoos.") ||
            p.startsWith("com.adobe.reader") ||
            p.startsWith("com.ridi.") ||
            p.startsWith("com.millie.") ||
            p.startsWith("com.kyobo.") ||
            p.startsWith("com.github.") ||
            p.startsWith("com.termux") ||
            p == "com.google.android.gm" ||
            p == "com.google.android.calendar"
        ) {
            return STUDY
        }

        return IDLE
    }
}

data class FriendRequestItem(
    val fromUid: String,
    val fromUsername: String,
    val fromDisplayName: String,
    val fromFriendCode: String,
    val createdAtMs: Long,
)

data class FriendLeaderboardEntry(
    val uid: String,
    val nickname: String,
    val friendCode: String,
    val todayFocusMinutes: Int,
    val weekFocusMinutes: Int,
    val streakDays: Int,
    val isFocusingNow: Boolean,
    val focusStartEpochMs: Long,
    val isMe: Boolean = false,
    val todayUsageMinutes: Int = 0,
    val dailyUsageMinutes: List<Int> = emptyList(),
    val dailyFocusMinutes: List<Int> = emptyList(),
    val activityStatus: String = ActivityStatus.IDLE,
    val isFocusing: Boolean = isFocusingNow,
    val username: String = "",
    val photoBase64: String = "",
    /** Stored `characterId` (null for an older app or an unknown value): friends see this character. */
    val characterId: String? = null,
)

typealias LeaderboardEntry = FriendLeaderboardEntry

@Singleton
class LeaderboardRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val firestore: FirebaseFirestore? = runCatching {
        FirebaseFirestore.getInstance()
    }.getOrNull()

    private val localPrefs by lazy {
        context.getSharedPreferences("deepoff_social_profile_v6", Context.MODE_PRIVATE)
    }

    fun isAvailable(): Boolean = firestore != null

    private val _usernameNotice = MutableStateFlow<String?>(null)

    /** Set when the sign-up username could not be claimed during the first profile write; null otherwise. */
    val usernameNotice: StateFlow<String?> = _usernameNotice.asStateFlow()

    /** The code last seen on this account's profile, or "" before the first profile load. Never invents one. */
    fun getCachedFriendCode(uid: String): String {
        val saved = localPrefs.getString("friend_code_$uid", null)?.trim()
        return saved?.takeIf(FriendCodeGenerator::isValid).orEmpty()
    }

    private fun saveCachedFriendCode(uid: String, code: String) {
        localPrefs.edit().putString("friend_code_$uid", code).apply()
    }

    private fun isValidLoginId(username: String): Boolean = UsernameClaimPolicy.isValidLoginId(username)

    private fun normalizeLoginId(raw: String): String = raw.trim().lowercase(Locale.US).replace(" ", "")

    private fun currentEmailLoginUsername(): String? = runCatching {
        FirebaseAuth.getInstance().currentUser
            ?.takeIf { user -> user.providerData.any { it.providerId == "password" } }
            ?.displayName
    }.getOrNull()

    fun normalizeFriendCode(rawCode: String): String =
        rawCode
            .trim()
            .uppercase(Locale.US)
            .replace(" ", "")

    suspend fun ensureUserProfile(
        uid: String,
        nickname: String,
        desiredUsername: String? = currentEmailLoginUsername(),
    ): Result<String> {
        val db = firestore
            ?: return Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return Result.failure(IllegalArgumentException("유효하지 않은 사용자 ID입니다."))
        }
        val safeNickname = sanitizeNickname(nickname)

        return runCatching {
            val userRef = db.collection(COLLECTION_USERS).document(cleanUid)
            val existing = userRef.get().await()
            val oldCode = existing.getString("friendCode")?.trim().orEmpty()
            // Only a profile without a usable code gets a new one; the old code doc is then deleted below.
            val resolvedCode = oldCode.takeIf(FriendCodeGenerator::isValid) ?: FriendCodeGenerator.generate()
            saveCachedFriendCode(cleanUid, resolvedCode)

            val todayKey = currentTodayDateKey()
            val weekKey = currentWeekKey()
            val storedTodayDate = existing.getString("todayDate")
            val storedWeekKey = existing.getString("weekKey")
            val todayMinutes = if (storedTodayDate == todayKey) {
                (existing.getLong("todayFocusMinutes")?.toInt() ?: 0).coerceIn(0, MAX_TODAY_MINUTES)
            } else 0
            val weekMinutes = if (storedWeekKey == weekKey) {
                (existing.getLong("weekFocusMinutes")?.toInt() ?: 0).coerceIn(0, MAX_WEEK_MINUTES)
            } else 0
            val streakDays = (existing.getLong("streakDays")?.toInt() ?: 0).coerceIn(0, MAX_STREAK_DAYS)
            val isFocusingNow = existing.getBoolean("isFocusingNow") ?: false
            val focusStartEpochMs = existing.getLong("focusStartEpochMs")?.coerceIn(0L, MAX_EPOCH_MS) ?: 0L
            val todayUsageMinutes = if (storedTodayDate == todayKey) {
                (existing.getLong("todayUsageMinutes")?.toInt() ?: 0).coerceIn(0, MAX_TODAY_MINUTES)
            } else 0
            val activityStatus = if (isFocusingNow) ActivityStatus.FOCUSING else ActivityStatus.normalize(existing.getString("activityStatus"))
            val dailyUsageMinutes = parseDailyMinutesList(existing, "dailyUsageMinutes")
            val dailyFocusMinutes = parseDailyMinutesList(existing, "dailyFocusMinutes")
            val existingUsername = existing.getString("username")?.trim().orEmpty()
            val requestedUsername = normalizeLoginId(desiredUsername.orEmpty()).takeIf(::isValidLoginId)
            val usernameDecision = UsernameClaimPolicy.decide(
                existing = existingUsername,
                requested = requestedUsername,
            ) { name -> lookupUsernameOwnership(db, name, cleanUid) }
            val resolvedUsername = when (usernameDecision) {
                is UsernameClaimPolicy.Decision.Keep -> usernameDecision.username
                is UsernameClaimPolicy.Decision.Claim -> usernameDecision.username
                UsernameClaimPolicy.Decision.Drop -> null
            }
            val photoBase64 = existing.getString("photoBase64")

            val profileData = buildUserProfileMap(
                uid = cleanUid,
                nickname = safeNickname,
                friendCode = resolvedCode,
                todayDate = todayKey,
                todayFocusMinutes = todayMinutes,
                todayUsageMinutes = todayUsageMinutes,
                weekKey = weekKey,
                weekFocusMinutes = weekMinutes,
                streakDays = streakDays,
                isFocusingNow = isFocusingNow,
                focusStartEpochMs = focusStartEpochMs,
                dailyUsageMinutes = dailyUsageMinutes,
                dailyFocusMinutes = dailyFocusMinutes,
                activityStatus = activityStatus,
                username = resolvedUsername,
                photoBase64 = photoBase64,
            )
            val publicProfileData = buildPublicProfileMap(cleanUid, safeNickname, resolvedCode, photoBase64)
            val codeRef = db.collection(COLLECTION_FRIEND_CODES).document(resolvedCode)
            val usernameRef = resolvedUsername?.let { db.collection(COLLECTION_USERNAMES).document(it) }

            val legacyCode = oldCode.takeIf {
                it.isNotBlank() && it != resolvedCode && !FriendCodeGenerator.isValid(it) && '/' !in it
            }
            fun buildBatch(deleteLegacyCode: Boolean, withUsername: Boolean) = db.batch().apply {
                // A username that cannot be claimed is removed from the profile instead of blocking every write.
                val keepUsername = withUsername && resolvedUsername != null
                val base = withLegacyAppNameDeletes(profileData, FieldValue.delete())
                val profileWrite = when {
                    keepUsername -> base
                    existingUsername.isNotBlank() -> base - "username" + ("username" to FieldValue.delete())
                    else -> base - "username"
                }
                set(userRef, profileWrite, SetOptions.merge())
                set(db.collection(COLLECTION_PUBLIC_PROFILES).document(cleanUid), publicProfileData, SetOptions.merge())
                set(
                    codeRef,
                    mapOf("uid" to cleanUid, "nickname" to safeNickname, "updatedAt" to FieldValue.serverTimestamp()),
                    SetOptions.merge(),
                )
                if (keepUsername && usernameRef != null) {
                    set(usernameRef, mapOf("uid" to cleanUid, "updatedAt" to FieldValue.serverTimestamp()))
                }
                // The rules require the old code doc to go when the profile's code changes (no code hoarding).
                if (deleteLegacyCode && legacyCode != null) {
                    delete(db.collection(COLLECTION_FRIEND_CODES).document(legacyCode))
                }
            }
            // Retry ladder for races and legacy leftovers: someone may take the name between the lookup and the
            // commit, and a legacy code doc owned by someone else cannot be deleted. The profile must still move on.
            var obtainedUsername = resolvedUsername
            try {
                buildBatch(deleteLegacyCode = true, withUsername = true).commit().await()
            } catch (first: Exception) {
                if (!isPermissionDenied(first)) throw first
                try {
                    obtainedUsername = null
                    buildBatch(deleteLegacyCode = true, withUsername = false).commit().await()
                } catch (second: Exception) {
                    if (legacyCode == null || !isPermissionDenied(second)) throw second
                    buildBatch(deleteLegacyCode = false, withUsername = false).commit().await()
                }
            }
            _usernameNotice.value = UsernameClaimPolicy.noticeFor(requestedUsername, obtainedUsername)
            resolvedCode
        }
    }

    suspend fun updateProfileAndFriendId(
        uid: String,
        newNickname: String,
        newRawCode: String,
    ): Result<String> = withProfileRepair(uid.trim(), sanitizeNickname(newNickname)) {
        updateProfileAndFriendIdOnce(uid, newNickname, newRawCode).getOrThrow()
    }

    private suspend fun updateProfileAndFriendIdOnce(
        uid: String,
        newNickname: String,
        newRawCode: String,
    ): Result<String> {
        val db = firestore
            ?: return Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return Result.failure(IllegalArgumentException("유효하지 않은 사용자 ID입니다."))
        }
        val safeNickname = sanitizeNickname(newNickname)

        return runCatching {
            val userRef = db.collection(COLLECTION_USERS).document(cleanUid)
            val existing = userRef.get().await()
            val oldCode = existing.getString("friendCode")?.trim().orEmpty()
            // A blank input keeps the current code.
            val normalizedNew = normalizeFriendCode(newRawCode).ifBlank { oldCode }
            if (!FriendCodeGenerator.isValid(normalizedNew)) {
                throw IllegalArgumentException("친구 코드는 모호한 문자를 뺀 영문 대문자·숫자 8자리여야 해요.")
            }
            if (normalizedNew != oldCode) {
                val targetCodeDoc = db.collection(COLLECTION_FRIEND_CODES).document(normalizedNew).get().await()
                val ownerUid = targetCodeDoc.getString("uid")
                if (targetCodeDoc.exists() && ownerUid != null && ownerUid != cleanUid) {
                    throw IllegalStateException("이미 다른 사용자가 사용 중인 친구 코드예요.")
                }
            }

            val todayKey = currentTodayDateKey()
            val weekKey = currentWeekKey()
            val todayMinutes = if (existing.getString("todayDate") == todayKey) {
                (existing.getLong("todayFocusMinutes")?.toInt() ?: 0).coerceIn(0, MAX_TODAY_MINUTES)
            } else 0
            val weekMinutes = if (existing.getString("weekKey") == weekKey) {
                (existing.getLong("weekFocusMinutes")?.toInt() ?: 0).coerceIn(0, MAX_WEEK_MINUTES)
            } else 0
            val streakDays = (existing.getLong("streakDays")?.toInt() ?: 0).coerceIn(0, MAX_STREAK_DAYS)
            val isFocusingNow = existing.getBoolean("isFocusingNow") ?: false
            val focusStartEpochMs = (existing.getLong("focusStartEpochMs") ?: 0L).coerceIn(0L, MAX_EPOCH_MS)
            val todayUsageMinutes = if (existing.getString("todayDate") == todayKey) {
                (existing.getLong("todayUsageMinutes")?.toInt() ?: 0).coerceIn(0, MAX_TODAY_MINUTES)
            } else 0
            val activityStatus = if (isFocusingNow) {
                ActivityStatus.FOCUSING
            } else {
                ActivityStatus.normalize(existing.getString("activityStatus"))
            }
            val dailyUsageMinutes = parseDailyMinutesList(existing, "dailyUsageMinutes")
            val dailyFocusMinutes = parseDailyMinutesList(existing, "dailyFocusMinutes")
            val resolvedUsername = existing.getString("username")?.trim()?.takeIf(::isValidLoginId)

            val userData = buildUserProfileMap(
                uid = cleanUid,
                nickname = safeNickname,
                friendCode = normalizedNew,
                todayDate = todayKey,
                todayFocusMinutes = todayMinutes,
                todayUsageMinutes = todayUsageMinutes,
                weekKey = weekKey,
                weekFocusMinutes = weekMinutes,
                streakDays = streakDays,
                isFocusingNow = isFocusingNow,
                focusStartEpochMs = focusStartEpochMs,
                dailyUsageMinutes = dailyUsageMinutes,
                dailyFocusMinutes = dailyFocusMinutes,
                activityStatus = activityStatus,
                username = resolvedUsername,
            )
            val batch = db.batch()
            batch.set(userRef, withLegacyAppNameDeletes(userData, FieldValue.delete()), SetOptions.merge())
            batch.set(
                db.collection(COLLECTION_PUBLIC_PROFILES).document(cleanUid),
                buildPublicProfileMap(cleanUid, safeNickname, normalizedNew, existing.getString("photoBase64")),
                SetOptions.merge(),
            )
            batch.set(
                db.collection(COLLECTION_FRIEND_CODES).document(normalizedNew),
                mapOf("uid" to cleanUid, "nickname" to safeNickname, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge(),
            )
            if (normalizedNew != oldCode && oldCode.isNotBlank() && '/' !in oldCode) {
                batch.delete(db.collection(COLLECTION_FRIEND_CODES).document(oldCode))
            }
            batch.commit().await()
            saveCachedFriendCode(cleanUid, normalizedNew)
            normalizedNew
        }
    }

    suspend fun syncMyStats(
        uid: String,
        nickname: String,
        todayFocusMinutes: Int,
        todayUsageMinutes: Int,
        weekFocusMinutes: Int,
        streakDays: Int,
        isFocusingNow: Boolean,
        focusStartEpochMs: Long,
        dailyUsageMinutes: List<Int> = emptyList(),
        dailyFocusMinutes: List<Int> = emptyList(),
        activityStatus: String = ActivityStatus.IDLE,
    ): Result<Unit> = syncFocusStats(
        uid = uid,
        nickname = nickname,
        todayFocusMinutes = todayFocusMinutes,
        weekFocusMinutes = weekFocusMinutes,
        streakDays = streakDays,
        isFocusingNow = isFocusingNow,
        focusStartEpochMs = focusStartEpochMs,
        todayUsageMinutes = todayUsageMinutes,
        dailyUsageMinutes = dailyUsageMinutes,
        dailyFocusMinutes = dailyFocusMinutes,
        activityStatus = activityStatus,
    )

    suspend fun syncFocusStats(
        uid: String,
        nickname: String,
        todayFocusMinutes: Int,
        weekFocusMinutes: Int,
        streakDays: Int,
        isFocusingNow: Boolean,
        focusStartEpochMs: Long,
        todayUsageMinutes: Int = 0,
        dailyUsageMinutes: List<Int> = emptyList(),
        dailyFocusMinutes: List<Int> = emptyList(),
        activityStatus: String = ActivityStatus.IDLE,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("유효하지 않은 사용자 ID입니다."))
        }
        val safeNickname = sanitizeNickname(nickname)

        withProfileRepair(cleanUid, safeNickname) {
            val friendCode = resolveFriendCodeForSync(db, cleanUid, safeNickname)
            val userData = buildFocusSyncPayload(
                uid = cleanUid,
                nickname = safeNickname,
                friendCode = friendCode,
                todayDate = currentTodayDateKey(),
                weekKey = currentWeekKey(),
                todayFocusMinutes = todayFocusMinutes,
                todayUsageMinutes = todayUsageMinutes,
                weekFocusMinutes = weekFocusMinutes,
                streakDays = streakDays,
                isFocusingNow = isFocusingNow,
                focusStartEpochMs = focusStartEpochMs,
                dailyUsageMinutes = dailyUsageMinutes,
                dailyFocusMinutes = dailyFocusMinutes,
                activityStatus = activityStatus,
                updatedAt = FieldValue.serverTimestamp(),
                deleteMarker = FieldValue.delete(),
            )
            val batch = db.batch()
            batch.set(db.collection(COLLECTION_USERS).document(cleanUid), userData, SetOptions.merge())
            batch.set(
                db.collection(COLLECTION_PUBLIC_PROFILES).document(cleanUid),
                buildPublicProfileMap(cleanUid, safeNickname, friendCode, photoBase64 = null),
                SetOptions.merge(),
            )
            batch.set(
                db.collection(COLLECTION_FRIEND_CODES).document(friendCode),
                mapOf("uid" to cleanUid, "nickname" to safeNickname, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge(),
            )
            batch.commit().await()
            Unit
        }
    }

    /**
     * The profile's own code, never a fresh one: a new random code would orphan the old code doc and the rules
     * require the old doc to be deleted when the profile's code changes. Only a profile that has no usable
     * code yet is bootstrapped through [ensureUserProfile].
     */
    private suspend fun resolveFriendCodeForSync(db: FirebaseFirestore, uid: String, nickname: String): String {
        getCachedFriendCode(uid).takeIf { it.isNotBlank() }?.let { return it }
        val stored = db.collection(COLLECTION_USERS).document(uid).get().await()
            .getString("friendCode")?.trim().orEmpty()
        if (FriendCodeGenerator.isValid(stored)) {
            saveCachedFriendCode(uid, stored)
            return stored
        }
        return ensureUserProfile(uid, nickname).getOrThrow()
    }

    /**
     * Runs a profile write; when the rules reject it, a stale legacy username or friend code on the profile is
     * the usual cause, so the profile is repaired once through [ensureUserProfile] and the write is retried.
     */
    private suspend fun <T> withProfileRepair(uid: String, nickname: String, block: suspend () -> T): Result<T> {
        val first = runCatching { block() }
        val failure = first.exceptionOrNull() ?: return first
        if (!isPermissionDenied(failure)) return first
        if (ensureUserProfile(uid, nickname).isFailure) return first
        return runCatching { block() }
    }

    suspend fun updateProfilePhoto(uid: String, photoBase64: String): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("로그인이 필요합니다."))
        }
        if (photoBase64.length > MAX_PROFILE_PHOTO_BASE64_LENGTH) {
            return@withContext Result.failure(IllegalArgumentException("프로필 사진 용량이 너무 큽니다. 다른 이미지를 선택해 주세요."))
        }
        val fallbackName = runCatching { FirebaseAuth.getInstance().currentUser?.displayName }.getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "사용자"
        withProfileRepair(cleanUid, fallbackName) {
            val userRef = db.collection(COLLECTION_USERS).document(cleanUid)
            val snap = userRef.get().await()
            if (!snap.exists()) {
                ensureUserProfile(cleanUid, fallbackName).getOrThrow()
            }
            val payload = mapOf(
                "photoBase64" to photoBase64,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val batch = db.batch()
            batch.set(userRef, withLegacyAppNameDeletes(payload, FieldValue.delete()), SetOptions.merge())
            batch.set(
                db.collection(COLLECTION_PUBLIC_PROFILES).document(cleanUid),
                mapOf(
                    "uid" to cleanUid,
                    "photoBase64" to photoBase64,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            )
            batch.commit().await()
            Unit
        }
    }

    suspend fun getMyCharacterId(uid: String): String? = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext null
        runCatching {
            db.collection(COLLECTION_USERS).document(uid.trim()).get().await()
                .getString("characterId")?.takeIf(ProfileCharacter::isValidId)
        }.getOrNull()
    }

    /**
     * Saves the chosen profile character on users/{uid} and publicProfiles/{uid} in one batch (the rules require the
     * two to match and only accept the ten allow-listed ids). Later syncs merge, so the choice is kept.
     */
    suspend fun updateCharacter(uid: String, characterId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanUid = uid.trim()
        if (cleanUid.isBlank() || !ProfileCharacter.isValidId(characterId)) {
            return@withContext Result.failure(IllegalArgumentException("캐릭터를 고를 수 없어요."))
        }
        runCatching {
            val batch = db.batch()
            batch.set(
                db.collection(COLLECTION_USERS).document(cleanUid),
                mapOf("characterId" to characterId, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge(),
            )
            batch.set(
                db.collection(COLLECTION_PUBLIC_PROFILES).document(cleanUid),
                mapOf("uid" to cleanUid, "characterId" to characterId, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge(),
            )
            batch.commit().await()
            Unit
        }
    }

    suspend fun getMyProfileFields(uid: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext ("" to "")
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext ("" to "")
        runCatching {
            val snap = db.collection(COLLECTION_USERS).document(cleanUid).get().await()
            if (!snap.exists()) return@runCatching ("" to "")
            val username = snap.getString("username")?.trim().orEmpty()
                .ifBlank { snap.getString("friendCode")?.trim().orEmpty() }
            val photoBase64 = snap.getString("photoBase64").orEmpty()
            username to photoBase64
        }.getOrDefault("" to "")
    }

    private fun currentAuthUid(): String =
        runCatching { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }.getOrDefault("")

    /**
     * 쌍방 친구 요청 발송:
     * - friendCode (예: DF-XXXXXX, 커스텀 코드), username, `deepoff://friend?code=...` / `uid=...`, 또는 직접 uid 지원
     * - 자기 자신 및 이미 친구인 사용자 중복 요청 차단
     */
    suspend fun sendFriendRequest(
        identifier: String,
        myUid: String = currentAuthUid(),
    ): Result<String> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanMyUid = myUid.trim()
        if (cleanMyUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("로그인이 필요합니다."))
        }
        val rawInput = identifier.trim()
        if (rawInput.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("친구 아이디 또는 QR 코드를 입력해 주세요."))
        }

        runCatching {
            // 1. QR 딥링크 파싱 (`deepoff://friend?id=...`, `deepoff://friend?code=...`, `deepoff://friend?uid=...`)
            var lookupCode = rawInput
            var directUid: String? = null
            if (rawInput.startsWith("deepoff://", ignoreCase = true)) {
                val uri = runCatching { Uri.parse(rawInput) }.getOrNull()
                val qUid = uri?.getQueryParameter("uid")?.trim()
                val qId = uri?.getQueryParameter("id")?.trim()
                val qCode = uri?.getQueryParameter("code")?.trim()
                if (!qUid.isNullOrBlank()) {
                    directUid = qUid
                } else if (!qId.isNullOrBlank()) {
                    lookupCode = qId
                } else if (!qCode.isNullOrBlank()) {
                    lookupCode = qCode
                } else {
                    val lastSeg = uri?.lastPathSegment?.trim()
                    if (!lastSeg.isNullOrBlank() && !lastSeg.equals("friend", ignoreCase = true)) {
                        lookupCode = lastSeg
                    }
                }
            }

            // 2. targetUid 및 targetDisplayName 해석
            var targetUid = ""
            var targetDisplayName = ""

            if (!directUid.isNullOrBlank()) {
                val userSnap = db.collection(COLLECTION_PUBLIC_PROFILES).document(directUid).get().await()
                if (userSnap.exists()) {
                    targetUid = directUid
                    targetDisplayName = sanitizeNickname(userSnap.getString("nickname").orEmpty())
                }
            }

            if (targetUid.isBlank()) {
                val cleanLower = lookupCode.trim().lowercase(Locale.US).replace(" ", "")
                val normalizedUpper = normalizeFriendCode(lookupCode)

                // 1순위: usernames/{cleanId} (소문자 로그인 아이디)
                if (cleanLower.isNotBlank()) {
                    val usernameSnap = runCatching {
                        db.collection(COLLECTION_USERNAMES).document(cleanLower).get().await()
                    }.getOrNull()
                    if (usernameSnap?.exists() == true) {
                        targetUid = usernameSnap.getString("uid")?.trim().orEmpty()
                        if (targetUid.isNotBlank()) {
                            val userSnap = runCatching {
                                db.collection(COLLECTION_PUBLIC_PROFILES).document(targetUid).get().await()
                            }.getOrNull()
                            targetDisplayName = sanitizeNickname(
                                userSnap?.getString("nickname")?.takeIf { it.isNotBlank() } ?: lookupCode,
                            )
                        }
                    }
                }

                // 2순위(레거시 호환): friendCodes/{UPPER} -> friendCodes/{lower}
                if (targetUid.isBlank()) {
                    var codeSnap = runCatching {
                        db.collection(COLLECTION_FRIEND_CODES).document(normalizedUpper).get().await()
                    }.getOrNull()
                    if (codeSnap?.exists() != true) {
                        codeSnap = runCatching {
                            db.collection(COLLECTION_FRIEND_CODES).document(cleanLower).get().await()
                        }.getOrNull()
                    }
                    if (codeSnap?.exists() == true) {
                        targetUid = codeSnap.getString("uid")?.trim().orEmpty()
                        targetDisplayName = sanitizeNickname(codeSnap.getString("nickname").orEmpty())
                    }
                }

                // 3순위: 직접 uid 폴백
                if (targetUid.isBlank() && lookupCode.length >= 20 && !lookupCode.contains(" ")) {
                    val userSnap = runCatching {
                        db.collection(COLLECTION_PUBLIC_PROFILES).document(lookupCode).get().await()
                    }.getOrNull()
                    if (userSnap != null && userSnap.exists()) {
                        targetUid = lookupCode
                        targetDisplayName = sanitizeNickname(userSnap.getString("nickname").orEmpty())
                    }
                }
            }

            if (targetUid.isBlank()) {
                throw IllegalArgumentException("존재하지 않는 친구 아이디입니다: $lookupCode")
            }
            if (targetUid == cleanMyUid) {
                throw IllegalArgumentException("본인에게는 친구 요청을 보낼 수 없습니다.")
            }

            // 3. 이미 친구인지 확인
            val existingFriend = db.collection(COLLECTION_USERS)
                .document(cleanMyUid)
                .collection(SUBCOLLECTION_FRIENDS)
                .document(targetUid)
                .get()
                .await()
            if (existingFriend.exists()) {
                throw IllegalStateException("이미 친구로 등록된 사용자입니다.")
            }

            // 4. 내 프로필 정보 조회
            val mySnap = runCatching {
                db.collection(COLLECTION_USERS).document(cleanMyUid).get().await()
            }.getOrNull()
            val authUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            val fromDisplayName = sanitizeNickname(
                mySnap?.getString("nickname")?.takeIf { it.isNotBlank() }
                    ?: authUser?.displayName.orEmpty(),
            )
            val fromFriendCode = mySnap?.getString("friendCode")?.trim()?.takeIf { it.isNotBlank() }
                ?: getCachedFriendCode(cleanMyUid)
            val fromUsername = mySnap?.getString("username")?.trim()?.takeIf { it.isNotBlank() }
                ?: fromFriendCode.lowercase(Locale.US)

            // 5. 상대방의 friendRequests/{myUid} 에 요청 기록
            val reqRef = db.collection(COLLECTION_USERS)
                .document(targetUid)
                .collection(SUBCOLLECTION_FRIEND_REQUESTS)
                .document(cleanMyUid)
            val alreadySent = runCatching { reqRef.get().await().exists() }.getOrDefault(false)
            if (alreadySent) {
                throw IllegalStateException("이미 친구 요청을 보냈습니다.")
            }
            val requestData = mapOf(
                "fromUid" to cleanMyUid,
                "fromUsername" to fromUsername,
                "fromDisplayName" to fromDisplayName,
                "fromFriendCode" to fromFriendCode,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            reqRef.set(requestData).await()

            targetDisplayName.ifBlank { lookupCode }
        }
    }

    suspend fun getIncomingFriendRequests(
        myUid: String = currentAuthUid(),
    ): Result<List<FriendRequestItem>> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanMyUid = myUid.trim()
        if (cleanMyUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("로그인이 필요합니다."))
        }
        runCatching {
            val snap = db.collection(COLLECTION_USERS)
                .document(cleanMyUid)
                .collection(SUBCOLLECTION_FRIEND_REQUESTS)
                .get()
                .await()

            snap.documents.mapNotNull { doc ->
                val fromUid = doc.getString("fromUid")?.trim()?.takeIf { it.isNotBlank() } ?: doc.id
                if (fromUid.isBlank() || fromUid == cleanMyUid) return@mapNotNull null
                val fromDisplayName = sanitizeNickname(doc.getString("fromDisplayName").orEmpty())
                val fromFriendCode = doc.getString("fromFriendCode")?.trim().orEmpty()
                val fromUsername = doc.getString("fromUsername")?.trim().orEmpty()
                    .ifBlank { fromFriendCode.lowercase(Locale.US) }
                val createdAtMs = doc.getLong("createdAtMs")
                    ?: doc.getTimestamp("createdAt")?.toDate()?.time
                    ?: 0L
                FriendRequestItem(
                    fromUid = fromUid,
                    fromUsername = fromUsername,
                    fromDisplayName = fromDisplayName,
                    fromFriendCode = fromFriendCode,
                    createdAtMs = createdAtMs,
                )
            }.sortedByDescending { it.createdAtMs }
        }
    }

    /**
     * 친구 요청 수락 (WriteBatch):
     * - users/{myUid}/friends/{fromUid} 생성
     * - users/{fromUid}/friends/{myUid} 생성
     * - users/{myUid}/friendRequests/{fromUid} 삭제
     */
    suspend fun acceptFriendRequest(
        fromUid: String,
        myUid: String = currentAuthUid(),
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanMyUid = myUid.trim()
        val cleanFromUid = fromUid.trim()
        if (cleanMyUid.isBlank() || cleanFromUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("잘못된 사용자 정보입니다."))
        }
        runCatching {
            val reqRef = db.collection(COLLECTION_USERS)
                .document(cleanMyUid)
                .collection(SUBCOLLECTION_FRIEND_REQUESTS)
                .document(cleanFromUid)
            val reqSnap = reqRef.get().await()
            val fromNickname = sanitizeNickname(reqSnap.getString("fromDisplayName").orEmpty())

            val mySnap = runCatching {
                db.collection(COLLECTION_USERS).document(cleanMyUid).get().await()
            }.getOrNull()
            val authUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            val myNickname = sanitizeNickname(
                mySnap?.getString("nickname")?.takeIf { it.isNotBlank() }
                    ?: authUser?.displayName.orEmpty(),
            )

            val myFriendRef = db.collection(COLLECTION_USERS)
                .document(cleanMyUid)
                .collection(SUBCOLLECTION_FRIENDS)
                .document(cleanFromUid)
            val theirFriendRef = db.collection(COLLECTION_USERS)
                .document(cleanFromUid)
                .collection(SUBCOLLECTION_FRIENDS)
                .document(cleanMyUid)
            val reverseReqRef = db.collection(COLLECTION_USERS)
                .document(cleanFromUid)
                .collection(SUBCOLLECTION_FRIEND_REQUESTS)
                .document(cleanMyUid)

            val batch = db.batch()
            batch.set(
                myFriendRef,
                mapOf(
                    "friendUid" to cleanFromUid,
                    "nickname" to fromNickname,
                    "addedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(
                theirFriendRef,
                mapOf(
                    "friendUid" to cleanMyUid,
                    "nickname" to myNickname,
                    "addedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.delete(reqRef)
            batch.delete(reverseReqRef)
            batch.commit().await()
            Unit
        }
    }

    /**
     * 친구 요청 거절: users/{myUid}/friendRequests/{fromUid} 만 삭제 (양쪽 모두 친구로 표시되지 않음).
     */
    suspend fun rejectFriendRequest(
        fromUid: String,
        myUid: String = currentAuthUid(),
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanMyUid = myUid.trim()
        val cleanFromUid = fromUid.trim()
        if (cleanMyUid.isBlank() || cleanFromUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("잘못된 사용자 정보입니다."))
        }
        runCatching {
            db.collection(COLLECTION_USERS)
                .document(cleanMyUid)
                .collection(SUBCOLLECTION_FRIEND_REQUESTS)
                .document(cleanFromUid)
                .delete()
                .await()
            Unit
        }
    }

    /**
     * 쌍방 친구 삭제 (WriteBatch):
     * - users/{myUid}/friends/{friendUid} 삭제
     * - users/{friendUid}/friends/{myUid} 삭제
     */
    suspend fun removeFriendMutual(
        friendUid: String,
        myUid: String = currentAuthUid(),
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore
            ?: return@withContext Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanMyUid = myUid.trim()
        val cleanFriendUid = friendUid.trim()
        if (cleanMyUid.isBlank() || cleanFriendUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("잘못된 사용자 정보입니다."))
        }
        runCatching {
            val myFriendRef = db.collection(COLLECTION_USERS)
                .document(cleanMyUid)
                .collection(SUBCOLLECTION_FRIENDS)
                .document(cleanFriendUid)
            val theirFriendRef = db.collection(COLLECTION_USERS)
                .document(cleanFriendUid)
                .collection(SUBCOLLECTION_FRIENDS)
                .document(cleanMyUid)
            val batch = db.batch()
            batch.delete(myFriendRef)
            batch.delete(theirFriendRef)
            batch.commit().await()
            Unit
        }
    }

    suspend fun addFriendByCode(myUid: String, rawCode: String): Result<String> =
        sendFriendRequest(identifier = rawCode, myUid = myUid)

    suspend fun removeFriend(myUid: String, friendUid: String): Result<Unit> =
        removeFriendMutual(friendUid = friendUid, myUid = myUid)

    suspend fun fetchLeaderboard(myUid: String): Result<List<FriendLeaderboardEntry>> {
        val db = firestore
            ?: return Result.failure(IllegalStateException("Firestore가 초기화되지 않았습니다."))
        val cleanMyUid = myUid.trim()
        if (cleanMyUid.isBlank()) {
            return Result.failure(IllegalArgumentException("로그인이 필요합니다."))
        }

        return runCatching {
            val todayKey = currentTodayDateKey()
            val weekKey = currentWeekKey()
            val nowMs = System.currentTimeMillis()

            val friendsSnapshot = db.collection(COLLECTION_USERS)
                .document(cleanMyUid)
                .collection(SUBCOLLECTION_FRIENDS)
                .get()
                .await()

            val friendFallbackNames = LinkedHashMap<String, String>()
            for (doc in friendsSnapshot.documents) {
                val fUid = doc.getString("friendUid")?.trim()?.takeIf { it.isNotBlank() } ?: doc.id
                if (fUid != cleanMyUid) {
                    friendFallbackNames[fUid] = sanitizeNickname(doc.getString("nickname").orEmpty())
                }
            }

            val entries = coroutineScope {
                val myDeferred = async {
                    runCatching {
                        db.collection(COLLECTION_USERS).document(cleanMyUid).get().await()
                    }.getOrNull()?.let { snap ->
                        if (snap.exists()) {
                            parseEntry(
                                snap = snap,
                                fallbackUid = cleanMyUid,
                                fallbackNickname = "나",
                                todayKey = todayKey,
                                weekKey = weekKey,
                                nowMs = nowMs,
                                isMe = true,
                            )
                        } else {
                            null
                        }
                    }
                }

                val friendDeferreds = friendFallbackNames.map { (fUid, fallbackName) ->
                    async {
                        val snap = runCatching {
                            db.collection(COLLECTION_USERS).document(fUid).get().await()
                        }.getOrNull()
                        if (snap != null && snap.exists()) {
                            parseEntry(
                                snap = snap,
                                fallbackUid = fUid,
                                fallbackNickname = fallbackName,
                                todayKey = todayKey,
                                weekKey = weekKey,
                                nowMs = nowMs,
                                isMe = false,
                            )
                        } else {
                            FriendLeaderboardEntry(
                                uid = fUid,
                                nickname = fallbackName,
                                friendCode = "",
                                todayFocusMinutes = 0,
                                weekFocusMinutes = 0,
                                streakDays = 0,
                                isFocusingNow = false,
                                focusStartEpochMs = 0L,
                                isMe = false,
                            )
                        }
                    }
                }

                buildList {
                    myDeferred.await()?.let { add(it) }
                    addAll(friendDeferreds.awaitAll())
                }
            }

            entries.sortedWith(
                compareByDescending<FriendLeaderboardEntry> { it.todayFocusMinutes }
                    .thenByDescending { it.weekFocusMinutes }
                    .thenByDescending { it.streakDays }
                    .thenByDescending { it.isFocusingNow }
                    .thenBy { it.nickname },
            )
        }
    }

    private fun parseEntry(
        snap: DocumentSnapshot,
        fallbackUid: String,
        fallbackNickname: String,
        todayKey: String,
        weekKey: String,
        nowMs: Long,
        isMe: Boolean,
    ): FriendLeaderboardEntry {
        val uid = snap.getString("uid")?.trim()?.takeIf { it.isNotBlank() } ?: fallbackUid
        val nickname = sanitizeNickname(
            snap.getString("nickname")?.takeIf { it.isNotBlank() } ?: fallbackNickname
        )
        val friendCode = snap.getString("friendCode")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            .orEmpty()

        val storedTodayDate = snap.getString("todayDate").orEmpty()
        val storedWeekKey = snap.getString("weekKey").orEmpty()

        val todayMinutes = if (storedTodayDate == todayKey) {
            (snap.getLong("todayFocusMinutes")?.toInt() ?: 0).coerceIn(0, MAX_TODAY_MINUTES)
        } else {
            0
        }
        val todayUsageMinutes = if (storedTodayDate == todayKey) {
            (snap.getLong("todayUsageMinutes")?.toInt() ?: 0).coerceIn(0, MAX_TODAY_MINUTES)
        } else {
            0
        }
        val weekMinutes = if (storedWeekKey == weekKey) {
            (snap.getLong("weekFocusMinutes")?.toInt() ?: 0).coerceIn(0, MAX_WEEK_MINUTES)
        } else {
            0
        }
        val streakDays = (snap.getLong("streakDays")?.toInt() ?: 0).coerceIn(0, MAX_STREAK_DAYS)
        val rawFocusing = snap.getBoolean("isFocusingNow") ?: false
        val startEpoch = (snap.getLong("focusStartEpochMs") ?: 0L).coerceIn(0L, MAX_EPOCH_MS)
        // 24시간 이상 지난 집중 플래그는 오래된 상태로 간주하여 꺼진 것으로 처리
        val isFocusingNow = rawFocusing &&
            (startEpoch == 0L || (nowMs - startEpoch) in 0L..STALE_FOCUS_WINDOW_MS)
        val activityStatus = if (isFocusingNow) {
            ActivityStatus.FOCUSING
        } else {
            ActivityStatus.normalize(snap.getString("activityStatus"))
        }
        val dailyUsageMinutes = parseDailyMinutesList(snap, "dailyUsageMinutes")
        val dailyFocusMinutes = parseDailyMinutesList(snap, "dailyFocusMinutes")

        val username = snap.getString("username").orEmpty()
            .ifBlank { snap.getString("friendCode").orEmpty() }
        val photoBase64 = snap.getString("photoBase64").orEmpty()

        return FriendLeaderboardEntry(
            uid = uid,
            nickname = nickname,
            friendCode = friendCode,
            todayFocusMinutes = todayMinutes,
            weekFocusMinutes = weekMinutes,
            streakDays = streakDays,
            isFocusingNow = isFocusingNow,
            focusStartEpochMs = if (isFocusingNow) startEpoch else 0L,
            isMe = isMe,
            todayUsageMinutes = todayUsageMinutes,
            dailyUsageMinutes = dailyUsageMinutes,
            dailyFocusMinutes = dailyFocusMinutes,
            activityStatus = activityStatus,
            isFocusing = isFocusingNow,
            username = username,
            photoBase64 = photoBase64,
            characterId = snap.getString("characterId")?.takeIf(ProfileCharacter::isValidId),
        )
    }

    private fun buildUserProfileMap(
        uid: String,
        nickname: String,
        friendCode: String,
        todayDate: String,
        todayFocusMinutes: Int,
        todayUsageMinutes: Int = 0,
        weekKey: String,
        weekFocusMinutes: Int,
        streakDays: Int,
        isFocusingNow: Boolean,
        focusStartEpochMs: Long,
        dailyUsageMinutes: List<Int> = emptyList(),
        dailyFocusMinutes: List<Int> = emptyList(),
        activityStatus: String = ActivityStatus.IDLE,
        username: String? = null,
        photoBase64: String? = null,
    ): Map<String, Any> = buildProfilePayload(
        uid = uid,
        nickname = nickname,
        friendCode = friendCode,
        todayDate = todayDate,
        todayFocusMinutes = todayFocusMinutes,
        todayUsageMinutes = todayUsageMinutes,
        weekKey = weekKey,
        weekFocusMinutes = weekFocusMinutes,
        streakDays = streakDays,
        isFocusingNow = isFocusingNow,
        focusStartEpochMs = focusStartEpochMs,
        dailyUsageMinutes = sanitizeDailyMinutesList(dailyUsageMinutes),
        dailyFocusMinutes = sanitizeDailyMinutesList(dailyFocusMinutes),
        activityStatus = ActivityStatus.normalize(activityStatus),
        platform = PLATFORM_ANDROID,
        updatedAt = FieldValue.serverTimestamp(),
        username = username,
        photoBase64 = photoBase64,
    )

    private fun buildPublicProfileMap(
        uid: String,
        nickname: String,
        friendCode: String,
        photoBase64: String?,
    ): Map<String, Any> = buildMap {
        put("uid", uid)
        put("nickname", nickname)
        put("friendCode", friendCode)
        put("updatedAt", FieldValue.serverTimestamp())
        if (photoBase64 != null) put("photoBase64", photoBase64)
    }

    private fun sanitizeDailyMinutesList(raw: List<Int>): List<Int> =
        raw.takeLast(7).map { it.coerceIn(0, MAX_TODAY_MINUTES) }

    private fun parseDailyMinutesList(snap: DocumentSnapshot, field: String): List<Int> {
        val raw = snap.get(field) as? List<*> ?: return emptyList()
        return raw.mapNotNull { (it as? Number)?.toInt()?.coerceIn(0, MAX_TODAY_MINUTES) }
            .takeLast(7)
    }

    private fun sanitizeNickname(raw: String): String =
        raw.trim().take(24).ifBlank { "딥오프 사용자" }

    private fun currentTodayDateKey(): String = LocalDate.now().toString()

    private fun currentWeekKey(): String {
        val today = LocalDate.now()
        val weekFields = WeekFields.ISO
        val weekYear = today.get(weekFields.weekBasedYear())
        val weekNumber = today.get(weekFields.weekOfWeekBasedYear())
        return String.format(Locale.US, "%04d-W%02d", weekYear, weekNumber)
    }

    companion object {
        private const val COLLECTION_USERS = "users"
        private const val SUBCOLLECTION_FRIENDS = "friends"
        private const val SUBCOLLECTION_FRIEND_REQUESTS = "friendRequests"
        private const val COLLECTION_FRIEND_CODES = "friendCodes"
        private const val COLLECTION_USERNAMES = "usernames"
        private const val COLLECTION_PUBLIC_PROFILES = "publicProfiles"
        private const val PLATFORM_ANDROID = "android"
        private const val MAX_TODAY_MINUTES = 1440
        private const val MAX_WEEK_MINUTES = 10080
        private const val MAX_STREAK_DAYS = 3650
        private const val MAX_EPOCH_MS = 4_102_444_800_000L
        private const val STALE_FOCUS_WINDOW_MS = 24L * 60L * 60L * 1000L
        private const val MAX_PROFILE_PHOTO_BASE64_LENGTH = 39_000
    }
}

internal fun buildProfilePayload(
    uid: String,
    nickname: String,
    friendCode: String,
    todayDate: String,
    todayFocusMinutes: Int,
    todayUsageMinutes: Int,
    weekKey: String,
    weekFocusMinutes: Int,
    streakDays: Int,
    isFocusingNow: Boolean,
    focusStartEpochMs: Long,
    dailyUsageMinutes: List<Int>,
    dailyFocusMinutes: List<Int>,
    activityStatus: String,
    platform: String,
    updatedAt: Any,
    username: String? = null,
    photoBase64: String? = null,
): Map<String, Any> = buildMap {
    put("uid", uid)
    put("nickname", nickname)
    put("friendCode", friendCode)
    put("todayDate", todayDate)
    put("todayFocusMinutes", todayFocusMinutes)
    put("todayUsageMinutes", todayUsageMinutes)
    put("weekKey", weekKey)
    put("weekFocusMinutes", weekFocusMinutes)
    put("streakDays", streakDays)
    put("isFocusingNow", isFocusingNow)
    put("focusStartEpochMs", focusStartEpochMs)
    put("dailyUsageMinutes", dailyUsageMinutes)
    put("dailyFocusMinutes", dailyFocusMinutes)
    put("activityStatus", activityStatus)
    put("platform", platform)
    put("updatedAt", updatedAt)
    if (!username.isNullOrBlank()) put("username", username.trim())
    if (photoBase64 != null) put("photoBase64", photoBase64)
}

/** Fields older app versions uploaded; every profile write now deletes them. */
internal val LEGACY_APP_NAME_FIELDS = listOf("currentAppName", "topApps")

/** [deleteMarker] is `FieldValue.delete()` in production; tests pass a plain marker object. */
internal fun withLegacyAppNameDeletes(payload: Map<String, Any>, deleteMarker: Any): Map<String, Any> =
    payload + LEGACY_APP_NAME_FIELDS.associateWith { deleteMarker }

/** Everything `syncFocusStats` writes to `users/{uid}`: clamped numbers, category only, no app names. */
internal fun buildFocusSyncPayload(
    uid: String,
    nickname: String,
    friendCode: String,
    todayDate: String,
    weekKey: String,
    todayFocusMinutes: Int,
    todayUsageMinutes: Int,
    weekFocusMinutes: Int,
    streakDays: Int,
    isFocusingNow: Boolean,
    focusStartEpochMs: Long,
    dailyUsageMinutes: List<Int>,
    dailyFocusMinutes: List<Int>,
    activityStatus: String,
    updatedAt: Any,
    deleteMarker: Any,
    focusEndsAtEpochMs: Long = 0L,
): Map<String, Any> {
    val maxDay = 1440
    val maxWeek = 10080
    val maxStreak = 3650
    val maxEpoch = 4_102_444_800_000L
    val payload = buildProfilePayload(
        uid = uid,
        nickname = nickname,
        friendCode = friendCode,
        todayDate = todayDate,
        todayFocusMinutes = todayFocusMinutes.coerceIn(0, maxDay),
        todayUsageMinutes = todayUsageMinutes.coerceIn(0, maxDay),
        weekKey = weekKey,
        weekFocusMinutes = weekFocusMinutes.coerceIn(0, maxWeek),
        streakDays = streakDays.coerceIn(0, maxStreak),
        isFocusingNow = isFocusingNow,
        focusStartEpochMs = if (isFocusingNow) focusStartEpochMs.coerceIn(0L, maxEpoch) else 0L,
        dailyUsageMinutes = dailyUsageMinutes.takeLast(7).map { it.coerceIn(0, maxDay) },
        dailyFocusMinutes = dailyFocusMinutes.takeLast(7).map { it.coerceIn(0, maxDay) },
        activityStatus = if (isFocusingNow) ActivityStatus.FOCUSING else ActivityStatus.normalize(activityStatus),
        platform = "android",
        updatedAt = updatedAt,
    )
    return withLegacyAppNameDeletes(payload, deleteMarker)
}
