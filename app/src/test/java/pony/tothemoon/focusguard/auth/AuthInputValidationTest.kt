package pony.tothemoon.focusguard.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthInputValidationTest {
    @Test
    fun `새 비밀번호는 여덟 글자 이상이어야 한다`() {
        assertFalse(AuthInputValidation.isValidNewPassword("1234567"))
        assertTrue(AuthInputValidation.isValidNewPassword("12345678"))
    }

    @Test
    fun `로그인은 이메일 주소로 진행하고 사용자 이름을 이메일로 조회하지 않는다`() {
        assertFalse(AuthInputValidation.isValidEmail("some_handle"))
        assertTrue(AuthInputValidation.isValidEmail("person@example.com"))
    }
}
