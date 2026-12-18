package pony.tothemoon.focusguard.ui.screens.model

import java.io.File

/** Reads app sources for the v18 layout checks (Gradle runs unit tests in the app/ folder). */
object V18Source {
    private val root = File("src/main/java/pony/tothemoon")

    fun read(path: String): String {
        val f = File(root, path)
        check(f.isFile) { "missing ${f.absolutePath}" }
        return f.readText()
    }

    /** The text of the top-level function that starts with [signature], up to the next top-level `}`. */
    fun function(path: String, signature: String): String {
        val text = read(path)
        val start = text.indexOf(signature)
        check(start >= 0) { "$signature not found in $path" }
        val end = text.indexOf("\n}\n", start)
        return text.substring(start, if (end < 0) text.length else end)
    }
}
