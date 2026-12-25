package org.btcmap.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.window.ComposeUIViewController
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.svg.SvgDecoder
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import org.btcmap.account.AccountSession
import org.btcmap.api.Api
import org.btcmap.api.apiHttpClient
import org.btcmap.db.Database
import org.btcmap.i18n.Strings
import org.btcmap.note.Notes
import org.btcmap.platform.ioDispatcher
import org.btcmap.search.NominatimSearch
import org.btcmap.settings.*
import org.btcmap.sync.Sync
import org.btcmap.sync.SyncManager
import org.btcmap.ui.map.MapLibreOfflinePacks
import org.btcmap.util.rethrowIfCancellation
import org.maplibre.compose.location.LocationPuckPlugin
import org.maplibre.compose.map.DefaultMapRuntime
import platform.Foundation.NSBundle
import platform.Foundation.NSHomeDirectory
import platform.UIKit.*

private const val USER_AGENT = "BTC Map/iOS (Simulator)"

object NearbyLink {
    internal var place by mutableStateOf<Long?>(null)
    fun open(id: Long) { place = id }
}

fun mainViewController(nearby: NearbyStarter): UIViewController {
    DefaultMapRuntime.configure { plugins = listOf(LocationPuckPlugin) }
    return ComposeUIViewController { IosApp(nearby) }
}

@Composable
private fun IosApp(nearby: NearbyStarter) {
    var services by remember { mutableStateOf<AppServices?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            services = startServices()
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            e.printStackTrace()
            failure = e.message ?: "Unable to start BTC Map"
        }
    }

    val app = services
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    var placeId by remember { mutableStateOf<Long?>(null) }
    var languageVersion by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            failure != null -> Text(failure.orEmpty())
            app == null -> CircularProgressIndicator()
            else -> {
                val platform = remember(app) {
                    IosPlatform(app, nearby, { placeId = it }) {
                        scope.launch { messages.showSnackbar(it) }
                    }
                }
                val labels = remember(app, languageVersion) {
                    appLabels(
                        strings = Strings.current(),
                        currentStyle = app.settings.mapStyle,
                        formatNumber = ::formatNumber,
                        formatBytes = ::formatBytes,
                        formatFeedDate = { iso ->
                            runCatching { Instant.parse(iso).localizedDate() }.getOrDefault(iso)
                        },
                    )
                }
                AppRoot(
                    services = app,
                    platform = platform,
                    labels = labels,
                    startRoute = AppRoute.Map,
                    onExit = {},
                    openPlaceId = NearbyLink.place ?: placeId,
                    onOpenPlaceConsumed = { NearbyLink.place = null; placeId = null },
                    onLanguageChanged = { languageVersion++ },
                )
            }
        }
        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

private fun darkTheme() =
    UIScreen.mainScreen.traitCollection.userInterfaceStyle == UIUserInterfaceStyle.UIUserInterfaceStyleDark

@OptIn(coil3.annotation.ExperimentalCoilApi::class)
private suspend fun startServices(): AppServices {
    val home = NSHomeDirectory() + "/Library"
    val resources = checkNotNull(NSBundle.mainBundle.resourcePath).toPath()
    val db = Database(
        driver = BundledSQLiteDriver(),
        path = "$home/btcmap.db",
        openBundledDatabase = { FileSystem.SYSTEM.source(resources / Database.bundledFileName()) },
    )
    val settings = Settings(dbProvider = { db }, legacyValues = { emptyMap() })
    val fontData = withContext(ioDispatcher) {
        db.connect()
        settings.preload()
        settings.applyLanguage()
        FileSystem.SYSTEM.read(resources / "material-symbols.ttf") { readByteArray() }
    }
    val http = apiHttpClient(USER_AGENT)
    val api = Api(
        httpClient = http,
        baseUrl = { settings.apiUrl },
        token = { settings.getString(KEY_AUTH_TOKEN, null) },
        userAgent = USER_AGENT,
    )
    val syncManager = SyncManager(
        sync = { Sync(api, db) },
        refreshUser = { AccountSession.refresh(api, db, settings) },
        syncNotes = { Notes.sync(api, db, settings) },
    )
    val imageCacheDirectory = "$home/Caches/coil3_disk_cache"
    FileSystem.SYSTEM.createDirectories(imageCacheDirectory.toPath())
    val images = ImageLoader.Builder(PlatformContext.INSTANCE)
        .components {
            add(KtorNetworkFetcherFactory(http))
            add(SvgDecoder.Factory())
        }
        .withImageDiskCacheLimit(imageCacheDirectory.toPath())
        .eventListenerFactory(ImageStatsEventListener.Factory)
        .build()
    SingletonImageLoader.setSafe { images }
    val app = AppServices(
        api = api,
        db = db,
        settings = settings,
        syncController = syncManager,
        imageLoader = images,
        imageHomeDirectory = home,
        authTokenLabel = "BTC Map (iOS)",
        offlinePacks = MapLibreOfflinePacks(UIScreen.mainScreen.scale.toFloat()),
        offlineStyleUrlFor = { it.offlineDownloadStyleUrl(darkTheme()) },
        offlineStyleMatches = { a, b -> offlineStyleFamily(a) == offlineStyleFamily(b) },
        styleFor = { MapStyleSpec(it.hostedStyleUrl(darkTheme()), null) },
        usingOpenFreeMap = true,
        iconFont = FontFamily(Font(identity = "material-symbols", data = fontData)),
        nominatimSearch = NominatimSearch.create("$USER_AGENT (https://btcmap.org)"),
    )
    syncManager.startIfIdle()
    return app
}
