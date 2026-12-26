package com.foleyit.itflow.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class DueStateTest {
    private fun at(s: String) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(s)!!.time
    private val now = at("2026-03-10 12:00:00")

    @Test fun lateInMinutesHoursAndDays() {
        assertEquals("20 min late", (dueState("2026-03-10 11:40:00", now) as DueState.Late).label)
        assertEquals("6 h late", (dueState("2026-03-10 06:00:00", now) as DueState.Late).label)
        assertEquals("1 day late", (dueState("2026-03-09 11:00:00", now) as DueState.Late).label)
        assertEquals("3 days late", (dueState("2026-03-07 11:00:00", now) as DueState.Late).label)
    }

    @Test fun laterTodayNamesTheTime() {
        assertEquals("Due 3:00 PM", (dueState("2026-03-10 15:00:00", now) as DueState.Today).label)
    }

    @Test fun laterDaysAndMissingDatesSayNothing() {
        assertNull(dueState("2026-03-11 09:00:00", now))
        assertNull(dueState(null, now))
        assertNull(dueState("", now))
        assertNull(dueState("not a date", now))
    }
}
