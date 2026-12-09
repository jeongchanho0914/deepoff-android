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

    @Test
    fun `인증 메일을 보낸 적 없는 계정은 보내기 버튼이 바로 열려 있다`() {
        // Existing accounts from before the update were never mailed: no fake "check your mailbox" and no cooldown.
        assertTrue(AuthInputValidation.verificationPanelMessage(mailSent = false).contains("인증 메일 보내기"))
        assertFalse(AuthInputValidation.verificationPanelMessage(mailSent = false).startsWith("인증 메일을 확인해"))
        assertEquals("인증 메일 보내기", AuthInputValidation.resendButtonLabel(mailSent = false, cooldownSeconds = 0))
        assertTrue(AuthInputValidation.canSendVerificationMail(mailSent = false, cooldownSeconds = 42, isLoading = false))

        // After a mail went out the user is asked to check the mailbox and the button waits for the cooldown.
        assertTrue(AuthInputValidation.verificationPanelMessage(mailSent = true).startsWith("인증 메일을 확인해"))
        assertEquals("42초 후 재전송", AuthInputValidation.resendButtonLabel(mailSent = true, cooldownSeconds = 42))
        assertEquals("인증 메일 재전송", AuthInputValidation.resendButtonLabel(mailSent = true, cooldownSeconds = 0))
        assertFalse(AuthInputValidation.canSendVerificationMail(mailSent = true, cooldownSeconds = 42, isLoading = false))
        assertTrue(AuthInputValidation.canSendVerificationMail(mailSent = true, cooldownSeconds = 0, isLoading = false))
        assertFalse(AuthInputValidation.canSendVerificationMail(mailSent = false, cooldownSeconds = 0, isLoading = true))
    }
}
