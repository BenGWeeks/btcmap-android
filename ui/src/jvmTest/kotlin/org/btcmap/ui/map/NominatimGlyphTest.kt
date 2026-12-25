package org.btcmap.ui.map

import kotlin.test.Test
import kotlin.test.assertEquals
import org.btcmap.search.NominatimPlace

/** The glyph an OpenStreetMap search result is shown with. */
class NominatimGlyphTest {

    private fun place(
        type: String? = null,
        addressType: String? = null,
        category: String? = null,
    ) = NominatimPlace(
        lat = 0.0,
        lon = 0.0,
        name = "Somewhere",
        type = type,
        addressType = addressType,
        category = category,
    )

    @Test
    fun glyphSaysWhatKindOfPlaceItIs() {
        // A city is `administrative` to OSM, so it is the addresstype that says so.
        assertEquals(
            "location_city",
            nominatimIcon(place(type = "administrative", addressType = "city", category = "boundary")),
        )
        assertEquals(
            "map",
            nominatimIcon(place(type = "administrative", addressType = "country")),
        )
        assertEquals("holiday_village", nominatimIcon(place(type = "hamlet")))
        assertEquals("water", nominatimIcon(place(type = "lake", category = "natural")))
        assertEquals("landscape", nominatimIcon(place(type = "volcano", category = "natural")))
        assertEquals("flight", nominatimIcon(place(type = "aerodrome", category = "aeroway")))
    }

    @Test
    fun unknownKindFallsBackToFamilyThenPlainPin() {
        // `type` is one we do not know, but the family it belongs to is.
        assertEquals("map", nominatimIcon(place(type = "wibble", category = "boundary")))
        assertEquals("storefront", nominatimIcon(place(type = "wibble", category = "amenity")))
        // Nothing to go on at all.
        assertEquals("place", nominatimIcon(place()))
        assertEquals("place", nominatimIcon(place(type = "wibble", category = "wobble")))
    }
}
