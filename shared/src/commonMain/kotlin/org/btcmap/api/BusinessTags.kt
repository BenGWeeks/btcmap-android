package org.btcmap.api

import io.ktor.http.HttpMethod
import kotlinx.coroutines.yield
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
    val rows = call(HttpMethod.Get, url, withoutAuth = true, parse = String::toJsonArray)
    return parseBusinessTags(rows)
}

private fun String.tokens() = split(';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

private suspend fun parseBusinessTags(rows: List<kotlinx.serialization.json.JsonObject>): Map<Long, BusinessTags> = buildMap {
    for ((index, row) in rows.withIndex()) {
        // Wasm shares the browser thread. Let it process input between batches.
        if (index % 256 == 0) yield()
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
