package pony.tothemoon.focusguard.ui.screens.model

/** What leaves the phone, in one place. App copy, the landing page and the docs must say the same thing. */
object PrivacyCopy {
    /** The exact wording every surface repeats. */
    const val UPLOAD_PHRASE = "친구가 있을 때만 닉네임·캐릭터·집중 시간·잠금 상태"

    /** Signing in registers the friend-search entry; it carries no activity. */
    const val SIGN_IN_PHRASE =
        "로그인하면 친구 기능에서 찾을 수 있게 닉네임·아이디·친구 코드(직접 고른 캐릭터·사진 포함)를 서버에 등록해요"

    /** Streak days are counted from focus time and go with it. */
    const val UPLOAD_SENTENCE = "${UPLOAD_PHRASE}(연속 일수 포함)를"

    const val FRIENDS_CAPTION = "$UPLOAD_SENTENCE 올려요. 앱 이름과 휴대폰 사용 시간은 올리지 않아요."

    /** What a friend sees on their screen. */
    const val FRIENDS_SEE = "친구에게는 닉네임·캐릭터·집중 시간·잠금 상태·연속 일수만 보여요"
}
