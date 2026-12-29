package com.example.domain.repository

import com.example.domain.model.FilingItem

data class FilingAiAnalysis(
    val headlineSummary: String,
    val transactionMechanics: String,
    val roleAndGovernanceContext: String,
    val keyPoints: List<String>,
    val caveats: List<String>,
    val requiresFirebaseNotice: String?
)

interface AiAnalysisRepository {
    suspend fun analyzeFiling(filing: FilingItem): FilingAiAnalysis
}
