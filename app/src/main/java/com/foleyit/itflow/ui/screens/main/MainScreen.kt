package com.foleyit.itflow.ui.screens.main

import com.foleyit.itflow.ui.components.cardListColors
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.data.local.AppPreferences
import com.foleyit.itflow.ui.components.AppDrawerContent
import com.foleyit.itflow.ui.components.BrandMark
import com.foleyit.itflow.ui.components.FloatingBottomNavBar
import com.foleyit.itflow.ui.components.OfflineBanner
import com.foleyit.itflow.ui.components.UnreadDot
import com.foleyit.itflow.ui.navigation.*
import com.foleyit.itflow.ui.theme.Motion
import com.foleyit.itflow.ui.theme.ThemeMode
import com.foleyit.itflow.ui.util.rememberIsOnline
import com.foleyit.itflow.ui.screens.appointments.AppointmentsScreen
import com.foleyit.itflow.ui.screens.worksheets.FillWorksheetScreen
import com.foleyit.itflow.ui.screens.worksheets.OuttakeSignScreen
import com.foleyit.itflow.ui.screens.profile.ProfileScreen
import com.foleyit.itflow.ui.screens.assets.*
import com.foleyit.itflow.ui.screens.projects.*
import com.foleyit.itflow.ui.screens.contracts.*
import com.foleyit.itflow.ui.screens.clients.*
import com.foleyit.itflow.ui.screens.credentials.*
import com.foleyit.itflow.ui.screens.dashboard.DashboardScreen
import com.foleyit.itflow.ui.screens.kb.KbArticleDetailScreen
import com.foleyit.itflow.ui.screens.kb.KnowledgeBaseScreen
import com.foleyit.itflow.ui.screens.notifications.NotificationsScreen
import com.foleyit.itflow.ui.screens.alerts.AlertsScreen
import com.foleyit.itflow.ui.screens.approvals.ApprovalsScreen
import com.foleyit.itflow.ui.screens.requests.RequestsScreen
import com.foleyit.itflow.ui.screens.tasks.TasksScreen
import com.foleyit.itflow.ui.screens.tickets.*
import com.foleyit.itflow.ui.screens.search.SearchScreen
import com.foleyit.itflow.ui.screens.reports.*
import com.foleyit.itflow.ui.screens.scan.ScanBarcodeScreen
import com.foleyit.itflow.ui.navigation.dockItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Widest the screen content is allowed to grow before it is centred with margins. */
private val ContentMaxWidth = 840.dp

// Routes that show the main app bar. Credentials is deliberately absent: it draws its own
// back-arrow header (it is behind a biometric gate), so listing it here stacked two app bars.
private val ROOT_ROUTES = setOf(
    Screen.Dashboard.route, Screen.Tickets.route, Screen.Clients.route, Screen.People.route,
    Screen.Assets.route, Screen.Projects.route, Screen.Contracts.route, Screen.Appointments.route,
    Screen.Notifications.route, Screen.Alerts.route,
    Screen.Approvals.route, Screen.ApprovalDetail.route, Screen.Requests.route, Screen.MyTasks.route
)

// The 5 true root screens — only these show the floating bottom nav (the rest of ROOT_ROUTES
// gets the brand top bar but is reached via the drawer, not a persistent tab).
private val BOTTOM_NAV_ROUTES = bottomNavItems.map { it.screen.route }.toSet() + Screen.People.route

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    prefs: AppPreferences,
    onLoggedOut: () -> Unit,
    deepLinkRoute: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onChangeServer: () -> Unit = {}
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var userName by remember { mutableStateOf("") }
    var userEmail by remember { mutableStateOf("") }
    var hasUnreadNotifications by remember { mutableStateOf(false) }
    var loginCapabilities by remember { mutableStateOf(com.foleyit.itflow.data.Capabilities.Unrestricted) }

    val themeMode by prefs.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    val isDarkMode = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        else -> isSystemInDarkTheme()
    }

    // Android 13+ keeps notifications off until the user grants POST_NOTIFICATIONS, so ask once
    // the main UI is showing (not on the login screen). The system suppresses the dialog after
    // repeated denials, which is the user's call to make.
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Back should dismiss an open drawer rather than leave the app.
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    LaunchedEffect(Unit) {
        userName = prefs.userName.first() ?: ""
        userEmail = prefs.userEmail.first() ?: ""
        try {
            ApiClient.profile().let { loginCapabilities = com.foleyit.itflow.data.Capabilities(it.isAdmin, it.permissions, it.limited) }
        } catch (_: Exception) {
            // Keep the permissive default; the server still enforces permissions.
        }
        try {
            hasUnreadNotifications = ApiClient.service().getDashboard().unread > 0
        } catch (_: Exception) {
            // Chrome badge only — a failed fetch here shouldn't block rendering the screen.
        }
    }

    val badges = com.foleyit.itflow.data.repo.FeatureBadges.shared
    val approvalsCount by badges.approvals.collectAsState()
    val overdueTasks by badges.overdueTasks.collectAsState()
    val missingFeatures by badges.missing.collectAsState()
    val capabilities = loginCapabilities.copy(missing = missingFeatures)

    // Keep the Approvals / My tasks badges current: when the profile is known and each time the app returns to the
    // foreground. Failures leave the last counts (the badge is a hint, the screens show the real state).
    LifecycleResumeEffect(loginCapabilities) {
        // Probe with the login's own rights, so a feature hidden for an old server comes back after an update.
        val job = scope.launch {
            if (loginCapabilities.canUseApprovals()) {
                runCatching { com.foleyit.itflow.data.repo.ApiApprovalsRepository().list() }
                    .onSuccess { com.foleyit.itflow.data.repo.FeatureCache.shared.approvals = it; badges.setApprovals(it.total) }
                    .also { badges.probed(com.foleyit.itflow.data.Capabilities.Feature.APPROVALS, it.exceptionOrNull()) }
            }
            if (loginCapabilities.canRequest()) {
                runCatching { com.foleyit.itflow.data.repo.ApiCatalogRepository().load() }
                    .also { badges.probed(com.foleyit.itflow.data.Capabilities.Feature.REQUESTS, it.exceptionOrNull()) }
            }
            if (loginCapabilities.canUseTasks()) {
                runCatching { com.foleyit.itflow.data.repo.ApiTasksRepository().list() }
                    .onSuccess { com.foleyit.itflow.data.repo.FeatureCache.shared.tasks = it; badges.setOverdueTasks(it.overdue) }
                    .also { badges.probed(com.foleyit.itflow.data.Capabilities.Feature.TASKS, it.exceptionOrNull()) }
            }
        }
        onPauseOrDispose { job.cancel() }
    }

    fun closeDrawerAndNavigate(route: String) {
        scope.launch { drawerState.close() }
        // Home is the start destination. Navigating to it with save/restore would bring back whatever was
        // stacked on it (Projects, Alerts, Notifications), so pop down to it instead.
        if (route == Screen.Dashboard.route && navController.popBackStack(route, inclusive = false)) return
        navController.navigate(route) {
            launchSingleTop = true
            if (route in BOTTOM_NAV_ROUTES) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                restoreState = true
            }
        }
    }

    LaunchedEffect(deepLinkRoute) {
        deepLinkRoute?.let {
            DeepLinks.resolve(it)?.let { route ->
                try {
                    navController.navigate(route) { launchSingleTop = true }
                } catch (_: IllegalArgumentException) {
                    // Unknown route — silently ignore rather than crash
                }
            }
            onDeepLinkConsumed()
        }
    }

    val currentDest by navController.currentBackStackEntryAsState()
    val currentRoute = currentDest?.destination?.route
    val isRootScreen = currentRoute in ROOT_ROUTES

    fun navigateToTab(route: String) {
        if (route == Screen.Dashboard.route && navController.popBackStack(route, inclusive = false)) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun signOut() {
        scope.launch {
            withContext(Dispatchers.IO) {
                try { ApiClient.service().registerFcmToken(com.foleyit.itflow.data.api.FcmTokenRequest("")) } catch (_: Exception) {}
                try { ApiClient.service().logout() } catch (_: Exception) {}
            }
            prefs.clearAuth()
            ApiClient.clearToken()
            onLoggedOut()
        }
    }

    var showSignOutConfirm by remember { mutableStateOf(false) }
    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign Out?") },
            text = { Text("You will need to sign in again to use RivetIT.") },
            confirmButton = {
                TextButton(onClick = { showSignOutConfirm = false; signOut() }) {
                    Text("Sign Out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") } }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // The menu opens from its button only. A swipe-to-open drag listens across the whole screen, so any slightly
        // sideways scroll in a list, chip row or article pulled the menu out. Swiping it shut again still works.
        gesturesEnabled = drawerState.currentValue == DrawerValue.Open || drawerState.targetValue == DrawerValue.Open,
        drawerContent = {
            AppDrawerContent(
                userName = userName,
                userEmail = userEmail,
                hasUnreadNotifications = hasUnreadNotifications,
                isDarkMode = isDarkMode,
                onToggleDarkMode = { dark -> scope.launch { prefs.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) } },
                onNavigate = ::closeDrawerAndNavigate,
                onSignOut = { scope.launch { drawerState.close() }; showSignOutConfirm = true },
                capabilities = capabilities,
                approvalsCount = approvalsCount,
                overdueTasks = overdueTasks,
            )
        }
    ) {
    Scaffold(
        // Detail screens own their system-bar insets through their inner Scaffold.
        // Applying the outer safe-drawing inset as well left a blank band above
        // their top app bars and reduced the usable height on a phone.
        contentWindowInsets = if (isRootScreen) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
        topBar = {
            if (isRootScreen) {
                val company = com.foleyit.itflow.ui.branding.LocalCompanyBranding.current.name
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            val needsAttention = approvalsCount + overdueTasks > 0
                            Box {
                                Icon(
                                    Icons.Outlined.Menu,
                                    if (needsAttention) androidx.compose.ui.res.stringResource(com.foleyit.itflow.R.string.menu_open_description) else "Menu"
                                )
                                if (needsAttention) UnreadDot(Modifier.align(Alignment.TopEnd))
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(
                                company, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            Text(
                                screenTitle(currentRoute, userName), style = MaterialTheme.typography.titleLarge,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { navController.navigate(Screen.Search.route) }) {
                            Icon(Icons.Outlined.Search, "Search")
                        }
                        IconButton(onClick = { navController.navigate(Screen.Notifications.route) }) {
                            Box {
                                Icon(Icons.Outlined.Notifications, "Notifications")
                                if (hasUnreadNotifications) {
                                    UnreadDot(Modifier.align(Alignment.TopEnd))
                                }
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (currentRoute in BOTTOM_NAV_ROUTES) {
                val hierarchy = currentDest?.destination?.hierarchy
                val canTicket = capabilities.canWrite(com.foleyit.itflow.data.Capabilities.SUPPORT)
                val canRequest = capabilities.canRequest()
                var showCreate by remember { mutableStateOf(false) }
                FloatingBottomNavBar(
                    items = dockItems(
                        canTickets = capabilities.canView(com.foleyit.itflow.data.Capabilities.SUPPORT),
                        canApprove = capabilities.canUseApprovals(),
                        canDepartments = capabilities.canView(com.foleyit.itflow.data.Capabilities.CLIENT),
                        canAssets = capabilities.canView(com.foleyit.itflow.data.Capabilities.ASSETS),
                    ),
                    isSelected = { item ->
                        // Equipment lives under Directory, so its screen keeps that tab lit.
                        val inDirectory = currentRoute == Screen.Assets.route || currentRoute == Screen.People.route
                        val route = if (inDirectory && item.screen == Screen.Clients) Screen.Clients.route else currentRoute
                        hierarchy?.any { it.route == item.screen.route } == true || route == item.screen.route
                    },
                    onSelect = ::navigateToTab,
                    badgeFor = { if (it.screen == Screen.Approvals) approvalsCount else 0 },
                    onCreate = if (!canTicket && !canRequest) null else ({
                        when {
                            canTicket && canRequest -> showCreate = true
                            canTicket -> navController.navigate(Screen.CreateTicket.route)
                            else -> navController.navigate(Screen.Requests.route)
                        }
                    }),
                )
                if (showCreate) {
                    CreateSheet(
                        onDismiss = { showCreate = false },
                        onTicket = { showCreate = false; navController.navigate(Screen.CreateTicket.route) },
                        onRequest = { showCreate = false; navController.navigate(Screen.Requests.route) },
                    )
                }
            }
        }
    ) { padding ->
        val isOnline by rememberIsOnline()
        // On wide screens (tablets, landscape) cap the content width and centre it; phone-style single-column
        // lists and forms otherwise stretch edge to edge. Phones narrower than the cap are unaffected.
        Column(Modifier.padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!isOnline) {
            OfflineBanner()
        }
        // The timer follows the technician: on the other tabs a thin strip shows it while it runs
        // (Home has its own Now card, and ticket screens carry their own timer bar).
        val directoryTabs = listOfNotNull(
            (Screen.Clients to "Departments").takeIf { capabilities.canView(com.foleyit.itflow.data.Capabilities.CLIENT) },
            (Screen.People to "People").takeIf { capabilities.canView(com.foleyit.itflow.data.Capabilities.CLIENT) },
            (Screen.Assets to "Equipment").takeIf { capabilities.canView(com.foleyit.itflow.data.Capabilities.ASSETS) },
        )
        if (directoryTabs.size > 1 && directoryTabs.any { it.first.route == currentRoute }) {
            DirectorySwitch(directoryTabs.map { it.second }, selected = directoryTabs.indexOfFirst { it.first.route == currentRoute }) { index ->
                navController.navigate(directoryTabs[index].first.route) {
                    popUpTo(navController.graph.findStartDestination().id)
                    launchSingleTop = true
                }
            }
        }
        if (isRootScreen && currentRoute != Screen.Dashboard.route) {
            RunningTimerStrip(onOpen = { id -> navController.navigate(Screen.TicketDetail.go(id)) })
        }
        androidx.compose.runtime.CompositionLocalProvider(
            com.foleyit.itflow.data.LocalCapabilities provides capabilities
        ) {
        NavHost(
            navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier.weight(1f).widthIn(max = ContentMaxWidth).fillMaxWidth(),
            // Fade + subtle rise (design reference's springy screen-transition motion) applied
            // once here, at the NavHost level, so every one of the ~35 destinations below gets
            // it uniformly without each composable() call needing its own animation params.
            enterTransition = {
                fadeIn(animationSpec = Motion.medium()) +
                    slideInVertically(animationSpec = Motion.medium()) { it / 20 }
            },
            exitTransition = { fadeOut(animationSpec = Motion.fast()) },
            popEnterTransition = {
                fadeIn(animationSpec = Motion.medium()) +
                    slideInVertically(animationSpec = Motion.medium()) { -it / 20 }
            },
            popExitTransition = { fadeOut(animationSpec = Motion.fast()) },
        ) {
            composable(Screen.Dashboard.route) { DashboardScreen(navController) }
            composable(Screen.Tickets.route) { TicketsScreen(navController) }
            composable(Screen.TicketDetail.route) {
                TicketDetailScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.TicketChat.route) {
                TicketChatScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.Clients.route) { ClientsScreen(navController) }
            composable(Screen.People.route) { com.foleyit.itflow.ui.screens.clients.PeopleScreen() }
            composable(Screen.ClientDetail.route) {
                ClientDetailScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.Assets.route) { AssetsScreen(navController) }
            composable(Screen.AssetDetail.route) {
                AssetDetailScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.Projects.route) { ProjectsScreen(navController) }
            composable(Screen.ProjectDetail.route) {
                ProjectDetailScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.Contracts.route) { ContractsScreen(navController) }
            composable(Screen.ContractDetail.route) {
                ContractDetailScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.Appointments.route) { AppointmentsScreen(navController) }
            composable(Screen.Credentials.route) { RequireView(com.foleyit.itflow.data.Capabilities.CREDENTIAL, capabilities) { CredentialsScreen(navController) } }
            composable(Screen.CredDetail.route) {
                CredentialDetailScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.Notifications.route) {
                NotificationsScreen(onUnreadChanged = { hasUnreadNotifications = it }, navController = navController)
            }
            composable(Screen.Approvals.route) {
                RequireFeature(capabilities.canUseApprovals(), capabilities) { ApprovalsScreen(navController) }
            }
            composable(
                Screen.ApprovalDetail.route,
                arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.IntType }),
            ) {
                val key = com.foleyit.itflow.ui.screens.approvals.ApprovalsLogic.key(
                    it.arguments?.getString("kind"), it.arguments?.getInt("id")
                )
                RequireFeature(capabilities.canUseApprovals(), capabilities) { ApprovalsScreen(navController, openKey = key) }
            }
            composable(Screen.Requests.route) {
                RequireFeature(capabilities.canRequest(), capabilities) { RequestsScreen(navController) }
            }
            composable(Screen.MyTasks.route) {
                RequireFeature(capabilities.canUseTasks(), capabilities) { TasksScreen(navController) }
            }
            composable(Screen.Alerts.route) { RequireView(com.foleyit.itflow.data.Capabilities.RMM_ALERTS, capabilities) { AlertsScreen(navController) } }
            composable(Screen.Profile.route) { ProfileScreen(navController, prefs, onChangeServer, onLoggedOut) }
            composable(Screen.KnowledgeBase.route) { RequireView(com.foleyit.itflow.data.Capabilities.KB, capabilities) { KnowledgeBaseScreen(navController) } }
            composable(Screen.KbArticleDetail.route) {
                KbArticleDetailScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.FillWorksheet.route) {
                FillWorksheetScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.OuttakeSign.route) {
                OuttakeSignScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0, navController)
            }
            composable(Screen.CreateTicket.route) { CreateTicketScreen(navController) }
            composable(Screen.CreateTicketForClient.route) {
                CreateTicketScreen(navController, presetClientId = it.arguments?.getString("id")?.toIntOrNull() ?: 0)
            }
            composable(Screen.CreateTicketForAsset.route) {
                CreateTicketScreen(navController, presetAssetId = it.arguments?.getString("id")?.toIntOrNull() ?: 0)
            }
            composable(Screen.Search.route) { SearchScreen(navController) }
            composable(Screen.TimeReport.route) { TimeSummaryScreen(navController) }
            composable(Screen.ReportsHub.route) { ReportsHubScreen(navController) }
            composable(Screen.TicketVolumeReport.route) { TicketVolumeReportScreen(navController) }
            composable(Screen.TicketsByClientReport.route) { TicketsByClientReportScreen(navController) }
            composable(Screen.TimeByTechReport.route) { TimeByTechReportScreen(navController) }
            composable(Screen.TechPerformanceReport.route) { TechPerformanceReportScreen(navController) }
            composable(Screen.OverviewReport.route) { OverviewReportScreen(navController) }
            composable(Screen.ExpiringReport.route) { ExpiringReportScreen(navController) }
            composable(Screen.CsatReport.route) { CsatReportScreen(navController) }
            composable(Screen.RmmHealthReport.route) { RmmHealthReportScreen(navController) }
            composable(Screen.ServiceDeskReport.route) { ServiceDeskReportScreen(navController) }
            composable(Screen.TechUtilizationReport.route) { TechnicianUtilizationReportScreen(navController) }
            composable(Screen.ScanBarcode.route) { ScanBarcodeScreen(navController) }
        }
        }
        }
    }
    }
}

/** Shows [content] only when the user may view [module]; otherwise a plain explanation (deep links can still reach the route). */
@Composable
private fun RequireView(
    module: String,
    capabilities: com.foleyit.itflow.data.Capabilities,
    content: @Composable () -> Unit,
) {
    if (capabilities.canView(module)) content()
    else com.foleyit.itflow.ui.components.EmptyScreen("You don't have access to this section", Icons.Outlined.Lock)
}

@Composable
private fun RunningTimerStrip(onOpen: (Int) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.foleyit.itflow.data.timer.ActiveTimer.ensureLoaded(context) }
    val timer by com.foleyit.itflow.data.timer.ActiveTimer.state.collectAsState()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer?.running) {
        while (timer?.running == true) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }
    val t = timer ?: return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().clickable { onOpen(t.ticketId) }
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Timer, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(8.dp))
            Text(
                com.foleyit.itflow.data.timer.formatClock(t.elapsedSec(nowMs)),
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.width(12.dp))
            Text(
                (if (t.running) "" else "Paused · ") + "#${t.number} ${t.subject}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** Like [RequireView] for the features that depend on the login type rather than one module's level. */
@Composable
private fun RequireFeature(
    allowed: Boolean,
    @Suppress("UNUSED_PARAMETER") capabilities: com.foleyit.itflow.data.Capabilities,
    content: @Composable () -> Unit,
) {
    if (allowed) content()
    else com.foleyit.itflow.ui.components.EmptyScreen(
        androidx.compose.ui.res.stringResource(com.foleyit.itflow.R.string.no_access), Icons.Outlined.Lock
    )
}

private fun screenTitle(route: String?, userName: String): String = when (route) {
    Screen.Dashboard.route -> {
        val part = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            else -> "Evening"
        }
        val first = userName.trim().substringBefore(' ')
        if (first.isEmpty()) "Home" else "$part, $first"
    }
    Screen.Tickets.route -> "Tickets"
    Screen.Clients.route, Screen.People.route, Screen.Assets.route -> "Directory"
    Screen.Projects.route -> "Projects"
    Screen.Contracts.route -> "Contracts"
    Screen.Appointments.route -> "Appointments"
    Screen.Notifications.route -> "Notifications"
    Screen.Alerts.route -> "Alerts"
    Screen.Approvals.route, Screen.ApprovalDetail.route -> "Approvals"
    Screen.Requests.route -> "Requests"
    Screen.MyTasks.route -> "My tasks"
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DirectorySwitch(labels: List<String>, selected: Int, onChange: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = selected == index,
                onClick = { if (selected != index) onChange(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
            ) { Text(label, maxLines = 1) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateSheet(onDismiss: () -> Unit, onTicket: () -> Unit, onRequest: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(onClick = onTicket, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    colors = cardListColors(),
                    headlineContent = { Text("New ticket") },
                    supportingContent = { Text("Log a problem or a job") },
                    leadingContent = { Icon(Icons.Outlined.ConfirmationNumber, null) },
                )
            }
            Card(onClick = onRequest, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    colors = cardListColors(),
                    headlineContent = { Text("New request") },
                    supportingContent = { Text("Pick from the service catalogue") },
                    leadingContent = { Icon(Icons.Outlined.AddTask, null) },
                )
            }
        }
    }
}
