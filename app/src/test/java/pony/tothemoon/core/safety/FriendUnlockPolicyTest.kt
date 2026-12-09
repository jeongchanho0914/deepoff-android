package pony.tothemoon.core.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendUnlockPolicyTest {
    private val me = "alice"
    private val session = FriendUnlockPolicy.lockSessionId(1_000L)
    private val created = 1_000_000L
    private val ttl = FriendUnlockPolicy.REQUEST_TTL_MS

    private fun request(
        id: String = "req1",
        requester: String = me,
        lockSessionId: String = session,
        status: UnlockRequestStatus = UnlockRequestStatus.APPROVED,
        approvedBy: String? = "bob",
        approvedAt: Long? = created + 60_000L,
        expiresAt: Long = created + ttl,
        recipients: List<String> = listOf("bob", "carol"),
    ) = UnlockRequest(id, requester, lockSessionId, recipients, status, approvedBy, created, expiresAt, approvedAt)

    private fun decide(r: UnlockRequest, consumed: Set<String> = emptySet(), current: String = session) =
        FriendUnlockPolicy.decide(r, me, current, consumed)

    @Test
    fun `승인된 요청은 현재 잠금 세션에서만 해제된다`() {
        assertEquals(FriendUnlockDecision.Unlock, decide(request()))
    }

    @Test
    fun `다른 잠금 세션의 승인은 해제하지 못한다`() {
        val other = FriendUnlockPolicy.lockSessionId(2_000L)
        assertEquals(
            FriendUnlockDecision.Reject(FriendUnlockRejection.SESSION_MISMATCH),
            decide(request(), current = other),
        )
    }

    @Test
    fun `이미 사용한 승인은 다시 해제하지 못한다`() {
        assertEquals(
            FriendUnlockDecision.Reject(FriendUnlockRejection.ALREADY_USED),
            decide(request(), consumed = setOf("req1")),
        )
    }

    @Test
    fun `대기 중이거나 거절된 요청은 해제하지 못한다`() {
        for (status in listOf(UnlockRequestStatus.PENDING, UnlockRequestStatus.DENIED, UnlockRequestStatus.EXPIRED)) {
            assertEquals(
                FriendUnlockDecision.Reject(FriendUnlockRejection.NOT_APPROVED),
                decide(request(status = status)),
            )
        }
    }

    @Test
    fun `만료 시각 이후에 승인된 요청은 해제하지 못한다`() {
        val late = request(approvedAt = created + ttl)
        assertEquals(FriendUnlockDecision.Reject(FriendUnlockRejection.APPROVED_AFTER_EXPIRY), decide(late))
        // One millisecond before the deadline still counts.
        assertEquals(FriendUnlockDecision.Unlock, decide(request(approvedAt = created + ttl - 1)))
    }

    @Test
    fun `만료 시각이 10분보다 길어도 생성 후 10분으로 제한된다`() {
        val stretched = request(expiresAt = created + 3 * ttl, approvedAt = created + ttl + 1)
        assertEquals(created + ttl, FriendUnlockPolicy.effectiveExpiryMs(stretched))
        assertEquals(FriendUnlockDecision.Reject(FriendUnlockRejection.APPROVED_AFTER_EXPIRY), decide(stretched))
    }

    @Test
    fun `내 요청이 아니거나 승인자가 받는 친구가 아니면 해제하지 못한다`() {
        assertEquals(
            FriendUnlockDecision.Reject(FriendUnlockRejection.NOT_MY_REQUEST),
            decide(request(requester = "mallory")),
        )
        assertEquals(
            FriendUnlockDecision.Reject(FriendUnlockRejection.APPROVER_NOT_RECIPIENT),
            decide(request(approvedBy = "dave")),
        )
        assertEquals(
            FriendUnlockDecision.Reject(FriendUnlockRejection.APPROVER_NOT_RECIPIENT),
            decide(request(approvedBy = null)),
        )
    }

    @Test
    fun `승인 시각이 없으면 해제하지 못한다`() {
        assertEquals(
            FriendUnlockDecision.Reject(FriendUnlockRejection.APPROVAL_TIME_MISSING),
            decide(request(approvedAt = null)),
        )
    }

    @Test
    fun `친구는 받은 대기 요청에만 만료 전에 응답할 수 있다`() {
        val pending = request(status = UnlockRequestStatus.PENDING, approvedBy = null, approvedAt = null)
        assertTrue(FriendUnlockPolicy.canRespond(pending, "bob", created + 1))
        assertFalse(FriendUnlockPolicy.canRespond(pending, "dave", created + 1))
        assertFalse(FriendUnlockPolicy.canRespond(pending, "bob", created + ttl))
        assertFalse(FriendUnlockPolicy.canRespond(request(), "bob", created + 1))
    }

    @Test
    fun `남은 시간은 0 아래로 내려가지 않는다`() {
        val r = request(status = UnlockRequestStatus.PENDING)
        assertEquals(ttl - 1_000L, FriendUnlockPolicy.remainingMs(r, created + 1_000L))
        assertEquals(0L, FriendUnlockPolicy.remainingMs(r, created + 2 * ttl))
    }

    @Test
    fun `사용한 요청 목록은 최근 50개만 남기고 중복을 넣지 않는다`() {
        var ids = emptyList<String>()
        for (i in 1..60) ids = FriendUnlockPolicy.addConsumed(ids, "r$i")
        assertEquals(FriendUnlockPolicy.MAX_CONSUMED_IDS, ids.size)
        assertEquals("r60", ids.last())
        assertFalse("r1" in ids)
        assertEquals(ids, FriendUnlockPolicy.addConsumed(ids.dropLast(1), "r60"))
    }

    @Test
    fun `사유는 60자로 줄이고 공백을 정리한다`() {
        assertEquals("", FriendUnlockPolicy.sanitizeReason(null))
        assertEquals("a b", FriendUnlockPolicy.sanitizeReason("  a \n  b  "))
        assertEquals(60, FriendUnlockPolicy.sanitizeReason("x".repeat(200)).length)
    }

    @Test
    fun `잠금 세션 ID는 잠금을 시작할 때마다 다르다`() {
        assertTrue(FriendUnlockPolicy.lockSessionId(1L) != FriendUnlockPolicy.lockSessionId(2L))
        assertEquals(FriendUnlockPolicy.lockSessionId(5L), FriendUnlockPolicy.lockSessionId(5L))
    }
}
