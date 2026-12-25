package org.btcmap.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.pollSystemTheme
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.application
import kotlinx.io.files.Path
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import org.maplibre.compose.location.LocationPuckPlugin
import org.maplibre.compose.map.ProvideDesktopMapPresentationHost
import org.maplibre.compose.map.rememberDesktopAwtMapPresentationHost
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.ExperimentalMaplibreComposeApi
import java.awt.Color as AwtColor
import java.awt.GraphicsEnvironment
import java.awt.Image as AwtImage
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import androidx.compose.ui.graphics.Color
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import org.btcmap.account.AccountSession
import org.btcmap.account.canManageArea
import org.btcmap.account.canManageEvents
import org.btcmap.account.isAdmin
import org.btcmap.account.isRoot
import org.btcmap.api.AreaActivityItem
import org.btcmap.api.PlaceHistoryItem
import org.btcmap.api.getOsmUserAvatarUrl
import org.btcmap.api.getPlaceHistory
import org.btcmap.api.getDashboard
import org.btcmap.api.getPendingEvents
import org.btcmap.api.revokeEvent
import org.btcmap.api.deleteComment
import org.btcmap.api.deleteEvent
import org.btcmap.api.editEvent
import org.btcmap.api.getEvent
import org.btcmap.api.setEventStatus
import org.btcmap.api.addPlaceImage
import org.btcmap.api.deletePlaceImage
import org.btcmap.api.getPlaceImages
import org.btcmap.api.PublicUser
import org.btcmap.api.getPublicUser
import org.btcmap.api.preferredName
import org.btcmap.api.preferredPublicUserName
import org.btcmap.api.getOpenPlaceSubmissions
import org.btcmap.api.getRecentPlaceImages
import org.btcmap.api.restoreComment
import org.btcmap.api.searchComments
import org.btcmap.api.placeImageUrl
import org.btcmap.api.searchUsers
import org.btcmap.api.updateUser
import org.btcmap.comment.commentDateFormatter
import org.btcmap.comment.resolveAuthorNames
import org.btcmap.comment.toAdapterItems
import org.btcmap.comment.withAuthorName
import org.btcmap.place.btcmapUrl
import org.btcmap.place.canDeletePlaceImage
import org.btcmap.place.osmEditUrl as placeOsmEditUrl
import org.btcmap.place.osmUrl as placeOsmUrl
import org.btcmap.i18n.Strings
import org.btcmap.platform.currentLocale
import org.btcmap.ui.AppLabels
import org.btcmap.ui.appLabels
import org.btcmap.ui.MaterialSymbol
import org.btcmap.ui.map.AddLocationLabels
import org.btcmap.ui.map.AreaPreviewMap
import org.btcmap.ui.map.CommentMapPoint
import org.btcmap.ui.map.CommentsMap
import org.btcmap.ui.map.EventMiniMap
import org.btcmap.ui.map.SubmissionMapPoint
import org.btcmap.ui.map.SubmissionMiniMap
import org.btcmap.ui.map.SubmissionsMap
import org.btcmap.ui.map.PlacePreviewMap
import org.btcmap.ui.map.MarkerKind
import org.btcmap.ui.map.MapLibreOfflinePacks
import org.btcmap.ui.map.OfflinePacks
import org.btcmap.ui.map.SearchActions
import org.btcmap.ui.map.categoryToken
import org.btcmap.ui.map.visibleMarkerKinds
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import org.btcmap.util.toUrl
import org.btcmap.api.Api
import org.btcmap.api.signIn
import org.btcmap.api.setAreaDescription
import org.btcmap.api.setAreaName
import org.btcmap.api.submitEvent
import org.btcmap.api.submitPlace
import org.btcmap.api.createNote
import org.btcmap.note.Notes
import org.btcmap.api.verifyArea
import org.btcmap.ui.PlaceAction
import org.btcmap.ui.PLACE_PHOTO_FULL_SIZE
import org.btcmap.ui.PLACE_PHOTO_THUMBNAIL_SIZE
import org.btcmap.ui.loadPendingEventUi
import org.btcmap.ui.changedFieldsFrom
import org.btcmap.ui.PlaceDetails
import org.btcmap.ui.PlacePhoto
import org.btcmap.ui.PlaceTabsPanel
import org.btcmap.ui.toPlacePhoto
import org.btcmap.api.apiHttpClient
import org.btcmap.saved.SavedItems
import org.btcmap.boost.BoostPlan
import org.btcmap.db.Database
import org.btcmap.dbstats.DbStatsLabels
import org.btcmap.payment.PaymentInvoice
import org.btcmap.platform.ioDispatcher
import org.btcmap.place.ReportType
import org.btcmap.place.submitReport
import org.btcmap.sync.Sync
import org.btcmap.sync.SyncEvent
import org.btcmap.sync.SyncManager
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.offline.OfflineAreaState
import org.btcmap.settings.saveMapCamera
import org.btcmap.settings.KEY_AUTH_TOKEN
import org.btcmap.settings.MapColor
import org.btcmap.settings.MapStyle
import org.btcmap.settings.Settings
import org.btcmap.settings.apiUrl
import org.btcmap.settings.applyLanguage
import org.btcmap.settings.authorized
import org.btcmap.settings.bundledStyleAsset
import org.btcmap.settings.isDark
import org.btcmap.settings.mapBearing
import org.btcmap.settings.mapCenterLat
import org.btcmap.settings.mapCenterLon
import org.btcmap.settings.globeMode
import org.btcmap.settings.mapRotationEnabled
import org.btcmap.settings.mapStyle
import org.btcmap.settings.mapTilt
import org.btcmap.settings.mapTiltEnabled
import org.btcmap.settings.mapZoom
import org.btcmap.settings.offlineDownloadStyleUrl
import org.btcmap.settings.offlineStyleFamily
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.network.MapResourceProvider
import org.maplibre.spatialk.geojson.Position
import org.btcmap.settings.showAttribution
import org.btcmap.settings.verifiedFilterMinVerifiedAt
import org.btcmap.sync.SyncState
import org.btcmap.update.AvailableUpdate
import org.btcmap.ui.AccountLabels
import org.btcmap.ui.AccountScreen
import org.btcmap.ui.AddEventForm
import org.btcmap.ui.AddEventLabels
import org.btcmap.ui.AddEventScreen
import org.btcmap.ui.AddNoteForm
import org.btcmap.ui.AddNoteLabels
import org.btcmap.ui.AddNoteScreen
import org.btcmap.ui.AddPlaceForm
import org.btcmap.ui.AddPlaceLabels
import org.btcmap.ui.AddPlaceScreen
import org.btcmap.ui.AddCommentLabels
import org.btcmap.ui.AppTheme
import org.btcmap.ui.BoostScreen
import org.btcmap.ui.BoostScreenLabels
import org.btcmap.ui.ColorsPage
import org.btcmap.ui.ColorsPageLabels
import org.btcmap.ui.CommentScreen
import org.btcmap.ui.CommentScreenLabels
import org.btcmap.ui.CONTENT_MAX_WIDTH
import org.btcmap.ui.DEFAULT_NOTE_ICON
import org.btcmap.ui.DbStatsPage
import org.btcmap.ui.DbStatsPageLabels
import org.btcmap.ui.EventReviewLabels
import org.btcmap.ui.EventReviewScreen
import org.btcmap.ui.InfraDashboardActionState
import org.btcmap.ui.InfraDashboardActions
import org.btcmap.ui.InfraDashboardScreen
import org.btcmap.ui.ImageStatsEventListener
import org.btcmap.ui.ImageStatsPage
import org.btcmap.ui.InfraRefreshInterval
import org.btcmap.ui.InvoicePaymentLabels
import org.btcmap.ui.InvoicePaymentSection
import org.btcmap.ui.InvoicePaymentSectionLabels
import org.btcmap.ui.MapScreen
import org.btcmap.ui.ManageAreasScreen
import org.btcmap.ui.ManageCommentUi
import org.btcmap.ui.ManageCommentsScreen
import org.btcmap.ui.ManagePlaceImageUi
import org.btcmap.ui.ManagePlaceImagesScreen
import org.btcmap.ui.ManageSubmissionAreaUi
import org.btcmap.ui.ManageSubmissionUi
import org.btcmap.ui.ManageSubmissionsFilterActions
import org.btcmap.ui.ManageSubmissionsScreen
import org.btcmap.ui.manageSubmissionsActionBarTitle
import org.btcmap.ui.rememberManageSubmissionsFilterState
import org.btcmap.ui.CallerRoles
import org.btcmap.ui.GeofenceAreaUi
import org.btcmap.ui.ManageUserUi
import org.btcmap.ui.ManageUsersScreen
import org.btcmap.ui.UserAdminPage
import org.btcmap.ui.rememberPlaceHistory
import org.btcmap.ui.resolveActivityParticipants
import org.btcmap.ui.toManageUserUi
import org.btcmap.ui.withImageDiskCacheLimit
import okio.Path.Companion.toPath
import org.btcmap.ui.ProfileFormLabels
import org.btcmap.ui.MyEventsLabels
import org.btcmap.ui.ProfileScreen
import org.btcmap.ui.avatarThumbnailUrl
import org.btcmap.ui.commentAuthorAvatarUrl
import org.btcmap.ui.toEvent
import org.btcmap.ui.UploadedImagesLabels
import org.btcmap.ui.ReportPlaceLabels
import org.btcmap.ui.ReportPlaceScreen
import org.btcmap.ui.ScreenPage
import org.btcmap.ui.SettingsPage
import org.btcmap.ui.SettingsPageLabels
import org.btcmap.ui.UserProfileLabels
import org.btcmap.ui.AreaAdminPage
import org.btcmap.ui.AreaClaimScreen
import org.btcmap.ui.AreaIssuesScreen
import org.btcmap.ui.AREA_CLAIM_CONTACT_URL
import org.btcmap.ui.AREA_CLAIM_EMAIL_ADDRESS
import org.btcmap.ui.AREA_CLAIM_TWITTER_URL
import org.btcmap.ui.AreaEditAction
import org.btcmap.ui.AreaScreen
import org.btcmap.ui.AreaOfflineDialog
import org.btcmap.ui.offlineBounds
import org.btcmap.ui.styleNameKey
import org.btcmap.ui.AreaStrings
import org.btcmap.ui.EventScreen
import org.btcmap.ui.EventScreenLabels
import org.btcmap.ui.rememberEventSubmitterName
import org.btcmap.ui.EventDeleteAction
import org.btcmap.ui.EventDeleteMenuItem
import org.btcmap.ui.EventEditAction
import org.btcmap.ui.EventEditMenuItem
import org.btcmap.ui.EVENT_DELETE_TAG
import org.btcmap.ui.rememberEventDeleteActionHandle
import org.btcmap.ui.EventSheet
import org.btcmap.ui.rememberEventDeleteState
import org.btcmap.ui.areaChipPalette
import org.btcmap.ui.defaultFormatNumber
import org.btcmap.ui.formatBytes
import org.btcmap.ui.loadSection
import org.btcmap.ui.markerPalette
import org.btcmap.ui.rememberNavController
import org.btcmap.ui.toDeviceApiTimestamp
import org.btcmap.ui.toDeviceLocalDateTime
import org.btcmap.ui.toLocalDateTimeOrNull
import org.btcmap.ui.toOsmPlaceSearch
import org.btcmap.api.GetEventsItem
import org.btcmap.api.toEvent
import org.btcmap.area.AreaIssues
import org.btcmap.area.AreaSections
import org.btcmap.area.osmEditUrl
import org.btcmap.area.shouldShowWebsite
import org.btcmap.area.websiteDisplayText
import org.btcmap.db.table.area.Area
import org.btcmap.db.table.area.geoJsonGeometry
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.event.EventAuthor
import org.btcmap.db.table.user.preferredName
import org.btcmap.db.table.place.Place
import org.btcmap.db.table.place.toMarker
import org.btcmap.i18n.getLocalizedDescription
import org.btcmap.i18n.getLocalizedName
import org.btcmap.map.toEventGeoJson
import org.btcmap.search.NominatimSearch
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.CompletableFuture
import okio.Source
import okio.source

/**
 * The desktop entry point. This stage opens the app database and settings in a
 * per-user data directory and renders the shared stats screen with the counts it
 * reads back, so the shared data layer runs on the JVM; navigation and the map
 * follow.
 */
fun main(args: Array<String>) {
    val home = DesktopHome()
    configureImageLoader(home.cacheDirectory)
    val screenshot = args.firstOrNull { it.startsWith(SCREENSHOT_ARG) }
    if (screenshot != null) {
        renderScreen(screenshot.removePrefix(SCREENSHOT_ARG))
        return
    }
    // AWT paints the window and Compose's panel before the first Compose frame
    // reaches Skiko's surface, and its default background is light. Paint it in
    // the app background from the start, so that moment does not show as a pale
    // frame around the still-unpainted surface.
    javax.swing.UIManager.put("Panel.background", java.awt.Color(0x1B, 0x1B, 0x1F))

    // Open the database and read the settings while the JVM and Compose are still
    // starting up. The window is not created until this has finished (see
    // [runApp]), so it appears with content it can draw right away instead of
    // showing an empty window whose GL surface has not painted yet.
    val services = CompletableFuture.supplyAsync { createAppServices(home) }
    runApp(home, services)
}

/** The insets AWT reports for a default decorated frame, e.g. 5/5 by 25/5. */
private fun awtFrameInsets(): java.awt.Insets = runCatching {
    var result: java.awt.Insets? = null
    val read = {
        val frame = javax.swing.JFrame()
        frame.addNotify()
        try {
            result = frame.insets
        } finally {
            frame.dispose()
        }
    }
    if (java.awt.EventQueue.isDispatchThread()) {
        read()
    } else {
        java.awt.EventQueue.invokeAndWait { read() }
    }
    result ?: java.awt.Insets(0, 0, 0, 0)
}.getOrDefault(java.awt.Insets(0, 0, 0, 0))

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaplibreComposeApi::class)
private fun runApp(home: DesktopHome, servicesFuture: CompletableFuture<AppServices>) = application {
    // Compose Desktop only polls the OS theme for changes on Windows and macOS;
    // on Linux the poll is off by default, so the window would keep its
    // launch-time theme until restarted. Turn it on here so all three desktop
    // platforms follow a runtime switch; the shared screens read
    // isSystemInDarkTheme(), which the poll updates. It is a no-op where the
    // poll is already on (Windows and macOS).
    ComposeUiFlags.pollSystemTheme = true

    // The map needs an app-wide cache directory, its bundled resources and, per
    // window, its GPU context, before any map is created.
    DefaultMapRuntime.configure {
        cacheFile = Path(home.cacheFile().absolutePath)
        resourceProvider = bundledMapResources()
        plugins = listOf(LocationPuckPlugin)
    }

    // WindowState sizes are multiplied by AWT's density, which on Linux is 1
    // even on a fractional-scaled Wayland session (see waylandUiScale). KWin
    // still interprets the resulting XWayland pixels in compositor units, so
    // scale the requested default by the ratio to get 800x600 logical pixels.
    val toolkitScale = GraphicsEnvironment.getLocalGraphicsEnvironment()
        .defaultScreenDevice
        .defaultConfiguration
        .defaultTransform
        .scaleX
        .toFloat()
    val unitScale = toolkitScale.takeIf { it > 0f } ?: 1f
    val displayScale = remember(unitScale) { waylandUiScale(unitScale) }
    val windowScale = displayScale / unitScale
    // ComposeWindow subtracts its AWT frame insets from the requested size;
    // account for them so 800x600 is the visible client area, as in Ghostty.
    val frameInsets = remember { awtFrameInsets() }
    val initialWindowSize = DpSize(
        (800f * windowScale + (frameInsets.left + frameInsets.right) / unitScale).dp,
        (600f * windowScale + (frameInsets.top + frameInsets.bottom) / unitScale).dp,
    )

    Window(
        // Halting rather than exiting: AWT tears the window down from a shutdown
        // hook, which un-maximizes it for a frame (the resize flash on quit) and
        // then segfaults in the map's draw, which locks Skiko's drawing surface
        // after its X visual is already gone (XVisualIDFromVisual). Nothing needs
        // flushing on the way out: the database commits as it goes.
        onCloseRequest = { Runtime.getRuntime().halt(0) },
        title = "BTC Map",
        // Without this the frame falls back to AWT's Java mascot on Linux.
        icon = painterResource("btc-map.png"),
        // The window manager stays free to remember and restore whatever size
        // the user last chose. The initial default matches Ghostty's 800x600
        // logical pixels and starts centered on the screen.
        state = rememberWindowState(
            size = initialWindowSize,
            position = WindowPosition(Alignment.Center),
        ),
    ) {
        // Skiko's surface stays black until it presents its first frame, and AWT
        // paints the window itself before that. The window is painted in the app
        // background, not the toolkit's default light colour, so the moment
        // before the surface is up looks like the app rather than a glitch.
        val windowBackground = Color(0xFF1B1B1F)
        val windowIcons = remember { windowIconImages() }
        androidx.compose.runtime.SideEffect {
            val awtBackground = java.awt.Color(windowBackground.red, windowBackground.green, windowBackground.blue)
            window.background = awtBackground
            window.contentPane.background = awtBackground
            window.contentPane.components.forEach { it.background = awtBackground }
        }
        // AWT's default single 192 px icon is scaled poorly by some window
        // managers; hand it pre-filtered images for the common titlebar sizes
        // after Compose's own icon update has run.
        LaunchedEffect(window, windowIcons) {
            withFrameNanos { }
            window.setIconImages(windowIcons)
        }

        // The load is already running (see [main]); this only picks up its
        // result. Composing the full UI takes close to a second, so drawing the
        // splash first is what puts the window on screen with the first frame
        // instead of after that composition.
        var startupError by remember { mutableStateOf<String?>(null) }
        val services by produceState<AppServices?>(null) {
            val loaded = try {
                withContext(ioDispatcher) { servicesFuture.get() }
            } catch (t: Throwable) {
                t.printStackTrace()
                startupError = t.message ?: t.toString()
                null
            }
            loaded?.let { refreshDesktopLabels(it.settings) }
            // Keep the splash on screen long enough for the window to map and
            // its first frame to reach the surface before composing the full
            // UI, which takes close to a second and blocks the frame dispatcher.
            while (!window.isShowing) withFrameNanos { }
            delay(800)
            value = loaded
        }
        val app = services
        if (app == null) {
            StartupScreen(startupError)
            return@Window
        }

        val db = app.db
        val settings = app.settings
        val api = app.api
        val nominatimSearch = app.nominatimSearch
        val syncManager = app.syncManager
        val iconFont = app.iconFont
        val imageLoader = app.imageLoader
        val imageHomeDirectory = app.imageHomeDirectory

        // Runs once the first composition has been applied — the closest thing
        // to "a window is on screen" this side of the surface can see. It is
        // what `./devtools run` waits for before it returns control (see
        // cmd_app_run_desktop), so an early failure does not look like a launch.
        LaunchedEffect(Unit) { println("btcmap: first composition committed") }

        // Compose Desktop has no native Wayland backend on Linux: it runs on
        // XWayland, whose AWT toolkit only reports whole-number scales. A 275%
        // session therefore arrives as 200%, so recover the compositor's
        // fractional scale and use it as the density of this window's content.
        // Outside a Wayland session, and on the other platforms, the helper
        // returns the toolkit's value unchanged.
        val toolkitDensity = LocalDensity.current
        val uiDensity = remember(displayScale, toolkitDensity.fontScale) {
            Density(displayScale, toolkitDensity.fontScale)
        }

        // One offline manager per window, mirroring Android's app-scoped one: a
        // download continues across screens and is torn down with the window.
        val pixelRatio = displayScale
        val offlinePacks = remember { MapLibreOfflinePacks(pixelRatio) }
        DisposableEffect(offlinePacks) { onDispose { offlinePacks.dispose() } }
        val mapHost = rememberDesktopAwtMapPresentationHost(window)
        ProvideDesktopMapPresentationHost(mapHost) {
            AppTheme(iconFont = iconFont, density = uiDensity) {
                // The window's own background is white, which shows through the
                // transparent rows of screens like the settings list.
                Surface(modifier = Modifier.fillMaxSize()) {
                    val syncState by syncManager.state.collectAsState()

                    // The map screen owns its own affordances (the search bar's
                    // settings, the chips and the pulse button), so the desktop
                    // keeps no navigation of its own: the settings and the feed
                    // are full-window pages the map opens. The shared
                    // NavController is the back stack those pages push and pop.
                    val nav = rememberNavController(Route.Map)
                    val route = nav.current
                    val scope = rememberCoroutineScope()
                    // The beta AppImage updates itself from the manifest its
                    // deploy publishes. Local runs and release builds carry a
                    // channel other than beta, so they get no updater at all.
                    val buildInfo = remember { DesktopBuildInfo.load() }
                    val appImage = remember { DesktopUpdater.runningAppImage() }
                    val updater = remember(buildInfo, appImage) {
                        if (buildInfo.supportsUpdates && appImage != null) {
                            DesktopUpdater(
                                buildInfo = buildInfo,
                                httpClient = apiHttpClient(USER_AGENT),
                                appImage = appImage,
                            )
                        } else {
                            null
                        }
                    }
                    var availableUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
                    var showUpdateDialog by remember { mutableStateOf(false) }
                    var updateDownloading by remember { mutableStateOf(false) }
                    var updateProgress by remember { mutableStateOf<Double?>(null) }
                    var updateError by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(updater) {
                        if (updater != null) {
                            availableUpdate = runCatching { updater.check() }.getOrNull()
                        }
                    }
                    // The place the sheet is showing, and whether the account has
                    // it saved, which is what the sheet's Save row renders.
                    var selectedPlaceId by remember { mutableStateOf<Long?>(null) }
                    var fullPlaceId by remember { mutableStateOf<Long?>(null) }
                    // The place and reason a report was opened with, if any.
                    var reportPlace by remember { mutableStateOf<Pair<Long, String>?>(null) }
                    var reportType by remember { mutableStateOf<String?>(null) }
                    var bookmarked by remember { mutableStateOf(false) }
                    // The selected place's photo thumbnails, loaded from the image
                    // endpoint the way the Android map does. Empty until they
                    // arrive, and for a place without photos.
                    var selectedPhotos by remember { mutableStateOf<List<PlacePhoto>>(emptyList()) }
                    // Bumped after a photo is deleted to reload the strip.
                    var photosReloadKey by remember { mutableStateOf(0) }
                    // Whether a photo upload is running, so the sheet's add
                    // affordance is disabled and shows a spinner.
                    var addingPhoto by remember { mutableStateOf(false) }
                    LaunchedEffect(selectedPlaceId, photosReloadKey) {
                        val placeId = selectedPlaceId
                        bookmarked = placeId?.let { SavedItems.isPlaceSaved(db, it) } ?: false
                        selectedPhotos = placeId?.let { id ->
                            try {
                                // Off the UI thread: the shared connection's
                                // lock can be held by the sync, and a blocking
                                // read here would freeze the whole window.
                                val user = withContext(ioDispatcher) { db.user.select() }
                                api.getPlaceImages(id).map { image ->
                                    api.toPlacePhoto(
                                        image,
                                        canDelete = user?.canDeletePlaceImage(image) ?: false,
                                        authorName = api.preferredPublicUserName(
                                            image.createdBy,
                                            image.authorName,
                                        ),
                                    )
                                }
                            } catch (t: Throwable) {
                                t.rethrowIfCancellation()
                                emptyList()
                            }
                        } ?: emptyList()
                    }
                    // The place an area screen asked the map to show. Leaving
                    // the map disposes it and coming back rebuilds it, so
                    // opening a place always lands on the map with it selected.
                    var openPlaceId by remember { mutableStateOf<Long?>(null) }
                    // A coordinate a screen asked the map to centre on (a note's
                    // banner), cleared once the map has moved there.
                    var mapFocus by remember { mutableStateOf<Pair<Double, Double>?>(null) }
                    // The marker kinds the map draws, kept here so leaving the
                    // map for another page and returning restores the user's
                    // choices. Exchanges start hidden on a fresh install; toggles
                    // are persisted in settings so a restart keeps the mix too.
                    var visibleMarkerKinds by remember {
                        mutableStateOf(settings.visibleMarkerKinds)
                    }
                    fun setVisibleMarkerKinds(kinds: Set<MarkerKind>) {
                        visibleMarkerKinds = kinds
                        settings.visibleMarkerKinds = kinds
                    }
                    // Where the add-place screen was opened from, and what it is
                    // pre-filled with: blank from the map, a basemap POI's name
                    // and category when added as a merchant.
                    var addPlace by remember { mutableStateOf<AddPlacePrefill?>(null) }
                    // Where the add-note screen was opened from, and what it is
                    // pre-filled with: blank from the map, a basemap POI's name
                    // when added as a note.
                    var addNote by remember { mutableStateOf<AddNotePrefill?>(null) }
                    // Where the add-event screen was opened from, and what it is
                    // pre-filled with: blank from the map, an event to duplicate
                    // from the profile. Its back target is the stack entry below
                    // it, so the map and the profile both return correctly.
                    var addEvent by remember { mutableStateOf<AddEventPrefill?>(null) }
                    // The place a boost or comment payment screen is for.
                    var paymentPlace by remember { mutableStateOf<Pair<Long, String>?>(null) }
                    // The area a chip (or an area search result) opened, and the
                    // event an area row or search result opened. An opened event
                    // returns to the stack entry below it, so the area that listed
                    // it and the map both return correctly.
                    var selectedAreaId by remember { mutableStateOf<Long?>(null) }
                    var claimAreaName by remember { mutableStateOf("") }
                    var issuesAreaName by remember { mutableStateOf("") }
                    var selectedEvent by remember { mutableStateOf<Event?>(null) }
                    // The user record the manage-users search opened. Carried in
                    // state because the search result is not reloadable by id.
                    var selectedUser by remember { mutableStateOf<ManageUserUi?>(null) }
                    // The event whose sheet is open over the map. A selected
                    // event marker or search result shows this sheet instead of
                    // pushing a screen, as the map's place sheet does.
                    var mapSheetEvent by remember { mutableStateOf<Event?>(null) }
                    // The event the edit screen was opened for. Carried in state
                    // because the form seeds itself from the event's fields.
                    var editEvent by remember { mutableStateOf<Event?>(null) }
                    // Whether the form was opened from the event screen rather
                    // than the sheet: its "back to the map" then drops the now
                    // stale event screen too.
                    var editFromEventScreen by remember { mutableStateOf(false) }

                    var isAdmin by remember { mutableStateOf(false) }
                    var canManageEvents by remember { mutableStateOf(false) }
                    var isRoot by remember { mutableStateOf(false) }
                    // Hoisted above the route switch so returning from an event
                    // edit or duplicate lands back on My events rather than the
                    // profile home screen.
                    var profileShowsMyEvents by remember { mutableStateOf(false) }
                    var pendingEventCount by remember { mutableStateOf(0) }
                    // Bumped by a sync that reports the events (or the profile)
                    // changed, so the pending-event count below is refetched
                    // without re-entering the map, as Android's MapRoute does.
                    var pendingEventRefresh by remember { mutableStateOf(0) }
                    // Bumped after a sync changes the data, so the map re-queries
                    // its features rather than leaving them stale until the next
                    // camera move, as Android's MapRoute does.
                    var reloadKey by remember { mutableStateOf(0) }
                    // Bumped when the sync reports a profile change, so the
                    // role-gated buttons below re-derive after a promotion.
                    var userVersion by remember { mutableStateOf(0) }
                    // Whether the signed-in account may open the infrastructure
                    // dashboard. Re-derived whenever the map is (re)entered, a
                    // sync reports a profile change, or a sync finishes (its last
                    // step re-reads the profile), so a sign-in, a sign-out or a
                    // promotion made elsewhere is reflected.
                    LaunchedEffect(route, userVersion, syncState) {
                        if (route == Route.Map || route == Route.EditEvent) {
                            val user = withContext(ioDispatcher) { db.user.select() }
                            isAdmin = user?.isAdmin() == true
                            canManageEvents = user?.canManageEvents() == true
                            isRoot = user?.isRoot() == true
                        }
                    }

                    // The pending-event count is a network read: refetched when
                    // the event-manager role changes, and whenever a sync
                    // reports the events (or the profile) changed, so a newly
                    // submitted or reviewed event updates the button without
                    // re-entering the map.
                    LaunchedEffect(canManageEvents, pendingEventRefresh) {
                        pendingEventCount = if (canManageEvents) {
                            runCatching { api.getPendingEvents().size }.getOrDefault(0)
                        } else {
                            0
                        }
                    }

                    // Started every time the map is (re)entered, as Android's
                    // MapRoute does with its own LaunchedEffect, so returning
                    // from a sub-screen refreshes the data and shows the sync
                    // indicator. startIfIdle() leaves an already running or
                    // queued sync alone, and the job lives on its own scope. The
                    // sync's events bump reloadKey so the map re-queries, and a
                    // profile change bumps userVersion so the buttons re-derive.
                    // Observed for the whole session, not just the map: a screen
                    // opened while a sync is running still needs to hear that the
                    // rows it is showing have changed.
                    LaunchedEffect(Unit) {
                        syncManager.events.collect { event ->
                            reloadKey++
                            if (event == SyncEvent.UserChanged) userVersion++
                            if (event == SyncEvent.EventsChanged || event == SyncEvent.UserChanged) {
                                pendingEventRefresh++
                            }
                        }
                    }
                    LaunchedEffect(route) {
                        if (route == Route.Map) syncManager.startIfIdle()
                    }

                    // Bumped by the infrastructure dashboard's toolbar refresh.
                    var infraRefreshKey by remember { mutableStateOf(0) }
                    var infraRefreshInterval by remember {
                        mutableStateOf(InfraRefreshInterval.Off)
                    }
                    var infraActionState by remember {
                        mutableStateOf(InfraDashboardActionState.Hidden)
                    }

                    // The bundled style, shared by the map and the add-place map.
                    // Its sprite and glyph URLs are served from the app's
                    // resources (the style itself references them with Android's
                    // asset:// scheme, which the Compose map cannot read).
                    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
                    val styleAsset = settings.mapStyle.bundledStyleAsset(darkSystemTheme = darkTheme)
                    val styleJson = remember(styleAsset) { bundledStyleJson(styleAsset) }
                    // The attribution colour follows the map style's light/dark
                    // tone, shared by the main map and the add-place map.
                    val attributionColor = if (settings.mapStyle.isDark(darkTheme)) {
                        Color.White
                    } else {
                        Color.Black.copy(alpha = 0.8f)
                    }

                    // The map is the root and is kept composed once it has been
                    // shown, so returning to it from another screen does not
                    // rebuild the MapLibre map and its render session (a blank few
                    // seconds). The switch below draws every other screen on top,
                    // and the scrim in between keeps taps and scrolls off the map
                    // behind.
                    var mapShown by remember { mutableStateOf(false) }
                    LaunchedEffect(route) { if (route == Route.Map) mapShown = true }
                    if (route == Route.Map || mapShown) {
                        MapScreen(
                            db = db,
                            openPlaceId = openPlaceId,
                            // Reopen the place that was selected before leaving
                            // the map, so returning from the report form keeps it.
                            initialPlaceId = selectedPlaceId,
                            openTarget = mapFocus,
                            // A focus target only ever comes from a note's
                            // banner, so reveal the notes kind to show it.
                            openTargetMarkerKind = if (mapFocus != null) MarkerKind.Notes else null,
                            onOpenTargetConsumed = { mapFocus = null },
                            styleUrl = HOSTED_STYLE_URL,
                            styleJson = styleJson,
                            // Reopen where the user left the map, like Android.
                            initialLat = settings.mapCenterLat,
                            initialLon = settings.mapCenterLon,
                            initialZoom = settings.mapZoom,
                            initialBearing = settings.mapBearing,
                            initialTilt = settings.mapTilt,
                            // The user's verification window and colour choices
                            // come from the shared settings, so the desktop map
                            // honours the same screen Android does.
                            minVerifiedAt = settings.verifiedFilterMinVerifiedAt(),
                            palette = markerPalette(settings),
                            areaChipPalette = areaChipPalette(settings),
                            apiUrl = API_URL,
                            usingOpenFreeMap = true,
                            visibleMarkerKinds = visibleMarkerKinds,
                            onMarkerKindsChange = { setVisibleMarkerKinds(it) },
                            mapRotationEnabled = settings.mapRotationEnabled,
                            mapTiltEnabled = settings.mapTiltEnabled,
                            globeMode = settings.globeMode,
                            showAttribution = settings.showAttribution,
                            syncVisible = syncState != SyncState.Idle,
                            updateVisible = availableUpdate != null,
                            onUpdateClick = { showUpdateDialog = true },
                            reloadKey = reloadKey,
                            iconFont = iconFont,
                            placeSheetStrings = PLACE_SHEET_STRINGS,
                            // The sheet is a dialog on the desktop, so the share
                            // action confirms the copy under the header (a
                            // snackbar would sit behind it).
                            placeShareConfirmation = STRINGS["place_link_copied"],
                            placeSheetActive = route == Route.Map,
                            noteSheetLabels = LABELS.noteSheet,
                            poiSheetLabels = LABELS.poiSheet,
                            onEditNote = { id, text ->
                                Notes.updateText(api, db, id, text)
                            },
                            onEditNoteIcon = { id, icon ->
                                Notes.updateIcon(api, db, id, icon)
                                reloadKey++
                            },
                            onDeleteNote = { id ->
                                Notes.delete(api, db, id)
                                reloadKey++
                            },
                            attributionText = LABELS.osmAttribution,
                            attributionTextColor = attributionColor,
                            searchActions = SearchActions(onSettings = { nav.push(Route.Settings) }),
                            onAddPlace = { lat, lon ->
                                addPlace = AddPlacePrefill(lat = lat, lon = lon)
                                if (settings.authorized) {
                                    nav.push(Route.AddPlace)
                                } else {
                                    profileShowsMyEvents = false
                                    nav.push(Route.Account)
                                }
                            },
                            onAddEvent = { lat, lon ->
                                addEvent = AddEventPrefill(lat = lat, lon = lon)
                                if (settings.authorized) {
                                    nav.push(Route.AddEvent)
                                } else {
                                    profileShowsMyEvents = false
                                    nav.push(Route.Account)
                                }
                            },
                            onAddNote = { lat, lon ->
                                addNote = AddNotePrefill(lat = lat, lon = lon)
                                if (settings.authorized) {
                                    nav.push(Route.AddNote)
                                } else {
                                    profileShowsMyEvents = false
                                    nav.push(Route.Account)
                                }
                            },
                            onAddPlaceFromPoi = { poi ->
                                addPlace = AddPlacePrefill(
                                    lat = poi.lat,
                                    lon = poi.lon,
                                    name = poi.name,
                                    category = poi.categoryToken().orEmpty(),
                                )
                                if (settings.authorized) {
                                    nav.push(Route.AddPlace)
                                } else {
                                    profileShowsMyEvents = false
                                    nav.push(Route.Account)
                                }
                            },
                            onAddNoteFromPoi = { poi ->
                                addNote = AddNotePrefill(lat = poi.lat, lon = poi.lon, text = poi.name)
                                if (settings.authorized) {
                                    nav.push(Route.AddNote)
                                } else {
                                    profileShowsMyEvents = false
                                    nav.push(Route.Account)
                                }
                            },
                            onOpenUrl = { openUrl(it) },
                            addLocationLabels = ADD_LOCATION_LABELS,
                            locationErrorLabels = LABELS.mapLocationError,
                            mapContextMenuLabels = LABELS.mapContextMenu,
                            onCopyCoordinates = { copyToClipboard(it) },
                            // A right-click offers the same add-location choices
                            // as the search field's action, plus copying the
                            // point's coordinates, at the clicked point.
                            contextMenuOnSecondaryClick = true,
                            onOpenInfra = if (isAdmin) {
                                { nav.push(Route.Infra) }
                            } else {
                                null
                            },
                            onOpenEventReview = if (canManageEvents) {
                                { nav.push(Route.EventReview) }
                            } else {
                                null
                            },
                            infraContentDescription = LABELS.infraTitle,
                            eventReviewContentDescription = LABELS.eventReviewTitle,
                            pendingEventCount = pendingEventCount,
                            bookmarked = bookmarked,
                            photos = selectedPhotos,
                            addingPhoto = addingPhoto,
                            onDeletePhoto = { photo ->
                                scope.launch {
                                    try {
                                        api.deletePlaceImage(photo.placeId, photo.imageId)
                                    } catch (t: Throwable) {
                                        t.rethrowIfCancellation()
                                    }
                                    photosReloadKey++
                                }
                            },
                            onPlaceSelected = { selectedPlaceId = it.id },
                            onPlaceDismissed = {
                                selectedPlaceId = null
                                openPlaceId = null
                            },
                            onOpenPlaceFullScreen = { place ->
                                selectedPlaceId = null
                                fullPlaceId = place.id
                                nav.push(Route.Place)
                            },
                            loadCommentAuthor = { id -> api.getPublicUser(id).preferredName },
                            loadCommentAvatarUrl = { id -> api.commentAuthorAvatarUrl(id) },
                            loadPlaceHistory = { id ->
                                api.getPlaceHistory(
                                    placeId = id.toString(),
                                    days = 3650,
                                    limit = 1000,
                                )
                            },
                            loadOsmUserAvatar = { id -> api.getOsmUserAvatarUrl(id) },
                            onPlaceAction = { place, action ->
                                when (action) {
                                    // Verify and Report are the same form, one
                                    // with the reason already chosen.
                                    PlaceAction.Verify, PlaceAction.Report -> {
                                        selectedPlaceId = null
                                        if (settings.authorized) {
                                            reportPlace = place.id to place.name.orEmpty()
                                            reportType = if (action == PlaceAction.Verify) {
                                                "verified"
                                            } else {
                                                null
                                            }
                                            nav.push(Route.Report)
                                        } else {
                                            profileShowsMyEvents = false
                                            nav.push(Route.Account)
                                        }
                                    }

                                    // Saving is the one sheet action that needs a
                                    // session but no screen of its own.
                                    PlaceAction.ToggleBookmark -> {
                                        if (settings.authorized) {
                                            scope.launch {
                                                SavedItems.togglePlace(api, db, place.id, place.name.orEmpty())
                                                bookmarked = SavedItems.isPlaceSaved(db, place.id)
                                            }
                                        } else {
                                            selectedPlaceId = null
                                            profileShowsMyEvents = false
                                            nav.push(Route.Account)
                                        }
                                    }

                                    // The sats-paid actions open their own
                                    // payment screens; no session is needed, the
                                    // Lightning payment is the gate.
                                    PlaceAction.Boost -> {
                                        selectedPlaceId = null
                                        paymentPlace = place.id to place.name.orEmpty()
                                        nav.push(Route.Boost)
                                    }

                                    PlaceAction.AddComment -> {
                                        selectedPlaceId = null
                                        paymentPlace = place.id to place.name.orEmpty()
                                        nav.push(Route.AddComment)
                                    }

                                    // Adding a place photo needs a session and a
                                    // file picker, so it lives here rather than in
                                    // the link-only handlePlaceAction.
                                    PlaceAction.AddPhoto -> {
                                        if (!settings.authorized) {
                                            selectedPlaceId = null
                                            profileShowsMyEvents = false
                                            nav.push(Route.Account)
                                        } else {
                                            // Mark busy before launching so the
                                            // spinner is painted, then wait a
                                            // frame: the modal file dialog blocks
                                            // the UI thread, so without the
                                            // yield the add tile would still show
                                            // its glyph over it.
                                            addingPhoto = true
                                            scope.launch {
                                                try {
                                                    withFrameNanos { }
                                                    placePhotoPicker(window).invoke()
                                                        .firstOrNull()
                                                        ?.let { bytes ->
                                                            api.addPlaceImage(place.id, bytes)
                                                            photosReloadKey++
                                                        }
                                                } catch (t: Throwable) {
                                                    t.rethrowIfCancellation()
                                                    println("desktop: could not add photo: ${t.message}")
                                                } finally {
                                                    addingPhoto = false
                                                }
                                            }
                                        }
                                    }

                                    else -> handlePlaceAction(place, action)
                                }
                            },
                            onSelectEvent = { event ->
                                mapSheetEvent = event
                            },
                            onSelectArea = { areaId ->
                                selectedAreaId = areaId
                                nav.push(Route.Area)
                            },
                            onCameraIdle = { camera ->
                                // Remember the camera for the next launch, as
                                // Android's map route does.
                                settings.saveMapCamera(
                                    lat = camera.lat,
                                    lon = camera.lon,
                                    zoom = camera.zoom,
                                    bearing = camera.bearing,
                                    tilt = camera.tilt,
                                )
                            },
                            formatDistance = LABELS.formatDistance,
                            nominatimSearch = nominatimSearch,
                            searchPlaceholder = LABELS.searchHint,
                            searchEmptyMessage = LABELS.searchNoResults,
                            nominatimHeader = STRINGS["search_openstreetmap"],
                        )
                    }
                    val pendingUpdate = availableUpdate
                    if (showUpdateDialog && pendingUpdate != null) {
                        AlertDialog(
                            onDismissRequest = {
                                if (!updateDownloading) {
                                    showUpdateDialog = false
                                    updateError = null
                                }
                            },
                            title = { Text(STRINGS["update_available"]) },
                            text = {
                                Column {
                                    Text(
                                        STRINGS.format(
                                            "update_available_description_beta",
                                            desktopBuildStamp(buildInfo.buildTime, buildInfo.versionName),
                                            desktopBuildStamp(
                                                pendingUpdate.buildTime,
                                                pendingUpdate.versionName,
                                            ),
                                        ),
                                    )
                                    if (updateDownloading) {
                                        val progress = updateProgress
                                        if (progress == null) {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 12.dp),
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                progress = { progress.toFloat() },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 12.dp),
                                            )
                                        }
                                    }
                                    updateError?.let { message ->
                                        Text(
                                            text = message,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(top = 12.dp),
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    enabled = !updateDownloading,
                                    onClick = {
                                        val current = updater
                                        if (current != null) {
                                            updateDownloading = true
                                            updateProgress = null
                                            updateError = null
                                            scope.launch {
                                                val result = current.install(pendingUpdate) { fraction ->
                                                    updateProgress = fraction
                                                }
                                                updateDownloading = false
                                                result.fold(
                                                    onSuccess = {
                                                        if (current.restart()) {
                                                            // The restart helper waits for this
                                                            // process to exit before exec'ing the
                                                            // new AppImage; halting also skips the
                                                            // window teardown (see onCloseRequest).
                                                            Runtime.getRuntime().halt(0)
                                                        } else {
                                                            updateError =
                                                                STRINGS["could_not_restart_update"]
                                                        }
                                                    },
                                                    onFailure = { t ->
                                                        t.rethrowIfCancellation()
                                                        updateError = STRINGS["could_not_update_appimage"]
                                                    },
                                                )
                                            }
                                        }
                                    },
                                ) {
                                    Text(STRINGS["update"])
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    enabled = !updateDownloading,
                                    onClick = {
                                        showUpdateDialog = false
                                        updateError = null
                                    },
                                ) {
                                    Text(STRINGS["ignore"])
                                }
                            },
                        )
                    }
                    if (route != Route.Map) {
                        // While another screen is on top, swallow taps and
                        // scrolls so they cannot reach the kept-alive map behind;
                        // the opaque fill also hides it.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface)
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent().changes.forEach { it.consume() }
                                        }
                                    }
                                },
                        )
                    }
                    when (route) {
                        // The map is drawn above, before the switch.
                        Route.Map -> Unit

                        Route.Report -> ScreenPage(
                            title = reportPlace?.second?.ifBlank { STRINGS["report_a_place"] } ?: STRINGS["report_a_place"],
                            onBack = { nav.pop() },
                        ) {
                            ReportPlaceScreen(
                                initialType = reportType,
                                labels = REPORT_LABELS,
                                submit = { draft ->
                                    api.submitReport(placeId = reportPlace?.first ?: 0L, draft = draft)
                                },
                                pickPhotos = reportPhotoPicker(window),
                                onBack = { nav.pop() },
                            )
                        }

                        // The shared screen draws its own top bar and back
                        // affordance, so the route is the screen itself, not a
                        // ScreenPage wrapping it.
                        Route.AddPlace -> AddPlaceScreen(
                            lat = addPlace?.lat ?: 0.0,
                            lon = addPlace?.lon ?: 0.0,
                            styleUrl = HOSTED_STYLE_URL,
                            styleJson = styleJson,
                            labels = ADD_PLACE_LABELS,
                            iconFont = iconFont,
                            palette = markerPalette(settings),
                            submit = { draft ->
                                api.submitPlace(
                                    lat = draft.lat,
                                    lon = draft.lon,
                                    category = draft.category,
                                    name = draft.name,
                                    address = draft.address.takeIf { it.isNotEmpty() },
                                    website = draft.website.takeIf { it.isNotEmpty() },
                                    description = draft.description.takeIf { it.isNotEmpty() },
                                )
                            },
                            onBack = { nav.pop() },
                            initialName = addPlace?.name.orEmpty(),
                            initialCategory = addPlace?.category.orEmpty(),
                        )

                        Route.AddEvent -> AddEventScreen(
                            lat = addEvent?.lat ?: 0.0,
                            lon = addEvent?.lon ?: 0.0,
                            styleUrl = HOSTED_STYLE_URL,
                            styleJson = styleJson,
                            labels = ADD_EVENT_LABELS,
                            iconFont = iconFont,
                            palette = markerPalette(settings),
                            osmSearch = nominatimSearch.toOsmPlaceSearch(),
                            initialName = addEvent?.name.orEmpty(),
                            initialWebsite = addEvent?.website.orEmpty(),
                            initialStartsAt = addEvent?.startsAt?.toLocalDateTimeOrNull(),
                            initialEndsAt = addEvent?.endsAt?.toLocalDateTimeOrNull(),
                            initialDescription = addEvent?.description.orEmpty(),
                            initialType = addEvent?.type.orEmpty(),
                            initialOsmId = addEvent?.placeOsmId.orEmpty(),
                            submit = { draft ->
                                api.submitEvent(
                                    lat = draft.lat,
                                    lon = draft.lon,
                                    name = draft.name,
                                    website = draft.website,
                                    startsAt = draft.startsAt,
                                    endsAt = draft.endsAt,
                                    placeOsmId = draft.placeOsmId,
                                    description = draft.description,
                                    type = draft.type,
                                )
                            },
                            onBack = { nav.pop() },
                        )

                        Route.EditEvent -> editEvent?.let { event ->
                            var owner by remember(event.id) { mutableStateOf(event.submittedBy) }
                            // Roots get the owner from the server too, so an
                            // attribution changed after the cache sync is current.
                            LaunchedEffect(event.id, isRoot) {
                                if (!isRoot) return@LaunchedEffect
                                try {
                                    owner = api.getEvent(event.id, status = "all").submittedBy
                                } catch (t: Throwable) {
                                    t.rethrowIfCancellation()
                                }
                            }
                            AddEventScreen(
                                lat = event.lat,
                                lon = event.lon,
                                styleUrl = HOSTED_STYLE_URL,
                                styleJson = styleJson,
                                labels = EDIT_EVENT_LABELS,
                                iconFont = iconFont,
                                palette = markerPalette(settings),
                                osmSearch = nominatimSearch.toOsmPlaceSearch(),
                                initialSubmittedBy = owner,
                                canReassignOwner = isRoot,
                                searchUsers = if (isRoot) {
                                    { query ->
                                        withContext(ioDispatcher) {
                                            api.searchUsers(query).map { user ->
                                                EventAuthor(user.id, user.preferredName)
                                            }
                                        }
                                    }
                                } else {
                                    null
                                },
                                initialName = event.name,
                                initialWebsite = event.website?.toString().orEmpty(),
                                initialStartsAt = event.startsAt.toDeviceLocalDateTime(),
                                initialEndsAt = event.endsAt?.toDeviceLocalDateTime(),
                                initialDescription = event.description.orEmpty(),
                                initialType = event.type,
                                initialOsmId = event.placeOsmId.orEmpty(),
                                submit = { draft ->
                                    val changes = draft.changedFieldsFrom(event)
                                    api.editEvent(
                                        id = event.id,
                                        lat = changes.lat,
                                        lon = changes.lon,
                                        name = changes.name,
                                        website = changes.website,
                                        startsAt = changes.startsAt,
                                        endsAt = changes.endsAt,
                                        placeOsmId = changes.placeOsmId,
                                        description = changes.description,
                                        type = changes.type,
                                        submittedBy = changes.submittedBy,
                                        clearSubmittedBy = changes.submittedByChanged &&
                                            changes.submittedBy == null,
                                        updateEndsAt = changes.endsAtChanged,
                                        updatePlaceOsmId = changes.placeOsmIdChanged,
                                        updateDescription = changes.descriptionChanged,
                                    )
                                },
                                onBack = {
                                    if (editFromEventScreen) {
                                        nav.pop()
                                        nav.pop()
                                    } else {
                                        nav.pop()
                                    }
                                },
                            )
                        }

                        Route.AddNote -> AddNoteScreen(
                            lat = addNote?.lat ?: 0.0,
                            lon = addNote?.lon ?: 0.0,
                            styleUrl = HOSTED_STYLE_URL,
                            styleJson = styleJson,
                            labels = ADD_NOTE_LABELS,
                            iconFont = iconFont,
                            palette = markerPalette(settings),
                            submit = { draft ->
                                api.createNote(
                                    lat = draft.lat,
                                    lon = draft.lon,
                                    text = draft.text,
                                    icon = draft.icon,
                                    public = draft.public,
                                )
                            },
                            onBack = { nav.pop() },
                            initialText = addNote?.text.orEmpty(),
                            // A new note is only visible with the notes kind, so
                            // return to the map at once and reveal it rather than
                            // showing the in-place confirmation.
                            onSubmitted = {
                                if (MarkerKind.Notes !in visibleMarkerKinds) {
                                    setVisibleMarkerKinds(visibleMarkerKinds + MarkerKind.Notes)
                                }
                                nav.pop()
                            },
                        )

                        Route.AddComment -> ScreenPage(
                            title = paymentPlace?.second?.ifBlank { LABELS.addCommentTitle } ?: LABELS.addCommentTitle,
                            onBack = { nav.pop() },
                        ) {
                            CommentScreen(
                                api = api,
                                placeId = paymentPlace?.first ?: 0L,
                                labels = COMMENT_LABELS,
                                onPay = { openUrl("lightning:$it") },
                                onCopy = { copyToClipboard(it) },
                                onBack = { nav.pop() },
                                onPosted = {
                                    try {
                                        syncManager.syncComments()
                                    } finally {
                                        nav.pop()
                                    }
                                },
                            )
                        }

                        Route.Boost -> ScreenPage(
                            title = paymentPlace?.second?.ifBlank { LABELS.boostTitle } ?: LABELS.boostTitle,
                            onBack = { nav.pop() },
                        ) {
                            BoostScreen(
                                api = api,
                                placeId = paymentPlace?.first ?: 0L,
                                labels = BOOST_LABELS,
                                onPosted = { syncManager.start() },
                                onPay = { openUrl("lightning:$it") },
                                onCopy = { copyToClipboard(it) },
                                onBack = { nav.pop() },
                            )
                        }

                        Route.Infra -> ScreenPage(
                            title = LABELS.infraTitle,
                            onBack = { nav.pop() },
                            actions = {
                                InfraDashboardActions(
                                    actionState = infraActionState,
                                    interval = infraRefreshInterval,
                                    onIntervalChange = { infraRefreshInterval = it },
                                    onRefresh = { infraRefreshKey++ },
                                    refreshLabel = LABELS.refresh,
                                    intervalLabel = LABELS.infraRefreshIntervalName,
                                )
                            },
                        ) {
                            InfraDashboardScreen(
                                load = { api.getDashboard() },
                                refreshKey = infraRefreshKey,
                                autoRefreshInterval = infraRefreshInterval.period,
                                onOpenUrl = { openUrl(it) },
                                onActionStateChange = { infraActionState = it },
                            )
                        }

                        Route.EventReview -> EventReviewScreen(
                            labels = EVENT_REVIEW_LABELS,
                            load = { loadPendingEventUi(api) },
                            approve = { api.setEventStatus(it.id, "live") },
                            reject = { api.setEventStatus(it.id, "rejected") },
                            onOpenUrl = { openUrl(it) },
                            onBack = { nav.pop() },
                            title = LABELS.eventReviewTitle,
                            iconFont = iconFont,
                            map = { event, mapModifier ->
                                EventMiniMap(
                                    lat = event.lat,
                                    lon = event.lon,
                                    styleUrl = HOSTED_STYLE_URL,
                                    styleJson = styleJson,
                                    palette = markerPalette(settings),
                                    modifier = mapModifier,
                                    eventType = event.type,
                                )
                            },
                        )

                        Route.Settings -> ScreenPage(
                            title = LABELS.settingsTitle,
                            onBack = { nav.pop() },
                        ) {
                            SettingsPage(
                                settings = settings,
                                db = db,
                                labels = SETTINGS_PAGE_LABELS,
                                api = api,
                                versionLabel = updater?.versionLabel,
                                onCheckForUpdates = { onResult ->
                                    updater?.let { current ->
                                        scope.launch {
                                            try {
                                                val update = current.check()
                                                availableUpdate = update
                                                if (update != null) {
                                                    showUpdateDialog = true
                                                } else {
                                                    onResult(STRINGS["you_are_up_to_date"])
                                                }
                                            } catch (t: Throwable) {
                                                t.rethrowIfCancellation()
                                                onResult(STRINGS["could_not_check_for_updates"])
                                            }
                                        }
                                    }
                                },
                                onOpenAccount = {
                                    profileShowsMyEvents = false
                                    nav.push(Route.Account)
                                },
                                onOpenColors = { nav.push(Route.Colors) },
                                onOpenDbStats = { nav.push(Route.DbStats) },
                                onOpenImageStats = { nav.push(Route.ImageStats) },
                                onOpenManageUsers = { nav.push(Route.ManageUsers) },
                                onOpenManageAreas = { nav.push(Route.ManageAreas) },
                                onOpenManageComments = { nav.push(Route.ManageComments) },
                                onOpenManagePlaceImages = { nav.push(Route.ManagePlaceImages) },
                                onOpenManageSubmissions = { nav.push(Route.ManageSubmissions) },
                                onLanguageChanged = { refreshDesktopLabels(settings) },
                            )
                        }

                        Route.ManageUsers -> ScreenPage(
                            title = LABELS.manageUsersTitle,
                            onBack = { nav.pop() },
                        ) {
                            ManageUsersScreen(
                                labels = LABELS.manageUsers,
                                search = { query ->
                                    withContext(ioDispatcher) {
                                        api.searchUsers(query).map { user ->
                                            user.toManageUserUi(avatarUrl = api.avatarThumbnailUrl(user.id))
                                        }
                                    }
                                },
                                onUserClick = { user ->
                                    selectedUser = user
                                    nav.push(Route.UserAdmin)
                                },
                            )
                        }

                        Route.UserAdmin -> {
                            val user = selectedUser
                            if (user == null) {
                                LaunchedEffect(Unit) { nav.pop() }
                            } else {
                                UserAdminPage(
                                    user = user,
                                    labels = LABELS,
                                    loadCaller = {
                                        withContext(ioDispatcher) {
                                            db.user.select()?.let { CallerRoles(it.id, it.roles) }
                                                ?: CallerRoles(id = -1L, roles = emptyList())
                                        }
                                    },
                                    loadAreaName = { id ->
                                        withContext(ioDispatcher) {
                                            db.area.selectById(id)?.getLocalizedName()?.ifBlank { null }
                                        }
                                    },
                                    loadAreas = {
                                        withContext(ioDispatcher) {
                                            db.area.selectAll().map {
                                                GeofenceAreaUi(
                                                    id = it.id,
                                                    name = it.getLocalizedName().ifBlank { STRINGS["earth"] },
                                                    type = it.type,
                                                )
                                            }
                                        }
                                    },
                                    updateRoles = { userId, roles ->
                                        withContext(ioDispatcher) {
                                            api.updateUser(userId, roles = roles).toManageUserUi()
                                        }
                                    },
                                    updateGeofence = { userId, geofence ->
                                        withContext(ioDispatcher) {
                                            api.updateUser(userId, geofence = geofence).toManageUserUi()
                                        }
                                    },
                                    onBack = { nav.pop() },
                                )
                            }
                        }

                        Route.ManageAreas -> {
                            // A geofenced account may only edit the areas in its
                            // geofence, so the screen hides its search and lists
                            // just those; read once per visit.
                            val geofence = remember {
                                runBlocking { db.user.select()?.geofence ?: emptyList() }
                            }
                            ScreenPage(
                                title = LABELS.manageAreasTitle,
                                onBack = { nav.pop() },
                            ) {
                                ManageAreasScreen(
                                    labels = LABELS.manageAreas,
                                    load = {
                                        withContext(ioDispatcher) { db.area.selectAll() }
                                    },
                                    onAreaClick = { area ->
                                        selectedAreaId = area.id
                                        nav.push(Route.AreaAdmin)
                                    },
                                    geofence = geofence,
                                )
                            }
                        }

                        Route.ManageComments -> ScreenPage(
                            title = LABELS.manageCommentsTitle,
                            onBack = { nav.pop() },
                        ) {
                            val commentsLabels = LABELS.manageComments
                            ManageCommentsScreen(
                                labels = commentsLabels,
                                load = { offset, limit ->
                                    withContext(ioDispatcher) {
                                        api.searchComments(
                                            includeDeleted = true,
                                            limit = limit,
                                            offset = offset,
                                        ).map { comment ->
                                            val place = db.place.selectById(comment.placeId)
                                            ManageCommentUi(
                                                id = comment.id,
                                                placeId = comment.placeId,
                                                placeName = place?.getLocalizedName()
                                                    ?: commentsLabels.unknownPlace(comment.placeId),
                                                text = comment.comment,
                                                createdAt = comment.createdAt,
                                                deleted = comment.deletedAt != null,
                                                placeMarker = place?.toMarker(),
                                            )
                                        }
                                    }
                                },
                                delete = { comment -> api.deleteComment(comment.id) },
                                restore = { comment -> api.restoreComment(comment.id) },
                                overviewMap = { comments, fitComments, selectedId, onSelect, onDeselect, mapModifier ->
                                    CommentsMap(
                                        points = comments.mapNotNull { comment ->
                                            comment.placeMarker?.let { CommentMapPoint(comment.id, it) }
                                        },
                                        fitPoints = fitComments.mapNotNull { comment ->
                                            comment.placeMarker?.let { CommentMapPoint(comment.id, it) }
                                        },
                                        selectedId = selectedId,
                                        styleUrl = HOSTED_STYLE_URL,
                                        styleJson = styleJson,
                                        palette = markerPalette(settings),
                                        onSelect = onSelect,
                                        onDeselect = onDeselect,
                                        fallbackCamera = CameraPosition(
                                            center = Position(settings.mapCenterLon, settings.mapCenterLat),
                                            zoom = settings.mapZoom,
                                            bearing = settings.mapBearing,
                                            pitch = settings.mapTilt,
                                        ),
                                        modifier = mapModifier,
                                    )
                                },
                            )
                        }

                        Route.ManagePlaceImages -> ScreenPage(
                            title = LABELS.managePlaceImagesTitle,
                            onBack = { nav.pop() },
                        ) {
                            ManagePlaceImagesScreen(
                                labels = LABELS.managePlaceImages,
                                load = {
                                    withContext(ioDispatcher) {
                                        api.getRecentPlaceImages().map { image ->
                                            ManagePlaceImageUi(
                                                placeId = image.placeId,
                                                imageId = image.id,
                                                thumbnailUrl = api.placeImageUrl(
                                                    placeId = image.placeId,
                                                    imageId = image.id,
                                                    width = PLACE_PHOTO_THUMBNAIL_SIZE,
                                                    height = PLACE_PHOTO_THUMBNAIL_SIZE,
                                                ),
                                                fullUrl = api.placeImageUrl(
                                                    placeId = image.placeId,
                                                    imageId = image.id,
                                                    width = PLACE_PHOTO_FULL_SIZE,
                                                    height = PLACE_PHOTO_FULL_SIZE,
                                                ),
                                                placeName = db.place.selectById(image.placeId)
                                                    ?.getLocalizedName()
                                                    ?: LABELS.managePlaceImages.unknownPlace(image.placeId),
                                                uploaderName = api.preferredPublicUserName(
                                                    image.createdBy,
                                                    image.authorName,
                                                ),
                                                createdAt = image.createdAt,
                                                uploaderAvatarUrl = image.createdBy?.let { api.avatarThumbnailUrl(it) },
                                            )
                                        }
                                    }
                                },
                                delete = { image ->
                                    api.deletePlaceImage(image.placeId, image.imageId)
                                },
                            )
                        }

                        Route.ManageSubmissions -> {
                            val filterState = rememberManageSubmissionsFilterState(
                                loadAreas = {
                                    withContext(ioDispatcher) {
                                        db.area.selectAll().map { area ->
                                            ManageSubmissionAreaUi(
                                                id = area.id,
                                                name = area.getLocalizedName().ifBlank {
                                                    LABELS.manageSubmissions.earth
                                                },
                                                geometry = area.geoJsonGeometry(),
                                            )
                                        }
                                    }
                                },
                            )
                            ScreenPage(
                                title = manageSubmissionsActionBarTitle(
                                    title = LABELS.manageSubmissionsTitle,
                                    labels = LABELS.manageSubmissions,
                                    state = filterState,
                                ),
                                onBack = { nav.pop() },
                                actions = {
                                    ManageSubmissionsFilterActions(
                                        state = filterState,
                                        labels = LABELS.manageSubmissions,
                                    )
                                },
                            ) {
                                ManageSubmissionsScreen(
                                    labels = LABELS.manageSubmissions,
                                    load = {
                                        withContext(ioDispatcher) {
                                            api.getOpenPlaceSubmissions().map { submission ->
                                                ManageSubmissionUi(
                                                    id = submission.id,
                                                    origin = submission.origin,
                                                    name = submission.name,
                                                    category = submission.category,
                                                    lat = submission.lat,
                                                    lon = submission.lon,
                                                    createdAt = submission.createdAt,
                                                    ticketUrl = submission.ticketUrl,
                                                )
                                            }
                                        }
                                    },
                                    filterState = filterState,
                                    map = { submission, mapModifier ->
                                        SubmissionMiniMap(
                                            lat = submission.lat,
                                            lon = submission.lon,
                                            styleUrl = HOSTED_STYLE_URL,
                                            styleJson = styleJson,
                                            palette = markerPalette(settings),
                                            modifier = mapModifier,
                                        )
                                    },
                                    overviewMap = { submissions, fitSubmissions, selectedId, onSelect, onDeselect, mapModifier ->
                                        SubmissionsMap(
                                            points = submissions.map {
                                                SubmissionMapPoint(it.id, it.lat, it.lon)
                                            },
                                            fitPoints = fitSubmissions.map {
                                                SubmissionMapPoint(it.id, it.lat, it.lon)
                                            },
                                            selectedId = selectedId,
                                            styleUrl = HOSTED_STYLE_URL,
                                            styleJson = styleJson,
                                            palette = markerPalette(settings),
                                            fallbackCamera = CameraPosition(
                                                center = Position(
                                                    settings.mapCenterLon,
                                                    settings.mapCenterLat,
                                                ),
                                                zoom = settings.mapZoom,
                                                bearing = settings.mapBearing,
                                                pitch = settings.mapTilt,
                                            ),
                                            onSelect = onSelect,
                                            onDeselect = onDeselect,
                                            modifier = mapModifier,
                                        )
                                    },
                                    onOpenTicket = { openUrl(it) },
                                )
                            }
                        }

                        Route.AreaAdmin -> {
                            val areaId = selectedAreaId
                            if (areaId == null) {
                                LaunchedEffect(Unit) { nav.pop() }
                            } else {
                                AreaAdminPage(
                                    areaId = areaId,
                                    labels = LABELS,
                                    load = {
                                        withContext(ioDispatcher) { db.area.selectById(areaId) }
                                    },
                                    verify = { id, date ->
                                        api.verifyArea(id, date)
                                        withContext(ioDispatcher) {
                                            db.area.selectById(id)?.let {
                                                db.area.insert(listOf(it.copy(verifiedAt = date)))
                                            }
                                        }
                                    },
                                    rename = { name ->
                                        api.setAreaName(areaId, name)
                                        withContext(ioDispatcher) {
                                            db.area.selectById(areaId)?.let {
                                                db.area.insert(listOf(it.copy(name = name)))
                                            }
                                        }
                                    },
                                    updateDescription = { description ->
                                        api.setAreaDescription(areaId, description)
                                        withContext(ioDispatcher) {
                                            db.area.selectById(areaId)?.let {
                                                db.area.insert(
                                                    listOf(it.copy(description = description)),
                                                )
                                            }
                                        }
                                    },
                                    onBack = { nav.pop() },
                                    onOpenUrl = { openUrl(it) },
                                    map = { area ->
                                        AreaPreviewMap(
                                            area = area,
                                            styleUrl = HOSTED_STYLE_URL,
                                            styleJson = styleJson,
                                            borderColor = markerPalette(settings).markerBackground,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    },
                                )
                            }
                        }

                        Route.Colors -> ScreenPage(
                            title = LABELS.colorsTitle,
                            onBack = { nav.pop() },
                        ) {
                            ColorsPage(settings = settings, labels = COLORS_PAGE_LABELS)
                        }

                        Route.ImageStats -> {
                            var refreshKey by remember { mutableStateOf(0) }
                            var errorMessage by remember { mutableStateOf<String?>(null) }
                            ScreenPage(
                                title = LABELS.imageStatsTitle,
                                onBack = { nav.pop() },
                                actions = {
                                    IconButton(onClick = { refreshKey++ }) {
                                        MaterialSymbol(
                                            glyph = "refresh",
                                            contentDescription = LABELS.refresh,
                                        )
                                    }
                                },
                            ) {
                                ImageStatsPage(
                                    imageLoader = imageLoader,
                                    homeDirectory = imageHomeDirectory,
                                    labels = LABELS.imageStats,
                                    refreshKey = refreshKey,
                                    onError = { error ->
                                        errorMessage = error.message ?: error.toString()
                                    },
                                )
                            }
                            errorMessage?.let { message ->
                                AlertDialog(
                                    onDismissRequest = { errorMessage = null },
                                    confirmButton = {
                                        TextButton(onClick = { errorMessage = null }) {
                                            Text(LABELS.ok)
                                        }
                                    },
                                    title = { Text(LABELS.errorTitle) },
                                    text = { Text(message) },
                                )
                            }
                        }

                        Route.DbStats -> {
                            val lastSyncStats by syncManager.lastSyncStats.collectAsState()
                            ScreenPage(
                                title = LABELS.dbStatsTitle,
                                onBack = { nav.pop() },
                                actions = {
                                    // A running sync replaces the button with a
                                    // spinner in the same 48dp slot, so the
                                    // action does not shift (the row is
                                    // trailing-aligned, so a narrower item
                                    // would slide right).
                                    Box(
                                        modifier = Modifier.size(48.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (syncState == SyncState.Idle) {
                                            IconButton(onClick = { syncManager.start() }) {
                                                MaterialSymbol(
                                                    glyph = "sync",
                                                    contentDescription = DB_STATS_PAGE_LABELS.syncNow,
                                                )
                                            }
                                        } else {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                    }
                                },
                            ) {
                                DbStatsPage(
                                    db = db,
                                    settings = settings,
                                    syncState = syncState,
                                    labels = DB_STATS_PAGE_LABELS,
                                    onSync = { syncManager.start() },
                                    lastSyncStats = lastSyncStats,
                                    showSyncButton = false,
                                )
                            }
                        }

                        Route.Account -> {
                            // Saved places, saved areas, uploaded images, my
                            // events, my submissions, my notes and my comments
                            // are inside the profile, so the screen's back arrow
                            // returns to the profile page before leaving the
                            // account screen.
                            var showUploadedImages by remember { mutableStateOf(false) }
                            val showMyEvents = profileShowsMyEvents
                            var showMySubmissions by remember { mutableStateOf(false) }
                            var showMyNotes by remember { mutableStateOf(false) }
                            var showMyComments by remember { mutableStateOf(false) }
                            var showSavedPlaces by remember { mutableStateOf(false) }
                            var showSavedAreas by remember { mutableStateOf(false) }
                            ScreenPage(
                                title = when {
                                    showUploadedImages -> PROFILE_LABELS.uploadedImages
                                    showMyEvents -> PROFILE_LABELS.myEvents
                                    showMySubmissions -> PROFILE_LABELS.mySubmissions
                                    showMyNotes -> PROFILE_LABELS.myNotes
                                    showMyComments -> PROFILE_LABELS.myComments
                                    showSavedPlaces -> PROFILE_LABELS.savedPlaces
                                    showSavedAreas -> PROFILE_LABELS.savedAreas
                                    else -> LABELS.profileTitle
                                },
                                onBack = {
                                    when {
                                        showUploadedImages -> showUploadedImages = false
                                        showMyEvents -> profileShowsMyEvents = false
                                        showMySubmissions -> showMySubmissions = false
                                        showMyNotes -> showMyNotes = false
                                        showMyComments -> showMyComments = false
                                        showSavedPlaces -> showSavedPlaces = false
                                        showSavedAreas -> showSavedAreas = false
                                        else -> {
                                            profileShowsMyEvents = false
                                            nav.pop()
                                        }
                                    }
                                },
                            ) {
                                AccountScreen(
                                    api = api,
                                    db = db,
                                    settings = settings,
                                    tokenLabel = DESKTOP_TOKEN_LABEL,
                                    labels = ACCOUNT_LABELS,
                                    profile = { onLoggedOut ->
                                        ProfileScreen(
                                            api = api,
                                            db = db,
                                            settings = settings,
                                            profileLabels = PROFILE_LABELS,
                                            formLabels = PROFILE_FORM_LABELS,
                                            imagesLabels = UPLOADED_IMAGES_LABELS,
                                            eventsLabels = MY_EVENTS_LABELS,
                                            submissionsLabels = MY_SUBMISSIONS_LABELS,
                                            notesLabels = MY_NOTES_LABELS,
                                            onOpenSubmissionTicket = { openUrl(it) },
                                            commentsLabels = MY_COMMENTS_LABELS,
                                            savedPlacesLabels = SAVED_PLACES_LABELS,
                                            savedAreasLabels = SAVED_AREAS_LABELS,
                                            mapStyleUrl = HOSTED_STYLE_URL,
                                            mapStyleJson = styleJson,
                                            showUploadedImages = showUploadedImages,
                                            onShowUploadedImagesChange = {
                                                showUploadedImages = it
                                            },
                                            showMyEvents = showMyEvents,
                                            onShowMyEventsChange = { profileShowsMyEvents = it },
                                            showMySubmissions = showMySubmissions,
                                            onShowMySubmissionsChange = {
                                                showMySubmissions = it
                                            },
                                            showMyNotes = showMyNotes,
                                            onShowMyNotesChange = { showMyNotes = it },
                                            showMyComments = showMyComments,
                                            onShowMyCommentsChange = { showMyComments = it },
                                            showSavedPlaces = showSavedPlaces,
                                            onShowSavedPlacesChange = { showSavedPlaces = it },
                                            showSavedAreas = showSavedAreas,
                                            onShowSavedAreasChange = { showSavedAreas = it },
                                            onDuplicateEvent = { event ->
                                                addEvent = AddEventPrefill(
                                                    lat = event.lat,
                                                    lon = event.lon,
                                                    name = event.name,
                                                    website = event.website,
                                                    startsAt = event.startsAtLocal,
                                                    endsAt = event.endsAtLocal,
                                                    description = event.description,
                                                    type = event.type,
                                                    placeOsmId = event.placeOsmId.orEmpty(),
                                                )
                                                nav.push(Route.AddEvent)
                                            },
                                            onEditEvent = { event ->
                                                editEvent = event.toEvent()
                                                editFromEventScreen = false
                                                nav.push(Route.EditEvent)
                                            },
                                            onOpenNoteOnMap = { note ->
                                                profileShowsMyEvents = false
                                                mapFocus = note.lat to note.lon
                                                nav.reset(Route.Map)
                                            },
                                            pickAvatar = avatarPhotoPicker(window),
                                            onLoggedOut = {
                                                showUploadedImages = false
                                                profileShowsMyEvents = false
                                                showMySubmissions = false
                                                showMyNotes = false
                                                showMyComments = false
                                                showSavedPlaces = false
                                                showSavedAreas = false
                                                onLoggedOut()
                                            },
                                        )
                                    },
                                )
                            }
                        }

                        // An area opened from a map chip or an area search
                        // result: the shared body under its own header.
                        Route.Area -> {
                            val areaId = selectedAreaId
                            if (areaId == null) {
                                LaunchedEffect(Unit) { nav.pop() }
                            } else {
                                DesktopAreaScreen(
                                    areaId = areaId,
                                    db = db,
                                    api = api,
                                    settings = settings,
                                    offlinePacks = offlinePacks,
                                    mapStyleJson = styleJson,
                                    boostedMarkerColor = markerPalette(settings).boostedMarkerBackground,
                                    onBack = { nav.pop() },
                                    onOpenPlace = { placeId ->
                                        openPlaceId = placeId
                                        nav.reset(Route.Map)
                                    },
                                    onOpenEvent = { event ->
                                        selectedEvent = event
                                        nav.push(Route.Event)
                                    },
                                    onEdit = { nav.push(Route.AreaAdmin) },
                                    onClaimArea = { areaName ->
                                        claimAreaName = areaName
                                        nav.push(Route.AreaClaim)
                                    },
                                    onOpenIssues = { areaName ->
                                        issuesAreaName = areaName
                                        nav.push(Route.AreaIssues)
                                    },
                                )
                            }
                        }

                        Route.AreaClaim -> ScreenPage(
                            title = LABELS.areaClaimTitle(claimAreaName),
                            onBack = { nav.pop() },
                            backContentDescription = LABELS.back,
                        ) {
                            var signedInName by remember { mutableStateOf<String?>(null) }
                            var areaIconUrl by remember { mutableStateOf<String?>(null) }
                            LaunchedEffect(Unit) {
                                val area = withContext(ioDispatcher) {
                                    selectedAreaId?.let { db.area.selectById(it) }
                                }
                                areaIconUrl = area?.icon ?: area?.iconWide
                                signedInName = withContext(ioDispatcher) {
                                    db.user.select()?.preferredName
                                }
                            }
                            AreaClaimScreen(
                                areaName = claimAreaName,
                                signedInName = signedInName,
                                labels = LABELS.areaClaim,
                                onSignIn = {
                                    profileShowsMyEvents = false
                                    nav.push(Route.Account)
                                },
                                onMatrix = { openUrl(AREA_CLAIM_CONTACT_URL) },
                                onTwitter = { openUrl(AREA_CLAIM_TWITTER_URL) },
                                onEmail = { openUrl("mailto:$AREA_CLAIM_EMAIL_ADDRESS") },
                                iconUrl = areaIconUrl,
                            )
                        }

                        Route.AreaIssues -> ScreenPage(
                            title = LABELS.areaIssuesTitle(issuesAreaName),
                            onBack = { nav.pop() },
                            backContentDescription = LABELS.back,
                        ) {
                            val areaId = selectedAreaId
                            if (areaId == null) {
                                LaunchedEffect(Unit) { nav.pop() }
                            } else {
                                AreaIssuesScreen(
                                    labels = LABELS.areaIssues,
                                    load = { offset, limit ->
                                        withContext(ioDispatcher) {
                                            AreaSections.placeIssues(
                                                api = api,
                                                db = db,
                                                areaId = areaId,
                                                limit = limit,
                                                offset = offset,
                                            )
                                        }
                                    },
                                    onOpenIssue = { issue -> openUrl(issue.osmEditUrl()) },
                                    onJoinUs = { openUrl(JOIN_US_URL) },
                                )
                            }
                        }

                        // An event opened from an area row or an event search
                        // result: its own map, dates and website.
                        Route.Place -> {
                            val placeId = fullPlaceId
                            if (placeId == null) {
                                LaunchedEffect(Unit) { nav.pop() }
                            } else {
                                DesktopPlaceScreen(
                                    placeId = placeId,
                                    api = api,
                                    db = db,
                                    settings = settings,
                                    syncManager = syncManager,
                                    styleUrl = HOSTED_STYLE_URL,
                                    styleJson = styleJson,
                                    iconFont = iconFont,
                                    pickPhotos = placePhotoPicker(window),
                                    onBack = { nav.pop() },
                                    onShowAuth = {
                                        profileShowsMyEvents = false
                                        nav.push(Route.Account)
                                    },
                                    onVerify = { place ->
                                        reportPlace = place.id to place.name.orEmpty()
                                        reportType = "verified"
                                        nav.push(Route.Report)
                                    },
                                    onReport = { place ->
                                        reportPlace = place.id to place.name.orEmpty()
                                        reportType = null
                                        nav.push(Route.Report)
                                    },
                                    onBoost = { place ->
                                        paymentPlace = place.id to place.name.orEmpty()
                                        nav.push(Route.Boost)
                                    },
                                    onAddComment = { place ->
                                        paymentPlace = place.id to place.name.orEmpty()
                                        nav.push(Route.AddComment)
                                    },
                                )
                            }
                        }

                        Route.Event -> {
                            val event = selectedEvent
                            if (event == null) {
                                LaunchedEffect(Unit) { nav.pop() }
                            } else {
                                // The route holds the copy the map selected. A
                                // sync that lands while the screen is open can
                                // fill a field it did not have yet, so follow the
                                // stored row.
                                LaunchedEffect(event.id) {
                                    syncManager.events.collect { syncEvent ->
                                        if (syncEvent != SyncEvent.EventsChanged) return@collect
                                        withContext(ioDispatcher) { db.event.selectById(event.id) }
                                            ?.let { selectedEvent = it }
                                    }
                                }

                                val delete = rememberEventDeleteState(db, api, event.id)
                                val deleteHandle = rememberEventDeleteActionHandle(
                                    labels = EVENT_SCREEN_LABELS,
                                    onDelete = if (delete.canDelete) {
                                        {
                                            if (delete.withRpc) {
                                                api.deleteEvent(event.id)
                                            } else {
                                                api.revokeEvent(event.id)
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    onDeleted = { nav.pop() },
                                )
                                val editAction: (() -> Unit)? = if (canManageEvents) {
                                    {
                                        editEvent = event
                                        editFromEventScreen = true
                                        nav.push(Route.EditEvent)
                                    }
                                } else {
                                    null
                                }

                                ScreenPage(
                                    title = event.name,
                                    onBack = { nav.pop() },
                                    actions = {
                                        EventEditAction(EVENT_SCREEN_LABELS, editAction)
                                        if (deleteHandle.available) {
                                            IconButton(
                                                onClick = deleteHandle::request,
                                                modifier = Modifier.testTag(EVENT_DELETE_TAG),
                                            ) {
                                                MaterialSymbol(
                                                    glyph = "delete",
                                                    contentDescription = EVENT_SCREEN_LABELS.delete,
                                                )
                                            }
                                        }
                                    },
                                    overflowActions = if (
                                        editAction != null || deleteHandle.available
                                    ) {
                                        { dismiss ->
                                            if (editAction != null) {
                                                EventEditMenuItem(EVENT_SCREEN_LABELS) {
                                                    dismiss()
                                                    editAction()
                                                }
                                            }
                                            if (deleteHandle.available) {
                                                EventDeleteMenuItem(EVENT_SCREEN_LABELS) {
                                                    dismiss()
                                                    deleteHandle.request()
                                                }
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    overflowContentDescription = LABELS.moreActions,
                                ) {
                                    EventScreen(
                                        event = event,
                                        geoJson = listOf(event).toEventGeoJson(),
                                        styleUrl = HOSTED_STYLE_URL,
                                        styleJson = styleJson,
                                        palette = markerPalette(settings),
                                        iconFont = iconFont,
                                        usingOpenFreeMap = true,
                                        labels = EVENT_SCREEN_LABELS,
                                        submitterName = rememberEventSubmitterName(
                                            api,
                                            event.submittedBy,
                                        ),
                                        submitterAvatarUrl = remember(event.submittedBy?.id) {
                                            event.submittedBy?.let {
                                                api.avatarThumbnailUrl(it.id)
                                            }
                                        },
                                        onOpenUrl = { openUrl(it) },
                                        onDirections = {
                                            openUrl(
                                                "https://www.openstreetmap.org/?mlat=${event.lat}" +
                                                    "&mlon=${event.lon}#map=17/${event.lat}/${event.lon}",
                                            )
                                        },
                                        onAddToCalendar = { openEventInCalendar(event) },
                                    )
                                }
                            }
                        }
                    }

                    // The event sheet overlays the map, so it is rendered after
                    // the route switch and only while the map is current.
                    if (route == Route.Map) {
                        mapSheetEvent?.let { event ->
                            val delete = rememberEventDeleteState(db, api, event.id)
                            EventSheet(
                                event = event,
                                geoJson = listOf(event).toEventGeoJson(),
                                styleUrl = HOSTED_STYLE_URL,
                                styleJson = styleJson,
                                palette = markerPalette(settings),
                                iconFont = iconFont,
                                usingOpenFreeMap = true,
                                labels = EVENT_SCREEN_LABELS,
                                onDismiss = { mapSheetEvent = null },
                                submitterName = rememberEventSubmitterName(
                                    api,
                                    event.submittedBy,
                                ),
                                submitterAvatarUrl = remember(event.submittedBy?.id) {
                                    event.submittedBy?.let { api.avatarThumbnailUrl(it.id) }
                                },
                                onOpenUrl = { openUrl(it) },
                                onOpenFullScreen = {
                                    selectedEvent = event
                                    nav.push(Route.Event)
                                },
                                onDirections = {
                                    openUrl(
                                        "https://www.openstreetmap.org/?mlat=${event.lat}" +
                                            "&mlon=${event.lon}#map=17/${event.lat}/${event.lon}",
                                    )
                                },
                                onEdit = if (canManageEvents) {
                                    {
                                        mapSheetEvent = null
                                        editEvent = event
                                        editFromEventScreen = false
                                        nav.push(Route.EditEvent)
                                    }
                                } else {
                                    null
                                },
                                onDelete = if (delete.canDelete) {
                                    {
                                        if (delete.withRpc) {
                                            api.deleteEvent(event.id)
                                        } else {
                                            api.revokeEvent(event.id)
                                        }
                                        // The map's pins come from the local cache,
                                        // which still holds the event until a sync
                                        // fetches its tombstone: start one now so the
                                        // pin goes away, since this sheet leaves the
                                        // route on the map and nothing else would.
                                        syncManager.start()
                                    }
                                } else {
                                    null
                                },
                                onDeleted = { mapSheetEvent = null },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Everything the window's content needs from the app's startup: the database,
 * the settings and the services built on top of them. Created once, off the UI
 * thread, once the window is already on screen (see [runApp]).
 */
private class AppServices(
    val db: Database,
    val settings: Settings,
    val api: Api,
    val nominatimSearch: NominatimSearch,
    val syncManager: SyncManager,
    val iconFont: FontFamily?,
    val imageLoader: ImageLoader,
    val imageHomeDirectory: String,
)

/**
 * The work that used to run before the window was created: it opens the
 * database, preloads the settings, builds the API client and the sync manager,
 * and resolves the icon font. It runs on [ioDispatcher], so the first frame does
 * not wait for it.
 */
private fun createAppServices(home: DesktopHome): AppServices {
    val db = home.database()
    val settings = runBlocking { home.settings(db).apply { preload() } }
    // Apply the stored language override before the UI is composed; the label
    // state is refreshed on the UI side once these services are ready.
    settings.applyLanguage()

    // A fresh install starts from the prebuilt database copied before opening,
    // so there are no JSON snapshot seeds to run; a missing or invalid database
    // falls back to the API delta sync.
    val api = Api(
        httpClient = apiHttpClient(USER_AGENT),
        baseUrl = { API_URL.toUrl() },
        token = { settings.getString(KEY_AUTH_TOKEN, null) },
        userAgent = USER_AGENT,
    )
    // The OpenStreetMap search service the map's search offers as a second
    // group, paced to Nominatim's one request per second.
    val nominatimSearch = NominatimSearch.create("$USER_AGENT (https://btcmap.org)")
    val syncManager = SyncManager(
        sync = { Sync(api, db) },
        refreshUser = { AccountSession.refresh(api, db, settings) },
        syncNotes = { Notes.sync(api, db, settings) },
    )

    return AppServices(
        db = db,
        settings = settings,
        api = api,
        nominatimSearch = nominatimSearch,
        syncManager = syncManager,
        iconFont = loadIconFont(),
        imageLoader = SingletonImageLoader.get(PlatformContext.INSTANCE),
        imageHomeDirectory = home.homeDirectory,
    )
}


/** Renders the app mark at the sizes window managers request for the titlebar. */
private fun windowIconImages(): List<BufferedImage> {
    val source = ImageIO.read(object {}.javaClass.getResourceAsStream("/btc-map.png"))
        ?: return emptyList()
    val sizes = listOf(16, 22, 24, 32, 48, 64, 128, 256, 512)
    return sizes.map { size ->
        val scaled = source.getScaledInstance(size, size, AwtImage.SCALE_SMOOTH)
        val target = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val graphics = target.createGraphics()
        graphics.drawImage(scaled, 0, 0, null)
        graphics.dispose()
        target
    }
}

/**
 * What the window draws until [createAppServices] finishes. It has to stay cheap
 * and independent of the loaded state — no icon font, no shared strings, no app
 * theme — so it can be the window's first frame and put the window on screen
 * while the app itself is still being composed.
 */
@androidx.compose.runtime.Composable
private fun StartupScreen(error: String?) {
    val foreground = Color.White
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFF1B1B1F)),
        contentAlignment = Alignment.Center,
    ) {
        if (error == null) {
            Image(
                painter = painterResource("btc-map.png"),
                contentDescription = null,
                modifier = Modifier.size(192.dp),
            )
        } else {
            val strings = Strings.current()
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(strings["could_not_start"], color = foreground)
                Text(
                    strings["could_not_start_message"],
                    color = foreground.copy(alpha = 0.7f),
                )
            }
        }
    }
}

/**
 * The full-screen place view: the shared [PlaceDetails] body beside the place's
 * preview map on a wide window, under the standard top bar with the directions,
 * save, share and overflow actions.
 */
@Composable
private fun DesktopPlaceScreen(
    placeId: Long,
    api: Api,
    db: Database,
    settings: Settings,
    syncManager: SyncManager,
    styleUrl: String,
    styleJson: String?,
    iconFont: FontFamily?,
    pickPhotos: suspend () -> List<ByteArray>,
    onBack: () -> Unit,
    onShowAuth: () -> Unit,
    onVerify: (Place) -> Unit,
    onReport: (Place) -> Unit,
    onBoost: (Place) -> Unit,
    onAddComment: (Place) -> Unit,
) {
    var place by remember(placeId) { mutableStateOf<Place?>(null) }
    var comments by remember(placeId) { mutableStateOf<List<org.btcmap.comment.CommentsAdapterItem>>(emptyList()) }
    var photos by remember(placeId) { mutableStateOf<List<PlacePhoto>>(emptyList()) }
    var historyRetryKey by remember(placeId) { mutableIntStateOf(0) }
    var bookmarked by remember(placeId) { mutableStateOf(false) }
    var addingPhoto by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun loadPhotos(): List<PlacePhoto> = try {
        withContext(ioDispatcher) {
            val user = db.user.select()
            api.getPlaceImages(placeId).map {
                api.toPlacePhoto(
                    it,
                    canDelete = user?.canDeletePlaceImage(it) ?: false,
                    authorName = api.preferredPublicUserName(it.createdBy, it.authorName),
                )
            }
        }
    } catch (t: Throwable) {
        t.rethrowIfCancellation()
        emptyList()
    }

    LaunchedEffect(placeId, reloadKey) {
        val loaded = withContext(ioDispatcher) { db.place.selectById(placeId) }
            ?: return@LaunchedEffect
        place = loaded
        val storedComments = withContext(ioDispatcher) {
            db.comment.selectByPlaceId(loaded.id)
        }
        comments = storedComments.toAdapterItems(commentDateFormatter())
        launch {
            storedComments.resolveAuthorNames(
                loadAuthorName = { id -> api.getPublicUser(id).preferredName },
            ) { id, name ->
                comments = comments.withAuthorName(
                    authorId = id,
                    name = name,
                    avatarUrl = api.commentAuthorAvatarUrl(id),
                )
            }
        }
        photos = loadPhotos()
        bookmarked = SavedItems.isPlaceSaved(db, loaded.id)
    }

    val history = rememberPlaceHistory(
        placeId = placeId,
        loadHistory = { id -> api.getPlaceHistory(id.toString(), days = 3650, limit = 1000) },
        loadAuthorName = { id -> api.getPublicUser(id).preferredName },
        loadOsmAvatar = { id -> api.getOsmUserAvatarUrl(id) },
        retryKey = historyRetryKey,
    )

    LaunchedEffect(placeId) {
        syncManager.events.collect { event ->
            if (event == SyncEvent.PlacesChanged || event == SyncEvent.CommentsChanged) {
                reloadKey++
            }
        }
    }

    val loaded = place ?: return Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize(),
    ) {
        CircularProgressIndicator()
    }

    val name = loaded.getLocalizedName()
    val shareUrl = loaded.btcmapUrl()
    val osmUrl = loaded.placeOsmUrl()
    val osmEditUrl = loaded.placeOsmEditUrl()

    fun toggleSaved() {
        if (!settings.authorized) {
            onShowAuth()
            return
        }
        scope.launch {
            try {
                SavedItems.togglePlace(api, db, loaded.id, name)
                bookmarked = SavedItems.isPlaceSaved(db, loaded.id)
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                println("desktop: could not toggle saved place: ${t.message}")
            }
        }
    }

    fun addPhoto() {
        if (!settings.authorized) {
            onShowAuth()
            return
        }
        scope.launch {
            addingPhoto = true
            try {
                pickPhotos().firstOrNull()?.let { bytes ->
                    try {
                        api.addPlaceImage(loaded.id, bytes)
                    } catch (t: Throwable) {
                        t.rethrowIfCancellation()
                        println("desktop: could not add photo: ${t.message}")
                    }
                    photos = loadPhotos()
                }
            } finally {
                addingPhoto = false
            }
        }
    }

    val previewMap: @Composable (Modifier) -> Unit = { mapModifier ->
        PlacePreviewMap(
            lat = loaded.lat,
            lon = loaded.lon,
            marker = loaded.toMarker(),
            styleUrl = styleUrl,
            styleJson = styleJson,
            palette = markerPalette(settings),
            usingOpenFreeMap = true,
            iconFont = iconFont,
            modifier = mapModifier,
        )
    }
    val details: @Composable (Modifier, Boolean) -> Unit = { detailsModifier, scrollable ->
        PlaceDetails(
            place = loaded,
            comments = comments,
            photos = photos,
            bookmarked = bookmarked,
            strings = PLACE_SHEET_STRINGS,
            onAction = { action ->
                when (action) {
                    PlaceAction.Verify -> {
                        if (settings.authorized) onVerify(loaded) else onShowAuth()
                    }

                    PlaceAction.Report -> {
                        if (settings.authorized) onReport(loaded) else onShowAuth()
                    }

                    PlaceAction.Boost -> onBoost(loaded)
                    PlaceAction.AddComment -> onAddComment(loaded)
                    PlaceAction.AddPhoto -> addPhoto()
                    PlaceAction.ToggleBookmark -> toggleSaved()
                    PlaceAction.Phone -> loaded.phone?.let { openUrl("tel:$it") }
                    else -> handlePlaceAction(loaded, action)
                }
            },
            onDeletePhoto = { photo ->
                scope.launch {
                    try {
                        api.deletePlaceImage(photo.placeId, photo.imageId)
                    } catch (t: Throwable) {
                        t.rethrowIfCancellation()
                        println("desktop: could not delete photo: ${t.message}")
                    }
                    photos = loadPhotos()
                }
            },
            showHeader = false,
            showComments = false,
            addingPhoto = addingPhoto,
            scrollable = scrollable,
            modifier = detailsModifier,
        )
    }
    val tabsPanel: @Composable (Modifier, Boolean) -> Unit = { panelModifier, scrollable ->
        PlaceTabsPanel(
            comments = comments,
            history = history.history,
            historyUserNames = history.userNames,
            historyOsmAvatarUrls = history.osmAvatarUrls,
            historyFailed = history.failed,
            onRetryHistory = { historyRetryKey++ },
            strings = PLACE_SHEET_STRINGS,
            onOpenUrl = { url -> openUrl(url) },
            userAvatarUrl = { id -> api.commentAuthorAvatarUrl(id) },
            scrollable = scrollable,
            modifier = panelModifier,
        )
    }

    ScreenPage(
        title = name,
        onBack = onBack,
        backContentDescription = LABELS.back,
        actions = {
            IconButton(onClick = { handlePlaceAction(loaded, PlaceAction.Directions) }) {
                MaterialSymbol(
                    glyph = "directions",
                    contentDescription = PLACE_SHEET_STRINGS.directions,
                )
            }
            IconButton(onClick = { toggleSaved() }) {
                MaterialSymbol(
                    glyph = if (bookmarked) "bookmark_remove" else "bookmark_add",
                    contentDescription = LABELS.save,
                )
            }
            IconButton(onClick = { handlePlaceAction(loaded, PlaceAction.Share) }) {
                MaterialSymbol(
                    glyph = "share",
                    contentDescription = PLACE_SHEET_STRINGS.share,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    MaterialSymbol(
                        glyph = "more_vert",
                        contentDescription = LABELS.moreActions,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(PLACE_SHEET_STRINGS.viewOnBtcmap) },
                        onClick = {
                            menuOpen = false
                            handlePlaceAction(loaded, PlaceAction.ViewOnBtcmap)
                        },
                    )
                    if (osmUrl != null) {
                        DropdownMenuItem(
                            text = { Text(PLACE_SHEET_STRINGS.viewOnOsm) },
                            onClick = {
                                menuOpen = false
                                handlePlaceAction(loaded, PlaceAction.ViewOnOsm)
                            },
                        )
                    }
                    if (osmEditUrl != null) {
                        DropdownMenuItem(
                            text = { Text(PLACE_SHEET_STRINGS.editOnOsm) },
                            onClick = {
                                menuOpen = false
                                handlePlaceAction(loaded, PlaceAction.EditOnOsm)
                            },
                        )
                    }
                }
            }
        },
        overflowActions = { dismiss ->
            DropdownMenuItem(
                text = { Text(PLACE_SHEET_STRINGS.directions) },
                onClick = {
                    dismiss()
                    handlePlaceAction(loaded, PlaceAction.Directions)
                },
            )
            DropdownMenuItem(
                text = { Text(LABELS.save) },
                onClick = {
                    dismiss()
                    toggleSaved()
                },
            )
            DropdownMenuItem(
                text = { Text(PLACE_SHEET_STRINGS.share) },
                onClick = {
                    dismiss()
                    handlePlaceAction(loaded, PlaceAction.Share)
                },
            )
            DropdownMenuItem(
                text = { Text(PLACE_SHEET_STRINGS.viewOnBtcmap) },
                onClick = {
                    dismiss()
                    handlePlaceAction(loaded, PlaceAction.ViewOnBtcmap)
                },
            )
            if (osmUrl != null) {
                DropdownMenuItem(
                    text = { Text(PLACE_SHEET_STRINGS.viewOnOsm) },
                    onClick = {
                        dismiss()
                        handlePlaceAction(loaded, PlaceAction.ViewOnOsm)
                    },
                )
            }
            if (osmEditUrl != null) {
                DropdownMenuItem(
                    text = { Text(PLACE_SHEET_STRINGS.editOnOsm) },
                    onClick = {
                        dismiss()
                        handlePlaceAction(loaded, PlaceAction.EditOnOsm)
                    },
                )
            }
        },
        overflowContentDescription = LABELS.moreActions,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val availableWidth = maxWidth
            if (availableWidth >= 1024.dp) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        previewMap(
                            Modifier
                                .fillMaxWidth()
                                .height(300.dp),
                        )
                        tabsPanel(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            true,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(
                                (availableWidth * 0.4f)
                                    .coerceIn(360.dp, 520.dp),
                            )
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        details(
                            Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 16.dp),
                            true,
                        )
                    }
                }
            } else {
                val compact = maxWidth < CONTENT_MAX_WIDTH
                val mapHeight = if (compact) {
                    240.dp
                } else {
                    (maxWidth / 2).coerceAtMost(360.dp)
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    previewMap(Modifier.fillMaxWidth().height(mapHeight))
                    details(
                        Modifier
                            .widthIn(max = CONTENT_MAX_WIDTH)
                            .fillMaxWidth(),
                        false,
                    )
                    tabsPanel(
                        Modifier
                            .widthIn(max = CONTENT_MAX_WIDTH)
                            .fillMaxWidth(),
                        false,
                    )
                }
            }
        }
    }
}

/**
 * The area screen: the shared [AreaScreen] body under a back affordance, with
 * the area and its boosted merchant, event and issue sections loaded from the
 * shared cache and API. The desktop has no offline packs, so the offline panel
 * is not shown.
 */
@androidx.compose.runtime.Composable
private fun DesktopAreaScreen(
    areaId: Long,
    db: Database,
    api: Api,
    settings: Settings,
    offlinePacks: OfflinePacks,
    mapStyleJson: String?,
    boostedMarkerColor: Color,
    onBack: () -> Unit,
    onOpenPlace: (Long) -> Unit,
    onOpenEvent: (Event) -> Unit,
    onEdit: () -> Unit,
    onClaimArea: (String) -> Unit,
    onOpenIssues: (String) -> Unit,
) {
    var area by remember(areaId) { mutableStateOf<Area?>(null) }
    var missing by remember(areaId) { mutableStateOf(false) }
    var boostedMerchants by remember(areaId) { mutableStateOf(emptyList<Place>()) }
    var events by remember(areaId) { mutableStateOf(emptyList<GetEventsItem>()) }
    var issues by remember(areaId) { mutableStateOf<AreaIssues?>(null) }
    var maintainers by remember(areaId) { mutableStateOf<List<PublicUser>?>(null) }
    var maintainerAvatarUrls by remember(areaId) { mutableStateOf(emptyMap<Long, String>()) }
    var activity by remember(areaId) { mutableStateOf(emptyList<AreaActivityItem>()) }
    var activityUserNames by remember(areaId) { mutableStateOf(emptyMap<Long, String>()) }
    var activityOsmAvatarUrls by remember(areaId) { mutableStateOf(emptyMap<Long, String>()) }
    var packed by remember(areaId) { mutableStateOf<OfflineAreaState?>(null) }
    var showOfflineDialog by remember(areaId) { mutableStateOf(false) }
    var showDeleteConfirm by remember(areaId) { mutableStateOf(false) }
    var canEdit by remember(areaId) { mutableStateOf(false) }

    LaunchedEffect(areaId) {
        canEdit = withContext(ioDispatcher) {
            db.user.select()?.canManageArea(areaId) == true
        }
        val loaded = withContext(ioDispatcher) { db.area.selectById(areaId) }
        if (loaded == null) {
            missing = true
            return@LaunchedEffect
        }
        area = loaded
        boostedMerchants = loadSection { AreaSections.boostedMerchants(db, loaded) } ?: emptyList()
        events = loadSection { AreaSections.events(db, loaded) } ?: emptyList()
        issues = loadSection { AreaSections.placeIssues(api, db, areaId, limit = 1L) }
        val loadedMaintainers = loadSection { AreaSections.maintainers(api, areaId) }
        maintainers = loadedMaintainers
        maintainerAvatarUrls = loadedMaintainers.orEmpty().associate { maintainer ->
            maintainer.id to api.avatarThumbnailUrl(maintainer.id)
        }
        val loadedActivity = loadSection { AreaSections.activity(api, areaId) } ?: emptyList()
        activity = loadedActivity
        launch {
            resolveActivityParticipants(
                userIds = loadedActivity.mapNotNull { it.userId },
                osmUserIds = loadedActivity.mapNotNull { it.osmUserId },
                loadAuthorName = { id -> api.getPublicUser(id).preferredName },
                loadOsmAvatar = { id -> api.getOsmUserAvatarUrl(id) },
                onUserName = { id, name ->
                    activityUserNames = activityUserNames + (id to name)
                },
                onOsmAvatarUrl = { id, url ->
                    activityOsmAvatarUrls = activityOsmAvatarUrls + (id to url)
                },
            )
        }
    }

    // The offline pack state for this area, tracked in the app-scoped manager so
    // a download continues while the user is on another screen.
    LaunchedEffect(areaId) {
        offlinePacks.states.collect { states -> packed = states[areaId] }
    }

    val bounds = area?.offlineBounds()
    // The hosted style the pack is downloaded from and matched against; the map
    // itself draws the bundled asset, which shares the same tile sources.
    val offlineStyleUrl = settings.mapStyle.offlineDownloadStyleUrl(
        darkSystemTheme = androidx.compose.foundation.isSystemInDarkTheme(),
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
        ) {
            IconButton(onClick = onBack) {
                MaterialSymbol(glyph = "arrow_back", contentDescription = LABELS.back)
            }
            Text(
                text = area?.getLocalizedName() ?: STRINGS["area"],
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            AreaEditAction(
                contentDescription = LABELS.editArea,
                onEdit = if (canEdit) onEdit else null,
            )
            if (bounds != null) {
                IconButton(
                    onClick = { showOfflineDialog = true },
                    enabled = packed !is OfflineAreaState.Downloading,
                ) {
                    MaterialSymbol(
                        glyph = "download",
                        contentDescription = STRINGS["offline_map"],
                    )
                }
            }
        }

        val loaded = area
        when {
            loaded != null -> AreaScreen(
                areaName = loaded.getLocalizedName(),
                iconUrl = loaded.icon ?: loaded.iconWide,
                description = loaded.getLocalizedDescription(),
                websiteText = loaded.websiteUrl
                    .takeIf { shouldShowWebsite(loaded.type, it) && it.isNotBlank() }
                    ?.let(::websiteDisplayText),
                onOpenWebsite = loaded.websiteUrl
                    .takeIf { shouldShowWebsite(loaded.type, it) && it.isNotBlank() }
                    ?.let { url -> { openUrl(url) } },
                boostedMerchants = boostedMerchants,
                events = events,
                activity = activity,
                onOpenActivity = { item -> openUrl(item.osmUrl) },
                activityUserNames = activityUserNames,
                userAvatarUrl = { id -> api.commentAuthorAvatarUrl(id) },
                activityOsmAvatarUrls = activityOsmAvatarUrls,
                issues = issues,
                offlineState = packed ?: OfflineAreaState.None,
                offlineStyleMatches = { downloaded ->
                    offlineStyleFamily(downloaded) == offlineStyleFamily(offlineStyleUrl)
                },
                strings = DESKTOP_AREA_STRINGS,
                onOpenPlace = onOpenPlace,
                onOpenEvent = { onOpenEvent(it.toEvent()) },
                onOpenIssues = { onOpenIssues(loaded.getLocalizedName()) },
                onDownload = { showOfflineDialog = true },
                onDelete = { showDeleteConfirm = true },
                maintainers = maintainers,
                maintainerAvatarUrls = maintainerAvatarUrls,
                verifiedAt = loaded.verifiedAt,
                onClaimArea = { onClaimArea(loaded.getLocalizedName()) },
                boostedMarkerColor = boostedMarkerColor,
                map = if (loaded.offlineBounds() != null) {
                    { mapModifier ->
                        AreaPreviewMap(
                            area = loaded,
                            styleUrl = HOSTED_STYLE_URL,
                            styleJson = mapStyleJson,
                            borderColor = markerPalette(settings).markerBackground,
                            modifier = mapModifier,
                            showPolygon = false,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.verticalScroll(rememberScrollState()),
                offlineDialog = if (showOfflineDialog && bounds != null) {
                    AreaOfflineDialog(
                        areaName = loaded.getLocalizedName(),
                        styleName = STRINGS[settings.mapStyle.styleNameKey()],
                        bounds = bounds,
                    )
                } else {
                    null
                },
                onDismissOfflineDialog = { showOfflineDialog = false },
                onConfirmOfflineDownload = { maxZoom ->
                    showOfflineDialog = false
                    bounds?.let { region ->
                        offlinePacks.download(
                            areaId = loaded.id,
                            areaName = loaded.getLocalizedName(),
                            bounds = region,
                            styleUrl = offlineStyleUrl,
                            maxZoom = maxZoom,
                        )
                    }
                },
            )

            missing -> Text(
                text = STRINGS["area_unavailable"],
                modifier = Modifier.padding(16.dp),
            )

            else -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                CircularProgressIndicator()
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(LABELS.offlineDeleteTitle) },
            text = { Text(LABELS.offlineDeleteMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        offlinePacks.delete(areaId)
                    },
                ) {
                    Text(DESKTOP_AREA_STRINGS.offlineDelete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(DESKTOP_AREA_STRINGS.cancel)
                }
            },
        )
    }
}

private const val JOIN_US_URL = "https://btcmap.org/join-us"

/** The desktop app's full-window pages. */
private enum class Route { Map, Area, AreaClaim, AreaIssues, AreaAdmin, Place, Event, EditEvent, Settings, Colors, DbStats, ImageStats, ManageUsers, UserAdmin, ManageAreas, ManageComments, ManagePlaceImages, ManageSubmissions, Account, Report, AddPlace, AddEvent, AddNote, AddComment, Boost, Infra, EventReview }

/**
 * What the add-event screen opens with. From the map it is just the centre; from
 * the profile it is a submitted event to repeat, with its wall-clock times so the
 * user only has to adjust the date.
 */
private data class AddEventPrefill(
    val lat: Double,
    val lon: Double,
    val name: String = "",
    val website: String = "",
    val startsAt: String? = null,
    val endsAt: String? = null,
    val description: String = "",
    val type: String = "",
    val placeOsmId: String = "",
)

/**
 * What the add-place screen opens with. From the map it is just the centre; from
 * a basemap POI it carries the feature's name and OSM category, so the user only
 * has to confirm the details of a place the map already draws.
 */
private data class AddPlacePrefill(
    val lat: Double,
    val lon: Double,
    val name: String = "",
    val category: String = "",
)

/**
 * What the add-note screen opens with. From the map it is just the centre; from a
 * basemap POI it carries the feature's name as the note body, so the user only
 * has to add the detail the note is about.
 */
private data class AddNotePrefill(
    val lat: Double,
    val lon: Double,
    val text: String = "",
)

/** Parses a floating local date-time pre-fill, or null when absent/malformed. */
private const val SCREENSHOT_ARG = "--screenshot="

/**
 * Renders one screen to a PNG without opening a window, so the desktop UI can be
 * checked from a headless/CI run: `--screenshot=<screen>:<path>`. The map needs a
 * real window and GPU context, so it is not one of the screens this can draw.
 *
 * Recognised screens: `settings`, `manageareas`, `manageplaceimages`, `colors`,
 * `dbstats`, `report`, `account`, `addplace`, `addevent`, `addnote`, `payment`,
 * `infra`.
 */
private fun renderScreen(spec: String) {
    val parts = spec.split(':')
    val name = parts[0]
    val path = parts[1]
    val darkTheme = when (parts.getOrNull(2)) {
        "dark" -> true
        "light" -> false
        else -> null
    }

    val home = DesktopHome()
    val db = home.database()
    val settings = runBlocking { home.settings(db).apply { preload() } }

    val scene = androidx.compose.ui.ImageComposeScene(
        width = 900,
        height = 1000,
        density = androidx.compose.ui.unit.Density(2f),
    ) {
        AppTheme(iconFont = loadIconFont(), darkTheme = darkTheme) {
            // Paint the theme's background, as the window does, so the render
            // shows what the screen actually sits on.
            Surface(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
                when (name) {
                    "settings" -> SettingsPage(
                        settings = settings,
                        db = db,
                        labels = SETTINGS_PAGE_LABELS,
                        onOpenAccount = {},
                        onOpenColors = {},
                        onOpenDbStats = {},
                    )

                    "manageareas" -> ManageAreasScreen(
                        labels = LABELS.manageAreas,
                        load = { runBlocking { db.area.selectAll() } },
                    )

                    "managecomments" -> ManageCommentsScreen(
                        labels = LABELS.manageComments,
                        load = { _, _ -> emptyList() },
                        delete = {},
                        restore = {},
                    )

                    "manageplaceimages" -> ManagePlaceImagesScreen(
                        labels = LABELS.managePlaceImages,
                        load = { emptyList() },
                        delete = {},
                    )

                    "managesubmissions" -> ManageSubmissionsScreen(
                        labels = LABELS.manageSubmissions,
                        load = { emptyList() },
                    )

                    "colors" -> ColorsPage(settings = settings, labels = COLORS_PAGE_LABELS)
                    "dbstats" -> DbStatsPage(
                        db = db,
                        settings = settings,
                        syncState = SyncState.Idle,
                        labels = DB_STATS_PAGE_LABELS,
                        onSync = {},
                    )

                    "report" -> ReportPlaceScreen(
                        initialType = "verified",
                        labels = REPORT_LABELS,
                        submit = {},
                        onBack = {},
                    )

                    "account" -> {
                        val api = Api(
                            httpClient = apiHttpClient(USER_AGENT),
                            baseUrl = { API_URL.toUrl() },
                            token = { settings.getString(KEY_AUTH_TOKEN, null) },
                            userAgent = USER_AGENT,
                        )
                        var showUploadedImages by remember { mutableStateOf(false) }
                        var showMyEvents by remember { mutableStateOf(false) }
                        var showMySubmissions by remember { mutableStateOf(false) }
                        var showMyNotes by remember { mutableStateOf(false) }
                        var showMyComments by remember { mutableStateOf(false) }
                        var showSavedPlaces by remember { mutableStateOf(false) }
                        var showSavedAreas by remember { mutableStateOf(false) }
                        AccountScreen(
                            api = api,
                            db = db,
                            settings = settings,
                            tokenLabel = DESKTOP_TOKEN_LABEL,
                            labels = ACCOUNT_LABELS,
                            profile = { onLoggedOut ->
                                ProfileScreen(
                                    api = api,
                                    db = db,
                                    settings = settings,
                                    profileLabels = PROFILE_LABELS,
                                    formLabels = PROFILE_FORM_LABELS,
                                    imagesLabels = UPLOADED_IMAGES_LABELS,
                                    eventsLabels = MY_EVENTS_LABELS,
                                    submissionsLabels = MY_SUBMISSIONS_LABELS,
                                    notesLabels = MY_NOTES_LABELS,
                                    onOpenSubmissionTicket = { openUrl(it) },
                                    commentsLabels = MY_COMMENTS_LABELS,
                                    savedPlacesLabels = SAVED_PLACES_LABELS,
                                    savedAreasLabels = SAVED_AREAS_LABELS,
                                    mapStyleUrl = HOSTED_STYLE_URL,
                                    mapStyleJson = null,
                                    showUploadedImages = showUploadedImages,
                                    onShowUploadedImagesChange = {
                                        showUploadedImages = it
                                    },
                                    showMyEvents = showMyEvents,
                                    onShowMyEventsChange = { showMyEvents = it },
                                    showMySubmissions = showMySubmissions,
                                    onShowMySubmissionsChange = {
                                        showMySubmissions = it
                                    },
                                    showMyNotes = showMyNotes,
                                    onShowMyNotesChange = { showMyNotes = it },
                                    showMyComments = showMyComments,
                                    onShowMyCommentsChange = { showMyComments = it },
                                    showSavedPlaces = showSavedPlaces,
                                    onShowSavedPlacesChange = { showSavedPlaces = it },
                                    showSavedAreas = showSavedAreas,
                                    onShowSavedAreasChange = { showSavedAreas = it },
                                    onLoggedOut = onLoggedOut,
                                )
                            },
                        )
                    }

                    "payment" -> InvoicePaymentSection(
                        invoice = PaymentInvoice(id = "demo", bolt11 = "lnbc1u1p3exampleinvoice"),
                        labels = INVOICE_SECTION_LABELS,
                        onPay = {},
                        onCopy = {},
                        onStartOver = {},
                    )

                    "addplace" -> AddPlaceForm(
                        busy = false,
                        labels = ADD_PLACE_LABELS,
                        onSubmit = { _, _, _, _, _ -> },
                        onBack = {},
                    )

                    "addevent" -> AddEventForm(
                        busy = false,
                        labels = ADD_EVENT_LABELS,
                        onSubmit = { _, _, _, _, _, _, _ -> },
                    )

                    "addnote" -> AddNoteForm(
                        busy = false,
                        submitted = false,
                        labels = ADD_NOTE_LABELS,
                        icon = DEFAULT_NOTE_ICON,
                        onIconChange = {},
                        onSubmit = { _, _ -> },
                        onBack = {},
                    )

                    "infra" -> {
                        val api = Api(
                            httpClient = apiHttpClient(USER_AGENT),
                            baseUrl = { API_URL.toUrl() },
                            token = { settings.getString(KEY_AUTH_TOKEN, null) },
                            userAgent = USER_AGENT,
                        )
                        InfraDashboardScreen(load = { api.getDashboard() })
                    }

                    else -> Text(text = "Unknown screen: $name")
                }
            }
        }
    }

    // Render once so effects start, then again after a moment: a screen that
    // loads its data off the main thread (the profile) is blank on the first
    // frame and settled by the second. The infra dashboard fetches over the
    // network, which takes a few seconds.
    scene.render()
    Thread.sleep(if (name == "infra") 8000 else 500)
    val bytes = scene.render().encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)?.bytes
    scene.close()
    requireNotNull(bytes) { "could not encode the screenshot" }
    File(path).writeBytes(bytes)
    println("desktop: wrote $path")
}


private const val API_URL = "https://api.btcmap.org"
private const val USER_AGENT = "btcmap-desktop"
private const val HOSTED_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/**
 * Coil's default JVM network fetcher sends OkHttp's own `okhttp/4.12.0` user
 * agent, which the API log counts as a third-party app. Tag image requests with
 * the desktop app's user agent so they land in the Desktop bucket.
 */
private val imageHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build(),
            )
        }
        .build()
}

private fun configureImageLoader(cacheDirectory: File) {
    SingletonImageLoader.setSafe { context ->
        buildImageLoader(context, cacheDirectory)
    }
}

internal fun buildImageLoader(
    context: PlatformContext,
    cacheDirectory: File = File(System.getProperty("java.io.tmpdir")),
): ImageLoader {
    val imageCacheDirectory = File(cacheDirectory, "coil3_disk_cache").apply { mkdirs() }
    return ImageLoader.Builder(context)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { imageHttpClient }))
        }
        .withImageDiskCacheLimit(imageCacheDirectory.absolutePath.toPath())
        .eventListenerFactory(ImageStatsEventListener.Factory)
        .build()
}

private const val DESKTOP_DATABASE_NAME = "btcmap.db"
private val DESKTOP_DATABASE_SIDECARS = listOf("-wal", "-shm", "-journal")

/**
 * Resolves the per-user directories the desktop app keeps its state in. Linux
 * follows the XDG Base Directory Specification; macOS and Windows use their
 * platform data/cache locations. State left in the old `~/.btcmap` directory is
 * migrated once, before the database is opened, when no database exists at the
 * new location yet.
 */
internal class DesktopHome(
    home: File = File(System.getProperty("user.home")),
    environment: Map<String, String> = System.getenv(),
    osName: String = System.getProperty("os.name").orEmpty(),
) {
    /** The user's home directory path, for abbreviating cache paths in stats. */
    val homeDirectory: String = home.path
    private val legacyDirectory = File(home, ".btcmap")
    private val dataDirectory = canonicalDataDirectory(home, environment, osName)
    val cacheDirectory = canonicalCacheDirectory(home, environment, osName)

    init {
        migrateLegacyState()
    }

    fun databaseFile(): File = File(dataDirectory, DESKTOP_DATABASE_NAME)

    fun database(): Database = runBlocking {
        Database(
            driver = BundledSQLiteDriver(),
            path = databaseFile().absolutePath,
            openBundledDatabase = { bundledAsset(Database.bundledFileName()) },
        ).apply { connect() }
    }

    fun cacheFile(): File = File(cacheDirectory, "map-cache").apply { mkdirs() }.let { File(it, "cache.db") }

    fun settings(db: Database): Settings = Settings(
        dbProvider = { db },
        // The desktop app has no SharedPreferences to import from.
        legacyValues = { emptyMap() },
    )

    /**
     * Moves an existing old-location database (and its SQLite sidecars) to the
     * canonical data directory, plus the old map cache when it is still there.
     * A database already present at the canonical path always wins and leaves
     * the legacy directory untouched.
     */
    private fun migrateLegacyState() {
        val legacyDatabase = File(legacyDirectory, DESKTOP_DATABASE_NAME)
        val targetDatabase = databaseFile()
        if (targetDatabase.exists() || !legacyDatabase.exists()) return

        migrateDatabaseFiles(legacyDatabase, targetDatabase)

        val legacyCache = File(legacyDirectory, "map-cache")
        val targetCache = File(cacheDirectory, "map-cache")
        if (legacyCache.exists() && !targetCache.exists()) {
            migrateDirectory(legacyCache, targetCache)
        }
        // Removes the old directory only once everything has moved out of it.
        legacyDirectory.delete()
    }

    private fun migrateDatabaseFiles(legacyDatabase: File, targetDatabase: File) {
        val targetDirectory = targetDatabase.parentFile ?: return
        targetDirectory.mkdirs()
        val names = DESKTOP_DATABASE_SIDECARS.map { "$DESKTOP_DATABASE_NAME$it" } +
            DESKTOP_DATABASE_NAME
        val staged = mutableListOf<Pair<File, File>>()
        val moved = mutableListOf<File>()
        try {
            for (name in names) {
                val source = File(legacyDirectory, name)
                if (!source.exists()) continue
                val temp = File(targetDirectory, ".$name.migrating")
                Files.copy(source.toPath(), temp.toPath(), StandardCopyOption.REPLACE_EXISTING)
                staged += source to temp
            }
            // Move sidecars, then the main database last, so a crash never
            // leaves a canonical database without the WAL/journal it needs.
            for ((source, temp) in staged) {
                val target = File(targetDirectory, source.name)
                moveReplacing(temp, target)
                moved += target
            }
            staged.forEach { (source, _) -> source.delete() }
        } catch (t: Throwable) {
            staged.forEach { (_, temp) -> runCatching { Files.deleteIfExists(temp.toPath()) } }
            if (!targetDatabase.exists()) {
                moved.forEach { runCatching { Files.deleteIfExists(it.toPath()) } }
            }
            throw t
        }
    }

    private fun migrateDirectory(sourceDirectory: File, targetDirectory: File) {
        targetDirectory.parentFile?.mkdirs()
        try {
            Files.move(sourceDirectory.toPath(), targetDirectory.toPath(), StandardCopyOption.ATOMIC_MOVE)
            return
        } catch (_: AtomicMoveNotSupportedException) {
            // Cross-filesystem move: copy into a temporary sibling first.
        }
        val temp = File(targetDirectory.parentFile, ".${targetDirectory.name}.migrating")
        temp.deleteRecursively()
        try {
            copyDirectory(sourceDirectory, temp)
            moveReplacing(temp, targetDirectory)
            sourceDirectory.deleteRecursively()
        } catch (t: Throwable) {
            runCatching { temp.deleteRecursively() }
            throw t
        }
    }

    private fun copyDirectory(source: File, target: File) {
        if (source.isDirectory) {
            target.mkdirs()
            source.listFiles()?.forEach { child -> copyDirectory(child, File(target, child.name)) }
        } else {
            target.parentFile?.mkdirs()
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun moveReplacing(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

private fun canonicalDataDirectory(
    home: File,
    environment: Map<String, String>,
    osName: String,
): File {
    val app = "btcmap"
    val os = osName.lowercase()
    return when {
        os.contains("mac") -> File(home, "Library/Application Support/$app")
        os.contains("win") -> {
            val local = environment["LOCALAPPDATA"]?.takeIf { it.isNotBlank() }
                ?: File(home, "AppData/Local").path
            File(local, app)
        }
        else -> {
            val base = environment["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() }
                ?: File(home, ".local/share").path
            File(base, app)
        }
    }
}

private fun canonicalCacheDirectory(
    home: File,
    environment: Map<String, String>,
    osName: String,
): File {
    val app = "btcmap"
    val os = osName.lowercase()
    return when {
        os.contains("mac") -> File(home, "Library/Caches/$app")
        os.contains("win") -> canonicalDataDirectory(home, environment, osName)
        else -> {
            val base = environment["XDG_CACHE_HOME"]?.takeIf { it.isNotBlank() }
                ?: File(home, ".cache").path
            File(base, app)
        }
    }
}

/**
 * The Material Symbols typeface the icon ligatures need, or null when it is not
 * on disk. The font is the app asset the Android build bundles; packaging it
 * into the desktop distribution is still to do, so for now it is looked up
 * beside the sources (or at `BTCMAP_ICON_FONT`).
 */
private fun loadIconFont(): FontFamily? {
    // The packaged app carries the font as a resource (see the build file); the
    // asset directory is the fallback when running from the sources.
    if (Thread.currentThread().contextClassLoader.getResource(ICON_FONT_RESOURCE) != null) {
        println("desktop: icon font $ICON_FONT_RESOURCE (bundled)")
        return FontFamily(Font(ICON_FONT_RESOURCE))
    }

    val assetDir = File(
        System.getenv("BTCMAP_ICON_FONT")
            ?: System.getProperty("btcmap.iconFontDir")
            ?: "app/src/main/assets",
    )
    val font = assetDir.listFiles { file -> file.name.startsWith("material-symbols") }
        ?.maxByOrNull { it.name }
    println("desktop: icon font ${font?.absolutePath ?: "NOT FOUND (icons will show as text)"}")
    return font?.let { FontFamily(Font(it)) }
}

private const val ICON_FONT_RESOURCE = "material-symbols.ttf"

/** OpenFreeMap's glyph host, used when the bundle carries no manifest. */
private const val HOSTED_GLYPHS_URL = "https://tiles.openfreemap.org/fonts/"

/**
 * Serves `app://map-styles/...` (sprites and glyphs) from the app resources,
 * through the same shared provider the Android host installs.
 */
private fun bundledMapResources(): MapResourceProvider =
    org.btcmap.ui.map.bundledMapResourceProvider(
        readAssetBytes = ::resourceBytes,
        fallbackGlyphBase = HOSTED_GLYPHS_URL,
    )

/** The bundled style at [assetPath], with its sprite and glyph URLs rewritten. */
private fun bundledStyleJson(assetPath: String): String {
    println("desktop: bundled map style $assetPath")
    return org.btcmap.ui.map.bundledStyleJson(::resourceBytes, assetPath)
}

private fun resourceBytes(path: String): ByteArray? =
    Thread.currentThread().contextClassLoader.getResourceAsStream(path)?.readBytes()

/**
 * Opens a bundled resource, or returns null when it is absent. A missing
 * optional prebuilt database is not an error.
 */
private fun bundledAsset(fileName: String): Source? =
    Thread.currentThread().contextClassLoader.getResourceAsStream(fileName)?.source()

/**
 * The string catalog and shared labels, kept in snapshot state so changing the
 * language in settings re-renders every desktop screen immediately. Both are
 * refreshed after the stored language override is applied and whenever the
 * settings screen changes it.
 */
private val desktopStrings = mutableStateOf(Strings.current())
private val desktopLabels = mutableStateOf<AppLabels?>(null)

private val STRINGS: Strings get() = desktopStrings.value
private val LABELS: AppLabels get() = desktopLabels.value ?: error("Desktop labels are not loaded")

private fun refreshDesktopLabels(settings: Settings) {
    settings.applyLanguage()
    val strings = Strings.current()
    desktopStrings.value = strings
    desktopLabels.value = appLabels(
        strings = strings,
        currentStyle = MapStyle.Auto,
        formatNumber = ::defaultFormatNumber,
        formatBytes = ::formatBytes,
        formatFeedDate = ::desktopFeedDate,
    )
}

// The shared labels, named as the desktop screens already expect them.
private val INVOICE_LABELS get() = LABELS.boost.invoice.invoice
private val INVOICE_SECTION_LABELS get() = LABELS.boost.invoice
private val BOOST_LABELS get() = LABELS.boost
private val COMMENT_LABELS get() = LABELS.addComment
private val VERIFIED_FILTER_YEARS get() = LABELS.settings.verifiedFilterYears
private val DESKTOP_DB_STATS_LABELS get() = LABELS.dbStats.dbStats
private val SETTINGS_PAGE_LABELS get() = LABELS.settings
private val COLORS_PAGE_LABELS get() = LABELS.colors
private val DB_STATS_PAGE_LABELS get() = LABELS.dbStats
private val PROFILE_LABELS get() = LABELS.userProfile
private val UPLOADED_IMAGES_LABELS get() = LABELS.uploadedImages
private val MY_EVENTS_LABELS get() = LABELS.myEvents
private val MY_SUBMISSIONS_LABELS get() = LABELS.mySubmissions
private val EVENT_REVIEW_LABELS get() = LABELS.eventReview
private val PROFILE_FORM_LABELS get() = LABELS.profileForm
private val ACCOUNT_LABELS get() = LABELS.account
private val REPORT_LABELS get() = LABELS.report
private val ADD_PLACE_LABELS get() = LABELS.addPlace
private val ADD_EVENT_LABELS get() = LABELS.addEvent
private val EDIT_EVENT_LABELS get() = LABELS.editEvent
private val ADD_NOTE_LABELS get() = LABELS.addNote
private val MY_NOTES_LABELS get() = LABELS.myNotes
private val MY_COMMENTS_LABELS get() = LABELS.myComments
private val SAVED_PLACES_LABELS get() = LABELS.savedPlaces
private val SAVED_AREAS_LABELS get() = LABELS.savedAreas
private val ADD_LOCATION_LABELS get() = LABELS.addLocation
private val PLACE_SHEET_STRINGS get() = LABELS.placeStrings
private val DESKTOP_AREA_STRINGS get() = LABELS.area
private val EVENT_SCREEN_LABELS get() = LABELS.eventScreen

private const val DESKTOP_TOKEN_LABEL = "BTC Map desktop"

/** A medium date for feed rows older than a week. */
private fun desktopFeedDate(iso: String): String = runCatching {
    java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
        .withLocale(java.util.Locale.forLanguageTag(currentLocale()))
        .format(java.time.ZonedDateTime.parse(iso))
}.getOrDefault(iso)
