package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "filings",
    indices = [
        Index(value = ["ticker"]),
        Index(value = ["filingDate"]),
        Index(value = ["seniorityScore"])
    ]
)
data class FilingEntity(
    @PrimaryKey val accessionNumber: String,
    val ticker: String,
    val companyName: String,
    val cik: String,
    val form: String,
    val filingDate: String,
    val reportDate: String?,
    val ownerName: String,
    val officerTitle: String?,
    val seniorityScore: Int,
    val priorityInsider: Boolean,
    val tenB5One: Boolean,
    val filingUrl: String,
    val sourceUrl: String?,
    val parseStatus: String,
    val parseIssueMessage: String?,
    val rawSummaryJson: String?,
    val footnotesText: String? = null,
    val firstSeenAtEpochMs: Long,
    val lastUpdatedAtEpochMs: Long
)

@Entity(
    tableName = "owners",
    foreignKeys = [
        ForeignKey(
            entity = FilingEntity::class,
            parentColumns = ["accessionNumber"],
            childColumns = ["accessionNumber"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accessionNumber"])]
)
data class OwnerEntity(
    @PrimaryKey val id: String,
    val accessionNumber: String,
    val name: String,
    val officerTitle: String?,
    val otherText: String?,
    val isDirector: Boolean,
    val isOfficer: Boolean,
    val isTenPercentOwner: Boolean,
    val isOther: Boolean,
    val seniorityScore: Int,
    val ownerOrder: Int
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = FilingEntity::class,
            parentColumns = ["accessionNumber"],
            childColumns = ["accessionNumber"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["accessionNumber"]),
        Index(value = ["code"]),
        Index(value = ["transactionDate"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val accessionNumber: String,
    val tableType: String,
    val rowOrder: Int,
    val security: String?,
    val transactionDate: String?,
    val code: String,
    val codeMeaning: String?,
    val shares: Double?,
    val pricePerShare: Double?,
    val estimatedValueUsd: Double?,
    val acquiredDisposed: String?,
    val ownershipNature: String?,
    val priorityPurchase: Boolean
)

@Entity(tableName = "company_configs")
data class CompanyConfigEntity(
    @PrimaryKey val ticker: String,
    val name: String,
    val cik: String,
    val enabled: Boolean,
    val displayOrder: Int
)

@Entity(tableName = "parse_issues")
data class ParseIssueEntity(
    @PrimaryKey val id: String,
    val company: String,
    val ticker: String,
    val accessionNumber: String?,
    val status: String,
    val message: String,
    val recordedAtEpochMs: Long
)

data class FilingWithDetails(
    @Embedded val filing: FilingEntity,
    @Relation(
        parentColumn = "accessionNumber",
        entityColumn = "accessionNumber"
    )
    val owners: List<OwnerEntity>,
    @Relation(
        parentColumn = "accessionNumber",
        entityColumn = "accessionNumber"
    )
    val transactions: List<TransactionEntity>
)
