package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AssistantDao {
    @Query("SELECT * FROM assistant_threads ORDER BY updatedAtEpochMs DESC")
    fun observeThreads(): Flow<List<AssistantThreadEntity>>

    @Query("SELECT * FROM assistant_messages WHERE threadId = :threadId ORDER BY createdAtEpochMs ASC")
    fun observeMessages(threadId: String): Flow<List<AssistantMessageEntity>>

    @Query("SELECT * FROM assistant_messages WHERE threadId = :threadId ORDER BY createdAtEpochMs DESC LIMIT :limit")
    suspend fun getRecentMessages(threadId: String, limit: Int = 20): List<AssistantMessageEntity>

    @Query("SELECT * FROM assistant_reports ORDER BY reportDate DESC, generatedAtEpochMs DESC")
    fun observeReports(): Flow<List<DailyReportEntity>>

    @Query("SELECT MAX(generatedAtEpochMs) FROM assistant_reports")
    suspend fun latestReportTimestamp(): Long?

    @Query("SELECT * FROM assistant_memory ORDER BY updatedAtEpochMs DESC")
    suspend fun getSavedMemory(): List<AssistantMemoryEntity>

    @Query("SELECT * FROM assistant_memory ORDER BY updatedAtEpochMs DESC")
    fun observeMemory(): Flow<List<AssistantMemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveThread(thread: AssistantThreadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessage(message: AssistantMessageEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReports(reports: List<DailyReportEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMemory(memory: AssistantMemoryEntity)

    @Query("DELETE FROM assistant_memory WHERE id = :memoryId")
    suspend fun deleteMemory(memoryId: String)

    @Query("UPDATE assistant_threads SET title = :title, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun updateThread(id: String, title: String, updatedAt: Long)

    @Query("DELETE FROM assistant_messages WHERE threadId = :threadId")
    suspend fun deleteMessages(threadId: String)

    @Query("DELETE FROM assistant_threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: String)
}
