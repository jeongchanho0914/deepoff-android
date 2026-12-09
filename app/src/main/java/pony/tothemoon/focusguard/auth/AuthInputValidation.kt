package pony.tothemoon.focusguard.auth

import java.util.Locale

object AuthInputValidation {
    fun normalizeEmailLoginAddress(raw: String): String? {
        val email = raw.trim().lowercase(Locale.US)
        return email.takeIf(::isValidEmail)
    }

    fun isValidEmail(raw: String): Boolean {
        val email = raw.trim()
        val at = email.indexOf('@')
        return at > 0 && at == email.lastIndexOf('@') && at < email.lastIndex - 2 &&
            email.substring(at + 1).contains('.')
    }

    fun isValidNewPassword(password: String): Boolean = password.length >= MIN_NEW_PASSWORD_LENGTH

    fun canEditLoginCredentials(isSignUpMode: Boolean, emailVerificationSent: Boolean): Boolean =
        !emailVerificationSent || !isSignUpMode

    /** [mailSent] is false for an account that was never mailed (for example one created before this update). */
    fun verificationPanelMessage(mailSent: Boolean): String =
        if (mailSent) {
            "인증 메일을 확인해 주세요. 링크를 누른 뒤 인증 확인을 눌러 주세요."
        } else {
            "이 계정은 아직 이메일 인증을 하지 않았어요. 인증 메일 보내기를 눌러 인증 링크를 받아 주세요."
        }

    fun resendButtonLabel(mailSent: Boolean, cooldownSeconds: Int): String = when {
        !mailSent -> "인증 메일 보내기"
        cooldownSeconds > 0 -> "${cooldownSeconds}초 후 재전송"
        else -> "인증 메일 재전송"
    }

    /** A mail that was never sent has no cooldown; after one is sent the button waits. */
    fun canSendVerificationMail(mailSent: Boolean, cooldownSeconds: Int, isLoading: Boolean): Boolean =
        !isLoading && (!mailSent || cooldownSeconds == 0)

    const val MIN_NEW_PASSWORD_LENGTH = 8
}
