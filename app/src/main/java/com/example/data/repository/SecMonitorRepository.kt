package com.example.data.repository

import android.util.Log
import com.example.data.local.CompanyConfigEntity
import com.example.data.local.FilingEntity
import com.example.data.local.FilingWithDetails
import com.example.data.local.OwnerEntity
import com.example.data.local.ParseIssueEntity
import com.example.data.local.SecMonitorDao
import com.example.data.local.TransactionEntity
import com.example.data.remote.FilingDto
import com.example.data.remote.FilingsResponse
import com.example.data.remote.HealthResponse
import com.example.data.remote.MonitorConfig
import com.example.data.remote.SecMonitorApiService
import com.example.domain.model.FilingDomainMapper
import com.example.domain.model.FilingItem
import com.example.domain.model.RefreshOutcome
import com.example.notifications.FilingNotificationManager
import com.example.settings.MonitorPreferences
import com.example.settings.MonitorPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class SecMonitorRepository(
    private val apiService: SecMonitorApiService,
    private val dao: SecMonitorDao,
    private val preferencesRepository: MonitorPreferencesRepository,
    private val notificationManager: FilingNotificationManager
) {
    private val refreshMutex = Mutex()

    companion object {
        private const val TAG = "SecMonitorRepository"
        private const val SUPPORTED_API_VERSION = 4
    }

    val preferencesFlow: Flow<MonitorPreferences> = preferencesRepository.preferencesFlow

    val filingsFlow: Flow<List<FilingItem>> = combine(
        dao.observeAllFilingsWithDetails(),
        preferencesRepository.preferencesFlow
    ) { rows, prefs ->
        rows.map { FilingDomainMapper.toDomain(it, prefs.remoteMinPurchaseUsd) }
    }

    val companyConfigsFlow: Flow<List<CompanyConfigEntity>> = dao.observeCompanyConfigs()

    val parseIssuesFlow: Flow<List<ParseIssueEntity>> = dao.observeParseIssues()

    fun observeFiling(accessionNumber: String): Flow<FilingItem?> = combine(
        dao.observeFilingWithDetails(accessionNumber),
        preferencesRepository.preferencesFlow
    ) { details, prefs ->
        details?.let { FilingDomainMapper.toDomain(it, prefs.remoteMinPurchaseUsd) }
    }

    suspend fun testHealthConnection(): Result<HealthResponse> {
        val now = System.currentTimeMillis()
        return try {
            val health = apiService.getHealth()
            if (health.ok == true) {
                preferencesRepository.recordHealthResult(ok = true, checkedAtMs = now)
                preferencesRepository.clearApiVersionWarningIfSupported(health.version, SUPPORTED_API_VERSION)
                Result.success(health)
            } else {
                val msg = "Backend health check reported ok=false"
                preferencesRepository.recordHealthResult(ok = false, checkedAtMs = now, errorMessage = msg)
                Result.failure(IllegalStateException(msg))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val readable = mapErrorMessage(e)
            Log.e(TAG, "Health check failed", e)
            preferencesRepository.recordHealthResult(ok = false, checkedAtMs = now, errorMessage = readable)
            Result.failure(IllegalStateException(readable))
        }
    }

    suspend fun refreshAll(): RefreshOutcome = refreshMutex.withLock {
        val startedAtMs = System.currentTimeMillis()
        preferencesRepository.recordAttemptStart(startedAtMs, "Connecting")

        // Step 2-3: /health
        val healthResult = try {
            apiService.getHealth()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = mapErrorMessage(e)
            Log.e(TAG, "Refresh failed at /health", e)
            preferencesRepository.recordHealthResult(ok = false, checkedAtMs = startedAtMs, errorMessage = msg)
            preferencesRepository.recordRefreshFailure("Connection issue", msg)
            return@withLock RefreshOutcome.Error("Connection issue", msg)
        }

        if (healthResult.ok != true) {
            val msg = "Monitoring backend returned unhealthy status."
            preferencesRepository.recordHealthResult(ok = false, checkedAtMs = startedAtMs, errorMessage = msg)
            preferencesRepository.recordRefreshFailure("Connection issue", msg)
            return@withLock RefreshOutcome.Error("Connection issue", msg)
        }
        preferencesRepository.recordHealthResult(ok = true, checkedAtMs = startedAtMs)
        preferencesRepository.clearApiVersionWarningIfSupported(healthResult.version, SUPPORTED_API_VERSION)

        // Step 4-6: /config
        preferencesRepository.updateStatusLabel("Checking configuration")
        val config: MonitorConfig = try {
            apiService.getConfig()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = mapErrorMessage(e)
            Log.e(TAG, "Refresh failed at /config", e)
            preferencesRepository.recordRefreshFailure("Connection issue", msg)
            return@withLock RefreshOutcome.Error("Connection issue", msg)
        }

        val companyEntities = (config.companies ?: emptyList()).mapIndexedNotNull { idx, c ->
            val ticker = c.ticker?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
            CompanyConfigEntity(
                ticker = ticker,
                name = c.name?.trim()?.takeIf { it.isNotEmpty() } ?: ticker,
                cik = c.cik?.trim().orEmpty(),
                enabled = c.enabled ?: true,
                displayOrder = idx
            )
        }
        dao.replaceCompanyConfigs(companyEntities)

        val monitoringEnabled = config.monitoring?.enabled ?: true
        val minPurchaseUsd = config.filters?.minimumPurchaseValueUsd ?: 100_000.0
        preferencesRepository.recordRemoteConfigState(
            monitoringEnabled = monitoringEnabled,
            updatedAt = config.updatedAt,
            minPurchaseUsd = minPurchaseUsd
        )

        if (!monitoringEnabled) {
            preferencesRepository.updateStatusLabel("Monitoring paused remotely")
            return@withLock RefreshOutcome.MonitoringPaused(
                "Monitoring is currently disabled in the live configuration. Local history has been retained."
            )
        }

        // Step 7-8: /filings?days=<selectedLookbackDays>
        val prefs = preferencesRepository.getCurrentPreferences()
        val lookbackDays = prefs.selectedLookbackDays.coerceIn(1, 90)
        preferencesRepository.updateStatusLabel("Checking SEC filings")

        val filingsResponse: FilingsResponse = try {
            apiService.getAllFilings(days = lookbackDays)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = mapErrorMessage(e)
            Log.e(TAG, "Refresh failed at /filings", e)
            val status = if (e is HttpException && e.code() >= 500) "SEC data unavailable" else "Connection issue"
            preferencesRepository.recordRefreshFailure(status, msg)
            return@withLock RefreshOutcome.Error(status, msg)
        }

        if (filingsResponse.ok != true) {
            val msg = filingsResponse.message ?: filingsResponse.error ?: "SEC filings endpoint reported an error."
            preferencesRepository.recordRefreshFailure("SEC data unavailable", msg)
            return@withLock RefreshOutcome.Error("SEC data unavailable", msg)
        }

        val apiVersion = filingsResponse.apiVersion
        val apiWarning = if (apiVersion != null && apiVersion > SUPPORTED_API_VERSION) {
            "Backend API v$apiVersion detected; parsed with v$SUPPORTED_API_VERSION compatibility."
        } else {
            null
        }

        // Step 9-11: Parse, upsert, deduplicate
        preferencesRepository.updateStatusLabel("Saving new filings")
        val existingAccessions = dao.getAllAccessionNumbers().toSet()
        val nowMs = System.currentTimeMillis()

        val filingDtos = filingsResponse.filings ?: emptyList()
        val mapped = mapDtosToEntities(filingDtos, nowMs)
        val parseIssueEntities = mapParseIssues(filingsResponse, filingDtos, nowMs)

        dao.upsertFilingsWithDetails(mapped.filings, mapped.owners, mapped.transactions)
        dao.replaceParseIssues(parseIssueEntities)

        val newlyDiscoveredAccessions = mapped.filings
            .map { it.accessionNumber }
            .filter { it !in existingAccessions }

        val newlyDiscoveredDomainFilings = newlyDiscoveredAccessions.mapNotNull { accession ->
            dao.getFilingWithDetails(accession)?.let {
                FilingDomainMapper.toDomain(it, minPurchaseUsd)
            }
        }

        // Step 12-13: Notify only after baseline established (unless explicitly enabled)
        val shouldNotifyThisRun = prefs.baselineEstablished || prefs.notifyExistingOnBaseline
        if (shouldNotifyThisRun && newlyDiscoveredDomainFilings.isNotEmpty()) {
            val enabledTickers = companyEntities.filter { it.enabled }.map { it.ticker.uppercase() }.toSet()
            notificationManager.notifyNewFilings(
                newFilings = newlyDiscoveredDomainFilings,
                enabledTickers = enabledTickers,
                notificationsEnabled = prefs.notificationsEnabled,
                notifyRetrievalIssues = prefs.notifyRetrievalIssues
            )
        }

        val hasPartialIssues = parseIssueEntities.isNotEmpty() ||
            mapped.filings.any { it.parseStatus.lowercase() != "parsed" }

        val statusLabel = when {
            hasPartialIssues -> "Partial results"
            newlyDiscoveredAccessions.isNotEmpty() -> "New filings found"
            else -> "Up to date"
        }

        val enabledCompaniesCount = companyEntities.count { it.enabled }
        preferencesRepository.recordRefreshSuccess(
            timestampMs = nowMs,
            statusLabel = statusLabel,
            filingsChecked = filingsResponse.filingCount ?: mapped.filings.size,
            priorityFilingsCount = filingsResponse.returnedPriorityFilings
                ?: filingsResponse.priorityInsiderFilingCount
                ?: mapped.filings.count { it.priorityInsider },
            companiesChecked = filingsResponse.companiesChecked ?: enabledCompaniesCount,
            apiVersion = apiVersion,
            apiVersionWarning = apiWarning,
            baselineEstablished = true
        )

        RefreshOutcome.Success(
            statusLabel = statusLabel,
            newFilingsCount = newlyDiscoveredAccessions.size,
            totalFilingsLoaded = mapped.filings.size,
            parseIssuesCount = parseIssueEntities.size
        )
    }

    suspend fun clearLocalCache() {
        dao.clearLocalFilingHistory()
        preferencesRepository.resetHistoryBaseline()
    }

    private data class MappedBatch(
        val filings: List<FilingEntity>,
        val owners: List<OwnerEntity>,
        val transactions: List<TransactionEntity>
    )

    private fun mapDtosToEntities(dtos: List<FilingDto>, nowMs: Long): MappedBatch {
        val filings = mutableListOf<FilingEntity>()
        val owners = mutableListOf<OwnerEntity>()
        val transactions = mutableListOf<TransactionEntity>()
        val seenAccessions = mutableSetOf<String>()

        dtos.forEachIndexed { filingIdx, dto ->
            val rawAccession = dto.accessionNumber?.trim()?.takeIf { it.isNotEmpty() }
                ?: "unindexed_${dto.ticker.orEmpty()}_${dto.filingDate.orEmpty()}_$filingIdx"
            if (!seenAccessions.add(rawAccession)) return@forEachIndexed

            val ticker = dto.ticker?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: "UNKNOWN"
            val companyName = dto.company?.trim()?.takeIf { it.isNotEmpty() } ?: ticker
            val parseStatus = dto.parseStatus?.trim()?.takeIf { it.isNotEmpty() } ?: "parsed"
            val issueMsg = dto.parseIssue ?: dto.message ?: dto.error

            val ownerDtos = dto.owners.orEmpty()
            val primaryOwnerName = dto.ownerName?.trim()?.takeIf { it.isNotEmpty() }
                ?: ownerDtos.firstOrNull()?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Reporting person not specified"

            val primaryTitle = dto.officerTitle?.trim()?.takeIf { it.isNotEmpty() }
                ?: ownerDtos.firstOrNull()?.officerTitle?.trim()?.takeIf { it.isNotEmpty() }

            filings.add(
                FilingEntity(
                    accessionNumber = rawAccession,
                    ticker = ticker,
                    companyName = companyName,
                    cik = dto.cik?.trim().orEmpty(),
                    form = dto.form?.trim()?.takeIf { it.isNotEmpty() } ?: "4",
                    filingDate = dto.filingDate?.trim()?.takeIf { it.isNotEmpty() } ?: "",
                    reportDate = dto.reportDate?.trim()?.takeIf { it.isNotEmpty() },
                    ownerName = primaryOwnerName,
                    officerTitle = primaryTitle,
                    seniorityScore = dto.seniorityScore ?: ownerDtos.maxOfOrNull { it.seniorityScore ?: 0 } ?: 0,
                    priorityInsider = dto.priorityInsider ?: false,
                    tenB5One = dto.tenB5One ?: false,
                    filingUrl = dto.filingUrl?.trim()?.takeIf { it.isNotEmpty() }
                        ?: dto.sourceUrl?.trim().orEmpty(),
                    sourceUrl = dto.sourceUrl?.trim()?.takeIf { it.isNotEmpty() },
                    parseStatus = parseStatus,
                    parseIssueMessage = issueMsg,
                    rawSummaryJson = null,
                    footnotesText = dto.footnotes.orEmpty().filter { it.isNotBlank() }.joinToString("\\n").ifBlank { null },
                    firstSeenAtEpochMs = nowMs,
                    lastUpdatedAtEpochMs = nowMs
                )
            )

            if (ownerDtos.isNotEmpty()) {
                ownerDtos.forEachIndexed { ownerIdx, ownerDto ->
                    val name = ownerDto.name?.trim()?.takeIf { it.isNotEmpty() } ?: primaryOwnerName
                    owners.add(
                        OwnerEntity(
                            id = "$rawAccession|owner|$ownerIdx|${name.lowercase()}",
                            accessionNumber = rawAccession,
                            name = name,
                            officerTitle = ownerDto.officerTitle?.trim()?.takeIf { it.isNotEmpty() },
                            otherText = ownerDto.otherText?.trim()?.takeIf { it.isNotEmpty() },
                            isDirector = ownerDto.isDirector ?: false,
                            isOfficer = ownerDto.isOfficer ?: false,
                            isTenPercentOwner = ownerDto.isTenPercentOwner ?: false,
                            isOther = ownerDto.isOther ?: false,
                            seniorityScore = ownerDto.seniorityScore ?: 0,
                            ownerOrder = ownerIdx
                        )
                    )
                }
            } else {
                owners.add(
                    OwnerEntity(
                        id = "$rawAccession|owner|0|${primaryOwnerName.lowercase()}",
                        accessionNumber = rawAccession,
                        name = primaryOwnerName,
                        officerTitle = primaryTitle,
                        otherText = null,
                        isDirector = false,
                        isOfficer = !primaryTitle.isNullOrBlank(),
                        isTenPercentOwner = false,
                        isOther = false,
                        seniorityScore = dto.seniorityScore ?: 0,
                        ownerOrder = 0
                    )
                )
            }

            val txDtos = dto.transactions.orEmpty()
            txDtos.forEachIndexed { txIdx, txDto ->
                val tableType = txDto.tableType?.trim()?.takeIf { it.isNotEmpty() } ?: "nonDerivative"
                val code = txDto.code?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: "?"
                val txDate = txDto.transactionDate?.trim().orEmpty()
                val sharesStr = txDto.shares?.toString().orEmpty()
                val priceStr = txDto.pricePerShare?.toString().orEmpty()
                val txId = "$rawAccession|$tableType|$txIdx|$txDate|$code|$sharesStr|$priceStr"

                transactions.add(
                    TransactionEntity(
                        id = txId,
                        accessionNumber = rawAccession,
                        tableType = tableType,
                        rowOrder = txIdx,
                        security = txDto.security?.trim()?.takeIf { it.isNotEmpty() },
                        transactionDate = txDate.takeIf { it.isNotEmpty() },
                        code = code,
                        codeMeaning = txDto.codeMeaning?.trim()?.takeIf { it.isNotEmpty() },
                        shares = txDto.shares?.takeIf { it.isFinite() },
                        pricePerShare = txDto.pricePerShare?.takeIf { it.isFinite() },
                        estimatedValueUsd = txDto.estimatedValueUsd?.takeIf { it.isFinite() },
                        acquiredDisposed = txDto.acquiredDisposed?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
                        ownershipNature = txDto.ownershipNature?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
                        priorityPurchase = txDto.priorityPurchase ?: false
                    )
                )
            }
        }

        return MappedBatch(filings, owners, transactions)
    }

    private fun mapParseIssues(
        response: FilingsResponse,
        filings: List<FilingDto>,
        nowMs: Long
    ): List<ParseIssueEntity> {
        val issues = mutableListOf<ParseIssueEntity>()
        response.parseIssues.orEmpty().forEachIndexed { idx, issue ->
            val ticker = issue.ticker?.trim()?.uppercase().orEmpty().ifEmpty { "UNKNOWN" }
            val status = issue.parseStatus ?: issue.status ?: "parse_issue"
            val msg = issue.message ?: issue.error ?: "Document extraction reported $status"
            issues.add(
                ParseIssueEntity(
                    id = "issue|$idx|$ticker|${issue.accessionNumber.orEmpty()}|$status",
                    company = issue.company?.trim()?.takeIf { it.isNotEmpty() } ?: ticker,
                    ticker = ticker,
                    accessionNumber = issue.accessionNumber?.trim()?.takeIf { it.isNotEmpty() },
                    status = status,
                    message = msg,
                    recordedAtEpochMs = nowMs
                )
            )
        }
        filings.forEachIndexed { idx, dto ->
            val status = dto.parseStatus?.lowercase().orEmpty()
            if (status.isNotEmpty() && status != "parsed") {
                val acc = dto.accessionNumber?.trim()
                val alreadyListed = acc != null && issues.any { it.accessionNumber == acc }
                if (!alreadyListed) {
                    val ticker = dto.ticker?.trim()?.uppercase().orEmpty().ifEmpty { "UNKNOWN" }
                    issues.add(
                        ParseIssueEntity(
                            id = "filing_issue|$idx|$ticker|${acc.orEmpty()}|$status",
                            company = dto.company?.trim()?.takeIf { it.isNotEmpty() } ?: ticker,
                            ticker = ticker,
                            accessionNumber = acc,
                            status = status,
                            message = dto.parseIssue ?: dto.message ?: dto.error
                                ?: "Filing returned status $status",
                            recordedAtEpochMs = nowMs
                        )
                    )
                }
            }
        }
        return issues
    }

    private fun mapErrorMessage(e: Exception): String = when (e) {
        is UnknownHostException -> "Unable to reach monitoring server. Check your internet connection."
        is SSLException -> "Secure HTTPS connection failed. Verify device network and time."
        is IOException -> "Network timeout or connection interrupted. Cached filings remain available."
        is HttpException -> when (e.code()) {
            in 500..599 -> "SEC monitoring service returned server error (${e.code()})."
            404 -> "Requested monitoring endpoint was not found (404)."
            else -> "Server rejected request (HTTP ${e.code()})."
        }
        else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Unexpected response format from monitoring API."
    }
}
