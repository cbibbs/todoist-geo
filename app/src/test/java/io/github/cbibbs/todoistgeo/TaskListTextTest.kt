package io.github.cbibbs.todoistgeo

import io.github.cbibbs.todoistgeo.todoist.TodoistTask
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskListTextTest {
    private fun tasks(n: Int) = List(n) { TodoistTask("Task $it", 1, null) }

    @Test fun `due dates are shown when present`() {
        assertEquals("• Water plants (today)", taskListText(listOf(TodoistTask("Water plants", 1, "today"))))
    }

    @Test fun `a list that fits is shown whole`() {
        assertEquals(MAX_LINES, taskListText(tasks(MAX_LINES)).lines().size)
    }

    @Test fun `a long list ends with a count`() {
        val lines = taskListText(tasks(20)).lines()
        assertEquals(MAX_LINES, lines.size)
        assertEquals("…and 13 more", lines.last())
    }

    @Test fun `the first line is a whole task, for the collapsed notification`() {
        val text = taskListText(listOf(TodoistTask("Buy milk", 4, null), TodoistTask("Buy eggs", 1, "today")))
        assertEquals("• Buy milk\n• Buy eggs (today)", text)
    }

    @Test fun `one task too many hides two, since the count needs a line`() {
        val lines = taskListText(tasks(MAX_LINES + 1)).lines()
        assertEquals(MAX_LINES, lines.size)
        assertEquals("…and 2 more", lines.last())
    }
}
