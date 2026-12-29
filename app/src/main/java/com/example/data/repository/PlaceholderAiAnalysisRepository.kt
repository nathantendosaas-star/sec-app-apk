package com.example.data.repository

import com.example.domain.model.FilingItem
import com.example.domain.model.ParseHealthState
import com.example.domain.model.TerminalFormatters
import com.example.domain.model.TransactionCategory
import com.example.domain.repository.AiAnalysisRepository
import com.example.domain.repository.FilingAiAnalysis

/**
 * Sample / structured fallback implementation used when Firebase AI Logic is not enabled.
 * Presents verified local filing facts in structured research cards without calling an external LLM
 * or storing any client-side API keys.
 */
class PlaceholderAiAnalysisRepository : AiAnalysisRepository {

    override suspend fun analyzeFiling(filing: FilingItem): FilingAiAnalysis {
        val roleText = filing.primaryDisclosedTitle ?: "Role not specified in filing"
        val ownerCountNote = if (filing.additionalOwnersCount > 0) {
            " along with ${filing.additionalOwnersCount} additional reporting owner(s)"
        } else {
            ""
        }

        val purchaseTx = filing.transactions.filter {
            it.category == TransactionCategory.PURCHASE && it.acquiredDisposed != "D"
        }
        val nonPurchaseTx = filing.transactions.filter {
            it.category != TransactionCategory.PURCHASE || it.acquiredDisposed == "D"
        }

        val headline = when {
            filing.parseHealth != ParseHealthState.PARSED ->
                "Sample Summary: Form ${filing.form} for ${filing.companyName} (${filing.ticker}) reported status '${filing.parseStatus}'. Verify the original SEC document before drawing conclusions."
            purchaseTx.isNotEmpty() -> {
                val totalUsd = filing.totalEstimatedPurchaseUsd
                val valueStr = if (totalUsd != null) TerminalFormatters.formatUsd(totalUsd) else "undisclosed value"
                "Sample Summary: ${filing.primaryOwnerName} ($roleText) disclosed ${purchaseTx.size} open-market purchase row(s) (Code P) in ${filing.ticker} totaling $valueStr."
            }
            nonPurchaseTx.isNotEmpty() -> {
                val codes = nonPurchaseTx.map { "${it.displayLabel} (${it.rawCode})" }.distinct().joinToString(", ")
                "Sample Summary: ${filing.primaryOwnerName} ($roleText) disclosed non-purchase activity ($codes) in ${filing.ticker}. These events are distinct from open-market Code P purchases."
            }
            else ->
                "Sample Summary: Form ${filing.form} for ${filing.ticker} contains no extracted transaction rows."
        }

        val mechanics = buildString {
            if (filing.transactions.isEmpty()) {
                append("No transaction lines were extracted by the parser. Open the SEC source filing directly to inspect Table I and Table II.")
            } else {
                filing.transactions.forEachIndexed { idx, tx ->
                    if (idx > 0) append(" ")
                    append("Row ${idx + 1}: ${tx.displayLabel} (Code ${tx.rawCode}) for ${tx.security}, ")
                    append("${TerminalFormatters.formatShares(tx.shares)} at ${TerminalFormatters.formatPricePerShare(tx.pricePerShare)}. ")
                    append("${tx.valueDisclosureText}. ")
                    if (tx.needsSourceReview) {
                        append("Flagged for source review due to transaction code / acquired-disposed indicator mismatch. ")
                    }
                }
            }
        }

        val governance = buildString {
            append("Primary filer: ${filing.primaryOwnerName} ($roleText)$ownerCountNote. ")
            append("Classification tier: ${filing.primaryRoleTier.label}. ")
            if (filing.tenB5One) {
                append("The filing XML indicates a Rule 10b5-1 trading plan disclosure, meaning transactions may follow a pre-scheduled plan.")
            } else {
                append("No Rule 10b5-1 plan flag was detected in the parsed XML metadata.")
            }
        }

        val keyPoints = buildList {
            add("Filing form: Form ${filing.form} · Filed ${TerminalFormatters.formatIsoDate(filing.filingDate)}")
            filing.reportDate?.let { add("Reportable event date: ${TerminalFormatters.formatIsoDate(it)}") }
            add("Transaction count: ${filing.transactions.size} extracted row(s)")
            if (filing.hasQualifyingPurchase) {
                add("Contains a qualifying Code P open-market purchase meeting the priority threshold.")
            } else {
                add("Does not contain a qualifying Code P open-market purchase.")
            }
        }

        val caveats = listOf(
            "Form 4 is a public ownership disclosure, not a buy/sell recommendation or proof of material nonpublic information.",
            "Public filing dates can lag actual transaction dates; inspect footnotes in the SEC source document for full context."
        )

        return FilingAiAnalysis(
            headlineSummary = headline,
            transactionMechanics = mechanics,
            roleAndGovernanceContext = governance,
            keyPoints = keyPoints,
            caveats = caveats,
            requiresFirebaseNotice = "Sample Analysis Active: Live Gemini AI analysis in Android apps built in AI Studio requires enabling Firebase AI Logic. No API key is needed when Firebase AI Logic is enabled."
        )
    }
}
