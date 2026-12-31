package io.github.cbibbs.todoistgeo

import io.github.cbibbs.todoistgeo.data.Place
import io.github.cbibbs.todoistgeo.data.parseCoordinates
import io.github.cbibbs.todoistgeo.data.placesFromJson
import io.github.cbibbs.todoistgeo.data.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceTest {
    @Test fun `places survive a save and load`() {
        val places = listOf(
            Place("a", "Home \"base\"", 10.5, -20.25, 150, "home"),
            Place("b", "Büro", -1.0, 2.0, 300, "work stuff"),
        )
        assertEquals(places, placesFromJson(places.toJson()))
    }

    @Test fun `valid coordinates parse`() {
        assertEquals(10.5 to -20.25, parseCoordinates(" 10.5, -20.25 "))
    }

    @Test fun `bad coordinates are rejected`() {
        listOf("", "10.5", "a, b", "91, 0", "0, 181", "1, 2, 3", "NaN, 0").forEach {
            assertNull(it, parseCoordinates(it))
        }
    }

    @Test fun `an empty list survives a save and load`() {
        assertEquals(emptyList<Place>(), placesFromJson(emptyList<Place>().toJson()))
    }

    @Test fun `coordinates at the limits parse`() {
        assertEquals(90.0 to 180.0, parseCoordinates("90,180"))
        assertEquals(-90.0 to -180.0, parseCoordinates("-90,-180"))
    }
}
