package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class AssistantChatRequest(
    val conversationId: String,
    val message: String,
    val history: List<AssistantChatTurn>,
    val filingContext: String,
    val savedMemory: String,
    val mode: String = "chat"
)

@JsonClass(generateAdapter = true)
data class AssistantChatTurn(
    val role: String,
    val content: String
)

@JsonClass(generateAdapter = true)
data class AssistantChatResponse(
    val ok: Boolean? = null,
    val reply: String? = null,
    val error: String? = null,
    val headlineSummary: String? = null,
    val transactionMechanics: String? = null,
    val roleAndGovernanceContext: String? = null,
    val keyPoints: List<String>? = null,
    val caveats: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class DailyReportsResponse(
    val ok: Boolean? = null,
    val reports: List<DailyReportDto>? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class DailyReportDto(
    val id: String? = null,
    @Json(name = "report_date") val reportDate: String? = null,
    @Json(name = "generated_at_epoch_ms") val generatedAtEpochMs: Long? = null,
    @Json(name = "filing_count") val filingCount: Int? = null,
    val markdown: String? = null,
    @Json(name = "accession_numbers") val accessionNumbers: List<String>? = null
)
