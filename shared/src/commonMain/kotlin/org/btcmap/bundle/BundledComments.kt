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
import org.btcmap.api.toComment
import org.btcmap.api.toGetCommentsItem
import org.btcmap.db.Database
import org.btcmap.db.table.comment.Comment
import org.btcmap.json.btcmapJson
import org.btcmap.sync.reportSyncFailure
import org.btcmap.util.rethrowIfCancellation

/**
 * Seeds the comment table from the bundled snapshot produced by the bundler.
 *
 * Comments accrue slowly, so the snapshot carries each comment's real
 * `updated_at` and the first sync only fetches the few that changed since the
 * snapshot was generated. A place's comments are then readable offline, or
 * while the server is unreachable, instead of showing nothing.
 *
 * The snapshot is decoded record by record from an [okio.Source], so it is
 * never buffered whole in memory.
 */
object BundledComments {
    const val FILE_NAME = "bundled-comments.json"

    internal const val BATCH_SIZE = 200

    /** Rows parsed between yields to the UI loop while decoding. */
    private const val PARSE_YIELD_INTERVAL = 10

    internal const val SEED_STATE_KEY = "comment_seed_state"
    internal const val SEED_IN_PROGRESS = "in_progress"
    internal const val SEED_COMPLETE = "complete"

    data class ImportResult(
        val commentsImported: Long,
        val duration: Duration,
    )

    /**
     * Seeds [db] from the snapshot produced by [openSource], unless it already
     * holds comments. A null [openSource] result means the optional asset is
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
        var commentsImported = 0L
        var seedingStarted = false
        try {
            if (withContext(ioDispatcher) { alreadySeeded(db) }) {
                return ImportResult(commentsImported = 0, duration = startedAt.elapsedNow())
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
                    var batch = mutableListOf<Comment>()
                    var sinceYield = 0
                    for (record in btcmapJson.decodeBufferedSourceToSequence<JsonObject>(
                        buffered,
                        DecodeSequenceMode.ARRAY_WRAPPED,
                    )) {
                        batch.add(record.toGetCommentsItem().toComment())
                        if (++sinceYield >= PARSE_YIELD_INTERVAL) {
                            sinceYield = 0
                            yield()
                        }
                        if (batch.size >= BATCH_SIZE) {
                            insertBatch(db, batch)
                            commentsImported += batch.size
                            batch = mutableListOf()
                            yield()
                        }
                    }
                    if (batch.isNotEmpty()) {
                        insertBatch(db, batch)
                        commentsImported += batch.size
                        yield()
                    }
                }

                if (commentsImported > 0) {
                    db.preference.upsert(SEED_STATE_KEY, SEED_COMPLETE)
                } else {
                    db.preference.delete(SEED_STATE_KEY)
                }
            }
        } catch (e: Exception) {
            // Only recoverable failures are swallowed: an Error must keep
            // propagating instead of being reported as a successful empty seed
            // that lets the caller continue into the sync. The failure is still
            // reported, so a broken database is not indistinguishable from a
            // missing or empty snapshot.
            e.rethrowIfCancellation()
            reportSyncFailure(e)
            if (seedingStarted) discardPartialSeed(db)
            return ImportResult(commentsImported = 0, duration = startedAt.elapsedNow())
        }

        return ImportResult(commentsImported = commentsImported, duration = startedAt.elapsedNow())
    }

    /**
     * Whether the snapshot has already run. A database that predates the
     * progress marker still counts as seeded when it holds any comment —
     * tombstone included.
     */
    private suspend fun alreadySeeded(db: Database): Boolean {
        when (db.preference.select(SEED_STATE_KEY)) {
            SEED_COMPLETE -> return true
            SEED_IN_PROGRESS -> {
                db.comment.deleteAll()
                return false
            }
        }

        if (db.comment.selectCount(includeDeleted = true) > 0) {
            db.preference.upsert(SEED_STATE_KEY, SEED_COMPLETE)
            return true
        }
        return false
    }

    private suspend fun insertBatch(db: Database, batch: List<Comment>) {
        db.transaction { db.comment.insert(batch) }
    }

    /** Best-effort removal of a seed that did not finish, so it is retried. */
    private suspend fun discardPartialSeed(db: Database) {
        try {
            db.comment.deleteAll()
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

