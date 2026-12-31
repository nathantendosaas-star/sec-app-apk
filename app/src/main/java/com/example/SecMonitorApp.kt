package com.example

import android.app.Application
import android.content.Context
import com.example.data.local.SecMonitorDatabase
import com.example.data.local.AssistantDatabase
import com.example.data.local.DeviceAuthStore
import com.example.data.local.DailyReportEntity
import com.example.data.remote.NetworkClient
import com.example.data.repository.GeminiAiAnalysisRepository
import com.example.data.repository.SecMonitorRepository
import com.example.domain.repository.AiAnalysisRepository
import com.example.notifications.FilingNotificationManager
import com.example.settings.MonitorPreferencesRepository
import com.example.worker.RefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SecMonitorDatabase by lazy {
        SecMonitorDatabase.getInstance(appContext)
    }

    val assistantDatabase: AssistantDatabase by lazy { AssistantDatabase.getInstance(appContext) }
    val deviceAuthStore: DeviceAuthStore by lazy { DeviceAuthStore(appContext) }

    suspend fun syncDailyReports() {
        val dao = assistantDatabase.assistantDao()
        val token = deviceAuthStore.getToken() ?: return
        val since = dao.latestReportTimestamp() ?: 0L
        val response = apiService.getDailyReports("Bearer $token", since)
        val reports = response.reports.orEmpty().mapNotNull { dto ->
            val id = dto.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val date = dto.reportDate?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val markdown = dto.markdown?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            DailyReportEntity(
                id = id,
                reportDate = date,
                generatedAtEpochMs = dto.generatedAtEpochMs ?: 0L,
                filingCount = dto.filingCount ?: 0,
                markdown = markdown,
                accessionNumbers = dto.accessionNumbers.orEmpty().joinToString(",")
            )
        }
        if (reports.isNotEmpty()) dao.insertReports(reports)
    }

    val preferencesRepository: MonitorPreferencesRepository by lazy {
        MonitorPreferencesRepository(appContext)
    }

    val notificationManager: FilingNotificationManager by lazy {
        FilingNotificationManager(appContext)
    }

    val apiService by lazy {
        NetworkClient.createApiService()
    }

    val repository: SecMonitorRepository by lazy {
        SecMonitorRepository(
            apiService = apiService,
            dao = database.secMonitorDao(),
            preferencesRepository = preferencesRepository,
            notificationManager = notificationManager
        )
    }

    val aiAnalysisRepository: AiAnalysisRepository by lazy {
        GeminiAiAnalysisRepository(apiService, deviceAuthStore)
    }
}

class SecMonitorApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationManager.ensureChannel()

        appScope.launch {
            try {
                val prefs = container.preferencesRepository.preferencesFlow.first()
                RefreshScheduler.schedulePeriodicRefresh(
                    context = this@SecMonitorApp,
                    intervalMinutes = prefs.selectedRefreshIntervalMinutes
                )
                runCatching { container.syncDailyReports() }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                android.util.Log.w("SecMonitorApp", "Skipping initial WorkManager scheduling", e)
            }
        }
    }
}
