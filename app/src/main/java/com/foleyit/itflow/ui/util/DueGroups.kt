package com.foleyit.itflow.ui.util

import com.foleyit.itflow.data.api.TicketSummary

enum class DueGroup(val label: String) { LATE("Late"), TODAY("Today"), LATER("Later") }

/** Open tickets as the list shows them: what is late first, then due today, then everything else. Order inside a group is kept. */
fun groupByDue(tickets: List<TicketSummary>, nowMs: Long): List<Pair<DueGroup, List<TicketSummary>>> {
    val groups = tickets.groupBy {
        when (dueState(it.dueAt, nowMs)) {
            is DueState.Late -> DueGroup.LATE
            is DueState.Today -> DueGroup.TODAY
            else -> DueGroup.LATER
        }
    }
    return DueGroup.entries.mapNotNull { g -> groups[g]?.let { g to it } }
}
