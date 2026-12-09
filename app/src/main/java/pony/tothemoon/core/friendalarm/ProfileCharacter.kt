package pony.tothemoon.core.friendalarm

/**
 * The ten profile characters (design v6: the cube with two eyes). The [id] is what is stored in
 * `users/{uid}.characterId` and `publicProfiles/{uid}.characterId`; firestore.rules has the same allow-list
 * (ProfileCharacterTest compares them). Colours are the mockup's Ivory / Black / Vermillion and their mixes.
 */
enum class ProfileCharacter(
    val id: String,
    val koreanName: String,
    val bodyTop: Long,
    val bodyBottom: Long,
    val eye: Long,
    val eyeShape: EyeShape,
    val accessory: Accessory = Accessory.NONE,
) {
    KKAMANGI("kkamangi", "까망이", 0xFF2A211D, 0xFF14100D, IVORY, EyeShape.PILL),
    JUHONGI("juhongi", "주홍이", VERMILLION, mix(VERMILLION, 66, BLACK), BLACK, EyeShape.ROUND),
    IVORY_CUBE("ivory", "아이보리", IVORY, mix(IVORY, 80, BLACK), BLACK, EyeShape.TALL, Accessory.ANTENNA),
    YEONEO("yeoneo", "연어", mix(VERMILLION, 62, IVORY), mix(VERMILLION, 40, BLACK), BLACK, EyeShape.SOFT),
    BOKSUNGA("boksunga", "복숭아", mix(VERMILLION, 32, IVORY), mix(VERMILLION, 26, BLACK), BLACK, EyeShape.WIDE),
    JAETBIT("jaetbit", "잿빛", mix(IVORY, 62, BLACK), mix(IVORY, 34, BLACK), IVORY, EyeShape.SQUARE),
    BULKKOT("bulkkot", "불꽃", 0xFF2A211D, 0xFF14100D, VERMILLION, EyeShape.COOL, Accessory.HORNS),
    SAESSAK("saessak", "새싹", mix(VERMILLION, 86, BLACK), mix(VERMILLION, 40, BLACK), IVORY, EyeShape.DOT, Accessory.SPROUT),
    WANGGWAN("wanggwan", "왕관", IVORY, mix(IVORY, 76, BLACK), VERMILLION, EyeShape.PROUD, Accessory.CROWN),
    DALMURI("dalmuri", "달무리", 0xFF2A211D, 0xFF14100D, IVORY, EyeShape.SLEEPY, Accessory.HALO);

    companion object {
        val DEFAULT: ProfileCharacter = KKAMANGI
        val ALL: List<ProfileCharacter> = entries.toList()

        /** The stored id, or null for a missing/unknown value (older app, tampered data). */
        fun fromIdOrNull(id: String?): ProfileCharacter? = ALL.firstOrNull { it.id == id }

        /** What to draw for a stored id: the chosen one, else the default cube. */
        fun fromId(id: String?): ProfileCharacter = fromIdOrNull(id) ?: DEFAULT

        fun isValidId(id: String?): Boolean = fromIdOrNull(id) != null
    }
}

enum class EyeShape(val width: Float, val height: Float, val tiltDeg: Float) {
    PILL(9f, 15f, 0f), ROUND(11.5f, 11.5f, 0f), TALL(7f, 18f, 0f), WIDE(15f, 9f, 0f), SQUARE(11f, 11f, 0f),
    COOL(14f, 5.5f, 16f), DOT(7f, 7f, 0f), SOFT(9f, 15f, -13f), PROUD(10f, 13f, 12f), SLEEPY(14f, 6f, -10f),
}

enum class Accessory { NONE, ANTENNA, HORNS, SPROUT, CROWN, HALO }

private const val IVORY = 0xFFF4EDE8
private const val BLACK = 0xFF0B0501
private const val VERMILLION = 0xFFFD340F

/** CSS `color-mix(in srgb, a p%, b)` on opaque ARGB colours. */
internal fun mix(a: Long, percentOfA: Int, b: Long): Long {
    fun channel(shift: Int): Long {
        val ca = (a shr shift) and 0xFF
        val cb = (b shr shift) and 0xFF
        return (ca * percentOfA + cb * (100 - percentOfA) + 50) / 100
    }
    return 0xFF000000L or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
