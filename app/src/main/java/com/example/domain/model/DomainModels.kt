package com.example.domain.model

import com.example.data.local.FilingWithDetails
import com.example.data.local.OwnerEntity
import com.example.data.local.TransactionEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

enum class TransactionCategory(
    val code: String,
    val displayLabel: String,
    val shortBadge: String
) {
    PURCHASE("P", "Open-market purchase", "OPEN-MARKET PURCHASE · P"),
    SALE("S", "Sale", "SALE · CODE S"),
    GIFT("G", "Gift", "GIFT · CODE G"),
    AWARD("A", "Award / grant", "AWARD · CODE A"),
    OPTION_EXERCISE("M", "Option exercise", "OPTION EXERCISE · M"),
    TAX_WITHHOLDING("F", "Tax withholding / payment", "TAX WITHHOLDING · F"),
    DISPOSITION_TO_ISSUER("D", "Disposition to issuer", "DISPOSITION · D"),
    OTHER("J", "Other transaction", "OTHER · CODE J"),
    UNCLASSIFIED("?", "Unclassified transaction", "UNCLASSIFIED")
}

enum class RoleTier(val priorityRank: Int, val label: String) {
    TIER_1(1, "Tier 1 · C-Suite & Chair"),
    TIER_2(2, "Tier 2 · Senior Executives"),
    TIER_3(3, "Tier 3 · Governance & 10% Owners"),
    UNSPECIFIED(4, "Role not specified")
}

enum class RoleCategory(val badgeLabel: String, val tier: RoleTier) {
    CEO("CEO", RoleTier.TIER_1),
    CFO("CFO", RoleTier.TIER_1),
    CHAIRMAN("Chairman", RoleTier.TIER_1),
    PRESIDENT("President", RoleTier.TIER_2),
    COO("COO", RoleTier.TIER_2),
    GENERAL_COUNSEL("General Counsel", RoleTier.TIER_2),
    CHIEF_OFFICER("Chief Officer", RoleTier.TIER_2),
    EXECUTIVE("Executive", RoleTier.TIER_2),
    DIRECTOR("Director", RoleTier.TIER_3),
    TEN_PERCENT_OWNER("10% Owner", RoleTier.TIER_3),
    UNSPECIFIED("Unspecified", RoleTier.UNSPECIFIED)
}

enum class ParseHealthState {
    PARSED,
    PARSE_EMPTY,
    DOCUMENT_ERROR,
    COMPANY_ERROR,
    OTHER_ISSUE
}

data class ClassifiedTransaction(
    val id: String,
    val security: String,
    val transactionDate: String?,
    val rawCode: String,
    val category: TransactionCategory,
    val displayLabel: String,
    val shares: Double?,
    val pricePerShare: Double?,
    val estimatedValueUsd: Double?,
    val acquiredDisposed: String?,
    val ownershipNature: String?,
    val isPriorityPurchase: Boolean,
    val needsSourceReview: Boolean,
    val valueDisclosureText: String
)

data class ClassifiedOwner(
    val id: String,
    val name: String,
    val disclosedTitle: String?,
    val otherText: String?,
    val isDirector: Boolean,
    val isOfficer: Boolean,
    val isTenPercentOwner: Boolean,
    val isOther: Boolean,
    val roleCategory: RoleCategory,
    val roleTier: RoleTier,
    val seniorityScore: Int
)

data class FilingItem(
    val accessionNumber: String,
    val ticker: String,
    val companyName: String,
    val cik: String,
    val form: String,
    val filingDate: String,
    val reportDate: String?,
    val primaryOwnerName: String,
    val primaryDisclosedTitle: String?,
    val primaryRoleCategory: RoleCategory,
    val primaryRoleTier: RoleTier,
    val additionalOwnersCount: Int,
    val owners: List<ClassifiedOwner>,
    val transactions: List<ClassifiedTransaction>,
    val seniorityScore: Int,
    val priorityInsider: Boolean,
    val tenB5One: Boolean,
    val filingUrl: String,
    val sourceUrl: String?,
    val parseStatus: String,
    val parseHealth: ParseHealthState,
    val parseIssueMessage: String?,
    val hasQualifyingPurchase: Boolean,
    val hasAnyPurchaseCodeP: Boolean,
    val headlineTransaction: ClassifiedTransaction?,
    val totalEstimatedPurchaseUsd: Double?,
    val footnotesText: String? = null
)

data class InsiderPersonSummary(
    val personKey: String,
    val name: String,
    val ticker: String,
    val companyName: String,
    val disclosedTitle: String?,
    val roleCategory: RoleCategory,
    val roleTier: RoleTier,
    val seniorityScore: Int,
    val mostRecentFilingDate: String,
    val mostRecentTransactionDate: String?,
    val filingCount: Int,
    val transactionCodes: List<String>,
    val hasQualifyingPurchase: Boolean,
    val filings: List<FilingItem>
)

sealed interface RefreshOutcome {
    data class Success(
        val statusLabel: String,
        val newFilingsCount: Int,
        val totalFilingsLoaded: Int,
        val parseIssuesCount: Int
    ) : RefreshOutcome

    data class MonitoringPaused(val message: String) : RefreshOutcome
    data class Error(val statusLabel: String, val message: String) : RefreshOutcome
}

object TransactionClassifier {

    fun classify(
        entity: TransactionEntity,
        minPurchaseThresholdUsd: Double = 100_000.0
    ): ClassifiedTransaction {
        val codeUpper = entity.code.trim().uppercase(Locale.US)
        val acquiredDisposed = entity.acquiredDisposed?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }

        val baseCategory = when (codeUpper) {
            "P" -> TransactionCategory.PURCHASE
            "S" -> TransactionCategory.SALE
            "G" -> TransactionCategory.GIFT
            "A" -> TransactionCategory.AWARD
            "M" -> TransactionCategory.OPTION_EXERCISE
            "F" -> TransactionCategory.TAX_WITHHOLDING
            "D" -> TransactionCategory.DISPOSITION_TO_ISSUER
            "J" -> TransactionCategory.OTHER
            else -> TransactionCategory.UNCLASSIFIED
        }

        // Never label an unfamiliar code as an acquisition if acquiredDisposed is "D"
        val isDispositionInconsistent = when {
            baseCategory == TransactionCategory.PURCHASE && acquiredDisposed == "D" -> true
            baseCategory in setOf(
                TransactionCategory.SALE,
                TransactionCategory.TAX_WITHHOLDING,
                TransactionCategory.DISPOSITION_TO_ISSUER
            ) && acquiredDisposed == "A" -> true
            baseCategory == TransactionCategory.OTHER -> true
            else -> false
        }

        val effectiveLabel = when {
            baseCategory == TransactionCategory.UNCLASSIFIED && acquiredDisposed == "D" ->
                "Unclassified disposition"
            baseCategory == TransactionCategory.PURCHASE && acquiredDisposed == "D" ->
                "Disputed transaction (Code P marked D)"
            else -> baseCategory.displayLabel
        }

        // Calculate estimated USD safely using BigDecimal only when both shares and price are valid
        val safeValueUsd: Double? = computeSafeUsdValue(
            apiEstimatedValue = entity.estimatedValueUsd,
            shares = entity.shares,
            pricePerShare = entity.pricePerShare
        )

        val qualifyingPurchase = baseCategory == TransactionCategory.PURCHASE &&
            acquiredDisposed != "D" &&
            (entity.priorityPurchase || (safeValueUsd != null && safeValueUsd >= minPurchaseThresholdUsd))

        val disclosureText = when {
            safeValueUsd != null && safeValueUsd > 0.0 ->
                "${TerminalFormatters.formatUsd(safeValueUsd)} estimated value"
            baseCategory == TransactionCategory.GIFT && (entity.pricePerShare == null || entity.pricePerShare == 0.0) ->
                "No consideration reported"
            entity.pricePerShare == null || entity.shares == null ->
                "Value not disclosed"
            else -> "Value not disclosed"
        }

        return ClassifiedTransaction(
            id = entity.id,
            security = entity.security?.takeIf { it.isNotBlank() } ?: "Security not specified",
            transactionDate = entity.transactionDate?.takeIf { it.isNotBlank() },
            rawCode = codeUpper.ifEmpty { "?" },
            category = baseCategory,
            displayLabel = effectiveLabel,
            shares = entity.shares?.takeIf { it.isFinite() },
            pricePerShare = entity.pricePerShare?.takeIf { it.isFinite() },
            estimatedValueUsd = safeValueUsd,
            acquiredDisposed = acquiredDisposed,
            ownershipNature = entity.ownershipNature?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() },
            isPriorityPurchase = qualifyingPurchase,
            needsSourceReview = isDispositionInconsistent,
            valueDisclosureText = disclosureText
        )
    }

    fun computeSafeUsdValue(
        apiEstimatedValue: Double?,
        shares: Double?,
        pricePerShare: Double?
    ): Double? {
        if (apiEstimatedValue != null && apiEstimatedValue.isFinite() && apiEstimatedValue > 0.0) {
            return BigDecimal.valueOf(apiEstimatedValue)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        }
        if (shares != null && shares.isFinite() && shares > 0.0 &&
            pricePerShare != null && pricePerShare.isFinite() && pricePerShare > 0.0
        ) {
            return BigDecimal.valueOf(shares)
                .multiply(BigDecimal.valueOf(pricePerShare))
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        }
        return null
    }
}

object RoleClassifier {

    fun classifyOwner(owner: OwnerEntity): ClassifiedOwner {
        val title = owner.officerTitle?.trim()?.takeIf { it.isNotEmpty() }
        val category = classifyCategory(
            officerTitle = title,
            isDirector = owner.isDirector,
            isOfficer = owner.isOfficer,
            isTenPercentOwner = owner.isTenPercentOwner
        )
        return ClassifiedOwner(
            id = owner.id,
            name = owner.name,
            disclosedTitle = title,
            otherText = owner.otherText?.trim()?.takeIf { it.isNotEmpty() },
            isDirector = owner.isDirector,
            isOfficer = owner.isOfficer,
            isTenPercentOwner = owner.isTenPercentOwner,
            isOther = owner.isOther,
            roleCategory = category,
            roleTier = category.tier,
            seniorityScore = owner.seniorityScore
        )
    }

    fun classifyCategory(
        officerTitle: String?,
        isDirector: Boolean,
        isOfficer: Boolean,
        isTenPercentOwner: Boolean
    ): RoleCategory {
        val normalized = officerTitle.orEmpty().lowercase(Locale.US)
        return when {
            normalized.contains("chief executive") || Regex("\\bceo\\b").containsMatchIn(normalized) ->
                RoleCategory.CEO
            normalized.contains("chief financial") || Regex("\\bcfo\\b").containsMatchIn(normalized) ->
                RoleCategory.CFO
            normalized.contains("chair") ->
                RoleCategory.CHAIRMAN
            normalized.contains("chief operating") || Regex("\\bcoo\\b").containsMatchIn(normalized) ->
                RoleCategory.COO
            normalized.contains("president") && !normalized.contains("vice president") ->
                RoleCategory.PRESIDENT
            normalized.contains("general counsel") ->
                RoleCategory.GENERAL_COUNSEL
            normalized.contains("chief ") ->
                RoleCategory.CHIEF_OFFICER
            isOfficer || normalized.contains("vice president") || normalized.contains("executive") ->
                RoleCategory.EXECUTIVE
            isDirector ->
                RoleCategory.DIRECTOR
            isTenPercentOwner ->
                RoleCategory.TEN_PERCENT_OWNER
            else ->
                RoleCategory.UNSPECIFIED
        }
    }
}

object FilingDomainMapper {

    fun toDomain(
        details: FilingWithDetails,
        minPurchaseThresholdUsd: Double = 100_000.0
    ): FilingItem {
        val f = details.filing
        val owners = details.owners
            .sortedWith(compareBy<OwnerEntity> { it.ownerOrder }.thenByDescending { it.seniorityScore })
            .map { RoleClassifier.classifyOwner(it) }

        val transactions = details.transactions
            .sortedBy { it.rowOrder }
            .map { TransactionClassifier.classify(it, minPurchaseThresholdUsd) }

        val primaryOwner = owners.maxByOrNull { it.seniorityScore }
        val primaryTitle = if (owners.isNotEmpty()) {
            primaryOwner?.disclosedTitle
        } else {
            f.officerTitle?.trim()?.takeIf { it.isNotEmpty() }
        }
        val primaryRoleCategory = primaryOwner?.roleCategory ?: RoleClassifier.classifyCategory(
            officerTitle = primaryTitle,
            isDirector = false,
            isOfficer = !primaryTitle.isNullOrBlank(),
            isTenPercentOwner = false
        )

        val parseHealth = when (f.parseStatus.lowercase(Locale.US)) {
            "parsed" -> ParseHealthState.PARSED
            "parse_empty" -> ParseHealthState.PARSE_EMPTY
            "document_error" -> ParseHealthState.DOCUMENT_ERROR
            "company_error" -> ParseHealthState.COMPANY_ERROR
            else -> ParseHealthState.OTHER_ISSUE
        }

        val hasQualifyingPurchase = transactions.any { it.isPriorityPurchase }
        val hasAnyPurchaseP = transactions.any {
            it.category == TransactionCategory.PURCHASE && it.acquiredDisposed != "D"
        }

        val headlineTransaction = transactions.firstOrNull { it.isPriorityPurchase }
            ?: transactions.firstOrNull { it.category == TransactionCategory.PURCHASE }
            ?: transactions.maxByOrNull { it.estimatedValueUsd ?: it.shares ?: 0.0 }

        val purchaseValues = transactions
            .filter { it.category == TransactionCategory.PURCHASE && it.acquiredDisposed != "D" }
            .mapNotNull { it.estimatedValueUsd }
        val totalPurchaseUsd = if (purchaseValues.isNotEmpty()) purchaseValues.sum() else null

        return FilingItem(
            accessionNumber = f.accessionNumber,
            ticker = f.ticker,
            companyName = f.companyName,
            cik = f.cik,
            form = f.form,
            filingDate = f.filingDate,
            reportDate = f.reportDate?.takeIf { it.isNotBlank() },
            primaryOwnerName = primaryOwner?.name ?: f.ownerName,
            primaryDisclosedTitle = primaryTitle,
            primaryRoleCategory = primaryRoleCategory,
            primaryRoleTier = primaryRoleCategory.tier,
            additionalOwnersCount = (owners.size - 1).coerceAtLeast(0),
            owners = owners,
            transactions = transactions,
            seniorityScore = f.seniorityScore,
            priorityInsider = f.priorityInsider,
            tenB5One = f.tenB5One,
            filingUrl = f.filingUrl,
            sourceUrl = f.sourceUrl?.takeIf { it.isNotBlank() },
            parseStatus = f.parseStatus,
            parseHealth = parseHealth,
            parseIssueMessage = f.parseIssueMessage?.takeIf { it.isNotBlank() },
            hasQualifyingPurchase = hasQualifyingPurchase,
            hasAnyPurchaseCodeP = hasAnyPurchaseP,
            headlineTransaction = headlineTransaction,
            totalEstimatedPurchaseUsd = totalPurchaseUsd,
            footnotesText = f.footnotesText
        )
    }

    fun groupInsiders(filings: List<FilingItem>): List<InsiderPersonSummary> {
        // Group by normalized owner name + ticker so one person with multiple filings gets one card
        val grouped = linkedMapOf<String, MutableList<FilingItem>>()
        for (filing in filings) {
            val ownersForGrouping = if (filing.owners.isNotEmpty()) {
                filing.owners
            } else {
                listOf(
                    ClassifiedOwner(
                        id = "${filing.accessionNumber}_primary",
                        name = filing.primaryOwnerName,
                        disclosedTitle = filing.primaryDisclosedTitle,
                        otherText = null,
                        isDirector = filing.primaryRoleCategory == RoleCategory.DIRECTOR,
                        isOfficer = filing.primaryRoleTier in listOf(RoleTier.TIER_1, RoleTier.TIER_2),
                        isTenPercentOwner = filing.primaryRoleCategory == RoleCategory.TEN_PERCENT_OWNER,
                        isOther = false,
                        roleCategory = filing.primaryRoleCategory,
                        roleTier = filing.primaryRoleTier,
                        seniorityScore = filing.seniorityScore
                    )
                )
            }
            for (owner in ownersForGrouping) {
                val key = "${filing.ticker.uppercase(Locale.US)}::${owner.name.trim().lowercase(Locale.US)}"
                grouped.getOrPut(key) { mutableListOf() }.add(filing)
            }
        }

        return grouped.entries.map { (key, personFilings) ->
            val sortedFilings = personFilings.distinctBy { it.accessionNumber }
                .sortedByDescending { it.filingDate }
            val latest = sortedFilings.first()
            val matchingOwners = sortedFilings.flatMap { it.owners }.filter {
                "${latest.ticker.uppercase(Locale.US)}::${it.name.trim().lowercase(Locale.US)}" == key
            }
            val bestOwner = matchingOwners.maxByOrNull { it.seniorityScore }
            val allTransactions = sortedFilings.flatMap { it.transactions }
            val distinctCodes = allTransactions.map { it.rawCode }.distinct()
            val latestTxDate = allTransactions.mapNotNull { it.transactionDate }.maxOrNull()

            InsiderPersonSummary(
                personKey = key,
                name = bestOwner?.name ?: latest.primaryOwnerName,
                ticker = latest.ticker,
                companyName = latest.companyName,
                disclosedTitle = bestOwner?.disclosedTitle ?: latest.primaryDisclosedTitle,
                roleCategory = bestOwner?.roleCategory ?: latest.primaryRoleCategory,
                roleTier = bestOwner?.roleTier ?: latest.primaryRoleTier,
                seniorityScore = bestOwner?.seniorityScore ?: latest.seniorityScore,
                mostRecentFilingDate = latest.filingDate,
                mostRecentTransactionDate = latestTxDate ?: latest.reportDate,
                filingCount = sortedFilings.size,
                transactionCodes = distinctCodes,
                hasQualifyingPurchase = sortedFilings.any { it.hasQualifyingPurchase },
                filings = sortedFilings
            )
        }.sortedWith(
            compareBy<InsiderPersonSummary> { it.roleTier.priorityRank }
                .thenByDescending { it.hasQualifyingPurchase }
                .thenByDescending { it.seniorityScore }
                .thenByDescending { it.mostRecentFilingDate }
        )
    }
}

object TerminalFormatters {

    fun formatUsd(amount: Double, compact: Boolean = false): String {
        if (!amount.isFinite()) return "Not available"
        if (compact) {
            return when {
                amount >= 1_000_000_000.0 -> String.format(Locale.US, "$%.2fB", amount / 1_000_000_000.0)
                amount >= 1_000_000.0 -> String.format(Locale.US, "$%.2fM", amount / 1_000_000.0)
                amount >= 10_000.0 -> String.format(Locale.US, "$%.0fK", amount / 1_000.0)
                else -> formatUsd(amount, compact = false)
            }
        }
        val formatter = NumberFormat.getCurrencyInstance(Locale.US)
        val roundedWhole = amount % 1.0 == 0.0
        formatter.maximumFractionDigits = if (roundedWhole) 0 else 2
        formatter.minimumFractionDigits = if (roundedWhole) 0 else 2
        return formatter.format(BigDecimal.valueOf(amount))
    }

    fun formatPricePerShare(price: Double?): String {
        if (price == null || !price.isFinite() || price <= 0.0) return "Price not disclosed"
        val formatter = NumberFormat.getCurrencyInstance(Locale.US)
        formatter.minimumFractionDigits = 2
        formatter.maximumFractionDigits = 2
        return "${formatter.format(BigDecimal.valueOf(price))} / sh"
    }

    fun formatShares(shares: Double?): String {
        if (shares == null || !shares.isFinite()) return "Shares not disclosed"
        val isWhole = shares % 1.0 == 0.0
        val formatter = NumberFormat.getNumberInstance(Locale.US)
        formatter.maximumFractionDigits = if (isWhole) 0 else 2
        return "${formatter.format(BigDecimal.valueOf(shares))} shares"
    }

    fun formatIsoDate(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return "Not available"
        return try {
            val parsed = LocalDate.parse(isoDate.take(10))
            parsed.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatEpochMsLocal(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "Not yet synced"
        return try {
            val instant = Instant.ofEpochMilli(epochMs)
            val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withZone(ZoneId.systemDefault())
            formatter.format(instant)
        } catch (_: Exception) {
            "Not available"
        }
    }

    fun formatAcquiredDisposed(code: String?): String = when (code?.uppercase(Locale.US)) {
        "A" -> "Acquired (A)"
        "D" -> "Disposed (D)"
        null, "" -> "Not disclosed"
        else -> code
    }

    fun formatOwnershipNature(code: String?): String = when (code?.uppercase(Locale.US)) {
        "D" -> "Direct (D)"
        "I" -> "Indirect (I)"
        null, "" -> "Not disclosed"
        else -> code
    }
}
