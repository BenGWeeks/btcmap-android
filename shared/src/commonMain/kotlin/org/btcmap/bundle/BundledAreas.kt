@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.btcmap.bundle

import org.btcmap.util.useSource
import org.btcmap.platform.ioDispatcher
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.okio.decodeBufferedSourceToSequence
import okio.Source
import okio.buffer
import org.btcmap.api.toArea
import org.btcmap.api.toGetAreasDeltaItem
import org.btcmap.db.Database
import org.btcmap.db.table.area.Area
import org.btcmap.json.btcmapJson
import org.btcmap.util.rethrowIfCancellation

/**
 * Seeds the areas table from the bundled snapshot produced by the bundler.
 *
 * The snapshot carries the full field set the app syncs, including the full
 * `geo_json` polygon and each area's real `updated_at`, so a seeded row is a
 * complete record rather than a placeholder. The first sync therefore only
 * fetches the changes made since the snapshot was generated, and community and
 * country chips — with the polygons they are matched against — work offline, or
 * while the server is unreachable, without downloading megabytes of geometry
 * first.
 *
 * The snapshot is decoded record by record from an [okio.Source], so it is
 * never buffered whole in memory.
 */
object BundledAreas {
    const val FILE_NAME = "bundled-areas.json"

    internal const val BATCH_SIZE = 25

    /** Geometry rows are large, so yield between every record. */
    private const val PARSE_YIELD_INTERVAL = 1

    internal const val SEED_STATE_KEY = "area_seed_state"
    internal const val SEED_IN_PROGRESS = "in_progress"
    internal const val SEED_COMPLETE = "complete"

    data class ImportResult(
        val areasImported: Long,
        val duration: Duration,
    )

    /**
     * Seeds [db] from the snapshot produced by [openSource], unless it already
     * holds areas. A null [openSource] result means the optional asset is
     * absent, which is not an error.
     */
    suspend fun import(
        db: Database,
        openSource: suspend () -> Source?,
    ): ImportResult {
        val startedAt = TimeSource.Monotonic.markNow()

        // Seeding is intentionally a one-shot, fresh-install operation: once it
        // has run, a stale bundle must never overwrite rows that sync has since
        // refreshed. Re-importing a newer asset later is therefore avoided.
        var areasImported = 0L
        var seedingStarted = false
        try {
            if (withContext(ioDispatcher) { alreadySeeded(db) }) {
                return ImportResult(areasImported = 0, duration = startedAt.elapsedNow())
            }

            withContext(ioDispatcher) {
                seedingStarted = true
                db.preference.upsert(SEED_STATE_KEY, SEED_IN_PROGRESS)

                val source = openSource()
                if (source == null) {
                    discardPartialSeed(db)
                    return@withContext
                }

                source.buffer().useSource { buffered ->
                    var batch = mutableListOf<Area>()
                    var sinceYield = 0
                    for (record in btcmapJson.decodeBufferedSourceToSequence<JsonObject>(
                        buffered,
                        DecodeSequenceMode.ARRAY_WRAPPED,
                    )) {
                        batch.add(record.toGetAreasDeltaItem().toArea())
                        if (++sinceYield >= PARSE_YIELD_INTERVAL) {
                            sinceYield = 0
                            yield()
                        }
                        if (batch.size >= BATCH_SIZE) {
                            insertBatch(db, batch)
                            areasImported += batch.size
                            batch = mutableListOf()
                            yield()
                        }
                    }
                    if (batch.isNotEmpty()) {
                        insertBatch(db, batch)
                        areasImported += batch.size
                        yield()
                    }
                }

                if (areasImported > 0) {
                    db.preference.upsert(SEED_STATE_KEY, SEED_COMPLETE)
                } else {
                    db.preference.delete(SEED_STATE_KEY)
                }
            }
        } catch (e: Exception) {
            // Only recoverable failures are swallowed: an Error must keep
            // propagating instead of being reported as a successful empty seed
            // that lets the caller continue into the sync.
            e.rethrowIfCancellation()
            if (seedingStarted) discardPartialSeed(db)
            return ImportResult(areasImported = 0, duration = startedAt.elapsedNow())
        }

        return ImportResult(areasImported = areasImported, duration = startedAt.elapsedNow())
    }

    /**
     * Whether the snapshot has already run. A database that predates the
     * progress marker still counts as seeded when it holds any area —
     * tombstone included.
     */
    private suspend fun alreadySeeded(db: Database): Boolean {
        when (db.preference.select(SEED_STATE_KEY)) {
            SEED_COMPLETE -> return true
            SEED_IN_PROGRESS -> {
                db.area.deleteAll()
                return false
            }
        }

        if (db.area.selectCount(includeDeleted = true) > 0) {
            db.preference.upsert(SEED_STATE_KEY, SEED_COMPLETE)
            return true
        }
        return false
    }

    private suspend fun insertBatch(db: Database, batch: List<Area>) {
        db.transaction { db.area.insert(batch) }
    }

    /** Best-effort removal of a seed that did not finish, so it is retried. */
    private suspend fun discardPartialSeed(db: Database) {
        try {
            db.area.deleteAll()
        } catch (t: Exception) {
            t.rethrowIfCancellation()
        }
        try {
            db.preference.delete(SEED_STATE_KEY)
        } catch (t: Exception) {
            t.rethrowIfCancellation()
        }
    }
}

