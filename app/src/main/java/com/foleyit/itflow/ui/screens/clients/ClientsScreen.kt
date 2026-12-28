package com.foleyit.itflow.ui.screens.clients

import com.foleyit.itflow.data.repo.openTicketsByDepartment
import com.foleyit.itflow.ui.components.DepartmentTile
import com.foleyit.itflow.ui.components.EntityRow
import com.foleyit.itflow.ui.util.avatarInitial
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.ui.components.*
import com.foleyit.itflow.ui.navigation.Screen
import com.foleyit.itflow.ui.util.rememberPagedList
import com.foleyit.itflow.ui.util.userMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientsScreen(navController: NavController) {
    var search by remember { mutableStateOf("") }
    val list = rememberPagedList<com.foleyit.itflow.data.api.ClientSummary> { page, q ->
        ApiClient.service().getClients(search = q, page = page)
    }

    val openCounts by produceState<Map<String, Int>?>(null) { value = openTicketsByDepartment() }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it; list.onSearchChanged(it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).heightIn(min = 48.dp),
            placeholder = { Text("Search departments…", style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
            textStyle = MaterialTheme.typography.bodyMedium,
            trailingIcon = {
                if (search.isNotEmpty()) IconButton(onClick = { search = ""; list.onSearchChanged("") }) { Icon(Icons.Outlined.Clear, "Clear search") }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = com.foleyit.itflow.ui.components.searchFieldColors(),
        )
        val ls = list.state
        when {
            ls.isRefreshing -> LoadingScreen()
            ls.error != null -> ErrorScreen(userMessage(ls.error), onRetry = list::retry)
            ls.items.isEmpty() -> EmptyScreen("No departments found", Icons.Outlined.Business)
            else -> {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ls.items, key = { it.id }) { c ->
                        EntityRow(
                            title = c.name,
                            subtitle = listOfNotNull(c.city, c.state).filter { it.isNotBlank() }.joinToString(", "),
                            onClick = { navController.navigate(Screen.ClientDetail.go(c.id)) },
                            leading = { DepartmentTile(c.name, size = 44.dp) },
                            trailing = {
                                openCounts?.let { counts ->
                                    val open = counts[c.name] ?: 0
                                    StatusTag("$open open", if (open > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                                }
                            },
                        )
                    }
                    if (ls.hasMore) {
                        item(key = "load_more") { LoadMoreRow(ls.isLoadingMore, list::loadMore) }
                    }
                }
            }
        }
    }
}
