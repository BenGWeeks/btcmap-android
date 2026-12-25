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

/** The translated pieces used to build an OpenStreetMap edit sentence. */
data class ActivityTextLabels(
    val someone: String,
    val unknownPlace: String,
    val forPlace: (place: String) -> String,
    val added: (user: String, place: String) -> String,
    val verified: (user: String, place: String) -> String,
    val moved: (user: String, place: String) -> String,
    val updatedTags: (user: String, count: Long) -> String,
    val userAddedTag: (user: String, key: String, value: String) -> String,
    val userRemovedTag: (user: String, key: String, oldValue: String) -> String,
    val userChangedTag: (user: String, key: String, oldValue: String, newValue: String) -> String,
    val userDeletedPlace: (user: String) -> String,
    val userRestoredPlace: (user: String) -> String,
    val userMovedPlace: (user: String, oldValue: String, newValue: String) -> String,
    val userDescription: (user: String, description: String) -> String,
    val tagAdded: (key: String, value: String) -> String,
    val tagRemoved: (key: String, oldValue: String) -> String,
    val tagChanged: (key: String, oldValue: String, newValue: String) -> String,
    val deletedPlace: String,
    val restoredPlace: String,
    val movedPlace: (oldValue: String, newValue: String) -> String,
    val verbAdded: String,
    val verbRemoved: String,
    val verbUpdated: String,
    val twoSameVerb: (user: String, verb: String, firstKey: String, secondKey: String) -> String,
    val twoDifferentVerbs: (
        user: String,
        firstVerb: String,
        firstKey: String,
        secondVerb: String,
        secondKey: String,
    ) -> String,
)

/** The catalog-backed activity labels for the current locale. */
fun defaultActivityTextLabels(): ActivityTextLabels = activityTextLabels(org.btcmap.i18n.Strings.current())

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
    labels: ActivityTextLabels = defaultActivityTextLabels(),
): String {
    val user = osmUserName?.takeIf { it.isNotBlank() } ?: labels.someone
    val place = placeName?.takeIf { it.isNotBlank() }
        ?: listOfNotNull(osmType, osmId?.toString()).joinToString(" ").ifBlank { labels.unknownPlace }
    val placeSuffix = if (context == ActivityTextContext.Area) labels.forPlace(place) else ""

    if (isFirstOsmEvent && changes.none { it.type == AreaActivityChange.TYPE_DELETED }) {
        return labels.added(user, place)
    }
    if (changes.isNotEmpty() && changes.all { it.isVerification }) {
        return labels.verified(user, place)
    }
    if (changes.size == 1 && changes[0].type == AreaActivityChange.TYPE_MOVED) {
        return labels.moved(user, place)
    }
    if (changes.any { it.key == null }) {
        return changes.joinToString("; ") { it.text(labels) }
    }

    return when (changes.size) {
        0 -> ""
        1 -> changeSentence(changes[0], user, labels) + placeSuffix
        2 -> {
            val first = changes[0]
            val second = changes[1]
            val firstVerb = first.verb(labels)
            val secondVerb = second.verb(labels)
            if (firstVerb == secondVerb) {
                labels.twoSameVerb(user, firstVerb, first.key.orEmpty(), second.key.orEmpty()) + placeSuffix
            } else {
                labels.twoDifferentVerbs(
                    user,
                    firstVerb,
                    first.key.orEmpty(),
                    secondVerb,
                    second.key.orEmpty(),
                ) + placeSuffix
            }
        }

        else -> labels.updatedTags(user, changes.size.toLong()) + placeSuffix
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
        labels = strings.activityText,
    )

    else -> summary.orEmpty()
}

/** The text an area activity row shows for [this] OpenStreetMap edit. */
internal fun AreaActivityItem.activityText(
    context: ActivityTextContext = ActivityTextContext.Area,
    labels: ActivityTextLabels = defaultActivityTextLabels(),
): String = activityText(
    context = context,
    osmUserName = osmUserName,
    placeName = placeName,
    osmType = osmType,
    osmId = osmId,
    changes = changes,
    isFirstOsmEvent = version == 1L,
    labels = labels,
)

private val AreaActivityChange.isVerification: Boolean
    get() = type in setOf(
        AreaActivityChange.TYPE_TAG_ADDED,
        AreaActivityChange.TYPE_TAG_CHANGED,
    ) && key in VERIFICATION_KEYS

private fun AreaActivityChange.verb(labels: ActivityTextLabels): String = when (type) {
    AreaActivityChange.TYPE_TAG_ADDED -> labels.verbAdded
    AreaActivityChange.TYPE_TAG_REMOVED -> labels.verbRemoved
    else -> labels.verbUpdated
}

private fun AreaActivityChange.text(labels: ActivityTextLabels): String {
    val key = this.key
    val oldValue = this.oldValue
    val newValue = this.newValue
    return when (type) {
        AreaActivityChange.TYPE_TAG_ADDED -> if (key != null && newValue != null) {
            labels.tagAdded(key, newValue)
        } else {
            description
        }

        AreaActivityChange.TYPE_TAG_REMOVED -> if (key != null && oldValue != null) {
            labels.tagRemoved(key, oldValue)
        } else {
            description
        }

        AreaActivityChange.TYPE_TAG_CHANGED -> if (key != null && oldValue != null && newValue != null) {
            labels.tagChanged(key, oldValue, newValue)
        } else {
            description
        }

        AreaActivityChange.TYPE_DELETED -> labels.deletedPlace
        AreaActivityChange.TYPE_RESTORED -> labels.restoredPlace
        AreaActivityChange.TYPE_MOVED -> if (oldValue != null && newValue != null) {
            labels.movedPlace(oldValue, newValue)
        } else {
            description
        }

        else -> description
    }
}

private fun changeSentence(
    change: AreaActivityChange,
    user: String,
    labels: ActivityTextLabels,
): String {
    val key = change.key
    val oldValue = change.oldValue
    val newValue = change.newValue
    return when (change.type) {
        AreaActivityChange.TYPE_TAG_ADDED -> if (key != null && newValue != null) {
            labels.userAddedTag(user, key, newValue)
        } else {
            labels.userDescription(user, change.description)
        }

        AreaActivityChange.TYPE_TAG_REMOVED -> if (key != null && oldValue != null) {
            labels.userRemovedTag(user, key, oldValue)
        } else {
            labels.userDescription(user, change.description)
        }

        AreaActivityChange.TYPE_TAG_CHANGED ->
            if (key != null && oldValue != null && newValue != null) {
                labels.userChangedTag(user, key, oldValue, newValue)
            } else {
                labels.userDescription(user, change.description)
            }

        AreaActivityChange.TYPE_DELETED -> labels.userDeletedPlace(user)
        AreaActivityChange.TYPE_RESTORED -> labels.userRestoredPlace(user)
        AreaActivityChange.TYPE_MOVED -> if (oldValue != null && newValue != null) {
            labels.userMovedPlace(user, oldValue, newValue)
        } else {
            labels.userDescription(user, change.description)
        }

        else -> labels.userDescription(user, change.description)
    }
}
