package io.github.cbibbs.todoistgeo

import io.github.cbibbs.todoistgeo.todoist.TodoistClient
import io.github.cbibbs.todoistgeo.todoist.TodoistHttpException
import io.github.cbibbs.todoistgeo.todoist.TodoistTask
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoistClientTest {
    @Test fun `tasks are read across pages and sorted by urgency`() = runBlocking {
        val urls = mutableListOf<String>()
        val client = TodoistClient { url, token ->
            assertEquals("test-token", token)
            urls += url
            if ("cursor=" !in url) {
                """{"results":[{"content":"Low","priority":1,"due":null}],"next_cursor":"p/2"}"""
            } else {
                """{"results":[{"content":"Urgent","priority":4,"due":{"string":"every day"}}],"next_cursor":null}"""
            }
        }
        assertEquals(
            listOf(TodoistTask("Urgent", 4, "every day"), TodoistTask("Low", 1, null)),
            client.tasksWithLabel("test-token", "garden & co"),
        )
        assertEquals(2, urls.size)
        assertTrue(urls[0].contains("/tasks?label=garden+%26+co&limit=200"))
        assertTrue(urls[1].endsWith("&cursor=p%2F2"))
    }

    @Test fun `labels combine personal and shared without duplicates`() = runBlocking {
        val client = TodoistClient { url, _ ->
            if ("/labels/shared" in url) """{"results":["home","Errands"],"next_cursor":null}"""
            else """{"results":[{"name":"work"},{"name":"home"}],"next_cursor":null}"""
        }
        assertEquals(listOf("Errands", "home", "work"), client.labels("t"))
    }

    @Test fun `http errors are classified`() {
        assertTrue(TodoistHttpException(401).isAuthError)
        assertTrue(TodoistHttpException(429).isTemporary)
        assertTrue(TodoistHttpException(503).isTemporary)
        assertFalse(TodoistHttpException(400).isTemporary)
    }
}
