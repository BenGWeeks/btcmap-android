package org.btcmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import org.btcmap.platform.ioDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.btcmap.account.AccountSession
import org.btcmap.account.canManageEvents
import org.btcmap.api.Api
import org.btcmap.api.ApiException
import org.btcmap.api.deleteComment
import org.btcmap.api.deleteEvent
import org.btcmap.api.deleteMyAvatar
import org.btcmap.api.deletePlaceImage
import org.btcmap.api.getMyComments
import org.btcmap.api.getMyEvents
import org.btcmap.api.getMyPlaceImages
import org.btcmap.api.getMyPlaceSubmissions
import org.btcmap.api.placeImageUrl
import org.btcmap.api.restoreComment
import org.btcmap.api.revokeEvent
import org.btcmap.api.setMyAvatar
import org.btcmap.api.signOut
import org.btcmap.api.updateCommentAnonymity
import org.btcmap.api.updatePassword
import org.btcmap.api.userAvatarUrl
import org.btcmap.auth.AuthError
import org.btcmap.auth.AuthValidation
import org.btcmap.db.Database
import org.btcmap.db.table.user.User
import org.btcmap.i18n.getLocalizedName
import org.btcmap.note.Notes
import org.btcmap.saved.SavedItems
import org.btcmap.saved.withLocalizedAreaNames
import org.btcmap.settings.Settings
import org.btcmap.settings.mapBearing
import org.btcmap.settings.mapCenterLat
import org.btcmap.settings.mapCenterLon
import org.btcmap.settings.mapTilt
import org.btcmap.settings.mapZoom
import org.btcmap.ui.map.EventMiniMap
import org.btcmap.ui.map.EventsMapPoint
import org.btcmap.ui.map.MyEventsMap
import org.btcmap.ui.map.NoteMiniMap
import org.btcmap.ui.map.SubmissionMapPoint
import org.btcmap.ui.map.SubmissionMiniMap
import org.btcmap.ui.map.SubmissionsMap
import org.btcmap.util.toInstant
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.spatialk.geojson.Position

/** Test tags so a test can drive the profile forms. */
const val PROFILE_USERNAME_FIELD_TAG = "profile-username-field"
const val PROFILE_USERNAME_SAVE_TAG = "profile-username-save"
const val PROFILE_DISPLAY_NAME_FIELD_TAG = "profile-display-name-field"
const val PROFILE_DISPLAY_NAME_SAVE_TAG = "profile-display-name-save"
const val PROFILE_PASSWORD_CURRENT_TAG = "profile-password-current"
const val PROFILE_PASSWORD_NEW_TAG = "profile-password-new"
const val PROFILE_PASSWORD_CONFIRM_TAG = "profile-password-confirm"
const val PROFILE_PASSWORD_SAVE_TAG = "profile-password-save"
const val PROFILE_LINK_OSM_TAG = "profile-link-osm"

/** The profile edit forms' strings, so the screens stay resource-free. */
data class ProfileFormLabels(
    val passwordMask: String,
    val required: String,
    val changeUsernameTitle: String,
    val changePasswordTitle: String,
    val username: String,
    val currentPassword: String,
    val newPassword: String,
    val confirmPassword: String,
    val passwordsDoNotMatch: String,
    val passwordTooShort: (minLength: Int) -> String,
    val save: String,
    val cancel: String,
    val usernameChanged: String,
    val passwordChanged: String,
    val changePhotoTitle: String = org.btcmap.i18n.Strings.current()["profile_photo"],
    val addPhoto: String = org.btcmap.i18n.Strings.current()["add_photo"],
    val changePhoto: String = org.btcmap.i18n.Strings.current()["change_photo"],
    val removePhoto: String = org.btcmap.i18n.Strings.current()["delete_photo"],
    val photoChanged: String = org.btcmap.i18n.Strings.current()["photo_updated"],
    val photoRemoved: String = org.btcmap.i18n.Strings.current()["photo_removed"],
    val cropPhotoTitle: String = org.btcmap.i18n.Strings.current()["crop_photo"],
    val cropPhotoHint: String = org.btcmap.i18n.Strings.current()["crop_photo_hint"],
    val cropPhotoFailed: String = org.btcmap.i18n.Strings.current()["crop_photo_failed"],
    val zoom: String = org.btcmap.i18n.Strings.current()["zoom"],
    val zoomIn: String = org.btcmap.i18n.Strings.current()["zoom_in"],
    val zoomOut: String = org.btcmap.i18n.Strings.current()["zoom_out"],
    val displayName: String = org.btcmap.i18n.Strings.current()["display_name"],
    val changeDisplayNameTitle: String = org.btcmap.i18n.Strings.current()["change_display_name"],
    val displayNameHint: String = org.btcmap.i18n.Strings.current()["display_name_hint"],
    val displayNameChanged: String = org.btcmap.i18n.Strings.current()["display_name_changed"],
)

/** The profile page the signed-in account sees, or one of its edit forms. */
private enum class ProfileEdit { Username, DisplayName, Password }

/**
 * The signed-in account page: the shared [UserProfileScreen] over the cached
 * user, with inline profile-photo, change-username and change-password forms
 * and a log-out that clears the session and (best-effort) revokes the token
 * server-side.
 *
 * The edit forms are inline rather than dialogs so they render in one composable
 * window, which keeps them testable. [profileLabels] are [UserProfileScreen]'s
 * strings; [formLabels] are the edit forms'.
 */
@Composable
fun ProfileScreen(
    api: Api,
    db: Database,
    settings: Settings,
    profileLabels: UserProfileLabels,
    formLabels: ProfileFormLabels,
    imagesLabels: UploadedImagesLabels,
    eventsLabels: MyEventsLabels,
    submissionsLabels: MySubmissionsLabels,
    notesLabels: MyNotesLabels,
    /** Opens a submission's review ticket in the host's browser. */
    onOpenSubmissionTicket: (String) -> Unit = {},
    commentsLabels: MyCommentsLabels,
    savedPlacesLabels: SavedItemsLabels,
    savedAreasLabels: SavedItemsLabels,
    /** The map style the my-events previews render with. */
    mapStyleUrl: String,
    mapStyleJson: String?,
    showUploadedImages: Boolean,
    onShowUploadedImagesChange: (Boolean) -> Unit,
    showMyEvents: Boolean,
    onShowMyEventsChange: (Boolean) -> Unit,
    showMySubmissions: Boolean,
    onShowMySubmissionsChange: (Boolean) -> Unit,
    showMyNotes: Boolean,
    onShowMyNotesChange: (Boolean) -> Unit,
    showMyComments: Boolean,
    onShowMyCommentsChange: (Boolean) -> Unit,
    showSavedPlaces: Boolean,
    onShowSavedPlacesChange: (Boolean) -> Unit,
    onOpenSavedPlace: ((Long) -> Unit)? = null,
    showSavedAreas: Boolean,
    onShowSavedAreasChange: (Boolean) -> Unit,
    /** Opens the add-event screen pre-filled from one of the user's events. */
    onDuplicateEvent: (MyEventUi) -> Unit = {},
    /** Opens the edit form for one of the user's events. */
    onEditEvent: (MyEventUi) -> Unit = {},
    /** Moves the app back to the map, centred on one of the user's notes. */
    onOpenNoteOnMap: (MyNoteUi) -> Unit = {},
    /** Lets the user choose a new profile picture, or null when they cancel. */
    pickAvatar: suspend () -> ByteArray? = { null },
    onLoggedOut: () -> Unit,
    /** Starts linking an OpenStreetMap account; null hides the row. */
    onLinkOpenStreetMap: (() -> Unit)? = null,
) {
    var account by remember { mutableStateOf<User?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ProfileEdit?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // Unknown until the header's image loads; false hides the image after a delete.
    var hasAvatar by remember { mutableStateOf<Boolean?>(null) }
    // Bumped after the picture is uploaded or removed so the stable avatar URL
    // reloads, since its cached copies were just evicted.
    var avatarReloadKey by remember { mutableStateOf(0) }
    // The picked photo waiting for the user to crop and confirm the upload.
    var pendingAvatarPhoto by remember { mutableStateOf<ByteArray?>(null) }
    val scope = rememberCoroutineScope()
    val imageLoader = SingletonImageLoader.get(LocalPlatformContext.current)

    suspend fun reload() {
        account = withContext(ioDispatcher) { db.user.select() }
        loaded = true
    }

    /** The saved places, re-resolved against the local cache for localized names. */
    suspend fun loadSavedPlaces(): List<SavedItemUi> {
        return withContext(ioDispatcher) {
            db.user.select()?.savedPlaces.orEmpty().map { saved ->
                val place = db.place.selectById(saved.id)
                SavedItemUi(
                    id = saved.id,
                    name = place?.getLocalizedName()?.takeIf { it.isNotBlank() } ?: saved.name,
                    address = place?.address?.takeIf { it.isNotBlank() },
                    icon = place?.icon?.takeIf { it.isNotBlank() } ?: "place",
                    available = place != null,
                )
            }
        }
    }

    /** The saved areas, re-resolved against the local cache for localized names. */
    suspend fun loadSavedAreas(): List<SavedItemUi> {
        val saved = withContext(ioDispatcher) { db.user.select()?.savedAreas ?: emptyList() }
        return saved.withLocalizedAreaNames(db).map { SavedItemUi(it.id, it.name) }
    }

    LaunchedEffect(Unit) { reload() }

    val current = account
    val pendingPhoto = pendingAvatarPhoto
    val avatarUrl = current?.let { user ->
        if (hasAvatar == false) {
            null
        } else {
            api.userAvatarUrl(
                userId = user.id,
                width = USER_AVATAR_IMAGE_SIZE,
                height = USER_AVATAR_IMAGE_SIZE,
            )
        }
    }
    when {
        !loaded -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }

        // No cached account means no usable session; clear any leftover token
        // instead of leaving it behind, and fall back to the sign-in form.
        current == null -> LaunchedEffect(Unit) {
            withContext(ioDispatcher) { settings.clearSession(db) }
            onLoggedOut()
        }

        showSavedPlaces -> SavedItemsScreen(
            labels = savedPlacesLabels,
            load = { loadSavedPlaces() },
            onOpen = onOpenSavedPlace,
            delete = { item -> SavedItems.removePlace(api, db, item.id) },
        )

        showSavedAreas -> SavedItemsScreen(
            labels = savedAreasLabels,
            load = { loadSavedAreas() },
            delete = { item -> SavedItems.removeArea(api, db, item.id) },
        )

        showUploadedImages -> UploadedImagesScreen(
            labels = imagesLabels,
            load = {
                api.getMyPlaceImages().map { image ->
                    UploadedImageUi(
                        placeId = image.placeId,
                        imageId = image.id,
                        thumbnailUrl = api.placeImageUrl(
                            placeId = image.placeId,
                            imageId = image.id,
                            width = PLACE_PHOTO_THUMBNAIL_SIZE,
                            height = PLACE_PHOTO_THUMBNAIL_SIZE,
                        ),
                        placeName = withContext(ioDispatcher) {
                            db.place.selectById(image.placeId)?.getLocalizedName()
                        } ?: imagesLabels.unknownPlace(image.placeId),
                    )
                }
            },
            delete = { image ->
                api.deletePlaceImage(placeId = image.placeId, imageId = image.imageId)
            },
        )

        showMyEvents -> MyEventsScreen(
            labels = eventsLabels,
            load = {
                api.getMyEvents().map { event ->
                    MyEventUi(
                        id = event.id,
                        lat = event.lat,
                        lon = event.lon,
                        name = event.name,
                        website = event.website?.toString().orEmpty(),
                        startsAt = event.startsAt,
                        endsAt = event.endsAt,
                        status = MyEventStatus.fromValue(event.status),
                        startsAtLocal = event.startsAtLocal,
                        endsAtLocal = event.endsAtLocal,
                        description = event.description.orEmpty(),
                        placeOsmId = event.placeOsmId,
                        type = event.type,
                        submittedBy = event.submittedBy,
                    )
                }
            },
            // The API's self-service path revokes a pending submission; a live
            // or rejected event needs the privileged delete, which the screen
            // only offers to a manager (see canManageEvents).
            delete = { event ->
                if (event.status == MyEventStatus.Pending) {
                    api.revokeEvent(event.id)
                } else {
                    api.deleteEvent(event.id)
                }
            },
            onDuplicate = onDuplicateEvent,
            onEdit = onEditEvent,
            canManageEvents = account?.canManageEvents() == true,
            map = { event, mapModifier ->
                EventMiniMap(
                    lat = event.lat,
                    lon = event.lon,
                    styleUrl = mapStyleUrl,
                    styleJson = mapStyleJson,
                    palette = markerPalette(settings),
                    modifier = mapModifier,
                    eventType = event.type,
                )
            },
            // The wide layout's single map pane: the event banners in the rail
            // would each cost a map runtime, and one overview map shows the
            // events' geography better than a stack of thumbnails. Only the
            // upcoming events get pins; with none upcoming the pane frames the
            // past ones instead, and with no events it opens where the main map
            // was left.
            overviewMap = { events, fitEvents, selectedId, onSelect, onDeselect, mapModifier ->
                MyEventsMap(
                    events = events.map { EventsMapPoint(it.id, it.lat, it.lon, it.type) },
                    fitEvents = fitEvents.map { EventsMapPoint(it.id, it.lat, it.lon, it.type) },
                    selectedId = selectedId,
                    styleUrl = mapStyleUrl,
                    styleJson = mapStyleJson,
                    palette = markerPalette(settings),
                    fallbackCamera = CameraPosition(
                        center = Position(settings.mapCenterLon, settings.mapCenterLat),
                        zoom = settings.mapZoom,
                        bearing = settings.mapBearing,
                        pitch = settings.mapTilt,
                    ),
                    onSelect = onSelect,
                    onDeselect = onDeselect,
                    modifier = mapModifier,
                )
            },
        )

        showMySubmissions -> MySubmissionsScreen(
            labels = submissionsLabels,
            load = {
                api.getMyPlaceSubmissions().map { submission ->
                    MySubmissionUi(
                        id = submission.id,
                        lat = submission.lat,
                        lon = submission.lon,
                        name = submission.name,
                        category = submission.category,
                        createdAt = submission.createdAt,
                        status = MySubmissionStatus.fromSubmission(
                            closedAt = submission.closedAt,
                            revoked = submission.revoked,
                        ),
                        ticketUrl = submission.ticketUrl,
                    )
                }
            },
            onOpenTicket = onOpenSubmissionTicket,
            map = { submission, mapModifier ->
                SubmissionMiniMap(
                    lat = submission.lat,
                    lon = submission.lon,
                    styleUrl = mapStyleUrl,
                    styleJson = mapStyleJson,
                    palette = markerPalette(settings),
                    modifier = mapModifier,
                )
            },
            overviewMap = { submissions, fitSubmissions, selectedId, onSelect, onDeselect, mapModifier ->
                SubmissionsMap(
                    points = submissions.map { SubmissionMapPoint(it.id, it.lat, it.lon) },
                    fitPoints = fitSubmissions.map { SubmissionMapPoint(it.id, it.lat, it.lon) },
                    selectedId = selectedId,
                    styleUrl = mapStyleUrl,
                    styleJson = mapStyleJson,
                    palette = markerPalette(settings),
                    fallbackCamera = CameraPosition(
                        center = Position(settings.mapCenterLon, settings.mapCenterLat),
                        zoom = settings.mapZoom,
                        bearing = settings.mapBearing,
                        pitch = settings.mapTilt,
                    ),
                    onSelect = onSelect,
                    onDeselect = onDeselect,
                    modifier = mapModifier,
                )
            },
        )

        showMyComments -> MyCommentsScreen(
            labels = commentsLabels,
            load = {
                val fetched = api.getMyComments(includeDeleted = true)
                withContext(ioDispatcher) {
                    fetched
                        .sortedByDescending { it.createdAt.toInstant() }
                        .map { comment ->
                            val place = db.place.selectById(comment.placeId)
                            MyCommentUi(
                                id = comment.id,
                                placeId = comment.placeId,
                                placeName = place?.getLocalizedName()
                                    ?: commentsLabels.unknownPlace(comment.placeId),
                                text = comment.comment,
                                createdAt = comment.createdAt,
                                anonymous = comment.anonymous,
                                deleted = comment.deletedAt != null,
                            )
                        }
                }
            },
            updateAnonymous = { id, anonymous ->
                api.updateCommentAnonymity(id, anonymous)
            },
            delete = { comment -> api.deleteComment(comment.id) },
            restore = { comment -> api.restoreComment(comment.id) },
        )

        showMyNotes -> MyNotesScreen(
            labels = notesLabels,
            load = {
                Notes.load(db).map { note ->
                    MyNoteUi(
                        id = note.id,
                        text = note.text,
                        icon = note.icon,
                        public = note.public,
                        lat = note.lat,
                        lon = note.lon,
                    )
                }
            },
            update = { id, public -> Notes.updateVisibility(api, db, id, public) },
            delete = { note -> Notes.delete(api, db, note.id) },
            onOpenOnMap = onOpenNoteOnMap,
            map = { note, mapModifier ->
                NoteMiniMap(
                    lat = note.lat,
                    lon = note.lon,
                    styleUrl = mapStyleUrl,
                    styleJson = mapStyleJson,
                    palette = markerPalette(settings),
                    modifier = mapModifier,
                    icon = note.icon,
                )
            },
        )

        pendingPhoto != null -> AvatarCropScreen(
            photo = pendingPhoto,
            labels = formLabels,
            onCancel = { pendingAvatarPhoto = null },
            onConfirm = { crop ->
                val cropped = encodeCroppedAvatar(
                    source = pendingPhoto,
                    crop = crop,
                    outputSize = AVATAR_UPLOAD_SIZE,
                )
                api.setMyAvatar(cropped)
                imageLoader.evictUserAvatar(api, current.id)
                hasAvatar = true
                avatarReloadKey++
                message = formLabels.photoChanged
                pendingAvatarPhoto = null
            },
        )

        editing == ProfileEdit.Username -> ChangeUsernameForm(
            currentName = current.name,
            labels = formLabels,
            onCancel = { editing = null },
            save = { name ->
                AccountSession.changeUsername(api, db, name)
                message = formLabels.usernameChanged
                reload()
            },
        )

        editing == ProfileEdit.DisplayName -> ChangeDisplayNameForm(
            currentDisplayName = current.displayName,
            labels = formLabels,
            onCancel = { editing = null },
            save = { displayName ->
                AccountSession.changeDisplayName(api, db, displayName)
                message = formLabels.displayNameChanged
                reload()
            },
        )

        editing == ProfileEdit.Password -> ChangePasswordForm(
            labels = formLabels,
            onCancel = { editing = null },
            save = { oldPassword, newPassword ->
                api.updatePassword(oldPassword = oldPassword, newPassword = newPassword)
                message = formLabels.passwordChanged
            },
        )

        else -> UserProfileScreen(
            state = UserProfileUiState(
                username = current.name,
                password = formLabels.passwordMask,
                labels = profileLabels,
                avatarUrl = avatarUrl,
                avatarReloadKey = avatarReloadKey,
                hasAvatar = hasAvatar == true,
                displayName = current.displayName,
                osmId = current.osmId,
                osmUsername = current.osmUsername,
            ),
            onLinkOpenStreetMap = onLinkOpenStreetMap?.let { link ->
                {
                    message = null
                    errorMessage = null
                    link()
                }
            },
            onEditUsername = {
                message = null
                errorMessage = null
                editing = ProfileEdit.Username
            },
            onEditDisplayName = {
                message = null
                errorMessage = null
                editing = ProfileEdit.DisplayName
            },
            onEditPassword = {
                message = null
                errorMessage = null
                editing = ProfileEdit.Password
            },
            onEditAvatar = {
                message = null
                errorMessage = null
                scope.launch {
                    val photo = pickAvatar() ?: return@launch
                    pendingAvatarPhoto = photo
                }
            },
            onDeleteAvatar = {
                message = null
                errorMessage = null
                scope.launch {
                    try {
                        try {
                            api.deleteMyAvatar()
                        } catch (e: ApiException) {
                            // 404 means there is nothing left to delete, which
                            // is the state the user asked for.
                            if (e.code != 404) throw e
                        }
                        imageLoader.evictUserAvatar(api, current.id)
                        hasAvatar = false
                        avatarReloadKey++
                        message = formLabels.photoRemoved
                    } catch (t: Throwable) {
                        errorMessage = t.message ?: t.toString()
                    }
                }
            },
            onAvatarAvailability = { available -> hasAvatar = available },
            onOpenSavedPlaces = {
                message = null
                onShowSavedPlacesChange(true)
            },
            onOpenSavedAreas = {
                message = null
                onShowSavedAreasChange(true)
            },
            onOpenUploadedImages = {
                message = null
                onShowUploadedImagesChange(true)
            },
            onOpenMyEvents = {
                message = null
                onShowMyEventsChange(true)
            },
            onOpenMySubmissions = {
                message = null
                onShowMySubmissionsChange(true)
            },
            onOpenMyNotes = {
                message = null
                onShowMyNotesChange(true)
            },
            onOpenMyComments = {
                message = null
                onShowMyCommentsChange(true)
            },
            onLogOut = {
                scope.launch {
                    logOut(api, db, settings)
                    onLoggedOut()
                }
            },
            message = message,
            errorMessage = errorMessage,
        )
    }
}

/** The change-username form: one field, saved when it is not blank. */
@Composable
fun ChangeUsernameForm(
    currentName: String,
    labels: ProfileFormLabels,
    onCancel: () -> Unit,
    save: suspend (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(currentName) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    ContentColumn(
        maxWidth = CONTENT_MAX_WIDTH,
        scroll = true,
        margin = true,
        modifier = Modifier.padding(vertical = 16.dp),
    ) {
        Text(text = labels.changeUsernameTitle, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it.withoutLineBreaks()
                error = null
            },
            label = { Text(labels.username) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let {
                {
                    SelectionContainer {
                        Text(it)
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .testTag(PROFILE_USERNAME_FIELD_TAG),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Button(
                enabled = !busy,
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        error = labels.required
                    } else {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                save(trimmed)
                                onCancel()
                            } catch (t: Throwable) {
                                error = t.message ?: t.toString()
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                modifier = Modifier.testTag(PROFILE_USERNAME_SAVE_TAG),
            ) {
                Text(labels.save)
            }
            TextButton(onClick = onCancel, enabled = !busy) { Text(labels.cancel) }
        }
    }
}

/**
 * The change-display-name form: one optional field. A blank value clears the
 * display name (falling back to the username), while a non-blank value is
 * saved trimmed; the server cleans and caps it.
 */
@Composable
fun ChangeDisplayNameForm(
    currentDisplayName: String?,
    labels: ProfileFormLabels,
    onCancel: () -> Unit,
    save: suspend (String?) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(currentDisplayName.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val message = error
    val hint = labels.displayNameHint
    val supportingText: (@Composable () -> Unit)? = when {
        message != null -> { { SelectionContainer { Text(message) } } }
        hint.isNotBlank() -> { { Text(hint) } }
        else -> null
    }

    ContentColumn(
        maxWidth = CONTENT_MAX_WIDTH,
        scroll = true,
        margin = true,
        modifier = Modifier.padding(vertical = 16.dp),
    ) {
        Text(text = labels.changeDisplayNameTitle, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it.withoutLineBreaks()
                error = null
            },
            label = { Text(labels.displayName) },
            singleLine = true,
            isError = error != null,
            supportingText = supportingText,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .testTag(PROFILE_DISPLAY_NAME_FIELD_TAG),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            save(name.trim().ifEmpty { null })
                            onCancel()
                        } catch (t: Throwable) {
                            error = t.message ?: t.toString()
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.testTag(PROFILE_DISPLAY_NAME_SAVE_TAG),
            ) {
                Text(labels.save)
            }
            TextButton(onClick = onCancel, enabled = !busy) { Text(labels.cancel) }
        }
    }
}

/** The change-password form: current, new and confirmation, client-validated. */
@Composable
fun ChangePasswordForm(
    labels: ProfileFormLabels,
    onCancel: () -> Unit,
    save: suspend (current: String, new: String) -> Unit,
) {
    var current by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmation by rememberSaveable { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val errors = if (attempted) {
        AuthValidation.changePassword(current, newPassword, confirmation)
    } else {
        emptyList()
    }
    val currentError = errors.contains(AuthError.CurrentPasswordRequired)
    val newTooShort = errors.contains(AuthError.PasswordTooShort)
    val newError = newTooShort || errors.contains(AuthError.PasswordRequired)
    val confirmError = errors.contains(AuthError.PasswordsDoNotMatch)

    ContentColumn(
        maxWidth = CONTENT_MAX_WIDTH,
        scroll = true,
        margin = true,
        modifier = Modifier.padding(vertical = 16.dp),
    ) {
        Text(text = labels.changePasswordTitle, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = current,
            onValueChange = { current = it.withoutLineBreaks() },
            label = { Text(labels.currentPassword) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            isError = currentError,
            supportingText = if (currentError) {
                { Text(labels.required) }
            } else {
                null
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .testTag(PROFILE_PASSWORD_CURRENT_TAG),
        )
        OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it.withoutLineBreaks() },
            label = { Text(labels.newPassword) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            isError = newError,
            supportingText = {
                when {
                    newTooShort -> Text(labels.passwordTooShort(AuthValidation.MIN_PASSWORD_LENGTH))
                    newError -> Text(labels.required)
                    else -> Text(labels.passwordTooShort(AuthValidation.MIN_PASSWORD_LENGTH))
                }
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag(PROFILE_PASSWORD_NEW_TAG),
        )
        OutlinedTextField(
            value = confirmation,
            onValueChange = { confirmation = it.withoutLineBreaks() },
            label = { Text(labels.confirmPassword) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            isError = confirmError,
            supportingText = if (confirmError) {
                { Text(labels.passwordsDoNotMatch) }
            } else {
                null
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag(PROFILE_PASSWORD_CONFIRM_TAG),
        )
        error?.let {
            SelectionContainer(
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Button(
                enabled = !busy,
                onClick = {
                    attempted = true
                    if (AuthValidation.changePassword(current, newPassword, confirmation).isEmpty()) {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                save(current, newPassword)
                                onCancel()
                            } catch (t: Throwable) {
                                error = t.message ?: t.toString()
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                modifier = Modifier.testTag(PROFILE_PASSWORD_SAVE_TAG),
            ) {
                Text(labels.save)
            }
            TextButton(onClick = onCancel, enabled = !busy) { Text(labels.cancel) }
        }
    }
}

/**
 * Clears the session locally and revokes the token server-side best-effort. Only
 * the token this screen saw is cleared, so a sign-in that raced the logout is
 * not dropped.
 */
private suspend fun logOut(api: Api, db: Database, settings: Settings) {
    AccountSession.clearSession(db, settings)?.let { token ->
        runCatching { api.signOut(token) }
    }
}
