package com.example.data.repository

import com.example.data.local.DeviceAuthStore
import com.example.data.remote.AssistantChatRequest
import com.example.data.remote.SecMonitorApiService
import com.example.domain.model.FilingItem
import com.example.domain.model.TerminalFormatters
import com.example.domain.repository.AiAnalysisRepository
import com.example.domain.repository.FilingAiAnalysis

class GeminiAiAnalysisRepository(
    private val api: SecMonitorApiService,
    private val authStore: DeviceAuthStore
) : AiAnalysisRepository {
    override suspend fun analyzeFiling(filing: FilingItem): FilingAiAnalysis {
        val token = authStore.getToken()
            ?: throw IllegalStateException("Connect your personal assistant token in the AI tab first.")
        val context = buildString {
            append("Company: ${filing.companyName} (${filing.ticker}); CIK ${filing.cik}. ")
            append("Form ${filing.form}; filed ${filing.filingDate}; report date ${filing.reportDate ?: "not disclosed"}. ")
            append("Accession: ${filing.accessionNumber}. SEC source: ${filing.filingUrl}. ")
            append("Rule 10b5-1 plan flag: ${filing.tenB5One}. ")
            filing.owners.forEach { owner ->
                append("\nReporting owner: ${owner.name}; title: ${owner.disclosedTitle ?: "not disclosed"}; ")
                append("director=${owner.isDirector}, officer=${owner.isOfficer}, 10% owner=${owner.isTenPercentOwner}; ")
                append("seniority tier=${owner.roleTier.label}.")
            }
            filing.transactions.forEach { tx ->
                append("\nTransaction: code ${tx.rawCode} / ${tx.displayLabel}; security ${tx.security}; ")
                append("date ${tx.transactionDate ?: "not disclosed"}; shares ${tx.shares?.let { TerminalFormatters.formatShares(it) } ?: "not disclosed"}; ")
                append("price ${tx.pricePerShare?.let { TerminalFormatters.formatPricePerShare(it) } ?: "not disclosed"}; ")
                append("estimated value ${tx.estimatedValueUsd?.let { TerminalFormatters.formatUsd(it) } ?: "not disclosed"}; ")
                append("acquired/disposed ${tx.acquiredDisposed ?: "not disclosed"}; ownership ${tx.ownershipNature ?: "not disclosed"}.")
            }
            append("\nFootnotes: ${filing.footnotesText ?: "Not supplied by the SEC API parser."}")
        }
        val response = api.sendAssistantChat(
            authorization = "Bearer $token",
            request = AssistantChatRequest(
                conversationId = "filing-${filing.accessionNumber}",
                message = "Analyze this SEC filing. Explain the transaction mechanics, reporting owners and seniority, footnotes and plan disclosures, and any material caveats. Do not infer missing values. Return structured filing-analysis fields.",
                history = emptyList(),
                filingContext = context,
                savedMemory = "",
                mode = "filing_analysis"
            )
        )
        val headline = response.headlineSummary ?: response.reply
            ?: throw IllegalStateException(response.error ?: "Gemini returned no filing analysis.")
        return FilingAiAnalysis(
            headlineSummary = headline,
            transactionMechanics = response.transactionMechanics ?: "Transaction mechanics were not returned as a separate field.",
            roleAndGovernanceContext = response.roleAndGovernanceContext ?: "Role context was not returned as a separate field.",
            keyPoints = response.keyPoints.orEmpty(),
            caveats = response.caveats.orEmpty(),
            requiresFirebaseNotice = null
        )
    }
}
