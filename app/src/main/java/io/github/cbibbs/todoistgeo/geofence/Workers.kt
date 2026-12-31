package io.github.cbibbs.todoistgeo.geofence

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.cbibbs.todoistgeo.Notifications
import io.github.cbibbs.todoistgeo.app
import io.github.cbibbs.todoistgeo.todoist.TodoistHttpException
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Fetches the arrived-at place's tasks and shows them. Runs once there is a connection. */
class ArrivalWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val place = inputData.getString(KEY_PLACE_ID)?.let(app.places::find) ?: return Result.success()

        // After a long time offline you've probably moved on, so a late list would mislead.
        val age = System.currentTimeMillis() - inputData.getLong(KEY_ARRIVED_AT, 0)
        if (age > MAX_AGE_MS) return Result.success()

        val token = app.token.load() ?: run {
            Notifications.showProblem(app, place, "Add your Todoist token in the app to see tasks here.")
            return Result.failure()
        }
        return try {
            val tasks = app.todoist.tasksWithLabel(token, place.label)
            if (tasks.isNotEmpty()) Notifications.showTasks(app, place, tasks)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val http = e as? TodoistHttpException
            when {
                http?.isAuthError == true -> {
                    Notifications.showProblem(app, place, "Todoist rejected the token. Update it in the app.")
                    Result.failure()
                }
                (http == null || http.isTemporary) && runAttemptCount < MAX_RETRIES -> Result.retry()
                else -> {
                    Notifications.showProblem(app, place, "Couldn't load your Todoist tasks.")
                    Result.failure()
                }
            }
        }
    }

    companion object {
        private const val KEY_PLACE_ID = "placeId"
        private const val KEY_ARRIVED_AT = "arrivedAt"
        private const val MAX_RETRIES = 4
        private val MAX_AGE_MS = TimeUnit.HOURS.toMillis(2)

        fun enqueue(context: Context, placeId: String) {
            val request = OneTimeWorkRequestBuilder<ArrivalWorker>()
                .setInputData(
                    workDataOf(KEY_PLACE_ID to placeId, KEY_ARRIVED_AT to System.currentTimeMillis())
                )
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("arrival-$placeId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}

/** Re-registers geofences, retrying with growing gaps while location is unavailable. */
class RestoreWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.app
        // Opening the app may already have fixed it.
        if (!app.places.needsSync) return Result.success()
        // Retrying can't fix a missing permission; the app re-registers once it's granted.
        if (!app.geofences.hasPermission()) return Result.failure()
        return try {
            app.geofences.syncAll()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<RestoreWorker>()
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("restore-geofences", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
