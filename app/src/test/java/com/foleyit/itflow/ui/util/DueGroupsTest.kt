package com.foleyit.itflow.ui.util

import com.foleyit.itflow.data.api.TicketSummary
import com.foleyit.itflow.data.repo.countByDepartment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DueGroupsTest {
    private val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse("2026-12-27 12:00:00")!!.time

    private fun ticket(id: Int, due: String?, client: String? = "Finance") =
        TicketSummary(id, id, "t$id", "Medium", "Open", null, client, null, null, due, null)

    @Test fun lateThenTodayThenLaterAndEmptyGroupsAreLeftOut() {
        val grouped = groupByDue(
            listOf(ticket(1, null), ticket(2, "2026-12-20 09:00:00"), ticket(3, "2026-12-30 09:00:00")), now)
        assertEquals(listOf(DueGroup.LATE, DueGroup.LATER), grouped.map { it.first })
        assertEquals(listOf(1, 3), grouped[1].second.map { it.id })
    }

    @Test fun dueLaterTodayHasItsOwnGroup() {
        assertEquals(DueGroup.TODAY, groupByDue(listOf(ticket(1, "2026-12-27 17:00:00")), now).single().first)
    }

    @Test fun departmentCountsSkipTicketsWithoutADepartment() {
        val counts = countByDepartment(listOf(ticket(1, null), ticket(2, null), ticket(3, null, ""), ticket(4, null, null)))
        assertEquals(mapOf("Finance" to 2), counts)
    }
}
