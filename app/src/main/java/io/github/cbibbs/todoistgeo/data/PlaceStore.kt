package io.github.cbibbs.todoistgeo.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Saves places in app-private storage. */
class PlaceStore(context: Context) {
    private val prefs = context.getSharedPreferences("places", Context.MODE_PRIVATE)
    private val _places = MutableStateFlow(
        prefs.getString(KEY_PLACES, null)?.let(::placesFromJson).orEmpty()
    )
    val places: StateFlow<List<Place>> = _places.asStateFlow()

    /** True when the geofences held by Play Services may not match the saved places. */
    var needsSync: Boolean
        get() = prefs.getBoolean(KEY_NEEDS_SYNC, true)
        set(value) = prefs.edit { putBoolean(KEY_NEEDS_SYNC, value) }

    fun find(id: String): Place? = _places.value.find { it.id == id }

    @Synchronized
    fun save(place: Place) {
        val current = _places.value
        update(
            if (current.any { it.id == place.id }) current.map { if (it.id == place.id) place else it }
            else current + place
        )
    }

    @Synchronized
    fun delete(id: String) = update(_places.value.filterNot { it.id == id })

    private fun update(places: List<Place>) {
        prefs.edit { putString(KEY_PLACES, places.toJson()) }
        _places.value = places
    }

    private companion object {
        const val KEY_PLACES = "places"
        const val KEY_NEEDS_SYNC = "needsSync"
    }
}
