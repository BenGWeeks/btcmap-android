package org.btcmap.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.btcmap.db.Database
import org.btcmap.i18n.Strings
import org.btcmap.platform.ioDispatcher
import org.btcmap.settings.Settings
import org.btcmap.util.rethrowIfCancellation

/** Native hosts request permissions only on a user action, never on a routine relaunch. */
interface NearbyStarter {
    fun openSettings() {}
    fun start(session: NearbySession, requestPermissions: Boolean)
}

interface NearbyTracker {
    fun stopTracking()
    fun setIdle(idle: Boolean)
    fun post(placeId: Long, title: String, body: String, latitude: Double, longitude: Double, receipt: NearbyReceipt)
}

class NearbyReceipt internal constructor() {
    internal val result = CompletableDeferred<Boolean>()
    fun finish(accepted: Boolean) { result.complete(accepted) }
}

internal interface AlertStorage {
    fun read(): String?
    fun write(value: String?)
}

/** Process-scoped. The host calls back on the main thread. Never retain an Android activity. */
class NearbySession internal constructor(
    private val db: Database,
    private val settings: Settings,
    private val storage: AlertStorage,
    private val scope: CoroutineScope = MainScope(),
) {
    constructor(db: Database, settings: Settings) : this(db, settings, object : AlertStorage {
        override fun read() = settings.getString(HISTORY, null)
        override fun write(value: String?) = settings.putString(HISTORY, value)
    })

    private val storageDispatcher = ioDispatcher.limitedParallelism(1)
    private var mutedUntil: Instant? = null
    private var idle: Boolean? = null
    internal var options by mutableStateOf(AlertOptions.read(settings))
        private set
    internal var enabled by mutableStateOf(settings.getBoolean(ENABLED, true))
        private set
    internal var needsDisclosure by mutableStateOf(!settings.getBoolean(DISCLOSED, false))
        private set
    internal var failed by mutableStateOf(false)
        private set
    internal var running by mutableStateOf(false)
        private set
    private var requesting = false
    private var tracker: NearbyTracker? = null
    private var delivery: Job? = null
    private var expiry: Job? = null
    private var fixes: Channel<NearbyFix>? = null

    internal fun configure(value: AlertOptions) {
        options = value
        value.save(settings)
        refreshPower()
        scheduleExpiry()
    }

    val directionsLabel: String get() = Strings.current()["directions"]

    internal fun resume(starter: NearbyStarter) {
        if (enabled && !needsDisclosure && !failed) start(starter, false)
    }

    internal fun start(starter: NearbyStarter, ask: Boolean = true) {
        if (requesting || running) return
        failed = false
        enabled = true
        needsDisclosure = false
        settings.putAll(mapOf(ENABLED to "true", DISCLOSED to "true"))
        requesting = true
        scheduleExpiry()
        if (requesting) starter.start(this, ask)
    }

    private fun scheduleExpiry() {
        expiry?.cancel()
        val end = options.until ?: return
        if (!enabled) return
        val remaining = Instant.fromEpochSeconds(end) - Clock.System.now()
        if (remaining.isPositive()) {
            expiry = scope.launch {
                delay(remaining)
                disable()
            }
        } else disable()
    }

    fun disable() {
        enabled = false
        needsDisclosure = false
        failed = false
        settings.putAll(mapOf(ENABLED to "false", DISCLOSED to "true", "nearby.until" to null))
        options = options.copy(until = null)
        mutedUntil = null
        stop()
        scope.launch(storageDispatcher) { runCatching { storage.write(null) } }
    }

    fun requestInterrupted() {
        if (requesting) unavailable()
    }

    fun unavailable() {
        if (!enabled) return
        failed = true
        stop()
    }

    private fun stop() {
        requesting = false
        running = false
        delivery?.cancel()
        expiry?.cancel()
        fixes?.close()
        fixes = null
        val current = tracker
        tracker = null
        idle = null
        current?.stopTracking()
    }

    // While no alert could fire, Android can stop polling and iOS can use coarse
    // updates to keep its When In Use session resumable in the background.
    private fun refreshPower() {
        val device = tracker ?: return
        val now = Clock.System.now()
        val low = options.quietAt(now) || mutedUntil?.let { now < it } == true
        if (low != idle) {
            idle = low
            device.setIdle(low)
        }
    }

    fun activate(device: NearbyTracker): Boolean {
        if (!requesting || !enabled) return false
        requesting = false
        running = true
        tracker = device
        val updates = Channel<NearbyFix>(Channel.CONFLATED)
        fixes = updates
        delivery = scope.launch {
            try {
                launch {
                    while (isActive) {
                        refreshPower()
                        delay(1.minutes)
                    }
                }
                var stored = withContext(storageDispatcher) { storage.read() }
                for (fix in updates) {
                    val snapshot = options
                    val now = Clock.System.now()
                    if (snapshot.until?.let { it <= now.epochSeconds } == true) {
                        disable()
                        break
                    }
                    refreshPower()
                    if (idle != false) continue
                    val history = AlertHistory(stored, now)
                    val pruned = history.encoded().ifEmpty { null }
                    if (pruned != stored) {
                        stored = pruned
                        withContext(storageDispatcher) { storage.write(pruned) }
                    }
                    val batch = withContext(ioDispatcher) { findNearby(db, snapshot, fix, history, now) } ?: continue
                    if (options != snapshot || tracker !== device) continue
                    val strings = Strings.current()
                    val receipt = NearbyReceipt()
                    device.post(batch.ids.first(), batch.title(strings), batch.body(strings), batch.lat, batch.lon, receipt)
                    if (withTimeoutOrNull(15.seconds) { receipt.result.await() } != true) {
                        unavailable()
                        break
                    }
                    mutedUntil = now + 10.minutes
                    refreshPower()
                    val updated = history.record(batch)
                    stored = updated
                    withContext(storageDispatcher) { storage.write(updated) }
                }
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                unavailable()
            }
        }
        return true
    }

    fun update(latitude: Double, longitude: Double, accuracy: Double, speed: Double, epochMillis: Long) {
        fixes?.trySend(NearbyFix(latitude, longitude, accuracy, speed, Instant.fromEpochMilliseconds(epochMillis)))
    }
}
