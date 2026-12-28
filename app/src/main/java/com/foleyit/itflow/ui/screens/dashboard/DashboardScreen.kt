package com.foleyit.itflow.ui.screens.dashboard

import com.foleyit.itflow.data.repo.openTicketsByDepartment
import com.foleyit.itflow.ui.util.userMessage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import com.foleyit.itflow.data.Capabilities
import com.foleyit.itflow.data.LocalCapabilities
import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.data.api.Appointment
import com.foleyit.itflow.data.api.DashboardResponse
import com.foleyit.itflow.data.api.TicketSummary
import com.foleyit.itflow.data.timer.ActiveTimer
import com.foleyit.itflow.data.timer.TimerSnapshot
import com.foleyit.itflow.data.timer.formatClock
import com.foleyit.itflow.ui.components.ErrorScreen
import com.foleyit.itflow.ui.components.LoadingScreen
import com.foleyit.itflow.ui.navigation.Screen
import com.foleyit.itflow.ui.util.fmtDate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.foleyit.itflow.data.repo.FeatureBadges
import com.foleyit.itflow.data.repo.FeatureCache
import com.foleyit.itflow.ui.components.DepartmentTile
import com.foleyit.itflow.ui.components.TicketRow
import com.foleyit.itflow.ui.theme.Amber
import com.foleyit.itflow.ui.theme.OnAmber
import com.foleyit.itflow.ui.theme.deep
import com.foleyit.itflow.ui.util.DueState
import com.foleyit.itflow.ui.util.dueState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Last good dashboard, so coming back to Home paints instantly instead of a full-screen spinner.
private var cachedDashboard: DashboardResponse? = null

/** How many ranked tickets Home lists; the rest are one tap away under "See all". */
private const val QUEUE_ROWS = 6

@Composable
fun DashboardScreen(navController: NavController) {
    var state by remember { mutableStateOf<Result<DashboardResponse>?>(cachedDashboard?.let { Result.success(it) }) }
    var appointmentsToday by remember { mutableStateOf<List<Appointment>>(emptyList()) }
    var activeAlerts by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(Unit) { ActiveTimer.ensureLoaded(context) }
    val timer by ActiveTimer.state.collectAsState()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer?.running) {
        while (timer?.running == true) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }
    val canWrite = LocalCapabilities.current.canWrite(Capabilities.SUPPORT)

    fun load() {
        scope.launch {
            val result = runCatching { ApiClient.service().getDashboard() }
            // Keep showing the last good data if a refresh fails; only surface the error when there is none.
            if (result.isSuccess || state?.isSuccess != true) state = result
            result.getOrNull()?.let { dash ->
                cachedDashboard = dash
                context.getSharedPreferences("widget_cache", android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putInt("open", dash.allOpen)
                    .putInt("overdue", dash.overdue)
                    .apply()
                val intent = android.content.Intent("android.appwidget.action.APPWIDGET_UPDATE")
                context.sendBroadcast(intent)
            }
        }
        scope.launch {
            appointmentsToday = runCatching {
                ApiClient.service().getAppointments(when_ = "today", mine = 1)
            }.getOrDefault(emptyList())
        }
        scope.launch {
            activeAlerts = runCatching { ApiClient.service().getAlerts(status = "new").total }.getOrDefault(0)
        }
    }

    LaunchedEffect(Unit) { load() }

    when {
        state == null -> LoadingScreen()
        state!!.isFailure -> ErrorScreen(state!!.exceptionOrNull()?.let { userMessage(it) } ?: "Error", onRetry = ::load)
        else -> {
            val dash = state!!.getOrThrow()
            val ranked = remember(dash.queue, nowMs / 60_000) { rankQueue(dash.queue, System.currentTimeMillis()) }
            // The ticket the feature card shows: the timer's ticket if one is running, else the top-ranked.
            val featured = timer?.let { t -> ranked.firstOrNull { it.id == t.ticketId } } ?: ranked.firstOrNull()
            // The list carries no contact, so the one ticket on the card is read for a name and number to call.
            val caller by produceState<Pair<String, String>?>(null, featured?.id) {
                value = featured?.id?.let { id ->
                    runCatching { ApiClient.service().getTicket(id) }.getOrNull()?.let { t ->
                        t.contactPhone?.takeIf { it.isNotBlank() }?.let { (t.contactName.orEmpty()) to it }
                    }
                }
            }
            val byDepartment by produceState<Map<String, Int>?>(null, dash.allOpen) { value = openTicketsByDepartment() }
            val listed = ranked.filter { it.id != featured?.id && it.id != timer?.ticketId }
            val approvalsCount by FeatureBadges.shared.approvals.collectAsState()
            val approvals = remember(approvalsCount) { FeatureCache.shared.approvals?.items.orEmpty() }
            val canApprove = LocalCapabilities.current.canUseApprovals()
            val canScan = LocalCapabilities.current.canView(Capabilities.ASSETS)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    NowCard(
                        timer = timer,
                        nowMs = nowMs,
                        featured = featured,
                        canWrite = canWrite,
                        caller = caller,
                        onCall = { phone ->
                            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$phone"))) }
                        },
                        onOpen = { id -> navController.navigate(Screen.TicketDetail.go(id)) },
                        onPauseResume = { t ->
                            if (t.running) ActiveTimer.pause(context)
                            else ActiveTimer.start(context, t.ticketId, t.number, t.subject, t.client)
                        },
                        onStart = { tk ->
                            if (ActiveTimer.start(context, tk.id, tk.number, tk.subject, tk.client)) {
                                navController.navigate(Screen.TicketDetail.go(tk.id))
                            }
                        }
                    )
                }

                item {
                    CountsPanel(
                        listOfNotNull(
                            Count("Overdue", dash.overdue, urgent = true) { navController.navigate(Screen.Tickets.route) },
                            dash.dueToday?.let { Count("Due today", it) { navController.navigate(Screen.Tickets.route) } },
                            Count("Mine", dash.myOpen) { navController.navigate(Screen.Tickets.route) },
                            Count("All open", dash.allOpen) { navController.navigate(Screen.Tickets.route) },
                        ),
                        listOfNotNull(
                            Count("Alerts", activeAlerts, urgent = true) { navController.navigate(Screen.Alerts.route) }.takeIf { activeAlerts > 0 },
                            dash.onsiteOpen?.takeIf { it > 0 }?.let { n -> Count("On-site", n) { navController.navigate(Screen.Tickets.route) } },
                        ),
                    )
                }

                if (listed.isNotEmpty()) {
                    item { SectionHeader("Up next", "See all") { navController.navigate(Screen.Tickets.route) } }
                    items(listed.take(QUEUE_ROWS), key = { it.id }) { ticket ->
                        TicketRow(ticket, onClick = { navController.navigate(Screen.TicketDetail.go(ticket.id)) })
                    }
                }

                if (canApprove && approvals.isNotEmpty()) {
                    item { SectionHeader("Needs your approval", "All $approvalsCount") { navController.navigate(Screen.Approvals.route) } }
                    items(approvals.take(2), key = { "approval-${it.kind.wire}-${it.id}" }) { item ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                DepartmentTile(item.requester)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2)
                                    Text(item.requester, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Spacer(Modifier.width(8.dp))
                                FilledTonalButton(onClick = { navController.navigate(Screen.ApprovalDetail.go(item.kind.wire, item.id)) }) {
                                    Text("Review")
                                }
                            }
                        }
                    }
                }

                if (appointmentsToday.isNotEmpty()) {
                    item { SectionHeader("Today's schedule", "Calendar") { navController.navigate(Screen.Appointments.route) } }
                    items(appointmentsToday) { appt ->
                        AppointmentSummaryCard(appt) {
                            navController.navigate(Screen.TicketDetail.go(appt.ticketId))
                        }
                    }
                }

                byDepartment?.takeIf { it.size > 1 }?.let { counts ->
                    item { SectionHeader("Open by department", "Directory") { navController.navigate(Screen.Clients.route) } }
                    item { DepartmentBars(counts) }
                }

                if (canScan) {
                    item {
                        OutlinedButton(
                            onClick = { navController.navigate(Screen.ScanBarcode.route) },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 50.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Outlined.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Scan equipment barcode")
                        }
                    }
                }
            }
        }
    }
}

private class Count(val label: String, val value: Int, val urgent: Boolean = false, val onClick: () -> Unit)

/** The server's counts, four across; anything extra that is worth saying goes on a second row. */
@Composable
private fun CountsPanel(main: List<Count>, extra: List<Count>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(6.dp)) {
            listOf(main, extra).filter { it.isNotEmpty() }.forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { c ->
                        Column(
                            Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(onClick = c.onClick).padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                c.value.toString(), style = MaterialTheme.typography.titleLarge,
                                color = if (c.urgent && c.value > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(c.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = onAction) { Text(action) }
    }
}

/** The one dark card on Home: the running timer, or the ticket to do next. */
@Composable
private fun NowCard(
    timer: TimerSnapshot?,
    nowMs: Long,
    featured: TicketSummary?,
    canWrite: Boolean,
    caller: Pair<String, String>?,
    onCall: (String) -> Unit,
    onOpen: (Int) -> Unit,
    onPauseResume: (TimerSnapshot) -> Unit,
    onStart: (TicketSummary) -> Unit,
) {
    val deep = MaterialTheme.colorScheme.deep()
    val on = Color.White
    val soft = Color.White.copy(alpha = 0.76f)
    val amber = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = OnAmber)
    val ghost = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White)
    if (timer == null && featured == null) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Queue is clear", style = MaterialTheme.typography.titleSmall)
                    Text("No tickets assigned to you", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }
    Surface(
        onClick = { (timer?.ticketId ?: featured?.id)?.let(onOpen) },
        color = deep, contentColor = on, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth(), shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(18.dp)) {
            if (timer != null) {
                Text(if (timer.running) "Timer running" else "Timer paused", style = MaterialTheme.typography.labelMedium, color = soft)
                Text(formatClock(timer.elapsedSec(nowMs)), style = MaterialTheme.typography.displaySmall)
                Text("#${timer.number} · ${timer.subject}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2)
                timer.client?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 1)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onPauseResume(timer) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), colors = amber, shape = MaterialTheme.shapes.medium) {
                        Icon(if (timer.running) Icons.Outlined.PauseCircle else Icons.Outlined.PlayCircle, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (timer.running) "Pause" else "Resume")
                    }
                    Button(onClick = { onOpen(timer.ticketId) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), colors = ghost, shape = MaterialTheme.shapes.medium) {
                        Text("Open ticket")
                    }
                }
            } else if (featured != null) {
                val due = dueState(featured.dueAt, nowMs)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (due is DueState.Late || featured.priority.equals("critical", true)) "Most urgent" else "Up first",
                        style = MaterialTheme.typography.labelMedium, color = soft, modifier = Modifier.weight(1f),
                    )
                    due?.let {
                        Surface(color = if (it is DueState.Late) Color(0xFFFBE5E2) else Color(0xFFFCEBCB), shape = CircleShape) {
                            Text(
                                it.label, color = if (it is DueState.Late) Color(0xFFA8261D) else Color(0xFF8A4B00),
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(featured.subject, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp), maxLines = 3)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DepartmentTile(featured.client, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        listOfNotNull(featured.client?.takeIf { it.isNotBlank() }, "#${featured.number}", featured.priority?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 2,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canWrite) {
                        Button(onClick = { onStart(featured) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), colors = amber, shape = MaterialTheme.shapes.medium) {
                            Icon(Icons.Outlined.PlayCircle, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start work")
                        }
                    }
                    if (caller != null) {
                        val (name, phone) = caller
                        Button(onClick = { onCall(phone) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), colors = ghost, shape = MaterialTheme.shapes.medium) {
                            Icon(Icons.Outlined.Phone, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Call " + name.trim().substringBefore(' '), maxLines = 1)
                        }
                    } else {
                        Button(onClick = { onOpen(featured.id) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), colors = ghost, shape = MaterialTheme.shapes.medium) {
                            Text("Open ticket")
                        }
                    }
                }
            }
        }
    }
}

/** The four departments with the most open tickets, as bars against the busiest one. */
@Composable
private fun DepartmentBars(counts: Map<String, Int>) {
    val top = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(4)
    val most = top.firstOrNull()?.value?.coerceAtLeast(1) ?: 1
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            top.forEach { (name, open) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    LinearProgressIndicator(progress = { open.toFloat() / most }, modifier = Modifier.weight(1f).height(8.dp).clip(CircleShape), drawStopIndicator = {})
                    Spacer(Modifier.width(10.dp))
                    Text("$open", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AppointmentSummaryCard(appt: Appointment, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (appt.onsite) Icons.Outlined.LocationOn else Icons.Outlined.VideoCall,
                null, modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                appt.schedule?.let {
                    Text(fmtDate(it), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
                }
                Text(appt.subject, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium, maxLines = 1)
                appt.client?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline)
                }
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}
