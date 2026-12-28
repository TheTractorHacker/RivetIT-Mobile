package com.foleyit.itflow.ui.screens.tickets

import com.foleyit.itflow.data.Capabilities
import com.foleyit.itflow.data.LocalCapabilities
import com.foleyit.itflow.ui.util.groupByDue
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.foleyit.itflow.ui.components.CollapsingHeaderColumn
import com.foleyit.itflow.ui.components.FabClearance
import androidx.navigation.NavController
import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.data.api.SavedTicketView
import com.foleyit.itflow.data.api.TicketCategory
import com.foleyit.itflow.data.api.TicketSummary
import com.foleyit.itflow.ui.components.EmptyScreen
import com.foleyit.itflow.ui.components.ErrorScreen
import com.foleyit.itflow.ui.components.LoadMoreRow
import com.foleyit.itflow.ui.components.LoadingScreen
import com.foleyit.itflow.ui.components.SectionLabel
import com.foleyit.itflow.ui.components.pressScale
import com.foleyit.itflow.ui.navigation.Screen
import com.foleyit.itflow.ui.theme.forPriority
import com.foleyit.itflow.ui.theme.statusColors
import com.foleyit.itflow.ui.components.TicketRow
import com.foleyit.itflow.ui.util.rememberPagedList
import com.foleyit.itflow.ui.util.userMessage

private const val SEGMENT_MINE = 0
private const val SEGMENT_UNASSIGNED = 1
private const val SEGMENT_OPEN = 2
private const val SEGMENT_CLOSED = 3

private fun ticketStatusColor(hex: String?): Color = try {
    Color(android.graphics.Color.parseColor(if (hex?.startsWith("#") == true) hex else "#${hex}"))
} catch (_: Exception) { Color.Gray }

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TicketsScreen(navController: NavController) {
    val largeText = LocalDensity.current.fontScale >= 1.3f
    var search by rememberSaveable { mutableStateOf("") }
    var segment by rememberSaveable { mutableIntStateOf(SEGMENT_MINE) }
    val canScan = LocalCapabilities.current.canView(Capabilities.ASSETS)
    var priorityFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var onsiteFilter by rememberSaveable { mutableStateOf<Int?>(null) }  // null=all, 1=onsite, 0=remote
    var categoryFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var categories by remember { mutableStateOf<List<TicketCategory>>(emptyList()) }
    var savedViews by remember { mutableStateOf<List<SavedTicketView>>(emptyList()) }
    var activeViewId by rememberSaveable { mutableStateOf<Int?>(null) }
    val activeView = savedViews.firstOrNull { it.id == activeViewId }
    var showViewsMenu by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val openListState = rememberLazyListState()
    val closedListState = rememberLazyListState()
    val filtersActive = priorityFilter != null || onsiteFilter != null || categoryFilter != null

    val list = rememberPagedList(segment, priorityFilter, onsiteFilter, categoryFilter, activeView,
        initialQuery = search) { page, q ->
        val view = activeView
        if (view != null) {
            val p = view.params
            ApiClient.service().getTickets(
                status = p["status"] ?: "open",
                mine = p["mine"]?.toIntOrNull() ?: 0,
                search = p["search"] ?: q,
                priority = p["priority"]?.takeIf { it.isNotBlank() },
                onsite = p["onsite"]?.toIntOrNull(),
                categoryId = p["category_id"]?.toIntOrNull(),
                overdue = p["overdue"]?.toIntOrNull(),
                dueToday = p["due_today"]?.toIntOrNull(),
                page = page
            )
        } else {
            ApiClient.service().getTickets(
                status = if (segment == SEGMENT_CLOSED) "closed" else "open",
                mine = if (segment == SEGMENT_MINE) 1 else 0,
                assigned = if (segment == SEGMENT_UNASSIGNED) "unassigned" else null,
                search = q,
                priority = priorityFilter?.takeIf { it.isNotBlank() },
                onsite = onsiteFilter,
                categoryId = categoryFilter,
                page = page
            )
        }
    }

    fun applyView(view: SavedTicketView) { activeViewId = view.id }

    LaunchedEffect(Unit) {
        runCatching { categories = ApiClient.service().getTicketCategories() }
        runCatching { savedViews = ApiClient.service().getSavedTicketViews() }
    }

    // Creating a ticket or request lives on the dock's amber button.
    Scaffold(
    ) { scaffoldPadding ->
    // Only use bottom padding — top is handled by the outer MainScreen Scaffold
    CollapsingHeaderColumn(Modifier.fillMaxSize().padding(bottom = scaffoldPadding.calculateBottomPadding()), header = {
        // Compact search + Mine filter
        // FlowRow: at large text sizes the Mine chip and icons drop to a second line instead of squeezing the field
        // until "Search" wraps letter by letter.
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it; list.onSearchChanged(it) },
                modifier = Modifier.width(140.dp).weight(1f).heightIn(min = 48.dp),
                placeholder = { Text(if (largeText) "Search" else "Search tickets…", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = ""; list.onSearchChanged("") }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Outlined.Clear, "Clear search", Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = com.foleyit.itflow.ui.components.searchFieldColors(),
                textStyle = MaterialTheme.typography.bodyMedium
            )
            if (canScan) {
                IconButton(onClick = { navController.navigate(Screen.ScanBarcode.route) }) {
                    Icon(Icons.Outlined.QrCodeScanner, "Scan a label")
                }
            }
            Box {
                IconButton(onClick = { showFilterSheet = true }) {
                    Icon(Icons.Outlined.Tune, "Filters")
                }
                if (filtersActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .size(8.dp)
                            .background(MaterialTheme.colorScheme.error, CircleShape)
                    )
                }
            }
            if (savedViews.isNotEmpty()) {
                Box {
                    IconButton(onClick = { showViewsMenu = true }) {
                        Icon(Icons.Outlined.BookmarkBorder, "Saved Views")
                    }
                    DropdownMenu(expanded = showViewsMenu, onDismissRequest = { showViewsMenu = false }) {
                        savedViews.forEach { view ->
                            DropdownMenuItem(
                                text = { Text(view.name) },
                                onClick = { showViewsMenu = false; applyView(view) }
                            )
                        }
                    }
                }
            }
        }

        activeView?.let { view ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(view.name, modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                        IconButton(onClick = { activeViewId = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, "Clear view", Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // Which tickets: mine, nobody's, everyone's open ones, or the closed ones.
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                listOf("Mine" to SEGMENT_MINE, "Unassigned" to SEGMENT_UNASSIGNED, "All open" to SEGMENT_OPEN, "Closed" to SEGMENT_CLOSED)
                    .forEach { (label, index) ->
                    val selected = segment == index && activeView == null
                    Surface(
                        selected = selected,
                        onClick = { segment = index; activeViewId = null },
                        shape = MaterialTheme.shapes.extraLarge,
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

    }) {
        val ls = list.state
        if (ls.items.isNotEmpty() && ls.isRefreshing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (ls.items.isNotEmpty() && ls.error != null) {
            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(userMessage(ls.error), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(onClick = list::retry) { Text("Retry") }
                }
            }
        }
        when {
            ls.isRefreshing && ls.items.isEmpty() -> LoadingScreen()
            ls.error != null && ls.items.isEmpty() -> ErrorScreen(userMessage(ls.error), onRetry = list::retry)
            ls.items.isEmpty() -> EmptyScreen("No tickets found", Icons.Outlined.ConfirmationNumber)
            segment != SEGMENT_CLOSED || activeView != null -> {
                // A server without the "unassigned" filter returns everyone's tickets, so it is applied here too.
                val tickets = if (segment == SEGMENT_UNASSIGNED && activeView == null) {
                    ls.items.filter { it.assignedTo.isNullOrBlank() }
                } else ls.items
                val grouped = remember(tickets) { groupByDue(tickets, System.currentTimeMillis()) }
                LazyColumn(state = openListState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = FabClearance)) {
                    grouped.forEach { (group, rows) ->
                        item(key = "header_${group.name}") {
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)) {
                                Text(group.label, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("${rows.size}", style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        items(rows, key = { it.id }) { t ->
                            TicketRow(t, onClick = { navController.navigate(Screen.TicketDetail.go(t.id)) })
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    if (ls.hasMore) {
                        item(key = "load_more") {
                            LoadMoreRow(ls.isLoadingMore, list::loadMore)
                        }
                    }
                }
            }
            else -> {
                // Closed tickets — simple flat list
                LazyColumn(
                    state = closedListState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = FabClearance),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ls.items, key = { it.id }) { t ->
                        TicketRow(t, onClick = { navController.navigate(Screen.TicketDetail.go(t.id)) })
                    }
                    if (ls.hasMore) {
                        item(key = "load_more") {
                            LoadMoreRow(ls.isLoadingMore, list::loadMore)
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Filters", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        priorityFilter = null
                        onsiteFilter = null
                        categoryFilter = null
                    }) {
                        Text("Clear all")
                    }
                }

                Spacer(Modifier.height(8.dp))
                SectionLabel("Priority")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(null to "All", "critical" to "Critical", "high" to "High",
                           "medium" to "Medium", "low" to "Low").forEach { (value, label) ->
                        FilterChip(
                            selected = priorityFilter == value,
                            onClick = { priorityFilter = if (priorityFilter == value && value != null) null else value },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel("Location")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = onsiteFilter == 1,
                        onClick = { onsiteFilter = if (onsiteFilter == 1) null else 1 },
                        label = { Text("On-Site") },
                        leadingIcon = { Icon(Icons.Outlined.LocationOn, null, Modifier.size(14.dp)) }
                    )
                    FilterChip(
                        selected = onsiteFilter == 0,
                        onClick = { onsiteFilter = if (onsiteFilter == 0) null else 0 },
                        label = { Text("Remote") },
                        leadingIcon = { Icon(Icons.Outlined.Wifi, null, Modifier.size(14.dp)) }
                    )
                }

                if (categories.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    SectionLabel("Category")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat.id,
                                onClick = { categoryFilter = if (categoryFilter == cat.id) null else cat.id },
                                label = { Text(cat.name) },
                                leadingIcon = {
                                    Surface(
                                        color = ticketStatusColor(cat.color),
                                        shape = MaterialTheme.shapes.extraSmall,
                                        modifier = Modifier.size(10.dp)
                                    ) {}
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = { showFilterSheet = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Done")
                }
            }
        }
    }
    } // end Scaffold
}
