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
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pony.tothemoon.focusguard.BuildConfig
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class AuthUser(
    val uid: String,
    val email: String,
    val displayName: String,
    val isEmailVerified: Boolean,
)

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

    private val firestore: FirebaseFirestore? = runCatching {
        FirebaseFirestore.getInstance()
    }.getOrNull()

    private var pendingVerificationActive: Boolean = false
    private var pendingOtpEmail: String = ""
    private var pendingOtpCode: String = ""
    private var pendingOtpExpiresAtMs: Long = 0L
    private var pendingOtpAttempts: Int = 0
    private var verifiedOtpEmail: String = ""

    private val _currentUserFlow = MutableStateFlow<AuthUser?>(null)
    val currentUserFlow: StateFlow<AuthUser?> = _currentUserFlow.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        if (user != null && pendingVerificationActive && !user.isEmailVerified) {
            _currentUserFlow.value = null
        } else {
            _currentUserFlow.value = user?.toAuthUser()
        }
    }

    init {
        val keepLoggedIn = isKeepLoggedInEnabled()
        val existing = firebaseAuth?.currentUser
        if (existing != null && !keepLoggedIn) {
            runCatching { firebaseAuth?.signOut() }
            _currentUserFlow.value = null
        } else {
            _currentUserFlow.value = existing?.toAuthUser()
        }
        firebaseAuth?.addAuthStateListener(authStateListener)
    }

    fun isAvailable(): Boolean = firebaseAuth != null

    fun currentUser(): AuthUser? = _currentUserFlow.value

    fun isKeepLoggedInEnabled(): Boolean = prefs.getBoolean(KEY_KEEP_LOGGED_IN, true)

    fun setKeepLoggedInEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_LOGGED_IN, enabled).apply()
    }

    fun getSavedLoginId(): String = prefs.getString(KEY_SAVED_LOGIN_ID, "").orEmpty()

    private fun saveIdEmailMappingLocally(loginId: String, email: String) {
        val norm = normalizeLoginId(loginId)
        if (norm.isNotBlank() && email.contains("@")) {
            prefs.edit()
                .putString("id_email_$norm", email.trim().lowercase(Locale.US))
                .putString(KEY_SAVED_LOGIN_ID, norm)
                .apply()
        }
    }

    private suspend fun resolveEmailForIdentifier(rawIdentifier: String): String = withContext(Dispatchers.IO) {
        val trimmed = rawIdentifier.trim()
        if (trimmed.contains("@")) return@withContext trimmed
        val norm = normalizeLoginId(trimmed)
        if (norm.isBlank()) throw IllegalArgumentException("아이디 또는 이메일을 입력해 주세요.")

        // 1. Firestore usernames/{loginId} 조회
        val remoteEmail = runCatching {
            firestore?.collection("usernames")?.document(norm)?.get()?.await()?.getString("email")
        }.getOrNull()?.trim()
        if (!remoteEmail.isNullOrBlank() && remoteEmail.contains("@")) {
            saveIdEmailMappingLocally(norm, remoteEmail)
            return@withContext remoteEmail
        }

        // 2. 로컬 캐시 조회
        val localEmail = prefs.getString("id_email_$norm", null)?.trim()
        if (!localEmail.isNullOrBlank() && localEmail.contains("@")) {
            return@withContext localEmail
        }

        throw IllegalArgumentException("등록되지 않은 아이디입니다. 가입 시 사용한 아이디 또는 이메일을 확인해 주세요.")
    }

    /**
     * Firestore 트랜잭션으로 아이디 중복 여부를 원자적으로 검증하고 예약합니다.
     */
    private suspend fun reserveUsernameAtomically(
        normId: String,
        uid: String,
        email: String,
    ) = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext
        val docRef = db.collection("usernames").document(normId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            if (snap.exists()) {
                val existingUid = snap.getString("uid").orEmpty()
                val existingEmail = snap.getString("email").orEmpty().lowercase(Locale.US)
                if (existingUid.isNotBlank() && existingUid != uid && existingEmail != email) {
                    throw IllegalStateException("이미 사용 중인 아이디입니다.")
                }
            }
            tx.set(
                docRef,
                mapOf(
                    "uid" to uid,
                    "email" to email,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            null
        }.await()
    }

    suspend fun signInWithIdOrEmail(
        identifier: String,
        password: String,
        keepLoggedIn: Boolean,
    ): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        if (identifier.trim().isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("아이디와 비밀번호를 입력해 주세요."))
        }
        return runCatching {
            val resolvedEmail = resolveEmailForIdentifier(identifier)
            pendingVerificationActive = false
            setKeepLoggedInEnabled(keepLoggedIn)
            val result = auth.signInWithEmailAndPassword(resolvedEmail, password).await()
            val user = result.user ?: throw IllegalStateException("로그인 사용자 정보를 불러올 수 없습니다.")
            if (keepLoggedIn) {
                prefs.edit().putString(KEY_SAVED_LOGIN_ID, identifier.trim()).apply()
            }
            user.toAuthUser().also { _currentUserFlow.value = it }
        }.recoverCatching { throw mapAuthException(it) }
    }

    /**
     * 6자리 커스텀 HTML 인증번호 발송 (Google Apps Script 웹앱 호출)
     */
    suspend fun requestEmailOtpCode(loginId: String, email: String): Result<String> = withContext(Dispatchers.IO) {
        val normId = normalizeLoginId(loginId)
        val trimmedEmail = email.trim().lowercase(Locale.US)
        if (normId.length !in 4..16 || !normId.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            return@withContext Result.failure(IllegalArgumentException("아이디는 영문·숫자·_·- 조합 4~16자로 입력해 주세요."))
        }
        if (trimmedEmail.isBlank() || !trimmedEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("올바른 이메일 주소를 입력해 주세요."))
        }
        val endpoint = BuildConfig.EMAIL_OTP_ENDPOINT.trim()
        if (endpoint.isBlank()) {
            return@withContext Result.failure(IllegalStateException("이메일 발송 웹앱 URL이 아직 설정되지 않았습니다."))
        }
        runCatching {
            val existingIdDoc = runCatching {
                firestore?.collection("usernames")?.document(normId)?.get()?.await()
            }.getOrNull()
            if (existingIdDoc != null && existingIdDoc.exists()) {
                val existingEmail = existingIdDoc.getString("email").orEmpty().lowercase(Locale.US)
                if (existingEmail.isNotBlank() && existingEmail != trimmedEmail) {
                    throw IllegalStateException("이미 사용 중인 아이디입니다.")
                }
            }

            val code = String.format(Locale.US, "%06d", SecureRandom().nextInt(1_000_000))
            val payload = JSONObject().apply {
                put("secret", BuildConfig.EMAIL_OTP_SECRET)
                put("to", trimmedEmail)
                put("loginId", normId)
                put("code", code)
            }.toString()

            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            var statusCode: Int
            var responseBody = ""
            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
                statusCode = conn.responseCode
                if (statusCode in listOf(301, 302, 303, 307, 308)) {
                    val redirectLoc = conn.getHeaderField("Location").orEmpty()
                    conn.disconnect()
                    if (redirectLoc.isNotBlank()) {
                        val redirectUrl = URL(URL(endpoint), redirectLoc).toString()
                        val getConn = (URL(redirectUrl).openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            instanceFollowRedirects = true
                            connectTimeout = 15_000
                            readTimeout = 15_000
                        }
                        try {
                            statusCode = getConn.responseCode
                            responseBody = runCatching {
                                val stream = if (statusCode in 200..299) getConn.inputStream else getConn.errorStream
                                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                            }.getOrDefault("")
                        } finally {
                            getConn.disconnect()
                        }
                    }
                } else {
                    responseBody = runCatching {
                        val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
                        stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    }.getOrDefault("")
                }
            } finally {
                conn.disconnect()
            }

            if (statusCode !in 200..299) {
                throw IllegalStateException("인증 메일 발송에 실패했습니다. (HTTP $statusCode)")
            }
            val ok = runCatching { JSONObject(responseBody).optBoolean("ok", true) }.getOrDefault(true)
            if (!ok) {
                val err = runCatching { JSONObject(responseBody).optString("error") }.getOrDefault("")
                throw IllegalStateException("인증 메일 발송 실패: ${err.ifBlank { "서버 오류" }}")
            }

            pendingOtpEmail = trimmedEmail
            pendingOtpCode = code
            pendingOtpExpiresAtMs = System.currentTimeMillis() + 10 * 60_000L
            pendingOtpAttempts = 0
            verifiedOtpEmail = ""
            "인증번호 6자리를 $trimmedEmail 로 보냈습니다. (10분 이내 입력)"
        }.recoverCatching { throw mapAuthException(it) }
    }

    fun verifyEmailOtpCode(email: String, inputCode: String): Result<String> {
        val trimmedEmail = email.trim().lowercase(Locale.US)
        val cleanCode = inputCode.trim()
        if (pendingOtpCode.isBlank() || pendingOtpEmail != trimmedEmail) {
            return Result.failure(IllegalStateException("먼저 해당 이메일로 [인증 요청]을 눌러주세요."))
        }
        if (System.currentTimeMillis() > pendingOtpExpiresAtMs) {
            pendingOtpCode = ""
            pendingOtpEmail = ""
            pendingOtpExpiresAtMs = 0L
            pendingOtpAttempts = 0
            return Result.failure(IllegalStateException("인증번호가 만료되었습니다. [재전송]을 눌러주세요."))
        }
        if (cleanCode != pendingOtpCode) {
            pendingOtpAttempts++
            if (pendingOtpAttempts >= MAX_OTP_ATTEMPTS) {
                pendingOtpCode = ""
                pendingOtpEmail = ""
                pendingOtpExpiresAtMs = 0L
                pendingOtpAttempts = 0
                return Result.failure(
                    IllegalStateException("인증번호 입력 횟수(${MAX_OTP_ATTEMPTS}회)를 초과하여 코드가 무효화되었습니다. [재전송]을 눌러 새 인증번호를 받아주세요."),
                )
            }
            val remaining = MAX_OTP_ATTEMPTS - pendingOtpAttempts
            return Result.failure(IllegalArgumentException("인증번호 6자리가 일치하지 않습니다. (남은 시도 ${remaining}회)"))
        }
        pendingOtpAttempts = 0
        verifiedOtpEmail = trimmedEmail
        return Result.success("이메일 인증이 완료되었습니다. 회원가입을 진행해 주세요.")
    }

    suspend fun completeVerifiedSignUp(
        loginId: String,
        email: String,
        password: String,
        keepLoggedIn: Boolean,
    ): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        val normId = normalizeLoginId(loginId)
        val trimmedEmail = email.trim().lowercase(Locale.US)
        if (verifiedOtpEmail != trimmedEmail) {
            return Result.failure(IllegalStateException("먼저 이메일 인증번호 확인을 완료해 주세요."))
        }
        if (normId.length !in 4..16 || !normId.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            return Result.failure(IllegalArgumentException("아이디는 영문·숫자·_·- 조합 4~16자로 입력해 주세요."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("비밀번호는 6자 이상이어야 합니다."))
        }
        return runCatching {
            val preCheck = withContext(Dispatchers.IO) {
                runCatching { firestore?.collection("usernames")?.document(normId)?.get()?.await() }.getOrNull()
            }
            if (preCheck != null && preCheck.exists()) {
                val existingEmail = preCheck.getString("email").orEmpty().lowercase(Locale.US)
                if (existingEmail.isNotBlank() && existingEmail != trimmedEmail) {
                    throw IllegalStateException("이미 사용 중인 아이디입니다.")
                }
            }
            pendingVerificationActive = false
            val created = auth.createUserWithEmailAndPassword(trimmedEmail, password).await()
            val user = created.user ?: throw IllegalStateException("계정 생성에 실패했습니다.")
            runCatching {
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(normId)
                    .build()
                user.updateProfile(profileUpdate).await()
            }
            saveIdEmailMappingLocally(normId, trimmedEmail)
            runCatching {
                reserveUsernameAtomically(normId, user.uid, trimmedEmail)
            }
            setKeepLoggedInEnabled(keepLoggedIn)
            if (keepLoggedIn) {
                prefs.edit().putString(KEY_SAVED_LOGIN_ID, normId).apply()
            }
            pendingOtpCode = ""
            pendingOtpEmail = ""
            pendingOtpAttempts = 0
            verifiedOtpEmail = ""
            AuthUser(
                uid = user.uid,
                email = trimmedEmail,
                displayName = normId,
                isEmailVerified = true,
            ).also { _currentUserFlow.value = it }
        }.recoverCatching { throw mapAuthException(it) }
    }

    /**
     * 1단계: 아이디/비밀번호/이메일 검증 후 계정 생성 + 실제 인증 메일 발송 (인증 완료 전까지 진입 보류)
     */
    suspend fun requestEmailVerificationSignUp(
        loginId: String,
        email: String,
        password: String,
    ): Result<String> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        val normId = normalizeLoginId(loginId)
        val trimmedEmail = email.trim().lowercase(Locale.US)
        if (normId.length !in 4..16 || !normId.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            return Result.failure(IllegalArgumentException("아이디는 영문·숫자·_·- 조합 4~16자로 입력해 주세요."))
        }
        if (trimmedEmail.isBlank() || !trimmedEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("올바른 이메일 주소를 입력해 주세요."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("비밀번호는 6자 이상이어야 합니다."))
        }

        return runCatching {
            // 기존 아이디 중복 체크 (Firestore 활성 시)
            val existingIdDoc = runCatching {
                firestore?.collection("usernames")?.document(normId)?.get()?.await()
            }.getOrNull()
            if (existingIdDoc != null && existingIdDoc.exists()) {
                val existingEmail = existingIdDoc.getString("email").orEmpty().lowercase(Locale.US)
                if (existingEmail.isNotBlank() && existingEmail != trimmedEmail) {
                    throw IllegalStateException("이미 사용 중인 아이디입니다.")
                }
            }

            pendingVerificationActive = true
            val user = try {
                val created = auth.createUserWithEmailAndPassword(trimmedEmail, password).await()
                created.user ?: throw IllegalStateException("계정 생성에 실패했습니다.")
            } catch (e: FirebaseAuthUserCollisionException) {
                // 이미 인증 대기 중이던 동일 이메일+비밀번호면 재발송 허용
                val signed = auth.signInWithEmailAndPassword(trimmedEmail, password).await()
                val u = signed.user ?: throw e
                if (u.isEmailVerified) {
                    pendingVerificationActive = false
                    throw IllegalStateException("이미 가입이 완료된 이메일입니다. 로그인 탭에서 로그인해 주세요.")
                }
                u
            }

            runCatching {
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(normId)
                    .build()
                user.updateProfile(profileUpdate).await()
            }
            saveIdEmailMappingLocally(normId, trimmedEmail)
            runCatching {
                reserveUsernameAtomically(normId, user.uid, trimmedEmail)
            }

            user.sendEmailVerification().await()
            "인증 메일을 $trimmedEmail 로 보냈습니다. 메일함에서 인증 링크를 누른 뒤 [인증 확인]을 눌러주세요."
        }.recoverCatching {
            if (auth.currentUser == null) pendingVerificationActive = false
            throw mapAuthException(it)
        }
    }

    /**
     * 2단계: 메일 인증 링크 클릭 여부 확인 후 회원가입 완료 처리
     */
    suspend fun confirmEmailVerificationAndFinish(
        loginId: String,
        keepLoggedIn: Boolean,
    ): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("먼저 이메일 [인증 요청]을 눌러주세요."))
        return runCatching {
            user.reload().await()
            val refreshed = auth.currentUser ?: throw IllegalStateException("사용자 정보를 불러올 수 없습니다.")
            if (!refreshed.isEmailVerified) {
                throw IllegalStateException("아직 이메일 인증이 완료되지 않았습니다. 메일함(스팸함 포함)의 인증 링크를 먼저 눌러주세요.")
            }
            pendingVerificationActive = false
            setKeepLoggedInEnabled(keepLoggedIn)
            val normId = normalizeLoginId(loginId).ifBlank { refreshed.displayName.orEmpty() }
            if (normId.isNotBlank() && keepLoggedIn) {
                prefs.edit().putString(KEY_SAVED_LOGIN_ID, normId).apply()
            }
            refreshed.toAuthUser().also { _currentUserFlow.value = it }
        }.recoverCatching { throw mapAuthException(it) }
    }

    suspend fun sendPasswordReset(identifierOrEmail: String): Result<String> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        return runCatching {
            val email = resolveEmailForIdentifier(identifierOrEmail)
            auth.sendPasswordResetEmail(email).await()
            "비밀번호 재설정 메일을 $email 로 발송했습니다."
        }.recoverCatching { throw mapAuthException(it) }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val auth = firebaseAuth
            ?: return@withContext Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        if (currentPassword.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("현재 비밀번호를 입력해 주세요."))
        }
        if (newPassword.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("새 비밀번호는 6자 이상이어야 합니다."))
        }
        val user = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("로그인이 필요합니다."))
        val hasPasswordProvider = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        if (!hasPasswordProvider) {
            return@withContext Result.failure(IllegalStateException("구글 로그인 계정은 비밀번호를 변경할 수 없습니다."))
        }
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("계정 이메일 정보를 불러올 수 없습니다."))

        runCatching {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
            Unit
        }.recoverCatching { err ->
            if (err is FirebaseAuthInvalidCredentialsException) {
                throw IllegalArgumentException("현재 비밀번호가 일치하지 않습니다.", err)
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
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        val resolvedClientId = resolveWebClientId(webClientId)
        if (resolvedClientId.isBlank()) {
            return Result.failure(
                IllegalStateException("Firebase 콘솔에서 Google 로그인을 활성화한 뒤 앱을 다시 빌드해 주세요."),
            )
        }
        return runCatching {
            pendingVerificationActive = false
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
                throw IllegalStateException("지원하지 않는 Google 자격 증명 형식입니다.")
            }
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(
                googleIdTokenCredential.idToken,
                null,
            )
            setKeepLoggedInEnabled(keepLoggedIn)
            val result = auth.signInWithCredential(firebaseCredential).await()
            val user = result.user ?: throw IllegalStateException("Google 로그인 사용자 정보를 불러올 수 없습니다.")
            user.toAuthUser().also { _currentUserFlow.value = it }
        }.recoverCatching { throw mapAuthException(it) }
    }

    suspend fun updateDisplayName(newNickname: String): Result<AuthUser> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase 인증이 초기화되지 않았습니다."))
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("로그인이 필요합니다."))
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
        pendingVerificationActive = false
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
        val message = when (error) {
            is GetCredentialCancellationException -> "Google 로그인이 취소되었습니다."
            is NoCredentialException -> "기기에 연결된 Google 계정을 찾을 수 없습니다."
            is FirebaseAuthWeakPasswordException -> "비밀번호가 너무 약합니다. 6자 이상으로 설정해 주세요."
            is FirebaseAuthInvalidCredentialsException -> "아이디(이메일) 또는 비밀번호가 올바르지 않습니다."
            is FirebaseAuthInvalidUserException -> "등록되지 않은 계정이거나 비활성화된 계정입니다."
            is FirebaseAuthUserCollisionException -> "이미 가입된 이메일 주소입니다."
            is FirebaseNetworkException -> "네트워크 연결을 확인해 주세요."
            else -> error.message?.takeIf { it.isNotBlank() } ?: "인증 처리 중 오류가 발생했습니다."
        }
        return IllegalStateException(message, error)
    }

    companion object {
        private const val KEY_KEEP_LOGGED_IN = "keep_logged_in"
        private const val KEY_SAVED_LOGIN_ID = "saved_login_id"
        private const val MAX_OTP_ATTEMPTS = 5
    }
}
