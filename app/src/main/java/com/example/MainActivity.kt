package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.notifications.FilingNotificationManager
import com.example.ui.AiAnalysisUiState
import com.example.ui.SecMonitorViewModel
import com.example.ui.screens.FilingDetailScreen
import com.example.ui.screens.FilingsScreen
import com.example.ui.screens.InsidersScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PersonDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.theme.PurchaseEmeraldMuted
import com.example.ui.theme.PurchaseEmeraldText
import com.example.ui.theme.SecMonitorTheme
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

object Routes {
    const val OVERVIEW = "overview"
    const val INSIDERS = "insiders"
    const val FILINGS = "filings"
    const val SETTINGS = "settings"
    const val ASSISTANT = "assistant"
    const val FILING_DETAIL = "filing_detail/{accessionNumber}"
    const val PERSON_DETAIL = "person_detail/{personKey}"

    fun filingDetail(accessionNumber: String): String =
        "filing_detail/${Uri.encode(accessionNumber)}"

    fun personDetail(personKey: String): String =
        "person_detail/${Uri.encode(personKey)}"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopLevelTabs = listOf(
    NavTab(
        route = Routes.OVERVIEW,
        labelRes = R.string.nav_overview,
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_overview"
    ),
    NavTab(
        route = Routes.INSIDERS,
        labelRes = R.string.nav_insiders,
        selectedIcon = Icons.Filled.Group,
        unselectedIcon = Icons.Outlined.Group,
        testTag = "nav_insiders"
    ),
    NavTab(
        route = Routes.FILINGS,
        labelRes = R.string.nav_filings,
        selectedIcon = Icons.Filled.Description,
        unselectedIcon = Icons.Outlined.Description,
        testTag = "nav_filings"
    ),
    NavTab(
        route = Routes.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    ),
    NavTab(
        route = Routes.ASSISTANT,
        labelRes = R.string.nav_assistant,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Filled.AutoAwesome,
        testTag = "nav_assistant"
    )
)

class MainActivity : ComponentActivity() {

    private var deepLinkAccessionState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkAccessionState = intent?.getStringExtra(FilingNotificationManager.EXTRA_ACCESSION_NUMBER)

        val app = application as SecMonitorApp

        setContent {
            SecMonitorTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = TerminalBg
                ) {
                    val viewModel: SecMonitorViewModel = viewModel(
                        factory = SecMonitorViewModel.Factory(app)
                    )
                    SecMonitorRoot(
                        viewModel = viewModel,
                        pendingAccessionDeepLink = deepLinkAccessionState,
                        onConsumedDeepLink = { deepLinkAccessionState = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val accession = intent.getStringExtra(FilingNotificationManager.EXTRA_ACCESSION_NUMBER)
        if (!accession.isNullOrBlank()) {
            deepLinkAccessionState = accession
        }
    }
}

@Composable
fun SecMonitorRoot(
    viewModel: SecMonitorViewModel,
    pendingAccessionDeepLink: String?,
    onConsumedDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val aiStates by viewModel.aiStates.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(pendingAccessionDeepLink) {
        val acc = pendingAccessionDeepLink
        if (!acc.isNullOrBlank()) {
            navController.navigate(Routes.filingDetail(acc)) {
                launchSingleTop = true
            }
            onConsumedDeepLink()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelRoute = TopLevelTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = TerminalBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (isTopLevelRoute && !useNavigationRail) {
                    NavigationBar(
                        containerColor = TerminalSurface,
                        contentColor = TextPrimary
                    ) {
                        TopLevelTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val label = stringResource(tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PurchaseEmeraldText,
                                    selectedTextColor = PurchaseEmeraldText,
                                    indicatorColor = PurchaseEmeraldMuted,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useNavigationRail) {
                    NavigationRail(
                        containerColor = TerminalSurface,
                        contentColor = TextPrimary,
                        modifier = Modifier.windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                    ) {
                        TopLevelTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = PurchaseEmeraldText,
                                    selectedTextColor = PurchaseEmeraldText,
                                    indicatorColor = PurchaseEmeraldMuted,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.OVERVIEW,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.OVERVIEW) {
                        OverviewScreen(
                            uiState = uiState,
                            onRefreshNow = viewModel::refreshNow,
                            onOpenFiling = { accession ->
                                navController.navigate(Routes.filingDetail(accession))
                            }
                        )
                    }
                    composable(Routes.INSIDERS) {
                        InsidersScreen(
                            uiState = uiState,
                            onSelectTicker = viewModel::setInsiderTickerFilter,
                            onSelectRole = viewModel::setInsiderRoleFilter,
                            onSelectTxFilter = viewModel::setInsiderTxFilter,
                            onOpenPerson = { personKey ->
                                navController.navigate(Routes.personDetail(personKey))
                            }
                        )
                    }
                    composable(Routes.FILINGS) {
                        FilingsScreen(
                            uiState = uiState,
                            onSelectFilter = viewModel::setFilingsFilter,
                            onOpenFiling = { accession ->
                                navController.navigate(Routes.filingDetail(accession))
                            }
                        )
                    }
                    composable(Routes.ASSISTANT) {
                        AssistantScreen()
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            uiState = uiState,
                            hasNotificationPermission = hasNotificationPermission,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onSelectLookbackDays = viewModel::setLookbackDays,
                            onSelectRefreshInterval = viewModel::setRefreshIntervalMinutes,
                            onToggleNotifications = viewModel::setNotificationsEnabled,
                            onToggleNotifyRetrievalIssues = viewModel::setNotifyRetrievalIssues,
                            onTestConnection = viewModel::testConnection,
                            onRefreshNow = viewModel::refreshNow,
                            onClearLocalCache = viewModel::clearLocalCache
                        )
                    }
                    composable(
                        route = Routes.FILING_DETAIL,
                        arguments = listOf(navArgument("accessionNumber") { type = NavType.StringType })
                    ) { entry ->
                        val accession = Uri.decode(entry.arguments?.getString("accessionNumber").orEmpty())
                        val filing by viewModel.observeFiling(accession).collectAsStateWithLifecycle(initialValue = null)
                        val aiState = aiStates[accession] ?: AiAnalysisUiState.Idle
                        FilingDetailScreen(
                            filing = filing,
                            aiState = aiState,
                            onAnalyzeFiling = viewModel::analyzeFiling,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = Routes.PERSON_DETAIL,
                        arguments = listOf(navArgument("personKey") { type = NavType.StringType })
                    ) { entry ->
                        val personKey = Uri.decode(entry.arguments?.getString("personKey").orEmpty())
                        val person = uiState.allInsiders.firstOrNull { it.personKey == personKey }
                        PersonDetailScreen(
                            person = person,
                            onBack = { navController.popBackStack() },
                            onOpenFiling = { accession ->
                                navController.navigate(Routes.filingDetail(accession))
                            }
                        )
                    }
                }
            }
        }
    }
}
