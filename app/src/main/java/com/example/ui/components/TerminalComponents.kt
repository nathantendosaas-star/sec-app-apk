package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.FilingItem
import com.example.domain.model.ParseHealthState
import com.example.domain.model.RoleCategory
import com.example.domain.model.RoleTier
import com.example.domain.model.TerminalFormatters
import com.example.domain.model.TransactionCategory
import com.example.domain.repository.FilingAiAnalysis
import com.example.ui.theme.AwardSky
import com.example.ui.theme.AwardSkyBg
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedBg
import com.example.ui.theme.ExerciseSlate
import com.example.ui.theme.ExerciseSlateBg
import com.example.ui.theme.GiftAmber
import com.example.ui.theme.GiftAmberBg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeutralBadgeBg
import com.example.ui.theme.PurchaseEmerald
import com.example.ui.theme.PurchaseEmeraldMuted
import com.example.ui.theme.PurchaseEmeraldText
import com.example.ui.theme.SaleCrimson
import com.example.ui.theme.SaleCrimsonBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.ui.theme.WarningOrangeBg

fun openExternalUrl(context: Context, url: String) {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return
    val uri = Uri.parse(trimmed)
    try {
        val customTabs = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        customTabs.launchUrl(context, uri)
    } catch (_: Exception) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // No browser available
        }
    }
}

@Composable
fun TerminalBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(0.5.dp, contentColor.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun TransactionCategoryBadge(
    category: TransactionCategory,
    needsSourceReview: Boolean = false,
    isDispositionUnclassified: Boolean = false
) {
    val (bg, fg) = when (category) {
        TransactionCategory.PURCHASE -> PurchaseEmeraldMuted to PurchaseEmeraldText
        TransactionCategory.SALE -> SaleCrimsonBg to SaleCrimson
        TransactionCategory.GIFT -> GiftAmberBg to GiftAmber
        TransactionCategory.AWARD -> AwardSkyBg to AwardSky
        TransactionCategory.OPTION_EXERCISE -> ExerciseSlateBg to ExerciseSlate
        TransactionCategory.TAX_WITHHOLDING -> NeutralBadgeBg to TextSecondary
        TransactionCategory.DISPOSITION_TO_ISSUER -> NeutralBadgeBg to TextSecondary
        TransactionCategory.OTHER -> WarningOrangeBg to WarningOrange
        TransactionCategory.UNCLASSIFIED -> NeutralBadgeBg to TextMuted
    }
    val label = when {
        needsSourceReview && category == TransactionCategory.PURCHASE -> "NEEDS SOURCE REVIEW"
        isDispositionUnclassified -> "UNCLASSIFIED DISPOSITION"
        else -> category.shortBadge
    }
    TerminalBadge(
        text = label,
        containerColor = if (needsSourceReview) WarningOrangeBg else bg,
        contentColor = if (needsSourceReview) WarningOrange else fg
    )
}

@Composable
fun RoleBadge(roleCategory: RoleCategory) {
    val (bg, fg) = when (roleCategory.tier) {
        RoleTier.TIER_1 -> PurchaseEmeraldMuted to PurchaseEmeraldText
        RoleTier.TIER_2 -> AwardSkyBg to AwardSky
        RoleTier.TIER_3 -> NeutralBadgeBg to TextSecondary
        RoleTier.UNSPECIFIED -> NeutralBadgeBg to TextMuted
    }
    TerminalBadge(
        text = roleCategory.badgeLabel.uppercase(),
        containerColor = bg,
        contentColor = fg
    )
}

@Composable
fun TerminalNoticeBanner(
    title: String,
    message: String,
    isError: Boolean = false,
    isWarning: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val (bg, border, iconColor) = when {
        isError -> Triple(ErrorRedBg, ErrorRed.copy(alpha = 0.4f), SaleCrimson)
        isWarning -> Triple(WarningOrangeBg, WarningOrange.copy(alpha = 0.4f), WarningOrange)
        else -> Triple(TerminalSurfaceElevated, TerminalBorder, AwardSky)
    }
    val icon = when {
        isError -> Icons.Default.ErrorOutline
        isWarning -> Icons.Default.WarningAmber
        else -> Icons.Default.Info
    }

    Surface(
        color = bg,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onAction,
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(actionLabel, color = iconColor)
                }
            }
        }
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    accentColor: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TerminalSurfaceElevated,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilingCard(
    filing: FilingItem,
    onViewFiling: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasParseIssue = filing.parseHealth != ParseHealthState.PARSED
    val borderColor = when {
        filing.hasQualifyingPurchase -> PurchaseEmerald.copy(alpha = 0.45f)
        hasParseIssue -> WarningOrange.copy(alpha = 0.45f)
        else -> TerminalBorder
    }

    Surface(
        color = TerminalSurfaceElevated,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onViewFiling)
            .testTag("filing_card_${filing.accessionNumber}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Company · Ticker + Form Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filing.companyName} · ${filing.ticker}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TerminalBadge(
                    text = "FORM ${filing.form}",
                    containerColor = NeutralBadgeBg,
                    contentColor = TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Reporting Person & Disclosed Title
            val ownerLine = if (filing.additionalOwnersCount > 0) {
                "${filing.primaryOwnerName} (+${filing.additionalOwnersCount} more)"
            } else {
                filing.primaryOwnerName
            }
            Text(
                text = ownerLine,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = filing.primaryDisclosedTitle ?: stringResource(R.string.role_not_specified),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Badges Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tx = filing.headlineTransaction
                if (hasParseIssue) {
                    TerminalBadge(
                        text = "PARSE ISSUE · ${filing.parseStatus.uppercase()}",
                        containerColor = WarningOrangeBg,
                        contentColor = WarningOrange
                    )
                } else if (tx != null) {
                    TransactionCategoryBadge(
                        category = tx.category,
                        needsSourceReview = tx.needsSourceReview,
                        isDispositionUnclassified =
                            tx.category == TransactionCategory.UNCLASSIFIED && tx.acquiredDisposed == "D"
                    )
                } else {
                    TerminalBadge(
                        text = "NO TRANSACTIONS EXTRACTED",
                        containerColor = WarningOrangeBg,
                        contentColor = WarningOrange
                    )
                }

                if (filing.tenB5One) {
                    TerminalBadge(
                        text = "RULE 10b5-1 PLAN",
                        containerColor = AwardSkyBg,
                        contentColor = AwardSky
                    )
                }

                if (filing.hasQualifyingPurchase) {
                    TerminalBadge(
                        text = "PRIORITY PURCHASE",
                        containerColor = PurchaseEmeraldMuted,
                        contentColor = PurchaseEmeraldText
                    )
                }
            }

            // Transaction Summary Value & Shares
            val headlineTx = filing.headlineTransaction
            if (headlineTx != null && !hasParseIssue) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = headlineTx.valueDisclosureText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (headlineTx.category == TransactionCategory.PURCHASE &&
                        headlineTx.acquiredDisposed != "D" &&
                        headlineTx.estimatedValueUsd != null
                    ) PurchaseEmeraldText else TextPrimary
                )
                if (headlineTx.shares != null || headlineTx.pricePerShare != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    val sharePart = TerminalFormatters.formatShares(headlineTx.shares)
                    val pricePart = if (headlineTx.pricePerShare != null && headlineTx.pricePerShare > 0.0) {
                        TerminalFormatters.formatPricePerShare(headlineTx.pricePerShare)
                    } else if (headlineTx.category == TransactionCategory.GIFT) {
                        "No consideration reported"
                    } else {
                        "Price not disclosed"
                    }
                    Text(
                        text = "$sharePart · $pricePart",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = TextSecondary
                    )
                }
                if (filing.transactions.size > 1) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "+${filing.transactions.size - 1} additional transaction row(s) in filing",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            } else if (hasParseIssue) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = filing.parseIssueMessage
                        ?: "Filing retrieved, but structured transaction data could not be extracted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningOrange
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = TerminalBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Footer: Dates + View Filing action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (!filing.reportDate.isNullOrBlank()) {
                        Text(
                            text = "Transaction date: ${TerminalFormatters.formatIsoDate(filing.reportDate)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "Filed: ${TerminalFormatters.formatIsoDate(filing.filingDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onViewFiling,
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("view_filing_button_${filing.accessionNumber}")
                ) {
                    Text(
                        text = stringResource(R.string.action_view_filing),
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun AiAnalysisSectionCard(
    analysis: FilingAiAnalysis,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TerminalSurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, AwardSky.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "AI Analysis",
                    tint = AwardSky,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Filing Analysis",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }

            if (!analysis.requiresFirebaseNotice.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = AwardSkyBg,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, AwardSky.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = analysis.requiresFirebaseNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = AwardSky,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Executive Summary",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = analysis.headlineSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Transaction Breakdown",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = analysis.transactionMechanics,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Role & Governance Context",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = analysis.roleAndGovernanceContext,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            if (analysis.keyPoints.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Key Facts",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                analysis.keyPoints.forEach { point ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = PurchaseEmeraldText,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = point,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            if (analysis.caveats.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = TerminalBorder)
                Spacer(modifier = Modifier.height(8.dp))
                analysis.caveats.forEach { caveat ->
                    Text(
                        text = "• $caveat",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SecLinkButton(
    label: String,
    url: String,
    isPrimary: Boolean,
    context: Context,
    testTag: String,
    modifier: Modifier = Modifier
) {
    if (isPrimary) {
        Button(
            onClick = { openExternalUrl(context, url) },
            colors = ButtonDefaults.buttonColors(
                containerColor = PurchaseEmerald,
                contentColor = Color(0xFF06110A)
            ),
            modifier = modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = label,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(
            onClick = { openExternalUrl(context, url) },
            border = BorderStroke(1.dp, TerminalBorder),
            modifier = modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = label,
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
    }
}
