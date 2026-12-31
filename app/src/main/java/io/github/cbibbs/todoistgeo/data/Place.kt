package io.github.cbibbs.todoistgeo.data

import org.json.JSONArray
import org.json.JSONObject

data class Place(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val label: String,
) {
    companion object {
        const val DEFAULT_RADIUS = 150
        /** Below about 100 m, normal location error makes geofences unreliable. */
        val RADIUS_RANGE = 100..1000
        /** Play Services allows 100 geofences per app. */
        const val MAX_PLACES = 100
    }
}

/** Accepts "42.1, -83.2" and returns null unless it is a real coordinate pair. */
fun parseCoordinates(text: String): Pair<Double, Double>? {
    val parts = text.split(",").map { it.trim().toDoubleOrNull() }
    if (parts.size != 2) return null
    val lat = parts[0] ?: return null
    val lng = parts[1] ?: return null
    return if (lat in -90.0..90.0 && lng in -180.0..180.0) lat to lng else null
}

fun List<Place>.toJson(): String = JSONArray(map {
    JSONObject()
        .put("id", it.id)
        .put("name", it.name)
        .put("latitude", it.latitude)
        .put("longitude", it.longitude)
        .put("radiusMeters", it.radiusMeters)
        .put("label", it.label)
}).toString()

fun placesFromJson(json: String): List<Place> {
    val array = JSONArray(json)
    return List(array.length()) { i ->
        val o = array.getJSONObject(i)
        Place(
            id = o.getString("id"),
            name = o.getString("name"),
            latitude = o.getDouble("latitude"),
            longitude = o.getDouble("longitude"),
            radiusMeters = o.getInt("radiusMeters"),
            label = o.getString("label"),
        )
    }
}
