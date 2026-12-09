package pony.tothemoon.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "reserved_locks")
data class ReservedLockEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val daysOfWeek: String, // e.g. "1,2,3,4,5" (ISO Mon=1..Sun=7)
    val repeatType: String = "WEEKLY", // DAILY, WEEKLY, BIWEEKLY, SPECIFIC_DATES
    val specificDates: String = "", // comma-separated ISO dates e.g. "2026-11-28,2026-12-05"
    val anchorDate: String = "", // ISO date for BIWEEKLY calculation
    val isEnabled: Boolean = true,
    val hasReminder: Boolean = true,
    val hasVibrate: Boolean = true,
    val isOneTime: Boolean = false,
    val blackApps: String = "[]", // JSON List<AppInfo>; empty means PHONE_LOCK
    val isEditable: Boolean = true,
    val label: String = "",
    val repeatStartDate: String? = null,
    val repeatEndDate: String? = null,
    val reactivateAt: Long? = null,
    val oneTimeFireAt: Long? = null,
    val skippedDate: String? = null, // comma-separated skipped ISO dates
    val isPomodoro: Boolean = false,
    val pomoFocusMinutes: Int = 50,
    val pomoBreakMinutes: Int = 10,
    val pomoRounds: Int = 2,
    val isDumbPhone: Boolean = false,
)

@Entity(tableName = "lock_usages")
data class LockUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val startAt: Long,
    val endAt: Long,
    val blackApps: String = "[]",
    val lockTrigger: String,
    /** True when the session was ended early by an emergency unlock; such a session is broken. */
    val endedEarly: Boolean = false,
)

@Entity(tableName = "promise_contracts")
data class PromiseContractEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dailyCount: Int,
    val minutesPerUse: Int,
    val activeDays: String,
    val signedAt: Long,
    val signature: String,
    val mode: String = "COUNT",
    val dailyMinutes: Int = 30,
    val pausedAt: Long? = null,
    val pausedDayCount: Int = 0,
)

@Entity(
    tableName = "promise_apps",
    primaryKeys = ["contractId", "packageName"],
    foreignKeys = [
        ForeignKey(
            entity = PromiseContractEntity::class,
            parentColumns = ["id"],
            childColumns = ["contractId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PromiseAppEntity(
    val contractId: Int,
    val packageName: String,
    val name: String,
)

@Entity(
    tableName = "promise_usages",
    foreignKeys = [
        ForeignKey(
            entity = PromiseContractEntity::class,
            parentColumns = ["id"],
            childColumns = ["contractId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["contractId"]),
        Index(value = ["usedAt"]),
    ],
)
data class PromiseUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val contractId: Int,
    val usedAt: Long,
    val ration: String,
    val minutesGranted: Int,
    val windowEndAt: Long,
    val closedEarlyAt: Long? = null,
    val openPackages: String = "[]",
    val extraMinutes: Int = 0,
    val refundedMinutes: Int = 0,
    val refundedHalves: Int = 0,
    val isHalfOpen: Boolean = false,
)

@Entity(
    tableName = "promise_extra_grants",
    foreignKeys = [
        ForeignKey(
            entity = PromiseContractEntity::class,
            parentColumns = ["id"],
            childColumns = ["contractId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["contractId"]),
        Index(value = ["grantedAt"]),
    ],
)
data class PromiseExtraGrantEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val contractId: Int,
    val grantedAt: Long,
    val count: Int,
    val minutesPerUse: Int,
    val reason: String,
    val signature: String,
    val minutes: Int = 0,
)

@Entity(
    tableName = "promise_amendments",
    foreignKeys = [
        ForeignKey(
            entity = PromiseContractEntity::class,
            parentColumns = ["id"],
            childColumns = ["contractId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PromiseAmendmentEntity(
    @PrimaryKey val contractId: Int,
    val dailyCount: Int,
    val minutesPerUse: Int,
    val activeDays: String,
    val apps: String,
    val effectiveDate: String,
    val mode: String = "COUNT",
    val dailyMinutes: Int = 30,
)

@Entity(tableName = "ai_chat_messages")
data class AiChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val role: String, // "user" or "assistant"
    val content: String,
    val actionJson: String? = null,
    val actionSummary: String? = null,
    val actionStatus: String = "PENDING", // PENDING, APPROVED, CANCELLED
    val estimatedTokens: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)
