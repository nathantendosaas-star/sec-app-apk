package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.FilingItem
import com.example.domain.model.ParseHealthState
import com.example.domain.model.TerminalFormatters
import com.example.domain.model.TransactionCategory

class FilingNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "sec_insider_filings"
        const val EXTRA_ACCESSION_NUMBER = "extra_accession_number"
        private const val TAG = "FilingNotificationMgr"
    }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNewFilings(
        newFilings: List<FilingItem>,
        enabledTickers: Set<String>,
        notificationsEnabled: Boolean,
        notifyRetrievalIssues: Boolean
    ) {
        if (!notificationsEnabled || newFilings.isEmpty()) return
        ensureChannel()
        if (!hasNotificationPermission()) {
            Log.d(TAG, "POST_NOTIFICATIONS permission not granted; skipping system notifications.")
            return
        }

        val manager = NotificationManagerCompat.from(context)
        for (filing in newFilings) {
            if (enabledTickers.isNotEmpty() && filing.ticker.uppercase() !in enabledTickers) {
                continue
            }
            if (filing.parseHealth != ParseHealthState.PARSED && !notifyRetrievalIssues) {
                continue
            }

            val (title, body) = buildCopy(filing)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_ACCESSION_NUMBER, filing.accessionNumber)
            }
            val notificationId = filing.accessionNumber.hashCode()
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(
                    if (filing.hasQualifyingPurchase) {
                        NotificationCompat.PRIORITY_HIGH
                    } else {
                        NotificationCompat.PRIORITY_DEFAULT
                    }
                )
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            try {
                manager.notify(notificationId, notification)
            } catch (se: SecurityException) {
                Log.w(TAG, "Notification permission denied at runtime", se)
            }
        }
    }

    internal fun buildCopy(filing: FilingItem): Pair<String, String> {
        val roleText = filing.primaryDisclosedTitle ?: context.getString(R.string.role_not_specified)
        val personLine = "${filing.primaryOwnerName} · $roleText"

        if (filing.parseHealth != ParseHealthState.PARSED) {
            return "Filing retrieval issue · ${filing.ticker}" to
                "$personLine\nForm ${filing.form} retrieved (${filing.parseStatus}). Tap to inspect source."
        }

        val distinctCategories = filing.transactions.map { it.category }.distinct()
        val title = when {
            filing.hasQualifyingPurchase -> "Large insider purchase disclosed · ${filing.ticker}"
            filing.hasAnyPurchaseCodeP && distinctCategories.size == 1 -> "New Form 4 filing · ${filing.ticker}"
            distinctCategories == listOf(TransactionCategory.SALE) -> "Insider sale disclosed · ${filing.ticker}"
            distinctCategories == listOf(TransactionCategory.GIFT) -> "Insider gift disclosed · ${filing.ticker}"
            else -> "New insider filing · ${filing.ticker}"
        }

        val txSummary = when {
            filing.transactions.isEmpty() -> "No extracted transactions"
            distinctCategories.size > 1 -> {
                val labels = distinctCategories.take(3).joinToString(", ") { it.displayLabel }
                "Multiple events: $labels"
            }
            else -> {
                val tx = filing.headlineTransaction ?: filing.transactions.first()
                val valText = tx.estimatedValueUsd?.let {
                    "Estimated ${TerminalFormatters.formatUsd(it, compact = true)}"
                } ?: tx.valueDisclosureText
                "${tx.displayLabel} · $valText"
            }
        }

        return title to "$personLine\n$txSummary"
    }
}
