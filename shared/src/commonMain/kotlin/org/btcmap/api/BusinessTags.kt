package org.btcmap.api

import io.ktor.http.HttpMethod
import org.btcmap.util.toJsonArray

/** A public, location-independent index. Older place snapshots only contain the marker icon. */
data class BusinessTags(val types: List<String>, val cuisines: List<String>)

private val typeFields = listOf(
    "osm:amenity", "osm:shop", "osm:tourism", "osm:leisure", "osm:craft", "osm:healthcare", "osm:office",
)

suspend fun Api.getBusinessTags(): Map<Long, BusinessTags> {
    val url = buildUrl("v4", "places") {
        parameters.append("fields", (typeFields + "osm:cuisine").joinToString(","))
    }
    return call(HttpMethod.Get, url, withoutAuth = true, parse = ::parseBusinessTags)
}

private fun String.tokens() = split(';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

internal fun parseBusinessTags(text: String): Map<Long, BusinessTags> = buildMap {
    for (row in text.toJsonArray()) {
        val types = buildList {
            for (field in typeFields) {
                val value = row.nonBlankStringOrNull(field) ?: continue
                for (token in value.tokens()) add(field.substringAfter(':') + "=" + token)
            }
        }
        val cuisines = row.nonBlankStringOrNull("osm:cuisine")?.tokens().orEmpty()
        if (types.isNotEmpty() || cuisines.isNotEmpty()) put(row.long("id"), BusinessTags(types, cuisines))
    }
}
