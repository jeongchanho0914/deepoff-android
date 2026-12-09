package pony.tothemoon.focusguard.auth

object AuthInputValidation {
    fun isValidEmail(raw: String): Boolean {
        val email = raw.trim()
        val at = email.indexOf('@')
        return at > 0 && at == email.lastIndexOf('@') && at < email.lastIndex - 2 &&
            email.substring(at + 1).contains('.')
    }

    fun isValidNewPassword(password: String): Boolean = password.length >= MIN_NEW_PASSWORD_LENGTH

    const val MIN_NEW_PASSWORD_LENGTH = 8
}
