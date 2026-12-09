package pony.tothemoon.core.safety

enum class UnlockRequestStatus {
    PENDING, APPROVED, DENIED, EXPIRED;

    val wire: String get() = name.lowercase()

    companion object {
        fun fromWire(raw: String?): UnlockRequestStatus? = entries.firstOrNull { it.wire == raw }
    }
}

/**
 * A friend-approved unlock request (`unlockRequests/{id}`). It carries no app names or usage details:
 * only who asked, which lock session, who may approve, and when.
 */
data class UnlockRequest(
    val id: String,
    val requesterUid: String,
    val lockSessionId: String,
    val recipients: List<String>,
    val status: UnlockRequestStatus,
    val approvedBy: String?,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val approvedAtMs: Long?,
    val reason: String = "",
)

enum class FriendUnlockRejection {
    NOT_MY_REQUEST,
    SESSION_MISMATCH,
    NOT_APPROVED,
    APPROVER_NOT_RECIPIENT,
    APPROVAL_TIME_MISSING,
    APPROVED_AFTER_EXPIRY,
    ALREADY_USED,
}

sealed interface FriendUnlockDecision {
    data object Unlock : FriendUnlockDecision
    data class Reject(val reason: FriendUnlockRejection) : FriendUnlockDecision
}

/**
 * Pure rules for the friend-approved unlock. It is an alternative to the 30-minute emergency wait:
 * it ends ONLY the lock session the request was made for, and an approval can be used once.
 */
object FriendUnlockPolicy {
    const val REQUEST_TTL_MS = 10 * 60 * 1000L

    /** The client's expiresAt is an estimate on the phone clock; this margin keeps it under the server's 10 minutes. */
    const val CLIENT_EXPIRY_MARGIN_MS = 90 * 1000L
    const val MAX_RECIPIENTS = 5
    const val MAX_REASON_LENGTH = 60
    const val MAX_CONSUMED_IDS = 50

    /** One id per lock start. A new lock (or a new pomodoro phase) has a new id, so old approvals cannot match it. */
    fun lockSessionId(startWallTimeMs: Long): String = "lock-$startWallTimeMs"

    /** The deadline both the rules and the client trust: the earlier of expiresAt and createdAt + 10 minutes. */
    fun effectiveExpiryMs(request: UnlockRequest): Long =
        minOf(request.expiresAtMs, request.createdAtMs + REQUEST_TTL_MS)

    fun remainingMs(request: UnlockRequest, nowMs: Long): Long =
        (effectiveExpiryMs(request) - nowMs).coerceAtLeast(0L)

    fun decide(
        request: UnlockRequest,
        myUid: String,
        currentLockSessionId: String,
        consumedIds: Set<String>,
    ): FriendUnlockDecision {
        fun reject(reason: FriendUnlockRejection) = FriendUnlockDecision.Reject(reason)
        if (myUid.isBlank() || request.requesterUid != myUid) return reject(FriendUnlockRejection.NOT_MY_REQUEST)
        if (request.lockSessionId != currentLockSessionId) return reject(FriendUnlockRejection.SESSION_MISMATCH)
        if (request.id in consumedIds) return reject(FriendUnlockRejection.ALREADY_USED)
        if (request.status != UnlockRequestStatus.APPROVED) return reject(FriendUnlockRejection.NOT_APPROVED)
        val approver = request.approvedBy
        if (approver.isNullOrBlank() || approver !in request.recipients || approver == myUid) {
            return reject(FriendUnlockRejection.APPROVER_NOT_RECIPIENT)
        }
        val approvedAt = request.approvedAtMs ?: return reject(FriendUnlockRejection.APPROVAL_TIME_MISSING)
        if (approvedAt >= effectiveExpiryMs(request)) return reject(FriendUnlockRejection.APPROVED_AFTER_EXPIRY)
        return FriendUnlockDecision.Unlock
    }

    /** A friend can answer only a pending request that lists them and has not expired. */
    fun canRespond(request: UnlockRequest, friendUid: String, nowMs: Long): Boolean =
        request.status == UnlockRequestStatus.PENDING &&
            friendUid.isNotBlank() && friendUid in request.recipients &&
            request.requesterUid != friendUid &&
            nowMs < effectiveExpiryMs(request)

    fun sanitizeReason(raw: String?): String =
        raw.orEmpty().trim().replace(Regex("\\s+"), " ").take(MAX_REASON_LENGTH)

    /** Adds [id] to the used-request list, newest last, keeping only the latest [MAX_CONSUMED_IDS]. */
    fun addConsumed(existing: List<String>, id: String): List<String> =
        (existing.filter { it != id } + id).takeLast(MAX_CONSUMED_IDS)
}
