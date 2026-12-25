package org.btcmap.ui

import org.btcmap.boost.BoostPlan
import org.btcmap.db.table.event.DEFAULT_TYPE
import org.btcmap.db.table.event.TYPE_CONFERENCE
import org.btcmap.db.table.event.TYPE_MEETUP
import org.btcmap.dbstats.DbStatsLabels
import org.btcmap.i18n.Strings
import org.btcmap.imagestats.ImageStatsLabels
import org.btcmap.place.ReportType
import org.btcmap.settings.MapColor
import org.btcmap.settings.MapStyle
import org.btcmap.sync.SyncState
import org.btcmap.ui.map.AddLocationLabels
import org.btcmap.ui.map.MapContextMenuLabels

/**
 * Builds the shared [AppLabels] from the cross-platform [strings], so the Android
 * and desktop hosts render identical text. Only true formatting (byte sizes,
 * distances, dates) is delegated back to the host, since the two platforms
 * format those differently.
 */
fun appLabels(
    strings: Strings,
    currentStyle: MapStyle,
    formatNumber: (value: Double, maximumFractionDigits: Int) -> String,
    formatBytes: (Long) -> String,
    formatFeedDate: (String) -> String,
): AppLabels = AppLabels(
    back = strings["navigate_up"],
    moreActions = strings["more_actions"],
    eventReviewTitle = strings["event_review_title"],
    eventReview = EventReviewLabels(
        back = strings["navigate_up"],
        empty = strings["event_review_empty"],
        failed = strings["event_review_failed"],
        retry = strings["retry"],
        approve = strings["event_review_approve"],
        reject = strings["event_review_reject"],
        actionFailed = strings["event_review_action_failed"],
        dateRange = { date, start, end ->
            strings.format("event_date_time_range", date, start, end)
        },
        submittedBy = { name -> strings.format("event_submitted_by", name) },
        typeName = { type -> eventTypeName(strings, type) },
    ),
    infraTitle = strings["infra_dashboard"],
    refresh = strings["refresh"],
    infraRefreshIntervalName = { interval ->
        strings[when (interval) {
            InfraRefreshInterval.Off -> "infra_refresh_off"
            InfraRefreshInterval.TenSeconds -> "infra_refresh_10_seconds"
            InfraRefreshInterval.ThirtySeconds -> "infra_refresh_30_seconds"
            InfraRefreshInterval.OneMinute -> "infra_refresh_minute"
        }]
    },
    boostTitle = strings["boost_merchant"],
    boost = BoostScreenLabels(
        active = strings["your_boost_is_active"],
        backToMap = strings["back_to_map"],
        planLabel = { strings[it.labelKey()] },
        description = strings["boost_description"],
        durationTitle = strings["boost_duration"],
        continueLabel = strings["btn_continue"],
        invoice = invoiceLabels(strings),
    ),
    boostPaymentRequest = strings["btc_map_boost_payment_request"],
    addCommentTitle = strings["add_comment"],
    addComment = CommentScreenLabels(
        posted = strings["your_comment_has_been_posted"],
        backToMap = strings["back_to_map"],
        form = AddCommentLabels(
            disclosure = strings["add_element_comment_disclosure"],
            currentFee = strings["current_fee"],
            comment = strings["comment"],
            placeholder = strings["comment_placeholder"],
            anonymous = strings["comment_anonymous"],
            anonymousDescription = strings["comment_anonymous_description"],
            continueLabel = strings["btn_continue"],
            emptyComment = strings["comment_cannot_be_empty"],
            failedToLoad = strings["failed_to_load"],
            tapToRetry = strings["tap_to_retry"],
        ),
        invoice = invoiceLabels(strings),
    ),
    commentPaymentRequest = strings["btc_map_comment_payment_request"],
    eventScreen = EventScreenLabels(
        dateRange = { date, start, end ->
            strings.format("event_date_time_range", date, start, end)
        },
        zoomIn = strings["zoom_in"],
        zoomOut = strings["zoom_out"],
        directions = strings["directions"],
        edit = strings["edit_event"],
        openFullScreen = strings["event_open_full_screen"],
        submittedBy = { name -> strings.format("event_submitted_by", name) },
        typeName = { type -> eventTypeName(strings, type) },
        addToCalendar = strings["event_add_to_calendar"],
        delete = strings["delete"],
        deleteConfirmTitle = strings["event_delete_confirm_title"],
        deleteConfirmMessage = strings["event_delete_confirm_message"],
        deleteFailed = strings["event_delete_failed"],
        cancel = strings["cancel"],
    ),
    directions = strings["directions"],
    addPlace = AddPlaceLabels(
        title = strings["add_place_title"],
        back = strings["navigate_up"],
        name = strings["name"],
        namePlaceholder = strings["name_placeholder"],
        category = strings["category"],
        categoryPlaceholder = strings["category_placeholder"],
        address = strings["address"],
        addressPlaceholder = strings["address_placeholder"],
        website = strings["website_optional"],
        websitePlaceholder = strings["website_placeholder"],
        description = strings["description_optional"],
        descriptionPlaceholder = strings["description_placeholder"],
        verificationNote = strings["add_place_verification_note"],
        dragMap = strings["add_location_drag_to_adjust"],
        zoomIn = strings["zoom_in"],
        zoomOut = strings["zoom_out"],
        required = strings["field_required"],
        submit = strings["submit_place"],
        submitted = strings["place_submitted"],
        submittedMessage = strings["add_place_submitted_message"],
        backToMap = strings["back_to_map"],
        error = errorDialogLabels(strings),
    ),
    addEvent = addEventLabels(strings),
    editEvent = addEventLabels(strings).copy(
        title = strings["edit_event"],
        submit = strings["save"],
        submitted = strings["event_updated"],
    ),
    addNote = AddNoteLabels(
        title = strings["add_note_title"],
        back = strings["navigate_up"],
        text = strings["note_text"],
        textPlaceholder = strings["note_text_placeholder"],
        icon = strings["note_icon"],
        iconSearchHint = strings["note_icon_search"],
        private = strings["note_private"],
        public = strings["note_public"],
        privateDescription = strings["note_private_description"],
        publicDescription = strings["note_public_description"],
        dragMap = strings["add_location_drag_to_adjust"],
        required = strings["field_required"],
        submit = strings["submit_note"],
        submitted = strings["note_submitted"],
        backToMap = strings["back_to_map"],
        error = errorDialogLabels(strings),
    ),
    report = ReportPlaceLabels(
        intro = strings["verify_or_report_description"],
        reasonLabel = { strings[it.labelKey()] },
        reasonDescription = { strings[it.descriptionKey()] },
        noteHint = strings["report_comment_optional"],
        addPhoto = { _, _ -> strings["add_photo"] },
        removePhoto = strings["delete"],
        submit = strings["btn_submit"],
        submitted = strings["report_submitted"],
        backToMap = strings["back_to_map"],
    ),
    colorsTitle = strings["customize_colors"],
    colors = ColorsPageLabels(
        colorTitle = { strings[it.titleKey()] },
        red = strings["color_picker_red"],
        green = strings["color_picker_green"],
        blue = strings["color_picker_blue"],
        alpha = strings["color_picker_alpha"],
        ok = strings["ok"],
        reset = strings["reset"],
        cancel = strings["cancel"],
    ),
    dbStatsTitle = strings["database_stats"],
    dbStats = DbStatsPageLabels(
        dbStats = DbStatsLabels(
            database = strings["db_stats_database"],
            file = strings["db_stats_file_name"],
            version = strings["db_stats_version"],
            size = strings["db_stats_size"],
            tables = strings["db_stats_tables"],
            visibleRows = strings["db_stats_visible_rows"],
            deletedRows = strings["db_stats_deleted_rows"],
            futureRows = strings["db_stats_future_rows"],
            rows = strings["db_stats_rows"],
            newestUpdate = strings["db_stats_max_updated_at"],
        ),
        sync = strings["db_stats_sync"],
        source = strings["db_stats_sync_source"],
        state = strings["db_stats_sync_state"],
        lastSync = strings["db_stats_last_sync"],
        syncNow = strings["sync"],
        syncStateLabel = { strings[it.labelKey()] },
        duration = SyncDurationLabels(
            milliseconds = { strings.format("db_stats_duration_millis", it) },
            seconds = { strings.format("db_stats_duration_seconds", it) },
            minutesSeconds = { minutes, seconds ->
                strings.format("db_stats_duration_minutes_seconds", minutes, seconds)
            },
        ),
    ),
    imageStatsTitle = strings["image_stats"],
    imageStats = ImageStatsLabels(
        memoryCache = strings["image_stats_memory_cache"],
        diskCache = strings["image_stats_disk_cache"],
        loads = strings["image_stats_loads"],
        entries = strings["image_stats_entries"],
        size = strings["image_stats_size"],
        location = strings["image_stats_location"],
        requests = strings["image_stats_requests"],
        memoryHits = strings["image_stats_memory_hits"],
        diskHits = strings["image_stats_disk_hits"],
        networkLoads = strings["image_stats_network_loads"],
        cacheHitRate = strings["image_stats_cache_hit_rate"],
        errors = strings["image_stats_errors"],
        cancels = strings["image_stats_cancels"],
        averageLoad = strings["image_stats_average_load"],
        percent = { strings.format("image_stats_percent", it) },
        millis = { strings.format("image_stats_millis", it) },
        sizeOf = { used, max ->
            strings.format("image_stats_size_of", formatBytes(used), formatBytes(max))
        },
    ),
    ok = strings["ok"],
    noteSheet = NoteSheetLabels(
        title = strings["note_text"],
        public = strings["note_public"],
        private = strings["note_private"],
        created = { date -> strings.format("note_created", date) },
        edit = strings["note_edit"],
        editTitle = strings["note_edit_title"],
        editFailed = strings["note_edit_failed"],
        save = strings["save"],
        changeIcon = strings["note_change_icon"],
        iconSearchHint = strings["note_icon_search"],
        iconFailed = strings["note_icon_failed"],
        delete = strings["delete"],
        deleteConfirmTitle = strings["note_delete_confirm_title"],
        deleteConfirmMessage = strings["note_delete_confirm_message"],
        deleteFailed = strings["note_delete_failed"],
        cancel = strings["cancel"],
    ),
    poiSheet = PoiSheetLabels(
        copied = strings["copied_to_clipboard"],
        addAsMerchant = strings["add_as_bitcoin_merchant"],
        addAsNote = strings["add_as_note"],
        viewOnOsm = strings["view_on_osm"],
        editOnOsm = strings["edit_on_osm"],
    ),
    area = areaStrings(strings, formatBytes, formatFeedDate),
    areaClaimTitle = { areaName -> strings.format("claim_area_title", areaName) },
    areaClaim = areaClaimLabels(strings),
    areaIssuesTitle = { areaName -> strings.format("area_issues_title", areaName) },
    areaIssues = areaIssuesLabels(strings),
    offlineStyleName = strings[currentStyle.styleNameKey()],
    save = strings["save"],
    offlineDeleteTitle = strings["offline_map_delete_title"],
    offlineDeleteMessage = strings["offline_map_delete_message"],
    errorTitle = strings["error"],
    errorMessage = strings["error"],
    settingsTitle = strings["settings"],
    settings = SettingsPageLabels(
        account = strings["not_logged_in"],
        logIn = strings["create_account"],
        loggedInAs = { strings.format("logged_in_as", it) },
        openProfile = strings["click_to_see_your_profile"],
        mapStyle = strings["map_style"],
        mapStyleValue = { strings[it.styleNameKey()] },
        customizeColors = strings["customize_colors"],
        customizeColorsSecondary = strings["customize_colors_secondary"],
        verifiedFilter = strings["verified_filter"],
        verifiedFilterValue = { strings[it.verifiedFilterKey()] },
        verifiedFilterYears = listOf(1, 2, 3),
        showAttribution = strings["show_attribution"],
        showAttributionSecondary = strings["show_attribution_secondary"],
        mapRotation = strings["map_rotation"],
        mapRotationSecondary = strings["map_rotation_secondary"],
        mapTilt = strings["map_tilt"],
        mapTiltSecondary = strings["map_tilt_secondary"],
        globeMode = strings["globe_mode"],
        globeModeSecondary = strings["globe_mode_secondary"],
        dbStats = strings["database_stats"],
        dbStatsSecondary = strings["database_stats_secondary"],
        imageStats = strings["image_stats"],
        imageStatsSecondary = strings["image_stats_secondary"],
        manageUsers = strings["manage_users"],
        manageUsersSecondary = strings["manage_users_secondary"],
        manageAreas = strings["manage_areas"],
        manageAreasSecondary = strings["manage_areas_secondary"],
        manageComments = strings["manage_comments"],
        manageCommentsSecondary = strings["manage_comments_secondary"],
        managePlaceImages = strings["manage_place_images"],
        managePlaceImagesSecondary = strings["manage_place_images_secondary"],
        manageSubmissions = strings["manage_submissions"],
        manageSubmissionsSecondary = strings["manage_submissions_secondary"],
        sectionMap = strings["settings_section_map"],
        sectionData = strings["settings_section_data"],
        sectionAdmin = strings["settings_section_admin"],
        sectionGeneral = strings["settings_section_general"],
        language = strings["language"],
        languageDialogTitle = strings["language"],
        languageSystemDefault = strings["language_system_default"],
        mapStyleDialogTitle = strings["map_style"],
        verifiedFilterDialogTitle = strings["verified_filter"],
        close = strings["close"],
        sectionAbout = strings["settings_section_about"],
        version = strings["version"],
        checkForUpdates = strings["check_for_updates"],
    ),
    manageUsersTitle = strings["manage_users"],
    manageUsers = ManageUsersLabels(
        search = strings["manage_users_search"],
        clear = strings["manage_users_clear"],
        prompt = strings["manage_users_prompt"],
        noMatches = strings["manage_users_no_matches"],
        failed = strings["manage_users_failed"],
        retry = strings["retry"],
        created = { strings.format("manage_users_created", formatFeedDate(it)) },
    ),
    manageAreasTitle = strings["manage_areas"],
    manageAreas = ManageAreasLabels(
        search = strings["manage_areas_search"],
        clear = strings["manage_areas_clear"],
        empty = strings["manage_areas_empty"],
        noMatches = strings["manage_areas_no_matches"],
        failed = strings["manage_areas_failed"],
        retry = strings["retry"],
        notVerified = strings["not_verified"],
        earth = strings["earth"],
        areaTypeName = { type -> localizedAreaTypeName(type, strings) },
    ),
    manageCommentsTitle = strings["manage_comments"],
    manageComments = ManageCommentsLabels(
        empty = strings["manage_comments_empty"],
        failed = strings["manage_comments_failed"],
        retry = strings["retry"],
        unknownPlace = { strings.format("manage_comments_unknown_place", it) },
        date = formatFeedDate,
        deleted = strings["manage_comments_deleted"],
        restore = strings["manage_comments_restore"],
        restoreFailed = strings["manage_comments_restore_failed"],
        loadMore = strings["manage_comments_load_more"],
        loadMoreFailed = strings["manage_comments_load_more_failed"],
        delete = DeleteActionLabels(
            delete = strings["delete"],
            title = strings["manage_comments_delete_title"],
            message = strings["manage_comments_delete_message"],
            failed = strings["manage_comments_delete_failed"],
            cancel = strings["cancel"],
        ),
    ),
    managePlaceImagesTitle = strings["manage_place_images"],
    managePlaceImages = ManagePlaceImagesLabels(
        empty = strings["manage_place_images_empty"],
        failed = strings["manage_place_images_failed"],
        retry = strings["retry"],
        unknownPlace = { strings.format("manage_place_images_unknown_place", it) },
        unknownUploader = strings["manage_place_images_unknown_uploader"],
        by = { strings.format("manage_place_images_by", it) },
        date = formatFeedDate,
        fullscreen = strings["manage_place_images_fullscreen"],
        delete = DeleteActionLabels(
            delete = strings["delete"],
            title = strings["manage_place_images_delete_title"],
            message = strings["manage_place_images_delete_message"],
            failed = strings["manage_place_images_delete_failed"],
            cancel = strings["cancel"],
        ),
    ),
    manageSubmissionsTitle = strings["manage_submissions"],
    manageSubmissions = ManageSubmissionsLabels(
        empty = strings["manage_submissions_empty"],
        failed = strings["manage_submissions_failed"],
        retry = strings["retry"],
        date = formatFeedDate,
        viewTicket = strings["my_submissions_view_ticket"],
        filterTitle = strings["manage_submissions_filter_title"],
        filterDate = strings["manage_submissions_filter_date"],
        filterArea = strings["manage_submissions_filter_area"],
        filterOrigin = strings["manage_submissions_filter_origin"],
        filterOff = strings["manage_submissions_filter_off"],
        filterOneDay = strings["manage_submissions_filter_one_day"],
        filterSevenDays = strings["manage_submissions_filter_seven_days"],
        filterThirtyDays = strings["manage_submissions_filter_thirty_days"],
        filterClear = strings["manage_submissions_filter_clear"],
        filterDone = strings["manage_submissions_filter_done"],
        areaSearch = strings["manage_areas_search"],
        areaNoMatches = strings["manage_areas_no_matches"],
        add = strings["add"],
        removeArea = { strings.format("manage_submissions_filter_remove_area", it) },
        earth = strings["earth"],
    ),
    editRoles = strings["edit_roles"],
    roleName = { role -> strings[roleNameKey(role)] },
    editGeofence = strings["edit_geofence"],
    geofenceSearch = strings["geofence_search"],
    geofenceNoMatches = strings["geofence_no_matches"],
    editArea = strings["edit_area"],
    areaTypeName = { type -> localizedAreaTypeName(type, strings) },
    verifyArea = strings["btn_verify"],
    editName = strings["edit_name"],
    nameField = strings["name"],
    editDescription = strings["edit_description"],
    descriptionField = strings["description"],
    cancel = strings["cancel"],
    profileTitle = strings["profile"],
    uploadedImagesTitle = strings["uploaded_images"],
    myEventsTitle = strings["my_events"],
    mySubmissionsTitle = strings["my_submissions"],
    myNotesTitle = strings["my_notes"],
    myCommentsTitle = strings["my_comments"],
    savedPlacesTitle = strings["saved_places"],
    savedAreasTitle = strings["saved_areas"],
    userProfile = UserProfileLabels(
        username = strings["username"],
        password = strings["password"],
        savedPlaces = strings["saved_places"],
        savedAreas = strings["saved_areas"],
        logOut = strings["logout"],
        editUsername = strings["change_username"],
        editPassword = strings["change_password"],
        uploadedImages = strings["uploaded_images"],
        myEvents = strings["my_events"],
        mySubmissions = strings["my_submissions"],
        myNotes = strings["my_notes"],
        myComments = strings["my_comments"],
        profilePhoto = strings["profile_photo"],
        deletePhoto = strings["delete_photo"],
        editDisplayName = strings["change_display_name"],
        displayName = strings["display_name"],
        openStreetMap = strings["openstreetmap"],
        linkOpenStreetMap = strings["link_openstreetmap"],
        osmNotLinked = strings["osm_not_linked"],
        osmLinked = strings["osm_linked"],
        osmLinkedAs = { username -> strings.format("osm_linked_as", username) },
    ),
    profileForm = ProfileFormLabels(
        passwordMask = strings["password_mask"],
        required = strings["field_required"],
        changeUsernameTitle = strings["change_username"],
        changePasswordTitle = strings["change_password"],
        username = strings["username"],
        currentPassword = strings["current_password"],
        newPassword = strings["new_password"],
        confirmPassword = strings["confirm_password"],
        passwordsDoNotMatch = strings["passwords_do_not_match"],
        passwordTooShort = { strings.format("password_min_length", it) },
        save = strings["save"],
        cancel = strings["cancel"],
        usernameChanged = strings["username_changed"],
        passwordChanged = strings["password_changed"],
        changePhotoTitle = strings["profile_photo"],
        addPhoto = strings["add_photo"],
        changePhoto = strings["change_photo"],
        removePhoto = strings["delete_photo"],
        photoChanged = strings["photo_updated"],
        photoRemoved = strings["photo_removed"],
        cropPhotoTitle = strings["crop_photo"],
        cropPhotoHint = strings["crop_photo_hint"],
        cropPhotoFailed = strings["crop_photo_failed"],
        zoom = strings["zoom"],
        zoomIn = strings["zoom_in"],
        zoomOut = strings["zoom_out"],
        displayName = strings["display_name"],
        changeDisplayNameTitle = strings["change_display_name"],
        displayNameHint = strings["display_name_hint"],
        displayNameChanged = strings["display_name_changed"],
    ),
    uploadedImages = UploadedImagesLabels(
        empty = strings["uploaded_images_empty"],
        delete = strings["delete"],
        failed = strings["uploaded_images_failed"],
        retry = strings["retry"],
        unknownPlace = { strings.format("uploaded_images_place", it) },
    ),
    myEvents = MyEventsLabels(
        empty = strings["my_events_empty"],
        failed = strings["my_events_failed"],
        retry = strings["retry"],
        statusPending = strings["event_status_pending"],
        statusLive = strings["event_status_live"],
        statusRejected = strings["event_status_rejected"],
        duplicate = strings["event_duplicate"],
        edit = strings["edit_event"],
        delete = strings["delete"],
        deleteConfirmTitle = strings["event_delete_confirm_title"],
        deleteConfirmMessage = strings["event_delete_confirm_message"],
        deleteFailed = strings["event_delete_failed"],
        cancel = strings["cancel"],
        moreActions = strings["more_actions"],
        upcoming = strings["my_events_upcoming"],
        past = strings["my_events_past"],
        dateRange = { date, start, end ->
            strings.format("event_date_time_range", date, start, end)
        },
    ),
    mySubmissions = MySubmissionsLabels(
        empty = strings["my_submissions_empty"],
        failed = strings["my_submissions_failed"],
        retry = strings["retry"],
        statusPending = strings["my_submissions_status_pending"],
        statusClosed = strings["my_submissions_status_closed"],
        statusRevoked = strings["my_submissions_status_revoked"],
        date = formatFeedDate,
        viewTicket = strings["my_submissions_view_ticket"],
        moreActions = strings["more_actions"],
    ),
    myNotes = MyNotesLabels(
        empty = strings["my_notes_empty"],
        failed = strings["my_notes_failed"],
        retry = strings["retry"],
        public = strings["note_public"],
        private = strings["note_private"],
        delete = strings["delete"],
        actionFailed = strings["my_notes_action_failed"],
        openOnMap = strings["note_show_on_map"],
    ),
    myComments = MyCommentsLabels(
        empty = strings["my_comments_empty"],
        failed = strings["my_comments_failed"],
        retry = strings["retry"],
        unknownPlace = { strings.format("my_comments_unknown_place", it) },
        date = formatFeedDate,
        public = strings["comment_public"],
        anonymous = strings["comment_anonymous"],
        deleted = strings["my_comments_deleted"],
        restore = strings["my_comments_restore"],
        restoreFailed = strings["my_comments_restore_failed"],
        actionFailed = strings["my_comments_action_failed"],
        delete = DeleteActionLabels(
            delete = strings["delete"],
            title = strings["my_comments_delete_title"],
            message = strings["my_comments_delete_message"],
            failed = strings["my_comments_delete_failed"],
            cancel = strings["cancel"],
        ),
    ),
    savedPlaces = SavedItemsLabels(
        empty = strings["no_saved_places"],
        delete = strings["delete"],
    ),
    savedAreas = SavedItemsLabels(
        empty = strings["no_saved_areas"],
        delete = strings["delete"],
    ),
    account = AccountLabels(
        username = strings["username"],
        password = strings["password"],
        confirmPassword = strings["confirm_password"],
        required = strings["field_required"],
        usernameInvalidCharacters = strings["username_invalid_characters"],
        passwordTooShort = { strings.format("password_min_length", it) },
        passwordsDoNotMatch = strings["passwords_do_not_match"],
        signIn = strings["login"],
        createAccount = strings["sign_up"],
        alreadyHaveAccount = strings["log_in_with_existing_account"],
        createAnAccount = strings["i_don_t_have_an_account"],
        createAccountHeading = strings["create_btc_map_account"],
        accountCreated = strings["account_created_sign_in_failed"],
        showPassword = strings["show_password"],
        hidePassword = strings["hide_password"],
        signInSubtitle = strings["sign_in_subtitle"],
        failedToSignIn = strings["failed_to_sign_in"],
        failedToCreateAccount = strings["failed_to_create_new_account"],
        networkError = strings["could_not_reach_server"],
        signInWithOsm = strings["sign_in_with_osm"],
    ),
    placeStrings = placeSheetStrings(strings, formatFeedDate),
    mapMenu = MapMenuLabels(
        saved = strings["map_saved"],
        profile = strings["map_profile"],
        add = strings["add"],
        heading = strings["map_add_heading"],
        placeHint = strings["map_add_place_hint"],
        eventHint = strings["map_add_event_hint"],
        noteHint = strings["map_add_note_hint"],
        close = strings["close"],
        filters = strings["map_filters"],
        places = strings["map_merchants"],
        events = strings["events"],
        exchanges = strings["map_exchanges"],
        notes = strings["map_notes"],
    ),
    addLocation = AddLocationLabels(
        addPlace = strings["add_place_title"],
        addEvent = strings["add_event"],
        addNote = strings["add_note"],
    ),
    mapLocationError = LocationErrorLabels(
        title = strings["map_location_error_title"],
        ok = strings["ok"],
        denied = strings["map_location_error_denied"],
        disabled = strings["map_location_error_disabled"],
        serviceUnavailable = strings["map_location_error_unavailable"],
        unsupported = strings["map_location_error_unsupported"],
        noFix = strings["map_location_error_no_fix"],
        reasons = strings["map_location_error_reasons"],
        other = { detail -> strings.format("map_location_error_other", detail) },
    ),
    mapContextMenu = MapContextMenuLabels(
        copyCoordinates = strings["copy_coordinates"],
    ),
    searchHint = strings["search_hint"],
    mapControls = MapControlLabels(
        showLocation = strings["map_show_location"],
        clearSearch = strings["map_clear_search"],
        cancelSearch = strings["map_cancel_search"],
        upcomingEvents = { strings.plural("map_upcoming_events", it) },
        close = strings["close"],
        settings = strings["settings"],
        add = strings["map_add_heading"],
        update = strings["update_available"],
        syncing = strings["db_stats_sync_state_syncing_data"],
    ),
    searchNoResults = strings["no_results"],
    searchOpenStreetMap = strings["search_openstreetmap"],
    osmAttribution = strings["osm_attribution"],
    formatDistance = { meters ->
        // Beyond 10 km the fraction is noise.
        val number = if (meters < 1_000) {
            formatNumber(meters, if (meters > 10_000) 0 else 1)
        } else {
            formatNumber(meters / 1_000, if (meters > 10_000) 0 else 1)
        }
        if (meters < 1_000) strings.format("s_m", number) else strings.format("s_km", number)
    },
)

/** The Lightning invoice strings shared by the boost and comment screens. */
private fun invoiceLabels(strings: Strings): InvoicePaymentSectionLabels =
    InvoicePaymentSectionLabels(
        invoice = InvoicePaymentLabels(
            qrDescription = strings["qr_code"],
            pay = strings["pay"],
            copy = strings["copy"],
            startOver = strings["start_over"],
        ),
        discardMessage = strings["discard_invoice_confirmation"],
        discard = strings["start_over"],
        cancel = strings["cancel"],
    )

/** The strings shared by every failure dialog. */
private fun errorDialogLabels(strings: Strings): ErrorDialogLabels =
    ErrorDialogLabels(title = strings["error"], ok = strings["ok"])

/**
 * The add-event form's strings. The same form edits an existing event, so the
 * edit screen reuses them with its own title, save action and confirmation.
 */
private fun addEventLabels(strings: Strings): AddEventLabels =
    AddEventLabels(
        title = strings["add_event_title"],
        back = strings["navigate_up"],
        name = strings["event_name"],
        namePlaceholder = strings["event_name_placeholder"],
        osmId = strings["event_place_name"],
        osmIdPlaceholder = strings["event_osm_id_placeholder"],
        osmIdInvalid = strings["event_osm_id_invalid"],
        website = strings["event_website"],
        websitePlaceholder = strings["website_placeholder"],
        description = strings["event_description"],
        descriptionPlaceholder = strings["event_description_placeholder"],
        startsAt = strings["event_starts_at"],
        endsAt = strings["event_ends_at"],
        selectDateTime = strings["event_select_date_time"],
        clearEnd = strings["event_clear_end"],
        dragMap = strings["add_location_drag_to_adjust"],
        required = strings["field_required"],
        submit = strings["submit_event"],
        submitted = strings["event_submitted"],
        backToMap = strings["back_to_map"],
        ok = strings["ok"],
        cancel = strings["cancel"],
        error = errorDialogLabels(strings),
        type = strings["event_type"],
        typeMeetup = strings["event_type_meetup"],
        typeConference = strings["event_type_conference"],
        typeOther = strings["event_type_other"],
        owner = strings["event_owner"],
        ownerNone = strings["event_owner_none"],
        changeOwner = strings["event_owner_change"],
        clearOwner = strings["event_owner_clear"],
        ownerSearch = strings["event_owner_search"],
        ownerSearchPrompt = strings["event_owner_search_prompt"],
        ownerNoMatches = strings["event_owner_search_no_matches"],
        ownerSearchFailed = strings["event_owner_search_failed"],
    )

/**
 * The display name for an event category: the known types use the translated
 * catalog entry, while any free-form custom category is capitalized as sent.
 */
private fun eventTypeName(strings: Strings, type: String): String {
    val trimmed = type.trim()
    return when (trimmed.lowercase()) {
        TYPE_MEETUP -> strings["event_type_meetup"]
        TYPE_CONFERENCE -> strings["event_type_conference"]
        DEFAULT_TYPE -> strings["event_type_other"]
        else -> trimmed.replaceFirstChar { it.uppercase() }
    }
}

/** The string key for each user role, falling back to the id itself. */
private fun roleNameKey(role: String): String = when (role) {
    "user" -> "role_user"
    "event_manager" -> "role_event_manager"
    "area_manager" -> "role_area_manager"
    "admin" -> "role_admin"
    "root" -> "role_root"
    else -> role
}

/** The string key for each shared boost plan. */
private fun BoostPlan.labelKey(): String = when (this) {
    BoostPlan.ONE_MONTH -> "months_1"
    BoostPlan.THREE_MONTHS -> "months_3"
    BoostPlan.TWELVE_MONTHS -> "months_12"
}

/** The string key for each report reason. */
private fun ReportType.labelKey(): String = when (this) {
    ReportType.Verified -> "report_type_verified"
    ReportType.RefusedSats -> "report_type_refused_sats"
    ReportType.OutOfBusiness -> "report_type_out_of_business"
}

/** The description string key for each report reason. */
private fun ReportType.descriptionKey(): String = when (this) {
    ReportType.Verified -> "report_type_verified_description"
    ReportType.RefusedSats -> "report_type_refused_sats_description"
    ReportType.OutOfBusiness -> "report_type_out_of_business_description"
}

/** The string key for each customizable colour. */
private fun MapColor.titleKey(): String = when (this) {
    MapColor.MarkerBackground -> "marker_background_color"
    MapColor.MarkerIcon -> "marker_icon_color"
    MapColor.BoostedMarkerBackground -> "boosted_marker_background"
    MapColor.BoostedMarkerIcon -> "boosted_marker_icon"
    MapColor.BadgeBackground -> "badge_background"
    MapColor.BadgeText -> "badge_text"
    MapColor.ButtonBackground -> "button_background"
    MapColor.ButtonIcon -> "button_icon"
    MapColor.ButtonAccent -> "button_accent"
}

/** The string key for each sync state. */
private fun SyncState.labelKey(): String = when (this) {
    SyncState.Idle -> "db_stats_sync_state_idle"
    SyncState.UnbundlingPlaces -> "db_stats_sync_state_unbundling_places"
    SyncState.SyncingPlaces -> "db_stats_sync_state_syncing_places"
    SyncState.UnbundlingEvents -> "db_stats_sync_state_unbundling_events"
    SyncState.SyncingEvents -> "db_stats_sync_state_syncing_events"
    SyncState.UnbundlingComments -> "db_stats_sync_state_unbundling_comments"
    SyncState.SyncingComments -> "db_stats_sync_state_syncing_comments"
    SyncState.UnbundlingAreas -> "db_stats_sync_state_unbundling_areas"
    SyncState.SyncingAreas -> "db_stats_sync_state_syncing_areas"
    SyncState.SyncingData -> "db_stats_sync_state_syncing_data"
    SyncState.SyncingNotes -> "db_stats_sync_state_syncing_notes"
}

/** The string key for each map style's display name. */
fun MapStyle.styleNameKey(): String = when (this) {
    MapStyle.Auto -> "style_auto"
    MapStyle.Liberty -> "style_liberty"
    MapStyle.Positron -> "style_positron"
    MapStyle.Bright -> "style_bright"
    MapStyle.Dark -> "style_dark"
    MapStyle.DarkMatter -> "style_dark_matter"
}

/** The string key for a verification window. */
private fun Int.verifiedFilterKey(): String = when (this) {
    1 -> "verified_filter_1_year"
    2 -> "verified_filter_2_years"
    3 -> "verified_filter_3_years"
    else -> ""
}
