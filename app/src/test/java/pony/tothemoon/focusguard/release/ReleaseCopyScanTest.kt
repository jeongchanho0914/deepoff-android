package pony.tothemoon.focusguard.release

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The APK is public now (a web download page): no copy may say it is for one school or forbid sharing it. */
class ReleaseCopyScanTest {
    companion object {
        /** Words of the old school-only, no-distribution terms. Kept only in this test file. */
        val FORBIDDEN = listOf("마이스터", "대덕", "학생 전용", "외부 배포", "제재 조치", "Rea를 통해")
        private val TEXT_EXT = setOf("kt", "kts", "xml", "html", "js", "mjs", "css", "md", "json", "feature", "txt", "properties")
    }

    @Test
    fun `앱과 사이트와 문서 어디에도 학교 전용이나 배포 금지 문구가 남지 않는다`() {
        // Gradle runs unit tests in the module folder (app/).
        val app = File("src/main")
        val root = File("..")
        assertTrue("run from the app module: ${File(".").absolutePath}", app.isDirectory)
        val roots = listOf(app, File("src/debug"), File("src/release"), File(root, "site"), File(root, "docs"), File(root, "README.md"))
        val hits = roots.flatMap { r ->
            r.walkTopDown()
                .onEnter { it.name != "node_modules" && it.name != "build" && it.name != "licenses" }
                .filter { it.isFile && it.extension in TEXT_EXT }
                .flatMap { f ->
                    f.readLines().withIndex().filter { (_, line) -> FORBIDDEN.any { line.contains(it) } }
                        .map { (i, line) -> "${f.path}:${i + 1}: ${line.trim().take(80)}" }
                }.toList()
        }
        assertEquals("forbidden copy found:\n" + hits.joinToString("\n"), emptyList<String>(), hits)
        assertTrue(File(root, "site/index.html").isFile)
    }
}
