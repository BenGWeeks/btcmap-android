package org.btcmap.ui.map

import org.btcmap.search.NominatimPlace

/**
 * The glyph an OpenStreetMap search result is shown with, from what Nominatim
 * says the feature is.
 *
 * Its `type` is the specific one — `city`, `lake`, `volcano` — and its `category`
 * the family that type belongs to: `boundary`, `natural`, `amenity`, `highway`.
 * The specific one is used where it is one we know and the family is the
 * fallback, so the row says what kind of place it is without putting the
 * service's own English vocabulary into a localized list.
 */
internal fun nominatimIcon(place: NominatimPlace): String {
    // Either name can be the telling one: OpenStreetMap's `type` is specific
    // (`tower`, `volcano`) where Nominatim's `addresstype` is what says a city is
    // a city rather than the bare `administrative` OSM files it under. So both
    // are tried, then the family the feature belongs to.
    place.type?.let { kind -> glyphFor(kind)?.let { return it } }
    place.addressType?.let { kind -> glyphFor(kind)?.let { return it } }
    return when (place.category) {
        "boundary" -> "map"
        "natural" -> "landscape"
        "waterway" -> "water"
        "highway" -> "location_city"
        "railway" -> "train"
        "aeroway" -> "flight"
        "tourism" -> "attractions"
        "historic" -> "castle"
        "amenity", "shop", "leisure", "office" -> "storefront"
        else -> "place"
    }
}

/** The glyph for one of Nominatim's own kind names, or null for one we do not know. */
private fun glyphFor(kind: String): String? = when {
    kind in CITY -> "location_city"
    kind in VILLAGE -> "holiday_village"
    kind in BOUNDARY -> "map"
    kind in WATER -> "water"
    kind in MOUNTAIN -> "landscape"
    kind in WOOD -> "forest"
    kind in GREEN -> "park"
    kind in AVIATION -> "flight"
    kind in RAIL -> "train"
    kind in SIGHT -> "attractions"
    kind in CULTURE -> "museum"
    kind in SHORE -> "beach_access"
    kind in OLD_STONES -> "castle"
    kind in LODGING -> "hotel"
    kind in EATING -> "restaurant"
    kind in SHOP -> "storefront"
    else -> null
}

/** A settlement, big enough to be on a map in its own right. */
private val CITY = setOf("city", "town", "municipality", "borough")

/** A place inside one, or too small to be one. */
private val VILLAGE =
    setOf("village", "hamlet", "suburb", "neighbourhood", "quarter", "farm", "isolated_dwelling")

/**
 * An administrative area rather than a settlement: a country, state or district.
 * `administrative` is deliberately not here — it is what OpenStreetMap calls every
 * one of them, so it says nothing and would swallow the telling `addresstype`.
 */
private val BOUNDARY =
    setOf("country", "state", "province", "region", "county", "district", "municipality")

private val WATER =
    setOf("lake", "reservoir", "river", "stream", "canal", "bay", "strait", "sea", "ocean", "water", "spring")

private val MOUNTAIN = setOf("peak", "volcano", "mountain_range", "hill", "ridge", "cliff", "cape")
private val WOOD = setOf("forest", "wood", "scrub", "heath")
private val GREEN =
    setOf("park", "garden", "nature_reserve", "recreation_ground", "pitch", "golf_course", "stadium")
private val AVIATION = setOf("aerodrome", "airport", "terminal", "helipad")
private val RAIL = setOf("station", "halt", "tram_stop", "subway_entrance", "platform")
private val SIGHT = setOf("attraction", "viewpoint", "monument", "memorial", "artwork", "theme_park", "zoo")
private val CULTURE =
    setOf("museum", "gallery", "arts_centre", "theatre", "cinema", "library", "place_of_worship")
private val SHORE = setOf("beach", "shoal", "reef")
private val OLD_STONES =
    setOf("castle", "fort", "ruins", "archaeological_site", "city_gate", "manor")
private val LODGING =
    setOf("hotel", "hostel", "guest_house", "motel", "chalet", "camp_site", "caravan_site")
private val EATING =
    setOf("restaurant", "fast_food", "cafe", "bar", "pub", "biergarten", "food_court", "ice_cream")
private val SHOP =
    setOf("supermarket", "convenience", "mall", "department_store", "marketplace", "bakery", "clothes")
