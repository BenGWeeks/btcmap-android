package org.btcmap.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.btcmap.db.Database
import org.btcmap.i18n.Strings
import org.btcmap.platform.ioDispatcher
import org.btcmap.settings.Settings
import org.btcmap.util.rethrowIfCancellation

/** Native hosts request permissions only on a user action, never on a routine relaunch. */
interface NearbyStarter {
    fun start(session: NearbySession, requestPermissions: Boolean)
}

interface NearbyTracker {
    fun stopTracking()
    fun post(placeId: Long, title: String, body: String, latitude: Double, longitude: Double)
}

/** Process-scoped. The host calls back on the main thread. Never retain an Android activity. */
class NearbySession(private val db: Database, private val settings: Settings) {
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
        scheduleExpiry()
    }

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
            expiry = CoroutineScope(Dispatchers.Main).launch {
                delay(remaining)
                disable()
            }
        } else disable()
    }

    fun disable() {
        enabled = false
        needsDisclosure = false
        failed = false
        settings.putAll(mapOf(ENABLED to "false", DISCLOSED to "true", HISTORY to null, "nearby.until" to null))
        options = options.copy(until = null)
        stop()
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
        current?.stopTracking()
    }

    fun activate(device: NearbyTracker): Boolean {
        if (!requesting || !enabled) return false
        requesting = false
        running = true
        tracker = device
        val updates = Channel<NearbyFix>(Channel.CONFLATED)
        fixes = updates
        delivery = CoroutineScope(Dispatchers.Main).launch {
            try {
                for (fix in updates) {
                    val snapshot = options
                    val now = Clock.System.now()
                    if (snapshot.until?.let { it <= now.epochSeconds } == true) {
                        disable()
                        break
                    }
                    val history = AlertHistory(settings.getString(HISTORY, null), now)
                    val batch = withContext(ioDispatcher) { findNearby(db, snapshot, fix, history, now) } ?: continue
                    if (options != snapshot || tracker !== device) continue
                    val strings = Strings.current()
                    device.post(batch.ids.first(), batch.title(strings), batch.body(strings), batch.lat, batch.lon)
                    if (tracker === device) settings.putString(HISTORY, history.record(batch, now))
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
