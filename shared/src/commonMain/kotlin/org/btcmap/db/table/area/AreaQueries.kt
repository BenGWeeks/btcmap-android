package org.btcmap.db.table.area

import androidx.sqlite.SQLiteConnection
import org.btcmap.db.bindDoubleOrNull
import org.btcmap.db.bindJsonObjectOrNull
import org.btcmap.db.bindTextOrNull
import org.btcmap.db.bindInstant
import org.btcmap.db.bindInstantOrNull
import org.btcmap.db.escapeLikePattern
import org.btcmap.db.getInstantOrNull
import org.btcmap.db.insertRows
import kotlin.time.Instant

private const val INSERT_COLUMNS =
    "$ID, $NAME, $TYPE, $URL_ALIAS, $ICON, $ICON_WIDE, $WEBSITE_URL, $DESCRIPTION, " +
        "$BBOX_WEST, $BBOX_SOUTH, $BBOX_EAST, $BBOX_NORTH, $GEO_JSON, $UPDATED_AT, " +
        "$DELETED_AT, $LOCALIZED_NAME, $LOCALIZED_DESCRIPTION, $VERIFIED_AT"

private const val INSERT_PREFIX = "INSERT OR REPLACE INTO $TABLE ($INSERT_COLUMNS)"

class AreaQueries(private val conn: SQLiteConnection) {
    suspend fun insert(rows: List<Area>) {
        // OR REPLACE, not a plain INSERT: the delta sync can return the same
        // area more than once (a soft delete bumps updated_at, and a page can
        // be re-read while widening the window), so a plain insert would abort
        // the whole sync transaction with a primary-key conflict.
        conn.insertRows(
            prefix = INSERT_PREFIX,
            columnCount = 18,
            rows = rows,
        ) { stmt, offset, row ->
            stmt.bindLong(offset + 1, row.id)
            stmt.bindText(offset + 2, row.name)
            stmt.bindText(offset + 3, row.type)
            stmt.bindText(offset + 4, row.urlAlias)
            stmt.bindTextOrNull(offset + 5, row.icon)
            stmt.bindTextOrNull(offset + 6, row.iconWide)
            stmt.bindText(offset + 7, row.websiteUrl)
            stmt.bindTextOrNull(offset + 8, row.description)
            stmt.bindDoubleOrNull(offset + 9, row.bboxWest)
            stmt.bindDoubleOrNull(offset + 10, row.bboxSouth)
            stmt.bindDoubleOrNull(offset + 11, row.bboxEast)
            stmt.bindDoubleOrNull(offset + 12, row.bboxNorth)
            stmt.bindTextOrNull(offset + 13, row.geoJson)
            stmt.bindInstant(offset + 14, row.updatedAt)
            stmt.bindInstantOrNull(offset + 15, row.deletedAt)
            stmt.bindJsonObjectOrNull(offset + 16, row.localizedName)
            stmt.bindJsonObjectOrNull(offset + 17, row.localizedDescription)
            stmt.bindTextOrNull(offset + 18, row.verifiedAt)
        }
    }

    suspend fun selectById(id: Long): Area? {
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

    suspend fun selectByAlias(alias: String): Area? {
        conn.prepare(
            """
            SELECT ${FullProjection.COLUMNS}
            FROM $TABLE
            WHERE $URL_ALIAS = ?1 AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindText(1, alias)
            if (it.step()) {
                return FullProjection.fromStatement(it)
            }
            return null
        }
    }

    /**
     * Resolves a numeric id or a URL alias the same way the API does: a
     * numeric value names the id, anything else the alias.
     */
    suspend fun selectByIdOrAlias(idOrAlias: String): Area? {
        val id = idOrAlias.toLongOrNull()
        return if (id != null) selectById(id) else selectByAlias(idOrAlias)
    }

    suspend fun selectBySearchString(searchString: String): List<SearchArea> {
        // The base name plus the raw `localized_name` JSON, so a query in any
        // cached language matches. The caller re-checks the parsed names, so
        // the JSON match only has to be a superset. Only the fields search
        // needs are read, so a broad match never loads a full GeoJSON polygon.
        conn.prepare(
            """
            SELECT ${AreaSearchProjection.COLUMNS}
            FROM $TABLE
            WHERE (
                UPPER($NAME) LIKE '%' || UPPER(?1) || '%' ESCAPE '\'
                OR UPPER($LOCALIZED_NAME) LIKE '%' || UPPER(?1) || '%' ESCAPE '\'
            ) AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindText(1, searchString.escapeLikePattern())
            val rows = mutableListOf<SearchArea>()
            while (it.step()) {
                rows.add(AreaSearchProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectAll(): List<Area> {
        conn.prepare(
            """
            SELECT ${FullProjection.COLUMNS}
            FROM $TABLE
            WHERE $DELETED_AT IS NULL;
            """
        ).use {
            val rows = mutableListOf<Area>()
            while (it.step()) {
                rows.add(FullProjection.fromStatement(it))
            }
            return rows
        }
    }

    /**
     * Areas whose bounding box overlaps the given one, used as a cheap
     * pre-filter before the precise point-in-polygon test. Mirrors the server's
     * `select_by_bbox`: strict inequalities and rows without a bbox are skipped,
     * so the caller has to expand the query box a little to catch areas whose
     * bbox does not contain the point but whose polygon does.
     */
    suspend fun selectByBbox(
        west: Double,
        south: Double,
        east: Double,
        north: Double,
    ): List<Area> {
        conn.prepare(
            """
            SELECT ${FullProjection.COLUMNS}
            FROM $TABLE
            WHERE $DELETED_AT IS NULL
                AND $BBOX_WEST < ?3
                AND $BBOX_EAST > ?1
                AND $BBOX_SOUTH < ?4
                AND $BBOX_NORTH > ?2;
            """
        ).use {
            it.bindDouble(1, west)
            it.bindDouble(2, south)
            it.bindDouble(3, east)
            it.bindDouble(4, north)
            val rows = mutableListOf<Area>()
            while (it.step()) {
                rows.add(FullProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectMaxUpdatedAt(): Instant? {
        // See CommentQueries.selectMaxUpdatedAt: text ordering of
        // Instant.toString() values is not chronological.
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
     * deleted areas is still already populated and re-seeding it would
     * resurrect areas that were deleted after the snapshot was built.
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
