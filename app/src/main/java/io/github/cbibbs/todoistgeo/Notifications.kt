package io.github.cbibbs.todoistgeo

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.cbibbs.todoistgeo.data.Place
import io.github.cbibbs.todoistgeo.todoist.TodoistTask

object Notifications {
    private const val CHANNEL_ID = "arrivals"

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Arrival reminders", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun showTasks(context: Context, place: Place, tasks: List<TodoistTask>) {
        val count = if (tasks.size == 1) "1 task" else "${tasks.size} tasks"
        val openTodoist = context.packageManager.getLaunchIntentForPackage("com.todoist")
        show(context, place, "${place.name}: $count", taskListText(tasks), openTodoist ?: openApp(context))
    }

    fun showProblem(context: Context, place: Place, message: String) =
        show(context, place, "Arrived at ${place.name}", message, openApp(context))

    private fun openApp(context: Context) = Intent(context, MainActivity::class.java)

    private fun show(context: Context, place: Place, title: String, text: String, onTap: Intent) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_place)
            .setContentTitle(title)
            .setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, place.id.hashCode(), onTap,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            )
            .setAutoCancel(true)
            .build()
        // Tagged by place, so arriving again replaces that place's old list.
        NotificationManagerCompat.from(context).notify(place.id, 1, notification)
    }
}

internal const val MAX_LINES = 8

/** One line per task, leaving room for a count when the list is long. */
internal fun taskListText(tasks: List<TodoistTask>): String {
    val shown = if (tasks.size > MAX_LINES) tasks.take(MAX_LINES - 1) else tasks
    val lines = shown.map { "• ${it.content}" + it.due?.let { due -> " ($due)" }.orEmpty() }
    val hidden = tasks.size - shown.size
    return (lines + listOfNotNull("…and $hidden more".takeIf { hidden > 0 })).joinToString("\n")
}
