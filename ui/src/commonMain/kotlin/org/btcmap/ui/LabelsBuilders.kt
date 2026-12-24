package org.btcmap.ui

import org.btcmap.api.ActivityFeedItem
import org.btcmap.feed.feedKey
import org.btcmap.feed.iconGlyph
import org.btcmap.i18n.Strings
import kotlin.time.Clock
import kotlin.time.Instant

/** The shared strings for the area screen, with byte sizes and dates left to the host. */
fun areaStrings(
    strings: Strings,
    formatBytes: (Long) -> String,
    formatDate: (String) -> String = { it },
): AreaStrings = AreaStrings(
    readMore = strings["read_more"],
    collapse = strings["collapse"],
    boostedMerchants = strings["boosted_merchants"],
    events = strings["events"],
    activity = strings["activity_feed_title"],
    activityTime = { date -> relativeTime(strings, date, formatDate) },
    activityShowAll = strings["activity_show_all"],
    activityShowLess = strings["activity_show_less"],
    admins = strings["area_admins"],
    maintenance = strings["area_maintenance"],
    noMaintainersTitle = strings["area_no_maintainers_title"],
    noMaintainersBody = { areaName -> strings.format("area_no_maintainers_body", areaName) },
    claimArea = { areaName -> strings.format("area_claim", areaName) },
    wantToHelp = strings["area_want_to_help"],
    verifiedAt = { date -> strings.format("area_verified_at", date) },
    notVerified = strings["not_verified"],
    seeIssues = strings["area_see_issues"],
    offlineMap = strings["offline_map"],
    offlineDownload = strings["offline_map_download"],
    offlineDownloadAgain = strings["offline_map_download_again"],
    offlineDelete = strings["delete"],
    cancel = strings["cancel"],
    boosted = strings["boosted"],
    boostedUntil = { date -> strings.format("boosted_until_s", date) },
    issues = { shown, total ->
        if (shown < total) {
            strings.format("issues_d_of_d", shown, total)
        } else {
            strings.format("issues_d", total)
        }
    },
    issueDescription = { code -> describeIssue(strings, code) },
    offlineStatusDownloading = { size -> strings.format("offline_map_status_downloading", size) },
    offlineStatusProgress = { percent, size ->
        strings.format("offline_map_status_downloading_progress", percent, size)
    },
    offlineStatusDownloaded = { size, minZoom, maxZoom ->
        strings.format("offline_map_status_downloaded", size, minZoom, maxZoom)
    },
    offlineStyleMismatch = strings["offline_map_style_mismatch"],
    offlineStatusFailed = { message -> strings.format("offline_map_status_failed", message) },
    offlineDialogDescription = { areaName ->
        strings.format("offline_map_description", areaName)
    },
    offlineDialogStyle = { styleName -> strings.format("offline_map_style", styleName) },
    offlineDialogMaxZoom = { zoom -> strings.format("offline_map_max_zoom", zoom) },
    offlineDialogEstimatedSize = { size -> strings.format("offline_map_estimated_size", size) },
    offlineDialogTooLarge = { size -> strings.format("offline_map_too_large", size) },
    offlineDialogEstimateNote = strings["offline_map_estimate_note"],
    formatBytes = formatBytes,
    activityText = activityTextLabels(strings),
)

/** The shared strings for the area issues screen. */
fun areaIssuesLabels(strings: Strings): AreaIssuesLabels = AreaIssuesLabels(
    total = { total -> strings.format("issues_d", total) },
    howToHelp = strings["how_to_help"],
    empty = strings["area_issues_empty"],
    failed = strings["area_issues_failed"],
    retry = strings["retry"],
    issueDescription = { code -> describeIssue(strings, code) },
)

/** The shared strings for the claim-area screen. */
fun areaClaimLabels(strings: Strings): AreaClaimLabels = AreaClaimLabels(
    title = { areaName -> strings.format("claim_area_title", areaName) },
    intro = { areaName -> strings.format("claim_area_intro", areaName) },
    stepSignUpTitle = strings["claim_area_step_sign_up_title"],
    stepSignUpBody = strings["claim_area_step_sign_up_body"],
    signIn = strings["claim_area_sign_in"],
    signedInAs = { username -> strings.format("claim_area_signed_in", username) },
    stepContactTitle = strings["claim_area_step_contact_title"],
    stepContactBody = { areaName -> strings.format("claim_area_step_contact_body", areaName) },
    contactMatrix = strings["claim_area_contact"],
    contactTwitter = strings["claim_area_contact_twitter"],
    contactEmail = strings["claim_area_contact_email"],
    stepAccessTitle = strings["claim_area_step_access_title"],
    stepAccessBody = strings["claim_area_step_access_body"],
)

/** The place-issue description for a data-quality code. */
private fun describeIssue(strings: Strings, code: String): String {
    val (key, arg) = when {
        code == "outdated" -> "issue_outdated" to null
        code == "outdated_soon" -> "issue_outdated_soon" to null
        code == "not_verified" -> "not_verified" to null
        code == "missing_icon" -> "issue_missing_icon" to null
        code.startsWith(INVALID_TAG_VALUE_PREFIX) ->
            "issue_invalid_tag_value" to code.substringAfter(INVALID_TAG_VALUE_PREFIX)

        code.startsWith(MISSPELLED_TAG_NAME_PREFIX) ->
            "issue_misspelled_tag_name" to code.substringAfter(MISSPELLED_TAG_NAME_PREFIX)

        else -> "issue_unknown" to null
    }
    return if (arg != null) strings.format(key, arg) else strings[key]
}

private const val INVALID_TAG_VALUE_PREFIX = "invalid_tag_value:"
private const val MISSPELLED_TAG_NAME_PREFIX = "misspelled_tag_name:"

/** The shared strings for the place sheet and standalone place body. */
fun placeSheetStrings(
    strings: Strings,
    formatDate: (String) -> String = { it },
): PlaceSheetStrings = PlaceSheetStrings(
    directions = strings["directions"],
    openFullScreen = strings["event_open_full_screen"],
    share = strings["share"],
    viewOnBtcmap = strings["view_on_btcmap"],
    viewOnOsm = strings["view_on_osm"],
    editOnOsm = strings["edit_on_osm"],
    notVerified = strings["not_verified"],
    verificationWarningTitle = strings["verification_warning_title"],
    verificationWarningOutdated = strings["verification_warning_outdated"],
    verificationWarningNotVerified = strings["verification_warning_not_verified"],
    ok = strings["ok"],
    companionWarning = { strings.format("companion_warning", it) },
    verify = strings["btn_verify"],
    report = strings["btn_report"],
    boost = strings["boost"],
    commentsTitle = { count -> strings.format("comments_d", count) },
    comment = strings["comment"],
    watch = strings["watch"],
    unwatch = strings["unwatch"],
    addPhoto = strings["add_photo"],
    uploadedBy = { name -> strings.format("uploaded_by", name) },
    deletePhoto = strings["delete_photo"],
    openingHoursClosed = strings["opening_hours_closed"],
    openingHoursOpen24_7 = strings["opening_hours_open_24_7"],
    commentsTab = strings["comments"],
    activityTab = strings["activity_feed_title"],
    activityTitle = { count -> strings.format("activity_d", count) },
    commentsEmpty = strings["no_comments_yet"],
    activityEmpty = strings["no_activity_yet"],
    activityError = strings.format(
        "failed_to_load_tap_to_retry",
        strings["failed_to_load"],
        strings["tap_to_retry"],
    ),
    activityTime = { date -> relativeTime(strings, date, formatDate) },
    boostLabel = { days -> strings.plural("activity_boosted_for_days", days.toInt()) },
    activityText = activityTextLabels(strings),
)

/** Builds the activity-sentence labels from the shared string catalog. */
fun activityTextLabels(strings: Strings): ActivityTextLabels = ActivityTextLabels(
    someone = strings["activity_text_someone"],
    unknownPlace = strings["activity_text_unknown_place"],
    forPlace = { place -> strings.format("activity_text_for_place", place) },
    added = { user, place -> strings.format("activity_text_added", user, place) },
    verified = { user, place -> strings.format("activity_text_verified", user, place) },
    moved = { user, place -> strings.format("activity_text_moved", user, place) },
    updatedTags = { user, count -> strings.format("activity_text_updated_tags", user, count) },
    userAddedTag = { user, key, value ->
        strings.format("activity_text_user_added_tag", user, key, value)
    },
    userRemovedTag = { user, key, oldValue ->
        strings.format("activity_text_user_removed_tag", user, key, oldValue)
    },
    userChangedTag = { user, key, oldValue, newValue ->
        strings.format("activity_text_user_changed_tag", user, key, oldValue, newValue)
    },
    userDeletedPlace = { user -> strings.format("activity_text_user_deleted_place", user) },
    userRestoredPlace = { user -> strings.format("activity_text_user_restored_place", user) },
    userMovedPlace = { user, oldValue, newValue ->
        strings.format("activity_text_user_moved_place", user, oldValue, newValue)
    },
    userDescription = { user, description ->
        strings.format("activity_text_user_description", user, description)
    },
    tagAdded = { key, value -> strings.format("activity_text_tag_added", key, value) },
    tagRemoved = { key, oldValue -> strings.format("activity_text_tag_removed", key, oldValue) },
    tagChanged = { key, oldValue, newValue ->
        strings.format("activity_text_tag_changed", key, oldValue, newValue)
    },
    deletedPlace = strings["activity_text_deleted_place"],
    restoredPlace = strings["activity_text_restored_place"],
    movedPlace = { oldValue, newValue ->
        strings.format("activity_text_moved_place", oldValue, newValue)
    },
    verbAdded = strings["activity_text_verb_added"],
    verbRemoved = strings["activity_text_verb_removed"],
    verbUpdated = strings["activity_text_verb_updated"],
    twoSameVerb = { user, verb, firstKey, secondKey ->
        strings.format("activity_text_two_same_verb", user, verb, firstKey, secondKey)
    },
    twoDifferentVerbs = { user, firstVerb, firstKey, secondVerb, secondKey ->
        strings.format("activity_text_two_different_verbs", user, firstVerb, firstKey, secondVerb, secondKey)
    },
)

/**
 * One rendered activity feed row: the icon and key come from `:shared`, the
 * subtitle and relative date are resolved here from [strings]. [formatDate] is
 * the host's medium date format, used once a row is older than a week.
 */
fun activityFeedRow(
    strings: Strings,
    item: ActivityFeedItem,
    formatDate: (String) -> String,
): ActivityFeedRow {
    val subtitle = when (item.type) {
        ActivityFeedItem.TYPE_PLACE_BOOSTED -> item.durationDays
            ?.let { strings.plural("activity_boosted_for_days", it.toInt()) }
            .orEmpty()

        ActivityFeedItem.TYPE_PLACE_COMMENTED -> item.comment.orEmpty()
        ActivityFeedItem.TYPE_PLACE_ADDED -> item.byUser(strings, "activity_added_by")
        ActivityFeedItem.TYPE_PLACE_UPDATED -> item.byUser(strings, "activity_updated_by")
        ActivityFeedItem.TYPE_PLACE_DELETED -> item.byUser(strings, "activity_deleted_by")
        else -> item.byUser(strings, "activity_by_user")
    }

    return ActivityFeedRow(
        key = item.feedKey(),
        icon = item.iconGlyph(),
        placeName = item.placeName.orEmpty(),
        subtitle = subtitle,
        date = relativeTime(strings, item.date, formatDate),
    )
}

private fun ActivityFeedItem.byUser(strings: Strings, key: String): String =
    osmUserName?.let { strings.format(key, it) }.orEmpty()

internal fun relativeTime(strings: Strings, dateString: String, formatDate: (String) -> String): String {
    val date = try {
        Instant.parse(dateString)
    } catch (_: Exception) {
        return dateString
    }
    val diff = Clock.System.now() - date
    val minutes = diff.inWholeMinutes
    val hours = diff.inWholeHours
    val days = diff.inWholeDays
    return when {
        minutes < 1 -> strings["activity_just_now"]
        minutes < 60 -> strings.plural("activity_minutes_ago", minutes.toInt())
        hours < 24 -> strings.plural("activity_hours_ago", hours.toInt())
        days < 7 -> strings.plural("activity_days_ago", days.toInt())
        else -> formatDate(dateString)
    }
}

/** Builds the infrastructure dashboard labels from the shared string catalog. */
fun infraDashboardStrings(strings: Strings): InfraDashboardStrings = InfraDashboardStrings(
    retry = strings["retry"],
    website = strings["infra_website"],
    webApp = strings["infra_web_app"],
    desktop = strings["infra_desktop"],
    android = strings["infra_android"],
    ios = strings["infra_ios"],
    otherApps = strings["infra_other_apps"],
    uniqueIps24h = strings["infra_unique_ips_24h"],
    otherHumans = strings["infra_other_humans"],
    bots = strings["infra_bots"],
    scripts = strings["infra_scripts"],
    places = strings["infra_places"],
    addedWindow = strings["infra_added_window"],
    updatedWindow = strings["infra_updated_window"],
    deletedWindow = strings["infra_deleted_window"],
    events = strings["events"],
    createdWindow = strings["infra_created_window"],
    pendingApproval = strings["infra_pending_approval"],
    imports = strings["infra_imports"],
    origins = strings["infra_origins"],
    none = strings["infra_none"],
    totalWindow = strings["infra_total_window"],
    pendingWindow = strings["infra_pending_window"],
    revokedWindow = strings["infra_revoked_window"],
    requestLogs = strings["infra_request_logs"],
    logFileSize = strings["infra_log_file_size"],
    requestsWindow = strings["infra_requests_window"],
    apiCalls24h = strings["infra_api_calls_24h"],
    rpcTop10 = strings["infra_rpc_top_10"],
    restTop10 = strings["infra_rest_top_10"],
    topUsers24h = strings["infra_top_users_24h"],
    users = strings["infra_users"],
    lightningNode = strings["infra_lightning_node"],
    status = strings["infra_status"],
    unavailable = strings["infra_unavailable"],
    onchainTotal = strings["infra_onchain_total"],
    confirmed = strings["infra_confirmed"],
    unconfirmed = strings["infra_unconfirmed"],
    inboundLiquidity = strings["infra_inbound_liquidity"],
    pendingInbound = strings["infra_pending_inbound"],
    outboundLiquidity = strings["infra_outbound_liquidity"],
    pendingOutbound = strings["infra_pending_outbound"],
    totalBalance = strings["infra_total_balance"],
    overpassSync = strings["infra_overpass_sync"],
    runs = strings["infra_runs"],
    successRate = strings["infra_success_rate"],
    osmReplication = strings["infra_osm_replication"],
    tip = strings["infra_tip"],
    feed = strings["infra_feed"],
    sequence = strings["infra_sequence"],
    stateTime = strings["infra_state_time"],
    updated = strings["infra_updated"],
    wallets = strings["infra_wallets"],
    cached = strings["infra_cached"],
    failed = { reason -> strings.format("infra_failed", reason) },
    unknown = strings["infra_unknown"],
    loadFailed = strings["failed_to_load"],
)

/** A translated display name for a stored area type, or its capitalized id. */
fun localizedAreaTypeName(type: String, strings: Strings = Strings.current()): String = when (type) {
    "community" -> strings["area_type_community"]
    "country" -> strings["area_type_country"]
    "city" -> strings["area_type_city"]
    else -> type.replaceFirstChar { it.uppercase() }
}
