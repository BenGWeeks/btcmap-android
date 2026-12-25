package org.btcmap.api

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.btcmap.util.toJsonArray
import org.btcmap.util.toJsonObject

data class SubmitPlaceResponse(
    val id: Long,
)

/**
 * A place submitted for review. Unlike a synced place it carries no OSM id:
 * reviewers merge it later, so its state is read from [revoked], [closedAt]
 * and [deletedAt]. [ticketUrl] links to the review issue when one exists.
 */
data class PlaceSubmission(
    val id: Long,
    val origin: String,
    val externalId: String,
    val lat: Double,
    val lon: Double,
    val category: String,
    val name: String,
    val extraFields: JsonObject,
    val ticketUrl: String?,
    val revoked: Boolean,
    val submittedBy: Long?,
    val createdAt: String,
    val updatedAt: String,
    val closedAt: String?,
    val deletedAt: String?,
)

/**
 * Lists every open, non-revoked place submission, newest updated first, across
 * all origins. The moderation screen reads this public endpoint; [source]
 * optionally narrows it to one origin such as `user`.
 */
suspend fun Api.getOpenPlaceSubmissions(source: String? = null): List<PlaceSubmission> {
    val url = buildUrl("v4", "place-submissions") {
        source?.takeIf { it.isNotBlank() }?.let { parameters.append("source", it) }
    }

    return call(HttpMethod.Get, url) { body ->
        body.toJsonArray().map { it.toPlaceSubmission() }
    }
}

/**
 * Lists every non-deleted place submission created by the authenticated user,
 * newest first, across all review states. Requires the stored session token.
 */
suspend fun Api.getMyPlaceSubmissions(): List<PlaceSubmission> {
    val url = buildUrl("v4", "users", "me", "place-submissions")

    return call(HttpMethod.Get, url) { body ->
        body.toJsonArray().map { it.toPlaceSubmission() }
    }
}

private fun JsonObject.toPlaceSubmission(): PlaceSubmission = PlaceSubmission(
    id = long("id"),
    origin = string("origin"),
    externalId = string("external_id"),
    lat = double("lat"),
    lon = double("lon"),
    category = string("category"),
    name = string("name"),
    extraFields = objectOrNull("extra_fields") ?: JsonObject(emptyMap()),
    ticketUrl = nonBlankStringOrNull("ticket_url"),
    revoked = boolean("revoked"),
    submittedBy = longOrNull("submitted_by"),
    createdAt = string("created_at"),
    updatedAt = string("updated_at"),
    closedAt = nonBlankStringOrNull("closed_at"),
    deletedAt = nonBlankStringOrNull("deleted_at"),
)

suspend fun Api.submitPlace(
    lat: Double,
    lon: Double,
    category: String,
    name: String,
    address: String?,
    website: String?,
    description: String?,
): SubmitPlaceResponse {
    val url = buildUrl("v4", "place-submissions")

    val req = buildJsonObject {
        put("lat", lat)
        put("lon", lon)
        put("category", category)
        put("name", name)
        val extra = buildJsonObject {
            put("origin", userAgent)
            address?.takeIf { it.isNotBlank() }?.let { put("address", it) }
            website?.takeIf { it.isNotBlank() }?.let { put("website", it) }
            description?.takeIf { it.isNotBlank() }?.let { put("description", it) }
        }
        put("extra_fields", extra)
    }

    return call(HttpMethod.Post, url, body = req) { body ->
        SubmitPlaceResponse(id = body.toJsonObject().long("id"))
    }
}
