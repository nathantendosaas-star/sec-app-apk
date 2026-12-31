package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val ok: Boolean? = null,
    val service: String? = null,
    val version: Int? = null,
    val timestamp: String? = null
)

@JsonClass(generateAdapter = true)
data class MonitorConfig(
    val version: Int? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    val monitoring: MonitoringSettings? = null,
    val companies: List<CompanyConfig>? = null,
    val filters: MonitorFilters? = null
)

@JsonClass(generateAdapter = true)
data class MonitoringSettings(
    val enabled: Boolean? = null,
    @Json(name = "filing_types") val filingTypes: List<String>? = null,
    @Json(name = "lookback_days") val lookbackDays: Int? = null,
    @Json(name = "max_filings_per_company") val maxFilingsPerCompany: Int? = null
)

@JsonClass(generateAdapter = true)
data class CompanyConfig(
    val name: String? = null,
    val ticker: String? = null,
    val cik: String? = null,
    val enabled: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class MonitorFilters(
    @Json(name = "priority_transaction_codes") val priorityTransactionCodes: List<String>? = null,
    @Json(name = "track_other_codes") val trackOtherCodes: List<String>? = null,
    @Json(name = "minimum_purchase_value_usd") val minimumPurchaseValueUsd: Double? = null,
    @Json(name = "flag_10b5_1_plans") val flag10b51Plans: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class FilingsResponse(
    val ok: Boolean? = null,
    val apiVersion: Int? = null,
    val checkedAt: String? = null,
    val lookbackDays: Int? = null,
    val companiesChecked: Int? = null,
    val filingCount: Int? = null,
    val priorityInsiderFilingCount: Int? = null,
    val returnedPriorityFilings: Int? = null,
    val excludedNonPriorityFilings: Int? = null,
    val selectionNote: String? = null,
    val filings: List<FilingDto>? = null,
    val parseIssues: List<ParseIssueDto>? = null,
    val error: String? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class FilingDto(
    val company: String? = null,
    val ticker: String? = null,
    val cik: String? = null,
    val form: String? = null,
    val accessionNumber: String? = null,
    val filingDate: String? = null,
    val reportDate: String? = null,
    val ownerName: String? = null,
    val officerTitle: String? = null,
    val owners: List<OwnerDto>? = null,
    val priorityOwners: List<OwnerDto>? = null,
    val seniorityScore: Int? = null,
    val priorityInsider: Boolean? = null,
    val tenB5One: Boolean? = null,
    val filingUrl: String? = null,
    val sourceUrl: String? = null,
    val transactions: List<TransactionDto>? = null,
    val footnotes: List<String>? = null,
    val parseStatus: String? = null,
    val parseIssue: String? = null,
    val error: String? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class OwnerDto(
    val name: String? = null,
    val officerTitle: String? = null,
    val otherText: String? = null,
    val isDirector: Boolean? = null,
    val isOfficer: Boolean? = null,
    val isTenPercentOwner: Boolean? = null,
    val isOther: Boolean? = null,
    val seniorityScore: Int? = null
)

@JsonClass(generateAdapter = true)
data class TransactionDto(
    val security: String? = null,
    val transactionDate: String? = null,
    val code: String? = null,
    val codeMeaning: String? = null,
    val shares: Double? = null,
    val pricePerShare: Double? = null,
    val estimatedValueUsd: Double? = null,
    val acquiredDisposed: String? = null,
    val ownershipNature: String? = null,
    val priorityPurchase: Boolean? = null,
    val tableType: String? = null
)

@JsonClass(generateAdapter = true)
data class ParseIssueDto(
    val company: String? = null,
    val ticker: String? = null,
    val cik: String? = null,
    val accessionNumber: String? = null,
    val parseStatus: String? = null,
    val status: String? = null,
    val error: String? = null,
    val message: String? = null
)
