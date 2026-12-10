package pony.tothemoon.feature.timer.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import pony.tothemoon.core.safety.LockStabilitySafety

/**
 * 폰 잠금 / 바보폰 모드에서 허용 앱 및 1-Hop 순수 시스템 헬퍼(카메라·권한·시스템 문서/미디어 피커)
 * 세션을 추적하는 스레드 안전 단일 상태 머신.
 *
 * 상태 전이:
 * - LOCKED -> IN_ALLOWED_APP(parentPkg): 허용 앱 진입 시
 * - IN_ALLOWED_APP(parentPkg) -> IN_ALLOWED_CHILD(parentPkg, childPkg): 1-Hop 순수 시스템 헬퍼 진입 시
 * - IN_ALLOWED_CHILD(parentPkg, childPkg) -> IN_ALLOWED_APP(parentPkg): 부모 허용 앱 복귀 시
 * - IN_ALLOWED_CHILD(parentPkg, childPkg) -> LOCKED (즉시 차단): 다른 앱(2-Hop 이탈) 시도 시
 * - 비허용 앱은 전환 유예 중이라도 0초 지연으로 즉시 차단
 */
object AllowedAppSessionTracker {

    /**
     * 허용 앱 실행 직후 런처/시스템UI 전환 프레임만 통과시키는 전환 유예 (비허용 앱에는 절대 적용되지 않음 -> 0초 즉시 차단).
     */
    const val LAUNCH_GRACE_MS = 1_800L

    sealed class State {
        data object LOCKED : State()
        data class IN_ALLOWED_APP(
            val parentPkg: String,
            val enteredAtMs: Long,
        ) : State()

        data class IN_ALLOWED_CHILD(
            val parentPkg: String,
            val childPkg: String,
            val enteredAtMs: Long,
        ) : State()
    }

    private val lock = Any()

    @Volatile
    var state: State = State.LOCKED
        private set

    @Volatile
    private var launchGraceUntilMs: Long = 0L

    @Volatile
    private var launchingTargetPkg: String? = null

    @Volatile
    private var cachedDynamicHelpers: Set<String>? = null

    /**
     * LockScreenService가 등록하는 동일 프로세스 동기 오버레이 복원 콜백.
     * LockAccessibilityService가 GLOBAL_ACTION_HOME 호출 직전에 오버레이를 즉시 복원해
     * 홈 화면 깜빡임을 제거한다.
     */
    @Volatile
    var onRequestImmediateOverlayRestore: (() -> Unit)? = null

    // 순수 안드로이드 시스템 피커/권한/생체인증 창만 허용 (갤러리·포토·내 파일·브라우저 전체 앱 허용 제거)
    private val STATIC_SYSTEM_HELPER_PACKAGES = setOf(
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.google.android.documentsui",
        "com.android.documentsui",
        "com.android.providers.media",
        "com.android.providers.media.module",
        "com.samsung.android.biometrics.app.setting",
    )

    private val TRANSITION_FRAME_PACKAGES = setOf(
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.miui.home",
        "com.android.systemui",
        "pony.tothemoon.focusguard",
    )

    private val EXCLUDED_HELPER_PACKAGES = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.miui.home",
        "com.android.systemui",
        "pony.tothemoon.focusguard",
    )

    fun enterAllowedApp(pkg: String, graceMs: Long = LAUNCH_GRACE_MS) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            state = State.IN_ALLOWED_APP(parentPkg = pkg, enteredAtMs = now)
            launchingTargetPkg = pkg
            launchGraceUntilMs = now + graceMs
        }
    }

    /**
     * 전화·긴급전화: only the launch grace, so the launcher frame between the lock and the dialer does not
     * bring the lock back. No allowed-app session, so the dialer cannot hand over to a further app.
     */
    fun startLaunchGrace(pkg: String, graceMs: Long = LAUNCH_GRACE_MS, nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            launchingTargetPkg = pkg
            launchGraceUntilMs = nowMs + graceMs
        }
    }

    fun isWithinLaunchGrace(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < launchGraceUntilMs

    /**
     * 허용 앱 콜드 스타트 중 런처/시스템UI 전환 프레임 또는 실행 대상 허용 앱 본인만 통과.
     * - 비허용 앱이 뜨면 유예 중이라도 즉시 false를 반환해 0초 만에 차단한다.
     * - 대상 허용 앱이 화면에 올라온 직후에도 런처 종료 애니메이션 잔여 이벤트가 100~500ms 늦게
     *   도착할 수 있으므로 launchGraceUntilMs를 조기 0으로 지우지 않는다.
     */
    fun isTransitionFrameAllowed(
        pkg: String,
        dynamicHomePackage: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (nowMs >= launchGraceUntilMs) return false
        return LockStabilitySafety.isTransitionFramePackage(
            packageName = pkg,
            dynamicHomePackage = dynamicHomePackage,
            launchingTargetPkg = launchingTargetPkg,
            staticTransitionPackages = TRANSITION_FRAME_PACKAGES,
        )
    }

    fun isCurrentlyAllowedPackage(pkg: String): Boolean {
        return when (val s = state) {
            is State.LOCKED -> false
            is State.IN_ALLOWED_APP -> pkg == s.parentPkg
            is State.IN_ALLOWED_CHILD -> pkg == s.parentPkg || pkg == s.childPkg
        }
    }

    fun isSystemHelperPackage(
        context: Context,
        pkg: String,
        dynamicHomePackage: String? = null,
    ): Boolean {
        if (pkg.isBlank() || pkg in EXCLUDED_HELPER_PACKAGES || pkg == dynamicHomePackage) return false
        if (pkg in STATIC_SYSTEM_HELPER_PACKAGES) return true
        val dynamic = getOrQueryDynamicHelpers(context)
        return pkg in dynamic
    }

    /**
     * 현재 상태와 1-Hop 규칙에 따라 [pkg]의 접근 허용 여부를 평가하고 상태를 전이한다.
     *
     * @return true면 허용, false면 즉시 차단(상태는 LOCKED로 초기화)
     */
    fun evaluatePackageAccess(
        context: Context,
        pkg: String,
        allowedApps: Set<String>,
        extraAllowed: Set<String> = emptySet(),
    ): Boolean {
        val now = System.currentTimeMillis()
        val isDirectAllowed = pkg in allowedApps || pkg in extraAllowed
        synchronized(lock) {
            if (isDirectAllowed) {
                val cur = state
                if (cur !is State.IN_ALLOWED_APP || cur.parentPkg != pkg) {
                    state = State.IN_ALLOWED_APP(parentPkg = pkg, enteredAtMs = now)
                }
                return true
            }

            return when (val cur = state) {
                is State.LOCKED -> {
                    false
                }
                is State.IN_ALLOWED_APP -> {
                    if (pkg == cur.parentPkg) {
                        true
                    } else if (isSystemHelperPackage(context, pkg)) {
                        state = State.IN_ALLOWED_CHILD(
                            parentPkg = cur.parentPkg,
                            childPkg = pkg,
                            enteredAtMs = now,
                        )
                        true
                    } else {
                        state = State.LOCKED
                        launchGraceUntilMs = 0L
                        launchingTargetPkg = null
                        false
                    }
                }
                is State.IN_ALLOWED_CHILD -> {
                    when (pkg) {
                        cur.childPkg -> true
                        cur.parentPkg -> {
                            state = State.IN_ALLOWED_APP(
                                parentPkg = cur.parentPkg,
                                enteredAtMs = now,
                            )
                            true
                        }
                        else -> {
                            // 2-Hop 이탈 즉시 차단
                            state = State.LOCKED
                            launchGraceUntilMs = 0L
                            launchingTargetPkg = null
                            false
                        }
                    }
                }
            }
        }
    }

    fun reset() {
        synchronized(lock) {
            state = State.LOCKED
            launchGraceUntilMs = 0L
            launchingTargetPkg = null
        }
    }

    fun clearHelperCache() {
        cachedDynamicHelpers = null
    }

    @Suppress("DEPRECATION")
    private fun getOrQueryDynamicHelpers(context: Context): Set<String> {
        cachedDynamicHelpers?.let { return it }
        synchronized(lock) {
            cachedDynamicHelpers?.let { return it }
            val pm = context.packageManager
            val collected = mutableSetOf<String>()

            // 오직 순수 카메라 촬영 인텐트만 동적 헬퍼로 허용
            // (ACTION_VIEW https, CustomTabs, ACTION_PICK */*, GET_CONTENT */* 제거 -> 브라우저·SNS·일반 앱 우회 원천 차단)
            val intents = listOf(
                Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                Intent(MediaStore.ACTION_VIDEO_CAPTURE),
            )

            for (intent in intents) {
                val resolved = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.queryIntentActivities(
                            intent,
                            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                        )
                    } else {
                        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    }
                }.getOrDefault(emptyList())
                for (ri in resolved) {
                    val p = ri.activityInfo?.packageName
                    if (!p.isNullOrBlank() && p !in EXCLUDED_HELPER_PACKAGES) {
                        collected.add(p)
                    }
                }
            }

            val result = collected.toSet()
            cachedDynamicHelpers = result
            return result
        }
    }
}
