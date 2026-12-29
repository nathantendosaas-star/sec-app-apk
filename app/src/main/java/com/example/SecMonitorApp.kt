package com.example

import android.app.Application
import android.content.Context
import com.example.data.local.SecMonitorDatabase
import com.example.data.remote.NetworkClient
import com.example.data.repository.PlaceholderAiAnalysisRepository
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
        PlaceholderAiAnalysisRepository()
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
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                android.util.Log.w("SecMonitorApp", "Skipping initial WorkManager scheduling", e)
            }
        }
    }
}
