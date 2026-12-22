package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local SQLite database for TradeSim paper trading state.
 * Designed for safe initialization and forward-only migrations (never silently destroys user data).
 */
@Database(
    entities = [
        UserProfileEntity::class,
        PositionEntity::class,
        TradeOrderEntity::class,
        TransactionEntity::class,
        WatchlistItemEntity::class,
        CustomWatchlistEntity::class,
        PriceAlertEntity::class,
        PortfolioSnapshotEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TradeSimDatabase : RoomDatabase() {
    abstract fun tradeSimDao(): TradeSimDao

    companion object {
        const val DATABASE_NAME = "tradesim_local.db"

        @Volatile
        private var INSTANCE: TradeSimDatabase? = null

        /**
         * Example forward migration template kept ready for future schema bumps.
         * Never use fallbackToDestructiveMigration() in production so user history is preserved.
         */
        val ALL_MIGRATIONS: Array<Migration> = emptyArray()

        fun getInstance(context: Context): TradeSimDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): TradeSimDatabase {
            return Room.databaseBuilder(
                appContext,
                TradeSimDatabase::class.java,
                DATABASE_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys = ON;")
                    }
                })
                .build()
        }

        /** Test-only in-memory builder that enforces real Room queries and transactions. */
        fun createInMemory(context: Context): TradeSimDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                TradeSimDatabase::class.java
            )
                .addMigrations(*ALL_MIGRATIONS)
                .build()
        }
    }
}
