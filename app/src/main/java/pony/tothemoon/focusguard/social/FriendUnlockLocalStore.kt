package pony.tothemoon.focusguard.social

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import pony.tothemoon.core.safety.FriendUnlockPolicy
import javax.inject.Inject
import javax.inject.Singleton

/** The request this phone sent for the current lock, so the lock screen can resume after the screen turns on. */
data class PendingUnlockRequest(val requestId: String, val lockSessionId: String, val expiresAtMs: Long)

/** Local-only memory of used approvals (an approval unlocks once) and of the request in flight. */
@Singleton
class FriendUnlockLocalStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("deepoff_friend_unlock_v1", Context.MODE_PRIVATE)

    @Synchronized
    fun consumedIds(): Set<String> =
        prefs.getString(KEY_CONSUMED, "").orEmpty().split(',').filter { it.isNotBlank() }.toSet()

    @Synchronized
    fun markConsumed(requestId: String) {
        val list = prefs.getString(KEY_CONSUMED, "").orEmpty().split(',').filter { it.isNotBlank() }
        // commit() so the id is on disk before the lock is released: a crash must not allow a replay.
        prefs.edit().putString(KEY_CONSUMED, FriendUnlockPolicy.addConsumed(list, requestId).joinToString(",")).commit()
    }

    @Synchronized
    fun pendingFor(lockSessionId: String): PendingUnlockRequest? {
        val id = prefs.getString(KEY_PENDING_ID, null) ?: return null
        val session = prefs.getString(KEY_PENDING_SESSION, null) ?: return null
        if (session != lockSessionId) return null
        return PendingUnlockRequest(id, session, prefs.getLong(KEY_PENDING_EXPIRES, 0L))
    }

    @Synchronized
    fun savePending(pending: PendingUnlockRequest) {
        prefs.edit()
            .putString(KEY_PENDING_ID, pending.requestId)
            .putString(KEY_PENDING_SESSION, pending.lockSessionId)
            .putLong(KEY_PENDING_EXPIRES, pending.expiresAtMs)
            .apply()
    }

    @Synchronized
    fun clearPending() {
        prefs.edit().remove(KEY_PENDING_ID).remove(KEY_PENDING_SESSION).remove(KEY_PENDING_EXPIRES).apply()
    }

    private companion object {
        const val KEY_CONSUMED = "consumed_request_ids"
        const val KEY_PENDING_ID = "pending_request_id"
        const val KEY_PENDING_SESSION = "pending_lock_session_id"
        const val KEY_PENDING_EXPIRES = "pending_expires_at_ms"
    }
}
