package org.btcmap.db.table.event

import androidx.sqlite.SQLiteConnection
import org.btcmap.db.bindHttpUrlOrNull
import org.btcmap.db.bindInstant
import org.btcmap.db.bindInstantOrNull
import org.btcmap.db.bindLongOrNull
import org.btcmap.db.bindTextOrNull
import org.btcmap.db.escapeLikePattern
import org.btcmap.db.getInstantOrNull
import org.btcmap.db.insertRows
import kotlin.time.Instant

private const val INSERT_COLUMNS =
    "$ID, $LAT, $LON, $NAME, $WEBSITE, $TYPE, $DESCRIPTION, $STARTS_AT, $ENDS_AT, " +
        "$PLACE_OSM_ID, $UPDATED_AT, $DELETED_AT, $SUBMITTED_BY_ID, $SUBMITTED_BY_NAME"

private const val INSERT_PREFIX = "INSERT OR REPLACE INTO $TABLE ($INSERT_COLUMNS)"

class EventQueries(private val conn: SQLiteConnection) {
    suspend fun insert(rows: List<Event>) {
        // OR REPLACE, not a plain INSERT: the delta sync can return the same
        // event more than once (a soft delete bumps updated_at, and a page can
        // be re-read while widening the window), so a plain insert would abort
        // the whole sync transaction with a primary-key conflict.
        conn.insertRows(
            prefix = INSERT_PREFIX,
            columnCount = 14,
            rows = rows,
        ) { stmt, offset, row ->
            stmt.bindLong(offset + 1, row.id)
            stmt.bindDouble(offset + 2, row.lat)
            stmt.bindDouble(offset + 3, row.lon)
            stmt.bindText(offset + 4, row.name)
            stmt.bindHttpUrlOrNull(offset + 5, row.website)
            stmt.bindText(offset + 6, row.type)
            stmt.bindTextOrNull(offset + 7, row.description)
            stmt.bindInstant(offset + 8, row.startsAt)
            stmt.bindInstantOrNull(offset + 9, row.endsAt)
            stmt.bindTextOrNull(offset + 10, row.placeOsmId)
            stmt.bindInstant(offset + 11, row.updatedAt)
            stmt.bindInstantOrNull(offset + 12, row.deletedAt)
            stmt.bindLongOrNull(offset + 13, row.submittedBy?.id)
            stmt.bindTextOrNull(offset + 14, row.submittedBy?.name)
        }
    }

    suspend fun selectAll(): List<Event> {
        conn.prepare(
            """
            SELECT ${FullProjection.COLUMNS}
            FROM $TABLE
            WHERE $DELETED_AT IS NULL;
            """
        ).use {
            val rows = mutableListOf<Event>()
            while (it.step()) {
                rows.add(FullProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectByBounds(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): List<Event> {
        conn.prepare(
            """
                SELECT ${FullProjection.COLUMNS}
                FROM $TABLE
                WHERE $LAT >= ?1 AND $LAT <= ?2 AND $LON >= ?3 AND $LON <= ?4
                    AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindDouble(1, minLat)
            it.bindDouble(2, maxLat)
            it.bindDouble(3, minLon)
            it.bindDouble(4, maxLon)
            val rows = mutableListOf<Event>()
            while (it.step()) {
                rows.add(FullProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectById(id: Long): Event? {
        conn.prepare(
            """
            SELECT ${FullProjection.COLUMNS}
            FROM $TABLE
            WHERE $ID = ?1 AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindLong(1, id)
            if (it.step()) {
                return FullProjection.fromStatement(it)
            }
            return null
        }
    }

    suspend fun selectBySearchString(searchString: String): List<SearchEvent> {
        // Only the fields search needs, so a broad match does not materialize
        // every event column.
        conn.prepare(
            """
                SELECT ${EventSearchProjection.COLUMNS}
                FROM $TABLE
                WHERE UPPER($NAME) LIKE '%' || UPPER(?1) || '%' ESCAPE '\'
                    AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindText(1, searchString.escapeLikePattern())
            val rows = mutableListOf<SearchEvent>()
            while (it.step()) {
                rows.add(EventSearchProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectMaxUpdatedAt(): Instant? {
        // julianday, not plain max(): timestamps are stored as text and
        // Instant.toString() is not fixed-width (it drops a zero second
        // and a zero fraction), so text ordering is not chronological.
        conn.prepare(
            """
            SELECT $UPDATED_AT
            FROM $TABLE
            ORDER BY julianday($UPDATED_AT) DESC
            LIMIT 1;
            """
        ).use {
            if (!it.step()) {
                return null
            }
            return it.getInstantOrNull(0)
        }
    }

    /**
     * Row count for the table. Tombstones are excluded by default; callers that
     * need to know whether the table is populated at all (the bundled seed
     * guard) pass [includeDeleted] = true, because a table that holds only
     * deleted events is still already populated and re-seeding it would
     * resurrect events that were deleted after the snapshot was built.
     */
    suspend fun selectCount(includeDeleted: Boolean = false): Long {
        val where = if (includeDeleted) "" else " WHERE $DELETED_AT IS NULL"
        conn.prepare("SELECT count(*) FROM $TABLE$where;").use {
            it.step()
            return it.getLong(0)
        }
    }

    /**
     * Removes every row, tombstone included. Used only by the bundled seed to
     * clear an interrupted or failed partial seed before retrying.
     */
    suspend fun deleteAll() {
        conn.prepare("DELETE FROM $TABLE;").use { it.step() }
    }
}
