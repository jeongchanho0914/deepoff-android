package pony.tothemoon.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReservedLockDao {
    @Query("SELECT * FROM reserved_locks ORDER BY startHour, startMinute")
    fun observeAll(): Flow<List<ReservedLockEntity>>

    @Query("SELECT * FROM reserved_locks WHERE isEnabled = 1")
    suspend fun getEnabled(): List<ReservedLockEntity>

    @Query("SELECT * FROM reserved_locks WHERE id = :id")
    suspend fun getById(id: Int): ReservedLockEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReservedLockEntity): Long

    @Update
    suspend fun update(entity: ReservedLockEntity)

    @Delete
    suspend fun delete(entity: ReservedLockEntity)
}

@Dao
interface LockUsageDao {
    @Query("SELECT * FROM lock_usages ORDER BY startAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<LockUsageEntity>>

    @Insert
    suspend fun insert(entity: LockUsageEntity): Long

    @Query("SELECT * FROM lock_usages WHERE endAt >= :sinceMillis ORDER BY startAt")
    fun observeSince(sinceMillis: Long): Flow<List<LockUsageEntity>>

    @Query("SELECT COALESCE(SUM(endAt - startAt), 0) FROM lock_usages WHERE startAt >= :sinceMillis")
    fun observeTotalLockedMillisSince(sinceMillis: Long): Flow<Long>
}

@Dao
interface PromiseDao {
    @Query("SELECT * FROM promise_contracts ORDER BY id DESC")
    fun observeContracts(): Flow<List<PromiseContractEntity>>

    @Query("SELECT * FROM promise_apps WHERE contractId = :contractId")
    fun observeApps(contractId: Int): Flow<List<PromiseAppEntity>>

    @Query("SELECT * FROM promise_apps")
    fun observeAllPromiseApps(): Flow<List<PromiseAppEntity>>

    @Query("SELECT * FROM promise_usages WHERE windowEndAt > :nowMs AND closedEarlyAt IS NULL")
    fun observeActiveWindows(nowMs: Long): Flow<List<PromiseUsageEntity>>

    @Query("SELECT * FROM promise_usages WHERE contractId = :contractId AND usedAt >= :dayStartMs")
    suspend fun getTodayUsages(contractId: Int, dayStartMs: Long): List<PromiseUsageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContract(contract: PromiseContractEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApps(apps: List<PromiseAppEntity>)

    @Query("DELETE FROM promise_apps WHERE contractId = :contractId")
    suspend fun deleteAppsForContract(contractId: Int)

    @Insert
    suspend fun insertUsage(usage: PromiseUsageEntity): Long

    @Query("UPDATE promise_usages SET closedEarlyAt = :closedAt, refundedMinutes = :refundedMinutes WHERE id = :usageId")
    suspend fun closeUsageEarly(usageId: Int, closedAt: Long, refundedMinutes: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAmendment(amendment: PromiseAmendmentEntity)

    @Query("UPDATE promise_contracts SET dailyMinutes = :dailyMinutes, minutesPerUse = :dailyMinutes WHERE id = :contractId")
    suspend fun updateDailyMinutes(contractId: Int, dailyMinutes: Int)

    @Query("DELETE FROM promise_contracts WHERE id = :contractId")
    suspend fun deleteContract(contractId: Int)
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_messages ORDER BY id ASC")
    fun observeAll(): Flow<List<AiChatMessageEntity>>

    @Insert
    suspend fun insert(message: AiChatMessageEntity): Long

    @Query("UPDATE ai_chat_messages SET actionStatus = :status WHERE id = :id")
    suspend fun updateActionStatus(id: Int, status: String)

    @Query("UPDATE ai_chat_messages SET actionJson = :actionJson, actionStatus = :status WHERE id = :id")
    suspend fun updateActionJsonAndStatus(id: Int, actionJson: String, status: String)

    @Query("DELETE FROM ai_chat_messages")
    suspend fun clearAll()
}

@Database(
    entities = [
        ReservedLockEntity::class,
        LockUsageEntity::class,
        PromiseContractEntity::class,
        PromiseAppEntity::class,
        PromiseUsageEntity::class,
        PromiseExtraGrantEntity::class,
        PromiseAmendmentEntity::class,
        AiChatMessageEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class FocusGuardDatabase : RoomDatabase() {
    abstract fun reservedLockDao(): ReservedLockDao
    abstract fun lockUsageDao(): LockUsageDao
    abstract fun promiseDao(): PromiseDao
    abstract fun aiChatDao(): AiChatDao
}
