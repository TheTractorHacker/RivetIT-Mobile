package com.foleyit.itflow.ui.util

import com.foleyit.itflow.ui.screens.dashboard.parseDueMillis
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What a due date means right now; null when there is nothing urgent to say. */
sealed interface DueState {
    val label: String

    data class Late(override val label: String) : DueState
    data class Today(override val label: String) : DueState
}

fun dueState(raw: String?, nowMs: Long): DueState? {
    val due = parseDueMillis(raw) ?: return null
    if (due < nowMs) {
        val minutes = (nowMs - due) / 60_000
        return DueState.Late(
            when {
                minutes < 60 -> "${minutes.coerceAtLeast(1)} min late"
                minutes < 24 * 60 -> "${minutes / 60} h late"
                minutes < 48 * 60 -> "1 day late"
                else -> "${minutes / (24 * 60)} days late"
            }
        )
    }
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    if (day.format(Date(due)) != day.format(Date(nowMs))) return null
    return DueState.Today("Due " + SimpleDateFormat("h:mm a", Locale.US).format(Date(due)))
}
