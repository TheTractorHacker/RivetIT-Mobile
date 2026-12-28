package com.foleyit.itflow.ui.screens.tickets

import android.text.Html
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.foleyit.itflow.data.timer.ActiveTimer
import com.foleyit.itflow.data.timer.formatClock
import com.foleyit.itflow.data.timer.timeWorkedString
import com.foleyit.itflow.data.api.*
import com.foleyit.itflow.data.Capabilities
import com.foleyit.itflow.data.LocalCapabilities
import com.foleyit.itflow.data.attachments.AttachmentRules
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import com.foleyit.itflow.data.attachments.PickedFile
import com.foleyit.itflow.data.attachments.StreamingFileBody
import com.foleyit.itflow.data.attachments.describe
import com.foleyit.itflow.data.attachments.ticketAttachmentUrl
import com.foleyit.itflow.ui.navigation.Screen
import com.foleyit.itflow.ui.util.fmtDate
import java.text.NumberFormat
import java.util.Locale
import com.foleyit.itflow.ui.components.ErrorScreen
import com.foleyit.itflow.ui.components.LoadingScreen
import com.foleyit.itflow.ui.components.PriorityBadge
import com.foleyit.itflow.ui.util.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

fun stripHtml(html: String?): String {
    if (html.isNullOrBlank()) return ""
    return Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString().trim()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketDetailScreen(id: Int, navController: NavController) {
    var state by remember { mutableStateOf<Result<TicketDetail>?>(null) }
    var statuses by remember { mutableStateOf<List<TicketStatus>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Read-only roles still get the ticket; the controls that would be refused are hidden.
    val canWrite = com.foleyit.itflow.data.LocalCapabilities.current.canWrite(com.foleyit.itflow.data.Capabilities.SUPPORT)

    // The timer is app-level (saved to disk), so it keeps running when the technician leaves this ticket.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(Unit) { ActiveTimer.ensureLoaded(appContext) }
    val timerSnap by ActiveTimer.state.collectAsState()
    val mine = timerSnap?.takeIf { it.ticketId == id }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(mine?.running) {
        while (mine?.running == true) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }
    val elapsed = mine?.elapsedSec(nowMs) ?: 0L
    val timerRunning = mine?.running == true

    // Sheets
    var showReply by rememberSaveable { mutableStateOf(false) }
    var replySubmitting by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf<Float?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var replyError by remember { mutableStateOf<String?>(null) }
    var showStatusPicker by remember { mutableStateOf(false) }
    var showAddWorksheet by remember { mutableStateOf(false) }
    var showAddOuttake by remember { mutableStateOf(false) }
    var showResolveConfirm by remember { mutableStateOf(false) }
    var charges by remember { mutableStateOf<ChargesResponse?>(null) }
    var worksheets by remember { mutableStateOf<List<WorksheetSummary>>(emptyList()) }
    var outtakes by remember { mutableStateOf<List<OuttakeSummary>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var chargesEnabled by remember { mutableStateOf(false) }

    val timerDisplay = formatClock(elapsed)
    val timeWorkedText = timeWorkedString(elapsed)

    fun load() {
        scope.launch {
            state = runCatching { ApiClient.service().getTicket(id) }
            charges = runCatching { ApiClient.service().getTicketCharges(id) }.getOrNull()
            chargesEnabled = runCatching { ApiClient.profile() }.getOrNull()?.modules?.ticketChargesEnabled ?: false
            worksheets = runCatching { ApiClient.service().getTicketWorksheets(id) }.getOrDefault(emptyList())
            outtakes = runCatching { ApiClient.service().getTicketOuttakes(id) }.getOrDefault(emptyList())
            if (statuses.isEmpty()) {
                statuses = runCatching { ApiClient.service().getTicketStatuses() }.getOrDefault(emptyList())
            }
        }
    }
    LaunchedEffect(refresh) { load() }

    // Reload whenever this screen comes back to the foreground — e.g. returning from signing a
    // worksheet/outtake or the fill-worksheet screen, none of which otherwise trigger a refresh.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) load()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showAddWorksheet) {
        SelectTemplateSheet(
            title = "New Worksheet",
            onDismiss = { showAddWorksheet = false },
            onCreate = { templateId ->
                ApiClient.service().createWorksheet(id, CreateWorksheetRequest(templateId, 0))["id"]
                    ?.takeIf { it > 0 } ?: throw MissingFormIdException()
            },
            onCreated = { wsId ->
                showAddWorksheet = false
                load()
                navController.navigate(Screen.FillWorksheet.go(wsId))
            }
        )
    }

    if (showAddOuttake) {
        OuttakeSheet(
            onDismiss = { showAddOuttake = false },
            onCreate = {
                ApiClient.service().createOuttake(id, CreateWorksheetRequest())["id"]
                    ?.takeIf { it > 0 } ?: throw MissingFormIdException()
            },
            onCreated = { formId ->
                showAddOuttake = false
                load()
                navController.navigate(Screen.OuttakeSign.go(formId))
            }
        )
    }

    if (showReply) {
        ReplySheet(
            defaultTimeWorked = if (elapsed > 0) timeWorkedText else "",
            statuses = statuses,
            submitting = replySubmitting,
            uploadProgress = uploadProgress,
            errorMessage = replyError,
            onDismiss = { if (!replySubmitting) { showReply = false; replyError = null } },
            onSubmit = { reply, type, timeWorked, onsite, statusId, files ->
                if (!replySubmitting) {
                    replySubmitting = true
                    replyError = null
                    uploadProgress = if (files.isEmpty()) null else 0f
                    scope.launch {
                        try {
                            if (files.isEmpty()) {
                                ApiClient.service().addReply(id, reply, type = type,
                                    timeWorked = timeWorked.ifBlank { null }, onsite = onsite, statusId = statusId)
                            } else {
                                val total = files.sumOf { it.size }.coerceAtLeast(1L)
                                val sent = LongArray(files.size)
                                val parts = files.mapIndexed { i, f ->
                                    StreamingFileBody(context.contentResolver, f) { written ->
                                        sent[i] = written
                                        uploadProgress = (sent.sum().toFloat() / total).coerceIn(0f, 1f)
                                    }.part()
                                }
                                fun text(v: String) = v.toRequestBody("text/plain".toMediaType())
                                val fields = buildMap<String, okhttp3.RequestBody> {
                                    put("reply", text(reply)); put("type", text(type))
                                    put("onsite", text(if (onsite) "1" else "0"))
                                    timeWorked.ifBlank { null }?.let { put("time_worked", text(it)) }
                                    statusId?.let { put("status_id", text(it.toString())) }
                                }
                                val result = ApiClient.service().addReplyWithFiles(id, fields, parts)
                                val stored = result.attachments?.size ?: 0
                                if (stored < files.size) {
                                    // The reply is saved, so the sheet closes; say plainly which part did not make it.
                                    snackbar.showSnackbar("Reply posted, but ${files.size - stored} of ${files.size} attachment(s) were rejected by the server")
                                }
                            }
                            ApiClient.invalidateTicketResponses()
                            showReply = false
                            load()
                            if (mine != null) ActiveTimer.clear(appContext)
                        } catch (e: Exception) {
                            replyError = if (files.isEmpty())
                                "Could not confirm the save. Check ticket history before trying again: ${userMessage(e)}"
                            else
                                "Could not confirm the upload. Check ticket history before trying again (your draft and files are kept): ${userMessage(e)}"
                        } finally {
                            replySubmitting = false
                            uploadProgress = null
                        }
                    }
                }
            }
        )
    }

    // "Closed" is the one status name the backend treats specially (sets resolved/closed
    // timestamps); matched by exact name here to mirror that server-side check.
    val closedStatusId = statuses.firstOrNull { it.name == "Closed" }?.id
    val isResolved = state?.getOrNull()?.status == "Closed"

    if (showResolveConfirm) {
        AlertDialog(
            onDismissRequest = { showResolveConfirm = false },
            title = { Text("Resolve Ticket?") },
            text = { Text("This will mark the ticket as Closed.") },
            confirmButton = {
                TextButton(onClick = {
                    showResolveConfirm = false
                    closedStatusId?.let { csid ->
                        scope.launch {
                            runCatching { ApiClient.service().updateTicketStatus(id, mapOf("status_id" to csid)) }
                                .onSuccess { load(); snackbar.showSnackbar("Ticket resolved") }
                                .onFailure { snackbar.showSnackbar("Failed to resolve ticket: ${userMessage(it)}") }
                        }
                    }
                }) { Text("Resolve") }
            },
            dismissButton = {
                TextButton(onClick = { showResolveConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showStatusPicker && statuses.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showStatusPicker = false }) {
            Column(Modifier.padding(16.dp).navigationBarsPadding()) {
                Text("Change Status", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                statuses.forEach { s ->
                    val isCurrentStatus = state?.getOrNull()?.status == s.name
                    val statusColor = parseStatusColor(s.color)
                    Surface(
                        onClick = {
                            showStatusPicker = false
                            scope.launch {
                                try {
                                    ApiClient.service().updateTicketStatus(id, mapOf("status_id" to s.id))
                                    load()
                                } catch (e: Exception) {
                                    snackbar.showSnackbar("Failed to update status: ${userMessage(e)}")
                                }
                            }
                        },
                        color = if (isCurrentStatus) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = statusColor.copy(alpha = 0.15f),
                                shape = MaterialTheme.shapes.extraLarge,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(statusIcon(s.name), null, Modifier.size(20.dp), tint = statusColor)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(s.name, style = MaterialTheme.typography.bodyMedium)
                            if (isCurrentStatus) {
                                Spacer(Modifier.weight(1f))
                                Icon(Icons.Outlined.Check, null, Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    fun toggleTimer() {
        if (timerRunning) {
            ActiveTimer.pause(appContext)
        } else {
            state?.getOrNull()?.let { t ->
                if (!ActiveTimer.start(appContext, t.id, t.number, t.subject, t.client)) {
                    scope.launch {
                        snackbar.showSnackbar("A timer is already running on #${timerSnap?.number}. Open that ticket to log or discard it.")
                    }
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { state?.getOrNull()?.let { Text("#${it.number}") } ?: Text("Ticket") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { navController.navigate(Screen.TicketChat.go(id)) }) {
                        Icon(Icons.Outlined.Forum, "Live Chat")
                    }
                    if (canWrite && statuses.isNotEmpty()) {
                        IconButton(onClick = { showStatusPicker = true }) {
                            Icon(Icons.Outlined.SwapVert, "Change Status")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (state?.isSuccess == true && com.foleyit.itflow.data.LocalCapabilities.current.canWrite(com.foleyit.itflow.data.Capabilities.SUPPORT)) {
            val replyTo = state?.getOrNull()?.contactName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
            Surface(shadowElevation = 8.dp, shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = ::toggleTimer, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
                            Icon(if (timerRunning) Icons.Outlined.PauseCircle else Icons.Outlined.PlayCircle, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp)); Text(if (timerRunning) "Pause timer" else "Start timer")
                        }
                        if (!isResolved && closedStatusId != null) {
                            FilledTonalButton(onClick = { showResolveConfirm = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
                                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp)); Text("Resolve")
                            }
                        }
                    }
                    // Looks like a message box; opens the full reply form (note or reply, time, files, status).
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = { showReply = true }, shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Box(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                                Text(replyTo?.let { "Reply to $it, or add a note" } ?: "Reply or add a note",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        FilledIconButton(onClick = { showReply = true }, modifier = Modifier.size(48.dp), shape = MaterialTheme.shapes.medium) {
                            Icon(Icons.AutoMirrored.Outlined.Send, "Write a reply")
                        }
                    }
                }
            }
            }
        }
    ) { padding ->
        when {
            state == null -> LoadingScreen()
            state!!.isFailure -> ErrorScreen(state!!.exceptionOrNull()?.let { userMessage(it) } ?: "Something went wrong. Please try again.", onRetry = ::load)
            else -> {
                val ticket = state!!.getOrThrow()
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Timer bar
                    if (elapsed > 0 || timerRunning) {
                        item {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.medium) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Timer, null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Spacer(Modifier.width(8.dp))
                                    Text(timerDisplay, fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = MaterialTheme.typography.titleLarge.fontSize,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = { ActiveTimer.clear(appContext) }) {
                                        Text("Discard")
                                    }
                                    TextButton(onClick = { showReply = true }) {
                                        Text("Log Time")
                                    }
                                }
                            }
                        }
                    }

                    // Header card
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(16.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    PriorityBadge(ticket.priority)
                                    ticket.status?.let { status ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = MaterialTheme.shapes.small,
                                            onClick = { showStatusPicker = true }
                                        ) {
                                            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically) {
                                                Text(status, style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.Outlined.ArrowDropDown, null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (ticket.billable) {
                                        Surface(color = MaterialTheme.colorScheme.tertiaryContainer,
                                            shape = MaterialTheme.shapes.small) {
                                            Text("Billable", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(ticket.subject, style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(12.dp))
                                val who = ticket.contactName?.takeIf { it.isNotBlank() } ?: ticket.client
                                if (who != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        com.foleyit.itflow.ui.components.DepartmentTile(who)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(who, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                            listOfNotNull(
                                                ticket.client?.takeIf { it != who },
                                                ticket.contactPhone?.takeIf { it.isNotBlank() },
                                            ).joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        ticket.contactPhone?.takeIf { it.isNotBlank() }?.let { phone ->
                                            FilledTonalIconButton(onClick = {
                                                appContext.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$phone"))
                                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }) { Icon(Icons.Outlined.Phone, "Call $who") }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                InfoRow(Icons.Outlined.PersonOutline, ticket.assignedTo?.takeIf { it.isNotBlank() }?.let { "Assigned: $it" } ?: "Unassigned")
                                ticket.dueAt?.let { InfoRow(Icons.Outlined.Schedule, "Due: ${fmtDate(it)}") }
                                ticket.createdAt?.let { InfoRow(Icons.Outlined.CalendarToday, "Opened: ${fmtDate(it)}") }
                            }
                        }
                    }

                    // Description
                    if (!ticket.details.isNullOrBlank()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Description", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(8.dp))
                                    Text(stripHtml(ticket.details))
                                }
                            }
                        }
                    }

                    if (!ticket.attachments.isNullOrEmpty()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Attachments", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(4.dp))
                                    AttachmentRows(ticket.attachments)
                                }
                            }
                        }
                    }

                    // The internal edition hides charges when this module is disabled.
                    if (chargesEnabled) {
                        item {
                            ChargesCard(charges, onSaveCharge = { name, desc, qty, price ->
                                scope.launch {
                                    runCatching { ApiClient.service().addCharge(id, AddChargeRequest(name, desc, qty, price)) }
                                        .onSuccess { load() }
                                        .onFailure { snackbar.showSnackbar("Failed to add charge: ${userMessage(it)}") }
                                }
                            })
                        }
                    }

                    // Worksheets + Outtake Forms (separate sections)
                    item {
                        WorksheetsCard(
                            worksheets = worksheets,
                            outtakes = outtakes,
                            navController = navController,
                            onAddWorksheet = { showAddWorksheet = true },
                            onAddOuttake = { showAddOuttake = true },
                            onDeleteWorksheet = { wsId ->
                                scope.launch {
                                    runCatching { ApiClient.service().deleteWorksheet(wsId) }
                                        .onSuccess { load() }
                                        .onFailure { snackbar.showSnackbar("Failed to delete worksheet: ${userMessage(it)}") }
                                }
                            },
                            onToggleWorksheetComplete = { wsId, completed ->
                                scope.launch {
                                    runCatching { ApiClient.service().completeWorksheet(wsId, CompleteWorksheetRequest(completed)) }
                                        .onSuccess { load() }
                                        .onFailure { snackbar.showSnackbar("Failed to update worksheet: ${userMessage(it)}") }
                                }
                            },
                            onDeleteOuttake = { otId ->
                                scope.launch {
                                    runCatching { ApiClient.service().deleteOuttake(otId) }
                                        .onSuccess { load() }
                                        .onFailure { snackbar.showSnackbar("Failed to delete outtake form: ${userMessage(it)}") }
                                }
                            }
                        )
                    }

                    // Reply count header
                    if (ticket.replies.isNotEmpty()) {
                        item {
                            Text("${ticket.replies.size} ${if (ticket.replies.size == 1) "reply" else "replies"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }

                    // Replies
                    items(ticket.replies) { reply ->
                        ReplyCard(
                            reply, ticketId = id,
                            onDeleted = { refresh++ },
                            onDeleteFailed = { msg ->
                                scope.launch { snackbar.showSnackbar("Failed to delete: $msg") }
                            }
                        )
                    }
                }
            }
        }
    }
}

fun parseStatusColor(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
} catch (_: Exception) { Color.Gray }

// Statuses are admin-configurable on the server, so names beyond this common set can't be
// predicted — anything unrecognized falls back to a plain dot-in-circle treatment.
private fun statusIcon(name: String): androidx.compose.ui.graphics.vector.ImageVector =
    when (name.lowercase()) {
        "open", "new" -> Icons.Outlined.RadioButtonUnchecked
        "in progress" -> Icons.Outlined.Sync
        "waiting", "pending" -> Icons.Outlined.Schedule
        "closed", "resolved" -> Icons.Outlined.CheckCircle
        else -> Icons.Outlined.Circle
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReplySheet(
    defaultTimeWorked: String,
    statuses: List<TicketStatus>,
    submitting: Boolean,
    uploadProgress: Float?,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmit: (reply: String, type: String, timeWorked: String, onsite: Boolean, statusId: Int?, files: List<PickedFile>) -> Unit
) {
    var reply by rememberSaveable { mutableStateOf("") }
    var replyType by rememberSaveable { mutableStateOf("note") }
    val (initialH, initialM) = remember(defaultTimeWorked) { parseHoursMinutes(defaultTimeWorked) }
    var hours by rememberSaveable { mutableIntStateOf(initialH) }
    var minutes by rememberSaveable { mutableIntStateOf(initialM) }
    var onsite by rememberSaveable { mutableStateOf(false) }
    var selectedStatusId by rememberSaveable { mutableStateOf<Int?>(null) }
    var files by remember { mutableStateOf<List<PickedFile>>(emptyList()) }
    var attachProblem by remember { mutableStateOf<String?>(null) }
    val canAttach = LocalCapabilities.current.canWrite(Capabilities.SUPPORT)
    val resolver = androidx.compose.ui.platform.LocalContext.current.contentResolver
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        val problems = mutableListOf<String>()
        val next = files.toMutableList()
        for (uri in uris) {
            val picked = runCatching { resolver.describe(uri) }.getOrNull()
            when {
                picked == null -> problems += "Could not read the selected file"
                next.any { it.uri == uri } -> Unit // already attached: ignore a repeat pick
                next.size >= AttachmentRules.MAX_FILES -> problems += "At most ${AttachmentRules.MAX_FILES} files per reply"
                else -> AttachmentRules.problem(picked.name, picked.size)?.let { problems += it } ?: next.add(picked)
            }
        }
        files = next
        attachProblem = problems.firstOrNull()
    }

    // Mirrors the web app's reply-form "Submit & set status to…" dropdown, which excludes
    // "New" (not a status a reply returns a ticket to) and "Closed" (only ever reached via
    // "Resolved", which the backend remaps automatically).
    val statusOptions = remember(statuses) {
        statuses.filter { it.name != "New" && it.name != "Closed" }
    }

    ModalBottomSheet(onDismissRequest = { if (!submitting) onDismiss() }) {
        Column(modifier = Modifier
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()) {
            Text("Reply to ticket", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Text("Visibility", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = replyType == "note", onClick = { replyType = "note" },
                    label = { Text("Internal note") },
                    leadingIcon = { Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = replyType == "reply", onClick = { replyType = "reply" },
                    label = { Text("Public reply") },
                    leadingIcon = { Icon(Icons.Outlined.Public, null, Modifier.size(16.dp)) }
                )
            }
            Text(if (replyType == "note") "Only technicians can see this note."
                 else "Department contacts can see this reply.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            // Remote / On-Site toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !onsite,
                    onClick = { onsite = false },
                    label = { Text("Remote") },
                    leadingIcon = { Icon(Icons.Outlined.Wifi, null, Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = onsite,
                    onClick = { onsite = true },
                    label = { Text("On-Site") },
                    leadingIcon = { Icon(Icons.Outlined.LocationOn, null, Modifier.size(16.dp)) }
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = reply, onValueChange = { reply = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (replyType == "note") "Internal note" else "Public reply") },
                minLines = 4, maxLines = 8
            )
            Spacer(Modifier.height(16.dp))
            Text("Time worked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TimeStepper(label = "hr", value = hours, step = 1, range = 0..23, onChange = { hours = it })
                TimeStepper(label = "min", value = minutes, step = 5, range = 0..59, onChange = { minutes = it })
            }
            if (statusOptions.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Set status (optional)", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = selectedStatusId == null,
                        onClick = { selectedStatusId = null },
                        label = { Text("No change") }
                    )
                    statusOptions.forEach { s ->
                        FilterChip(
                            selected = selectedStatusId == s.id,
                            onClick = { selectedStatusId = s.id },
                            label = { Text(s.name) }
                        )
                    }
                }
            }
            if (canAttach) {
                Spacer(Modifier.height(16.dp))
                Text("Attachments (optional)", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                files.forEach { f ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${f.name} · ${AttachmentRules.humanSize(f.size)}", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        IconButton(onClick = { files = files - f }, enabled = !submitting) {
                            Icon(Icons.Outlined.Close, "Remove ${f.name}")
                        }
                    }
                }
                OutlinedButton(onClick = { picker.launch("*/*") }, enabled = !submitting) {
                    Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (files.isEmpty()) "Attach files" else "Add more")
                }
                attachProblem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (submitting && uploadProgress != null) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth())
                    Text("Uploading ${(uploadProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            errorMessage?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, enabled = !submitting) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (reply.isNotBlank() && !submitting) {
                            val timeWorked = if (hours > 0 || minutes > 0)
                                "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:00"
                            else ""
                            onSubmit(reply, replyType, timeWorked, onsite, selectedStatusId, files)
                        }
                    },
                    enabled = reply.isNotBlank() && !submitting
                ) {
                    if (submitting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(
                        (if (replyType == "note") "Add internal note" else "Send public reply") +
                            if (files.isNotEmpty()) " + ${files.size} file${if (files.size == 1) "" else "s"}" else ""
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun parseHoursMinutes(hhmmss: String): Pair<Int, Int> {
    val parts = hhmmss.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return h to m
}

@Composable
private fun TimeStepper(label: String, value: Int, step: Int, range: IntRange, onChange: (Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), shape = MaterialTheme.shapes.medium) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { onChange((value - step).coerceIn(range)) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Remove, "Decrease $label", Modifier.size(18.dp))
            }
            Text(
                "$value $label",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.widthIn(min = 48.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            IconButton(onClick = { onChange((value + step).coerceIn(range)) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Add, "Increase $label", Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun InfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(modifier = Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ReplyCard(reply: TicketReply, ticketId: Int, onDeleted: () -> Unit, onDeleteFailed: (String) -> Unit = {}) {
    // Backend type is 'Internal' going forward (matches the web app's own customer-hiding
    // filter); 'note' is kept for reading older entries created before that fix.
    val isNote = reply.type.equals("note", ignoreCase = true) || reply.type.equals("Internal", ignoreCase = true)
    val isFromCustomer = reply.type.equals("Client", ignoreCase = true)
    val isPublicReply = reply.type.equals("reply", ignoreCase = true) || reply.type.equals("agent", ignoreCase = true)
    val scope = rememberCoroutineScope()
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete ${if (isNote) "Note" else "Reply"}?") },
            text = { Text("This will permanently remove this ${if (isNote) "note" else "reply"}. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    scope.launch {
                        runCatching { ApiClient.service().deleteReply(ticketId, reply.id) }
                            .onSuccess { onDeleted() }
                            .onFailure { onDeleteFailed(userMessage(it)) }
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    Surface(
        color = when {
            isNote -> MaterialTheme.colorScheme.tertiaryContainer
            isPublicReply -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        shape = MaterialTheme.shapes.large,
        shadowElevation = if (isNote || isPublicReply) 0.dp else 1.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.foleyit.itflow.ui.components.DepartmentTile(reply.by, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(reply.by ?: "", style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text(fmtDate(reply.createdAt), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline)
                }
                if (isNote) {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.extraSmall) {
                        Text("Note", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                if (isFromCustomer) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.extraSmall) {
                        Text("Customer", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                if (isPublicReply) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.extraSmall) {
                        Text("Public reply", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                reply.onsite?.let { ons ->
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        color = if (ons) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (ons) Icons.Outlined.LocationOn else Icons.Outlined.Wifi,
                                null, Modifier.size(11.dp),
                                tint = if (ons) MaterialTheme.colorScheme.onSecondaryContainer
                                       else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                if (ons) "On-Site" else "Remote",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ons) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                reply.timeWorked?.let { tw ->
                    Spacer(Modifier.width(4.dp))
                    Surface(color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.extraSmall) {
                        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Timer, null, Modifier.size(11.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.width(2.dp))
                            Text(tw, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top) {
                Text(stripHtml(reply.body), modifier = Modifier.weight(1f))
                if (com.foleyit.itflow.data.LocalCapabilities.current.canWrite(com.foleyit.itflow.data.Capabilities.SUPPORT)) IconButton(onClick = { showDeleteDialog = true },
                    modifier = Modifier.size(28.dp).padding(start = 4.dp)) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                }
            }
            if (!reply.attachments.isNullOrEmpty()) {
                Spacer(Modifier.height(8.dp))
                AttachmentRows(reply.attachments)
            }
        }
    }
}

/** Attachment names with an Open button. Links open only when they are same-origin ticket uploads. */
@Composable
private fun AttachmentRows(items: List<TicketAttachment>) {
    val context = androidx.compose.ui.platform.LocalContext.current
    items.forEach { att ->
        val link = ticketAttachmentUrl(ApiClient.serverUrl, att.url)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(att.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (link != null) {
                IconButton(onClick = {
                    try {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link)))
                    } catch (_: android.content.ActivityNotFoundException) {
                        android.widget.Toast.makeText(context, "No app found to open this file", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Open ${att.name}") }
            }
        }
    }
}

@Composable
private fun ChargesCard(cr: ChargesResponse?, onSaveCharge: ((name: String, desc: String, qty: Double, price: Double) -> Unit)? = null) {
    val currency = NumberFormat.getCurrencyInstance(Locale.US)
    var expanded by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Charges", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cr != null && cr.charges.isNotEmpty()) {
                        Text(currency.format(cr.total), fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                    }
                    onSaveCharge?.takeIf { com.foleyit.itflow.data.LocalCapabilities.current.canWrite(com.foleyit.itflow.data.Capabilities.SUPPORT) }?.let {
                        FilledTonalIconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (expanded) Icons.Outlined.Close else Icons.Outlined.Add,
                                if (expanded) "Close" else "Add Charge",
                                Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            if (cr == null || cr.charges.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("No charges on this ticket.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline)
            } else {
                Spacer(Modifier.height(12.dp))
                cr.charges.forEachIndexed { i, charge ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(charge.name, fontWeight = FontWeight.Medium)
                            if (!charge.description.isNullOrBlank()) {
                                Text(charge.description, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${charge.quantity} × ${currency.format(charge.unitPrice)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(currency.format(charge.total), fontWeight = FontWeight.Medium)
                            if (charge.invoiced) {
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = MaterialTheme.shapes.extraSmall) {
                                    Text("Invoiced", modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                        }
                    }
                    if (i < cr.charges.size - 1) HorizontalDivider()
                }
            }
            if (onSaveCharge != null) {
                AnimatedVisibility(visible = expanded) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    ) {
                        AddChargeForm(
                            onCancel = { expanded = false },
                            onSave = { name, desc, qty, price ->
                                onSaveCharge(name, desc, qty, price)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorksheetsCard(
    worksheets: List<WorksheetSummary>,
    outtakes: List<OuttakeSummary>,
    navController: NavController,
    onAddWorksheet: (() -> Unit)? = null,
    onAddOuttake: (() -> Unit)? = null,
    onDeleteWorksheet: ((Int) -> Unit)? = null,
    onDeleteOuttake: ((Int) -> Unit)? = null,
    onToggleWorksheetComplete: ((Int, Boolean) -> Unit)? = null
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            // ── Worksheets ───────────────────────────────────────────────
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Worksheets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                onAddWorksheet?.takeIf { com.foleyit.itflow.data.LocalCapabilities.current.canWrite(com.foleyit.itflow.data.Capabilities.SUPPORT) }?.let { action ->
                    FilledTonalIconButton(onClick = action, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Add, "Add Worksheet", Modifier.size(16.dp))
                    }
                }
            }
            if (worksheets.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("No worksheets.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline)
            } else {
                Spacer(Modifier.height(8.dp))
                WorksheetItems(worksheets, navController, onDeleteWorksheet, onToggleWorksheetComplete)
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))

            // ── Outtake Forms ────────────────────────────────────────────
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Outtake Forms", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Contact signs on pickup", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline)
                }
                onAddOuttake?.takeIf { com.foleyit.itflow.data.LocalCapabilities.current.canWrite(com.foleyit.itflow.data.Capabilities.SUPPORT) }?.let { action ->
                    FilledTonalIconButton(onClick = action, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Add, "Add Outtake Form", Modifier.size(16.dp))
                    }
                }
            }
            if (outtakes.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("No outtake forms.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline)
            } else {
                Spacer(Modifier.height(8.dp))
                OuttakeItems(outtakes, navController, onDeleteOuttake)
            }
        }
    }
}

@Composable
private fun WorksheetItems(
    entries: List<WorksheetSummary>,
    navController: NavController,
    onDelete: ((Int) -> Unit)? = null,
    onToggleComplete: ((Int, Boolean) -> Unit)? = null
) {
    var deleteTarget by remember { mutableStateOf<WorksheetSummary?>(null) }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Worksheet?") },
            text = { Text("\"${deleteTarget!!.templateName ?: "Worksheet"}\" will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete?.invoke(deleteTarget!!.id)
                    deleteTarget = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    entries.forEachIndexed { i, ws ->
        val completed = ws.completedAt != null
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { navController.navigate(Screen.FillWorksheet.go(ws.id)) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = completed,
                onCheckedChange = { onToggleComplete?.invoke(ws.id, it) },
                enabled = !ws.signed
            )
            Column(Modifier.weight(1f)) {
                Text(ws.templateName ?: "Worksheet", fontWeight = FontWeight.Medium)
                Text(
                    when {
                        ws.signed -> "Signed by ${ws.signedName}"
                        completed -> "Completed · by ${ws.createdBy ?: ""}"
                        else -> "Not started · by ${ws.createdBy ?: ""}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (completed) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                )
            }
            IconButton(onClick = { deleteTarget = ws }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.DeleteOutline, "Delete",
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
            }
        }
        if (i < entries.size - 1) HorizontalDivider()
    }
}

@Composable
private fun OuttakeItems(
    entries: List<OuttakeSummary>,
    navController: NavController,
    onDelete: ((Int) -> Unit)? = null
) {
    var deleteTarget by remember { mutableStateOf<OuttakeSummary?>(null) }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Outtake Form?") },
            text = { Text("This outtake form will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete?.invoke(deleteTarget!!.id)
                    deleteTarget = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    entries.forEachIndexed { i, ot ->
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (ot.signed) Icons.Outlined.CheckCircle else Icons.Outlined.Draw,
                null, modifier = Modifier.size(20.dp),
                tint = if (ot.signed) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Outtake Form", fontWeight = FontWeight.Medium)
                Text(
                    if (ot.signed) "Signed by ${ot.signedName}"
                    else "Not signed · by ${ot.createdBy ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ot.signed) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                )
            }
            if (!ot.signed) {
                FilledTonalButton(
                    onClick = { navController.navigate(Screen.OuttakeSign.go(ot.id)) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.Draw, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sign", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.width(4.dp))
            }
            IconButton(onClick = { deleteTarget = ot }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.DeleteOutline, "Delete",
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
            }
        }
        if (i < entries.size - 1) HorizontalDivider()
    }
}

// Inline "Add Charge" panel rendered directly inside ChargesCard (an expanding panel, not a
// separate sheet route) — same product-catalog quick-pick, fields, and live total as before.
@Composable
private fun AddChargeForm(
    onCancel: () -> Unit,
    onSave: (name: String, desc: String, qty: Double, price: Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var qty by remember { mutableIntStateOf(1) }
    var price by remember { mutableStateOf("") }
    val total = remember(qty, price) { qty * (price.toDoubleOrNull() ?: 0.0) }
    val currency = NumberFormat.getCurrencyInstance(Locale.US)

    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("Add Charge", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(value = name, onValueChange = { name = it },
            label = { Text("Item Name *") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = desc, onValueChange = { desc = it },
            label = { Text("Description") },
            modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 3)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("Quantity", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                QtyStepper(value = qty, onChange = { qty = it })
            }
            OutlinedTextField(
                value = price, onValueChange = { price = it }, label = { Text("Unit Price") },
                leadingIcon = { Text("$") }, modifier = Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
        Spacer(Modifier.height(12.dp))
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("New line total", style = MaterialTheme.typography.labelLarge)
                Text(currency.format(total), fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    if (name.isNotBlank()) onSave(name, desc, qty.toDouble(), price.toDoubleOrNull() ?: 0.0)
                },
                enabled = name.isNotBlank()
            ) { Text("Add Charge") }
        }
    }
}

@Composable
private fun QtyStepper(value: Int, onChange: (Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), shape = MaterialTheme.shapes.medium) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { onChange((value - 1).coerceAtLeast(1)) }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.Remove, "Decrease quantity", Modifier.size(18.dp))
            }
            Text("$value", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.widthIn(min = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(onClick = { onChange(value + 1) }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.Add, "Increase quantity", Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OuttakeSheet(onDismiss: () -> Unit, onCreate: suspend () -> Int, onCreated: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var submitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = { if (!submitting) onDismiss() }) {
        Column(
            Modifier.padding(horizontal = 24.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Draw, null, Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Outtake Form", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Creates a sign-off form so the contact can sign when picking up their device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(24.dp))
            submitError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = {
                if (submitting) return@Button
                submitting = true
                submitError = null
                scope.launch {
                    try {
                        val formId = onCreate()
                        onCreated(formId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        submitError = createFormError("outtake form", e)
                    } finally {
                        submitting = false
                    }
                }
            }, enabled = !submitting, modifier = Modifier.fillMaxWidth()) {
                if (submitting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Draw, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (submitting) "Creating…" else "Create & Sign")
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss, enabled = !submitting, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectTemplateSheet(
    title: String,
    onDismiss: () -> Unit,
    onCreate: suspend (templateId: Int) -> Int,
    onCreated: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    var templates by remember { mutableStateOf<Result<List<WorksheetTemplate>>?>(null) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var submitting by remember { mutableStateOf(false) }
    var submittingTemplateId by remember { mutableStateOf<Int?>(null) }
    var submitError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(loadAttempt) {
        templates = runCatching { ApiClient.service().getWorksheetTemplates() }
    }

    ModalBottomSheet(onDismissRequest = { if (!submitting) onDismiss() }) {
        Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            when {
                templates == null -> CircularProgressIndicator(Modifier.size(24.dp))
                templates!!.isFailure -> {
                    Text("Could not load worksheet templates: ${userMessage(templates!!.exceptionOrNull()!!)}",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { templates = null; loadAttempt++ }) { Text("Retry") }
                }
                templates!!.getOrThrow().isEmpty() -> Text("No worksheet templates available.",
                    color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.bodySmall)
                else -> {
                    Text("Select Template", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    templates!!.getOrThrow().forEach { t ->
                        Surface(
                            onClick = {
                                if (submitting) return@Surface
                                submitting = true
                                submittingTemplateId = t.id
                                submitError = null
                                scope.launch {
                                    try {
                                        val worksheetId = onCreate(t.id)
                                        onCreated(worksheetId)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        submitError = createFormError("worksheet", e)
                                    } finally {
                                        submitting = false
                                        submittingTemplateId = null
                                    }
                                }
                            },
                            enabled = !submitting,
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(t.name, fontWeight = FontWeight.Medium)
                                t.description?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (submittingTemplateId == t.id) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                                }
                            }
                        }
                    }
                }
            }
            submitError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss, enabled = !submitting, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private class MissingFormIdException : IllegalStateException()

private fun createFormError(name: String, error: Exception): String = if (error is IOException || error is MissingFormIdException) {
    "Could not confirm the $name. Check the ticket before trying again."
} else {
    "Could not create $name: ${userMessage(error)}"
}
