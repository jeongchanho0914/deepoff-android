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

    const val MIN_NEW_PASSWORD_LENGTH = 8
}
