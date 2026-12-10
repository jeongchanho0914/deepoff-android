package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.focusguard.release.ReleaseCopyScanTest

class OnboardingTermsTest {
    private val visible = listOf(OnboardingTerms.TITLE, OnboardingTerms.SUBTITLE, OnboardingTerms.CONSENT) +
        OnboardingTerms.POINTS + OnboardingTerms.CONTACT

    @Test
    fun `온보딩 약관은 특정 학교 전용이나 배포 금지를 말하지 않는다`() {
        for (text in visible) {
            for (word in ReleaseCopyScanTest.FORBIDDEN) {
                assertTrue("'$word' in '$text'", !text.contains(word))
            }
        }
        assertTrue(OnboardingTerms.CONSENT.isNotBlank())
    }

    @Test
    fun `베타 약관은 기기 저장, 친구 기능 서버, 오류 가능성, 문의처를 알려준다`() {
        val p = OnboardingTerms.POINTS
        assertEquals(4, p.size)
        assertTrue(p[0], p[0].contains("기기 안에"))
        assertTrue(p[1], p[1].contains("친구 기능") && p[1].contains("서버"))
        assertTrue(p[2], p[2].contains("베타") && p[2].contains("오류"))
        assertTrue(p[3], p[3].contains("GitHub Issues"))
        assertEquals("https://github.com/jeongchanho0914/deepoff-android/issues", OnboardingTerms.ISSUES_URL)
        assertTrue(OnboardingTerms.CONTACT.contains(OnboardingTerms.ISSUES_URL))
        // 해요체: every sentence the user reads ends in 요.
        for (line in p + OnboardingTerms.CONSENT + OnboardingTerms.SUBTITLE) {
            assertTrue("not 해요체: $line", line.trimEnd('.', ' ', ')').endsWith("요") || line.endsWith("요 (필수)"))
        }
    }
}
