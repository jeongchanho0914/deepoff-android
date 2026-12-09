package pony.tothemoon.focusguard.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthInputValidationTest {
    @Test
    fun `새 비밀번호는 여덟 글자 이상이어야 한다`() {
        assertFalse(AuthInputValidation.isValidNewPassword("1234567"))
        assertTrue(AuthInputValidation.isValidNewPassword("12345678"))
    }

    @Test
    fun `로그인 입력은 이메일만 허용한다`() {
        assertNull(AuthInputValidation.normalizeEmailLoginAddress("some_handle"))
        assertEquals("person@example.com", AuthInputValidation.normalizeEmailLoginAddress(" Person@Example.com "))
    }

    @Test
    fun `인증 대기 중 로그인 자격 증명은 바꿀 수 있다`() {
        assertTrue(AuthInputValidation.canEditLoginCredentials(isSignUpMode = false, emailVerificationSent = true))
        assertFalse(AuthInputValidation.canEditLoginCredentials(isSignUpMode = true, emailVerificationSent = true))
        assertTrue(AuthInputValidation.canEditLoginCredentials(isSignUpMode = true, emailVerificationSent = false))
    }
}
