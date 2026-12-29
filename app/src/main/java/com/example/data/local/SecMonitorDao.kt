package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SecMonitorDao {

    @Transaction
    @Query(
        """
        SELECT * FROM filings
        ORDER BY filingDate DESC, seniorityScore DESC, lastUpdatedAtEpochMs DESC
        """
    )
    fun observeAllFilingsWithDetails(): Flow<List<FilingWithDetails>>

    @Transaction
    @Query("SELECT * FROM filings WHERE accessionNumber = :accessionNumber LIMIT 1")
    fun observeFilingWithDetails(accessionNumber: String): Flow<FilingWithDetails?>

    @Transaction
    @Query("SELECT * FROM filings WHERE accessionNumber = :accessionNumber LIMIT 1")
    suspend fun getFilingWithDetails(accessionNumber: String): FilingWithDetails?

    @Query("SELECT accessionNumber FROM filings")
    suspend fun getAllAccessionNumbers(): List<String>

    @Query("SELECT COUNT(*) FROM filings")
    fun observeFilingsCount(): Flow<Int>

    @Query("SELECT * FROM company_configs ORDER BY displayOrder ASC, ticker ASC")
    fun observeCompanyConfigs(): Flow<List<CompanyConfigEntity>>

    @Query("SELECT * FROM company_configs")
    suspend fun getCompanyConfigs(): List<CompanyConfigEntity>

    @Query("SELECT * FROM parse_issues ORDER BY recordedAtEpochMs DESC")
    fun observeParseIssues(): Flow<List<ParseIssueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceFilings(filings: List<FilingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceOwners(owners: List<OwnerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceTransactions(transactions: List<TransactionEntity>)

    @Query("DELETE FROM owners WHERE accessionNumber IN (:accessionNumbers)")
    suspend fun deleteOwnersForFilings(accessionNumbers: List<String>)

    @Query("DELETE FROM transactions WHERE accessionNumber IN (:accessionNumbers)")
    suspend fun deleteTransactionsForFilings(accessionNumbers: List<String>)

    @Query("DELETE FROM company_configs")
    suspend fun clearCompanyConfigs()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCompanyConfigs(companies: List<CompanyConfigEntity>)

    @Query("DELETE FROM parse_issues")
    suspend fun clearParseIssues()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParseIssues(issues: List<ParseIssueEntity>)

    @Query("DELETE FROM filings")
    suspend fun clearFilings()

    @Transaction
    suspend fun replaceCompanyConfigs(companies: List<CompanyConfigEntity>) {
        clearCompanyConfigs()
        if (companies.isNotEmpty()) {
            insertCompanyConfigs(companies)
        }
    }

    @Transaction
    suspend fun replaceParseIssues(issues: List<ParseIssueEntity>) {
        clearParseIssues()
        if (issues.isNotEmpty()) {
            insertParseIssues(issues)
        }
    }

    @Transaction
    suspend fun upsertFilingsWithDetails(
        filings: List<FilingEntity>,
        owners: List<OwnerEntity>,
        transactions: List<TransactionEntity>
    ) {
        if (filings.isEmpty()) return
        val accessionNumbers = filings.map { it.accessionNumber }
        insertOrReplaceFilings(filings)
        // Refresh child rows per accession number cleanly so no stale or duplicate rows remain
        accessionNumbers.chunked(500).forEach { batch ->
            deleteOwnersForFilings(batch)
            deleteTransactionsForFilings(batch)
        }
        if (owners.isNotEmpty()) {
            insertOrReplaceOwners(owners)
        }
        if (transactions.isNotEmpty()) {
            insertOrReplaceTransactions(transactions)
        }
    }

    @Transaction
    suspend fun clearLocalFilingHistory() {
        clearFilings()
        clearParseIssues()
    }
}
