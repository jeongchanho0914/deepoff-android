package pony.tothemoon.focusguard.social

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import pony.tothemoon.core.safety.FriendUnlockPolicy
import pony.tothemoon.core.safety.UnlockRequest
import pony.tothemoon.core.safety.UnlockRequestStatus
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

data class UnlockFriend(val uid: String, val nickname: String)

/**
 * Firestore side of the friend-approved unlock (`unlockRequests/{id}`, Spark tier, no Cloud Functions).
 * A request holds only uids, the lock session id, an optional short reason and timestamps: never app names.
 * Snapshot listeners are returned as cold flows so the caller decides when they run (only while the lock
 * screen, or the friends screen, is showing and the screen is on).
 */
@Singleton
class FriendUnlockRepository @Inject constructor(
    private val leaderboardRepository: LeaderboardRepository,
    val store: FriendUnlockLocalStore,
) {
    private val firestore: FirebaseFirestore? = runCatching { FirebaseFirestore.getInstance() }.getOrNull()

    fun currentUid(): String =
        runCatching { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }.getOrDefault("")

    suspend fun loadFriends(): Result<List<UnlockFriend>> {
        val uid = currentUid()
        if (uid.isBlank()) return Result.failure(IllegalStateException("로그인이 필요해요."))
        return leaderboardRepository.fetchLeaderboard(uid).map { entries ->
            entries.filter { !it.isMe && it.uid != uid }
                .map { UnlockFriend(it.uid, it.nickname) }
                .sortedBy { it.nickname }
        }
    }

    suspend fun sendRequest(
        lockSessionId: String,
        recipients: List<String>,
        reason: String = "",
    ): Result<PendingUnlockRequest> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Firestore를 쓸 수 없어요."))
        val uid = currentUid()
        val chosen = recipients.distinct().take(FriendUnlockPolicy.MAX_RECIPIENTS)
        if (uid.isBlank() || chosen.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("받을 친구를 골라 주세요."))
        }
        runCatching {
            val ref = db.collection(COLLECTION).document()
            // expiresAt is the phone's estimate, kept under the server's 10 minutes (the rules cap it).
            val expiresAtMs = System.currentTimeMillis() +
                FriendUnlockPolicy.REQUEST_TTL_MS - FriendUnlockPolicy.CLIENT_EXPIRY_MARGIN_MS
            val data = mutableMapOf<String, Any>(
                "requesterUid" to uid,
                "lockSessionId" to lockSessionId,
                "recipients" to chosen,
                "status" to UnlockRequestStatus.PENDING.wire,
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to Timestamp(Date(expiresAtMs)),
            )
            FriendUnlockPolicy.sanitizeReason(reason).takeIf { it.isNotEmpty() }?.let { data["reason"] = it }
            ref.set(data).await()
            PendingUnlockRequest(ref.id, lockSessionId, expiresAtMs).also { store.savePending(it) }
        }
    }

    /** Emits the request every time it changes. Collect only while the lock screen is showing. */
    fun observeRequest(requestId: String): Flow<UnlockRequest?> = callbackFlow {
        val db = firestore
        if (db == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val registration = db.collection(COLLECTION).document(requestId)
            .addSnapshotListener { snapshot, error ->
                if (error == null) trySend(snapshot?.let(::toRequest))
            }
        awaitClose { registration.remove() }
    }

    /** Requests addressed to me. Collect only while the friends screen is showing. */
    fun observeIncoming(): Flow<List<UnlockRequest>> = callbackFlow {
        val db = firestore
        val uid = currentUid()
        if (db == null || uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = db.collection(COLLECTION)
            .whereArrayContains("recipients", uid)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    trySend(snapshot.documents.mapNotNull(::toRequest))
                }
            }
        awaitClose { registration.remove() }
    }

    suspend fun respond(requestId: String, approve: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Firestore를 쓸 수 없어요."))
        val uid = currentUid()
        if (uid.isBlank()) return@withContext Result.failure(IllegalStateException("로그인이 필요해요."))
        runCatching {
            db.collection(COLLECTION).document(requestId).update(
                mapOf(
                    "status" to (if (approve) UnlockRequestStatus.APPROVED else UnlockRequestStatus.DENIED).wire,
                    "approvedBy" to uid,
                    "approvedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Unit
        }
    }

    /** Best effort: mark my own request expired after its deadline, then remove it. */
    suspend fun expireAndRemove(requestId: String) = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext
        val ref = db.collection(COLLECTION).document(requestId)
        runCatching { ref.update("status", UnlockRequestStatus.EXPIRED.wire).await() }
        runCatching { ref.delete().await() }
        store.clearPending()
    }

    /** Best effort cleanup once a request is used or answered. */
    suspend fun remove(requestId: String) = withContext(Dispatchers.IO) {
        runCatching { firestore?.collection(COLLECTION)?.document(requestId)?.delete()?.await() }
        store.clearPending()
    }

    private fun toRequest(doc: DocumentSnapshot): UnlockRequest? {
        if (!doc.exists()) return null
        val status = UnlockRequestStatus.fromWire(doc.getString("status")) ?: return null
        val created = doc.getTimestamp("createdAt")?.toDate()?.time ?: return null
        val expires = doc.getTimestamp("expiresAt")?.toDate()?.time ?: return null
        @Suppress("UNCHECKED_CAST")
        val recipients = (doc.get("recipients") as? List<*>)?.filterIsInstance<String>().orEmpty()
        return UnlockRequest(
            id = doc.id,
            requesterUid = doc.getString("requesterUid").orEmpty(),
            lockSessionId = doc.getString("lockSessionId").orEmpty(),
            recipients = recipients,
            status = status,
            approvedBy = doc.getString("approvedBy"),
            createdAtMs = created,
            expiresAtMs = expires,
            approvedAtMs = doc.getTimestamp("approvedAt")?.toDate()?.time,
            reason = doc.getString("reason").orEmpty(),
        )
    }

    private companion object {
        const val COLLECTION = "unlockRequests"
    }
}
