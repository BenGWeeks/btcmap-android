package org.btcmap.ui

import org.btcmap.api.AreaActivityChange
import org.btcmap.api.AreaActivityItem
import org.btcmap.api.PlaceHistoryItem

private val VERIFICATION_KEYS = setOf("check_date", "check_date:currency:XBT")

/** Where an activity row is shown, which decides whether it names its place. */
internal enum class ActivityTextContext {
    /** The place's own details screen: the place name is already the subject. */
    Place,

    /** An area's activity list, where rows from different places are mixed. */
    Area,
}

/**
 * Generates the human-readable text for one OpenStreetMap edit from its
 * structured fields and exact changes instead of the server-provided summary.
 * Area listings append "for <place>"; the place's own screen omits it.
 */
internal fun activityText(
    context: ActivityTextContext,
    osmUserName: String?,
    placeName: String?,
    osmType: String?,
    osmId: Long?,
    changes: List<AreaActivityChange>,
    isFirstOsmEvent: Boolean = false,
): String {
    val user = osmUserName?.takeIf { it.isNotBlank() } ?: "Someone"
    val place = placeName?.takeIf { it.isNotBlank() }
        ?: listOfNotNull(osmType, osmId?.toString()).joinToString(" ").ifBlank { "place" }
    val placeSuffix = if (context == ActivityTextContext.Area) " for $place" else ""

    if (isFirstOsmEvent && changes.none { it.type == AreaActivityChange.TYPE_DELETED }) {
        return "$user added $place"
    }
    if (changes.isNotEmpty() && changes.all { it.isVerification }) {
        return "$user verified $place"
    }
    if (changes.size == 1 && changes[0].type == AreaActivityChange.TYPE_MOVED) {
        return "$user moved $place"
    }
    if (changes.any { it.key == null }) {
        return changes.joinToString("; ") { it.text() }
    }

    return when (changes.size) {
        0 -> ""
        1 -> "$user ${changes[0].text().lowerFirst()}$placeSuffix"
        2 -> {
            val first = changes[0]
            val second = changes[1]
            val firstVerb = first.verb()
            val secondVerb = second.verb()
            if (firstVerb == secondVerb) {
                "$user $firstVerb ${first.key} and ${second.key}$placeSuffix"
            } else {
                "$user $firstVerb ${first.key} and $secondVerb ${second.key}$placeSuffix"
            }
        }

        else -> "$user updated ${changes.size} tags$placeSuffix"
    }
}

/**
 * The text an activity-tab row shows for [this] merged history item.
 */
internal fun PlaceHistoryItem.activityTabText(
    strings: PlaceSheetStrings,
    isFirstOsmEvent: Boolean = false,
    context: ActivityTextContext = ActivityTextContext.Place,
): String = when (type) {
    PlaceHistoryItem.TYPE_COMMENT -> comment.orEmpty()
    PlaceHistoryItem.TYPE_BOOST -> durationDays
        ?.let { strings.boostLabel(it) }
        .orEmpty()

    PlaceHistoryItem.TYPE_OSM -> activityText(
        context = context,
        osmUserName = osmUserName,
        placeName = placeName,
        osmType = osmType,
        osmId = osmId,
        changes = changes,
        isFirstOsmEvent = isFirstOsmEvent,
    )

    else -> summary.orEmpty()
}

/** The text an area activity row shows for [this] OpenStreetMap edit. */
internal fun AreaActivityItem.activityText(
    context: ActivityTextContext = ActivityTextContext.Area,
): String = activityText(
    context = context,
    osmUserName = osmUserName,
    placeName = placeName,
    osmType = osmType,
    osmId = osmId,
    changes = changes,
    isFirstOsmEvent = version == 1L,
)

private val AreaActivityChange.isVerification: Boolean
    get() = type in setOf(
        AreaActivityChange.TYPE_TAG_ADDED,
        AreaActivityChange.TYPE_TAG_CHANGED,
    ) && key in VERIFICATION_KEYS

private fun AreaActivityChange.verb(): String = when (type) {
    AreaActivityChange.TYPE_TAG_ADDED -> "added"
    AreaActivityChange.TYPE_TAG_REMOVED -> "deleted"
    else -> "updated"
}

private fun AreaActivityChange.text(): String = when (type) {
    AreaActivityChange.TYPE_TAG_ADDED -> if (key != null && newValue != null) {
        "Added $key = $newValue"
    } else {
        description
    }

    AreaActivityChange.TYPE_TAG_REMOVED -> if (key != null && oldValue != null) {
        "Removed $key (was $oldValue)"
    } else {
        description
    }

    AreaActivityChange.TYPE_TAG_CHANGED -> if (key != null && oldValue != null && newValue != null) {
        "Changed $key from $oldValue to $newValue"
    } else {
        description
    }

    AreaActivityChange.TYPE_DELETED -> "Deleted place from OpenStreetMap"
    AreaActivityChange.TYPE_RESTORED -> "Restored place to OpenStreetMap"
    AreaActivityChange.TYPE_MOVED -> if (oldValue != null && newValue != null) {
        "Moved place from $oldValue to $newValue"
    } else {
        description
    }

    else -> description
}

private fun String.lowerFirst(): String =
    replaceFirstChar { it.lowercase() }
