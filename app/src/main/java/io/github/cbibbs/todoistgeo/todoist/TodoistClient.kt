package io.github.cbibbs.todoistgeo.todoist

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TodoistTask(val content: String, val priority: Int, val due: String?)

class TodoistHttpException(val status: Int) : IOException("Todoist returned HTTP $status") {
    val isAuthError get() = status == 401 || status == 403
    val isTemporary get() = status == 429 || status >= 500
}

/** Minimal read-only client for the Todoist API v1. */
class TodoistClient(
    private val get: (url: String, token: String) -> String = ::httpGet,
) {
    /** Active tasks with [label], most urgent first (Todoist's API uses 4 for urgent). */
    suspend fun tasksWithLabel(token: String, label: String): List<TodoistTask> =
        fetchAll(token, "tasks", "label" to label) { page, i ->
            val task = page.getJSONObject(i)
            TodoistTask(
                content = task.getString("content"),
                priority = task.optInt("priority", 1),
                due = task.optJSONObject("due")?.optString("string")?.ifBlank { null },
            )
        }.sortedByDescending { it.priority }

    /** Names of the user's own labels plus shared labels in use. */
    suspend fun labels(token: String): List<String> {
        val personal = fetchAll(token, "labels") { page, i -> page.getJSONObject(i).getString("name") }
        val shared = fetchAll(token, "labels/shared") { page, i -> page.getString(i) }
        return (personal + shared).distinct().sortedBy { it.lowercase() }
    }

    private suspend fun <T> fetchAll(
        token: String,
        path: String,
        vararg params: Pair<String, String>,
        parse: (JSONArray, Int) -> T,
    ): List<T> = withContext(Dispatchers.IO) {
        val items = mutableListOf<T>()
        var cursor: String? = null
        do {
            val query = (params.toList() + ("limit" to "200") + listOfNotNull(cursor?.let { "cursor" to it }))
                .joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
            val response = JSONObject(get("$BASE_URL/$path?$query", token))
            val page = response.getJSONArray("results")
            for (i in 0 until page.length()) items += parse(page, i)
            cursor = if (response.isNull("next_cursor")) null else response.getString("next_cursor")
        } while (cursor != null)
        items
    }

    private companion object {
        const val BASE_URL = "https://api.todoist.com/api/v1"
    }
}

private fun httpGet(url: String, token: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Authorization", "Bearer $token")
        val status = connection.responseCode
        if (status != 200) throw TodoistHttpException(status)
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
