package io.github.cbibbs.todoistgeo.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import io.github.cbibbs.todoistgeo.app

/** Called by Play Services on arrival. Hands the network work to WorkManager. */
class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            // Usually means location was turned off, which drops all geofences.
            Log.w("GeofenceReceiver", "Geofence error ${event.errorCode}; will re-register")
            context.app.places.needsSync = true
            RestoreWorker.enqueue(context)
            return
        }
        if (event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_DWELL) return
        event.triggeringGeofences.orEmpty().forEach { ArrivalWorker.enqueue(context, it.requestId) }
    }
}

/** Geofences don't survive a reboot (or, reliably, an app update), so put them back. */
class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        context.app.places.needsSync = true
        RestoreWorker.enqueue(context)
    }
}
