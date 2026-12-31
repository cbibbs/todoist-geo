package io.github.cbibbs.todoistgeo.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cbibbs.todoistgeo.SetupStep

private class StepText(val title: String, val body: String, val button: String)

private fun textFor(step: SetupStep) = when (step) {
    SetupStep.NOTIFICATIONS -> StepText(
        "Allow notifications", "Your task list appears as a notification when you arrive.", "Continue",
    )
    SetupStep.PRECISE_LOCATION -> StepText(
        "Allow precise location",
        "Choose \"Precise\" and \"While using the app\". Approximate location can be off by " +
            "a mile or more, too far to tell when you've arrived.",
        "Continue",
    )
    SetupStep.BACKGROUND_LOCATION -> StepText(
        "Allow location all the time",
        "Todoist Geo collects location data to enable arrival reminders even when the app is " +
            "closed or not in use. Your places stay on this phone. On the next screen, choose " +
            "\"Allow all the time\".",
        "Continue",
    )
    SetupStep.LOCATION_SERVICES -> StepText(
        "Turn on location", "Location is off for the whole phone, so arrivals can't be detected.",
        "Open location settings",
    )
}

/** Asks for one thing at a time. Android rejects a combined foreground + background request. */
@SuppressLint("InlinedApi")
@Composable
fun SetupCard(step: SetupStep, onChanged: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val denied = results.filterValues { !it }.keys
        // Once Android stops showing its prompt, Settings is the only way left to allow it.
        if (denied.isNotEmpty() && denied.none(activity::shouldShowRequestPermissionRationale)) {
            activity.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", activity.packageName, null),
                )
            )
        }
        onChanged()
    }
    val text = textFor(step)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text.title, style = MaterialTheme.typography.titleMedium)
            Text(text.body)
            Button(onClick = {
                when (step) {
                    SetupStep.NOTIFICATIONS -> launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    SetupStep.PRECISE_LOCATION -> launcher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                    )
                    SetupStep.BACKGROUND_LOCATION ->
                        launcher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                    SetupStep.LOCATION_SERVICES ->
                        activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
            }) { Text(text.button) }
        }
    }
}
