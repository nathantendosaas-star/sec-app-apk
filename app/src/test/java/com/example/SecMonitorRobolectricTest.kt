package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FilingEntity
import com.example.data.local.OwnerEntity
import com.example.data.local.SecMonitorDatabase
import com.example.data.local.TransactionEntity
import com.example.data.remote.CompanyConfig
import com.example.data.remote.FilingDto
import com.example.data.remote.FilingsResponse
import com.example.data.remote.HealthResponse
import com.example.data.remote.MonitorConfig
import com.example.data.remote.MonitorFilters
import com.example.data.remote.MonitoringSettings
import com.example.data.remote.OwnerDto
import com.example.data.remote.SecMonitorApiService
import com.example.data.remote.TransactionDto
import com.example.data.repository.PlaceholderAiAnalysisRepository
import com.example.data.repository.SecMonitorRepository
import com.example.domain.model.RefreshOutcome
import com.example.notifications.FilingNotificationManager
import com.example.settings.MonitorPreferencesRepository
import com.example.ui.SecMonitorUiState
import com.example.ui.components.FilingCard
import com.example.ui.screens.OverviewScreen
import com.example.ui.theme.SecMonitorTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecMonitorRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: SecMonitorDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SecMonitorDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `room upserts deduplicate by accession number across repeated refreshes`() = runTest {
        val dao = db.secMonitorDao()
        val prefs = MonitorPreferencesRepository(context)
        val notifications = FilingNotificationManager(context)
        val fakeApi = FakeSecMonitorApiService()
        val repo = SecMonitorRepository(fakeApi, dao, prefs, notifications)

        val first = repo.refreshAll()
        assertTrue(first is RefreshOutcome.Success)
        assertEquals(2, (first as RefreshOutcome.Success).newFilingsCount)
        assertEquals(2, dao.observeFilingsCount().first())

        // Second refresh with same filings produces 0 new filings and no duplicates
        val second = repo.refreshAll()
        assertTrue(second is RefreshOutcome.Success)
        assertEquals(0, (second as RefreshOutcome.Success).newFilingsCount)
        assertEquals(2, dao.observeFilingsCount().first())
    }

    @Test
    fun `notification copy distinguishes purchase from gift`() {
        val notifications = FilingNotificationManager(context)
        val giftFiling = com.example.domain.model.FilingDomainMapper.toDomain(
            com.example.data.local.FilingWithDetails(
                filing = FilingEntity(
                    accessionNumber = "0001-26-000010",
                    ticker = "NVDA",
                    companyName = "NVIDIA Corporation",
                    cik = "0001045810",
                    form = "4",
                    filingDate = "2026-12-28",
                    reportDate = "2026-12-22",
                    ownerName = "Taylor Reed",
                    officerTitle = null,
                    seniorityScore = 70,
                    priorityInsider = true,
                    tenB5One = false,
                    filingUrl = "https://www.sec.gov/Archives/edgar/data/example",
                    sourceUrl = null,
                    parseStatus = "parsed",
                    parseIssueMessage = null,
                    rawSummaryJson = null,
                    firstSeenAtEpochMs = 1000L,
                    lastUpdatedAtEpochMs = 1000L
                ),
                owners = listOf(
                    OwnerEntity(
                        id = "0001-26-000010|owner|0",
                        accessionNumber = "0001-26-000010",
                        name = "Taylor Reed",
                        officerTitle = null,
                        otherText = null,
                        isDirector = true,
                        isOfficer = false,
                        isTenPercentOwner = false,
                        isOther = false,
                        seniorityScore = 70,
                        ownerOrder = 0
                    )
                ),
                transactions = listOf(
                    TransactionEntity(
                        id = "0001-26-000010|tx|0",
                        accessionNumber = "0001-26-000010",
                        tableType = "nonDerivative",
                        rowOrder = 0,
                        security = "Common Stock",
                        transactionDate = "2026-12-22",
                        code = "G",
                        codeMeaning = "Gift",
                        shares = 35000.0,
                        pricePerShare = null,
                        estimatedValueUsd = null,
                        acquiredDisposed = "D",
                        ownershipNature = "D",
                        priorityPurchase = false
                    )
                )
            )
        )

        val (title, body) = notifications.buildCopy(giftFiling)
        assertTrue(title.contains("gift", ignoreCase = true))
        assertFalse(title.contains("purchase", ignoreCase = true))
        assertTrue(body.contains("Role not specified in filing"))
    }

    @Test
    fun `placeholder AI analysis formats structured cards without raw JSON`() = runTest {
        val repo = PlaceholderAiAnalysisRepository()
        val sample = com.example.domain.model.FilingDomainMapper.toDomain(
            com.example.data.local.FilingWithDetails(
                filing = FilingEntity(
                    accessionNumber = "0001-26-000099",
                    ticker = "AAPL",
                    companyName = "Apple Inc.",
                    cik = "0000320193",
                    form = "4",
                    filingDate = "2026-12-28",
                    reportDate = "2026-12-23",
                    ownerName = "Jordan Lee",
                    officerTitle = "Chief Executive Officer",
                    seniorityScore = 100,
                    priorityInsider = true,
                    tenB5One = true,
                    filingUrl = "https://www.sec.gov/Archives/edgar/data/example",
                    sourceUrl = null,
                    parseStatus = "parsed",
                    parseIssueMessage = null,
                    rawSummaryJson = null,
                    firstSeenAtEpochMs = 1000L,
                    lastUpdatedAtEpochMs = 1000L
                ),
                owners = emptyList(),
                transactions = listOf(
                    TransactionEntity(
                        id = "0001-26-000099|tx|0",
                        accessionNumber = "0001-26-000099",
                        tableType = "nonDerivative",
                        rowOrder = 0,
                        security = "Common Stock",
                        transactionDate = "2026-12-23",
                        code = "P",
                        codeMeaning = "Open-market purchase",
                        shares = 10000.0,
                        pricePerShare = 210.0,
                        estimatedValueUsd = 2100000.0,
                        acquiredDisposed = "A",
                        ownershipNature = "D",
                        priorityPurchase = true
                    )
                )
            )
        )

        val analysis = repo.analyzeFiling(sample)
        assertTrue(analysis.headlineSummary.contains("AAPL"))
        assertTrue(analysis.roleAndGovernanceContext.contains("10b5-1"))
        assertTrue(analysis.requiresFirebaseNotice?.contains("Firebase") == true)
    }

    @Test
    fun `overview screen renders title and filing card cleanly`() {
        val sampleFiling = com.example.domain.model.FilingDomainMapper.toDomain(
            com.example.data.local.FilingWithDetails(
                filing = FilingEntity(
                    accessionNumber = "0001219888-26-000004",
                    ticker = "NVDA",
                    companyName = "NVIDIA Corporation",
                    cik = "0001045810",
                    form = "4",
                    filingDate = "2026-12-28",
                    reportDate = "2026-12-23",
                    ownerName = "Jordan Avery",
                    officerTitle = "Chief Financial Officer",
                    seniorityScore = 98,
                    priorityInsider = true,
                    tenB5One = false,
                    filingUrl = "https://www.sec.gov/Archives/edgar/data/example",
                    sourceUrl = null,
                    parseStatus = "parsed",
                    parseIssueMessage = null,
                    rawSummaryJson = null,
                    firstSeenAtEpochMs = 1000L,
                    lastUpdatedAtEpochMs = 1000L
                ),
                owners = emptyList(),
                transactions = listOf(
                    TransactionEntity(
                        id = "0001219888-26-000004|tx|0",
                        accessionNumber = "0001219888-26-000004",
                        tableType = "nonDerivative",
                        rowOrder = 0,
                        security = "Common Stock",
                        transactionDate = "2026-12-23",
                        code = "P",
                        codeMeaning = "Open-market purchase",
                        shares = 25000.0,
                        pricePerShare = 42.5,
                        estimatedValueUsd = 1062500.0,
                        acquiredDisposed = "A",
                        ownershipNature = "D",
                        priorityPurchase = true
                    )
                )
            )
        )

        composeTestRule.setContent {
            SecMonitorTheme(darkTheme = true) {
                OverviewScreen(
                    uiState = SecMonitorUiState(
                        allFilings = listOf(sampleFiling),
                        enabledCompaniesCount = 4,
                        qualifyingPurchaseTxCount = 1
                    ),
                    onRefreshNow = {},
                    onOpenFiling = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("SEC Insider Monitor").assertIsDisplayed()
        composeTestRule.onNodeWithTag("refresh_now_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("overview_list")
            .performScrollToNode(hasText("NVIDIA Corporation · NVDA"))
        composeTestRule.onNodeWithText("NVIDIA Corporation · NVDA").assertIsDisplayed()
        composeTestRule.onNodeWithText("$1,062,500 estimated value").assertIsDisplayed()
    }

    private fun assertFalse(condition: Boolean) {
        org.junit.Assert.assertFalse(condition)
    }

    private class FakeSecMonitorApiService : SecMonitorApiService {
        override suspend fun getHealth() = HealthResponse(
            ok = true,
            service = "sec-insider-monitor-api",
            version = 2,
            timestamp = "2026-12-29T13:52:00.000Z"
        )

        override suspend fun getConfig() = MonitorConfig(
            version = 1,
            updatedAt = "2026-12-29",
            monitoring = MonitoringSettings(enabled = true, lookbackDays = 7),
            companies = listOf(
                CompanyConfig("NVIDIA Corporation", "NVDA", "0001045810", true),
                CompanyConfig("Apple Inc.", "AAPL", "0000320193", true)
            ),
            filters = MonitorFilters(minimumPurchaseValueUsd = 100000.0, flag10b51Plans = true)
        )

        override suspend fun getAllFilings(days: Int) = FilingsResponse(
            ok = true,
            apiVersion = 2,
            lookbackDays = days,
            companiesChecked = 2,
            filingCount = 2,
            priorityInsiderFilingCount = 2,
            returnedPriorityFilings = 2,
            filings = listOf(
                FilingDto(
                    company = "NVIDIA Corporation",
                    ticker = "NVDA",
                    cik = "0001045810",
                    form = "4",
                    accessionNumber = "0001045810-26-000100",
                    filingDate = "2026-12-28",
                    reportDate = "2026-12-23",
                    ownerName = "Jordan Avery",
                    officerTitle = "Chief Financial Officer",
                    owners = listOf(
                        OwnerDto(
                            name = "Jordan Avery",
                            officerTitle = "Chief Financial Officer",
                            isOfficer = true,
                            seniorityScore = 98
                        )
                    ),
                    seniorityScore = 98,
                    priorityInsider = true,
                    tenB5One = false,
                    filingUrl = "https://www.sec.gov/Archives/edgar/data/example1",
                    transactions = listOf(
                        TransactionDto(
                            security = "Common Stock",
                            transactionDate = "2026-12-23",
                            code = "P",
                            shares = 25000.0,
                            pricePerShare = 42.5,
                            estimatedValueUsd = 1062500.0,
                            acquiredDisposed = "A",
                            ownershipNature = "D",
                            priorityPurchase = true
                        )
                    ),
                    parseStatus = "parsed"
                ),
                FilingDto(
                    company = "Apple Inc.",
                    ticker = "AAPL",
                    cik = "0000320193",
                    form = "4",
                    accessionNumber = "0000320193-26-000101",
                    filingDate = "2026-12-27",
                    parseStatus = "parse_empty"
                )
            ),
            parseIssues = emptyList()
        )

        override suspend fun getCompanyFilings(ticker: String, days: Int) = getAllFilings(days)
    }
}
