package pony.tothemoon.focusguard.social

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
}
