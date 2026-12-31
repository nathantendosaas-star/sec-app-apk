package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.SecMonitorApp
import com.example.domain.model.RefreshOutcome
import java.util.concurrent.TimeUnit

class RefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SecMonitorApp ?: return Result.failure()
        return when (val outcome = app.container.repository.refreshAll()) {
            is RefreshOutcome.Success -> {
                runCatching { app.container.syncDailyReports() }
                Result.success()
            }
            is RefreshOutcome.MonitoringPaused -> {
                runCatching { app.container.syncDailyReports() }
                Result.success()
            }
            is RefreshOutcome.Error -> {
                Log.w(TAG, "Background refresh transient failure: ${outcome.message}")
                Result.retry()
            }
        }
    }

    companion object {
        private const val TAG = "RefreshWorker"
    }
}

object RefreshScheduler {
    private const val UNIQUE_WORK_NAME = "sec_insider_monitor_periodic_refresh"

    fun schedulePeriodicRefresh(context: Context, intervalMinutes: Long) {
        val clampedMinutes = intervalMinutes.coerceAtLeast(15L)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<RefreshWorker>(
            clampedMinutes,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                1,
                TimeUnit.MINUTES
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
