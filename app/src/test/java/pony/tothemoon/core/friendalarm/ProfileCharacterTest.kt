package pony.tothemoon.core.friendalarm

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileCharacterTest {
    private fun rulesText(): String {
        val candidates = listOf(File("../firestore.rules"), File("firestore.rules"))
        return candidates.first { it.isFile }.readText()
    }

    @Test
    fun `the ten character ids in the app match the rules allow-list`() {
        val rules = rulesText()
        val block = rules.substringAfter("function validCharacterId(value) {").substringBefore("}")
        val inRules = Regex("'([a-z]+)'").findAll(block).map { it.groupValues[1] }.toList()
        assertEquals(10, inRules.size)
        assertEquals(inRules.sorted(), ProfileCharacter.ALL.map { it.id }.sorted())
        assertEquals(10, ProfileCharacter.ALL.map { it.id }.toSet().size)
        assertEquals(10, ProfileCharacter.ALL.map { it.koreanName }.toSet().size)
    }

    @Test
    fun `an unknown or missing character id falls back to the default cube`() {
        assertNull(ProfileCharacter.fromIdOrNull("dragon"))
        assertNull(ProfileCharacter.fromIdOrNull(null))
        assertEquals(ProfileCharacter.DEFAULT, ProfileCharacter.fromId("dragon"))
        assertEquals(ProfileCharacter.WANGGWAN, ProfileCharacter.fromId("wanggwan"))
        assertFalse(ProfileCharacter.isValidId(""))
        assertTrue(ProfileCharacter.isValidId("ivory"))
    }

    @Test
    fun `colour mixes follow the CSS colour-mix of the mockup`() {
        // color-mix(in srgb, vermillion 62%, ivory) = salmon, by hand per channel:
        // R 253*.62 + 244*.38 = 249.6 -> FA, G 52*.62 + 237*.38 = 122.3 -> 7A, B 15*.62 + 232*.38 = 97.5 -> 61
        assertEquals(0xFFFA7A61L, ProfileCharacter.YEONEO.bodyTop)
        assertEquals(0xFF0B0501L, mix(0xFF0B0501, 100, 0xFFF4EDE8))
        assertEquals(0xFFF4EDE8L, mix(0xFF0B0501, 0, 0xFFF4EDE8))
    }
}
