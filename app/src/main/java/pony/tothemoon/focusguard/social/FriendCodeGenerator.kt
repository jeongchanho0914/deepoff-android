package pony.tothemoon.focusguard.social

import java.security.SecureRandom

object FriendCodeGenerator {
    const val LENGTH = 8
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val random = SecureRandom()

    fun generate(): String = buildString(LENGTH) {
        repeat(LENGTH) {
            append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
    }

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in ALPHABET }
}
