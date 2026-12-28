package com.foleyit.itflow.ui.screens.tickets

import com.foleyit.itflow.ui.components.searchFieldColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.data.api.ClientsResponse
import com.foleyit.itflow.data.api.ContactsResponse
import com.foleyit.itflow.data.api.CreateTicketRequest
import com.foleyit.itflow.data.api.TicketCategory
import com.foleyit.itflow.ui.components.SectionLabel
import com.foleyit.itflow.ui.navigation.Screen
import com.foleyit.itflow.ui.theme.forPriority
import com.foleyit.itflow.ui.theme.statusColors
import com.foleyit.itflow.ui.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTicketScreen(navController: NavController, presetAssetId: Int = 0, presetClientId: Int = 0) {
    var subject by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf("") }
    var priority by rememberSaveable { mutableStateOf("low") }
    var selectedClientId by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedClientName by rememberSaveable { mutableStateOf("") }
    var clients by remember { mutableStateOf<Result<ClientsResponse>?>(null) }
    var clientSearch by remember { mutableStateOf("") }
    var selectedContactId by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedContactName by rememberSaveable { mutableStateOf("") }
    var contacts by remember { mutableStateOf<Result<ContactsResponse>?>(null) }
    var contactSearch by remember { mutableStateOf("") }
    var contactLoadAttempt by remember { mutableIntStateOf(0) }
    var showContactPicker by remember { mutableStateOf(false) }
    var clientLoadAttempt by remember { mutableIntStateOf(0) }
    var showClientPicker by remember { mutableStateOf(false) }
    var categories by remember { mutableStateOf<Result<List<TicketCategory>>?>(null) }
    var categoryLoadAttempt by remember { mutableIntStateOf(0) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var selectedAssetId by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedAssetName by rememberSaveable { mutableStateOf("") }
    var assets by remember { mutableStateOf<Result<com.foleyit.itflow.data.api.AssetsResponse>?>(null) }
    var assetSearch by remember { mutableStateOf("") }
    var assetLoadAttempt by remember { mutableIntStateOf(0) }
    var showAssetPicker by remember { mutableStateOf(false) }
    var presetLoaded by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val hasDraft = subject.isNotBlank() || details.isNotBlank() || priority != "low" ||
        selectedClientId != null || selectedCategoryId != null || selectedContactId != null || selectedAssetId != null

    fun goBack() {
        if (saving) return
        if (hasDraft) showDiscardConfirm = true else navController.popBackStack()
    }
    BackHandler(enabled = hasDraft || saving) { if (!saving) showDiscardConfirm = true }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Discard ticket draft?") },
            text = { Text("Your ticket details have not been saved.") },
            confirmButton = {
                TextButton(onClick = { showDiscardConfirm = false; navController.popBackStack() }) {
                    Text("Discard")
                }
            },
            dismissButton = { TextButton(onClick = { showDiscardConfirm = false }) { Text("Keep editing") } }
        )
    }

    LaunchedEffect(showContactPicker, contactSearch, contactLoadAttempt, selectedClientId) {
        if (!showContactPicker) return@LaunchedEffect
        contacts = null
        if (contactSearch.isNotBlank()) delay(250)
        contacts = try {
            Result.success(ApiClient.service().getContacts(clientId = selectedClientId, search = contactSearch.trim()))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }

    // Opened from a department ("Create ticket" on the department screen): fill in the department.
    LaunchedEffect(presetClientId) {
        if (presetClientId <= 0 || selectedClientId != null) return@LaunchedEffect
        try {
            val c = ApiClient.service().getClient(presetClientId)
            selectedClientId = c.id; selectedClientName = c.name
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            error = "Could not load the department: ${userMessage(e)}"
        }
    }

    // Opened from an asset ("Create ticket" on the asset screen): fill in the asset and its department.
    LaunchedEffect(presetAssetId) {
        if (presetAssetId <= 0 || presetLoaded) return@LaunchedEffect
        try {
            val a = ApiClient.service().getAsset(presetAssetId)
            selectedAssetId = a.id; selectedAssetName = a.name
            if (a.clientId != null) { selectedClientId = a.clientId; selectedClientName = a.client.orEmpty() }
            presetLoaded = true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            error = "Could not load the asset: ${userMessage(e)}"
        }
    }

    LaunchedEffect(showAssetPicker, assetSearch, assetLoadAttempt, selectedClientId) {
        if (!showAssetPicker) return@LaunchedEffect
        assets = null
        if (assetSearch.isNotBlank()) delay(250)
        assets = try {
            Result.success(ApiClient.service().getAssets(search = assetSearch.trim(), page = 1, clientId = selectedClientId))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }

    LaunchedEffect(showClientPicker, clientSearch, clientLoadAttempt) {
        if (!showClientPicker) return@LaunchedEffect
        // The API retains client_id; the app calls these records departments.
        clients = null
        if (clientSearch.isNotBlank()) delay(250)
        clients = try {
            Result.success(ApiClient.service().getClients(search = clientSearch.trim(), page = 1))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    LaunchedEffect(categoryLoadAttempt) {
        categories = try {
            Result.success(ApiClient.service().getTicketCategories())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // The inline message sits at the bottom of a scrollable form, below the visible area on most phones,
    // so surface every error in the snackbar above the Create button as well.
    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it) } }

    fun submit() {
        if (saving) return
        if (subject.isBlank()) { error = "Subject required"; return }
        saving = true; error = null
        scope.launch {
            try {
                val created = ApiClient.service().createTicket(
                    CreateTicketRequest(
                        subject = subject.trim(),
                        details = details.trim(),
                        clientId = selectedClientId,
                        priority = priority,
                        categoryId = selectedCategoryId,
                        contactId = selectedContactId,
                        assetId = selectedAssetId
                    )
                )
                val ticketId = created["id"]?.takeIf { it > 0 }
                    ?: throw IllegalStateException("Server did not return a ticket ID")
                ApiClient.invalidateTicketResponses()
                navController.navigate(Screen.TicketDetail.go(ticketId)) {
                    popUpTo(navController.currentBackStackEntry?.destination?.route ?: Screen.CreateTicket.route) { inclusive = true }
                }
            } catch (e: Exception) {
                error = "Could not confirm ticket creation. Check Tickets before trying again: ${userMessage(e)}"
            } finally { saving = false }
        }
    }

    if (showClientPicker) {
        ModalBottomSheet(
            onDismissRequest = { showClientPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.heightIn(max = 600.dp).padding(16.dp).navigationBarsPadding()) {
                Text("Select Department", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = clientSearch, onValueChange = { clientSearch = it },
                    label = { Text("Search departments") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Surface(onClick = { selectedClientId = null; selectedClientName = ""; selectedContactId = null; selectedContactName = ""; selectedAssetId = null; selectedAssetName = ""; showClientPicker = false },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("— No Department —", Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.outline)
                }
                HorizontalDivider()
                when {
                    clients == null -> CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    clients!!.isFailure -> {
                        Text("Could not load departments: ${userMessage(clients!!.exceptionOrNull()!!)}",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { clients = null; clientLoadAttempt++ }) { Text("Retry") }
                    }
                    else -> {
                        val response = clients!!.getOrThrow()
                        if (response.data.isEmpty()) Text("No departments found", Modifier.padding(16.dp))
                        LazyColumn(Modifier.heightIn(max = 480.dp)) {
                            items(response.data, key = { it.id }) { c ->
                                Surface(onClick = {
                                    if (selectedClientId != c.id) { selectedContactId = null; selectedContactName = ""; selectedAssetId = null; selectedAssetName = "" }
                                    selectedClientId = c.id; selectedClientName = c.name; showClientPicker = false
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(c.name, Modifier.padding(16.dp))
                                }
                                HorizontalDivider()
                            }
                        }
                        if (response.total > response.data.size) {
                            Text("Search by name to find more departments.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showContactPicker) {
        ModalBottomSheet(
            onDismissRequest = { showContactPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.heightIn(max = 600.dp).padding(16.dp).navigationBarsPadding()) {
                Text("Select Contact", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = contactSearch, onValueChange = { contactSearch = it },
                    label = { Text("Search contacts") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Surface(onClick = { selectedContactId = null; selectedContactName = ""; showContactPicker = false },
                    modifier = Modifier.fillMaxWidth()) {
                    Text(if (selectedClientId != null) "— Use primary contact —" else "— No Contact —",
                        Modifier.padding(16.dp), color = MaterialTheme.colorScheme.outline)
                }
                HorizontalDivider()
                when {
                    contacts == null -> CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    contacts!!.isFailure -> {
                        Text("Could not load contacts: ${userMessage(contacts!!.exceptionOrNull()!!)}",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { contacts = null; contactLoadAttempt++ }) { Text("Retry") }
                    }
                    else -> {
                        val response = contacts!!.getOrThrow()
                        if (response.data.isEmpty()) Text("No contacts found", Modifier.padding(16.dp))
                        LazyColumn(Modifier.heightIn(max = 480.dp)) {
                            items(response.data, key = { it.id }) { c ->
                                Surface(onClick = {
                                    selectedContactId = c.id; selectedContactName = c.name; showContactPicker = false
                                    // Picking a contact from an unfiltered search also fills in their department.
                                    if (selectedClientId == null && c.clientId != null) {
                                        selectedClientId = c.clientId; selectedClientName = c.client.orEmpty()
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(c.name)
                                        val sub = listOfNotNull(c.email?.takeIf { it.isNotBlank() }, c.client?.takeIf { selectedClientId == null && it.isNotBlank() })
                                        if (sub.isNotEmpty()) Text(sub.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                        if (response.total > response.data.size) {
                            Text("Search by name or email to find more contacts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showAssetPicker) {
        ModalBottomSheet(
            onDismissRequest = { showAssetPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.heightIn(max = 600.dp).padding(16.dp).navigationBarsPadding()) {
                Text("Select Asset", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(if (selectedClientId != null) "Assets of ${selectedClientName.ifBlank { "this department" }}" else "All assets (picking one also sets the department)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = assetSearch, onValueChange = { assetSearch = it },
                    label = { Text("Search assets") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Surface(onClick = { selectedAssetId = null; selectedAssetName = ""; showAssetPicker = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("— No Asset —", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.outline)
                }
                HorizontalDivider()
                when {
                    assets == null -> CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    assets!!.isFailure -> {
                        Text("Could not load assets: ${userMessage(assets!!.exceptionOrNull()!!)}",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { assets = null; assetLoadAttempt++ }) { Text("Retry") }
                    }
                    else -> {
                        val response = assets!!.getOrThrow()
                        if (response.data.isEmpty()) Text("No assets found", Modifier.padding(16.dp))
                        LazyColumn(Modifier.heightIn(max = 480.dp)) {
                            items(response.data, key = { it.id }) { a ->
                                Surface(onClick = {
                                    // An asset belongs to one department: choosing it sets the department too.
                                    if (a.clientId != null && selectedClientId != a.clientId) {
                                        selectedClientId = a.clientId; selectedClientName = a.client.orEmpty()
                                        selectedContactId = null; selectedContactName = ""
                                    }
                                    selectedAssetId = a.id; selectedAssetName = a.name; showAssetPicker = false
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(a.name)
                                        val sub = listOfNotNull(a.type, a.client.takeIf { selectedClientId == null }).filter { it.isNotBlank() }.joinToString(" · ")
                                        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                        if (response.total > response.data.size) {
                            Text("Search by name to find more assets.", style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }

    if (showCategoryPicker) {
        ModalBottomSheet(
            onDismissRequest = { showCategoryPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.heightIn(max = 600.dp).verticalScroll(rememberScrollState())
                .padding(16.dp).navigationBarsPadding()) {
                Text("Select Category", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Surface(onClick = { selectedCategoryId = null; showCategoryPicker = false },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("— No Category —", Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.outline)
                }
                HorizontalDivider()
                when {
                    categories == null -> CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp))
                    categories!!.isFailure -> {
                        Text("Could not load categories: ${userMessage(categories!!.exceptionOrNull()!!)}",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { categories = null; categoryLoadAttempt++ }) { Text("Retry") }
                    }
                    categories!!.getOrThrow().isEmpty() -> Text("No categories available", Modifier.padding(16.dp))
                    else -> categories!!.getOrThrow().forEach { cat ->
                        Surface(onClick = {
                            selectedCategoryId = cat.id; showCategoryPicker = false
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(cat.name, Modifier.padding(16.dp))
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New ticket") },
                navigationIcon = {
                    IconButton(onClick = ::goBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 8.dp
            ) {
                Box(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding()) {
                    Button(
                        onClick = ::submit,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = MaterialTheme.shapes.extraLarge
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create Ticket", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PickerField("Who is it for?", selectedClientName, "Choose a department (optional)", Icons.Outlined.Business) { showClientPicker = true }
            PickerField(
                null, selectedContactName, if (selectedClientId != null) "Primary contact (tap to search)" else "Choose a department first",
                Icons.Outlined.Person, enabled = selectedClientId != null
            ) { contactSearch = ""; showContactPicker = true }
            PickerField(
                "Their computer", selectedAssetName, if (selectedClientId == null) "Choose a department first" else "Link a device (optional)",
                Icons.Outlined.Devices, enabled = selectedClientId != null
            ) { assetSearch = ""; showAssetPicker = true }

            FieldLabel("What is wrong?") {
                OutlinedTextField(
                    value = subject, onValueChange = { subject = it },
                    placeholder = { Text("Subject *") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    shape = MaterialTheme.shapes.medium, colors = searchFieldColors()
                )
            }
            FieldLabel("Details") {
                OutlinedTextField(
                    value = details, onValueChange = { details = it },
                    placeholder = { Text("What happened, and since when?") },
                    modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 8,
                    shape = MaterialTheme.shapes.medium, colors = searchFieldColors()
                )
            }
            FieldLabel("Priority") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("low" to "Low", "medium" to "Medium", "high" to "High", "critical" to "Critical").forEach { (value, label) ->
                        PriorityTile(label, priority == value, { priority = value }, Modifier.weight(1f))
                    }
                }
            }
            if (categories?.getOrNull()?.isNotEmpty() == true || categories == null || categories?.isFailure == true) {
                PickerField("Category", categories?.getOrNull()?.firstOrNull { it.id == selectedCategoryId }?.name.orEmpty(), "Choose a category (optional)",
                    Icons.AutoMirrored.Outlined.Label) { showCategoryPicker = true }
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun FieldLabel(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
        content()
    }
}

/** A field that opens a chooser. Without a [label] it belongs to the field above. */
@Composable
private fun PickerField(
    label: String?, value: String, placeholder: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean = true, onClick: () -> Unit,
) {
    val field: @Composable () -> Unit = {
        Surface(
            onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.width(12.dp))
                Text(
                    value.ifBlank { placeholder },
                    color = if (value.isBlank()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
            }
        }
    }
    if (label == null) field() else FieldLabel(label) { field() }
}

/** One of the four priorities, filled when chosen. */
@Composable
private fun PriorityTile(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(Modifier.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
