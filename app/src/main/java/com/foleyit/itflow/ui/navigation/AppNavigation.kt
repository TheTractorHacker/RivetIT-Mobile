package com.foleyit.itflow.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.*

sealed class Screen(val route: String) {
    object Setup         : Screen("setup")
    object Login         : Screen("login")
    object Dashboard     : Screen("dashboard")
    object Tickets       : Screen("tickets")
    object TicketDetail  : Screen("tickets/{id}")    { fun go(id: Int) = "tickets/$id" }
    object TicketChat    : Screen("tickets/{id}/chat") { fun go(id: Int) = "tickets/$id/chat" }
    object People        : Screen("people")
    object Clients       : Screen("clients")
    object ClientDetail  : Screen("clients/{id}")    { fun go(id: Int) = "clients/$id" }
    object Assets        : Screen("assets")
    object AssetDetail   : Screen("assets/{id}")     { fun go(id: Int) = "assets/$id" }
    object Projects      : Screen("projects")
    object ProjectDetail : Screen("projects/{id}")   { fun go(id: Int) = "projects/$id" }
    object Contracts     : Screen("contracts")
    object ContractDetail: Screen("contracts/{id}")  { fun go(id: Int) = "contracts/$id" }
    object Credentials   : Screen("credentials")
    object CredDetail    : Screen("credentials/{id}"){ fun go(id: Int) = "credentials/$id" }
    object Notifications : Screen("notifications")
    object Appointments  : Screen("appointments")
    object FillWorksheet : Screen("worksheets/{id}/fill") { fun go(id: Int) = "worksheets/$id/fill" }
    object OuttakeSign   : Screen("outtakes/{id}/sign")   { fun go(id: Int) = "outtakes/$id/sign" }
    object CreateTicket  : Screen("tickets/create")
    object CreateTicketForClient : Screen("tickets/create/client/{id}") { fun go(clientId: Int) = "tickets/create/client/$clientId" }
    object CreateTicketForAsset : Screen("tickets/create/asset/{id}") { fun go(assetId: Int) = "tickets/create/asset/$assetId" }
    object Search        : Screen("search")
    object TimeReport    : Screen("reports/time")
    object ReportsHub    : Screen("reports")
    object TicketVolumeReport      : Screen("reports/tickets")
    object TicketsByClientReport   : Screen("reports/tickets-by-client")
    object TimeByTechReport        : Screen("reports/time-by-tech")
    object TechPerformanceReport   : Screen("reports/tech-performance")
    object OverviewReport          : Screen("reports/overview")
    object ExpiringReport          : Screen("reports/expiring")
    object CsatReport              : Screen("reports/csat")
    object RmmHealthReport         : Screen("reports/rmm-health")
    object ServiceDeskReport       : Screen("reports/service-desk")
    object TechUtilizationReport   : Screen("reports/technician-utilization")
    object ScanBarcode   : Screen("scan/barcode")
    object Profile       : Screen("profile")
    object KnowledgeBase : Screen("kb")
    object KbArticleDetail : Screen("kb/{id}") { fun go(id: Int) = "kb/$id" }
    object Alerts        : Screen("alerts")
    object Approvals     : Screen("approvals")
    /** Opens the approvals list with this item's detail already showing (push / deep link). */
    object ApprovalDetail: Screen("approvals/{kind}/{id}") { fun go(kind: String, id: Int) = "approvals/$kind/$id" }
    object Requests      : Screen("requests")
    object MyTasks       : Screen("tasks")
}

data class BottomNavItem(
    val screen: Screen,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val accessibilityLabel: String = label
)

/** Destinations that show the bottom dock. The dock itself shows [dockItems]. */
val bottomNavItems = listOf(
    BottomNavItem(Screen.Dashboard,    "Home",      Icons.Outlined.Home,                Icons.Filled.Home),
    BottomNavItem(Screen.Tickets,      "Tickets",   Icons.Outlined.ConfirmationNumber,  Icons.Filled.ConfirmationNumber),
    BottomNavItem(Screen.Approvals,    "Approvals", Icons.Outlined.HowToReg,            Icons.Filled.HowToReg),
    BottomNavItem(Screen.Clients,      "Directory", Icons.Outlined.Business,            Icons.Filled.Business),
    BottomNavItem(Screen.Assets,       "Equipment", Icons.Outlined.Devices,             Icons.Filled.Devices),
    BottomNavItem(Screen.Appointments, "Appts",     Icons.Outlined.CalendarMonth,       Icons.Filled.CalendarMonth),
)

/**
 * The four dock slots, two each side of the create button. A login without approvals gets Appointments
 * instead; Directory covers Departments and Equipment, or Equipment alone without department access.
 */
fun dockItems(canTickets: Boolean, canApprove: Boolean, canDepartments: Boolean, canAssets: Boolean): List<BottomNavItem> {
    fun item(screen: Screen) = bottomNavItems.first { it.screen == screen }
    return listOfNotNull(
        item(Screen.Dashboard),
        item(Screen.Tickets).takeIf { canTickets },
        if (canApprove) item(Screen.Approvals) else item(Screen.Appointments).takeIf { canTickets },
        when {
            canDepartments -> item(Screen.Clients)
            canAssets -> item(Screen.Assets).copy(label = "Equipment")
            else -> null
        },
    )
}
