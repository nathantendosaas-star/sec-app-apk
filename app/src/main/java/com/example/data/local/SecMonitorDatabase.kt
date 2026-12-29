package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FilingEntity::class,
        OwnerEntity::class,
        TransactionEntity::class,
        CompanyConfigEntity::class,
        ParseIssueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SecMonitorDatabase : RoomDatabase() {
    abstract fun secMonitorDao(): SecMonitorDao

    companion object {
        const val DATABASE_NAME = "sec_insider_monitor.db"

        // Explicit migration placeholder for future schema updates to preserve user history
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Future schema migrations go here without destructive fallback
            }
        }

        @Volatile
        private var INSTANCE: SecMonitorDatabase? = null

        fun getInstance(context: Context): SecMonitorDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SecMonitorDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
