package pony.tothemoon.focusguard.ui.screens.model

/**
 * The beta terms on the last onboarding step. The APK is downloaded from a public web page, so the
 * terms say what happens to data and where to ask, nothing about who may install it.
 */
object OnboardingTerms {
    const val ISSUES_URL = "https://github.com/jeongchanho0914/deepoff-android/issues"

    const val TITLE = "DeepOff 베타 이용 약관"
    const val SUBTITLE = "누구나 내려받아 쓸 수 있는 무료 베타예요"
    val POINTS = listOf(
        "개인 정보와 사용 기록은 이 기기 안에만 저장해요.",
        "친구 기능을 쓸 때 필요한 정보만 서버에 올려요.",
        "아직 베타라 오류가 있을 수 있어요.",
        "궁금한 점이나 오류는 GitHub Issues로 알려 주세요.",
    )
    const val CONTACT = ISSUES_URL
    const val CONSENT = "위 베타 이용 약관에 동의해요 (필수)"
}
