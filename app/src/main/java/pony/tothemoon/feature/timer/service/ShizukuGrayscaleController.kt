package pony.tothemoon.feature.timer.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.core.safety.LockSystemPackageResolver
import pony.tothemoon.core.safety.DaltonizerState
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

enum class ShizukuConnectionStatus {
    PERMANENT_READY,
    SHIZUKU_READY,
    NEED_PERMISSION,
    NEED_START,
    NOT_INSTALLED
}

object ShizukuGrayscaleController {

    private const val TAG = "ShizukuGrayscaleCtrl"

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val SHIZUKU_PERMISSION_REQUEST_CODE = 4201

    private const val PLAY_STORE_SHIZUKU_URL =
        "https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE"

    private const val SETTING_DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
    private const val SETTING_DALTONIZER_MODE = "accessibility_display_daltonizer"
    private const val DALTONIZER_MONOCHROMACY = 0

    private const val SHELL_COMMAND_TIMEOUT_SECONDS = 5L
    private const val INSTALL_COMMAND_TIMEOUT_SECONDS = 30L
    private const val FOCUSGUARD_PACKAGE = "pony.tothemoon.focusguard"

    private val stateLock = Any()
    private val accessibilityHealLock = Any()
    private val binderListenersRegistered = AtomicBoolean(false)

    private val _binderAliveFlow = MutableStateFlow(false)
    val binderAliveFlow: StateFlow<Boolean> = _binderAliveFlow.asStateFlow()

    @Volatile
    var isBinderAlive: Boolean = false
        private set

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        isBinderAlive = true
        _binderAliveFlow.value = true
        if (hasShizukuPermission()) {
            applyBackgroundSurvivalWhitelistAsync()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        isBinderAlive = false
        _binderAliveFlow.value = false
    }

    init {
        ensureBinderListenersRegistered()
    }

    fun ensureBinderListenersRegistered() {
        if (!binderListenersRegistered.compareAndSet(false, true)) return
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
        }.onFailure { e ->
            binderListenersRegistered.set(false)
            Log.w(TAG, "Failed to register Shizuku binder listeners", e)
        }
    }

    private fun applyBackgroundSurvivalWhitelistAsync() {
        Thread({
            if (!hasShizukuPermission()) return@Thread
            runShellCommandViaShizuku(arrayOf("dumpsys", "deviceidle", "whitelist", "+$SHIZUKU_PACKAGE"))
            runShellCommandViaShizuku(arrayOf("cmd", "appops", "set", SHIZUKU_PACKAGE, "RUN_ANY_IN_BACKGROUND", "allow"))
            runShellCommandViaShizuku(arrayOf("dumpsys", "deviceidle", "whitelist", "+$FOCUSGUARD_PACKAGE"))
            runShellCommandViaShizuku(arrayOf("cmd", "appops", "set", FOCUSGUARD_PACKAGE, "RUN_ANY_IN_BACKGROUND", "allow"))
        }, "shizuku-whitelist-worker").apply {
            isDaemon = true
            start()
        }
    }

    private val FORCE_STOP_SAFETY_WHITELIST = setOf(
        "com.android.systemui",
        "android",
        "com.android.phone",
        "com.samsung.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.incallui",
        "com.android.incallui",
        "com.android.dialer",
        "com.android.server.telecom",
        "com.samsung.android.globalactions",
        "com.samsung.android.sidekey",
        "com.samsung.android.app.aodservice",
        "com.samsung.android.dynamiclock",
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
        "com.google.android.gms",
        "com.samsung.android.messaging",
        "com.google.android.apps.messaging",
        "pony.tothemoon.focusguard",
        SHIZUKU_PACKAGE,
    )

    private val FORCE_STOP_SAFE_KEYWORDS = listOf(
        "inputmethod",
        "keyboard",
        "honeyboard",
        "gboard",
    )

    // -1 = normal color, 0 = 약하게 저채도 (0.6f), 1 = 강하게 저채도 (0.3f), 2 = 완전 흑백
    @Volatile
    private var activeAppliedLevel: Int = -1

    @Volatile
    private var surfaceFlingerModified: Boolean = false

    private var originalDaltonizerState: DaltonizerState? = null
    private var appliedDaltonizerState: DaltonizerState? = null

    @Volatile
    var fullScreenGrayscaleMode: Boolean = false
        private set

    @Suppress("DEPRECATION")
    fun isShizukuInstalled(context: Context): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)

    fun isShizukuRunning(): Boolean {
        ensureBinderListenersRegistered()
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (alive != isBinderAlive) {
            isBinderAlive = alive
            _binderAliveFlow.value = alive
        }
        return alive
    }

    fun hasShizukuPermission(): Boolean =
        isShizukuRunning() &&
            runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)

    fun hasWriteSecureSettings(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

    fun getConnectionStatus(context: Context): ShizukuConnectionStatus =
        when {
            !isShizukuInstalled(context) -> ShizukuConnectionStatus.NOT_INSTALLED
            !isShizukuRunning() -> ShizukuConnectionStatus.NEED_START
            !hasShizukuPermission() -> ShizukuConnectionStatus.NEED_PERMISSION
            else -> ShizukuConnectionStatus.SHIZUKU_READY
        }

    fun grantWriteSecureSettingsViaShizuku(context: Context): Boolean {
        if (hasWriteSecureSettings(context)) return true
        if (!hasShizukuPermission()) return false

        runShellCommandViaShizuku(
            arrayOf("pm", "grant", context.packageName, Manifest.permission.WRITE_SECURE_SETTINGS)
        )
        return hasWriteSecureSettings(context)
    }

    /**
     * Shizuku 권한으로 복잡한 초기 권한(다른 앱 위에 표시 · 사용 정보 접근 · 접근성 · 보안 설정 · 설치 권한)을 한 번에 자동 부여한다.
     */
    fun grantAllCorePermissionsViaShizuku(context: Context): Boolean {
        if (!hasShizukuPermission()) return false
        val pkg = context.packageName
        runShellCommandViaShizuku(arrayOf("pm", "grant", pkg, Manifest.permission.WRITE_SECURE_SETTINGS))
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            runShellCommandViaShizuku(arrayOf("pm", "grant", pkg, Manifest.permission.POST_NOTIFICATIONS))
        }
        runShellCommandViaShizuku(arrayOf("appops", "set", pkg, "GET_USAGE_STATS", "allow"))
        runShellCommandViaShizuku(arrayOf("appops", "set", pkg, "SYSTEM_ALERT_WINDOW", "allow"))
        runShellCommandViaShizuku(arrayOf("appops", "set", pkg, "REQUEST_INSTALL_PACKAGES", "allow"))

        val serviceComponent = "$pkg/pony.tothemoon.feature.timer.service.LockAccessibilityService"
        val existing = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        val updated = if (existing.split(':').any { it.equals(serviceComponent, ignoreCase = true) }) {
            existing
        } else if (existing.isBlank()) {
            serviceComponent
        } else {
            "$existing:$serviceComponent"
        }
        runShellCommandViaShizuku(arrayOf("settings", "put", "secure", "enabled_accessibility_services", updated))
        runShellCommandViaShizuku(arrayOf("settings", "put", "secure", "accessibility_enabled", "1"))
        return true
    }

    /**
     * 자동 날짜/시간 및 자동 시간대가 활성화되어 있는지 로컬 Settings에서 즉시(0ms) 확인한다.
     */
    fun isAutoTimeEnabledLocally(context: Context): Boolean {
        val autoTime = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1)
        }.getOrDefault(1)
        val autoZone = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, 1)
        }.getOrDefault(1)
        return autoTime == 1 && autoZone == 1
    }

    /**
     * LockAccessibilityService가 활성화되어 있는지 로컬 Settings에서 즉시(0ms) 확인한다.
     */
    fun isAccessibilityEnabledLocally(context: Context): Boolean {
        val pkg = context.packageName
        val serviceClass = LockAccessibilityService::class.java.name
        val serviceComponent = "$pkg/$serviceClass"

        val existing = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull().orEmpty()
        val isEnabledFlag = runCatching {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0,
            )
        }.getOrDefault(0) == 1

        if (!isEnabledFlag) return false
        val entries = existing.split(':').filter { it.isNotBlank() }
        return entries.any { entry ->
            entry.equals(serviceComponent, ignoreCase = true) ||
                ComponentName.unflattenFromString(entry)?.let { cn ->
                    cn.packageName == pkg && cn.className == serviceClass
                } == true
        }
    }

    /**
     * 자동 날짜/시간 및 자동 시간대를 강제 활성화해 시스템 시계 조작 우회를 차단한다.
     */
    fun enforceAutoTimeViaShizuku(): Boolean {
        if (!hasShizukuPermission()) return false
        val okTime = runShellCommandViaShizuku(arrayOf("settings", "put", "global", "auto_time", "1"))
        val okZone = runShellCommandViaShizuku(arrayOf("settings", "put", "global", "auto_time_zone", "1"))
        return okTime && okZone
    }

    /**
     * 필수 시스템·통화·키보드·런처 화이트리스트를 제외한 패키지를 OS 레벨에서 강제 종료한다.
     */
    fun forceStopPackageViaShizuku(context: Context, packageName: String): Boolean {
        val pkg = packageName.trim()
        if (pkg.isBlank() || !hasShizukuPermission()) return false
        if (pkg in FORCE_STOP_SAFETY_WHITELIST) return false
        if (!LockSafetyDecisions.shouldForceStopPackage(pkg, LockSystemPackageResolver.resolve(context))) return false
        val lower = pkg.lowercase()
        if (FORCE_STOP_SAFE_KEYWORDS.any { it in lower }) return false
        return runShellCommandViaShizuku(arrayOf("am", "force-stop", pkg))
    }

    /**
     * LockAccessibilityService가 enabled_accessibility_services에 포함되어 있고
     * accessibility_enabled == 1 상태인지 확인하며, 해제된 경우 즉시 자동 복구한다.
     */
    fun ensureAccessibilityEnabledViaShizuku(context: Context): Boolean {
        if (!hasShizukuPermission()) return false
        synchronized(accessibilityHealLock) {
            val pkg = context.packageName
            val serviceClass = LockAccessibilityService::class.java.name
            val serviceComponent = "$pkg/$serviceClass"

            val existing = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                )
            }.getOrNull().orEmpty()
            val isEnabledFlag = runCatching {
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0,
                )
            }.getOrDefault(0) == 1

            val entries = existing.split(':').filter { it.isNotBlank() }
            val hasService = entries.any { entry ->
                entry.equals(serviceComponent, ignoreCase = true) ||
                    ComponentName.unflattenFromString(entry)?.let { cn ->
                        cn.packageName == pkg && cn.className == serviceClass
                    } == true
            }

            if (hasService && isEnabledFlag) {
                return true
            }

            var ok = true
            if (!hasService) {
                val updated = if (entries.isEmpty()) {
                    serviceComponent
                } else {
                    (entries + serviceComponent).joinToString(":")
                }
                ok = runShellCommandViaShizuku(
                    arrayOf("settings", "put", "secure", "enabled_accessibility_services", updated)
                ) && ok
            }
            if (!isEnabledFlag || !hasService) {
                ok = runShellCommandViaShizuku(
                    arrayOf("settings", "put", "secure", "accessibility_enabled", "1")
                ) && ok
            }
            return ok
        }
    }

    fun runShellCommandViaShizuku(cmd: Array<String>): Boolean {
        if (!hasShizukuPermission()) return false
        if (isForbiddenShizukuDisruptionCommand(cmd)) {
            Log.w(TAG, "Refused to execute Shizuku-disrupting command: ${cmd.joinToString(" ")}")
            return false
        }

        return runCatching {
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }

            val process = newProcessMethod.invoke(null, cmd, null, null) as? Process
                ?: return false
            val stdout = process.inputStream
            val stderr = process.errorStream
            val stdin = process.outputStream

            val stdoutDrainer = Thread({
                runCatching {
                    val buf = ByteArray(1024)
                    while (stdout.read(buf) != -1) { /* drain */ }
                }
            }, "shizuku-stdout-drain").apply {
                isDaemon = true
                start()
            }
            val stderrDrainer = Thread({
                runCatching {
                    val buf = ByteArray(1024)
                    while (stderr.read(buf) != -1) { /* drain */ }
                }
            }, "shizuku-stderr-drain").apply {
                isDaemon = true
                start()
            }

            try {
                val finished = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    process.waitFor(SHELL_COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                } else {
                    process.waitFor()
                    true
                }
                if (!finished) {
                    Log.w(TAG, "Shizuku command timed out after ${SHELL_COMMAND_TIMEOUT_SECONDS}s: ${cmd.joinToString(" ")}")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        runCatching { process.destroyForcibly() }
                    } else {
                        runCatching { process.destroy() }
                    }
                    false
                } else {
                    process.exitValue() == 0
                }
            } finally {
                runCatching { stdout.close() }
                runCatching { stderr.close() }
                runCatching { stdin.close() }
                runCatching { process.destroy() }
                runCatching { stdoutDrainer.join(200L) }
                runCatching { stderrDrainer.join(200L) }
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to run Shizuku command: ${cmd.joinToString(" ")}", e)
        }.getOrDefault(false)
    }

    private fun isForbiddenShizukuDisruptionCommand(cmd: Array<String>): Boolean {
        val joined = cmd.joinToString(" ").lowercase()
        if (!joined.contains(SHIZUKU_PACKAGE)) return false
        return joined.contains("force-stop") ||
            joined.contains("kill") ||
            joined.contains("disable") ||
            joined.contains("uninstall") ||
            joined.contains("suspend")
    }

    fun installApkSilentlyViaShizuku(
        @Suppress("UNUSED_PARAMETER") context: Context,
        apkFile: java.io.File
    ): Boolean {
        if (!hasShizukuPermission()) return false
        if (!apkFile.exists() || apkFile.length() <= 1_000_000L) return false

        return runCatching {
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }

            val cmd = arrayOf("pm", "install", "-r", "-d", "-S", apkFile.length().toString())
            val process = newProcessMethod.invoke(null, cmd, null, null) as? Process
                ?: return false
            val stdout = process.inputStream
            val stderr = process.errorStream

            val stdoutRef = AtomicReference("")
            val stderrRef = AtomicReference("")
            val stdoutDrainer = Thread({
                runCatching {
                    stdoutRef.set(stdout.bufferedReader().use { it.readText() })
                }
            }, "shizuku-install-stdout-drain").apply {
                isDaemon = true
                start()
            }
            val stderrDrainer = Thread({
                runCatching {
                    stderrRef.set(stderr.bufferedReader().use { it.readText() })
                }
            }, "shizuku-install-stderr-drain").apply {
                isDaemon = true
                start()
            }

            try {
                apkFile.inputStream().use { input ->
                    process.outputStream.use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }

                val finished = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    process.waitFor(INSTALL_COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                } else {
                    process.waitFor()
                    true
                }
                if (!finished) {
                    Log.w(TAG, "Shizuku silent APK install timed out after ${INSTALL_COMMAND_TIMEOUT_SECONDS}s")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        runCatching { process.destroyForcibly() }
                    } else {
                        runCatching { process.destroy() }
                    }
                    return false
                }

                runCatching { stdoutDrainer.join(1_000L) }
                runCatching { stderrDrainer.join(1_000L) }
                val output = "${stdoutRef.get()}\n${stderrRef.get()}"
                val exitCode = process.exitValue()
                val success = exitCode == 0 && output.contains("Success", ignoreCase = true)
                if (!success) {
                    Log.w(TAG, "Shizuku silent APK install failed (exit=$exitCode): $output")
                }
                success
            } finally {
                runCatching { stdout.close() }
                runCatching { stderr.close() }
                runCatching { process.outputStream.close() }
                runCatching { process.destroy() }
                runCatching { stdoutDrainer.join(200L) }
                runCatching { stderrDrainer.join(200L) }
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to silently install APK via Shizuku", e)
        }.getOrDefault(false)
    }

    fun openShizukuOrInstall(context: Context) {
        val intent = if (isShizukuInstalled(context)) {
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
                ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_SHIZUKU_URL))
                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }

        if (intent != null) {
            runCatching { context.startActivity(intent) }
                .onFailure { e -> Log.w(TAG, "Failed to open Shizuku or Play Store", e) }
        }
    }

    fun requestShizukuPermission(onResult: (Boolean) -> Unit) {
        if (!isShizukuRunning()) {
            onResult(false)
            return
        }
        if (hasShizukuPermission()) {
            onResult(true)
            return
        }

        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                    runCatching { Shizuku.removeRequestPermissionResultListener(this) }
                    val granted = grantResult == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        applyBackgroundSurvivalWhitelistAsync()
                    }
                    onResult(granted)
                }
            }
        }

        runCatching {
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
        }.onFailure { e ->
            Log.w(TAG, "Failed to request Shizuku permission", e)
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            onResult(false)
        }
    }

    private fun ensureWriteSecureSettingsOutsideLock(context: Context) {
        if (!hasWriteSecureSettings(context) && hasShizukuPermission()) {
            grantWriteSecureSettingsViaShizuku(context)
        }
    }

    fun setFullScreenGrayscaleMode(context: Context, enabled: Boolean) {
        if (enabled) {
            ensureWriteSecureSettingsOutsideLock(context)
        }
        synchronized(stateLock) {
            fullScreenGrayscaleMode = enabled
            if (enabled) {
                ensureGrayscaleAppliedLocked(context)
            } else {
                restoreColorLocked(context, force = true)
            }
        }
    }

    fun ensureGrayscaleApplied(context: Context) {
        ensureWriteSecureSettingsOutsideLock(context)
        synchronized(stateLock) {
            ensureGrayscaleAppliedLocked(context)
        }
    }

    private fun ensureGrayscaleAppliedLocked(context: Context) {
        val current = readDaltonizerState(context)
        val deepOffState = DaltonizerState(enabled = true, mode = DALTONIZER_MONOCHROMACY)
        if (current == deepOffState) {
            activeAppliedLevel = 2
            return
        }
        if (originalDaltonizerState == null) {
            originalDaltonizerState = current
            appliedDaltonizerState = deepOffState
        }
        LowStimulusOverlay.hide(context)
        if (applySystemDaltonizerGrayscale(context, true)) {
            activeAppliedLevel = 2
        }
    }

    fun applyMode(context: Context, @Suppress("UNUSED_PARAMETER") level: Int = 2) {
        ensureWriteSecureSettingsOutsideLock(context)
        synchronized(stateLock) {
            ensureGrayscaleAppliedLocked(context)
        }
    }

    fun restoreColor(context: Context, force: Boolean = false) {
        synchronized(stateLock) {
            restoreColorLocked(context, force)
        }
    }

    private fun restoreColorLocked(context: Context, force: Boolean) {
        if (!force && fullScreenGrayscaleMode) return
        LowStimulusOverlay.hide(context)
        val original = originalDaltonizerState
        val applied = appliedDaltonizerState
        if (original != null && applied != null) {
            val current = readDaltonizerState(context)
            if (LockSafetyDecisions.shouldRestoreDaltonizer(original, current, applied)) {
                writeDaltonizerState(context, original)
            }
        }

        surfaceFlingerModified = false
        activeAppliedLevel = -1
        originalDaltonizerState = null
        appliedDaltonizerState = null
    }

    private fun readDaltonizerState(context: Context): DaltonizerState {
        val resolver = context.contentResolver
        return runCatching {
            DaltonizerState(
                enabled = Settings.Secure.getInt(resolver, SETTING_DALTONIZER_ENABLED, 0) == 1,
                mode = Settings.Secure.getInt(resolver, SETTING_DALTONIZER_MODE, -1),
            )
        }.getOrDefault(DaltonizerState(enabled = false, mode = -1))
    }

    private fun writeDaltonizerState(context: Context, state: DaltonizerState) {
        runCatching {
            if (state.mode >= 0) {
                Settings.Secure.putInt(context.contentResolver, SETTING_DALTONIZER_MODE, state.mode)
            }
            Settings.Secure.putInt(
                context.contentResolver,
                SETTING_DALTONIZER_ENABLED,
                if (state.enabled) 1 else 0,
            )
        }.onFailure { error ->
            Log.w(TAG, "Failed to restore system daltonizer settings", error)
        }
    }

    private fun applySystemDaltonizerGrayscale(context: Context, enable: Boolean): Boolean {
        val cr = context.contentResolver
        return runCatching {
            if (enable) {
                Settings.Secure.putInt(cr, SETTING_DALTONIZER_MODE, DALTONIZER_MONOCHROMACY)
                Settings.Secure.putInt(cr, SETTING_DALTONIZER_ENABLED, 1)
            } else {
                Settings.Secure.putInt(cr, SETTING_DALTONIZER_ENABLED, 0)
            }
            true
        }.onFailure { e ->
            Log.w(TAG, "Failed to update system daltonizer (enable=$enable)", e)
        }.getOrDefault(false)
    }
}
