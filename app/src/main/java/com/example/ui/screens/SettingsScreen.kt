package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.domain.model.TerminalFormatters
import com.example.ui.SecMonitorUiState
import com.example.ui.components.TerminalBadge
import com.example.ui.components.TerminalNoticeBanner
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedBg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeutralBadgeBg
import com.example.ui.theme.PurchaseEmerald
import com.example.ui.theme.PurchaseEmeraldMuted
import com.example.ui.theme.PurchaseEmeraldText
import com.example.ui.theme.SaleCrimson
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SecMonitorUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSelectLookbackDays: (Int) -> Unit,
    onSelectRefreshInterval: (Long) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleNotifyRetrievalIssues: (Boolean) -> Unit,
    onTestConnection: () -> Unit,
    onRefreshNow: () -> Unit,
    onClearLocalCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.preferences
    var showClearDialog by remember { mutableStateOf(false) }

    val lookbackChoices = listOf(1, 3, 7, 14, 30)
    val intervalChoices = listOf(
        15L to "15 min",
        30L to "30 min",
        60L to "1 hour",
        180L to "3 hours",
        360L to "6 hours"
    )

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = TerminalSurfaceElevated,
            title = { Text("Clear local filing cache?", color = TextPrimary) },
            text = {
                Text(
                    text = "This removes all locally saved Form 4 filings, owners, transactions, and parse issue records from this device. Remote Cloudflare configuration is unaffected.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearLocalCache()
                    },
                    modifier = Modifier.testTag("confirm_clear_cache_button")
                ) {
                    Text("Clear cache", color = SaleCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = TextPrimary)
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            if (!uiState.transientBannerMessage.isNullOrBlank()) {
                item {
                    TerminalNoticeBanner(
                        title = "Status",
                        message = uiState.transientBannerMessage
                    )
                }
            }

            // Remote Configuration (Read-only)
            item {
                Surface(
                    color = TerminalSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Remote monitoring config",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            TerminalBadge(
                                text = if (prefs.monitoringEnabled) "ENABLED" else "PAUSED",
                                containerColor = if (prefs.monitoringEnabled) PurchaseEmeraldMuted else ErrorRedBg,
                                contentColor = if (prefs.monitoringEnabled) PurchaseEmeraldText else SaleCrimson
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Watchlist and monitoring rules are managed remotely on the Cloudflare Worker backend and cannot be edited from this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        if (!prefs.remoteConfigUpdatedAt.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Config updated: ${prefs.remoteConfigUpdatedAt} · Large buy threshold: ${TerminalFormatters.formatUsd(prefs.remoteMinPurchaseUsd)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (uiState.companies.isEmpty()) {
                            Text(
                                text = "No company configuration cached yet. Run Refresh now to fetch /config.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            uiState.companies.forEachIndexed { idx, company ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = TerminalBorder,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${company.name} (${company.ticker})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary
                                        )
                                        if (company.cik.isNotBlank()) {
                                            Text(
                                                text = "CIK ${company.cik}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = TextMuted
                                            )
                                        }
                                    }
                                    TerminalBadge(
                                        text = if (company.enabled) "ACTIVE" else "DISABLED",
                                        containerColor = if (company.enabled) PurchaseEmeraldMuted else NeutralBadgeBg,
                                        contentColor = if (company.enabled) PurchaseEmeraldText else TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Lookback Period Selector
            item {
                Surface(
                    color = TerminalSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Lookback period",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sent as the days query parameter when fetching SEC Form 4 filings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            lookbackChoices.forEach { days ->
                                FilterChip(
                                    selected = prefs.selectedLookbackDays == days,
                                    onClick = { onSelectLookbackDays(days) },
                                    label = { Text("$days day${if (days == 1) "" else "s"}") },
                                    colors = terminalChipColors(),
                                    modifier = Modifier.testTag("lookback_chip_$days")
                                )
                            }
                        }
                    }
                }
            }

            // Background Refresh Frequency
            item {
                Surface(
                    color = TerminalSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Background refresh frequency",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Android WorkManager enforces a minimum 15-minute interval and may defer background runs during Doze or battery optimization.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            intervalChoices.forEach { (mins, label) ->
                                FilterChip(
                                    selected = prefs.selectedRefreshIntervalMinutes == mins,
                                    onClick = { onSelectRefreshInterval(mins) },
                                    label = { Text(label) },
                                    colors = terminalChipColors(),
                                    modifier = Modifier.testTag("refresh_interval_$mins")
                                )
                            }
                        }
                    }
                }
            }

            // Notifications
            item {
                Surface(
                    color = TerminalSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "New filing alerts",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Notify once per newly discovered accession number after initial baseline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = prefs.notificationsEnabled,
                                onCheckedChange = onToggleNotifications,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TerminalBg,
                                    checkedTrackColor = PurchaseEmerald
                                ),
                                modifier = Modifier.testTag("notifications_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Filing retrieval issue alerts",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Alert if a new filing fails extraction (parse_empty or document_error).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = prefs.notifyRetrievalIssues,
                                onCheckedChange = onToggleNotifyRetrievalIssues,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TerminalBg,
                                    checkedTrackColor = PurchaseEmerald
                                ),
                                modifier = Modifier.testTag("retrieval_issues_switch")
                            )
                        }

                        if (!hasNotificationPermission) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = onRequestNotificationPermission,
                                border = BorderStroke(1.dp, TerminalBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("grant_notification_permission_button")
                            ) {
                                Text("Allow Android notifications", color = PurchaseEmeraldText)
                            }
                        }
                    }
                }
            }

            // Diagnostics & Actions
            item {
                Surface(
                    color = TerminalSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Connection & Sync Diagnostics",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Last result: ${prefs.lastRefreshStatus}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Last success: ${TerminalFormatters.formatEpochMsLocal(prefs.lastSuccessfulRefreshMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "Last attempt: ${TerminalFormatters.formatEpochMsLocal(prefs.lastAttemptedRefreshMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        if (!prefs.lastRefreshError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Last error: ${prefs.lastRefreshError}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SaleCrimson
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onTestConnection,
                                enabled = !uiState.isTestingConnection,
                                border = BorderStroke(1.dp, TerminalBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_connection_button")
                            ) {
                                if (uiState.isTestingConnection) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = TextPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.NetworkCheck,
                                        contentDescription = stringResource(R.string.action_test_connection),
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_test_connection),
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }

                            Button(
                                onClick = onRefreshNow,
                                enabled = !uiState.isRefreshing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PurchaseEmerald,
                                    contentColor = Color(0xFF06110A)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_refresh_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh_now),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_refresh_now),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Local Cache & App Version
            item {
                Surface(
                    color = TerminalSurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Local storage & about",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Filings are stored locally on this device in Room. Clearing cache resets your baseline history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showClearDialog = true },
                            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clear_local_cache_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Clear local filing history",
                                tint = SaleCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clear local filing history", color = SaleCrimson)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Nathan Terminal · SEC Insider Monitor v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}
