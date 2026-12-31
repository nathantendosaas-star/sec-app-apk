package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "assistant_threads", indices = [Index("updatedAtEpochMs")])
data class AssistantThreadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "assistant_messages",
    indices = [Index("threadId"), Index("createdAtEpochMs")]
)
data class AssistantMessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val role: String,
    val content: String,
    val createdAtEpochMs: Long,
    val sourceAccessionNumbers: String? = null
)

@Entity(tableName = "assistant_reports", indices = [Index("generatedAtEpochMs")])
data class DailyReportEntity(
    @PrimaryKey val id: String,
    val reportDate: String,
    val generatedAtEpochMs: Long,
    val filingCount: Int,
    val markdown: String,
    val accessionNumbers: String
)

@Entity(tableName = "assistant_memory")
data class AssistantMemoryEntity(
    @PrimaryKey val id: String,
    val label: String,
    val content: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
