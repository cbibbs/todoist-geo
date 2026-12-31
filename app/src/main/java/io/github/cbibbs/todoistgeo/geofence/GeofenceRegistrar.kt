package io.github.cbibbs.todoistgeo.geofence

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import io.github.cbibbs.todoistgeo.data.Place
import io.github.cbibbs.todoistgeo.data.PlaceStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * Keeps Play Services' geofences in line with the saved places. Play Services does the
 * monitoring itself, mostly from cell and Wi-Fi signals, so the app runs no location updates.
 */
class GeofenceRegistrar(private val context: Context, private val store: PlaceStore) {
    private val client = LocationServices.getGeofencingClient(context)
    private val mutex = Mutex()

    // Mutable because Play Services adds the geofence event to the intent; safe because
    // the intent names our own non-exported receiver.
    private val pendingIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            context, 0, Intent(context, GeofenceReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    fun hasPermission(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            .all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** Registers one new or edited place, leaving the others' state alone. */
    suspend fun add(place: Place) = change { register(listOf(place)) }

    suspend fun remove(id: String) = change { client.removeGeofences(listOf(id)).await() }

    /** Rebuilds every geofence, e.g. after a reboot, when Play Services has dropped them. */
    suspend fun syncAll() = change {
        client.removeGeofences(pendingIntent).await()
        val places = store.places.value
        if (places.isNotEmpty()) register(places)
        store.needsSync = false
    }

    private suspend fun change(block: suspend () -> Unit) = mutex.withLock {
        try {
            block()
        } catch (e: Exception) {
            store.needsSync = true
            throw e
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun register(places: List<Place>) {
        if (!hasPermission()) throw SecurityException("Background location is not allowed yet")
        val request = GeofencingRequest.Builder()
            // Don't alert for a place you're already in when it's saved or restored.
            .setInitialTrigger(0)
            .addGeofences(places.map(::toGeofence))
            .build()
        client.addGeofences(request, pendingIntent).await()
    }

    private fun toGeofence(place: Place) = Geofence.Builder()
        .setRequestId(place.id)
        .setCircularRegion(place.latitude, place.longitude, place.radiusMeters.toFloat())
        .setExpirationDuration(Geofence.NEVER_EXPIRE)
        // DWELL rather than ENTER, so driving past doesn't count as arriving.
        .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_DWELL)
        .setLoiteringDelay(DWELL_MS)
        // Lets Play Services batch its checks, which saves battery.
        .setNotificationResponsiveness(RESPONSIVENESS_MS)
        .build()

    private companion object {
        const val DWELL_MS = 2 * 60 * 1000
        const val RESPONSIVENESS_MS = 60 * 1000
    }
}
