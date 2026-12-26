package com.foleyit.itflow.ui.screens.projects

import com.foleyit.itflow.data.api.ProjectTask

/** The four statuses RivetIT's task API accepts, in board order. */
val TASK_STATUSES = listOf("To Do", "In Progress", "Blocked", "Done")

/** Maps whatever the server sent (null, odd casing, a completed task with no status) onto a board column. */
fun ProjectTask.boardStatus(): String {
    val match = TASK_STATUSES.firstOrNull { it.equals(status?.trim(), ignoreCase = true) }
    return match ?: if (completedAt != null) "Done" else "To Do"
}

/** Top-level tasks only: subtasks (parent_id set) are shown inside their parent's detail sheet. */
fun List<ProjectTask>.topLevel(): List<ProjectTask> = filter { it.parentId == null }

fun List<ProjectTask>.groupedByStatus(): Map<String, List<ProjectTask>> =
    topLevel().groupBy { it.boardStatus() }

/** 0 none, 1 low, 2 medium, 3 high, 4 urgent. Anything else (older server: null) reads as none. */
fun ProjectTask.priorityLevel(): Int = (priority ?: 0).coerceIn(0, 4)

fun ProjectTask.priorityText(): String? = when (priorityLevel()) {
    1 -> "Low"; 2 -> "Medium"; 3 -> "High"; 4 -> "Urgent"; else -> null
}

fun ProjectTask.checklistText(): String? {
    val total = checklist?.total ?: 0
    return if (total > 0) "${checklist?.done ?: 0}/$total" else null
}

/** "Every 2 weeks" / "Every day"; null when the task does not repeat or the rule is unusable. */
fun ProjectTask.repeatText(): String? {
    val n = repeat?.interval ?: return null
    val unit = repeat.unit?.trim()?.lowercase()?.takeIf { it in setOf("day", "week", "month", "year") } ?: return null
    return if (n <= 1) "Every $unit" else "Every $n ${unit}s"
}

/** The reminder time as the server sent it, or null when none is set. */
fun ProjectTask.reminderRaw(): String? = reminderAt?.trim()?.takeIf { it.isNotEmpty() }

/** True once the server has delivered the reminder (it is then shown as "sent"). */
fun ProjectTask.reminderDelivered(): Boolean = reminderRaw() != null && !reminderSentAt.isNullOrBlank()

/**
 * Drag-and-drop target resolution: given the drop point and the measured left/top/right/bottom of
 * each status chip, return the status under the point, or null when released over nothing.
 */
fun dropTargetAt(x: Float, y: Float, bounds: Map<String, FloatArray>): String? =
    bounds.entries.firstOrNull { (_, b) -> x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3] }?.key
