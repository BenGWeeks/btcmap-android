package org.btcmap.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.btcmap.db.Database
import org.btcmap.db.table.place.toMarker
import org.btcmap.i18n.Strings
import org.btcmap.i18n.getLocalizedName
import org.btcmap.settings.Settings
import org.btcmap.ui.map.BusinessFilters
import org.btcmap.ui.map.BusinessMatcher
import org.btcmap.ui.map.BusinessType
import org.btcmap.ui.map.Detail
import org.btcmap.ui.map.distanceMeters

internal val alertRadii = listOf(100, 250, 500, 1000)
internal const val HISTORY = "nearby.alerts"
internal const val ENABLED = "nearby.enabled"
internal const val DISCLOSED = "nearby.disclosed"

internal data class AlertOptions(
    val radius: Int = 250,
    val types: Set<BusinessType> = emptySet(),
    val recent: Boolean = false,
    val saved: Boolean = false,
    val quiet: Boolean = true,
    val walking: Boolean = true,
    val discovery: Boolean = false,
    val until: Long? = null,
) {
    fun save(settings: Settings) = settings.putAll(mapOf(
        "nearby.radius" to radius.toString(),
        "nearby.types" to types.joinToString(",") { it.key },
        "nearby.recent" to recent.toString(),
        "nearby.saved" to saved.toString(),
        "nearby.quiet" to quiet.toString(),
        "nearby.walking" to walking.toString(),
        "nearby.discovery" to discovery.toString(),
        "nearby.until" to until?.toString(),
    ))

    companion object {
        fun read(settings: Settings): AlertOptions {
            val keys = settings.getString("nearby.types", null)?.split(',').orEmpty()
            return AlertOptions(
                radius = settings.getInt("nearby.radius", 250).takeIf { it in alertRadii } ?: 250,
                types = BusinessType.entries.filter { it.key in keys }.toSet(),
                recent = settings.getBoolean("nearby.recent", false),
                saved = settings.getBoolean("nearby.saved", false),
                quiet = settings.getBoolean("nearby.quiet", true),
                walking = settings.getBoolean("nearby.walking", true),
                discovery = settings.getBoolean("nearby.discovery", false),
                until = settings.getString("nearby.until", null)?.toLongOrNull(),
            )
        }
    }
}

internal data class NearbyFix(
    val lat: Double,
    val lon: Double,
    val accuracy: Double,
    val speed: Double,
    val time: Instant,
)

internal data class AlertBatch(val ids: List<Long>, val name: String, val meters: Int, val lat: Double, val lon: Double) {
    fun title(strings: Strings) = if (ids.size == 1) strings["nearby_one"] else strings.format("nearby_many", ids.size)
    fun body(strings: Strings) = strings.format("nearby_distance", name, meters)
}

// Retain only notified merchant IDs and delivery times for the repeat interval.
// Positions are used in memory for the current lookup and never written.
internal class AlertHistory(value: String?, now: Instant) {
    private val entries = value.orEmpty().split(',').mapNotNull { item ->
        val id = item.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
        val time = item.substringAfter(':').toLongOrNull() ?: return@mapNotNull null
        if (time <= (now - 30.days).epochSeconds || time > now.epochSeconds) return@mapNotNull null
        id to time
    }.toMap().toMutableMap()

    fun muted(now: Instant) = entries.values.any { it > (now - 10.minutes).epochSeconds }
    operator fun contains(id: Long) = id in entries

    fun record(batch: AlertBatch, now: Instant): String {
        batch.ids.forEach { entries[it] = now.epochSeconds }
        return entries.entries.joinToString(",") { "${it.key}:${it.value}" }
    }
}

internal suspend fun findNearby(
    db: Database,
    options: AlertOptions,
    fix: NearbyFix,
    history: AlertHistory,
    now: Instant = Clock.System.now(),
    hour: Int = now.toLocalDateTime(TimeZone.currentSystemDefault()).hour,
): AlertBatch? {
    if (fix.lat !in -90.0..90.0 || fix.lon !in -180.0..180.0 ||
        fix.accuracy !in 0.0..minOf(100.0, options.radius / 2.0) ||
        (now - fix.time).absoluteValue > 1.minutes || history.muted(now) ||
        (options.until != null && now.epochSeconds >= options.until) ||
        (options.quiet && hour !in 8..20) || (options.walking && fix.speed > 3.0)
    ) return null

    val saved = if (options.saved || options.discovery) {
        db.user.select()?.savedPlaces.orEmpty().map { it.id }.toSet()
    } else emptySet()
    val filters = BusinessFilters(types = options.types, details = buildSet {
        if (options.saved) add(Detail.Saved)
        if (options.recent) add(Detail.Recent)
    })
    // Use the same offline icon fallback as the map. No network lookups on a location update.
    val matcher = BusinessMatcher(filters, emptyMap(), saved, now)
    val dy = options.radius / 110_000.0
    val dx = dy / cos((kotlin.math.abs(fix.lat) + dy).coerceAtMost(90.0) * PI / 180)
    // At the date line include both sides, then apply the exact circular distance.
    val wraps = kotlin.math.abs(fix.lon) + dx >= 180
    val places = db.place.selectByBounds(
        fix.lat - dy, fix.lat + dy,
        if (wraps) -180.0 else fix.lon - dx,
        if (wraps) 180.0 else fix.lon + dx,
    )
    val matches = places.mapNotNull { place ->
        if (place.id in history || (options.discovery && place.id in saved) ||
            !matcher.matches(place.toMarker()) || place.getLocalizedName().isBlank()
        ) return@mapNotNull null
        val distance = distanceMeters(fix.lat, fix.lon, place.lat, place.lon)
        if (distance <= options.radius) place to distance else null
    }.sortedBy { it.second }
    val nearest = matches.firstOrNull() ?: return null
    return AlertBatch(matches.map { it.first.id }, nearest.first.getLocalizedName(), nearest.second.roundToInt(), nearest.first.lat, nearest.first.lon)
}
