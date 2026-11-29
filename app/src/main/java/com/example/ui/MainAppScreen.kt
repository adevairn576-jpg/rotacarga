package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.model.AccountRole
import com.example.data.model.CargoStatus
import com.example.data.model.UserProfileEntity
import com.example.ui.components.UserAvatarImage
import com.example.ui.screens.CargoAiScreen
import com.example.ui.screens.MapTrackingScreen
import com.example.ui.screens.NegotiationsScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.screens.ProfileSettingsSheet
import com.example.ui.screens.ReportsHistoryScreen
import com.example.ui.screens.SalesProspectionScreen
import com.example.ui.screens.SubscriptionsAdminScreen
import com.example.ui.theme.AmberCargo
import com.example.ui.viewmodel.FleetViewModel

private sealed class AppTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    data object Map : AppTab("map", R.string.nav_map, Icons.Filled.Map, Icons.Outlined.Map, "nav_tab_map")
    data object CargoAi : AppTab("cargo_ai", R.string.nav_cargo_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_tab_cargo_ai")
    data object Negotiations : AppTab("negotiations", R.string.nav_negotiations, Icons.Filled.Handshake, Icons.Outlined.Handshake, "nav_tab_negotiations")
    data object Sales : AppTab("sales", R.string.nav_sales, Icons.Filled.Campaign, Icons.Outlined.Campaign, "nav_tab_sales")
    data object Reports : AppTab("reports", R.string.nav_reports, Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_tab_reports")
}

private val appTabs = listOf(
    AppTab.Map,
    AppTab.CargoAi,
    AppTab.Negotiations,
    AppTab.Sales,
    AppTab.Reports
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(
    initialUser: UserProfileEntity,
    viewModel: FleetViewModel,
    onLogout: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val profileState by viewModel.profile.collectAsStateWithLifecycle()
    val activeProfile = profileState ?: initialUser
    val session by viewModel.session.collectAsStateWithLifecycle()
    val trucks by viewModel.trucks.collectAsStateWithLifecycle()
    val loads by viewModel.loads.collectAsStateWithLifecycle()
    val history by viewModel.routeHistory.collectAsStateWithLifecycle()
    val leads by viewModel.salesLeads.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val subscriptions by viewModel.platformSubscriptions.collectAsStateWithLifecycle()
    val negotiations by viewModel.negotiations.collectAsStateWithLifecycle()
    val proposals by viewModel.selectedNegotiationProposals.collectAsStateWithLifecycle()
    val negotiationAiAdviceState by viewModel.negotiationAiAdviceState.collectAsStateWithLifecycle()
    val routeOptState by viewModel.routeOptState.collectAsStateWithLifecycle()
    val autonomousPlanState by viewModel.autonomousPlanState.collectAsStateWithLifecycle()
    val salesPitchState by viewModel.salesPitchState.collectAsStateWithLifecycle()
    val isAutoProspecting by viewModel.isAutoProspecting.collectAsStateWithLifecycle()
    val telemetryTick by viewModel.telemetryTick.collectAsStateWithLifecycle()
    val realTimeMatches by viewModel.realTimeMatches.collectAsStateWithLifecycle()
    val maxProximityKm by viewModel.maxProximityKm.collectAsStateWithLifecycle()
    val autoNotifyNearbyDrivers by viewModel.autoNotifyNearbyDrivers.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val streamError by viewModel.streamError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMsg) {
        if (!snackbarMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMsg!!)
            viewModel.consumeSnackbar()
        }
    }
    LaunchedEffect(streamError) {
        if (!streamError.isNullOrBlank()) {
            snackbarHostState.showSnackbar(streamError!!)
        }
    }

    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showSubscriptionsScreen by remember { mutableStateOf(false) }

    if (showSubscriptionsScreen) {
        SubscriptionsAdminScreen(
            profile = activeProfile,
            isCreatorAdmin = viewModel.isCreatorAdminAccount,
            subscriptions = subscriptions,
            onSubscribePlan = viewModel::subscribeToPlan,
            onAdminUpdateStatus = viewModel::adminUpdateSubscriberStatus,
            onBack = { showSubscriptionsScreen = false }
        )
        return
    }

    val unreadCount = alerts.count { !it.read }
    val activeRole = AccountRole.entries.firstOrNull { it.name == activeProfile.role } ?: AccountRole.DRIVER

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Column {
                            Text(
                                text = "RotaCarga OS",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${activeRole.labelPt} • ${activeProfile.fullName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSubscriptionsScreen = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_subscriptions_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WorkspacePremium,
                                contentDescription = stringResource(R.string.content_desc_subscriptions),
                                tint = AmberCargo
                            )
                        }
                        IconButton(
                            onClick = { showNotificationsSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge { Text("$unreadCount") }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = stringResource(R.string.content_desc_notifications)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showProfileSheet = true },
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("open_profile_button")
                        ) {
                            UserAvatarImage(avatarUri = activeProfile.avatarUri, size = 34.dp)
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        appTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val label = stringResource(tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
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
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            appTabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                val label = stringResource(tab.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AppTab.Map.route,
                        modifier = Modifier
                            .widthIn(max = 880.dp)
                            .fillMaxSize()
                    ) {
                        composable(AppTab.Map.route) {
                            MapTrackingScreen(
                                trucks = trucks,
                                openLoads = loads.filter { it.status == CargoStatus.OPEN.name },
                                telemetryTick = telemetryTick,
                                onOptimizeTruckRoute = viewModel::optimizeRouteForTruck,
                                onAssignLoadToTruck = viewModel::assignCargoToTruck,
                                onCompleteTrip = viewModel::completeTrip,
                                onUpdateTruckGps = viewModel::updateTruckGps,
                                onNavigateToCargoAi = { navigateToTab(AppTab.CargoAi.route) }
                            )
                        }
                        composable(AppTab.CargoAi.route) {
                            CargoAiScreen(
                                trucks = trucks,
                                loads = loads,
                                realTimeMatches = realTimeMatches,
                                maxProximityKm = maxProximityKm,
                                autoNotifyNearbyDrivers = autoNotifyNearbyDrivers,
                                aiSimulationNotice = viewModel.aiSimulationNotice,
                                isCloudAiEnabled = viewModel.isCloudAiEnabled,
                                routeOptState = routeOptState,
                                autonomousPlanState = autonomousPlanState,
                                onSetMaxProximityKm = viewModel::setMaxProximityKm,
                                onToggleAutoNotifyDrivers = viewModel::setAutoNotifyNearbyDrivers,
                                onNotifyNearbyDriversNow = viewModel::notifyNearbyDriversNow,
                                onOptimizeRoute = viewModel::optimizeRouteForTruck,
                                onApplyOptimization = viewModel::applyOptimizationToTruck,
                                onRunAutonomousScan = viewModel::runAutonomousScan,
                                onAssignLoadToTruck = viewModel::assignCargoToTruck,
                                onPublishNewLoad = viewModel::publishNewCargoLoad
                            )
                        }
                        composable(AppTab.Negotiations.route) {
                            NegotiationsScreen(
                                profile = activeProfile,
                                negotiations = negotiations,
                                proposals = proposals,
                                aiAdviceState = negotiationAiAdviceState,
                                onSelectNegotiation = viewModel::selectNegotiation,
                                onCreateNegotiation = viewModel::createNegotiation,
                                onSubmitCounterProposal = viewModel::submitCounterProposal,
                                onAcceptNegotiation = viewModel::acceptNegotiation,
                                onRejectNegotiation = viewModel::rejectNegotiation,
                                onEvaluateWithAi = viewModel::evaluateNegotiationWithAi
                            )
                        }
                        composable(AppTab.Sales.route) {
                            SalesProspectionScreen(
                                leads = leads,
                                aiSimulationNotice = viewModel.aiSimulationNotice,
                                isCloudAiEnabled = viewModel.isCloudAiEnabled,
                                isAutoProspecting = isAutoProspecting,
                                salesPitchState = salesPitchState,
                                onAutoProspect = viewModel::autoProspectMixedClients,
                                onGeneratePitch = viewModel::generateSalesPitch,
                                onClearPitch = viewModel::clearSalesPitch,
                                onAdvanceLead = viewModel::advanceLeadStage,
                                onAddLead = viewModel::addSalesLead
                            )
                        }
                        composable(AppTab.Reports.route) {
                            ReportsHistoryScreen(
                                trucks = trucks,
                                history = history
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        NotificationsSheet(
            alerts = alerts,
            onMarkAllRead = viewModel::markAllAlertsRead,
            onSendTestPush = viewModel::sendTestPushAlert,
            onDismiss = { showNotificationsSheet = false }
        )
    }

    if (showProfileSheet) {
        ProfileSettingsSheet(
            profile = activeProfile,
            session = session,
            onSaveProfile = viewModel::updateProfileDetails,
            onToggleDarkMode = viewModel::setDarkMode,
            onTogglePushNotifications = viewModel::setPushNotifications,
            onToggleAutonomousMode = viewModel::setAutonomousMode,
            onOpenSubscriptions = { showSubscriptionsScreen = true },
            onLogout = onLogout,
            onDismiss = { showProfileSheet = false }
        )
    }
}
