package pony.tothemoon.core.friendalarm

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

import java.util.Date
import kotlinx.coroutines.tasks.await

data class SenderInfo(val name: String, val characterId: String?)

/**
 * Firestore access for friend alarms (Spark only: no Cloud Functions, no push). The rules in firestore.rules decide
 * who may send, read and answer; this class only builds documents that match them.
 */
class FriendAlarmRepository {
    private val db: FirebaseFirestore? = runCatching { FirebaseFirestore.getInstance() }.getOrNull()

    private fun alarms() = db?.collection(FriendAlarmConfig.COLLECTION)

    /** The signed-in user with a verified email, the only one the rules let read or write alarms. */
    fun currentVerifiedUid(): String? = runCatching {
        FirebaseAuth.getInstance().currentUser?.takeIf { it.isEmailVerified }?.uid
    }.getOrNull()

    /** Pending and snoozed alarms addressed to [uid], or null when the fetch failed (keep what is scheduled). */
    suspend fun fetchActiveForMe(uid: String): List<FriendAlarm>? = runCatching {
        val col = alarms() ?: return null
        col.whereEqualTo("to", uid).whereIn("status", FriendAlarmStatus.ACTIVE).get().await()
            .documents.mapNotNull(::parse)
    }.getOrNull()

    /** Realtime view of the same query. Only attached while the UI or lock screen shows (see FriendAlarmLive). */
    fun listenActiveForMe(uid: String, onChange: (List<FriendAlarm>) -> Unit): ListenerRegistration? =
        alarms()?.whereEqualTo("to", uid)?.whereIn("status", FriendAlarmStatus.ACTIVE)
            ?.addSnapshotListener { snap, error ->
                if (error == null && snap != null) onChange(snap.documents.mapNotNull(::parse))
            }

    suspend fun fetchSent(uid: String): List<FriendAlarm> = runCatching {
        val col = alarms() ?: return emptyList()
        col.whereEqualTo("from", uid).get().await().documents.mapNotNull(::parse)
    }.getOrDefault(emptyList())

    suspend fun senderInfo(uid: String): SenderInfo = runCatching {
        val snap = db?.collection("publicProfiles")?.document(uid)?.get()?.await()
        SenderInfo(
            name = snap?.getString("nickname")?.takeIf { it.isNotBlank() } ?: "친구",
            characterId = snap?.getString("characterId")?.takeIf(ProfileCharacter::isValidId),
        )
    }.getOrDefault(SenderInfo("친구", null))

    /**
     * Send to a friend. [fireAtMs] null means "now" (fireAt = server time). The slot keeps a sender at 20 stored alarms.
     * Failure carries a Korean message for the UI.
     */
    suspend fun send(from: String, to: String, content: AlarmContent, fireAtMs: Long?): Result<Unit> {
        val col = alarms() ?: return Result.failure(IllegalStateException("서버에 연결할 수 없어요."))
        return runCatching {
            val now = System.currentTimeMillis()
            if (fireAtMs != null && fireAtMs > now + FriendAlarmConfig.MAX_HORIZON_MS - 60_000L) {
                throw IllegalArgumentException("알람은 7일 안으로만 보낼 수 있어요.")
            }
            val slot = FriendAlarmSlots.pick(
                fetchSent(from).mapNotNull { a -> slotIndex(from, a.id)?.let { FriendAlarmSlots.Slot(it, a.status, a.fireAtMs) } },
                now,
            ) ?: throw IllegalStateException("보낸 알람이 20개예요. 알람이 울린 뒤에 다시 보내 주세요.")
            val doc = mapOf(
                "from" to from,
                "to" to to,
                "kind" to content.kind,
                "text" to content.text,
                "fireAt" to (fireAtMs?.let { Timestamp(Date(maxOf(it, now + 30_000L))) } ?: FieldValue.serverTimestamp()),
                "createdAt" to FieldValue.serverTimestamp(),
                "status" to FriendAlarmStatus.PENDING,
            )
            col.document(FriendAlarmSlots.docId(from, slot)).set(doc).await()
            Unit
        }.recoverCatching { e ->
            throw if (e is IllegalArgumentException || e is IllegalStateException) e
            else IllegalStateException("알람을 보내지 못했어요. 친구 사이인지, 인터넷이 켜져 있는지 확인해 주세요.")
        }
    }

    suspend fun setStatus(id: String, status: String): Result<Unit> = runCatching {
        alarms()?.document(id)?.update(mapOf("status" to status, "statusAt" to FieldValue.serverTimestamp()))?.await()
        Unit
    }

    /** The one-time reply (rules accept it once, after the alarm was dismissed). */
    suspend fun replyAwake(id: String): Result<Unit> = runCatching {
        alarms()?.document(id)?.update(
            mapOf("reply" to FriendAlarmConfig.REPLY_AWAKE, "repliedAt" to FieldValue.serverTimestamp()),
        )?.await()
        Unit
    }

    suspend fun deleteSent(id: String): Result<Unit> = runCatching { alarms()?.document(id)?.delete()?.await(); Unit }

    private fun slotIndex(uid: String, id: String): Int? =
        id.removePrefix("${uid}_").takeIf { it != id }?.toIntOrNull()

    private fun parse(snap: DocumentSnapshot): FriendAlarm? {
        val from = snap.getString("from") ?: return null
        val to = snap.getString("to") ?: return null
        val kind = snap.getString("kind") ?: return null
        val text = snap.getString("text") ?: return null
        val fireAt = snap.getTimestamp("fireAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: return null
        val created = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: fireAt
        return FriendAlarm(
            id = snap.id, from = from, to = to, content = AlarmContent(kind, text),
            fireAtMs = fireAt, createdAtMs = created,
            status = snap.getString("status") ?: FriendAlarmStatus.PENDING,
            reply = snap.getString("reply"),
        )
    }
}
