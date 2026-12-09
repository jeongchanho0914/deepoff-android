package pony.tothemoon.focusguard.data

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pony.tothemoon.focusguard.BuildConfig
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class RemoteControlState(
    val latestVersionCode: Int = 0,
    val minSupportedVersionCode: Int = 0,
    val forceUpdate: Boolean = false,
    val releaseNotes: String = "",
    val remoteRecoveryNonce: String = "",
    val unlockTargets: List<String> = emptyList(),
    val autoUnlockOnBuggyVersionBelow: Int = 0,
    val maintenanceMessage: String = "",
)

/**
 * Firestore `config/app_control` 문서를 실시간 `addSnapshotListener`로 구독하는 원격 제어 저장소.
 * - GitHub 5초 폴링 없이 즉시 강제 업데이트 및 원격 긴급 잠금 복구(Remote Recovery) 트리거
 * - `lastHandledRecoveryNonce` 및 `autoUnlockOnBuggyVersionBelow`를 전용 SharedPreferences에 기록하여
 *   기기당 최대 1회만 안전하게 실행
 */
@Singleton
class RemoteControlRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val firestore: FirebaseFirestore? = runCatching {
        FirebaseFirestore.getInstance()
    }.getOrNull()

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _state = MutableStateFlow(RemoteControlState())
    val state: StateFlow<RemoteControlState> = _state.asStateFlow()

    private var listenerRegistration: ListenerRegistration? = null

    @Synchronized
    fun startListening(onRecoveryTriggered: (Set<String>) -> Unit) {
        stopListening()
        val db = firestore ?: return
        listenerRegistration = runCatching {
            db.collection(COLLECTION_CONFIG)
                .document(DOCUMENT_APP_CONTROL)
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener

                    val rawTargets = (snapshot.get("unlockTargets") as? List<*>)
                        ?.mapNotNull { it?.toString()?.trim()?.lowercase(Locale.US) }
                        ?.filter { it.isNotBlank() }
                        .orEmpty()

                    val parsed = RemoteControlState(
                        latestVersionCode = snapshot.getLong("latestVersionCode")?.toInt() ?: 0,
                        minSupportedVersionCode = snapshot.getLong("minSupportedVersionCode")?.toInt() ?: 0,
                        forceUpdate = snapshot.getBoolean("forceUpdate") ?: false,
                        releaseNotes = snapshot.getString("releaseNotes").orEmpty().trim(),
                        remoteRecoveryNonce = snapshot.getString("remoteRecoveryNonce").orEmpty().trim(),
                        unlockTargets = rawTargets,
                        autoUnlockOnBuggyVersionBelow = snapshot.getLong("autoUnlockOnBuggyVersionBelow")?.toInt() ?: 0,
                        maintenanceMessage = snapshot.getString("maintenanceMessage").orEmpty().trim(),
                    )
                    _state.value = parsed

                    val effectiveTargets = parsed.unlockTargets.toSet().ifEmpty { setOf("all") }

                    // 1. 일회성 remoteRecoveryNonce 처리 (기기당 Nonce별 최대 1회, 최근 50개 보관)
                    val nonce = parsed.remoteRecoveryNonce
                    if (nonce.isNotBlank()) {
                        val handledSet = LinkedHashSet(
                            prefs.getStringSet(KEY_HANDLED_NONCES, emptySet()).orEmpty(),
                        )
                        val legacyLast = prefs.getString(KEY_LAST_HANDLED_NONCE, "").orEmpty()
                        if (legacyLast.isNotBlank()) {
                            handledSet.add(legacyLast)
                        }
                        if (nonce !in handledSet) {
                            handledSet.add(nonce)
                            while (handledSet.size > MAX_HANDLED_NONCES) {
                                val oldest = handledSet.firstOrNull() ?: break
                                handledSet.remove(oldest)
                            }
                            prefs.edit()
                                .putStringSet(KEY_HANDLED_NONCES, HashSet(handledSet))
                                .putString(KEY_LAST_HANDLED_NONCE, nonce)
                                .commit()
                            onRecoveryTriggered(effectiveTargets)
                        }
                    }

                    // 2. 버그 버전 자동 복구 (현재 앱 버전이 autoUnlockOnBuggyVersionBelow 미만이면 버전당 1회)
                    val buggyBelow = parsed.autoUnlockOnBuggyVersionBelow
                    if (buggyBelow > 0 && BuildConfig.VERSION_CODE < buggyBelow) {
                        val versionKey = "${KEY_AUTO_UNLOCK_PREFIX}${BuildConfig.VERSION_CODE}_below_$buggyBelow"
                        if (!prefs.getBoolean(versionKey, false)) {
                            prefs.edit().putBoolean(versionKey, true).commit()
                            onRecoveryTriggered(effectiveTargets)
                        }
                    }
                }
        }.getOrNull()
    }

    @Synchronized
    fun stopListening() {
        runCatching { listenerRegistration?.remove() }
        listenerRegistration = null
    }

    companion object {
        private const val PREFS_NAME = "deepoff_remote_control"
        private const val COLLECTION_CONFIG = "config"
        private const val DOCUMENT_APP_CONTROL = "app_control"
        private const val KEY_LAST_HANDLED_NONCE = "last_handled_recovery_nonce"
        private const val KEY_HANDLED_NONCES = "handled_recovery_nonces"
        private const val MAX_HANDLED_NONCES = 50
        private const val KEY_AUTO_UNLOCK_PREFIX = "auto_unlock_handled_v_"
    }
}
