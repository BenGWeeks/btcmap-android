package org.btcmap.db.table.event

import androidx.sqlite.SQLiteStatement
import io.ktor.http.Url
import kotlin.time.Instant
import org.btcmap.db.getHttpUrlOrNull
import org.btcmap.db.getInstant
import org.btcmap.db.getInstantOrNull
import org.btcmap.db.getLongOrNull
import org.btcmap.db.getTextOrNull

typealias Event = FullProjection

/** The user an event is attributed to, as the API nests it under `submitted_by`. */
data class EventAuthor(
    val id: Long,
    val name: String,
)

data class FullProjection(
    val id: Long,
    val lat: Double,
    val lon: Double,
    val name: String,
    val website: Url?,
    val startsAt: Instant,
    val endsAt: Instant?,
    // The API's free-form event category, defaulting to `other`.
    val type: String = DEFAULT_TYPE,
    // The optional OpenStreetMap place link, in `<type>/<id>` form.
    val placeOsmId: String? = null,
    // The API's free-form description, which is omitted when the event has none.
    val description: String? = null,
    // Defaults to the epoch for callers that build an event for display only.
    // Sync writes the server's value; selectMaxUpdatedAt reads it back as the
    // delta cursor, and an epoch value simply means "sync from the beginning".
    val updatedAt: Instant = Instant.fromEpochSeconds(0),
    val deletedAt: Instant? = null,
    // The event owner when the API attributes one; null for legacy/RPC events.
    val submittedBy: EventAuthor? = null,
) {
    companion object {
        const val COLUMNS = "$ID, $LAT, $LON, $NAME, $WEBSITE, $TYPE, $DESCRIPTION, $STARTS_AT, $ENDS_AT, $PLACE_OSM_ID, $UPDATED_AT, $DELETED_AT, $SUBMITTED_BY_ID, $SUBMITTED_BY_NAME"

        fun fromStatement(stmt: SQLiteStatement): FullProjection {
            return FullProjection(
                id = stmt.getLong(0),
                lat = stmt.getDouble(1),
                lon = stmt.getDouble(2),
                name = stmt.getText(3),
                website = stmt.getHttpUrlOrNull(4),
                type = stmt.getText(5),
                description = stmt.getTextOrNull(6),
                startsAt = stmt.getInstant(7),
                endsAt = stmt.getInstantOrNull(8),
                placeOsmId = stmt.getTextOrNull(9),
                updatedAt = stmt.getInstant(10),
                deletedAt = stmt.getInstantOrNull(11),
                submittedBy = stmt.getLongOrNull(12)?.let { id ->
                    stmt.getTextOrNull(13)?.let { name -> EventAuthor(id, name) }
                },
            )
        }
    }
}
