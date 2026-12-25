package org.btcmap.ui

/**
 * The strings the place sheet needs, resolved by the host so `:ui` stays
 * resource-free.
 */
data class PlaceSheetStrings(
    val directions: String,
    val openFullScreen: String,
    val share: String,
    val viewOnBtcmap: String,
    val viewOnOsm: String,
    val editOnOsm: String,
    val notVerified: String,
    val verificationWarningTitle: String,
    val verificationWarningOutdated: String,
    val verificationWarningNotVerified: String,
    val ok: String,
    val companionWarning: (String) -> String,
    val verify: String,
    val report: String,
    val boost: String,
    val commentsTitle: (Long) -> String,
    val comment: String,
    val save: String,
    val saved: String,
    val removeSaved: String,
    val close: String,
    val moreActions: String,
    val collapse: String,
    val lastVerified: (String) -> String,
    val addPhoto: String,
    val uploadedBy: (String) -> String,
    val deletePhoto: String,
    val openingHoursClosed: String,
    val openingHoursOpen24_7: String,
    /** The standalone place screen's comments tab. */
    val commentsTab: String,
    /** The standalone place screen's activity tab. */
    val activityTab: String,
    val activityTitle: (Long) -> String,
    val commentsEmpty: String,
    val activityEmpty: String,
    val activityError: String,
    val activityTime: (date: String) -> String,
    val boostLabel: (days: Long) -> String,
    val activityText: ActivityTextLabels = defaultActivityTextLabels(),
)
