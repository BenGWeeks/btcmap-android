package org.btcmap.db.table.event

import io.ktor.http.Url
import kotlin.time.Instant

/**
 * The one place an [Event] is built: the single-event API read, the delta sync
 * and the bundled snapshot all map through it.
 *
 * [updatedAt]/[deletedAt] default for the single-event path, whose payload
 * carries neither; they only matter to the sync cursor and tombstones. Dates
 * are passed already parsed: the paths parse them with different strictness and
 * validate required fields themselves.
 */
internal fun eventOf(
    id: Long,
    lat: Double,
    lon: Double,
    name: String,
    website: Url?,
    startsAt: Instant,
    endsAt: Instant?,
    type: String = DEFAULT_TYPE,
    placeOsmId: String? = null,
    description: String? = null,
    updatedAt: Instant = Instant.fromEpochSeconds(0),
    deletedAt: Instant? = null,
    submittedBy: EventAuthor? = null,
): Event = Event(
    id = id,
    lat = lat,
    lon = lon,
    name = name,
    website = website,
    startsAt = startsAt,
    endsAt = endsAt,
    type = type,
    placeOsmId = placeOsmId,
    description = description,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    submittedBy = submittedBy,
)
