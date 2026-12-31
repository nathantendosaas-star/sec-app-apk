package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.monitorDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sec_monitor_preferences"
)

data class MonitorPreferences(
    val lastSuccessfulRefreshMs: Long? = null,
    val lastAttemptedRefreshMs: Long? = null,
    val lastRefreshStatus: String = "Not yet synced",
    val lastRefreshError: String? = null,
    val selectedLookbackDays: Int = 7,
    val selectedRefreshIntervalMinutes: Long = 60L,
    val notificationsEnabled: Boolean = true,
    val notifyRetrievalIssues: Boolean = false,
    val notifyExistingOnBaseline: Boolean = false,
    val baselineEstablished: Boolean = false,
    val monitoringEnabled: Boolean = true,
    val remoteConfigUpdatedAt: String? = null,
    val remoteMinPurchaseUsd: Double = 100_000.0,
    val remoteApiVersion: Int? = null,
    val apiVersionWarning: String? = null,
    val lastHealthOk: Boolean? = null,
    val lastHealthCheckedMs: Long? = null,
    val latestFilingsCheckedCount: Int? = null,
    val latestPriorityFilingsCount: Int? = null,
    val latestCompaniesCheckedCount: Int? = null
)

class MonitorPreferencesRepository(private val context: Context) {

    private object Keys {
        val LAST_SUCCESSFUL_REFRESH_MS = longPreferencesKey("last_successful_refresh_ms")
        val LAST_ATTEMPTED_REFRESH_MS = longPreferencesKey("last_attempted_refresh_ms")
        val LAST_REFRESH_STATUS = stringPreferencesKey("last_refresh_status")
        val LAST_REFRESH_ERROR = stringPreferencesKey("last_refresh_error")
        val SELECTED_LOOKBACK_DAYS = intPreferencesKey("selected_lookback_days")
        val SELECTED_REFRESH_INTERVAL_MIN = longPreferencesKey("selected_refresh_interval_min")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_RETRIEVAL_ISSUES = booleanPreferencesKey("notify_retrieval_issues")
        val NOTIFY_EXISTING_ON_BASELINE = booleanPreferencesKey("notify_existing_on_baseline")
        val BASELINE_ESTABLISHED = booleanPreferencesKey("baseline_established")
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val REMOTE_CONFIG_UPDATED_AT = stringPreferencesKey("remote_config_updated_at")
        val REMOTE_MIN_PURCHASE_USD = doublePreferencesKey("remote_min_purchase_usd")
        val REMOTE_API_VERSION = intPreferencesKey("remote_api_version")
        val API_VERSION_WARNING = stringPreferencesKey("api_version_warning")
        val LAST_HEALTH_OK = booleanPreferencesKey("last_health_ok")
        val LAST_HEALTH_CHECKED_MS = longPreferencesKey("last_health_checked_ms")
        val LATEST_FILINGS_CHECKED_COUNT = intPreferencesKey("latest_filings_checked_count")
        val LATEST_PRIORITY_FILINGS_COUNT = intPreferencesKey("latest_priority_filings_count")
        val LATEST_COMPANIES_CHECKED_COUNT = intPreferencesKey("latest_companies_checked_count")
    }

    val preferencesFlow: Flow<MonitorPreferences> = context.monitorDataStore.data.map { prefs ->
        MonitorPreferences(
            lastSuccessfulRefreshMs = prefs[Keys.LAST_SUCCESSFUL_REFRESH_MS],
            lastAttemptedRefreshMs = prefs[Keys.LAST_ATTEMPTED_REFRESH_MS],
            lastRefreshStatus = prefs[Keys.LAST_REFRESH_STATUS] ?: "Not yet synced",
            lastRefreshError = prefs[Keys.LAST_REFRESH_ERROR],
            selectedLookbackDays = prefs[Keys.SELECTED_LOOKBACK_DAYS] ?: 7,
            selectedRefreshIntervalMinutes = prefs[Keys.SELECTED_REFRESH_INTERVAL_MIN] ?: 60L,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyRetrievalIssues = prefs[Keys.NOTIFY_RETRIEVAL_ISSUES] ?: false,
            notifyExistingOnBaseline = prefs[Keys.NOTIFY_EXISTING_ON_BASELINE] ?: false,
            baselineEstablished = prefs[Keys.BASELINE_ESTABLISHED] ?: false,
            monitoringEnabled = prefs[Keys.MONITORING_ENABLED] ?: true,
            remoteConfigUpdatedAt = prefs[Keys.REMOTE_CONFIG_UPDATED_AT],
            remoteMinPurchaseUsd = prefs[Keys.REMOTE_MIN_PURCHASE_USD] ?: 100_000.0,
            remoteApiVersion = prefs[Keys.REMOTE_API_VERSION],
            apiVersionWarning = prefs[Keys.API_VERSION_WARNING],
            lastHealthOk = prefs[Keys.LAST_HEALTH_OK],
            lastHealthCheckedMs = prefs[Keys.LAST_HEALTH_CHECKED_MS],
            latestFilingsCheckedCount = prefs[Keys.LATEST_FILINGS_CHECKED_COUNT],
            latestPriorityFilingsCount = prefs[Keys.LATEST_PRIORITY_FILINGS_COUNT],
            latestCompaniesCheckedCount = prefs[Keys.LATEST_COMPANIES_CHECKED_COUNT]
        )
    }

    suspend fun getCurrentPreferences(): MonitorPreferences = preferencesFlow.first()

    suspend fun setLookbackDays(days: Int) {
        val safeDays = days.coerceIn(1, 90)
        context.monitorDataStore.edit { it[Keys.SELECTED_LOOKBACK_DAYS] = safeDays }
    }

    suspend fun setRefreshIntervalMinutes(minutes: Long) {
        val safeMinutes = minutes.coerceAtLeast(15L)
        context.monitorDataStore.edit { it[Keys.SELECTED_REFRESH_INTERVAL_MIN] = safeMinutes }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setNotifyRetrievalIssues(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.NOTIFY_RETRIEVAL_ISSUES] = enabled }
    }

    suspend fun setNotifyExistingOnBaseline(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.NOTIFY_EXISTING_ON_BASELINE] = enabled }
    }

    suspend fun recordAttemptStart(timestampMs: Long, status: String) {
        context.monitorDataStore.edit {
            it[Keys.LAST_ATTEMPTED_REFRESH_MS] = timestampMs
            it[Keys.LAST_REFRESH_STATUS] = status
        }
    }

    suspend fun updateStatusLabel(status: String) {
        context.monitorDataStore.edit { it[Keys.LAST_REFRESH_STATUS] = status }
    }

    suspend fun recordHealthResult(ok: Boolean, checkedAtMs: Long, errorMessage: String? = null) {
        context.monitorDataStore.edit {
            it[Keys.LAST_HEALTH_OK] = ok
            it[Keys.LAST_HEALTH_CHECKED_MS] = checkedAtMs
            if (!ok && errorMessage != null) {
                it[Keys.LAST_REFRESH_ERROR] = errorMessage
                it[Keys.LAST_REFRESH_STATUS] = "Connection issue"
            } else if (ok) {
                it.remove(Keys.LAST_REFRESH_ERROR)
            }
        }
    }

    suspend fun clearApiVersionWarningIfSupported(apiVersion: Int?, supportedVersion: Int) {
        if (apiVersion != null && apiVersion <= supportedVersion) {
            context.monitorDataStore.edit { it.remove(Keys.API_VERSION_WARNING) }
        }
    }

    suspend fun recordRemoteConfigState(
        monitoringEnabled: Boolean,
        updatedAt: String?,
        minPurchaseUsd: Double?
    ) {
        context.monitorDataStore.edit {
            it[Keys.MONITORING_ENABLED] = monitoringEnabled
            if (updatedAt != null) {
                it[Keys.REMOTE_CONFIG_UPDATED_AT] = updatedAt
            }
            if (minPurchaseUsd != null && minPurchaseUsd >= 0.0) {
                it[Keys.REMOTE_MIN_PURCHASE_USD] = minPurchaseUsd
            }
        }
    }

    suspend fun recordRefreshSuccess(
        timestampMs: Long,
        statusLabel: String,
        filingsChecked: Int?,
        priorityFilingsCount: Int?,
        companiesChecked: Int?,
        apiVersion: Int?,
        apiVersionWarning: String?,
        baselineEstablished: Boolean
    ) {
        context.monitorDataStore.edit {
            it[Keys.LAST_SUCCESSFUL_REFRESH_MS] = timestampMs
            it[Keys.LAST_REFRESH_STATUS] = statusLabel
            it.remove(Keys.LAST_REFRESH_ERROR)
            it[Keys.BASELINE_ESTABLISHED] = baselineEstablished
            if (filingsChecked != null) it[Keys.LATEST_FILINGS_CHECKED_COUNT] = filingsChecked
            if (priorityFilingsCount != null) it[Keys.LATEST_PRIORITY_FILINGS_COUNT] = priorityFilingsCount
            if (companiesChecked != null) it[Keys.LATEST_COMPANIES_CHECKED_COUNT] = companiesChecked
            if (apiVersion != null) it[Keys.REMOTE_API_VERSION] = apiVersion
            if (apiVersionWarning != null) {
                it[Keys.API_VERSION_WARNING] = apiVersionWarning
            } else {
                it.remove(Keys.API_VERSION_WARNING)
            }
        }
    }

    suspend fun recordRefreshFailure(statusLabel: String, errorMessage: String) {
        context.monitorDataStore.edit {
            it[Keys.LAST_REFRESH_STATUS] = statusLabel
            it[Keys.LAST_REFRESH_ERROR] = errorMessage
        }
    }

    suspend fun resetHistoryBaseline() {
        context.monitorDataStore.edit {
            it[Keys.BASELINE_ESTABLISHED] = false
            it.remove(Keys.LATEST_FILINGS_CHECKED_COUNT)
            it.remove(Keys.LATEST_PRIORITY_FILINGS_COUNT)
            it[Keys.LAST_REFRESH_STATUS] = "Cache cleared"
        }
    }
}
