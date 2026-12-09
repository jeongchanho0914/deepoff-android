package pony.tothemoon.focusguard.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import pony.tothemoon.focusguard.auth.AuthInputValidation
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AuthGateScreen(
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    emailVerificationSent: Boolean,
    verificationMailSent: Boolean,
    initialLoginId: String,
    initialKeepLoggedIn: Boolean,
    onGoogleSignIn: (keepLoggedIn: Boolean) -> Unit,
    onSignIn: (identifier: String, password: String, keepLoggedIn: Boolean) -> Unit,
    onRequestEmailVerification: (loginId: String, email: String, password: String, keepLoggedIn: Boolean) -> Unit,
    onResendEmailVerification: () -> Unit,
    onConfirmEmailVerification: (keepLoggedIn: Boolean) -> Unit,
    onCancelEmailVerification: () -> Unit,
    onPasswordReset: (identifierOrEmail: String) -> Unit,
    onClearError: () -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    var isSignUpMode by rememberSaveable { mutableStateOf(false) }
    var loginId by rememberSaveable { mutableStateOf(initialLoginId) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordConfirm by remember { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var keepLoggedIn by rememberSaveable { mutableStateOf(initialKeepLoggedIn) }
    var localValidationError by remember { mutableStateOf<String?>(null) }
    var resendCooldownUntilMs by rememberSaveable { mutableLongStateOf(0L) }
    var resendCooldownSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(resendCooldownUntilMs) {
        while (true) {
            val remaining = ((resendCooldownUntilMs - System.currentTimeMillis() + 999L) / 1_000L)
                .coerceAtLeast(0L)
            resendCooldownSeconds = remaining.toInt()
            if (remaining == 0L) break
            delay(1_000L)
        }
    }

    LaunchedEffect(emailVerificationSent, verificationMailSent) {
        if (emailVerificationSent && verificationMailSent && resendCooldownUntilMs == 0L) {
            resendCooldownUntilMs = System.currentTimeMillis() + EMAIL_RESEND_COOLDOWN_MS
        } else if (!emailVerificationSent) {
            resendCooldownUntilMs = 0L
        }
    }

    val activeError = errorMessage?.takeIf { it.isNotBlank() } ?: localValidationError

    fun submitLogin() {
        focusManager.clearFocus()
        val emailLoginAddress = AuthInputValidation.normalizeEmailLoginAddress(loginId)
        if (emailLoginAddress == null) {
            localValidationError = "가입 시 사용한 이메일 주소를 입력해 주세요."
            return
        }
        if (password.isBlank()) {
            localValidationError = "비밀번호를 입력해 주세요."
            return
        }
        localValidationError = null
        onSignIn(emailLoginAddress, password, keepLoggedIn)
    }

    fun submitRequestEmailVerification() {
        focusManager.clearFocus()
        val idTrim = loginId.trim()
        val emailTrim = email.trim()
        if (idTrim.length !in 4..16 || !idTrim.all { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }) {
            localValidationError = "사용자 이름은 영문 소문자·숫자·_·- 조합 4~16자로 입력해 주세요."
            return
        }
        if (!AuthInputValidation.isValidEmail(emailTrim)) {
            localValidationError = "올바른 이메일 주소를 입력해 주세요."
            return
        }
        if (!AuthInputValidation.isValidNewPassword(password)) {
            localValidationError = "비밀번호는 8자 이상 입력해 주세요."
            return
        }
        if (password != passwordConfirm) {
            localValidationError = "비밀번호 확인이 일치하지 않아요."
            return
        }
        localValidationError = null
        resendCooldownUntilMs = System.currentTimeMillis() + EMAIL_RESEND_COOLDOWN_MS
        onRequestEmailVerification(idTrim, emailTrim, password, keepLoggedIn)
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedContainerColor = palette.surfaceElevated,
        unfocusedContainerColor = palette.surfaceElevated,
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = Color.Transparent,
        cursorColor = palette.accent,
        focusedPlaceholderColor = palette.textTertiary,
        unfocusedPlaceholderColor = palette.textTertiary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding(),
    ) {
        // 상단 고정 정렬(Arrangement.Top) → 폼이 펼쳐져도 상단 DeepOff 헤더 위치 절대 흔들리지 않음!
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Spacer(modifier = Modifier.height(36.dp))

            // DeepOff wordmark (위치 고정)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
                Text(
                    text = "DeepOff",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            AnimatedContent(
                targetState = isSignUpMode,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "auth_title",
            ) { signUp ->
                Text(
                    text = if (signUp) "처음 오셨네요, 환영해요" else "다시 오셨네요",
                    color = palette.textPrimary,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Error banner
            AnimatedVisibility(
                visible = !activeError.isNullOrBlank(),
                enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.85f, stiffness = 420f)),
                exit = fadeOut(tween(140)) + shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 460f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.dangerSoft)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activeError.orEmpty(),
                        color = palette.danger,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            localValidationError = null
                            onClearError()
                        },
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "닫기",
                            tint = palette.danger,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !infoMessage.isNullOrBlank(),
                enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.85f, stiffness = 420f)),
                exit = fadeOut(tween(140)) + shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 460f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accentSoft)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = infoMessage.orEmpty(),
                        color = palette.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp,
                    )
                }
            }

            // Main Form Card with smooth size animation
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 부드러운 슬라이딩 [로그인 | 회원가입] 세그먼트
                SlidingLiquidSegmentedControl(
                    items = listOf("로그인", "회원가입"),
                    selectedIndex = if (isSignUpMode) 1 else 0,
                    onSelect = { idx ->
                        if (!isLoading) {
                            isSignUpMode = (idx == 1)
                            loginId = if (idx == 1) "" else initialLoginId
                            email = ""
                            password = ""
                            passwordConfirm = ""
                            localValidationError = null
                            onClearError()
                        }
                    },
                )

                // 로그인은 이메일, 가입 시에는 고유한 공개 사용자 이름을 받습니다.
                OutlinedTextField(
                    value = loginId,
                    onValueChange = {
                        loginId = if (isSignUpMode) {
                            it.lowercase(Locale.US).filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-' }.take(16)
                        } else {
                            it.take(254)
                        }
                        localValidationError = null
                        onClearError()
                    },
                    enabled = !isLoading && AuthInputValidation.canEditLoginCredentials(isSignUpMode, emailVerificationSent),
                    singleLine = true,
                    placeholder = {
                        Text(if (isSignUpMode) "사용자 이름 (영문·숫자·_·- 4~16자)" else "이메일 주소")
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isSignUpMode) KeyboardType.Ascii else KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                // 비밀번호
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        localValidationError = null
                        onClearError()
                    },
                    enabled = !isLoading && AuthInputValidation.canEditLoginCredentials(isSignUpMode, emailVerificationSent),
                    singleLine = true,
                    placeholder = { Text(if (isSignUpMode) "비밀번호 (8자 이상)" else "비밀번호") },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "비밀번호 표시",
                                tint = palette.textSecondary,
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isSignUpMode) ImeAction.Next else ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        onDone = { if (!isSignUpMode) submitLogin() },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                // 회원가입 입력과 Firebase 이메일 인증 링크 확인
                AnimatedVisibility(
                    visible = isSignUpMode,
                    enter = expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ) + fadeIn(tween(200)),
                    exit = shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    ) + fadeOut(tween(150)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = passwordConfirm,
                            onValueChange = {
                                passwordConfirm = it
                                localValidationError = null
                                onClearError()
                            },
                            enabled = !isLoading && !emailVerificationSent,
                            singleLine = true,
                            placeholder = { Text("비밀번호 확인") },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            shape = RoundedCornerShape(12.dp),
                            colors = textFieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                localValidationError = null
                                onClearError()
                            },
                            enabled = !isLoading && !emailVerificationSent,
                            singleLine = true,
                            placeholder = { Text("이메일 주소") },
                            shape = RoundedCornerShape(12.dp),
                            colors = textFieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = emailVerificationSent,
                    enter = expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy)) + fadeIn(tween(180)),
                    exit = shrinkVertically() + fadeOut(tween(140)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = AuthInputValidation.verificationPanelMessage(verificationMailSent),
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    resendCooldownUntilMs = System.currentTimeMillis() + EMAIL_RESEND_COOLDOWN_MS
                                    onResendEmailVerification()
                                },
                                enabled = AuthInputValidation.canSendVerificationMail(
                                    mailSent = verificationMailSent,
                                    cooldownSeconds = resendCooldownSeconds,
                                    isLoading = isLoading,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(AuthInputValidation.resendButtonLabel(verificationMailSent, resendCooldownSeconds))
                            }
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onConfirmEmailVerification(keepLoggedIn)
                                },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("인증 확인")
                            }
                        }
                        TextButton(
                            onClick = {
                                onCancelEmailVerification()
                                isSignUpMode = false
                                loginId = ""
                                email = ""
                                password = ""
                                passwordConfirm = ""
                                resendCooldownUntilMs = 0L
                                resendCooldownSeconds = 0
                                localValidationError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("인증 취소 · 다른 계정으로 로그인")
                        }
                    }
                }

                // 로그인 저장 + (로그인 시) 비밀번호 찾기
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { keepLoggedIn = !keepLoggedIn }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (keepLoggedIn) palette.accent else palette.surfaceElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (keepLoggedIn) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = palette.onAccent,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                        Text(
                            text = "로그인 저장",
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    AnimatedVisibility(
                        visible = !isSignUpMode,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140)),
                    ) {
                        TextButton(
                            onClick = {
                                localValidationError = null
                                onPasswordReset(loginId.trim())
                            },
                            enabled = !isLoading,
                        ) {
                            Text(
                                text = "비밀번호 찾기",
                                color = palette.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                // Primary CTA
                Button(
                    onClick = {
                        if (isSignUpMode) submitRequestEmailVerification() else submitLogin()
                    },
                    enabled = !isLoading && (!isSignUpMode || !emailVerificationSent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                        disabledContainerColor = palette.surfaceElevated,
                        disabledContentColor = palette.textTertiary,
                    ),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = palette.onAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        val ctaText = if (!isSignUpMode) "로그인" else "인증 메일 보내기"
                        AnimatedContent(
                            targetState = ctaText,
                            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                            label = "auth_cta",
                        ) { txt ->
                            Text(
                                text = txt,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    thickness = 0.5.dp,
                    color = palette.divider,
                )
                Text(
                    text = "또는",
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    thickness = 0.5.dp,
                    color = palette.divider,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Google Sign-In button at BOTTOM
            Button(
                onClick = {
                    localValidationError = null
                    onClearError()
                    onGoogleSignIn(keepLoggedIn)
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.surface,
                    contentColor = palette.textPrimary,
                    disabledContainerColor = palette.surface.copy(alpha = 0.6f),
                    disabledContentColor = palette.textTertiary,
                ),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "G",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Google로 계속하기",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}

private const val EMAIL_RESEND_COOLDOWN_MS = 60_000L
