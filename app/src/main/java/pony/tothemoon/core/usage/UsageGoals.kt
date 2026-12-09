package pony.tothemoon.core.usage

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Daily total goal and per-app goals, in minutes. Stored on the device only. */
@Serializable
data class UsageGoals(
    val dailyTotalMinutes: Int? = DEFAULT_DAILY_MINUTES,
    val perAppMinutes: Map<String, Int> = DEFAULT_PER_APP,
) {
    /** Drops goals that are zero or negative: they mean "no goal". */
    fun sanitized(): UsageGoals = UsageGoals(
        dailyTotalMinutes = dailyTotalMinutes?.takeIf { it > 0 },
        perAppMinutes = perAppMinutes.filterValues { it > 0 }.filterKeys { it.isNotBlank() },
    )

    companion object {
        const val DEFAULT_DAILY_MINUTES = 180
        /** Design defaults: YouTube, Instagram, TikTok and Naver. */
        val DEFAULT_PER_APP: Map<String, Int> = mapOf(
            "com.google.android.youtube" to 40,
            "com.instagram.android" to 40,
            "com.zhiliaoapp.musically" to 20,
            "com.nhn.android.search" to 30,
        )
        val DEFAULT = UsageGoals()
        val NONE = UsageGoals(null, emptyMap())
    }
}

object UsageGoalsCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(goals: UsageGoals): String = json.encodeToString(UsageGoals.serializer(), goals.sanitized())

    /** A missing or damaged value gives the default goals. */
    fun decode(raw: String?): UsageGoals {
        if (raw.isNullOrBlank()) return UsageGoals.DEFAULT
        return runCatching { json.decodeFromString(UsageGoals.serializer(), raw).sanitized() }
            .getOrDefault(UsageGoals.DEFAULT)
    }
}
