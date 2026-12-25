package org.btcmap.web

import org.btcmap.settings.appearance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.svg.SvgDecoder
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.btcmap.account.AccountSession
import org.btcmap.api.Api
import org.btcmap.api.apiHttpClient
import org.btcmap.api.getArea
import org.btcmap.api.getEvent
import org.btcmap.api.getPlace
import org.btcmap.api.toArea
import org.btcmap.api.toEvent
import org.btcmap.api.toPlace
import org.btcmap.auth.OsmAuth
import org.btcmap.auth.OsmAuthOutcome
import org.btcmap.bundle.BundledAreas
import org.btcmap.bundle.BundledComments
import org.btcmap.bundle.BundledEvents
import org.btcmap.bundle.BundledPlaces
import org.btcmap.db.Database
import org.btcmap.db.table.area.Area
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.place.Place
import org.btcmap.i18n.Strings
import org.btcmap.i18n.getLocalizedName
import org.btcmap.note.Notes
import org.btcmap.platform.ioDispatcher
import org.btcmap.search.NominatimSearch
import org.btcmap.settings.KEY_AUTH_TOKEN
import org.btcmap.settings.MapStyle
import org.btcmap.settings.Settings
import org.btcmap.settings.applyLanguage
import org.btcmap.settings.hostedStyleUrl
import org.btcmap.settings.mapStyle
import org.btcmap.sync.Sync
import org.btcmap.sync.SyncManager
import org.btcmap.ui.AppRoot
import org.btcmap.ui.AppTheme
import org.btcmap.ui.AppRoute
import org.btcmap.ui.AppServices
import org.btcmap.ui.ImageStatsEventListener
import org.btcmap.ui.MapStyleSpec
import org.btcmap.ui.map.configureWebMapRuntime
import org.btcmap.ui.appLabels
import org.btcmap.ui.formatBytes
import org.btcmap.ui.urlPath
import org.btcmap.util.DeepLink
import org.btcmap.util.deepLinkForPath
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.util.toUrl
import org.btcmap.util.userFacingMessage
import org.w3c.dom.HTMLElement

private const val API_URL = "https://api.btcmap.org"
private const val USER_AGENT = "btcmap-web"
private const val DATABASE_NAME = "btcmap.db"
private const val BUNDLES_PATH = "bundles"

@JsFun("(path) => { window.history.pushState(null, '', path); }")
private external fun jsPushPath(path: String)

@JsFun("(path) => { window.history.replaceState(window.history.state, '', path); }")
private external fun jsReplacePath(path: String)

@JsFun("(name) => { window.performance.mark(name); }")
private external fun performanceMark(name: String)

/**
 * Compose renders into a canvas inside an open shadow root and sets an inline
 * `touch-action: pan-y pinch-zoom` on it, which the shell's `canvas` rule
 * cannot reach across the shadow boundary. iOS Safari ignores root-level
 * `touch-action` for page pinch, so without this the browser takes a
 * two-finger gesture and cancels the map's pointer stream instead of letting
 * MapLibre zoom. Lock every canvas, including shadow-root ones, to
 * `touch-action: none`.
 */
@JsFun(
    """() => {
        const lock = (root) => {
            for (const el of root.querySelectorAll("*")) {
                if (el.tagName === "CANVAS") {
                    el.style.setProperty("touch-action", "none", "important");
                }
                if (el.shadowRoot) lock(el.shadowRoot);
            }
        };
        const app = document.getElementById("app");
        if (app) lock(app);
    }""",
)
private external fun lockCanvasTouchAction()

/**
 * The bundled style URL for [style], served from this site's own CDN origin.
 * The bundled JSON keeps the same style choices as the hosted URLs while
 * avoiding a separate cross-origin request with no cache policy.
 */
private fun webStyleUrl(style: MapStyle, darkSystemTheme: Boolean): String {
    val name = when (style) {
        MapStyle.Auto -> if (darkSystemTheme) "dark" else "light"
        MapStyle.Dark, MapStyle.DarkMatter -> "dark"
        MapStyle.Liberty -> "liberty"
        MapStyle.Positron -> "positron"
        MapStyle.Bright -> "bright"
    }
    return document.baseURI.substringBeforeLast('/') + "/map-styles/" + name + ".json"
}

/** The URL of the bundled snapshot at [name], on the same origin as the shell. */
private fun bundleUrl(name: String): String {
    val base = document.baseURI.substringBeforeLast('/')
    return "$base/$BUNDLES_PATH/$name"
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // The browser runtime needs the location puck plugin registered before the
    // first map is created.
    configureWebMapRuntime()
    // Compose empties its container when it starts, so it mounts in #app while
    // the shell's startup screen (index.html) sits beside it and stays up until
    // Compose has painted a frame.
    val container = document.getElementById("app") as? HTMLElement ?: document.body!!
    ComposeViewport(container) {
        WebApp()
    }
}

@Composable
private fun WebApp() {
    LaunchedEffect(Unit) {
        // The HTML startup screen covers the canvas; drop it after the first
        // composed frame so the blank canvas is never visible, and mark the app
        // as started so the shell does not show its "taking too long" message.
        withFrameNanos { }
        lockCanvasTouchAction()
        document.documentElement?.setAttribute("data-app-ready", "true")
        document.getElementById("startup")?.remove()
        performanceMark("btcmap:first-frame")
    }

    var loaded by remember { mutableStateOf<WebServices?>(null) }
    var failure by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var openPlaceId by remember { mutableStateOf<Long?>(null) }
    // The event a link opened, resolved before the root renders so the app
    // shows it straight away instead of the map and then a jump to the event.
    var pendingEvent by remember { mutableStateOf<Event?>(null) }
    // A route a browser history change asked the app to show.
    var pendingRoute by remember { mutableStateOf<AppRoute?>(null) }
    // A path the browser popped to, resolved against the database once loaded.
    var poppedPath by remember { mutableStateOf<String?>(null) }
    // The first route callback mirrors the URL the app started on; later ones
    // write the new screen back into the address bar.
    var firstRoute by remember { mutableStateOf(true) }
    // Bumped when the settings change the UI language, so the labels rebuild
    // without recreating the whole app.
    var labelsVersion by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        try {
            val web = WebServices.create(
                onMessage = { message = it },
                onOpenPlace = { openPlaceId = it },
            )
            performanceMark("btcmap:services-ready")
            when (
                val link = deepLinkForPath(
                    window.location.pathname,
                    window.location.search.removePrefix("?"),
                )
            ) {
                is DeepLink.OsmCallback -> {
                    val outcome = OsmAuth.complete(
                        api = web.app.api,
                        db = web.app.db,
                        settings = web.app.settings,
                        code = link.code,
                        state = link.state,
                        error = link.error,
                        errorDescription = link.errorDescription,
                    )
                    jsReplacePath("/")
                    when (outcome) {
                        is OsmAuthOutcome.SignedIn -> {
                            pendingRoute = AppRoute.UserProfile
                        }

                        is OsmAuthOutcome.Linked -> {
                            pendingRoute = AppRoute.UserProfile
                            message = Strings.current()["osm_account_linked"]
                        }

                        is OsmAuthOutcome.Failed -> {
                            val fallback = if (outcome.wasLinking) {
                                "failed_to_link_osm"
                            } else {
                                "failed_to_sign_in"
                            }
                            message = outcome.error.userFacingMessage(Strings.current()[fallback])
                        }
                    }
                }

                is DeepLink.Event -> {
                    val event = web.eventById(link.id)
                    pendingEvent = event
                    if (event == null) jsReplacePath("/")
                }

                is DeepLink.Place -> {
                    val place = web.placeById(link.id)
                    if (place == null) {
                        jsReplacePath("/")
                    } else {
                        pendingRoute = AppRoute.Place(link.id, place.getLocalizedName())
                    }
                }

                is DeepLink.Area -> {
                    val area = web.area(link.id, link.alias)
                    if (area == null) {
                        jsReplacePath("/")
                    } else {
                        pendingRoute = area.asRoute()
                    }
                }

                null -> Unit
            }
            performanceMark("btcmap:deep-link-resolved")
            loaded = web
        } catch (t: Throwable) {
            failure = true
        }
    }

    LaunchedEffect(Unit) {
        window.addEventListener("popstate", {
            poppedPath = window.location.pathname
        })
    }

    LaunchedEffect(poppedPath, loaded) {
        val path = poppedPath ?: return@LaunchedEffect
        val web = loaded ?: return@LaunchedEffect
        poppedPath = null
        when (val link = deepLinkForPath(path)) {
            is DeepLink.Event -> {
                val event = web.eventById(link.id)
                if (event == null) {
                    jsReplacePath("/")
                    pendingRoute = AppRoute.Map
                } else {
                    pendingRoute = AppRoute.EventDetails(event)
                }
            }

            is DeepLink.Place -> {
                val place = web.placeById(link.id)
                if (place == null) {
                    jsReplacePath("/")
                    pendingRoute = AppRoute.Map
                } else {
                    pendingRoute = AppRoute.Place(link.id, place.getLocalizedName())
                }
            }

            is DeepLink.Area -> {
                val area = web.area(link.id, link.alias)
                if (area == null) {
                    jsReplacePath("/")
                    pendingRoute = AppRoute.Map
                } else {
                    pendingRoute = area.asRoute()
                }
            }

            is DeepLink.OsmCallback -> pendingRoute = AppRoute.Map

            null -> pendingRoute = AppRoute.Map
        }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2_500)
            message = null
        }
    }

    AppTheme {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val web = loaded
            when {
                failure -> StartupMessage(
                    title = Strings.current()["could_not_start"],
                    body = Strings.current()["could_not_start_message"],
                )
                web == null -> Loading()
                else -> {
                    val labels = remember(labelsVersion, web) {
                        appLabels(
                            strings = Strings.current(),
                            currentStyle = web.app.settings.mapStyle,
                            formatNumber = ::formatNumber,
                            formatBytes = ::formatBytes,
                            formatFeedDate = ::formatFeedDate,
                        )
                    }
                    AppRoot(
                        services = web.app,
                        platform = web.platform,
                        labels = labels,
                        startRoute = AppRoute.Map,
                        onExit = {},
                        openPlaceId = openPlaceId,
                        onOpenPlaceConsumed = { openPlaceId = null },
                        pendingEvent = pendingEvent,
                        onEventConsumed = { pendingEvent = null },
                        pendingRoute = pendingRoute,
                        onPendingRouteConsumed = { pendingRoute = null },
                        onRouteChanged = { route ->
                            document.title = titleFor(route)
                            performanceMark("btcmap:route:" + route.urlPath())
                            if (firstRoute) {
                                firstRoute = false
                            } else {
                                val currentPath = window.location.pathname
                                val path = route.urlPath()
                                if (path != currentPath) jsPushPath(path)
                            }
                        },
                        onLanguageChanged = {
                            web.app.settings.applyLanguage()
                            labelsVersion++
                        },
                    )
                }
            }

            message?.let { text ->
                Surface(
                    color = MaterialTheme.colorScheme.inverseSurface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp),
                ) {
                    Text(
                        text = text,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Text(
            text = Strings.current()["loading_app"],
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun StartupMessage(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/**
 * The browser tab's title for the screen on top. The map and the screens that
 * sit between it and an event keep the app's name, while an event names itself
 * so a tab opened from a link is recognisable among others.
 */
private fun titleFor(route: AppRoute): String = when (route) {
    is AppRoute.EventDetails -> "${route.event.name} - BTC Map"
    is AppRoute.Place -> route.placeName?.let { "$it - BTC Map" } ?: "BTC Map"
    is AppRoute.Area -> route.areaName?.let { "$it - BTC Map" } ?: "BTC Map"
    is AppRoute.AreaClaim -> route.areaName.takeIf { it.isNotBlank() }?.let { "$it - BTC Map" } ?: "BTC Map"
    is AppRoute.AreaIssues -> route.areaName.takeIf { it.isNotBlank() }?.let { "$it - BTC Map" } ?: "BTC Map"
    else -> "BTC Map"
}

private fun Area.asRoute(): AppRoute.Area = AppRoute.Area(
    areaId = id,
    areaName = getLocalizedName(),
    urlAlias = urlAlias,
)

/** The web host's services, built once the database worker has opened. */
private class WebServices(
    val app: AppServices,
    val platform: WebAppPlatform,
) {
    /**
     * Resolves a deep-linked event, preferring the local snapshot and falling
     * back to the API for one the database has not synced yet. A bad or
     * deleted id resolves to null, which leaves the app on the map.
     */
    suspend fun eventById(id: Long): Event? = withContext(ioDispatcher) {
        app.db.event.selectById(id) ?: try {
            app.api.getEvent(id).toEvent()
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            null
        }
    }

    /**
     * Resolves a deep-linked place, preferring the local cache and falling back
     * to the API for one the database has not synced yet. An unknown or deleted
     * id resolves to null, which leaves the app on the map.
     */
    suspend fun placeById(id: Long): Place? = withContext(ioDispatcher) {
        app.db.place.selectById(id) ?: try {
            val place = app.api.getPlace(id).toPlace()
            if (place.deletedAt != null) {
                null
            } else {
                app.db.place.insert(listOf(place))
                place
            }
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            null
        }
    }

    /**
     * Resolves a deep-linked area by numeric id or URL alias, preferring the
     * local cache and falling back to the API for one the database has not
     * synced yet. An unknown or deleted area resolves to null, which leaves the
     * app on the map.
     */
    suspend fun area(id: Long?, alias: String?): Area? = withContext(ioDispatcher) {
        val key = id?.toString() ?: alias ?: return@withContext null
        app.db.area.selectByIdOrAlias(key) ?: try {
            val area = app.api.getArea(key).toArea()
            app.db.area.insert(listOf(area))
            area
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            null
        }
    }

    companion object {
        @OptIn(coil3.annotation.ExperimentalCoilApi::class)
        suspend fun create(
            onMessage: (String) -> Unit,
            onOpenPlace: (Long) -> Unit,
        ): WebServices {
            val database = WebDatabase.create(
                snapshotUrl = bundleUrl(Database.bundledFileName()),
                snapshotVersion = Database.VERSION,
            )
            val db = Database(driver = database, path = DATABASE_NAME).apply { connect() }
            val settings = Settings(dbProvider = { db }, legacyValues = { emptyMap() })
            settings.preload()
            settings.applyLanguage()

            val http = apiHttpClient(USER_AGENT)

            // Loading the typeface from its bytes gives the marker bitmaps the
            // real font on the first frame. A FontFamily that is still loading
            // when the services are built would keep the icon names as text.
            val iconFont = FontFamily(
                Font(
                    identity = "material-symbols",
                    data = http.get(WEB_ICON_FONT_URL).body(),
                ),
            )

            val api = Api(
                httpClient = http,
                baseUrl = { API_URL.toUrl() },
                token = { settings.getString(KEY_AUTH_TOKEN, null) },
                userAgent = USER_AGENT,
            )

            val syncManager = SyncManager(
                sync = { Sync(api, db) },
                refreshUser = { AccountSession.refresh(api, db, settings) },
                syncNotes = { Notes.sync(api, db, settings) },
                // The snapshots are served from this site's CDN origin, so a
                // fresh install gets its data from the edge instead of pulling
                // every row from the API. The import fetches them lazily, after
                // checking the database, so a seeded install downloads nothing.
                seedPlaces = { onBatch ->
                    val imported = database.importBundle(
                        bundle = "places",
                        url = bundleUrl(BundledPlaces.FILE_NAME),
                        onProgress = onBatch,
                    )
                    performanceMark("btcmap:seed:places")
                    imported
                },
                seedEvents = {
                    val imported = database.importBundle(
                        bundle = "events",
                        url = bundleUrl(BundledEvents.FILE_NAME),
                    )
                    performanceMark("btcmap:seed:events")
                    imported
                },
                seedComments = {
                    val imported = database.importBundle(
                        bundle = "comments",
                        url = bundleUrl(BundledComments.FILE_NAME),
                    )
                    performanceMark("btcmap:seed:comments")
                    imported
                },
                seedAreas = {
                    val imported = database.importBundle(
                        bundle = "areas",
                        url = bundleUrl(BundledAreas.FILE_NAME),
                    )
                    performanceMark("btcmap:seed:areas")
                    imported
                },
            )

            // Image requests omit the app's User-Agent header: on the browser
            // it triggers a CORS preflight that the static image host does not
            // answer, so Coil cannot load area icons in Firefox.
            val imageHttp = apiHttpClient(userAgent = null)
            val imageLoader = ImageLoader.Builder(PlatformContext.INSTANCE)
                .components {
                    add(KtorNetworkFetcherFactory(imageHttp))
                    // Community icons are SVGs; the JVM hosts pick this up
                    // through the library's service loader, the browser has to
                    // register it explicitly.
                    add(SvgDecoder.Factory())
                }
                // Keep Coil's default empty disk cache: the browser has no
                // okio FileSystem, and configuring one makes every image load
                // fail with UnsupportedOperationException.
                .eventListenerFactory(ImageStatsEventListener.Factory)
                .build()
            // AsyncImage resolves through Coil's singleton, not through the
            // loader passed to AppServices, so make them the same instance.
            SingletonImageLoader.setSafe { imageLoader }

            val platform = WebAppPlatform(
                onOpenPlace = onOpenPlace,
                onMessage = onMessage,
            )

            val app = AppServices(
                api = api,
                db = db,
                settings = settings,
                syncController = syncManager,
                imageLoader = imageLoader,
                imageHomeDirectory = "/",
                authTokenLabel = "BTC Map (web)",
                offlinePacks = NoOfflinePacks(),
                offlineStyleUrlFor = { style -> style.hostedStyleUrl(settings.appearance.isDark(systemDarkTheme())) },
                offlineStyleMatches = { _, _ -> false },
                usingOpenFreeMap = true,
                styleFor = { style -> MapStyleSpec(webStyleUrl(style, settings.appearance.isDark(systemDarkTheme())), null) },
                iconFont = iconFont,
                nominatimSearch = NominatimSearch.create("$USER_AGENT (https://btcmap.org)"),
            )

            syncManager.startIfIdle()
            return WebServices(app, platform)
        }
    }
}
