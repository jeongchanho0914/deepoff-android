package pony.tothemoon.focusguard.social

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

/**
 * Decides which `usernames/{id}` mapping a profile write may use.
 *
 * Firestore rules only accept a profile whose `username` is backed by a mapping owned by the same uid,
 * so a legacy `users.username` that another uid already owns would make every later write fail.
 * The client therefore claims a name only when it is free and otherwise writes the profile without one.
 */
object UsernameClaimPolicy {
    enum class Ownership { FREE, MINE, TAKEN }

    sealed interface Decision {
        /** The mapping already belongs to this uid; rewrite it so legacy fields such as email disappear. */
        data class Keep(val username: String) : Decision

        /** Nobody owns the name; create the mapping in the same batch as the profile. */
        data class Claim(val username: String) : Decision

        /** No usable name: write the profile with `username` deleted. */
        data object Drop : Decision
    }

    fun isValidLoginId(username: String): Boolean =
        username.length in 4..16 && username.all { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }

    fun ownership(docExists: Boolean, ownerUid: String?, myUid: String?): Ownership = when {
        !docExists -> Ownership.FREE
        myUid != null && ownerUid == myUid -> Ownership.MINE
        else -> Ownership.TAKEN
    }

    /** A mapping the rules refuse to show (legacy doc carrying someone's email) belongs to someone else. */
    fun ownershipWhenReadDenied(): Ownership = Ownership.TAKEN

    fun isAvailableForSignUp(ownership: Ownership): Boolean = ownership == Ownership.FREE

    /**
     * The sign-up pre-check is only a courtesy; the real claim happens in the first profile write after
     * verification. When that write ends with no username at all although one was requested, the user is told
     * instead of left guessing. Keeping an older username is not a failure.
     */
    fun noticeFor(requested: String?, obtained: String?): String? =
        if (requested != null && obtained == null) {
            "이 아이디는 이미 사용 중이라 등록하지 못했어요. 친구는 친구 코드로 찾을 수 있어요."
        } else {
            null
        }

    /**
     * Prefers the name already stored on the profile, then the requested one. A name is skipped when
     * somebody else owns it. [lookup] is asked at most once per distinct valid name.
     */
    suspend fun decide(
        existing: String?,
        requested: String?,
        lookup: suspend (String) -> Ownership,
    ): Decision {
        val candidates = listOfNotNull(existing?.trim(), requested?.trim())
            .filter(::isValidLoginId)
            .distinct()
        for (name in candidates) {
            when (lookup(name)) {
                Ownership.MINE -> return Decision.Keep(name)
                Ownership.FREE -> return Decision.Claim(name)
                Ownership.TAKEN -> Unit
            }
        }
        return Decision.Drop
    }
}

internal fun isPermissionDenied(error: Throwable): Boolean =
    generateSequence(error) { it.cause }
        .any { it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED }

/** Reads `usernames/{name}`; [myUid] is null before sign-in (sign-up pre-check). */
internal suspend fun lookupUsernameOwnership(
    db: FirebaseFirestore,
    name: String,
    myUid: String?,
): UsernameClaimPolicy.Ownership = try {
    val snapshot = db.collection("usernames").document(name).get().await()
    UsernameClaimPolicy.ownership(snapshot.exists(), snapshot.getString("uid"), myUid)
} catch (error: FirebaseFirestoreException) {
    if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        UsernameClaimPolicy.ownershipWhenReadDenied()
    } else {
        throw error
    }
}
