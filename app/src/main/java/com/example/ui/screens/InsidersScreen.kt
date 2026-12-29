package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.InsiderPersonSummary
import com.example.domain.model.TerminalFormatters
import com.example.ui.InsiderRoleFilter
import com.example.ui.InsiderTxFilter
import com.example.ui.SecMonitorUiState
import com.example.ui.components.RoleBadge
import com.example.ui.components.TerminalBadge
import com.example.ui.theme.AwardSky
import com.example.ui.theme.AwardSkyBg
import com.example.ui.theme.NeutralBadgeBg
import com.example.ui.theme.PurchaseEmerald
import com.example.ui.theme.PurchaseEmeraldMuted
import com.example.ui.theme.PurchaseEmeraldText
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun InsidersScreen(
    uiState: SecMonitorUiState,
    onSelectTicker: (String?) -> Unit,
    onSelectRole: (InsiderRoleFilter) -> Unit,
    onSelectTxFilter: (InsiderTxFilter) -> Unit,
    onOpenPerson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tickers = uiState.companies.map { it.ticker }.distinct()
        .ifEmpty { uiState.allInsiders.map { it.ticker }.distinct() }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Reporting Insiders",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Filing-based view of senior executives, directors, and 10% owners active in the ${uiState.preferences.selectedLookbackDays}-day lookback window (not a complete company roster).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            // Company filter row
            if (tickers.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.insiderTickerFilter == null,
                            onClick = { onSelectTicker(null) },
                            label = { Text("All companies") },
                            colors = terminalChipColors(),
                            modifier = Modifier.testTag("insider_filter_all_companies")
                        )
                        tickers.forEach { ticker ->
                            FilterChip(
                                selected = uiState.insiderTickerFilter == ticker,
                                onClick = {
                                    onSelectTicker(if (uiState.insiderTickerFilter == ticker) null else ticker)
                                },
                                label = { Text(ticker) },
                                colors = terminalChipColors(),
                                modifier = Modifier.testTag("insider_filter_company_$ticker")
                            )
                        }
                    }
                }
            }

            // Role tier filter row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InsiderRoleFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = uiState.insiderRoleFilter == filter,
                            onClick = { onSelectRole(filter) },
                            label = { Text(filter.label) },
                            colors = terminalChipColors(),
                            modifier = Modifier.testTag("insider_role_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // Transaction type filter row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InsiderTxFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = uiState.insiderTxFilter == filter,
                            onClick = { onSelectTxFilter(filter) },
                            label = { Text(filter.label) },
                            colors = terminalChipColors(),
                            modifier = Modifier.testTag("insider_tx_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (uiState.filteredInsiders.isEmpty()) {
                item {
                    Surface(
                        color = TerminalSurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, TerminalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Group,
                                contentDescription = "No insiders",
                                tint = TextMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No reporting insiders match these filters",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Adjust the company, role tier, or transaction filters, or refresh filings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.filteredInsiders,
                    key = { it.personKey }
                ) { person ->
                    InsiderPersonCard(
                        person = person,
                        onClick = { onOpenPerson(person.personKey) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsiderPersonCard(
    person: InsiderPersonSummary,
    onClick: () -> Unit
) {
    Surface(
        color = TerminalSurfaceElevated,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            1.dp,
            if (person.hasQualifyingPurchase) PurchaseEmerald.copy(alpha = 0.45f) else TerminalBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("insider_card_${person.personKey}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${person.companyName} · ${person.ticker}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                RoleBadge(roleCategory = person.roleCategory)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = person.name,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = person.disclosedTitle ?: stringResource(R.string.role_not_specified),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (person.hasQualifyingPurchase) {
                    TerminalBadge(
                        text = "QUALIFYING CODE P BUY",
                        containerColor = PurchaseEmeraldMuted,
                        contentColor = PurchaseEmeraldText
                    )
                }
                if (person.filingCount > 1) {
                    TerminalBadge(
                        text = "${person.filingCount} FILINGS",
                        containerColor = AwardSkyBg,
                        contentColor = AwardSky
                    )
                }
                if (person.transactionCodes.isNotEmpty()) {
                    TerminalBadge(
                        text = "CODES: ${person.transactionCodes.joinToString(", ")}",
                        containerColor = NeutralBadgeBg,
                        contentColor = TextSecondary
                    )
                } else {
                    TerminalBadge(
                        text = "NO EXTRACTED CODES",
                        containerColor = NeutralBadgeBg,
                        contentColor = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = TerminalBorder)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Latest filed: ${TerminalFormatters.formatIsoDate(person.mostRecentFilingDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (!person.mostRecentTransactionDate.isNullOrBlank()) {
                    Text(
                        text = "Event: ${TerminalFormatters.formatIsoDate(person.mostRecentTransactionDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
fun terminalChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = TerminalSurface,
    labelColor = TextSecondary,
    selectedContainerColor = PurchaseEmeraldMuted,
    selectedLabelColor = PurchaseEmeraldText
)
