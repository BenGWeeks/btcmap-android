package org.btcmap.ui

import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.btcmap.api.PlaceHistoryItem
import org.btcmap.comment.CommentsAdapterItem
import org.btcmap.comment.commentDateFormatter
import org.btcmap.comment.resolveAuthorNames
import org.btcmap.comment.toAdapterItems
import org.btcmap.comment.withAuthorName
import org.btcmap.db.Database
import org.btcmap.platform.currentLanguage
import org.btcmap.platform.ioDispatcher
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.event.soonestPerLocation
import org.btcmap.db.table.note.Note as DbNote
import org.btcmap.db.table.place.Place
import org.btcmap.db.table.place.toMarker
import org.btcmap.map.EMPTY_GEOJSON
import org.btcmap.map.EVENT_ICON
import org.btcmap.map.MAP_OBJECT_KIND_EXCHANGE
import org.btcmap.map.exchangeMarkerIconImageName
import org.btcmap.util.isUpcoming
import org.btcmap.map.markerImageName
import org.btcmap.search.NominatimSearch
import org.btcmap.search.SearchAdapterItem
import org.btcmap.map.toMarkerGeoJson
import org.btcmap.place.isMerchant
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.ui.map.AREA_CHIP_SIZE
import org.btcmap.ui.map.AddLocationAction
import org.btcmap.ui.map.AddLocationLabels
import org.btcmap.ui.map.formatCoordinates
import org.btcmap.ui.map.MapContextMenu
import org.btcmap.ui.map.MapContextMenuItem
import org.btcmap.ui.map.MapContextMenuLabels
import org.btcmap.ui.map.mapContextMenuItems
import org.btcmap.ui.map.AreaChipPalette
import org.btcmap.ui.map.AreaChips
import org.btcmap.ui.map.DEFAULT_VISIBLE_MARKER_KINDS
import org.btcmap.ui.map.FILTER_BUTTON_INSET
import org.btcmap.ui.map.MAP_BADGE_OFFSET
import org.btcmap.ui.map.MAP_CONTROLS_GAP
import org.btcmap.ui.map.BusinessFilters
import org.btcmap.ui.map.BusinessMatcher
import org.btcmap.ui.map.FilterSummary
import org.btcmap.ui.map.MapFilters
import org.btcmap.ui.map.MAP_OVERLAY_SHADOW
import org.btcmap.map.normalizeLongitude
import org.btcmap.ui.map.MapCameraState
import org.btcmap.ui.map.MapObjectLayers
import org.btcmap.ui.map.MarkerBitmapFactory
import org.btcmap.ui.map.MarkerClickHandler
import org.btcmap.ui.map.MarkerFilterButtons
import org.btcmap.ui.map.MarkerKind
import org.btcmap.ui.map.mapCircleControlChrome
import org.btcmap.ui.map.mapSearchBarMargin
import org.btcmap.ui.map.MarkerPalette
import org.btcmap.ui.map.noteMarkerImageName
import org.btcmap.ui.map.POI_LAYER_IDS
import org.btcmap.ui.map.PlacePreviewMap
import org.btcmap.ui.map.PoiInfo
import org.btcmap.ui.map.matchesName
import org.btcmap.ui.map.toPoiInfo
import org.btcmap.ui.map.SearchActions
import org.btcmap.ui.map.SearchOverlay
import org.btcmap.ui.map.platformMapUiOptions
import org.btcmap.ui.map.rememberSearchResults
import org.btcmap.ui.map.rememberLocationProvider
import org.btcmap.ui.map.platformLocationRequest
import org.btcmap.ui.map.rememberMapAreas
import org.btcmap.ui.map.rememberReloadedPlace
import org.btcmap.ui.map.mapObjectsGeoJson
import org.btcmap.ui.map.rememberMarkerImages
import org.btcmap.ui.map.rememberViewportData
import org.btcmap.ui.map.setBitmap
import org.btcmap.ui.map.toggled
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import org.maplibre.compose.ExperimentalMaplibreComposeApi
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expression.value.ProjectionType
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.GestureOptions
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.interaction.PointerButton
import org.maplibre.compose.location.LocationPuckLayer
import org.maplibre.compose.location.LocationPermission
import org.maplibre.compose.location.LocationTrackingEffect
import org.maplibre.compose.location.LocationTrackingStatus
import org.maplibre.compose.location.rememberLocationState
import org.maplibre.compose.map.LocalMapState
import org.maplibre.compose.map.MapEvent
import org.maplibre.compose.style.StyleLoadState
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.BasicDisappearingCompassButton
import org.maplibre.compose.overlay.CompassButtonStyle
import org.maplibre.compose.style.BaseStyle
import org.maplibre.compose.style.Projection
import org.maplibre.compose.style.StyleOptions
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position
import kotlin.time.Instant

/**
 * Globe mode: the map draws the Earth as a sphere when zoomed out and blends
 * into the flat Web Mercator map by zoom 12, staying flat at street-level zoom.
 */
@OptIn(ExperimentalMaplibreComposeApi::class)
private val GLOBE_STYLE_OPTIONS = StyleOptions {
    projection = Projection(ProjectionType.Globe)
}

/** Flat mode: the map always uses Web Mercator. */
private val FLAT_STYLE_OPTIONS = StyleOptions {
    projection = Projection(ProjectionType.Mercator)
}

/**
 * The shared MapLibre Compose map: the app's base style, the merchant, event,
 * exchange and note layer pipelines, and the viewport-driven loading of their
 * features.
 */
@Composable
fun MapScreen(
    db: Database,
    styleUrl: String,
    styleJson: String? = null,
    initialLat: Double,
    initialLon: Double,
    initialZoom: Double,
    /** The camera's rotation, in degrees clockwise from north. */
    initialBearing: Double = 0.0,
    /** The camera's pitch, in degrees from straight down. */
    initialTilt: Double = 0.0,
    minVerifiedAt: Instant?,
    palette: MarkerPalette,
    areaChipPalette: AreaChipPalette,
    apiUrl: String,
    usingOpenFreeMap: Boolean,
    /**
     * The marker kinds the map draws. Exchanges (ATMs) are hidden by default so
     * they do not clutter the map; the host hoists the set so it can keep the
     * user's choices while it leaves and returns to the map, and
     * [onMarkerKindsChange] reports a toggle (or a kind the map reveals for a
     * selected feature). Any combination is valid.
     */
    visibleMarkerKinds: Set<MarkerKind> = DEFAULT_VISIBLE_MARKER_KINDS,
    onMarkerKindsChange: (Set<MarkerKind>) -> Unit = {},
    /**
     * Whether user input may change the map's bearing. Programmatic camera
     * moves are unaffected, so the map can still be pointed at a place.
     */
    mapRotationEnabled: Boolean = false,
    /**
     * Whether user input may change the map's tilt. Programmatic camera moves
     * are unaffected, so the map can still be pitched at a place.
     */
    mapTiltEnabled: Boolean = false,
    /** Whether the map uses the globe projection when zoomed out. */
    globeMode: Boolean = true,
    iconFont: FontFamily?,
    placeSheetStrings: PlaceSheetStrings,
    mapNavigation: MapNavigationState? = null,
    filterLabels: MapMenuLabels? = null,
    searchActions: SearchActions? = null,
    /**
     * Creates a place at the map centre, if the host can. The map supplies the
     * coordinates because only it knows where the user is looking. Offered by
     * the add FAB and the right-click context menu.
     */
    onAddPlace: ((Double, Double) -> Unit)? = null,
    /**
     * Creates an event at the map centre, if the host can. Offered alongside
     * [onAddPlace] in the add-location chooser.
     */
    onAddEvent: ((Double, Double) -> Unit)? = null,
    /**
     * Creates a note at the map centre, if the host can. Offered alongside
     * [onAddPlace] and [onAddEvent] in the add-location chooser.
     */
    onAddNote: ((Double, Double) -> Unit)? = null,
    /**
     * Creates a place from a tapped basemap POI, pre-filled with the feature's
     * name, category and position, if the host can. Null hides the POI sheet's
     * add-as-merchant action, as when the host cannot create places.
     */
    onAddPlaceFromPoi: ((PoiInfo) -> Unit)? = null,
    /**
     * Creates a note from a tapped basemap POI, pre-filled with the feature's
     * name and position, if the host can. Null hides the POI sheet's add-as-note
     * action, as when the host cannot create notes.
     */
    onAddNoteFromPoi: ((PoiInfo) -> Unit)? = null,
    /**
     * Opens a URL, so the POI sheet can link to the feature on openstreetmap.org.
     * Null hides those links, as when the host has no browser.
     */
    onOpenUrl: ((String) -> Unit)? = null,
    /** The strings of the sheet a note pin opens. */
    noteSheetLabels: NoteSheetLabels,
    /** The strings of the sheet a tapped basemap POI opens. */
    poiSheetLabels: PoiSheetLabels,
    /**
     * The strings of the dialog the location button shows when it cannot
     * produce a fix, whose reasons are the map's own guess at why.
     */
    locationErrorLabels: LocationErrorLabels,
    /**
     * Edits the body of the note the sheet is showing, given its id. Null hides
     * the sheet's edit action, as when the host cannot edit notes.
     */
    onEditNote: (suspend (Long, String) -> Unit)? = null,
    /**
     * Changes the icon of the note the sheet is showing, given its id. Null
     * makes the sheet's header glyph inert, as when the host cannot edit notes.
     */
    onEditNoteIcon: (suspend (Long, String) -> Unit)? = null,
    /**
     * Deletes the note the sheet is showing, given its id. Null hides the sheet's
     * delete action, as when the host cannot delete notes.
     */
    onDeleteNote: (suspend (Long) -> Unit)? = null,
    /** The labels of the add-location chooser. */
    addLocationLabels: AddLocationLabels,
    /** The labels of the map's right-click context menu. */
    mapContextMenuLabels: MapContextMenuLabels,
    /**
     * Copies the coordinates of the point a secondary (right) click opened the
     * context menu at, formatted as `lat,lon`. Null leaves the action out, as on
     * Android, which has no secondary click.
     */
    onCopyCoordinates: ((String) -> Unit)? = null,
    /**
     * Whether a secondary (right) click on the map opens its context menu: the
     * add-location choices the add FAB offers, plus the host's copy-coordinates
     * action when it supplies one, all acting at the clicked point. False by default, because Android has no secondary click; only the
     * desktop host enables it. With exactly one action offered the click acts
     * directly; with none it does nothing.
     */
    contextMenuOnSecondaryClick: Boolean = false,
    /**
     * Opens the infrastructure dashboard. Null unless the signed-in user holds
     * an admin or root role, so the button is only drawn for them.
     */
    onOpenInfra: (() -> Unit)? = null,
    /** The accessible name of the infrastructure dashboard button. */
    infraContentDescription: String,
    /**
     * Opens the event review queue. Null unless the signed-in user holds an
     * event manager, admin or root role, so the button is only drawn for them.
     */
    onOpenEventReview: (() -> Unit)? = null,
    /** The accessible name of the event review button. */
    eventReviewContentDescription: String,
    /**
     * The number of events awaiting review. It is the button's badge, and the
     * button is only drawn while it is non-zero, so an empty queue hides it.
     */
    pendingEventCount: Int = 0,
    /**
     * Bumped by the host when the synced data changed, so the markers and the
     * area chips are queried again rather than left stale until the next camera
     * move.
     */
    reloadKey: Int = 0,
    /**
     * Whether the map draws its attribution. The app has a setting for this, so
     * it is the map's own overlay rather than a fixed part of it.
     */
    showAttribution: Boolean = true,
    /** Whether the sync spinner is shown above the marker filter buttons. */
    syncVisible: Boolean = false,
    /** Whether the update button is shown above the marker filter buttons. */
    updateVisible: Boolean = false,
    onUpdateClick: () -> Unit = {},
    /**
     * The attribution line, shown centred at the bottom of the map. The host
     * supplies it because the string is localized there.
     */
    attributionText: String,
    /** The colour of [attributionText], which the host resolves from its theme. */
    attributionTextColor: Color = Color.Black.copy(alpha = 0.8f),
    /** Reports where the camera came to rest, so the host can remember it. */
    onCameraIdle: ((MapCameraState) -> Unit)? = null,
    /**
     * Called once, after the first non-empty marker snapshot has been drawn, for
     * startup metrics. Android's default fully-drawn moment is the first frame,
     * which here is an empty map, so the host reports it from here instead.
     */
    onFeaturesDrawn: (() -> Unit)? = null,
    /**
     * Whether the map draws its own place sheet. A host with a place screen of
     * its own says no and handles [onPlaceSelected] itself.
     */
    placeSheet: Boolean = true,
    /**
     * Whether the place sheet may be shown. A host that keeps the map composed
     * behind other screens sets this false while another screen is on top, so a
     * sheet opened before navigating does not linger over the new screen.
     */
    placeSheetActive: Boolean = true,
    /**
     * A transient confirmation shown under the place sheet's header right after
     * the share action fires (the desktop copies the link, so it confirms it).
     * Null shows nothing, which is the case on Android, where share opens the
     * chooser instead.
     */
    placeShareConfirmation: String? = null,
    /**
     * A point the host wants the map to move to, as latitude to longitude, for
     * a place that is not in the local cache or a note tapped in the profile.
     */
    openTarget: Pair<Double, Double>? = null,
    /**
     * The marker kind to reveal when moving to [openTarget], so a host that
     * opens the map at a note makes the notes visible. Null leaves the current
     * kinds in place.
     */
    openTargetMarkerKind: MarkerKind? = null,
    /** Called once the move to [openTarget] has finished. */
    onOpenTargetConsumed: () -> Unit = {},
    /**
     * A place the host wants the map to open from outside it, such as a deep
     * link. The map selects it and moves to it, as a tap on its marker would.
     */
    openPlaceId: Long? = null,
    /**
     * A place whose sheet the host remembers was open when the map was last
     * left, reopened on entry. One-shot: a later selection reports back through
     * [onPlaceSelected] without this param changing, so it never re-triggers.
     */
    initialPlaceId: Long? = null,
    photos: List<PlacePhoto> = emptyList(),
    bookmarked: Boolean = false,
    /** Whether a photo upload is running for the shown place. */
    addingPhoto: Boolean = false,
    onPlaceSelected: (Place) -> Unit = {},
    /**
     * Resolves a public comment author's username by user id, or null when the
     * host cannot look it up. Null disables author-name resolution.
     */
    loadCommentAuthor: (suspend (Long) -> String?)? = null,
    /** Builds a public comment author's avatar URL by user id. */
    loadCommentAvatarUrl: ((Long) -> String?)? = null,
    /**
     * Loads the selected place's merged activity history; null leaves the
     * activity tab empty.
     */
    loadPlaceHistory: (suspend (Long) -> List<PlaceHistoryItem>)? = null,
    /** Resolves an OpenStreetMap user's avatar URL; null leaves initials only. */
    loadOsmUserAvatar: (suspend (Long) -> String?)? = null,
    /**
     * Called when the map closes its own place sheet, so a host that remembers
     * the selection (to reopen it after the view is recreated) can forget it.
     */
    onPlaceDismissed: () -> Unit = {},
    onPlaceAction: (Place, PlaceAction) -> Unit,
    /** Opens the place as its own full screen; null draws no expand action. */
    onOpenPlaceFullScreen: ((Place) -> Unit)? = null,
    /**
     * Deletes a photo the signed-in user is allowed to remove; null when the
     * host does not offer deletion. The map closes the viewer after calling it.
     */
    onDeletePhoto: ((PlacePhoto) -> Unit)? = null,
    onSelectEvent: (Event) -> Unit,
    onSelectArea: (Long) -> Unit,
    formatDistance: (Double) -> String,
    /**
     * The OpenStreetMap search service, whose hits are shown as a second group
     * under the local results. Null leaves the local results on their own, as
     * when the host has no network client.
     */
    nominatimSearch: NominatimSearch? = null,
    /** The placeholder in the map's search field. */
    searchPlaceholder: String,
    /** Shown when the map search matches nothing. */
    searchEmptyMessage: String,
    /** The heading above the OpenStreetMap group. */
    nominatimHeader: String,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // Opening a place's or an event's sheet is a coordinate jump: the zoom the
    // user is at is kept when it is already close enough (15+, where MapLibre no
    // longer clusters), otherwise the map zooms in to 15 so the feature is not
    // lost inside a cluster.
    fun sheetCameraUpdate(lat: Double, lon: Double, currentZoom: Double?): CameraUpdate =
        CameraUpdate(
            center = Position(lon, lat),
            zoom = if (currentZoom != null && currentZoom < PLACE_MIN_ZOOM) PLACE_MIN_ZOOM else null,
        )

    // Makes sure a kind the map wants to show (a deep-linked place, a focused
    // note) is visible without hiding the others.
    fun revealMarkerKind(kind: MarkerKind) {
        if (kind !in visibleMarkerKinds) {
            onMarkerKindsChange(visibleMarkerKinds + kind)
        }
    }

    val scope = rememberCoroutineScope()
    var selectedPlace by remember { mutableStateOf<Place?>(null) }
    // A non-BTC-Map OpenStreetMap feature the user tapped on the basemap (a POI
    // the style draws), shown in its own sheet. Independent of the place sheet,
    // which only the app's own marker layers open.
    var shownPoi by remember { mutableStateOf<PoiInfo?>(null) }
    // The point a right-click opened the map context menu at (in map-local dp,
    // where it is anchored) and the geographic point its actions use. Null while
    // no menu is open.
    var mapContextMenu by remember { mutableStateOf<MapContextMenuState?>(null) }
    // The sheet shows the current row: a sync rewrites rows in place, so the
    // selected copy is re-read whenever the host bumps the reload key.
    val shownPlace = rememberReloadedPlace(selectedPlace, db, reloadKey)
    var selectedComments by remember { mutableStateOf<List<CommentsAdapterItem>>(emptyList()) }
    var selectedHistoryRetryKey by remember { mutableIntStateOf(0) }
    val selectedHistory = rememberPlaceHistory(
        placeId = shownPlace?.id,
        loadHistory = loadPlaceHistory,
        loadAuthorName = loadCommentAuthor,
        loadOsmAvatar = loadOsmUserAvatar,
        retryKey = selectedHistoryRetryKey,
    )

    LaunchedEffect(shownPlace) {
        val place = shownPlace
        if (place == null) {
            selectedComments = emptyList()
        } else {
            val stored = withContext(ioDispatcher) { db.comment.selectByPlaceId(place.id) }
            val formatter = commentDateFormatter()
            selectedComments = stored.toAdapterItems(formatter)
            loadCommentAuthor?.let { loadAuthor ->
                stored.resolveAuthorNames(loadAuthor) { id, name ->
                    selectedComments = selectedComments.withAuthorName(
                        authorId = id,
                        name = name,
                        avatarUrl = loadCommentAvatarUrl?.invoke(id),
                    )
                }
            }
        }
    }

    val onMarkerClick: MarkerClickHandler = { features ->
        val properties = features.firstOrNull()?.properties
        val id = properties?.get("id")?.jsonPrimitive?.longOrNull
        if (id == null) {
            ClickResult.Pass
        } else {
            // Event features carry no iconId; place features do.
            val isEvent = properties["iconId"] == null
            scope.launch {
                // A place or event selection replaces any basemap POI sheet.
                shownPoi = null
                if (isEvent) {
                    withContext(ioDispatcher) { db.event.selectById(id) }?.let { event ->
                        onSelectEvent(event)
                    }
                } else {
                    withContext(ioDispatcher) { db.place.selectById(id) }?.let {
                        selectedPlace = it
                        onPlaceSelected(it)
                    }
                }
            }
            ClickResult.Consume
        }
    }

    // Tapping a note pin opens a sheet with its details and icon.
    var shownNote by remember { mutableStateOf<DbNote?>(null) }
    val onNoteClick: MarkerClickHandler = { features ->
        val id = features.firstOrNull()?.properties?.get("id")?.jsonPrimitive?.longOrNull
        if (id == null) {
            ClickResult.Pass
        } else {
            scope.launch {
                shownPoi = null
                withContext(ioDispatcher) { db.note.selectById(id) }?.let { note ->
                    shownNote = note
                }
            }
            ClickResult.Consume
        }
    }

    val factory = remember(textMeasurer, iconFont, density, palette) {
        MarkerBitmapFactory(
            textMeasurer = textMeasurer,
            iconFont = iconFont,
            density = density,
            palette = palette,
        )
    }

    // The marker layers may only be declared once their images exist in the
    // style: a layer declared earlier keeps the image it resolved as missing.
    // The signed-in user's notes are loaded from the database; the other kinds
    // are viewport-bound and filled in below. All visible kinds are then merged
    // into one source.
    var cachedNotes by remember { mutableStateOf<List<DbNote>>(emptyList()) }
    val combinedGeoJson = remember { mutableStateOf(EMPTY_GEOJSON) }

    // The signed-in user's personal notes are drawn when the notes marker kind
    // is visible. They are not viewport-bound, so every cached note is loaded;
    // the sync's NotesChanged event bumps reloadKey to refresh them.
    LaunchedEffect(reloadKey) {
        cachedNotes = withContext(ioDispatcher) { db.note.selectAll() }
    }

    // The platform's own location provider: it resolves the Android framework or
    // fused provider, or the desktop portal, and reports an unsupported backend
    // through [locationState] rather than failing. Linux desktop's portal
    // provider is wrapped so the button can actually obtain a fix, and asks for
    // an unthrottled request because the portal drops a GeoIP machine's only fix
    // otherwise (see platformLocationRequest).
    val locationRequest = remember { platformLocationRequest() }
    val locationState = rememberLocationState(
        provider = rememberLocationProvider(),
        request = locationRequest,
    )

    // Set when the user asked for their location but no fix has arrived yet:
    // the tracking effect below moves the camera as soon as one does.
    var recenterToLocation by remember { mutableStateOf(false) }

    // The number of presses of the location button. Each press waits for its own
    // fix, so a retry never inherits the previous wait, and the failure dialog
    // belongs to the press that produced it.
    var locationPresses by remember { mutableStateOf(0) }
    var locationError by remember { mutableStateOf<LocationFailure?>(null) }

    // A press that produces no fix must not look like a dead button: a GeoClue
    // with no source, a portal session that died, a service that dropped the
    // fix. Wait for the fix or the service's verdict, then explain what is
    // known (see [classifyLocationFailure]).
    LaunchedEffect(locationPresses, locationState.permission) {
        if (locationPresses == 0) return@LaunchedEffect
        // While the permission prompt is open, the clock must not run: the user
        // may take a while to answer it, and the answer changes what happens
        // next. The effect restarts when the answer arrives.
        if (locationState.permission !is LocationPermission.Granted) return@LaunchedEffect
        withTimeoutOrNull(LOCATION_FIX_TIMEOUT) {
            snapshotFlow { locationState.lastLocation to locationState.status }
                .first { (last, status) ->
                    last != null || status is LocationTrackingStatus.Unavailable
                }
        }
        locationError = classifyLocationFailure(
            availability = locationState.availability,
            status = locationState.status,
            hasLocation = locationState.lastLocation != null,
        )
    }

    // A fix that arrives after the dialog opened (a slow GPS, a portal session
    // that finally answers) is what the user asked for, so the dialog goes away
    // instead of accusing the service further.
    LaunchedEffect(locationError) {
        if (locationError == null) return@LaunchedEffect
        snapshotFlow { locationState.lastLocation }.first { it != null }
        locationError = null
    }

    val baseStyle =
        if (styleJson != null) BaseStyle.Json(styleJson) else BaseStyle.Uri(styleUrl)

    val state = rememberMapState(
        // The bundled styles are handed over as JSON: the Compose map cannot
        // read the asset:// style the Android SDK uses.
        baseStyle = baseStyle,
        styleOptions = if (globeMode) GLOBE_STYLE_OPTIONS else FLAT_STYLE_OPTIONS,
        initialCameraPosition = CameraPosition(
            center = Position(initialLon, initialLat),
            zoom = initialZoom,
            bearing = initialBearing,
            pitch = initialTilt,
        ),
    ) {
        // Every visible kind is drawn from one clustered source, so a cluster can
        // include any mix of merchants, events, exchanges and notes.
        MapObjectLayers(
            geoJson = combinedGeoJson.value,
            visibleKinds = visibleMarkerKinds,
            clusterBackgroundColor = palette.markerBackground,
            clusterTextColor = palette.markerIcon,
            badgeBackgroundColor = palette.badgeBackground,
            badgeTextColor = palette.badgeText,
            usingOpenFreeMap = usingOpenFreeMap,
            showMarkers = true,
            onMarkerClick = onMarkerClick,
            onNoteClick = onNoteClick,
        )

        // The puck draws the last known position. The tracking effect is the
        // only thing that moves the camera, and only when the location button
        // asked for it: following every fix would fight the user's gestures.
        val mapState = checkNotNull(LocalMapState.current)
        LocationPuckLayer(
            id = LOCATION_INDICATOR_LAYER_ID,
            locationState = locationState,
        )
        LocationTrackingEffect(locationState = locationState) { change ->
            if (recenterToLocation) {
                recenterToLocation = false
                mapState.animateCamera(
                    CameraUpdate(center = change.currentLocation.position, zoom = LOCATION_ZOOM),
                )
            }
        }
    }

    // A tap that no marker layer consumed is either on a basemap POI the style
    // draws or on empty map. Query the style's POI layers at the tap so a bar or
    // hotel opens its own sheet; anything else dismisses the place sheet, as the
    // Views map did. The query is suspending, so the handler returns at once and
    // the result arrives on the map scope. The dismissal callback goes through a
    // live state so a changed host lambda is still the one called.
    val currentOnPlaceDismissed by rememberUpdatedState(onPlaceDismissed)

    // Leaving the map closes any sheet the map kept open, so a host that keeps
    // the map composed behind another screen does not leave a dialog over it.
    LaunchedEffect(placeSheetActive) {
        if (!placeSheetActive && selectedPlace != null) {
            selectedPlace = null
            currentOnPlaceDismissed()
        }
    }
    // The right-click menu's actions are read live, so a new host lambda is the
    // one called without rebuilding the interactions.
    val currentOnAddPlace by rememberUpdatedState(onAddPlace)
    val currentOnAddEvent by rememberUpdatedState(onAddEvent)
    val currentOnAddNote by rememberUpdatedState(onAddNote)
    val currentOnCopyCoordinates by rememberUpdatedState(onCopyCoordinates)
    val currentAddLocationLabels by rememberUpdatedState(addLocationLabels)
    val currentMapContextMenuLabels by rememberUpdatedState(mapContextMenuLabels)

    // The rows the right-click menu shows at (lat, lon).
    fun contextMenuItems(lat: Double, lon: Double): List<MapContextMenuItem> = mapContextMenuItems(
        onAddPlace = currentOnAddPlace?.let { create -> { create(lat, lon) } },
        onAddEvent = currentOnAddEvent?.let { create -> { create(lat, lon) } },
        onAddNote = currentOnAddNote?.let { create -> { create(lat, lon) } },
        addLocationLabels = currentAddLocationLabels,
        onCopyCoordinates = currentOnCopyCoordinates?.let { copy ->
            { copy(formatCoordinates(lat, lon)) }
        },
        copyCoordinatesLabel = currentMapContextMenuLabels.copyCoordinates,
    )

    val gestureOptions = remember(mapRotationEnabled, mapTiltEnabled) {
        GestureOptions {
            // Bearing permission. A gesture binding cannot re-enable a
            // movement the camera disallows, so this alone stops user
            // rotation (two-finger twist, drag, keys).
            rotate { enabled = mapRotationEnabled }
            // Pitch permission, on the same terms as rotation.
            pitch { enabled = mapTiltEnabled }
        }
    }

    val mapInteractions = remember(contextMenuOnSecondaryClick) {
        MapInteractions {
            onUnhandledClick { event ->
                // A small box around the tap, so it need not land exactly
                // on the icon; the front-most POI under it wins.
                val offset = event.screenOffset
                val hitBox = DpRect(
                    offset.x - POI_HIT_PADDING,
                    offset.y - POI_HIT_PADDING,
                    offset.x + POI_HIT_PADDING,
                    offset.y + POI_HIT_PADDING,
                )
                scope.launch {
                    val poi = state.queryRenderedFeatures(
                        rect = hitBox,
                        layerIds = POI_LAYER_IDS,
                    ).firstNotNullOfOrNull { it.toPoiInfo(currentLanguage()) }
                    if (poi != null) {
                        shownPoi = poi
                    } else {
                        selectedPlace = null
                        currentOnPlaceDismissed()
                    }
                }
                ClickResult.Consume
            }
            // A right-click is the library's secondary click, which it routes
            // to the long-press callback; a touch long press arrives here too,
            // so the button is checked. It opens the map's context menu at the
            // clicked point, with the add-location kinds the add FAB offers and
            // the copy-coordinates action. With one action
            // it acts directly; with none it leaves the click alone.
            if (contextMenuOnSecondaryClick) {
                onLongClick { event ->
                    if (PointerButton.Secondary !in event.buttons) {
                        return@onLongClick ClickResult.Pass
                    }
                    val position = event.position ?: return@onLongClick ClickResult.Pass
                    val items = contextMenuItems(position.latitude, position.longitude)
                    when (items.size) {
                        0 -> ClickResult.Pass
                        1 -> {
                            items.single().onClick()
                            ClickResult.Consume
                        }

                        else -> {
                            mapContextMenu = MapContextMenuState(
                                offset = event.screenOffset,
                                lat = position.latitude,
                                lon = normalizeLongitude(position.longitude),
                            )
                            ClickResult.Consume
                        }
                    }
                }
            }
        }
    }

    val areas = rememberMapAreas(state, db, reloadKey)
    if (mapNavigation != null) {
        // Capture the live centre on Add even if the debounced camera save has not fired.
        DisposableEffect(mapNavigation, state) {
            mapNavigation.center = { state.cameraPosition.center.let { it.latitude to it.longitude } }
            onDispose { mapNavigation.detach() }
        }
    }

    // The host may want to remember where the user left the map. The callback is
    // read through a live state so a recomposition that hands over a new lambda
    // never restarts the collector: `state.events` is replay-less, so a restart
    // would drop a CameraMoveEnded emitted in the gap and the last camera would
    // never be saved.
    val currentOnCameraIdle by rememberUpdatedState(onCameraIdle)
    LaunchedEffect(state) {
        // A pan emits a move end per frame on the browser, and each save is a
        // database write. Wait for the camera to actually settle, and only save
        // a camera that differs from the one already stored.
        var saved: MapCameraState? = null
        state.events.filterIsInstance<MapEvent.CameraMoveEnded>().collectLatest {
            val callback = currentOnCameraIdle ?: return@collectLatest
            delay(CAMERA_SAVE_DEBOUNCE_MS)
            val camera = state.cameraPosition
            val next = MapCameraState(
                lat = camera.center.latitude,
                lon = normalizeLongitude(camera.center.longitude),
                zoom = camera.zoom,
                bearing = camera.bearing,
                tilt = camera.pitch,
            )
            if (next == saved) return@collectLatest
            saved = next
            callback(next)
        }
    }

    LaunchedEffect(openTarget) {
        val target = openTarget ?: return@LaunchedEffect
        openTargetMarkerKind?.let(::revealMarkerKind)
        state.animateCamera(
            CameraUpdate(center = Position(target.second, target.first), zoom = OPEN_ZOOM),
        )
        onOpenTargetConsumed()
    }

    val businesses = mapNavigation?.businesses
    val choices = businesses?.applied
    val directory = businesses?.directory
    val saved = businesses?.saved
    val matcher = remember(choices, directory, saved, minVerifiedAt) {
        if (choices == null || choices.size == 0) null
        else BusinessMatcher(choices, directory.orEmpty(), saved.orEmpty(), minVerifiedAt = minVerifiedAt)
    }
    val matchCount = remember { mutableStateOf(0) }

    LaunchedEffect(openPlaceId) {
        val id = openPlaceId ?: return@LaunchedEffect
        val place = withContext(ioDispatcher) { db.place.selectById(id) }
            ?: return@LaunchedEffect
        // Opening a specific merchant must not leave it hidden by a previous filter.
        if (place.isMerchant() && choices != null && choices.size > 0 &&
            !BusinessMatcher(choices, directory.orEmpty(), saved.orEmpty()).matches(place.toMarker())
        ) {
            businesses?.applied = BusinessFilters()
        }
        // A deep link replaces any basemap POI sheet the map was showing.
        shownPoi = null
        selectedPlace = place
        // The place may be of a kind the filter is hiding, so show its kind
        // before moving to it, as the Views map did.
        revealMarkerKind(if (place.isMerchant()) MarkerKind.Merchants else MarkerKind.Exchanges)
        onPlaceSelected(place)
        state.animateCamera(sheetCameraUpdate(place.lat, place.lon, state.cameraPosition.zoom))
    }

    // Reopens the place a host remembered when the map was last left, so
    // returning from a sub-screen — the report form, say — keeps the selection
    // instead of dropping the sheet. A one-shot on entry: a later selection only
    // reports back through [onPlaceSelected] and does not feed back in here.
    LaunchedEffect(Unit) {
        val id = initialPlaceId ?: return@LaunchedEffect
        val place = withContext(ioDispatcher) { db.place.selectById(id) }
            ?: return@LaunchedEffect
        shownPoi = null
        selectedPlace = place
        onPlaceSelected(place)
        state.animateCamera(sheetCameraUpdate(place.lat, place.lon, state.cameraPosition.zoom))
    }

    var searchQuery by remember { mutableStateOf("") }
    val searchFocusManager = LocalFocusManager.current
    val searchResults = rememberSearchResults(
        db = db,
        state = state,
        query = searchQuery,
        includePlace = remember(matcher) { matcher?.let { filter -> { place ->
            place.icon == "local_atm" || place.icon == "currency_exchange" || filter.matches(place)
        } } },
        formatDistance = formatDistance,
        nominatimSearch = nominatimSearch,
    )
    val onSearchResultClick: (SearchAdapterItem) -> Unit = { result ->
        searchQuery = ""
        // Leave search mode: drop focus so the keyboard closes and the field's
        // resting actions come back.
        searchFocusManager.clearFocus()
        when (result) {
            is SearchAdapterItem.Place -> scope.launch {
                withContext(ioDispatcher) { db.place.selectById(result.placeId) }?.let { place ->
                    shownPoi = null
                    selectedPlace = place
                    revealMarkerKind(if (place.isMerchant()) MarkerKind.Merchants else MarkerKind.Exchanges)
                    onPlaceSelected(place)
                    // A search result can be anywhere, so the map jumps straight
                    // to it rather than only opening its sheet; the current
                    // bearing and tilt are kept, and the zoom only moves when it
                    // is below the un-clustering threshold.
                    state.cameraPosition.let { current ->
                        state.moveCamera(
                            current.copy(
                                center = Position(place.lon, place.lat),
                                zoom = maxOf(current.zoom, PLACE_MIN_ZOOM),
                            ).toCameraUpdate(),
                        )
                    }
                }
            }

            is SearchAdapterItem.Event -> scope.launch {
                withContext(ioDispatcher) { db.event.selectById(result.eventId) }?.let { event ->
                    onSelectEvent(event)
                    // Like a place search result: jump to the event and open its
                    // sheet, so it is not lost inside a cluster.
                    state.cameraPosition.let { current ->
                        state.moveCamera(
                            current.copy(
                                center = Position(event.lon, event.lat),
                                zoom = maxOf(current.zoom, PLACE_MIN_ZOOM),
                            ).toCameraUpdate(),
                        )
                    }
                }
            }

            // A typed coordinate has no row behind it: the map simply moves to
            // the point, as a host-supplied target would.
            is SearchAdapterItem.Coordinate -> scope.launch {
                state.animateCamera(
                    CameraUpdate(center = Position(result.lon, result.lat), zoom = OPEN_ZOOM),
                )
            }

            // An OpenStreetMap hit has no row behind it either, so the map
            // simply moves to its coordinates. The user picked this feature by
            // name, so once the destination's tiles have rendered, the basemap
            // POI matching that name opens its own sheet: otherwise a hotel
            // would need a second tap on the icon the map just drew.
            is SearchAdapterItem.Nominatim -> scope.launch {
                state.animateCamera(
                    CameraUpdate(center = Position(result.lon, result.lat), zoom = OSM_RESULT_ZOOM),
                )
                val language = currentLanguage()
                var poi = state.poiMatchingName(result.lat, result.lon, result.name, language)
                if (poi == null) {
                    // The POIs render a frame or two after the camera stops; wait
                    // for the map to go idle, then look again. (The timeout covers
                    // an idle that fired before this subscription.)
                    withTimeoutOrNull(POI_LOOKUP_TIMEOUT_MS) {
                        state.events.filterIsInstance<MapEvent.Idle>().first()
                    }
                    poi = state.poiMatchingName(result.lat, result.lon, result.name, language)
                }
                if (poi != null) {
                    selectedPlace = null
                    currentOnPlaceDismissed()
                    shownPoi = poi
                }
            }

            // A search result frames the area on the map, as the Views map did;
            // the area screen stays one tap away on the chip that appears. An
            // area without a bbox has nothing to frame, so it opens instead. A
            // result can be a continent away, so the camera jumps rather than
            // flying there.
            is SearchAdapterItem.Area -> {
                val bbox = result.bbox
                if (bbox != null && bbox.size == 4) {
                    scope.launch {
                        state.fitCameraToBounds(
                            BoundingBox(
                                west = bbox[0],
                                south = bbox[1],
                                east = bbox[2],
                                north = bbox[3],
                            ),
                        )
                    }
                } else {
                    onSelectArea(result.areaId)
                }
            }
        }
    }

    val merchantMarkers = rememberViewportData(
        state = state,
        reloadKey = reloadKey,
        enabled = MarkerKind.Merchants in visibleMarkerKinds,
        globeProjection = globeMode,
    ) { bounds ->
        bounds.longitudeRanges().flatMap { (minLon, maxLon) ->
            db.place.selectMerchantsByBounds(
                minLat = bounds.south,
                maxLat = bounds.north,
                minLon = minLon,
                maxLon = maxLon,
                minVerifiedAt = minVerifiedAt,
            )
        }
    }

    val exchangeMarkers = rememberViewportData(
        state = state,
        reloadKey = reloadKey,
        enabled = MarkerKind.Exchanges in visibleMarkerKinds,
        globeProjection = globeMode,
    ) { bounds ->
        bounds.longitudeRanges().flatMap { (minLon, maxLon) ->
            db.place.selectExchangesByBounds(
                minLat = bounds.south,
                maxLat = bounds.north,
                minLon = minLon,
                maxLon = maxLon,
                minVerifiedAt = minVerifiedAt,
            )
        }
    }

    val eventRows = rememberViewportData(
        state = state,
        reloadKey = reloadKey,
        enabled = MarkerKind.Events in visibleMarkerKinds,
        globeProjection = globeMode,
    ) { bounds ->
        val now = Clock.System.now()
        bounds.longitudeRanges().flatMap { (minLon, maxLon) ->
            db.event.selectByBounds(bounds.south, bounds.north, minLon, maxLon)
        }
            .filter { it.startsAt.isUpcoming(now) }
            .soonestPerLocation()
    }

    // The viewport sets are read inside these effects rather than in the
    // screen's composition: a viewport update must not recompose the whole
    // screen, which on the browser costs most of a frame and hides the map.
    LaunchedEffect(cachedNotes, visibleMarkerKinds, matcher) {
        snapshotFlow {
            Triple(merchantMarkers.value, exchangeMarkers.value, eventRows.value)
        }.collectLatest { (markers, exchanges, events) ->
            // Building the collection is CPU-bound, so it stays on Default
            // rather than the IO pool; on web both are the browser's thread.
            val (geoJson, count) = withContext(Dispatchers.Default) {
                val filtered = if (matcher == null) markers else markers.filter(matcher::matches)
                mapObjectsGeoJson(
                    visibleKinds = visibleMarkerKinds,
                    merchants = filtered,
                    exchanges = exchanges,
                    events = events,
                    notes = cachedNotes,
                ) to filtered.size
            }
            combinedGeoJson.value = geoJson
            matchCount.value = count
        }
    }

    // Reported once, on the frame after the first non-empty viewport, so the
    // metric matches the map the user is waiting for rather than an empty one.
    var featuresReported by remember { mutableStateOf(false) }
    LaunchedEffect(onFeaturesDrawn) {
        val callback = onFeaturesDrawn ?: return@LaunchedEffect
        snapshotFlow {
            merchantMarkers.value.isNotEmpty() ||
                exchangeMarkers.value.isNotEmpty() ||
                eventRows.value.isNotEmpty()
        }.collect { hasFeatures ->
            if (!hasFeatures || featuresReported) return@collect
            withFrameNanos { }
            withFrameNanos { }
            featuresReported = true
            callback()
        }
    }

    // The style asks for a marker image by name the first time a layer needs
    // it, so no layer has to be declared again when a new icon appears.
    rememberMarkerImages(state, factory)

    AppTheme(iconFont = iconFont) {
        Box(
            modifier = modifier.fillMaxSize(),
        ) {
            MaplibreMap(
                modifier = Modifier.fillMaxSize(),
                state = state,
                gestureOptions = gestureOptions,
                interactions = mapInteractions,
                uiOptions = platformMapUiOptions(),
                // The map would otherwise include MapOverlay.Default, its
                // MapLibre logo and expanding attribution pill. The app draws
                // its own attribution line below, as the Views map did, and its
                // own compass among the map controls, so the default overlay is
                // replaced by nothing.
                overlay = {},
            )
            shownNote?.let { note ->
                NoteSheet(
                    text = note.text,
                    icon = note.icon,
                    public = note.public,
                    createdAt = note.createdAt,
                    labels = noteSheetLabels,
                    onDismiss = { shownNote = null },
                    onEditText = onEditNote?.let { edit ->
                        { text ->
                            edit(note.id, text)
                            // The sheet reads its text from the selection, so
                            // carry the edit into it rather than leaving the old
                            // body on screen.
                            shownNote = note.copy(text = text)
                        }
                    },
                    onEditIcon = onEditNoteIcon?.let { edit ->
                        { icon ->
                            edit(note.id, icon)
                            // The map draws one pin image per icon, so an icon
                            // change also has to reach the selection the sheet
                            // reads (and the host's reload refreshes the pin).
                            shownNote = note.copy(icon = icon)
                        }
                    },
                    onDelete = onDeleteNote?.let { delete -> { delete(note.id) } },
                    onDeleted = { shownNote = null },
                )
            }
            shownPoi?.let { poi ->
                PoiSheet(
                    poi = poi,
                    labels = poiSheetLabels,
                    onDismiss = { shownPoi = null },
                    onAddAsMerchant = onAddPlaceFromPoi?.let { add ->
                        {
                            shownPoi = null
                            add(poi)
                        }
                    },
                    onAddAsNote = onAddNoteFromPoi?.let { add ->
                        {
                            shownPoi = null
                            add(poi)
                        }
                    },
                    onOpenUrl = onOpenUrl,
                )
            }
            // The navigation bar already clears the system gesture area.
            val attributionBottom = if (mapNavigation == null) 32.dp else 20.dp
            val controlsBottom = attributionBottom + 20.dp
            if (showAttribution) {
                Text(
                    text = attributionText,
                    color = attributionTextColor,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = attributionBottom),
                )
            }
            // The map's own controls wear the app's configurable button colours,
            // not Material's tonal container, so they keep the look the Views map
            // had (and the area chips already share it).
            val controlColors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = areaChipPalette.buttonBackground,
                contentColor = areaChipPalette.buttonIcon,
            )
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(MAP_CONTROLS_GAP),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = controlsBottom),
            ) {
                // The compass heads the column, above the area chips, and fades
                // in only once the camera turns off north. It is drawn here
                // rather than by the map's default overlay so it takes the app's
                // configurable button colours and lines up with the chips.
                // Leaving the map's overlay also leaves MapState's
                // composition local, so the map's own state is provided back.
                CompositionLocalProvider(LocalMapState provides state) {
                    BasicDisappearingCompassButton(
                        size = AREA_CHIP_SIZE,
                        style = CompassButtonStyle(
                            containerColor = areaChipPalette.buttonBackground,
                            shadowElevation = MAP_OVERLAY_SHADOW,
                            hoveredShadowElevation = MAP_OVERLAY_SHADOW,
                        ),
                        // The compass points north, so only the bearing defines
                        // home: a tap straightens the map without flattening a
                        // tilt the user chose. It appears whenever the camera is
                        // turned off north, even with rotation disabled, since a
                        // stored bearing can reopen the map rotated.
                        getHomeUpdate = { CameraUpdate(bearing = 0.0) },
                    )
                }
                AreaChips(
                    areas = areas,
                    apiUrl = apiUrl,
                    palette = areaChipPalette,
                    onAreaClick = { onSelectArea(it.id) },
                )
                onOpenInfra?.let { openInfra ->
                    // Shown only to admins and roots; the host decides whether to
                    // supply the callback.
                    FilledTonalIconButton(
                        onClick = openInfra,
                        colors = controlColors,
                        modifier = Modifier
                            .size(AREA_CHIP_SIZE)
                            .mapCircleControlChrome(),
                    ) {
                        MaterialSymbol(glyph = "host", contentDescription = infraContentDescription)
                    }
                }
                val openReview = onOpenEventReview
                if (openReview != null && pendingEventCount > 0) {
                    // Shown only to event managers/admins/roots, and only while
                    // submissions are actually waiting for review; the badge
                    // counts them.
                    BadgedBox(
                        badge = {
                            if (pendingEventCount > 0) {
                                Badge(
                                    // The same colours and corner-inset the area
                                    // chip badges use, so every count on the map
                                    // reads alike.
                                    containerColor = areaChipPalette.badgeBackground,
                                    contentColor = areaChipPalette.badgeText,
                                    modifier = Modifier.offset(MAP_BADGE_OFFSET.x, MAP_BADGE_OFFSET.y),
                                ) {
                                    Text(
                                        text = if (pendingEventCount > 99) {
                                            "99+"
                                        } else {
                                            pendingEventCount.toString()
                                        },
                                    )
                                }
                            }
                        },
                    ) {
                        FilledTonalIconButton(
                            onClick = openReview,
                            colors = controlColors,
                            modifier = Modifier
                                .size(AREA_CHIP_SIZE)
                                .mapCircleControlChrome(),
                        ) {
                            MaterialSymbol(glyph = "event_upcoming", contentDescription = eventReviewContentDescription)
                        }
                    }
                }
                AddLocationAction(
                    onAddPlace = currentOnAddPlace?.let { createPlace ->
                        {
                            state.cameraPosition.center.let { centre ->
                                createPlace(centre.latitude, normalizeLongitude(centre.longitude))
                            }
                        }
                    },
                    onAddEvent = currentOnAddEvent?.let { createEvent ->
                        {
                            state.cameraPosition.center.let { centre ->
                                createEvent(centre.latitude, normalizeLongitude(centre.longitude))
                            }
                        }
                    },
                    onAddNote = currentOnAddNote?.let { createNote ->
                        {
                            state.cameraPosition.center.let { centre ->
                                createNote(centre.latitude, normalizeLongitude(centre.longitude))
                            }
                        }
                    },
                    labels = currentAddLocationLabels,
                    containerColor = areaChipPalette.buttonBackground,
                    contentColor = areaChipPalette.buttonIcon,
                    modifier = Modifier.size(AREA_CHIP_SIZE),
                )
                FilledTonalIconButton(
                    onClick = {
                        locationError = null
                        locationPresses++
                        // A session that ended (refused, timed out, or its portal
                        // restarted) is restarted, so the button doubles as the
                        // retry the failure dialog asks for.
                        if (locationState.status is LocationTrackingStatus.Unavailable) {
                            locationState.retry()
                        }
                        if (locationState.permission is LocationPermission.Granted) {
                            val last = locationState.lastLocation
                            if (last == null) {
                                // Tracking is on, but no fix has arrived yet.
                                recenterToLocation = true
                            } else {
                                scope.launch {
                                    state.animateCamera(
                                        CameraUpdate(
                                            center = last.position,
                                            zoom = LOCATION_ZOOM,
                                        ),
                                    )
                                }
                            }
                        } else {
                            // The button doubles as the prompt, the way the
                            // Android map's own location button does.
                            recenterToLocation = true
                            locationState.requestPermission()
                        }
                    },
                    colors = controlColors,
                    modifier = Modifier
                        .size(AREA_CHIP_SIZE)
                        .mapCircleControlChrome(),
                ) {
                    MaterialSymbol(glyph = "my_location", contentDescription = null)
                }
            }
            locationError?.let { failure ->
                ErrorDialog(
                    labels = ErrorDialogLabels(
                        title = locationErrorLabels.title,
                        ok = locationErrorLabels.ok,
                    ),
                    message = locationErrorLabels.message(failure),
                    onDismiss = { locationError = null },
                )
            }
            if (placeSheet && placeSheetActive) shownPlace?.let { place ->
                PlaceSheet(
                    place = place,
                    comments = selectedComments,
                    photos = photos,
                    bookmarked = bookmarked,
                    strings = placeSheetStrings,
                    onAction = { onPlaceAction(place, it) },
                    onOpenFullScreen = onOpenPlaceFullScreen?.let { open -> { open(place) } },
                    onDeletePhoto = onDeletePhoto,
                    previewMap = {
                        PlacePreviewMap(
                            lat = place.lat,
                            lon = place.lon,
                            marker = place.toMarker(),
                            styleUrl = styleUrl,
                            styleJson = styleJson,
                            palette = palette,
                            usingOpenFreeMap = usingOpenFreeMap,
                            iconFont = iconFont,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                    addingPhoto = addingPhoto,
                    shareConfirmation = placeShareConfirmation,
                    history = selectedHistory.history,
                    historyUserNames = selectedHistory.userNames,
                    historyOsmAvatarUrls = selectedHistory.osmAvatarUrls,
                    historyFailed = selectedHistory.failed,
                    onRetryHistory = { selectedHistoryRetryKey++ },
                    onOpenUrl = { url -> onOpenUrl?.invoke(url) },
                    userAvatarUrl = { id -> loadCommentAvatarUrl?.invoke(id) },
                    onDismiss = {
                        selectedPlace = null
                        onPlaceDismissed()
                    },
                )
            }
            // The sync and update indicators sit above the marker filter, as the
            // Views button group did before the map swap, so they share a column
            // with it and leave the filter's position untouched.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                // Like the filter buttons, the sync and update indicators are
                // 40dp circles whose 48dp touch targets pad them by 4dp, so 8dp
                // here reads as MAP_CONTROLS_GAP on screen.
                verticalArrangement = Arrangement.spacedBy(MAP_CONTROLS_GAP - 8.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    // The filter buttons' touch targets extend 4dp below their
                    // circles, so lift the group by that much to line their
                    // visual bottoms up with the round buttons on the right.
                    .padding(start = 24.dp, bottom = controlsBottom - FILTER_BUTTON_INSET),
            ) {
                if (syncVisible) {
                    val transition = rememberInfiniteTransition()
                    // The glyph's arrows point counter-clockwise, so spin it the
                    // same way instead of fighting their direction.
                    val angle by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = -360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1000, easing = LinearEasing),
                        ),
                    )
                    FilledTonalIconButton(
                        onClick = {},
                        colors = controlColors,
                        // The sync indicator is dimmed, as the Views button was,
                        // so it reads as a status rather than a control.
                        modifier = Modifier
                            .alpha(0.3f)
                            .mapCircleControlChrome(FILTER_BUTTON_INSET),
                    ) {
                        MaterialSymbol(
                            glyph = "sync",
                            contentDescription = null,
                            modifier = Modifier.rotate(angle),
                        )
                    }
                }
                if (updateVisible) {
                    FilledTonalIconButton(
                        onClick = onUpdateClick,
                        colors = controlColors,
                        modifier = Modifier.mapCircleControlChrome(FILTER_BUTTON_INSET),
                    ) {
                        MaterialSymbol(
                            glyph = "warning",
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (filterLabels == null) {
                    MarkerFilterButtons(
                        visible = visibleMarkerKinds,
                        onToggle = { kind -> onMarkerKindsChange(visibleMarkerKinds.toggled(kind)) },
                        palette = areaChipPalette,
                    )
                }
            }
            SearchOverlay(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                results = searchResults.items,
                loading = searchResults.loading,
                active = searchResults.active,
                boostedMarkerColor = palette.boostedMarkerBackground,
                onResultClick = onSearchResultClick,
                actions = searchActions,
                filterAction = if (businesses == null || filterLabels == null) null else {
                    {
                        MapFilters(filterLabels, visibleMarkerKinds, businesses, merchantMarkers, onMarkerKindsChange)
                    }
                },
                belowSearch = {
                    if (businesses != null && filterLabels != null) {
                        FilterSummary(filterLabels, businesses, searchQuery, matchCount) {
                            searchFocusManager.clearFocus()
                            searchQuery = ""
                            revealMarkerKind(MarkerKind.Merchants)
                        }
                    }
                },
                placeholder = searchPlaceholder,
                emptyMessage = searchEmptyMessage,
                nominatimResults = searchResults.nominatim,
                nominatimLoading = searchResults.nominatimLoading,
                nominatimHeader = nominatimHeader,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // The Views SearchBar sat below the status bar with its own
                    // 16dp margin; the map is edge-to-edge, so the inset is drawn
                    // here rather than by the window. The margin is larger on
                    // the desktop, which has no status bar and follows Material
                    // 3's unfocused search-bar margin.
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(mapSearchBarMargin)
            )
            // The context menu a right-click opened, anchored at the click.
            mapContextMenu?.let { menu ->
                Box(modifier = Modifier.offset(x = menu.offset.x, y = menu.offset.y)) {
                    MapContextMenu(
                        expanded = true,
                        onDismissRequest = { mapContextMenu = null },
                        items = contextMenuItems(menu.lat, menu.lon),
                    )
                }
            }
        }
    }
}

/** The zoom a host-supplied map target is shown at. */
private const val OPEN_ZOOM = 16.0

/**
 * The zoom an OpenStreetMap search hit is shown at: closer than [OPEN_ZOOM],
 * because the user picked a specific feature from the results list.
 */
private const val OSM_RESULT_ZOOM = 18.0

/**
 * How far around a map tap a basemap POI is looked for, so a touch need not land
 * exactly on the icon the style draws.
 */
private val POI_HIT_PADDING = 16.dp

/**
 * How long to wait for the destination's POIs to render after an OpenStreetMap
 * search jump before giving up on auto-opening one.
 */
private const val POI_LOOKUP_TIMEOUT_MS = 1_500L

/**
 * Finds the basemap POI drawn at (or within [POI_HIT_PADDING] of) [lat]/[lon]
 * whose name matches [name], or null. Used after an OpenStreetMap search jump,
 * so the feature the user picked by name opens its own sheet without a second
 * tap on the icon the map just drew.
 */
private suspend fun MapState.poiMatchingName(
    lat: Double,
    lon: Double,
    name: String,
    language: String,
): PoiInfo? {
    val viewport = viewport ?: return null
    val point = viewport.screenLocationFromPosition(Position(lon, lat)) ?: return null
    val hitBox = DpRect(
        point.x - POI_HIT_PADDING,
        point.y - POI_HIT_PADDING,
        point.x + POI_HIT_PADDING,
        point.y + POI_HIT_PADDING,
    )
    return queryRenderedFeatures(rect = hitBox, layerIds = POI_LAYER_IDS)
        .mapNotNull { it.toPoiInfo(language) }
        .firstOrNull { it.matchesName(name) }
}

/** How long the camera must be still before its position is stored. */
private const val CAMERA_SAVE_DEBOUNCE_MS = 500L

private const val PLACE_MIN_ZOOM = 15.0

/** The zoom the location button moves to, matching the Android map's own. */
private const val LOCATION_ZOOM = 14.0

/**
 * How long a press of the location button waits for a fix before the map
 * explains why none arrived. Long enough for the first fix of a real GPS.
 */
private val LOCATION_FIX_TIMEOUT = 15.seconds

/** The id of the user-location layer the puck draws through. */
private const val LOCATION_INDICATOR_LAYER_ID = "user-location"

/**
 * Where a right-click opened the map context menu: [offset] anchors the menu in
 * map-local dp, and [lat]/[lon] are the point its actions use.
 */
private data class MapContextMenuState(
    val offset: DpOffset,
    val lat: Double,
    val lon: Double,
)
