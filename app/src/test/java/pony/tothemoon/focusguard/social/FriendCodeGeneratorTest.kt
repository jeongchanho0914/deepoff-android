package pony.tothemoon.focusguard.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendCodeGeneratorTest {
    @Test
    fun `생성된 친구 코드는 여덟 자리의 모호하지 않은 문자만 쓴다`() {
        repeat(100) {
            val code = FriendCodeGenerator.generate()
            assertTrue(FriendCodeGenerator.isValid(code))
        }
    }

    @Test
    fun `친구 코드 모양은 규칙과 같은 글자 집합으로 따로 확인한다`() {
        // Independent of FriendCodeGenerator.ALPHABET: this is the same set firestore.rules accepts.
        val rulesPattern = Regex("^[A-HJ-NP-Z2-9]{8}$")
        repeat(200) { assertTrue(rulesPattern.matches(FriendCodeGenerator.generate())) }
        assertEquals(32, FriendCodeGenerator.ALPHABET.toSet().size)
        listOf('0', '1', 'I', 'O').forEach { ambiguous ->
            assertFalse(ambiguous in FriendCodeGenerator.ALPHABET)
        }
    }

    @Test
    fun `짧거나 모호한 친구 코드는 형식 검사를 통과하지 못한다`() {
        listOf("ABCD", "ABCDEFGHJ", "abcdefgh", "ABCI2345", "ABCO2345", "ABC0EFGH", "ABC1EFGH", "").forEach {
            assertFalse("'$it' must be rejected", FriendCodeGenerator.isValid(it))
        }
        assertTrue(FriendCodeGenerator.isValid("ABCJ2345"))
    }
}
