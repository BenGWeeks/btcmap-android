package org.btcmap.api

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.jsonObject
import org.btcmap.util.toJsonArray

data class ActivityFeedItem(
    val type: String,
    val placeId: Long,
    val placeName: String?,
    val osmUserId: Long?,
    val osmUserName: String?,
    val osmUserTip: String?,
    val image: String?,
    val date: String,
    val durationDays: Long?,
    val comment: String?,
) {
    companion object {
        const val TYPE_PLACE_ADDED = "place_added"
        const val TYPE_PLACE_UPDATED = "place_updated"
        const val TYPE_PLACE_DELETED = "place_deleted"
        const val TYPE_PLACE_COMMENTED = "place_commented"
        const val TYPE_PLACE_BOOSTED = "place_boosted"
    }
}

/** One exact change in an archived OpenStreetMap place version. */
data class AreaActivityChange(
    val type: String,
    val key: String?,
    val oldValue: String?,
    val newValue: String?,
    val description: String,
) {
    companion object {
        const val TYPE_TAG_ADDED = "tag_added"
        const val TYPE_TAG_REMOVED = "tag_removed"
        const val TYPE_TAG_CHANGED = "tag_changed"
        const val TYPE_DELETED = "deleted"
        const val TYPE_RESTORED = "restored"
        const val TYPE_MOVED = "moved"
    }
}

/** One item of an area's OpenStreetMap edit history. */
data class AreaActivityItem(
    val placeId: Long,
    val placeName: String?,
    val osmType: String,
    val osmId: Long,
    val version: Long,
    val changesetId: Long?,
    val userId: Long?,
    val osmUserId: Long?,
    val osmUserName: String?,
    val osmUrl: String,
    val summary: String,
    val changes: List<AreaActivityChange>,
    val date: String,
)

/**
 * One item of a place's merged history (`GET /v4/places/{id}/history`), which
 * combines OpenStreetMap edits, public comments and paid boosts, newest first.
 */
data class PlaceHistoryItem(
    val type: String,
    val placeId: Long,
    val placeName: String?,
    val osmType: String?,
    val osmId: Long?,
    val version: Long?,
    val changesetId: Long?,
    val userId: Long?,
    val osmUserId: Long?,
    val osmUserName: String?,
    val osmUrl: String?,
    val summary: String?,
    val changes: List<AreaActivityChange>,
    val commentId: Long?,
    val comment: String?,
    val anonymous: Boolean?,
    val durationDays: Long?,
    val date: String,
) {
    companion object {
        const val TYPE_OSM = "osm"
        const val TYPE_COMMENT = "comment"
        const val TYPE_BOOST = "boost"
    }
}

/**
 * Fetches the merged activity feed. [areaIds] accepts numeric area ids or url
 * aliases; [placeIds] are integer place ids. When both are given the endpoint
 * returns the union, deduplicated server-side.
 */
suspend fun Api.getActivity(
    areaIds: List<String>,
    placeIds: List<String> = emptyList(),
    days: Int = 7,
): List<ActivityFeedItem> {
    if (areaIds.isEmpty() && placeIds.isEmpty()) {
        return emptyList()
    }

    val url = buildUrl("v4", "activity") {
        if (areaIds.isNotEmpty()) {
            parameters.append("areas", areaIds.joinToString(","))
        }
        if (placeIds.isNotEmpty()) {
            parameters.append("places", placeIds.joinToString(","))
        }
        parameters.append("days", "$days")
    }

    return call(HttpMethod.Get, url) { it.toActivityFeedItems() }
}

/**
 * Fetches an area's OpenStreetMap edit history (`GET
 * /v4/areas/{id}/activity`). [areaId] accepts a numeric id or url alias; the
 * response is newest-first.
 */
suspend fun Api.getAreaActivity(
    areaId: String,
    days: Int = 30,
    limit: Int = 100,
): List<AreaActivityItem> {
    val url = buildUrl("v4", "areas", areaId, "activity") {
        parameters.append("days", "$days")
        parameters.append("limit", "$limit")
    }

    return call(HttpMethod.Get, url) { it.toAreaActivityItems() }
}

/**
 * Fetches a place's merged history (`GET /v4/places/{id}/history`): OSM edits,
 * public comments and paid boosts, newest first. [placeId] accepts a BTC Map
 * numeric id or an OSM id (`element_type:id`).
 */
suspend fun Api.getPlaceHistory(
    placeId: String,
    days: Int = 30,
    limit: Int = 100,
): List<PlaceHistoryItem> {
    val url = buildUrl("v4", "places", placeId, "history") {
        parameters.append("days", "$days")
        parameters.append("limit", "$limit")
    }

    return call(HttpMethod.Get, url) { it.toPlaceHistoryItems() }
}

private fun String.toActivityFeedItems(): List<ActivityFeedItem> {
    return toJsonArray().map {
        ActivityFeedItem(
            type = it.string("type"),
            placeId = it.long("place_id"),
            placeName = it.nonBlankStringOrNull("place_name"),
            osmUserId = it.longOrNull("osm_user_id"),
            osmUserName = it.nonBlankStringOrNull("osm_user_name"),
            osmUserTip = it.nonBlankStringOrNull("osm_user_tip"),
            image = it.nonBlankStringOrNull("image"),
            date = it.string("date"),
            durationDays = it.longOrNull("duration_days"),
            comment = it.nonBlankStringOrNull("comment"),
        )
    }
}

private fun String.toAreaActivityItems(): List<AreaActivityItem> {
    return toJsonArray().mapNotNull { element ->
        val item = element.jsonObject
        // The area history endpoint returns the merged OSM/comment/boost
        // feed. The area activity card lists OpenStreetMap edits only, so skip
        // the other kinds instead of failing to parse the whole response.
        val type = item.nonBlankStringOrNull("type")
        if (type != null && type != "osm") return@mapNotNull null
        AreaActivityItem(
            placeId = item.long("place_id"),
            placeName = item.nonBlankStringOrNull("place_name"),
            osmType = item.string("osm_type"),
            osmId = item.long("osm_id"),
            version = item.long("version"),
            changesetId = item.longOrNull("changeset_id"),
            userId = item.longOrNull("user_id"),
            osmUserId = item.longOrNull("osm_user_id"),
            osmUserName = item.nonBlankStringOrNull("osm_user_name"),
            osmUrl = item.string("osm_url"),
            summary = item.string("summary"),
            changes = item.toActivityChanges(),
            date = item.string("date"),
        )
    }
}

private fun String.toPlaceHistoryItems(): List<PlaceHistoryItem> {
    return toJsonArray().map { element ->
        val item = element.jsonObject
        PlaceHistoryItem(
            type = item.string("type"),
            placeId = item.long("place_id"),
            placeName = item.nonBlankStringOrNull("place_name"),
            osmType = item.nonBlankStringOrNull("osm_type"),
            osmId = item.longOrNull("osm_id"),
            version = item.longOrNull("version"),
            changesetId = item.longOrNull("changeset_id"),
            userId = item.longOrNull("user_id"),
            osmUserId = item.longOrNull("osm_user_id"),
            osmUserName = item.nonBlankStringOrNull("osm_user_name"),
            osmUrl = item.nonBlankStringOrNull("osm_url"),
            summary = item.nonBlankStringOrNull("summary"),
            changes = item.toActivityChanges(),
            commentId = item.longOrNull("comment_id"),
            comment = item.nonBlankStringOrNull("comment"),
            anonymous = item.booleanOrNull("anonymous"),
            durationDays = item.longOrNull("duration_days"),
            date = item.string("date"),
        )
    }
}

private fun kotlinx.serialization.json.JsonObject.toActivityChanges(): List<AreaActivityChange> =
    arrayOrNull("changes")
        ?.map { changeElement ->
            val change = changeElement.jsonObject
            AreaActivityChange(
                type = change.string("type"),
                key = change.nonBlankStringOrNull("key"),
                oldValue = change.stringOrNull("old_value"),
                newValue = change.stringOrNull("new_value"),
                description = change.string("description"),
            )
        }
        .orEmpty()
