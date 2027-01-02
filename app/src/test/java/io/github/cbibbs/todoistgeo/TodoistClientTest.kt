package io.github.cbibbs.todoistgeo

import io.github.cbibbs.todoistgeo.todoist.TodoistClient
import io.github.cbibbs.todoistgeo.todoist.TodoistHttpException
import io.github.cbibbs.todoistgeo.todoist.TodoistTask
import kotlinx.coroutines.runBlocking
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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

    @Test fun `no matching tasks gives an empty list`() = runBlocking {
        val client = TodoistClient { _, _ -> """{"results":[],"next_cursor":null}""" }
        assertEquals(emptyList<TodoistTask>(), client.tasksWithLabel("t", "home"))
    }

    @Test fun `missing optional task fields get defaults`() = runBlocking {
        val client = TodoistClient { _, _ -> """{"results":[{"content":"A"},{"content":"B","due":{"string":""}}]}""" }
        assertEquals(
            listOf(TodoistTask("A", 1, null), TodoistTask("B", 1, null)),
            client.tasksWithLabel("t", "home"),
        )
    }

    @Test fun `equally urgent tasks keep Todoist's order`() = runBlocking {
        val client = TodoistClient { _, _ ->
            """{"results":[{"content":"B","priority":2},{"content":"A","priority":2}],"next_cursor":null}"""
        }
        assertEquals(listOf("B", "A"), client.tasksWithLabel("t", "home").map { it.content })
    }

    @Test fun `the label is sent exactly as saved`() = runBlocking {
        lateinit var requested: String
        val client = TodoistClient { url, _ ->
            requested = url
            """{"results":[],"next_cursor":null}"""
        }
        client.tasksWithLabel("t", "Büro/Desk #1")
        assertTrue(requested, requested.contains("?label=B%C3%BCro%2FDesk+%231&"))
    }

    @Test fun `shared labels are read across pages`() = runBlocking {
        val client = TodoistClient { url, _ ->
            when {
                "/labels/shared" !in url -> """{"results":[],"next_cursor":null}"""
                "cursor=" !in url -> """{"results":["a"],"next_cursor":"2"}"""
                else -> """{"results":["b"],"next_cursor":null}"""
            }
        }
        assertEquals(listOf("a", "b"), client.labels("t"))
    }

    @Test fun `an error on a later page fails the request instead of returning part of the list`() {
        val client = TodoistClient { url, _ ->
            if ("cursor=" in url) throw TodoistHttpException(503)
            """{"results":[{"content":"A"}],"next_cursor":"2"}"""
        }
        val error = assertThrows(TodoistHttpException::class.java) {
            runBlocking { client.tasksWithLabel("t", "home") }
        }
        assertEquals(503, error.status)
    }

    @Test fun `a response that isn't JSON fails`() {
        val client = TodoistClient { _, _ -> "<html>Sign in to Wi-Fi</html>" }
        assertThrows(JSONException::class.java) { runBlocking { client.labels("t") } }
    }

    @Test fun `auth errors are not retried as temporary`() {
        listOf(401, 403).forEach {
            assertTrue(TodoistHttpException(it).isAuthError)
            assertFalse(TodoistHttpException(it).isTemporary)
        }
        assertFalse(TodoistHttpException(500).isAuthError)
        assertTrue(TodoistHttpException(500).isTemporary)
    }
}
