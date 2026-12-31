package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AssistantThreadEntity::class,
        AssistantMessageEntity::class,
        DailyReportEntity::class,
        AssistantMemoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AssistantDatabase : RoomDatabase() {
    abstract fun assistantDao(): AssistantDao

    companion object {
        @Volatile private var INSTANCE: AssistantDatabase? = null

        fun getInstance(context: Context): AssistantDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AssistantDatabase::class.java,
                    "sec_assistant_private.db"
                ).build().also { INSTANCE = it }
            }
    }
}
