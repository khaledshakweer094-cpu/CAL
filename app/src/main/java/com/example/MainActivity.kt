package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.LocalPriceCache
import com.example.data.remote.GoldMarketApiClient
import com.example.data.repository.GoldFirestoreRepository
import com.example.notifications.PriceAlertNotifier
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.ChartsScreen
import com.example.ui.screens.PricesHomeScreen
import com.example.ui.theme.AsaarLahzeyaTheme
import com.example.ui.viewmodel.GoldDashboardViewModel
import com.google.firebase.firestore.FirebaseFirestore

enum class AppRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    Prices("prices", "الأسعار", Icons.Filled.AttachMoney, Icons.Outlined.AttachMoney),
    Charts("charts", "الرسوم", Icons.AutoMirrored.Filled.ShowChart, Icons.AutoMirrored.Outlined.ShowChart),
    Calculator("calculator", "الحاسبة", Icons.Filled.Calculate, Icons.Outlined.Calculate);

    companion object {
        val items: List<AppRoute>
            get() = entries
    }
}

private const val ROUTE_ADMIN = "admin"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppNavigationRoot()
        }
    }
}

@Composable
fun AppNavigationRoot() {
    MainDashboardShell()
}

@Composable
fun MainDashboardShell() {
    val viewModel: GoldDashboardViewModel = viewModel(
        key = "public_market_dashboard",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GoldDashboardViewModel(
                    currentUserId = null,
                    userEmail = null,
                    isEmailVerified = false,
                    repository = GoldFirestoreRepository(db),
                    apiClient = GoldMarketApiClient(),
                    localCache = LocalPriceCache(app),
                    notifier = PriceAlertNotifier(app)
                )
            }
        }
    )

    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val marketState by viewModel.marketState.collectAsStateWithLifecycle()
    val chartState by viewModel.chartState.collectAsStateWithLifecycle()
    val userUsageStats by viewModel.userUsageStats.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val adminSession by viewModel.adminSession.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val savedCoAdmins by viewModel.savedCoAdmins.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppActiveState(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppActiveState(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AsaarLahzeyaTheme(stylePreset = appConfig.stylePreset) {
        val colors = MaterialTheme.colorScheme
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(bannerMessage) {
            val msg = bannerMessage
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearBanner()
            }
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: AppRoute.Prices.route

        fun navigateToTab(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = colors.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail && currentRoute != ROUTE_ADMIN) {
                        NavigationBar(
                            containerColor = colors.surface,
                            contentColor = colors.primary
                        ) {
                            AppRoute.items.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.onPrimaryContainer,
                                        selectedTextColor = colors.onPrimaryContainer,
                                        indicatorColor = colors.primaryContainer,
                                        unselectedIconColor = colors.secondary,
                                        unselectedTextColor = colors.secondary
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${item.route}")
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
                    if (useNavRail && currentRoute != ROUTE_ADMIN) {
                        NavigationRail(
                            containerColor = colors.surface,
                            contentColor = colors.primary
                        ) {
                            AppRoute.items.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = colors.onPrimaryContainer,
                                        selectedTextColor = colors.onPrimaryContainer,
                                        indicatorColor = colors.primaryContainer,
                                        unselectedIconColor = colors.secondary,
                                        unselectedTextColor = colors.secondary
                                    )
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Prices.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(AppRoute.Prices.route) {
                            PricesHomeScreen(
                                marketState = marketState,
                                appConfig = appConfig,
                                userUsageStats = userUsageStats,
                                onRefreshNow = { viewModel.refreshLivePrices(manual = true) },
                                onOpenAdmin = {
                                    viewModel.clearAdminLoginError()
                                    navController.navigate(ROUTE_ADMIN) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable(AppRoute.Charts.route) {
                            ChartsScreen(
                                chartState = chartState,
                                appConfig = appConfig,
                                onSelectKarat = viewModel::selectChartKarat,
                                onSelectTimeframe = viewModel::selectChartTimeframe,
                                onReloadChart = viewModel::loadChart
                            )
                        }
                        composable(AppRoute.Calculator.route) {
                            CalculatorScreen(
                                snapshot = marketState.snapshot,
                                appConfig = appConfig
                            )
                        }
                        composable(ROUTE_ADMIN) {
                            AdminScreen(
                                adminSession = adminSession,
                                isAdmin = isAdmin,
                                appConfig = appConfig,
                                userUsageStats = userUsageStats,
                                connectionStatus = marketState.connectionStatus,
                                savedCoAdmins = savedCoAdmins,
                                onBack = { navController.popBackStack() },
                                onLoginWithPasscode = viewModel::loginAdminWithPasscode,
                                onLogout = viewModel::logoutAdmin,
                                onTogglePricesUnavailable = viewModel::togglePricesUnavailable,
                                onSelectStylePreset = viewModel::updateAppStylePreset,
                                onPublishAppUpdate = viewModel::publishAppUpdate,
                                onTriggerRemotePriceUpdate = viewModel::triggerRemoteUpdateForAllUsers,
                                onCreateCoAdmin = viewModel::createCoAdmin,
                                onRevokeCoAdmin = viewModel::revokeCoAdmin,
                                onRevokeAllCoAdmins = viewModel::revokeAllCoAdmins,
                                onSaveConfig = viewModel::saveAdminConfig
                            )
                        }
                    }
                }
            }
        }
    }
}
