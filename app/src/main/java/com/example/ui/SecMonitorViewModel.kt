package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.SecMonitorApp
import com.example.data.local.CompanyConfigEntity
import com.example.data.local.ParseIssueEntity
import com.example.data.repository.SecMonitorRepository
import com.example.domain.model.FilingDomainMapper
import com.example.domain.model.FilingItem
import com.example.domain.model.InsiderPersonSummary
import com.example.domain.model.ParseHealthState
import com.example.domain.model.RefreshOutcome
import com.example.domain.model.RoleTier
import com.example.domain.model.TransactionCategory
import com.example.domain.repository.AiAnalysisRepository
import com.example.domain.repository.FilingAiAnalysis
import com.example.settings.MonitorPreferences
import com.example.settings.MonitorPreferencesRepository
import com.example.worker.RefreshScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FilingsFilter(val label: String) {
    ALL("All"),
    PURCHASES("Purchases"),
    SALES("Sales"),
    GIFTS("Gifts"),
    AWARDS("Awards"),
    EXERCISES("Option exercises"),
    OTHER("Other"),
    PARSING_ISSUES("Parsing issues")
}

enum class InsiderRoleFilter(val label: String) {
    ALL("All roles"),
    TIER_1("Tier 1 · CEO/CFO/Chair"),
    TIER_2("Tier 2 · Executives"),
    TIER_3("Tier 3 · Directors/10%")
}

enum class InsiderTxFilter(val label: String) {
    ALL("All activity"),
    PURCHASES("Code P purchases"),
    SALES("Sales"),
    GIFTS_AWARDS("Gifts & awards"),
    EXERCISES("Exercises")
}

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data object Loading : AiAnalysisUiState
    data class Success(val analysis: FilingAiAnalysis) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}

data class SecMonitorUiState(
    val preferences: MonitorPreferences = MonitorPreferences(),
    val companies: List<CompanyConfigEntity> = emptyList(),
    val allFilings: List<FilingItem> = emptyList(),
    val filteredFilings: List<FilingItem> = emptyList(),
    val allInsiders: List<InsiderPersonSummary> = emptyList(),
    val filteredInsiders: List<InsiderPersonSummary> = emptyList(),
    val parseIssues: List<ParseIssueEntity> = emptyList(),
    val filingsFilter: FilingsFilter = FilingsFilter.ALL,
    val insiderTickerFilter: String? = null,
    val insiderRoleFilter: InsiderRoleFilter = InsiderRoleFilter.ALL,
    val insiderTxFilter: InsiderTxFilter = InsiderTxFilter.ALL,
    val isRefreshing: Boolean = false,
    val isTestingConnection: Boolean = false,
    val transientBannerMessage: String? = null,
    val enabledCompaniesCount: Int = 0,
    val qualifyingPurchaseTxCount: Int = 0
)

class SecMonitorViewModel(
    application: Application,
    private val repository: SecMonitorRepository,
    private val preferencesRepository: MonitorPreferencesRepository,
    private val aiAnalysisRepository: AiAnalysisRepository
) : AndroidViewModel(application) {

    private val _filingsFilter = MutableStateFlow(FilingsFilter.ALL)
    private val _insiderTickerFilter = MutableStateFlow<String?>(null)
    private val _insiderRoleFilter = MutableStateFlow(InsiderRoleFilter.ALL)
    private val _insiderTxFilter = MutableStateFlow(InsiderTxFilter.ALL)
    private val _isRefreshing = MutableStateFlow(false)
    private val _isTestingConnection = MutableStateFlow(false)
    private val _transientBannerMessage = MutableStateFlow<String?>(null)

    private val _aiStates = MutableStateFlow<Map<String, AiAnalysisUiState>>(emptyMap())
    val aiStates: StateFlow<Map<String, AiAnalysisUiState>> = _aiStates.asStateFlow()

    private val filterFlow = combine(
        _filingsFilter,
        _insiderTickerFilter,
        _insiderRoleFilter,
        _insiderTxFilter
    ) { fFilter, ticker, role, tx ->
        FilterParams(fFilter, ticker, role, tx)
    }

    private val refreshStatusFlow = combine(
        _isRefreshing,
        _isTestingConnection,
        _transientBannerMessage
    ) { refreshing, testing, banner ->
        Triple(refreshing, testing, banner)
    }

    val uiState: StateFlow<SecMonitorUiState> = combine(
        repository.preferencesFlow,
        repository.companyConfigsFlow,
        repository.filingsFlow,
        repository.parseIssuesFlow,
        filterFlow,
        refreshStatusFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val prefs = values[0] as MonitorPreferences
        @Suppress("UNCHECKED_CAST")
        val companies = values[1] as List<CompanyConfigEntity>
        @Suppress("UNCHECKED_CAST")
        val filings = values[2] as List<FilingItem>
        @Suppress("UNCHECKED_CAST")
        val parseIssues = values[3] as List<ParseIssueEntity>
        val filters = values[4] as FilterParams
        @Suppress("UNCHECKED_CAST")
        val statusTriple = values[5] as Triple<Boolean, Boolean, String?>

        val insiders = FilingDomainMapper.groupInsiders(filings)
        val filteredFilings = applyFilingsFilter(filings, filters.filingsFilter)
        val filteredInsiders = applyInsiderFilters(
            insiders = insiders,
            ticker = filters.insiderTicker,
            roleFilter = filters.insiderRole,
            txFilter = filters.insiderTx
        )

        val qualifyingPurchasesCount = filings.sumOf { filing ->
            filing.transactions.count { it.isPriorityPurchase }
        }

        SecMonitorUiState(
            preferences = prefs,
            companies = companies,
            allFilings = filings,
            filteredFilings = filteredFilings,
            allInsiders = insiders,
            filteredInsiders = filteredInsiders,
            parseIssues = parseIssues,
            filingsFilter = filters.filingsFilter,
            insiderTickerFilter = filters.insiderTicker,
            insiderRoleFilter = filters.insiderRole,
            insiderTxFilter = filters.insiderTx,
            isRefreshing = statusTriple.first,
            isTestingConnection = statusTriple.second,
            transientBannerMessage = statusTriple.third,
            enabledCompaniesCount = companies.count { it.enabled },
            qualifyingPurchaseTxCount = qualifyingPurchasesCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SecMonitorUiState()
    )

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            if (prefs.lastSuccessfulRefreshMs == null || !prefs.apiVersionWarning.isNullOrBlank()) {
                // Recheck the live backend when an older build left a compatibility notice cached.
                refreshNow()
            }
        }
    }

    fun observeFiling(accessionNumber: String): Flow<FilingItem?> =
        repository.observeFiling(accessionNumber)

    fun setFilingsFilter(filter: FilingsFilter) {
        _filingsFilter.value = filter
    }

    fun setInsiderTickerFilter(ticker: String?) {
        _insiderTickerFilter.value = ticker
    }

    fun setInsiderRoleFilter(filter: InsiderRoleFilter) {
        _insiderRoleFilter.value = filter
    }

    fun setInsiderTxFilter(filter: InsiderTxFilter) {
        _insiderTxFilter.value = filter
    }

    fun dismissBanner() {
        _transientBannerMessage.value = null
    }

    fun refreshNow() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            _transientBannerMessage.value = null
            try {
                when (val outcome = repository.refreshAll()) {
                    is RefreshOutcome.Success -> {
                        val suffix = if (outcome.parseIssuesCount > 0) {
                            " (${outcome.parseIssuesCount} parse issue${if (outcome.parseIssuesCount == 1) "" else "s"})"
                        } else ""
                        _transientBannerMessage.value = when {
                            outcome.newFilingsCount > 0 ->
                                "${outcome.newFilingsCount} new filing(s) saved$suffix"
                            else ->
                                "${outcome.statusLabel} · ${outcome.totalFilingsLoaded} filings cached$suffix"
                        }
                    }
                    is RefreshOutcome.MonitoringPaused -> {
                        _transientBannerMessage.value = outcome.message
                    }
                    is RefreshOutcome.Error -> {
                        _transientBannerMessage.value = "${outcome.statusLabel}: ${outcome.message}"
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun testConnection() {
        if (_isTestingConnection.value) return
        viewModelScope.launch {
            _isTestingConnection.value = true
            try {
                val result = repository.testHealthConnection()
                _transientBannerMessage.value = result.fold(
                    onSuccess = { health ->
                        "Backend reachable (v${health.version ?: 2} · ${health.service ?: "sec-insider-monitor-api"})"
                    },
                    onFailure = { err ->
                        "Connection test failed: ${err.message ?: "Unable to reach backend"}"
                    }
                )
            } finally {
                _isTestingConnection.value = false
            }
        }
    }

    fun setLookbackDays(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setLookbackDays(days)
        }
    }

    fun setRefreshIntervalMinutes(minutes: Long) {
        viewModelScope.launch {
            preferencesRepository.setRefreshIntervalMinutes(minutes)
            RefreshScheduler.schedulePeriodicRefresh(getApplication(), minutes)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setNotifyRetrievalIssues(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyRetrievalIssues(enabled)
        }
    }

    fun setNotifyExistingOnBaseline(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyExistingOnBaseline(enabled)
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearLocalCache()
            _aiStates.value = emptyMap()
            _transientBannerMessage.value = "Local filing history cleared."
        }
    }

    fun analyzeFiling(filing: FilingItem) {
        val current = _aiStates.value[filing.accessionNumber]
        if (current is AiAnalysisUiState.Loading) return

        viewModelScope.launch {
            _aiStates.value = _aiStates.value + (filing.accessionNumber to AiAnalysisUiState.Loading)
            try {
                val result = aiAnalysisRepository.analyzeFiling(filing)
                _aiStates.value = _aiStates.value + (filing.accessionNumber to AiAnalysisUiState.Success(result))
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _aiStates.value = _aiStates.value + (
                    filing.accessionNumber to AiAnalysisUiState.Error(
                        e.localizedMessage ?: "Unable to analyze filing."
                    )
                )
            }
        }
    }

    private fun applyFilingsFilter(filings: List<FilingItem>, filter: FilingsFilter): List<FilingItem> {
        return when (filter) {
            FilingsFilter.ALL -> filings
            FilingsFilter.PURCHASES -> filings.filter { f ->
                f.transactions.any { it.category == TransactionCategory.PURCHASE && it.acquiredDisposed != "D" }
            }
            FilingsFilter.SALES -> filings.filter { f ->
                f.transactions.any { it.category == TransactionCategory.SALE }
            }
            FilingsFilter.GIFTS -> filings.filter { f ->
                f.transactions.any { it.category == TransactionCategory.GIFT }
            }
            FilingsFilter.AWARDS -> filings.filter { f ->
                f.transactions.any { it.category == TransactionCategory.AWARD }
            }
            FilingsFilter.EXERCISES -> filings.filter { f ->
                f.transactions.any { it.category == TransactionCategory.OPTION_EXERCISE }
            }
            FilingsFilter.OTHER -> filings.filter { f ->
                f.transactions.any {
                    it.category in setOf(
                        TransactionCategory.TAX_WITHHOLDING,
                        TransactionCategory.DISPOSITION_TO_ISSUER,
                        TransactionCategory.OTHER,
                        TransactionCategory.UNCLASSIFIED
                    )
                }
            }
            FilingsFilter.PARSING_ISSUES -> filings.filter { f ->
                f.parseHealth != ParseHealthState.PARSED || f.transactions.isEmpty() ||
                    f.transactions.any { it.needsSourceReview }
            }
        }
    }

    private fun applyInsiderFilters(
        insiders: List<InsiderPersonSummary>,
        ticker: String?,
        roleFilter: InsiderRoleFilter,
        txFilter: InsiderTxFilter
    ): List<InsiderPersonSummary> {
        return insiders.filter { person ->
            val matchesTicker = ticker == null || person.ticker.equals(ticker, ignoreCase = true)
            val matchesRole = when (roleFilter) {
                InsiderRoleFilter.ALL -> true
                InsiderRoleFilter.TIER_1 -> person.roleTier == RoleTier.TIER_1
                InsiderRoleFilter.TIER_2 -> person.roleTier == RoleTier.TIER_2
                InsiderRoleFilter.TIER_3 -> person.roleTier == RoleTier.TIER_3
            }
            val matchesTx = when (txFilter) {
                InsiderTxFilter.ALL -> true
                InsiderTxFilter.PURCHASES -> person.filings.any { it.hasAnyPurchaseCodeP }
                InsiderTxFilter.SALES -> person.transactionCodes.contains("S")
                InsiderTxFilter.GIFTS_AWARDS ->
                    person.transactionCodes.contains("G") || person.transactionCodes.contains("A")
                InsiderTxFilter.EXERCISES -> person.transactionCodes.contains("M")
            }
            matchesTicker && matchesRole && matchesTx
        }
    }

    private data class FilterParams(
        val filingsFilter: FilingsFilter,
        val insiderTicker: String?,
        val insiderRole: InsiderRoleFilter,
        val insiderTx: InsiderTxFilter
    )

    class Factory(private val app: SecMonitorApp) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SecMonitorViewModel(
                application = app,
                repository = app.container.repository,
                preferencesRepository = app.container.preferencesRepository,
                aiAnalysisRepository = app.container.aiAnalysisRepository
            ) as T
        }
    }
}
