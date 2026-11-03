package com.foleyit.itflow.ui.screens.projects

import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.foleyit.itflow.data.api.ProjectTask
import com.foleyit.itflow.ui.theme.Motion
import com.foleyit.itflow.ui.theme.forPriority
import com.foleyit.itflow.ui.theme.statusColors
import com.foleyit.itflow.ui.util.fmtDate

internal fun parseTaskColor(hex: String?): Color? = try {
    if (hex.isNullOrBlank()) null
    else Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
} catch (_: Exception) { null }

@Composable
fun TaskPriorityChip(task: ProjectTask) {
    val text = task.priorityText() ?: return
    val color = MaterialTheme.statusColors.forPriority(
        when (task.priorityLevel()) { 4 -> "critical"; 3 -> "high"; 2 -> "medium"; else -> null }
    )
    Surface(color = color.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Flag, null, tint = color, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
fun TaskLabelChip(name: String, hex: String?) {
    val c = parseTaskColor(hex) ?: MaterialTheme.colorScheme.outline
    Surface(color = c.copy(alpha = 0.16f), shape = MaterialTheme.shapes.small) {
        Text(name, Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One project task. Tap opens the detail sheet, the leading icon toggles completion, and a long
 * press picks the card up: while it is held, [onDragMove] reports the finger position in root
 * coordinates so the screen can highlight the status drop target, and [onDrop] fires on release.
 * TalkBack users get the same moves as custom accessibility actions.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    task: ProjectTask,
    pending: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onDragStart: () -> Unit,
    onDragMove: (Offset) -> Unit,
    onDrop: (Offset) -> Unit,
    onDragCancel: () -> Unit,
    onMoveTo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val completed = task.completedAt != null
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var delta by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val currentMove by rememberUpdatedState(onDragMove)
    val currentDrop by rememberUpdatedState(onDrop)
    val currentStart by rememberUpdatedState(onDragStart)
    val currentCancel by rememberUpdatedState(onDragCancel)
    val accent = parseTaskColor(task.color)
    val container by animateColorAsState(
        if (dragging) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = tween(Motion.DurationFast), label = "taskCardColor"
    )

    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container),
        modifier = modifier
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                translationX = delta.x; translationY = delta.y
                val s = if (dragging) 1.03f else 1f
                scaleX = s; scaleY = s
            }
            .then(if (dragging) Modifier.shadow(8.dp, MaterialTheme.shapes.large) else Modifier)
            .semantics {
                customActions = TASK_STATUSES.filter { it != task.boardStatus() }
                    .map { s -> CustomAccessibilityAction("Move to $s") { onMoveTo(s); true } }
            }
            .onGloballyPositioned { if (!dragging) origin = it.positionInRoot() }
            .pointerInput(task.id) {
                var start = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = { touch ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragging = true; delta = Offset.Zero; start = origin + touch
                        currentStart()
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        delta += amount
                        currentMove(start + delta)
                    },
                    onDragEnd = {
                        val point = start + delta
                        dragging = false; delta = Offset.Zero
                        currentDrop(point)
                    },
                    onDragCancel = { dragging = false; delta = Offset.Zero; currentCancel() }
                )
            }
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(accent ?: Color.Transparent))
            Column(Modifier.weight(1f).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggle, enabled = !pending) {
                        if (pending) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(
                            if (completed) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            if (completed) "Mark ${task.name} not done" else "Mark ${task.name} done",
                            tint = if (completed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
                        )
                    }
                    Text(
                        task.name, Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                        textDecoration = if (completed) TextDecoration.LineThrough else null,
                        maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                }
                val meta = listOfNotNull(
                    task.assignedTo,
                    task.dueAt?.takeIf { it.isNotBlank() }?.let { "Due ${fmtDate(it)}" },
                    task.ticketNumber?.let { "Ticket $it" },
                    if (task.reminderRaw() != null && !task.reminderDelivered()) "Reminder set" else null,
                    task.repeatText()
                )
                if (meta.isNotEmpty()) {
                    Text(meta.joinToString(" • "), Modifier.padding(start = 48.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val labels = task.labels.orEmpty()
                val check = task.checklistText()
                if (task.priorityText() != null || labels.isNotEmpty() || check != null) {
                    FlowRow(
                        Modifier.padding(start = 48.dp, top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TaskPriorityChip(task)
                        labels.take(4).forEach { TaskLabelChip(it.name, it.color) }
                        if (labels.size > 4) TaskLabelChip("+${labels.size - 4}", null)
                        if (check != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Checklist, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(3.dp))
                                Text(check, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Drop strip shown only while a task is held. Each chip reports its on-screen rectangle through
 * [onBounds] so [dropTargetAt] can resolve where the finger was released.
 */
@Composable
fun StatusDropBar(
    hover: String?,
    current: String,
    onBounds: (String, FloatArray) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp,
        shadowElevation = 8.dp, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text("Drop on a status", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TASK_STATUSES.forEach { s ->
                    val active = hover == s
                    val bg by animateColorAsState(
                        when {
                            active -> MaterialTheme.colorScheme.primary
                            s == current -> MaterialTheme.colorScheme.surfaceVariant
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        }, tween(Motion.DurationFast), label = "drop$s"
                    )
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium).background(bg)
                            .onGloballyPositioned { c ->
                                val p = c.positionInRoot()
                                onBounds(s, floatArrayOf(p.x, p.y, p.x + c.size.width, p.y + c.size.height))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(s, Modifier.padding(4.dp), style = MaterialTheme.typography.labelMedium,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}
