package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ClassifiedOwner
import com.example.domain.model.ClassifiedTransaction
import com.example.domain.model.FilingItem
import com.example.domain.model.ParseHealthState
import com.example.domain.model.TerminalFormatters
import com.example.domain.model.TransactionCategory
import com.example.ui.AiAnalysisUiState
import com.example.ui.components.AiAnalysisSectionCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.SecLinkButton
import com.example.ui.components.TerminalBadge
import com.example.ui.components.TerminalNoticeBanner
import com.example.ui.components.TransactionCategoryBadge
import com.example.ui.theme.AwardSky
import com.example.ui.theme.AwardSkyBg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeutralBadgeBg
import com.example.ui.theme.PurchaseEmerald
import com.example.ui.theme.PurchaseEmeraldMuted
import com.example.ui.theme.PurchaseEmeraldText
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.ui.theme.WarningOrangeBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilingDetailScreen(
    filing: FilingItem?,
    aiState: AiAnalysisUiState,
    onAnalyzeFiling: (FilingItem) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    Scaffold(
        containerColor = TerminalBg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = filing?.let { "${it.ticker} · Form ${it.form}" } ?: "Filing Detail",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("filing_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TerminalBg)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (filing == null) {
                Text(
                    text = "Filing not found in local storage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header Card
                    item {
                        Surface(
                            color = TerminalSurface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, TerminalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "${filing.companyName} (${filing.ticker})",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Form ${filing.form} · Accession ${filing.accessionNumber}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = TerminalBorder)
                                Spacer(modifier = Modifier.height(10.dp))
                                KeyValueRow("Filing date", TerminalFormatters.formatIsoDate(filing.filingDate))
                                Spacer(modifier = Modifier.height(4.dp))
                                KeyValueRow("Report date", TerminalFormatters.formatIsoDate(filing.reportDate))
                                if (filing.cik.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    KeyValueRow("Company CIK", filing.cik, mono = true)
                                }
                            }
                        }
                    }

                    // Parse warning if applicable
                    if (filing.parseHealth != ParseHealthState.PARSED) {
                        item {
                            TerminalNoticeBanner(
                                title = "Parse status: ${filing.parseStatus}",
                                message = filing.parseIssueMessage
                                    ?: "This filing was retrieved, but its transaction data could not be fully extracted. Inspect the original SEC document below.",
                                isWarning = true
                            )
                        }
                    }

                    // AI Analysis Option & Card
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { onAnalyzeFiling(filing) },
                                enabled = aiState !is AiAnalysisUiState.Loading,
                                border = BorderStroke(1.dp, AwardSky.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("analyze_filing_button")
                            ) {
                                if (aiState is AiAnalysisUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = AwardSky
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Analyzing filing...", color = AwardSky)
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = stringResource(R.string.action_analyze_ai),
                                        tint = AwardSky,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (aiState is AiAnalysisUiState.Success) {
                                            "Refresh AI filing analysis"
                                        } else {
                                            "Analyze filing with AI"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AwardSky
                                    )
                                }
                            }

                            when (aiState) {
                                is AiAnalysisUiState.Success -> {
                                    AiAnalysisSectionCard(analysis = aiState.analysis)
                                }
                                is AiAnalysisUiState.Error -> {
                                    TerminalNoticeBanner(
                                        title = "Analysis error",
                                        message = aiState.message,
                                        isError = true
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }

                    // Reporting People Section
                    item {
                        Text(
                            text = "Reporting people (${filing.owners.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    items(
                        items = filing.owners,
                        key = { it.id }
                    ) { owner ->
                        OwnerDetailCard(owner = owner)
                    }

                    // Transactions Section
                    item {
                        Text(
                            text = "Transactions (${filing.transactions.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    if (filing.transactions.isEmpty()) {
                        item {
                            TerminalNoticeBanner(
                                title = "No transactions extracted",
                                message = "This filing was retrieved, but its transaction data could not be extracted. Open the SEC source filing to inspect the full submission.",
                                isWarning = true
                            )
                        }
                    } else {
                        items(
                            items = filing.transactions,
                            key = { it.id }
                        ) { tx ->
                            TransactionDetailCard(tx = tx)
                        }
                    }

                    // Additional Disclosures
                    item {
                        Surface(
                            color = TerminalSurface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, TerminalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Additional disclosure",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                KeyValueRow(
                                    label = "Rule 10b5-1 plan",
                                    value = if (filing.tenB5One) "Indicated in XML" else "Not indicated"
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                KeyValueRow(label = "Parse status", value = filing.parseStatus, mono = true)
                                if (!filing.parseIssueMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = filing.parseIssueMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarningOrange
                                    )
                                }
                            }
                        }
                    }

                    // Source Links
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Original SEC source",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            if (filing.filingUrl.isNotBlank()) {
                                SecLinkButton(
                                    label = stringResource(R.string.action_open_sec_filing),
                                    url = filing.filingUrl,
                                    isPrimary = true,
                                    context = context,
                                    testTag = "open_sec_filing_button"
                                )
                            } else {
                                Text(
                                    text = "Original SEC filing URL not available in API payload.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            if (!filing.sourceUrl.isNullOrBlank() && filing.sourceUrl != filing.filingUrl) {
                                SecLinkButton(
                                    label = stringResource(R.string.action_open_source_submission),
                                    url = filing.sourceUrl,
                                    isPrimary = false,
                                    context = context,
                                    testTag = "open_source_submission_button"
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnerDetailCard(owner: ClassifiedOwner) {
    Surface(
        color = TerminalSurfaceElevated,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = owner.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                RoleBadge(roleCategory = owner.roleCategory)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = owner.disclosedTitle ?: stringResource(R.string.role_not_specified),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (owner.isOfficer) {
                    TerminalBadge("OFFICER", AwardSkyBg, AwardSky)
                }
                if (owner.isDirector) {
                    TerminalBadge("DIRECTOR", NeutralBadgeBg, TextPrimary)
                }
                if (owner.isTenPercentOwner) {
                    TerminalBadge("10% OWNER", WarningOrangeBg, WarningOrange)
                }
                if (owner.isOther) {
                    TerminalBadge("OTHER", NeutralBadgeBg, TextSecondary)
                }
            }
            if (!owner.otherText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Relationship text: ${owner.otherText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransactionDetailCard(tx: ClassifiedTransaction) {
    Surface(
        color = TerminalSurfaceElevated,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            1.dp,
            if (tx.isPriorityPurchase) PurchaseEmerald.copy(alpha = 0.45f) else TerminalBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TransactionCategoryBadge(
                    category = tx.category,
                    needsSourceReview = tx.needsSourceReview,
                    isDispositionUnclassified =
                        tx.category == TransactionCategory.UNCLASSIFIED && tx.acquiredDisposed == "D"
                )
                if (tx.isPriorityPurchase) {
                    TerminalBadge("PRIORITY PURCHASE", PurchaseEmeraldMuted, PurchaseEmeraldText)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = tx.valueDisclosureText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (tx.category == TransactionCategory.PURCHASE &&
                    tx.acquiredDisposed != "D" &&
                    tx.estimatedValueUsd != null
                ) PurchaseEmeraldText else TextPrimary
            )
            if (tx.needsSourceReview) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Needs source review: verify transaction code and acquired/disposed indicator in SEC source.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningOrange
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = TerminalBorder)
            Spacer(modifier = Modifier.height(10.dp))

            KeyValueRow("Transaction type", "${tx.displayLabel} (Code ${tx.rawCode})")
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow("Security", tx.security)
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow("Transaction date", TerminalFormatters.formatIsoDate(tx.transactionDate))
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow("Shares", TerminalFormatters.formatShares(tx.shares), mono = true)
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow("Price per share", TerminalFormatters.formatPricePerShare(tx.pricePerShare), mono = true)
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow("Estimated value", tx.valueDisclosureText, mono = true)
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow("Acquired / disposed", TerminalFormatters.formatAcquiredDisposed(tx.acquiredDisposed))
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow("Ownership nature", TerminalFormatters.formatOwnershipNature(tx.ownershipNature))
        }
    }
}

@Composable
private fun KeyValueRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
            } else {
                MaterialTheme.typography.bodySmall
            },
            color = TextPrimary,
            modifier = Modifier.weight(0.55f)
        )
    }
}
