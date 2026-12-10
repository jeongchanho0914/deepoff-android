package pony.tothemoon.focusguard.release

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.focusguard.ui.screens.model.OnboardingTerms
import pony.tothemoon.focusguard.ui.screens.model.PrivacyCopy
import java.io.File

/** docs/specs/privacy-perms.feature, sections C and D. Gradle runs unit tests in the module folder (app/). */
class PrivacyPermsTest {
    private val removed = listOf("CAMERA", "REORDER_TASKS")
    private val libraryMerged = setOf("ACCESS_NETWORK_STATE", "WAKE_LOCK")

    private fun repo(path: String) = File("..", path)
    private fun text(path: String): String = repo(path).also { assertTrue("missing $path", it.isFile) }.readText()

    private fun manifestTags(tagName: String): List<String> =
        Regex("<$tagName\\b[^>]*>", RegexOption.DOT_MATCHES_ALL).findAll(text("app/src/main/AndroidManifest.xml"))
            .map { it.value }.toList()

    private fun declaredPermissions(): Set<String> =
        manifestTags("uses-permission")
            .filterNot { it.contains("tools:node=\"remove\"") }
            .map { Regex("android:name=\"android\\.permission\\.([A-Z_]+)\"").find(it)!!.groupValues[1] }
            .toSet()

    private fun docTablePermissions(): Set<String> =
        text("docs/PERMISSIONS.md").lines()
            .filter { it.startsWith("| `") }
            .map { it.substringAfter("| `").substringBefore("`") }
            .toSet()

    @Test
    fun `병합 매니페스트에서 CAMERA와 REORDER_TASKS가 빠진다`() {
        val tags = manifestTags("uses-permission")
        for (name in removed) {
            val mine = tags.filter { it.contains("android.permission.$name\"") }
            assertTrue("$name must be listed with tools:node=remove so a library cannot add it back", mine.isNotEmpty())
            assertTrue("$name must not be declared: $mine", mine.all { it.contains("tools:node=\"remove\"") })
        }
        val features = manifestTags("uses-feature").filter { it.contains("android.hardware.camera") }
        assertTrue("camera feature must not be declared", features.all { it.contains("tools:node=\"remove\"") })
    }

    @Test
    fun `카메라와 스캐너 의존성과 호출이 코드에 없다`() {
        val gradle = text("app/build.gradle.kts")
        assertFalse(gradle.contains("zxing"))
        assertFalse(gradle.contains("journeyapps"))
        val hits = File("src/main").walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java", "xml") && it.name != "AndroidManifest.xml" }
            .flatMap { f ->
                f.readLines().withIndex()
                    .filter { (_, l) -> listOf("moveTaskToFront", "com.journeyapps", "com.google.zxing", "IntentIntegrator", "ScanOptions").any(l::contains) }
                    .map { (i, l) -> "${f.path}:${i + 1}: ${l.trim()}" }
            }.toList()
        assertEquals(emptyList<String>(), hits)
    }

    @Test
    fun `권한 문서의 목록은 매니페스트와 같다`() {
        val doc = docTablePermissions()
        assertTrue("manifest permissions missing in doc: ${declaredPermissions() - doc}", doc.containsAll(declaredPermissions()))
        assertEquals("doc lists permissions the app no longer asks for", emptySet<String>(), doc - declaredPermissions() - libraryMerged)
        val prose = text("docs/PERMISSIONS.md")
        for (name in removed) {
            assertFalse("$name is still in the permission table", name in doc)
            assertTrue("$name removal must be explained", prose.contains(name))
        }
    }

    @Test
    fun `온보딩 약관은 친구가 있을 때만 올리는 항목을 그대로 말한다`() {
        // The operator's wording, pinned: every other check compares surfaces with this constant.
        assertEquals("친구가 있을 때만 닉네임·캐릭터·집중 시간·잠금 상태", PrivacyCopy.UPLOAD_PHRASE)
        val upload = OnboardingTerms.POINTS[1]
        assertTrue(upload, upload.contains(PrivacyCopy.UPLOAD_PHRASE))
        assertTrue(upload, upload.contains("서버에 올려요"))
        assertTrue(upload, upload.contains("휴대폰 사용 시간") && upload.contains("올리지 않아요"))
        assertFalse(upload, upload.contains("집중·사용 시간"))
        assertFalse(upload, upload.contains("어떤 종류의 앱"))
    }

    @Test
    fun `친구 화면 안내와 소개 페이지와 문서는 같은 말을 한다`() {
        assertTrue(PrivacyCopy.FRIENDS_CAPTION, PrivacyCopy.FRIENDS_CAPTION.contains(PrivacyCopy.UPLOAD_PHRASE))
        assertTrue(
            "FriendsScreens must show PrivacyCopy.FRIENDS_CAPTION",
            File("src/main/java/pony/tothemoon/focusguard/ui/screens/FriendsScreens.kt").readText().contains("PrivacyCopy.FRIENDS_CAPTION"),
        )
        for (path in listOf("site/index.html", "README.md", "docs/SECURITY-NOTES.md", "docs/PERMISSIONS.md")) {
            assertTrue("$path must say: ${PrivacyCopy.UPLOAD_PHRASE}", text(path).contains(PrivacyCopy.UPLOAD_PHRASE))
        }
        val stale = listOf("집중·사용 시간", "사용 시간 합계", "활동 범주", "종류의 앱", "SNS·영상·게임")
        val files = listOf("site/index.html", "README.md") + File("../docs").listFiles { f -> f.isFile && f.extension == "md" }!!.map { "docs/${it.name}" } +
            File("src/main").walkTopDown().filter { it.isFile && it.extension == "kt" }.map { it.path.removePrefix("src/main/").let { p -> "app/src/main/$p" } }
        val hits = files.flatMap { p ->
            text(p).lines().withIndex().filter { (_, l) -> stale.any(l::contains) }.map { (i, l) -> "$p:${i + 1}: ${l.trim().take(80)}" }
        }
        assertEquals(emptyList<String>(), hits)
    }

    @Test
    fun `친구에게 보이는 것과 연속 일수와 아이디를 빠뜨리지 않고 말한다`() {
        // Friends see more than the focus time (name, character, lock status), so "only focus time" is wrong.
        val understated = listOf("집중 시간만 보", "집중한 시간만 보")
        val surfaces = listOf("site/index.html", "README.md", "app/src/main/java/pony/tothemoon/focusguard/ui/screens/FriendsScreens.kt")
        val hits = surfaces.flatMap { p -> text(p).lines().filter { l -> understated.any(l::contains) }.map { "$p: ${it.trim().take(80)}" } }
        assertEquals(emptyList<String>(), hits)
        for (copy in listOf(OnboardingTerms.POINTS[1], PrivacyCopy.FRIENDS_CAPTION, text("README.md"), text("site/index.html"))) {
            assertTrue("streak days are uploaded: $copy", copy.contains("연속 일수"))
        }
        assertTrue(PrivacyCopy.SIGN_IN_PHRASE, PrivacyCopy.SIGN_IN_PHRASE.contains("아이디"))
        // The icon lookups for blocked sites leave the phone too, so the notes must not claim Firebase is everything.
        val notes = text("docs/SECURITY-NOTES.md")
        assertTrue(notes.contains("파비콘") && notes.contains("DuckDuckGo"))
    }
}
