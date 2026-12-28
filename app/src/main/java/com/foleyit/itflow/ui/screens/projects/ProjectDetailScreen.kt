package com.foleyit.itflow.ui.screens.projects

import com.foleyit.itflow.ui.components.cardListColors
import androidx.compose.ui.res.stringResource
import com.foleyit.itflow.data.repo.outcomeUnclear
import com.foleyit.itflow.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import com.foleyit.itflow.ui.components.EmptyScreen
import com.foleyit.itflow.ui.theme.Motion
import com.foleyit.itflow.ui.util.userMessage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.data.api.ProjectDetail
import com.foleyit.itflow.data.api.ProjectMilestone
import com.foleyit.itflow.data.api.ProjectTask
import com.foleyit.itflow.data.api.ProjectTicket
import com.foleyit.itflow.ui.components.ErrorScreen
import com.foleyit.itflow.ui.components.LoadingScreen
import com.foleyit.itflow.ui.components.SectionLabel
import com.foleyit.itflow.ui.navigation.Screen
import com.foleyit.itflow.ui.util.fmtDate
import kotlinx.coroutines.launch

private fun parseHexColor(hex: String?): Color? = try {
    if (hex.isNullOrBlank()) null
    else Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
} catch (_: Exception) { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(id: Int, navController: NavController) {
    var state by remember { mutableStateOf<Result<ProjectDetail>?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pending by remember { mutableStateOf(setOf<String>()) }

    fun load() { scope.launch { state = runCatching { ApiClient.service().getProject(id) } } }
    LaunchedEffect(Unit) { load() }

    fun toggleTask(taskId: Int) {
        val key = "t$taskId"
        if (key in pending) return
        pending = pending + key
        scope.launch {
            val result = runCatching { ApiClient.service().toggleTask(taskId) }
            result.onSuccess { updated ->
                state?.getOrNull()?.let { p ->
                    state = Result.success(p.copy(tasks = p.tasks.map { if (it.id == updated.id) updated else it }))
                }
            }.onFailure {
                snackbar.showSnackbar("Couldn't update task")
            }
            pending = pending - key
        }
    }

    fun toggleMilestone(milestoneId: Int) {
        val key = "m$milestoneId"
        if (key in pending) return
        pending = pending + key
        scope.launch {
            val result = runCatching { ApiClient.service().toggleMilestone(milestoneId) }
            result.onSuccess { updated ->
                state?.getOrNull()?.let { p ->
                    state = Result.success(p.copy(milestones = p.milestones.map { if (it.id == updated.id) updated else it }))
                }
            }.onFailure {
                snackbar.showSnackbar("Couldn't update milestone")
            }
            pending = pending - key
        }
    }

    // Press-and-hold drag: which task is held, where the finger is, and the measured drop chips.
    var dragId by remember { mutableStateOf<Int?>(null) }
    var dragPoint by remember { mutableStateOf<Offset?>(null) }
    val chipBounds = remember { mutableMapOf<String, FloatArray>() }
    var sheetTaskId by remember { mutableStateOf<Int?>(null) }

    val unconfirmed = stringResource(R.string.tasks_unconfirmed)
    val unrefreshed = stringResource(R.string.tasks_unconfirmed_offline)

    fun replaceTask(updated: ProjectTask) {
        state?.getOrNull()?.let { p ->
            state = Result.success(p.copy(tasks = p.tasks.map { if (it.id == updated.id) updated else it }))
        }
    }

    fun moveTask(task: ProjectTask, status: String) {
        if (status == task.boardStatus()) return
        val key = "t${task.id}"
        if (key in pending) return
        pending = pending + key
        scope.launch {
            val message = runCatching { ApiClient.service().updateTask(task.id, mapOf("status" to status)) }.fold(
                onSuccess = { replaceTask(it); "Moved to $status" },
                onFailure = {
                    if (outcomeUnclear(it)) {
                        // Reload without blanking the screen, so the board shows where the task really is.
                        runCatching { ApiClient.service().getProject(id) }.fold(
                            onSuccess = { p -> state = Result.success(p); unconfirmed },
                            onFailure = { unrefreshed },
                        )
                    } else "Couldn't move task: ${userMessage(it)}"
                },
            )
            // Before the snackbar, which suspends until it is dismissed.
            pending = pending - key
            snackbar.showSnackbar(message)
        }
    }

    val project = state?.getOrNull()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(project?.let { "${it.prefix ?: ""}${it.number}" } ?: "Project")
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        when {
            state == null -> LoadingScreen()
            state!!.isFailure -> ErrorScreen(state!!.exceptionOrNull()?.let { userMessage(it) } ?: "Error", onRetry = ::load)
            else -> Box(Modifier.fillMaxSize().padding(padding)) {
                val p = state!!.getOrThrow()
                val ticketsClosed = p.tickets.count { it.closedAt != null }
                val topTasks = p.tasks.topLevel()
                val tasksCompleted = topTasks.count { it.completedAt != null }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(16.dp)) {
                                Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    listOfNotNull(p.client, p.manager?.let { "Managed by $it" }).joinToString(" • "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                val statusLabel = when {
                                    p.archivedAt != null -> "Archived"
                                    p.completedAt != null -> "Completed"
                                    else -> "Open"
                                }
                                val statusColor = when {
                                    p.archivedAt != null -> MaterialTheme.colorScheme.outline
                                    p.completedAt != null -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Surface(color = statusColor.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
                                    Text(statusLabel, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelMedium, color = statusColor)
                                }
                            }
                        }
                    }

                    // Progress
                    if (topTasks.isNotEmpty() || p.tickets.isNotEmpty()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(Modifier.fillMaxWidth()) {
                                        Text("$tasksCompleted of ${topTasks.size} tasks done", style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        fmtDate(p.dueAt).takeIf { it.isNotBlank() }?.let {
                                            Text("Due $it", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    if (topTasks.isNotEmpty()) {
                                        ProgressBarRow("Tasks", tasksCompleted, topTasks.size)
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    if (p.tickets.isNotEmpty()) {
                                        ProgressBarRow("Tickets", ticketsClosed, p.tickets.size)
                                    }
                                }
                            }
                        }
                    }

                    // Dates / planning
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(16.dp)) {
                                SectionLabel("Timeline")
                                ProjectDetailRow("Start", fmtDate(p.startAt))
                                ProjectDetailRow("Due", fmtDate(p.dueAt))
                                ProjectDetailRow("Created", fmtDate(p.createdAt))
                                ProjectDetailRow("Completed", fmtDate(p.completedAt))
                                if (p.estimatedHours != null) ProjectDetailRow("Estimated Hours", "${p.estimatedHours}")
                                if (p.budgetAmount != null) ProjectDetailRow("Budget", "$${p.budgetAmount}")
                            }
                        }
                    }

                    // Description
                    if (!p.description.isNullOrBlank()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Column(Modifier.padding(16.dp)) {
                                    SectionLabel("Description")
                                    Text(p.description, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }

                    // Milestones — tap to toggle complete
                    if (p.milestones.isNotEmpty()) {
                        item { SectionLabel("Milestones") }
                        items(p.milestones, key = { "m${it.id}" }) { m ->
                            MilestoneRow(m, pending = "m${m.id}" in pending, onToggle = { toggleMilestone(m.id) })
                        }
                    }

                    // Tasks — grouped by status; long-press a card to drag it onto a status
                    item { SectionLabel("Tasks") }
                    if (topTasks.isEmpty()) {
                        item {
                            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Outlined.TaskAlt, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
                                    Spacer(Modifier.height(8.dp))
                                    Text("No tasks in this project yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } else {
                        item {
                            Text("Press and hold a task, then drag it onto a status to move it.",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        val grouped = topTasks.groupedByStatus()
                        TASK_STATUSES.forEach { status ->
                            val group = grouped[status].orEmpty()
                            if (group.isNotEmpty()) {
                                item(key = "tg$status") {
                                    Text("$status  ${group.size}", Modifier.animateItem(), style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                items(group, key = { "t${it.id}" }) { t ->
                                    TaskCard(
                                        t, pending = "t${t.id}" in pending,
                                        onToggle = { toggleTask(t.id) },
                                        onOpen = { sheetTaskId = t.id },
                                        onDragStart = { dragId = t.id; dragPoint = null },
                                        onDragMove = { dragPoint = it },
                                        onDrop = { pt ->
                                            dropTargetAt(pt.x, pt.y, chipBounds)?.let { moveTask(t, it) }
                                            dragId = null; dragPoint = null
                                        },
                                        onDragCancel = { dragId = null; dragPoint = null },
                                        onMoveTo = { moveTask(t, it) },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }

                    // Linked tickets
                    if (p.tickets.isNotEmpty()) {
                        item { SectionLabel("Linked Tickets") }
                        items(p.tickets, key = { "tk${it.id}" }) { t ->
                            TicketRow(t) { navController.navigate(Screen.TicketDetail.go(t.id)) }
                        }
                    }
                }

                val held = p.tasks.firstOrNull { it.id == dragId }
                AnimatedVisibility(
                    visible = held != null,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(tween(Motion.DurationFast)) + slideInVertically(tween(Motion.DurationMedium)) { it },
                    exit = fadeOut(tween(Motion.DurationFast)) + slideOutVertically(tween(Motion.DurationFast)) { it }
                ) {
                    StatusDropBar(
                        hover = dragPoint?.let { dropTargetAt(it.x, it.y, chipBounds) },
                        current = held?.boardStatus() ?: "",
                        onBounds = { k, b -> chipBounds[k] = b }
                    )
                }

                p.tasks.firstOrNull { it.id == sheetTaskId }?.let { t ->
                    TaskDetailSheet(
                        initial = t, onDismiss = { sheetTaskId = null },
                        onChanged = ::replaceTask, onMoveTo = { moveTask(t, it) }, snackbar = snackbar
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectDetailRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, modifier = Modifier.width(120.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProgressBarRow(label: String, done: Int, total: Int) {
    val target = if (total > 0) done.toFloat() / total.toFloat() else 0f
    val progress by animateFloatAsState(target, tween(Motion.DurationMedium), label = "progress")
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("$done/$total", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraLarge)
        )
    }
}

@Composable
private fun CompletionIcon(completed: Boolean, pending: Boolean) {
    if (pending) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
    } else {
        Icon(
            if (completed) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            null,
            tint = if (completed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun MilestoneRow(m: ProjectMilestone, pending: Boolean, onToggle: () -> Unit) {
    val completed = m.status == "completed" || m.completedAt != null
    Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, onClick = onToggle, enabled = !pending) {
        ListItem(
            colors = cardListColors(),
            leadingContent = { CompletionIcon(completed, pending) },
            headlineContent = {
                Text(m.name, textDecoration = if (completed) TextDecoration.LineThrough else null)
            },
            supportingContent = if (!m.dueAt.isNullOrBlank()) {
                { Text("Due ${fmtDate(m.dueAt)}", style = MaterialTheme.typography.labelSmall) }
            } else null
        )
    }
}

@Composable
private fun TicketRow(t: ProjectTicket, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, onClick = onClick) {
        ListItem(
            colors = cardListColors(),
            leadingContent = {
                val color = parseHexColor(t.statusColor) ?: MaterialTheme.colorScheme.outline
                Box(
                    Modifier.size(10.dp).clip(MaterialTheme.shapes.extraLarge)
                        .background(color)
                )
            },
            headlineContent = { Text(t.subject, fontWeight = FontWeight.Medium) },
            supportingContent = {
                Text(listOfNotNull(t.number, t.status).joinToString(" • "), style = MaterialTheme.typography.labelSmall)
            },
            trailingContent = { Icon(Icons.Outlined.ChevronRight, null) }
        )
    }
}
