package pony.tothemoon.focusguard.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import pony.tothemoon.focusguard.social.UsernameClaimPolicy
import pony.tothemoon.focusguard.social.lookupUsernameOwnership
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class AuthUser(
    val uid: String,
    val email: String,
    val displayName: String,
    val isEmailVerified: Boolean,
)

/** Sign-in worked but the mailbox is not verified yet; the UI keeps the verification panel open. */
class EmailNotVerifiedException : IllegalStateException("이메일 인증이 필요해요. 인증 메일을 확인해 주세요.")

@Singleton
class AuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs by lazy {
        context.getSharedPreferences("deepoff_auth_prefs_v6", Context.MODE_PRIVATE)
    }

    private val firebaseAuth: FirebaseAuth? = runCatching {
        FirebaseAuth.getInstance().apply { setLanguageCode("ko") }
    }.getOrNull()

    private var emailVerificationCooldownUntilMs: Long = prefs.getLong(KEY_EMAIL_VERIFICATION_COOLDOWN_UNTIL, 0L)

    private val _currentUserFlow = MutableStateFlow<AuthUser?>(null)
    val currentUserFlow: StateFlow<AuthUser?> = _currentUserFlow.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        _currentUserFlow.value = user?.takeIf { it.isEmailVerified }?.toAuthUser()
    }

    init {
        val keepLoggedIn = isKeepLoggedInEnabled()
        val existing = firebaseAuth?.currentUser
        if (existing != null && !keepLoggedIn) {
            runCatching { firebaseAuth?.signOut() }
            _currentUserFlow.value = null
        } else {
            _currentUserFlow.value = existing?.takeIf { it.isEmailVerified }?.toAuthUser()
        }
        firebaseAuth?.addAuthStateListener(authStateListener)
    }

    fun isAvailable(): Boolean = firebaseAuth != null

    fun currentUser(): AuthUser? = _currentUserFlow.value

    fun isKeepLoggedInEnabled(): Boolean = prefs.getBoolean(KEY_KEEP_LOGGED_IN, true)

    fun setKeepLoggedInEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_LOGGED_IN, enabled).apply()
    }

    fun getSavedLoginId(): String {
        val saved = prefs.getString(KEY_SAVED_LOGIN_ID, "").orEmpty()
        if (saved.contains("@")) return saved
        return prefs.getString("id_email_${saved.trim().lowercase(Locale.US)}", null)
            ?.takeIf(AuthInputValidation::isValidEmail)
            ?: saved
    }

    suspend fun signInWithEmail(
        emailAddress: String,
        password: String,
        keepLoggedIn: Boolean,
    ): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았어요."))
        val email = AuthInputValidation.normalizeEmailLoginAddress(emailAddress)
        if (email == null || password.isBlank()) {
            return Result.failure(IllegalArgumentException("이메일 주소와 비밀번호를 입력해 주세요."))
        }
        return runCatching {
            setKeepLoggedInEnabled(keepLoggedIn)
            val result = auth.signInWithEmailAndPassword(email, password).await()
            val user = result.user ?: throw IllegalStateException("로그인 사용자 정보를 불러올 수 없어요.")
            if (!user.isEmailVerified) {
                val remainingMs = emailVerificationCooldownUntilMs - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    user.sendEmailVerification().await()
                    emailVerificationCooldownUntilMs = System.currentTimeMillis() + EMAIL_VERIFICATION_COOLDOWN_MS
                    prefs.edit().putLong(KEY_EMAIL_VERIFICATION_COOLDOWN_UNTIL, emailVerificationCooldownUntilMs).apply()
                }
                _currentUserFlow.value = null
                throw EmailNotVerifiedException()
            }
            if (keepLoggedIn) prefs.edit().putString(KEY_SAVED_LOGIN_ID, email).apply()
            user.toAuthUser().also { _currentUserFlow.value = it }
        }.recoverCatching { throw mapAuthException(it) }
    }

    /** Firebase sends the verification link; no profile or username write occurs before verification. */
    suspend fun requestEmailVerificationSignUp(
        loginId: String,
        email: String,
        password: String,
        keepLoggedIn: Boolean,
    ): Result<String> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았어요."))
        val normId = normalizeLoginId(loginId)
        val trimmedEmail = email.trim().lowercase(Locale.US)
        if (normId.length !in 4..16 || !normId.all { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }) {
            return Result.failure(IllegalArgumentException("사용자 이름은 영문 소문자·숫자·_·- 조합 4~16자로 입력해 주세요."))
        }
        if (!AuthInputValidation.isValidEmail(trimmedEmail)) {
            return Result.failure(IllegalArgumentException("올바른 이메일 주소를 입력해 주세요."))
        }
        if (!AuthInputValidation.isValidNewPassword(password)) {
            return Result.failure(IllegalArgumentException("비밀번호는 8자 이상이어야 해요."))
        }

        val firestore = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
            ?: return Result.failure(IllegalStateException("Firebase 데이터베이스를 초기화할 수 없어요."))

        return runCatching {
            // Courtesy pre-check only; the real claim is made by the first profile write after verification.
            val ownership = runCatching { lookupUsernameOwnership(firestore, normId, myUid = null) }
                .getOrElse { error ->
                    throw IllegalStateException("사용자 이름을 확인할 수 없어요. 잠시 뒤 다시 시도해 주세요.", error)
                }
            if (!UsernameClaimPolicy.isAvailableForSignUp(ownership)) {
                throw IllegalArgumentException("이미 사용 중인 사용자 이름이에요. 다른 이름을 입력해 주세요.")
            }

            setKeepLoggedInEnabled(keepLoggedIn)
            val user = try {
                val created = auth.createUserWithEmailAndPassword(trimmedEmail, password).await()
                created.user ?: throw IllegalStateException("계정 생성에 실패했어요.")
            } catch (e: FirebaseAuthUserCollisionException) {
                val signed = auth.signInWithEmailAndPassword(trimmedEmail, password).await()
                val existing = signed.user ?: throw e
                if (existing.isEmailVerified) {
                    throw IllegalStateException("이미 가입된 이메일이에요. 로그인해 주세요.")
                }
                existing
            }

            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(normId).build()).await()
            user.sendEmailVerification().await()
            emailVerificationCooldownUntilMs = System.currentTimeMillis() + EMAIL_VERIFICATION_COOLDOWN_MS
            prefs.edit().putLong(KEY_EMAIL_VERIFICATION_COOLDOWN_UNTIL, emailVerificationCooldownUntilMs).apply()
            if (isKeepLoggedInEnabled()) prefs.edit().putString(KEY_SAVED_LOGIN_ID, trimmedEmail).apply()
            "인증 메일을 보냈어요. 메일함에서 인증 링크를 누른 뒤 [인증 확인]을 눌러 주세요."
        }.recoverCatching { throw mapAuthException(it) }
    }

    /** Refreshes Firebase Auth state after the user opens the verification link. */
    suspend fun confirmEmailVerificationAndFinish(keepLoggedIn: Boolean): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았어요."))
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("먼저 회원가입 또는 로그인을 해 주세요."))
        return runCatching {
            user.reload().await()
            val refreshed = auth.currentUser ?: throw IllegalStateException("사용자 정보를 불러올 수 없어요.")
            if (!refreshed.isEmailVerified) {
                throw IllegalStateException("인증 메일을 확인해 주세요. 메일함이나 스팸함의 인증 링크를 누른 뒤 다시 확인해 주세요.")
            }
            refreshed.getIdToken(true).await()
            setKeepLoggedInEnabled(keepLoggedIn)
            if (keepLoggedIn) prefs.edit().putString(KEY_SAVED_LOGIN_ID, refreshed.email.orEmpty()).apply()
            refreshed.toAuthUser().also { _currentUserFlow.value = it }
        }.recoverCatching { throw mapAuthException(it) }
    }

    fun hasUnverifiedEmailUser(): Boolean =
        firebaseAuth?.currentUser?.let { !it.isEmailVerified } == true

    suspend fun resendEmailVerification(): Result<String> {
        val user = firebaseAuth?.currentUser
            ?: return Result.failure(IllegalStateException("인증 대기 중인 계정이 없어요."))
        if (user.isEmailVerified) return Result.failure(IllegalStateException("이미 이메일 인증이 완료됐어요."))
        val remainingMs = emailVerificationCooldownUntilMs - System.currentTimeMillis()
        if (remainingMs > 0L) {
            val seconds = (remainingMs + 999L) / 1_000L
            return Result.failure(IllegalStateException("인증 메일 재전송은 ${seconds}초 뒤에 할 수 있어요."))
        }
        return runCatching {
            user.sendEmailVerification().await()
            emailVerificationCooldownUntilMs = System.currentTimeMillis() + EMAIL_VERIFICATION_COOLDOWN_MS
            prefs.edit().putLong(KEY_EMAIL_VERIFICATION_COOLDOWN_UNTIL, emailVerificationCooldownUntilMs).apply()
            "인증 메일을 다시 보냈어요. 메일함을 확인해 주세요."
        }.recoverCatching { throw mapAuthException(it) }
    }

    suspend fun sendPasswordReset(emailAddress: String): Result<String> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았어요."))
        return runCatching {
            val email = emailAddress.trim().lowercase(Locale.US)
            if (!AuthInputValidation.isValidEmail(email)) {
                throw IllegalArgumentException("가입 시 사용한 이메일 주소를 입력해 주세요.")
            }
            auth.sendPasswordResetEmail(email).await()
            "비밀번호 재설정 메일을 $email 로 보냈어요."
        }.recoverCatching { throw mapAuthException(it) }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val auth = firebaseAuth
            ?: return@withContext Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았어요."))
        if (currentPassword.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("현재 비밀번호를 입력해 주세요."))
        }
        if (!AuthInputValidation.isValidNewPassword(newPassword)) {
            return@withContext Result.failure(IllegalArgumentException("새 비밀번호는 8자 이상이어야 해요."))
        }
        val user = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("로그인이 필요해요."))
        val hasPasswordProvider = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        if (!hasPasswordProvider) {
            return@withContext Result.failure(IllegalStateException("구글 로그인 계정은 비밀번호를 변경할 수 없어요."))
        }
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("계정 이메일 정보를 불러올 수 없어요."))

        runCatching {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
            Unit
        }.recoverCatching { err ->
            if (err is FirebaseAuthInvalidCredentialsException) {
                throw IllegalArgumentException("현재 비밀번호가 일치하지 않아요.", err)
            }
            throw mapAuthException(err)
        }
    }

    suspend fun signInWithGoogle(
        activityContext: Context,
        webClientId: String = "",
        keepLoggedIn: Boolean = true,
    ): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았어요."))
        val resolvedClientId = resolveWebClientId(webClientId)
        if (resolvedClientId.isBlank()) {
            return Result.failure(
                IllegalStateException("Firebase 콘솔에서 Google 로그인을 활성화한 뒤 앱을 다시 빌드해 주세요."),
            )
        }
        return runCatching {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(resolvedClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activityContext,
            )
            val credential = response.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                throw IllegalStateException("지원하지 않는 Google 자격 증명 형식이에요.")
            }
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(
                googleIdTokenCredential.idToken,
                null,
            )
            setKeepLoggedInEnabled(keepLoggedIn)
            val result = auth.signInWithCredential(firebaseCredential).await()
            val user = result.user ?: throw IllegalStateException("Google 로그인 사용자 정보를 불러올 수 없어요.")
            user.toAuthUser().also { _currentUserFlow.value = it }
        }.recoverCatching { throw mapAuthException(it) }
    }

    suspend fun updateDisplayName(newNickname: String): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았어요."))
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("로그인이 필요해요."))
        val cleanNickname = newNickname.trim().take(24)
        if (cleanNickname.isBlank()) {
            return Result.failure(IllegalArgumentException("닉네임을 입력해 주세요."))
        }
        return runCatching {
            val profileUpdate = UserProfileChangeRequest.Builder()
                .setDisplayName(cleanNickname)
                .build()
            user.updateProfile(profileUpdate).await()
            val updated = AuthUser(
                uid = user.uid,
                email = user.email.orEmpty(),
                displayName = cleanNickname,
                isEmailVerified = user.isEmailVerified,
            )
            _currentUserFlow.value = updated
            updated
        }.recoverCatching { throw mapAuthException(it) }
    }

    fun signOut() {
        runCatching { firebaseAuth?.signOut() }
        _currentUserFlow.value = null
    }

    private fun normalizeLoginId(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(" ", "")

    private fun resolveWebClientId(explicitClientId: String): String {
        val trimmed = explicitClientId.trim()
        if (trimmed.isNotBlank()) return trimmed
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName,
        )
        if (resId == 0) return ""
        return runCatching { context.getString(resId).trim() }.getOrDefault("")
    }

    private fun FirebaseUser.toAuthUser(): AuthUser {
        val fallbackName = email?.substringBefore("@")?.trim()?.takeIf { it.isNotBlank() } ?: "딥오프 사용자"
        val resolvedName = displayName?.trim()?.takeIf { it.isNotBlank() } ?: fallbackName
        return AuthUser(
            uid = uid,
            email = email.orEmpty(),
            displayName = resolvedName,
            isEmailVerified = isEmailVerified,
        )
    }

    private fun mapAuthException(error: Throwable): Throwable {
        if (error is EmailNotVerifiedException) return error
        val message = when (error) {
            is GetCredentialCancellationException -> "Google 로그인이 취소되었어요."
            is NoCredentialException -> "기기에 연결된 Google 계정을 찾을 수 없어요."
            is FirebaseAuthWeakPasswordException -> "비밀번호가 너무 약해요. 8자 이상으로 설정해 주세요."
            is FirebaseAuthInvalidCredentialsException -> "아이디(이메일) 또는 비밀번호가 올바르지 않아요."
            is FirebaseAuthInvalidUserException -> "등록되지 않은 계정이거나 비활성화된 계정이에요."
            is FirebaseAuthUserCollisionException -> "이미 가입된 이메일 주소예요."
            is FirebaseNetworkException -> "네트워크 연결을 확인해 주세요."
            else -> error.message?.takeIf { it.isNotBlank() } ?: "인증 처리 중 오류가 발생했어요."
        }
        return IllegalStateException(message, error)
    }

    companion object {
        private const val KEY_KEEP_LOGGED_IN = "keep_logged_in"
        private const val KEY_SAVED_LOGIN_ID = "saved_login_id"
        private const val KEY_EMAIL_VERIFICATION_COOLDOWN_UNTIL = "email_verification_cooldown_until"
        private const val EMAIL_VERIFICATION_COOLDOWN_MS = 60_000L
    }
}
