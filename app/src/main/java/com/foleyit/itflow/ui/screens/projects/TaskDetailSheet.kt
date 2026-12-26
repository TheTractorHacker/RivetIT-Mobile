package com.foleyit.itflow.ui.screens.projects

import androidx.compose.ui.res.stringResource
import com.foleyit.itflow.data.repo.outcomeUnclear
import com.foleyit.itflow.R
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.foleyit.itflow.data.api.*
import com.foleyit.itflow.ui.util.fmtDate
import com.foleyit.itflow.ui.util.userMessage
import kotlinx.coroutines.launch
import retrofit2.HttpException

private fun sectionError(e: Throwable): String =
    if (e is HttpException && e.code() == 409) "Not available until the server finishes its database update."
    else userMessage(e)

/** Loads a list section independently so one failing endpoint never blanks the whole sheet. */
@Composable
private fun <T> rememberSection(key: Any, load: suspend () -> T): Pair<State<Result<T>?>, () -> Unit> {
    val state = remember(key) { mutableStateOf<Result<T>?>(null) }
    val scope = rememberCoroutineScope()
    val loader by rememberUpdatedState(load)
    val reload: () -> Unit = {
        scope.launch { state.value = runCatching { loader() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it } }
    }
    LaunchedEffect(key) { reload() }
    return state to reload
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailSheet(
    initial: ProjectTask,
    onDismiss: () -> Unit,
    onChanged: (ProjectTask) -> Unit,
    onMoveTo: (String) -> Unit,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var task by remember(initial.id) { mutableStateOf(initial) }
    // The board may move the task while the sheet is open; follow it.
    LaunchedEffect(initial) { task = task.copy(status = initial.status, completedAt = initial.completedAt, progress = initial.progress) }
    LaunchedEffect(initial.id) {
        runCatching { ApiClient.service().getTask(initial.id) }.onSuccess { task = it; onChanged(it) }
    }

    val (checklist, reloadChecklist) = rememberSection(initial.id) { ApiClient.service().getTaskChecklist(initial.id).items.orEmpty() }
    val (subtasks, reloadSubtasks) = rememberSection(initial.id) { ApiClient.service().getTaskSubtasks(initial.id).subtasks.orEmpty() }
    val (comments, reloadComments) = rememberSection(initial.id) { ApiClient.service().getTaskComments(initial.id).comments.orEmpty() }

    var checkText by remember { mutableStateOf("") }
    var subText by remember { mutableStateOf("") }
    var commentText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(setOf<String>()) }

    val unconfirmed = stringResource(R.string.tasks_unconfirmed)
    val unrefreshed = stringResource(R.string.tasks_unconfirmed_offline)

    /** [recheck] reloads what [block] may have changed when the server gave no clear answer. */
    fun write(key: String, failure: String, recheck: suspend () -> Unit, block: suspend () -> Unit) {
        if (key in busy) return
        busy = busy + key
        scope.launch {
            val message = runCatching { block() }.exceptionOrNull()?.let {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (!outcomeUnclear(it)) "$failure: ${userMessage(it)}"
                else if (runCatching { recheck() }.isSuccess) unconfirmed
                else unrefreshed
            }
            // Before the snackbar, which suspends until it is dismissed.
            busy = busy - key
            message?.let { snackbar.showSnackbar(it) }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(task.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskPriorityChip(task)
                task.labels.orEmpty().forEach { TaskLabelChip(it.name, it.color) }
            }

            Text("Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TASK_STATUSES.forEach { s ->
                    FilterChip(selected = task.boardStatus() == s, onClick = { onMoveTo(s) }, label = { Text(s) })
                }
            }

            // The screen's own snackbar host sits behind the sheet scrim, so show results here too.
            SnackbarHost(snackbar)

            val meta = listOfNotNull(
                task.assignees?.takeIf { it.isNotEmpty() }?.joinToString { it.name } ?: task.assignedTo,
                task.dueAt?.takeIf { it.isNotBlank() }?.let { "Due ${fmtDate(it)}" },
                task.ticketNumber?.let { "Ticket $it" }
            )
            if (meta.isNotEmpty()) Text(meta.joinToString(" • "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!task.description.isNullOrBlank()) Text(task.description!!, style = MaterialTheme.typography.bodyMedium)

            // ── Reminder / repeat (DB 2.6.209; hidden on servers that do not send them) ──
            if (task.reminderRaw() != null || task.repeatText() != null) {
                SheetSection("Reminder and repeat", null) {
                    task.reminderRaw()?.let { r ->
                        Row(Modifier.fillMaxWidth().animateContentSize(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Notifications, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                (if (task.reminderDelivered()) "Sent for " else "Reminds ") + fmtDate(r),
                                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(
                                enabled = "reminder" !in busy,
                                onClick = {
                                    write("reminder", "Couldn't clear reminder", recheck = {
                                        task = ApiClient.service().getTask(initial.id); onChanged(task)
                                    }) {
                                        task = ApiClient.service().updateTask(initial.id, mapOf("reminder_at" to ""))
                                        onChanged(task)
                                    }
                                }
                            ) { Text("Clear") }
                        }
                    }
                    task.repeatText()?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Repeat, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // ── Checklist ──
            SheetSection("Checklist", (checklist.value?.getOrNull())?.let { l -> "${l.count { it.done }}/${l.size}" }) {
                SectionBody(checklist.value, reloadChecklist, "No checklist items") { items ->
                    items.forEach { item ->
                        Row(Modifier.fillMaxWidth().animateContentSize(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = item.done, enabled = "c${item.id}" !in busy,
                                onCheckedChange = { v ->
                                    write("c${item.id}", "Couldn't update item", recheck = {
                                        ApiClient.service().getTaskChecklist(initial.id)
                                        reloadChecklist()
                                    }) {
                                        ApiClient.service().updateTaskChecklistItem(initial.id, item.id, mapOf("done" to v))
                                        reloadChecklist()
                                        runCatching { ApiClient.service().getTask(initial.id) }.onSuccess { task = it; onChanged(it) }
                                    }
                                }
                            )
                            Text(item.text, Modifier.weight(1f), textDecoration = if (item.done) TextDecoration.LineThrough else null)
                        }
                    }
                }
                AddRow("Add checklist item", checkText, { checkText = it }, "check" in busy) {
                    write("check", "Couldn't add item", recheck = {
                        val t = checkText.trim()
                        if (ApiClient.service().getTaskChecklist(initial.id).items.orEmpty().any { it.text == t }) checkText = ""
                        reloadChecklist()
                    }) {
                        ApiClient.service().addTaskChecklistItem(initial.id, mapOf("text" to checkText.trim()))
                        checkText = ""; reloadChecklist()
                        runCatching { ApiClient.service().getTask(initial.id) }.onSuccess { task = it; onChanged(it) }
                    }
                }
            }

            // ── Subtasks ──
            SheetSection("Subtasks", null) {
                SectionBody(subtasks.value, reloadSubtasks, "No subtasks") { items ->
                    items.forEach { st ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (st.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                if (st.done) "Done" else "Not done", Modifier.size(20.dp),
                                tint = if (st.done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(st.name, textDecoration = if (st.done) TextDecoration.LineThrough else null)
                        }
                    }
                }
                AddRow("Add subtask", subText, { subText = it }, "sub" in busy) {
                    write("sub", "Couldn't add subtask", recheck = {
                        val t = subText.trim()
                        if (ApiClient.service().getTaskSubtasks(initial.id).subtasks.orEmpty().any { it.name == t }) subText = ""
                        reloadSubtasks()
                    }) {
                        ApiClient.service().addTaskSubtask(initial.id, mapOf("name" to subText.trim()))
                        subText = ""; reloadSubtasks()
                    }
                }
            }

            // ── Comments ──
            SheetSection("Comments", null) {
                SectionBody(comments.value, reloadComments, "No comments yet") { items ->
                    items.forEach { c ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(listOfNotNull(c.user ?: "Former user", c.createdAt?.let(::fmtDate)).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(c.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                AddRow("Add a comment", commentText, { commentText = it }, "comment" in busy) {
                    write("comment", "Couldn't post comment", recheck = {
                        val t = commentText.trim()
                        if (ApiClient.service().getTaskComments(initial.id).comments.orEmpty().any { it.body == t }) commentText = ""
                        reloadComments()
                    }) {
                        ApiClient.service().addTaskComment(initial.id, mapOf("body" to commentText.trim()))
                        commentText = ""; reloadComments()
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetSection(title: String, trailing: String?, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

/** Loading / error-with-retry / empty / data, the same four states every list screen uses. */
@Composable
private fun <T> SectionBody(state: Result<List<T>>?, retry: () -> Unit, empty: String, rows: @Composable ColumnScope.(List<T>) -> Unit) {
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        when {
            state == null -> Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            state.isFailure -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(sectionError(state.exceptionOrNull()!!), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = retry) { Text("Retry") }
            }
            state.getOrThrow().isEmpty() -> Text(empty, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> rows(state.getOrThrow())
        }
    }
}

@Composable
private fun AddRow(label: String, value: String, onValue: (String) -> Unit, busy: Boolean, onSubmit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value, onValueChange = onValue, modifier = Modifier.weight(1f),
            label = { Text(label) }, singleLine = false, maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default)
        )
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton(onClick = onSubmit, enabled = value.isNotBlank() && !busy) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Outlined.Add, "Add")
        }
    }
}
