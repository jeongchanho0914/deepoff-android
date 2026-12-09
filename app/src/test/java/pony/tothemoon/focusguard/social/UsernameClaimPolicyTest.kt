package pony.tothemoon.focusguard.social

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.focusguard.social.UsernameClaimPolicy.Decision
import pony.tothemoon.focusguard.social.UsernameClaimPolicy.Ownership

class UsernameClaimPolicyTest {
    private fun decide(existing: String?, requested: String?, owners: Map<String, Ownership>): Pair<Decision, List<String>> {
        val asked = mutableListOf<String>()
        val decision = runBlocking {
            UsernameClaimPolicy.decide(existing, requested) { name ->
                asked += name
                owners.getValue(name)
            }
        }
        return decision to asked
    }

    @Test
    fun `겹치는 레거시 사용자 이름은 클라이언트가 지우고 새 이름을 쓴다`() {
        // Legacy users.username "john" belongs to another uid: the profile must not keep it.
        val (dropped, _) = decide("john", null, mapOf("john" to Ownership.TAKEN))
        assertEquals(Decision.Drop, dropped)

        // A free requested name is claimed instead; the legacy one is not touched.
        val (claimed, asked) = decide("john", "minji1", mapOf("john" to Ownership.TAKEN, "minji1" to Ownership.FREE))
        assertEquals(Decision.Claim("minji1"), claimed)
        assertEquals(listOf("john", "minji1"), asked)

        // A requested name that is also taken ends with no username at all.
        val (bothTaken, _) = decide("john", "minji1", mapOf("john" to Ownership.TAKEN, "minji1" to Ownership.TAKEN))
        assertEquals(Decision.Drop, bothTaken)
    }

    @Test
    fun `내가 이미 가진 사용자 이름은 그대로 둔다`() {
        val (decision, asked) = decide("john", "john", mapOf("john" to Ownership.MINE))
        assertEquals(Decision.Keep("john"), decision)
        assertEquals(listOf("john"), asked)
    }

    @Test
    fun `아무도 쓰지 않는 사용자 이름은 같은 배치에서 등록한다`() {
        val (decision, asked) = decide("bad name", "minji1", mapOf("minji1" to Ownership.FREE))
        assertEquals(Decision.Claim("minji1"), decision)
        // The invalid legacy value is never looked up.
        assertEquals(listOf("minji1"), asked)
    }

    @Test
    fun `가입 때 이미 쓰는 사용자 이름은 사용할 수 없다`() {
        val taken = UsernameClaimPolicy.ownership(docExists = true, ownerUid = "other", myUid = null)
        assertFalse(UsernameClaimPolicy.isAvailableForSignUp(taken))
        // The rules hide legacy mappings that carry an email: a refused read counts as taken.
        assertFalse(UsernameClaimPolicy.isAvailableForSignUp(UsernameClaimPolicy.ownershipWhenReadDenied()))
        val free = UsernameClaimPolicy.ownership(docExists = false, ownerUid = null, myUid = null)
        assertTrue(UsernameClaimPolicy.isAvailableForSignUp(free))
    }

    @Test
    fun `가입 아이디를 얻지 못하면 사용자에게 알린다`() {
        assertNotNull(UsernameClaimPolicy.noticeFor(requested = "minji1", obtained = null))
        assertNull(UsernameClaimPolicy.noticeFor(requested = "minji1", obtained = "minji1"))
        // Keeping an older username is not a sign-up failure.
        assertNull(UsernameClaimPolicy.noticeFor(requested = "minji1", obtained = "john"))
        assertNull(UsernameClaimPolicy.noticeFor(requested = null, obtained = null))
    }
}
