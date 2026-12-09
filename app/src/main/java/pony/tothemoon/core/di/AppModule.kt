package pony.tothemoon.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import pony.tothemoon.core.database.FocusGuardDatabase
import pony.tothemoon.core.database.LockUsageDao
import pony.tothemoon.core.database.PromiseDao
import pony.tothemoon.core.database.ReservedLockDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE reserved_locks ADD COLUMN isPomodoro INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE reserved_locks ADD COLUMN pomoFocusMinutes INTEGER NOT NULL DEFAULT 50")
            db.execSQL("ALTER TABLE reserved_locks ADD COLUMN pomoBreakMinutes INTEGER NOT NULL DEFAULT 10")
            db.execSQL("ALTER TABLE reserved_locks ADD COLUMN pomoRounds INTEGER NOT NULL DEFAULT 2")
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE reserved_locks ADD COLUMN isDumbPhone INTEGER NOT NULL DEFAULT 0")
        }
    }

    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE lock_usages ADD COLUMN endedEarly INTEGER NOT NULL DEFAULT 0")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusGuardDatabase {
        return Room.databaseBuilder(
            context,
            FocusGuardDatabase::class.java,
            "focusguard_pro.db",
        ).addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideReservedLockDao(db: FocusGuardDatabase): ReservedLockDao = db.reservedLockDao()

    @Provides
    fun provideLockUsageDao(db: FocusGuardDatabase): LockUsageDao = db.lockUsageDao()

    @Provides
    fun providePromiseDao(db: FocusGuardDatabase): PromiseDao = db.promiseDao()

    @Provides
    fun provideAiChatDao(db: FocusGuardDatabase): pony.tothemoon.core.database.AiChatDao = db.aiChatDao()
}
