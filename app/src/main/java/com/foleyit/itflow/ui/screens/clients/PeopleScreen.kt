package com.foleyit.itflow.ui.screens.clients

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.data.api.Contact
import com.foleyit.itflow.ui.components.*
import com.foleyit.itflow.ui.util.rememberPagedList
import com.foleyit.itflow.ui.util.userMessage

/** Everyone the signed-in technician may see, with a way to call or write to them. */
@Composable
fun PeopleScreen() {
    var search by rememberSaveable { mutableStateOf("") }
    val list = rememberPagedList<Contact>(initialQuery = search) { page, q ->
        ApiClient.service().getContacts(search = q, page = page)
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it; list.onSearchChanged(it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).heightIn(min = 48.dp),
            placeholder = { Text("Search people…", style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
            trailingIcon = {
                if (search.isNotEmpty()) IconButton(onClick = { search = ""; list.onSearchChanged("") }) { Icon(Icons.Outlined.Clear, "Clear search") }
            },
            textStyle = MaterialTheme.typography.bodyMedium,
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = searchFieldColors(),
        )
        val ls = list.state
        when {
            ls.isRefreshing && ls.items.isEmpty() -> LoadingScreen()
            ls.error != null && ls.items.isEmpty() -> ErrorScreen(userMessage(ls.error), onRetry = list::retry)
            ls.items.isEmpty() -> EmptyScreen("No people found", Icons.Outlined.People)
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ls.items, key = { it.id }) { PersonCard(it) }
                if (ls.hasMore) item(key = "load_more") { LoadMoreRow(ls.isLoadingMore, list::loadMore) }
            }
        }
    }
}

/** A person with what they do, and buttons for whatever contact details exist. */
@Composable
fun PersonCard(c: Contact) {
    val context = LocalContext.current
    fun open(action: String, uri: String) = runCatching { context.startActivity(Intent(action, Uri.parse(uri))) }
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            DepartmentTile(c.name, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                listOfNotNull(c.title?.takeIf { it.isNotBlank() }, c.client?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    .takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
            }
            c.email?.takeIf { it.isNotBlank() }?.let { email ->
                IconButton(onClick = { open(Intent.ACTION_SENDTO, "mailto:$email") }) { Icon(Icons.Outlined.Email, "Email ${c.name}") }
            }
            c.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                FilledTonalIconButton(onClick = { open(Intent.ACTION_DIAL, "tel:$phone") }) { Icon(Icons.Outlined.Phone, "Call ${c.name}") }
            }
        }
    }
}
