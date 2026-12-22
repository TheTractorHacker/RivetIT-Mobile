package com.foleyit.itflow.ui.screens.projects

import com.foleyit.itflow.data.api.ProjectTask
import com.foleyit.itflow.data.api.TaskChecklistProgress
import com.foleyit.itflow.data.api.TaskRepeat
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskModelTest {
    private fun task(
        id: Int = 1, status: String? = "To Do", done: String? = null, priority: Int? = null,
        parent: Int? = null, checklist: TaskChecklistProgress? = null
    ) = ProjectTask(
        id, "T$id", status, 0, null, null, null, done, null, null,
        priority = priority, parentId = parent, checklist = checklist
    )

    @Test fun statusIsMatchedCaseInsensitively() = assertEquals("In Progress", task(status = " in progress ").boardStatus())

    @Test fun unknownStatusFallsBackOnCompletion() {
        assertEquals("To Do", task(status = null).boardStatus())
        assertEquals("Done", task(status = "weird", done = "2026-10-01").boardStatus())
    }

    @Test fun subtasksAreNotBoardCards() {
        val g = listOf(task(1), task(2, parent = 1), task(3, status = "Blocked")).groupedByStatus()
        assertEquals(listOf(1), g["To Do"]!!.map { it.id })
        assertEquals(listOf(3), g["Blocked"]!!.map { it.id })
    }

    @Test fun priorityDefaultsSafelyForOlderServers() {
        assertNull(task(priority = null).priorityText())
        assertNull(task(priority = 0).priorityText())
        assertEquals("Urgent", task(priority = 4).priorityText())
        assertEquals("Urgent", task(priority = 99).priorityText())
        assertNull(task(priority = -3).priorityText())
    }

    @Test fun checklistTextHidesEmptyLists() {
        assertNull(task().checklistText())
        assertNull(task(checklist = TaskChecklistProgress(0, 0)).checklistText())
        assertEquals("2/5", task(checklist = TaskChecklistProgress(2, 5)).checklistText())
        assertEquals("0/3", task(checklist = TaskChecklistProgress(null, 3)).checklistText())
    }

    @Test fun dropTargetHitTest() {
        val b = mapOf("To Do" to floatArrayOf(0f, 100f, 50f, 140f), "Done" to floatArrayOf(60f, 100f, 110f, 140f))
        assertEquals("Done", dropTargetAt(80f, 120f, b))
        assertEquals("To Do", dropTargetAt(0f, 100f, b))
        assertNull(dropTargetAt(55f, 120f, b))
        assertNull(dropTargetAt(10f, 50f, b))
    }

    @Test fun repeatAndReminderTextHandleOlderServers() {
        val base = task()
        assertNull(base.repeatText())
        assertNull(base.reminderRaw())
        assertEquals("Every day", base.copy(repeat = TaskRepeat(1, "day")).repeatText())
        assertEquals("Every 2 weeks", base.copy(repeat = TaskRepeat(2, "WEEK")).repeatText())
        assertNull(base.copy(repeat = TaskRepeat(2, "fortnight")).repeatText())
        assertNull(base.copy(repeat = TaskRepeat(null, "day")).repeatText())
        assertNull(base.copy(reminderAt = "  ").reminderRaw())
        assertEquals(false, base.copy(reminderAt = "2026-11-02 09:00:00").reminderDelivered())
        assertEquals(true, base.copy(reminderAt = "2026-11-02 09:00:00", reminderSentAt = "2026-11-02 09:00:05").reminderDelivered())
    }

    @Test fun olderServerPayloadHasNoReminderOrRepeat() {
        // A server before RivetIT 26.10.80 omits these fields altogether.
        val old = Gson().fromJson("""{"id":7,"name":"Old","status":"To Do","progress":0}""", ProjectTask::class.java)
        assertNull(old.reminderRaw())
        assertNull(old.repeatText())
        assertEquals(false, old.reminderDelivered())
        assertEquals("To Do", old.boardStatus())
    }
}
