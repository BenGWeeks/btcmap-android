package org.btcmap.sync

import kotlinx.atomicfu.atomic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.btcmap.platform.ioDispatcher
import org.btcmap.util.rethrowIfCancellation
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * Owns the full sync: it seeds each table from its bundled snapshot and then
 * pulls the deltas from the API.
 *
 * The manager is app-scoped, so a sync started from the map keeps running after
 * the map screen is closed, and screens observe [state] and [events] instead of
 * driving the work themselves. Every step takes [mutex], because the bundled
 * imports and the delta syncs share a single database connection and a screen
 * (the comments screen) can ask for a comments sync while the full sync is
 * still running.
 */
class SyncManager(
    private val sync: () -> Sync,
    /**
     * Re-reads the signed-in profile from the server and returns true when the
     * cached user changed. Run as the last step of a full sync, so a role
     * granted or revoked elsewhere reaches the role-gated UI without a
     * re-login. The host decides whether a session exists; a signed-out user
     * returns false without a request.
     */
    private val refreshUser: suspend () -> Boolean,
    /**
     * Pulls the cached personal-notes delta from the server and returns whether
     * any row changed. Run as a timed step with [refreshUser] at the end of a
     * full sync; the host decides whether a session exists, and a signed-out
     * call returns false.
     */
    private val syncNotes: suspend () -> Boolean,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
    /**
     * Seeds the places table, invoking the callback with the running total
     * after each committed batch. The import is the slowest part of a fresh
     * install, so its progress is surfaced as [SyncEvent.PlacesChanged] to let
     * the map draw the places that have landed.
     *
     * Null on hosts that ship a prebuilt database and never import the JSON
     * bundles: the unbundling states and timings are then skipped entirely.
     */
    private val seedPlaces: (suspend (onBatch: (Long) -> Unit) -> Long)? = null,
    private val seedEvents: (suspend () -> Long)? = null,
    private val seedComments: (suspend () -> Long)? = null,
    private val seedAreas: (suspend () -> Long)? = null,
) : SyncController {
    private val mutex = Mutex()

    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    override val state: StateFlow<SyncState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SyncEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: SharedFlow<SyncEvent> = _events.asSharedFlow()

    private val _lastSyncStats = MutableStateFlow<SyncRunStats?>(null)
    override val lastSyncStats: StateFlow<SyncRunStats?> = _lastSyncStats.asStateFlow()

    /**
     * A requested run that arrived while another was in progress. Conflated, so
     * any number of requests made during a run collapse into one more run after
     * it, which is what a screen that has just changed data needs: the running
     * sync may have read the server before the change landed.
     */
    private val starts = Channel<Unit>(Channel.CONFLATED)

    /**
     * Tracks whether a run is executing or requested, so [start] can queue at
     * most one follow-up and [startIfIdle] can ignore requests while a run is
     * already active. Values are the `RUN_STATE_*` constants.
     */
    private val runState = atomic(RUN_STATE_IDLE)

    init {
        scope.launch {
            for (ignored in starts) {
                beginRun()
                try {
                    runFullSync()
                } finally {
                    finishRun()
                }
            }
        }
    }

    /**
     * Requests a full sync, running it after any run in progress. Multiple
     * requests while a run is active collapse into one follow-up.
     */
    override fun start() {
        while (true) {
            val current = runState.value
            val next = when (current) {
                RUN_STATE_IDLE, RUN_STATE_QUEUED -> RUN_STATE_QUEUED
                else -> RUN_STATE_RUNNING_QUEUED
            }
            if (runState.compareAndSet(current, next)) {
                if (current == RUN_STATE_IDLE || current == RUN_STATE_RUNNING) {
                    starts.trySend(Unit)
                }
                return
            }
        }
    }

    /**
     * Requests a full sync only when none is running or already queued. Used by
     * startup kicks and map entries, which should not schedule a redundant
     * follow-up behind a sync that is already fetching the same data.
     */
    override fun startIfIdle() {
        while (true) {
            val current = runState.value
            if (current != RUN_STATE_IDLE) return
            if (runState.compareAndSet(RUN_STATE_IDLE, RUN_STATE_QUEUED)) {
                starts.trySend(Unit)
                return
            }
        }
    }

    /** Marks the queued token picked up by the consumer as the running run. */
    private fun beginRun() {
        while (true) {
            val current = runState.value
            if (runState.compareAndSet(current, RUN_STATE_RUNNING)) return
        }
    }

    /**
     * Marks the run finished unless a follow-up is queued. In that case the
     * queued token is left for the next loop iteration, so [startIfIdle] cannot
     * slip a duplicate request into the gap between the two runs.
     */
    private fun finishRun() {
        while (true) {
            val current = runState.value
            if (current != RUN_STATE_RUNNING) return
            if (runState.compareAndSet(RUN_STATE_RUNNING, RUN_STATE_IDLE)) return
        }
    }

    /**
     * Syncs only the comments, for a screen that has to wait for its own change
     * rather than for the whole full sync, e.g. the post-payment retry on the
     * comments screen.
     */
    override suspend fun syncComments(): Sync.Report = mutex.withLock {
        try {
            val report = step(SyncState.SyncingComments) { sync().syncComments() }
                ?: Sync.Report(duration = Duration.ZERO, rowsAffected = 0L, failed = true)

            if (report.rowsAffected > 0) {
                emit(SyncEvent.CommentsChanged)
            }

            report
        } finally {
            _state.value = SyncState.Idle
        }
    }

    internal suspend fun runFullSync() = mutex.withLock {
        val runStartedAt = Clock.System.now()
        val timings = mutableListOf<SyncStepTiming>()

        // Times each step as it runs. Parallel delta steps pass
        // [publishState] = false so they do not race on the single observed
        // [SyncState] while the run publishes [SyncState.SyncingData] itself.
        suspend fun <T> timed(
            state: SyncState,
            publishState: Boolean = true,
            block: suspend () -> T,
        ): TimedResult<T> {
            val startedAt = Clock.System.now()
            val result = if (publishState) step(state, block) else guarded(block)
            return TimedResult(
                value = result,
                timing = SyncStepTiming(state, Clock.System.now() - startedAt),
            )
        }

        try {
            // Each seeded batch is announced as it commits, so the map fills in
            // while the rest of the snapshot is still being imported rather than
            // staying empty for the whole seed. Hosts with a prebuilt database
            // leave these callbacks null, so no dead unbundling step runs or
            // shows up in the last-sync timings.
            seedPlaces?.let { seed ->
                val seedResult = timed(SyncState.UnbundlingPlaces) {
                    seed { emit(SyncEvent.PlacesChanged) }
                }
                timings += seedResult.timing
            }

            val eventsSeed = seedEvents?.let { seed ->
                timed(SyncState.UnbundlingEvents) { seed() }
            }
            eventsSeed?.let { timings += it.timing }
            val eventsImported = eventsSeed?.value ?: 0L

            // Comments are seeded too, so a place's comments work offline; only
            // a sync that changed something has to rebuild the map.
            seedComments?.let { seed ->
                val seedResult = timed(SyncState.UnbundlingComments) { seed() }
                timings += seedResult.timing
            }

            val areasSeed = seedAreas?.let { seed ->
                timed(SyncState.UnbundlingAreas) { seed() }
            }
            areasSeed?.let { timings += it.timing }
            val areasImported = areasSeed?.value ?: 0L

            // The four table deltas and the personal-notes delta touch
            // independent tables and are network-bound on a seeded profile, so
            // run them together. The database serializes their transactions on
            // its single connection, and the timings below keep the same order
            // in the stats regardless of which request finishes first.
            //
            // Refresh the user-scoped profile last, after the deltas and notes,
            // so a change is announced after the data it may gate has landed.
            _state.value = SyncState.SyncingData
            val deltas = coroutineScope {
                val places = async {
                    val step = timed(SyncState.SyncingPlaces, publishState = false) {
                        sync().syncPlaces()
                    }
                    if ((step.value?.rowsAffected ?: 0L) > 0) {
                        emit(SyncEvent.PlacesChanged)
                    }
                    step
                }
                val events = async {
                    val step = timed(SyncState.SyncingEvents, publishState = false) {
                        sync().syncEvents()
                    }
                    if (eventsImported > 0 || (step.value?.rowsAffected ?: 0L) > 0) {
                        emit(SyncEvent.EventsChanged)
                    }
                    step
                }
                val comments = async {
                    val step = timed(SyncState.SyncingComments, publishState = false) {
                        sync().syncComments()
                    }
                    if ((step.value?.rowsAffected ?: 0L) > 0) {
                        emit(SyncEvent.CommentsChanged)
                    }
                    step
                }
                val areas = async {
                    val step = timed(SyncState.SyncingAreas, publishState = false) {
                        sync().syncAreas()
                    }
                    if (areasImported > 0 || (step.value?.rowsAffected ?: 0L) > 0) {
                        emit(SyncEvent.AreasChanged)
                    }
                    step
                }
                val notes = async {
                    val step = timed(SyncState.SyncingNotes, publishState = false) {
                        syncNotes()
                    }
                    if (step.value == true) {
                        emit(SyncEvent.NotesChanged)
                    }
                    step
                }

                listOf(places, events, comments, areas, notes).map { it.await() }
            }
            timings += deltas.map { it.timing }

            if (guarded { refreshUser() } == true) {
                emit(SyncEvent.UserChanged)
            }
        } finally {
            _lastSyncStats.value = SyncRunStats(
                steps = timings.toList(),
                total = Clock.System.now() - runStartedAt,
            )
            _state.value = SyncState.Idle
        }
    }

    /**
     * Runs one sync step and returns its result, or null when it failed.
     *
     * The sync is app-scoped, so a recoverable failure must not escape: an
     * unhandled exception on the manager's own scope would crash the process,
     * and a database that is temporarily unusable must not stop the remaining
     * steps. [Sync] already guards its network and apply steps; this also covers
     * the cursor read before them and any other unexpected failure.
     *
     * Only [Exception] is caught, never [Error]: the bundled seeds intentionally
     * let an [Error] propagate so a non-recoverable condition is not mistaken for
     * a successful empty step.
     */
    private suspend fun <T> step(state: SyncState, block: suspend () -> T): T? {
        _state.value = state
        return guarded(block)
    }

    /**
     * [step]'s failure guard without publishing a [SyncState]: used by the
     * profile refresh, which is not a table unbundle or delta and must not add a
     * sync state of its own.
     */
    private suspend fun <T> guarded(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            reportSyncFailure(e)
            null
        }

    private fun emit(event: SyncEvent) {
        _events.tryEmit(event)
    }

    private data class TimedResult<T>(
        val value: T?,
        val timing: SyncStepTiming,
    )

    private companion object {
        const val EVENT_BUFFER = 16

        const val RUN_STATE_IDLE = 0
        const val RUN_STATE_QUEUED = 1
        const val RUN_STATE_RUNNING = 2
        const val RUN_STATE_RUNNING_QUEUED = 3
    }
}
