package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.TerminalFormatters
import com.example.ui.SecMonitorUiState
import com.example.ui.components.FilingCard
import com.example.ui.components.MetricTile
import com.example.ui.components.TerminalBadge
import com.example.ui.components.TerminalNoticeBanner
import com.example.ui.theme.ErrorRedBg
import com.example.ui.theme.PurchaseEmerald
import com.example.ui.theme.PurchaseEmeraldMuted
import com.example.ui.theme.PurchaseEmeraldText
import com.example.ui.theme.SaleCrimson
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.ui.theme.WarningOrangeBg

@Composable
fun OverviewScreen(
    uiState: SecMonitorUiState,
    onRefreshNow: () -> Unit,
    onOpenFiling: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.preferences
    val hasHealthIssue = prefs.lastHealthOk == false || !prefs.lastRefreshError.isNullOrBlank()
    val statusBadgeText = when {
        uiState.isRefreshing -> prefs.lastRefreshStatus.uppercase()
        hasHealthIssue -> "CONNECTION ISSUE"
        prefs.lastHealthOk == true -> "CONNECTED"
        else -> "CHECKING"
    }
    val statusColors = when {
        uiState.isRefreshing -> WarningOrangeBg to WarningOrange
        hasHealthIssue -> ErrorRedBg to SaleCrimson
        prefs.lastHealthOk == true -> PurchaseEmeraldMuted to PurchaseEmeraldText
        else -> WarningOrangeBg to WarningOrange
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("overview_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NATHAN TERMINAL",
                            style = MaterialTheme.typography.labelMedium,
                            color = PurchaseEmeraldText
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.screen_title_overview),
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TerminalBadge(
                        text = statusBadgeText,
                        containerColor = statusColors.first,
                        contentColor = statusColors.second
                    )
                }
            }

            if (!prefs.monitoringEnabled) {
                item {
                    TerminalNoticeBanner(
                        title = "Remote monitoring paused",
                        message = "Monitoring is currently disabled in the live Cloudflare configuration. Cached local history remains viewable.",
                        isWarning = true
                    )
                }
            }

            if (!prefs.lastRefreshError.isNullOrBlank()) {
                item {
                    TerminalNoticeBanner(
                        title = "Showing cached data · ${prefs.lastRefreshStatus}",
                        message = prefs.lastRefreshError,
                        isError = true,
                        actionLabel = "Retry sync",
                        onAction = onRefreshNow
                    )
                }
            } else if (!prefs.apiVersionWarning.isNullOrBlank()) {
                item {
                    TerminalNoticeBanner(
                        title = "API compatibility notice",
                        message = prefs.apiVersionWarning,
                        isWarning = true
                    )
                }
            }

            if (!uiState.transientBannerMessage.isNullOrBlank() && prefs.lastRefreshError.isNullOrBlank()) {
                item {
                    TerminalNoticeBanner(
                        title = "Sync status",
                        message = uiState.transientBannerMessage
                    )
                }
            }

            // Last refresh & Refresh now button
            item {
                Surface(
                    color = TerminalSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Last successful refresh",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = TerminalFormatters.formatEpochMsLocal(prefs.lastSuccessfulRefreshMs),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Status: ${prefs.lastRefreshStatus} · Lookback: ${prefs.selectedLookbackDays}d",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onRefreshNow,
                            enabled = !uiState.isRefreshing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PurchaseEmerald,
                                contentColor = Color(0xFF06110A),
                                disabledContainerColor = PurchaseEmeraldMuted,
                                disabledContentColor = PurchaseEmeraldText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("refresh_now_button")
                        ) {
                            if (uiState.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = PurchaseEmeraldText
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${prefs.lastRefreshStatus}...",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh_now),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_refresh_now),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // 2x2 Metric Grid (never fabricate metrics; show em-dash when unavailable)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "Enabled companies",
                            value = if (uiState.companies.isNotEmpty()) {
                                uiState.enabledCompaniesCount.toString()
                            } else "—",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Filings checked",
                            value = prefs.latestFilingsCheckedCount?.toString() ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "Priority filings",
                            value = prefs.latestPriorityFilingsCount?.toString()
                                ?: if (uiState.allFilings.isNotEmpty()) uiState.allFilings.size.toString() else "—",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Qualifying Code P buys",
                            value = if (prefs.lastSuccessfulRefreshMs != null || uiState.allFilings.isNotEmpty()) {
                                uiState.qualifyingPurchaseTxCount.toString()
                            } else "—",
                            accentColor = if (uiState.qualifyingPurchaseTxCount > 0) {
                                PurchaseEmeraldText
                            } else TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Informational scope note
            item {
                Text(
                    text = "Public Form 4 disclosures in the selected ${prefs.selectedLookbackDays}-day lookback window. Non-purchase codes (G, A, M, S, F, D, J) are labeled separately and never presented as open-market purchases. Research tool only; not investment advice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            // Latest activity header
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Latest activity",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }

            if (uiState.allFilings.isEmpty()) {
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
                                imageVector = Icons.Outlined.Inbox,
                                contentDescription = "No filings",
                                tint = TextMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (uiState.isRefreshing) {
                                    "Retrieving SEC Form 4 filings..."
                                } else {
                                    "No filings cached for the current lookback window"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap Refresh now to query the monitoring backend or increase the lookback window in Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.allFilings.take(8),
                    key = { it.accessionNumber }
                ) { filing ->
                    FilingCard(
                        filing = filing,
                        onViewFiling = { onOpenFiling(filing.accessionNumber) }
                    )
                }
            }
        }
    }
}
