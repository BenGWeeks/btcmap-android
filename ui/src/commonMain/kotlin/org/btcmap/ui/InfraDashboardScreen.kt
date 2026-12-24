package org.btcmap.ui

import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.btcmap.api.Dashboard
import org.btcmap.api.DashboardImport
import org.btcmap.api.DashboardSyncRun
import org.btcmap.api.DashboardWindow
import org.btcmap.i18n.Strings
import org.btcmap.platform.formatInteger
import org.btcmap.stats.StatsEntry
import org.btcmap.stats.StatsSection
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.util.userFacingMessage

/** Test tag on the retry shown after the dashboard fails to load. */
const val INFRA_DASHBOARD_RETRY_TAG = "infra-dashboard-retry"

/** The LND total balance above which the Lightning card flags it. */
private const val LND_BALANCE_ALERT_SAT = 500_000L

/** How old the OSM replication tip's state time can be before it is flagged. */
private val OSM_SYNC_STALE_AFTER = 5.minutes

/** The translated strings the infrastructure dashboard renders. */
data class InfraDashboardStrings(
    val retry: String,
    val website: String,
    val webApp: String,
    val desktop: String,
    val android: String,
    val ios: String,
    val otherApps: String,
    val uniqueIps24h: String,
    val otherHumans: String,
    val bots: String,
    val scripts: String,
    val places: String,
    val addedWindow: String,
    val updatedWindow: String,
    val deletedWindow: String,
    val events: String,
    val createdWindow: String,
    val pendingApproval: String,
    val imports: String,
    val origins: String,
    val none: String,
    val totalWindow: String,
    val pendingWindow: String,
    val revokedWindow: String,
    val requestLogs: String,
    val logFileSize: String,
    val requestsWindow: String,
    val apiCalls24h: String,
    val rpcTop10: String,
    val restTop10: String,
    val topUsers24h: String,
    val users: String,
    val lightningNode: String,
    val status: String,
    val unavailable: String,
    val onchainTotal: String,
    val confirmed: String,
    val unconfirmed: String,
    val inboundLiquidity: String,
    val pendingInbound: String,
    val outboundLiquidity: String,
    val pendingOutbound: String,
    val totalBalance: String,
    val overpassSync: String,
    val runs: String,
    val successRate: String,
    val osmReplication: String,
    val tip: String,
    val feed: String,
    val sequence: String,
    val stateTime: String,
    val updated: String,
    val wallets: String,
    val cached: String,
    val failed: (String) -> String,
    val unknown: String,
    val loadFailed: String,
)

/**
 * What the host's action bar should show for the infrastructure dashboard.
 *
 * The screen is the only source of this state: the initial load and a retry
 * have no snapshot to act on, and auto or manual refreshes are the only loads
 * that run while content is on screen.
 */
enum class InfraDashboardActionState {
    /** Nothing to refresh yet: the screen shows its own spinner or retry. */
    Hidden,

    /** A snapshot is on screen: show the refresh button. */
    Ready,

    /** A refresh is in flight over the snapshot: show a progress indicator. */
    Refreshing,
}

/**
 * The periods the infrastructure dashboard can refresh itself at, in the order
 * the action bar lists them. [period] is zero for "no auto refresh".
 */
enum class InfraRefreshInterval(val period: Duration) {
    Off(Duration.ZERO),
    TenSeconds(10.seconds),
    ThirtySeconds(30.seconds),
    OneMinute(1.minutes),
}

/**
 * The actions the host's bar shows for the infrastructure dashboard: a menu
 * that picks how often to refresh, and the manual refresh button (or the
 * spinner that replaces it while a load is in flight).
 *
 * Both actions appear when the first snapshot does: while the screen shows its
 * own spinner or the initial-load error, the bar stays empty.
 */
@Composable
fun InfraDashboardActions(
    actionState: InfraDashboardActionState,
    interval: InfraRefreshInterval,
    onIntervalChange: (InfraRefreshInterval) -> Unit,
    onRefresh: () -> Unit,
    refreshLabel: String,
    intervalLabel: (InfraRefreshInterval) -> String,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (actionState != InfraDashboardActionState.Hidden) {
            Box {
                TextButton(
                    onClick = { menuOpen = true },
                    contentPadding = PaddingValues(start = 12.dp, end = 4.dp),
                ) {
                    MaterialSymbol(glyph = "timer", contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text(text = intervalLabel(interval))
                    MaterialSymbol(glyph = "arrow_drop_down", contentDescription = null)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    InfraRefreshInterval.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(intervalLabel(option)) },
                            leadingIcon = {
                                if (option == interval) {
                                    MaterialSymbol(glyph = "check", contentDescription = null)
                                } else {
                                    Spacer(Modifier.size(24.dp))
                                }
                            },
                            onClick = {
                                menuOpen = false
                                onIntervalChange(option)
                            },
                        )
                    }
                }
            }
        }

        // The spinner and the button share one 48dp slot, so swapping between
        // them does not shift the action (the row is trailing-aligned, so a
        // narrower item would slide right). Until the first snapshot arrives
        // the slot stays empty.
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (actionState) {
                InfraDashboardActionState.Hidden -> Unit
                InfraDashboardActionState.Ready -> IconButton(onClick = onRefresh) {
                    MaterialSymbol(glyph = "refresh", contentDescription = refreshLabel)
                }
                InfraDashboardActionState.Refreshing -> CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * The infrastructure dashboard: an admin-only snapshot fetched from
 * `GET /v4/dashboard/infra` and rendered as the shared [StatsGrid] cards.
 *
 * The load state machine lives here, like the activity feed's: [load] runs on
 * first composition, on every retry, on a manual refresh and on each
 * [autoRefreshInterval] tick. A failure is shown with a retry, and a success is
 * mapped to cards by [infraDashboardSections].
 *
 * The screen owns the only loader during the initial load, and [onActionStateChange]
 * keeps the host's action bar empty until a snapshot is on screen. A refresh
 * then swaps the host's button for an indicator while the old snapshot stays
 * visible, so only one loader shows at a time. Auto refresh counts down only
 * after the previous load has finished and been rendered, so a slow response
 * never stacks another request behind it.
 */
@Composable
fun InfraDashboardScreen(
    load: suspend () -> Dashboard,
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    /**
     * How long to wait after a completed load before fetching again.
     * [Duration.ZERO] (the default) disables auto refresh.
     */
    autoRefreshInterval: Duration = Duration.ZERO,
    /** Opens a URL in the host's browser; enables the wallet transaction links. */
    onOpenUrl: ((String) -> Unit)? = null,
    /** Reports which action the host's action bar should show. */
    onActionStateChange: (InfraDashboardActionState) -> Unit = {},
    /** The screen's strings; defaults to the current catalog. */
    strings: InfraDashboardStrings = infraDashboardStrings(Strings.current()),
) {
    var dashboard by remember { mutableStateOf<Dashboard?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var autoRefreshKey by remember { mutableIntStateOf(0) }
    var completedLoads by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    val currentOnActionStateChange by rememberUpdatedState(onActionStateChange)

    LaunchedEffect(retryKey, refreshKey, autoRefreshKey) {
        // A retry from the error state has nothing to keep, so it clears the
        // error and shows the spinner. A refresh keeps the current snapshot
        // visible and hot-swaps it when the new one arrives, so the screen
        // never blanks out; a failed refresh keeps the last snapshot too.
        if (dashboard == null) {
            error = null
        }
        loading = true
        // Without a snapshot the centered spinner covers the load, so the
        // host's action bar stays empty. Over a snapshot, a load is a refresh
        // and the host swaps its refresh button for an indicator.
        currentOnActionStateChange(
            if (dashboard != null) {
                InfraDashboardActionState.Refreshing
            } else {
                InfraDashboardActionState.Hidden
            }
        )
        try {
            dashboard = load()
            error = null
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            if (dashboard == null) {
                error = t.userFacingMessage(strings.loadFailed)
            }
        } finally {
            currentOnActionStateChange(
                if (dashboard != null) {
                    InfraDashboardActionState.Ready
                } else {
                    InfraDashboardActionState.Hidden
                }
            )
            loading = false
            completedLoads++
        }
    }

    // The countdown starts only once the previous load has completed and its
    // result has had a frame to appear. Any load in flight cancels it (the
    // effect restarts with `loading` true), so a slow response can never stack
    // another request behind it; the next countdown starts after it lands.
    LaunchedEffect(autoRefreshInterval, loading, completedLoads) {
        if (autoRefreshInterval <= Duration.ZERO || loading || completedLoads == 0) {
            return@LaunchedEffect
        }
        withFrameNanos { }
        delay(autoRefreshInterval)
        autoRefreshKey++
    }

    val currentError = error
    val current = dashboard
    when {
        currentError != null -> Box(modifier.fillMaxSize()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
            ) {
                MaterialSymbol(
                    glyph = "error",
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = currentError,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                TextButton(
                    onClick = { retryKey++ },
                    modifier = Modifier.testTag(INFRA_DASHBOARD_RETRY_TAG),
                ) {
                    Text(strings.retry)
                }
            }
        }

        current == null -> Box(modifier.fillMaxSize()) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }

        else -> StatsGrid(
            sections = infraDashboardSections(current, onOpenUrl, strings = strings),
            modifier = modifier,
            // The action bar sits directly above the grid; the 12dp the stats
            // screens use would read as an empty band under it.
            contentTopPadding = 0.dp,
        )
    }
}

/**
 * Maps a dashboard snapshot to the label/value cards [StatsGrid] renders.
 *
 * A card keeps its summary rows on the card and reveals the fuller breakdown
 * when a row is tapped, so a card that would otherwise open a dialog instead
 * expands in place.
 */
internal fun infraDashboardSections(
    d: Dashboard,
    onOpenUrl: ((String) -> Unit)? = null,
    now: Instant = Clock.System.now(),
    strings: InfraDashboardStrings = infraDashboardStrings(Strings.current()),
): List<StatsSection> = buildList {
    // The official clients are ranked by count so the busiest one is easiest
    // to spot; the catch-all groups stay at the bottom, with scripts last.
    val platformEntries = listOf(
        Triple(strings.website, d.uniqueIps24h.web, "public"),
        Triple(strings.webApp, d.uniqueIps24h.webApp, "web"),
        Triple(strings.desktop, d.uniqueIps24h.desktop, "desktop_windows"),
        Triple(strings.android, d.uniqueIps24h.android, "android"),
        Triple(strings.ios, d.uniqueIps24h.ios, "ios"),
        Triple(strings.otherApps, d.uniqueIps24h.otherApps, "apps"),
    )
    add(
        StatsSection(
            key = "unique-ips",
            title = strings.uniqueIps24h,
            icon = "group",
            entries = platformEntries
                .sortedByDescending { it.second }
                .map { (label, count, icon) ->
                    StatsEntry(label, formatInteger(count), icon = icon)
                } + listOf(
                    StatsEntry(
                        strings.otherHumans,
                        formatInteger(d.uniqueIps24h.otherHumans),
                        icon = "person",
                    ),
                    StatsEntry(strings.bots, formatInteger(d.uniqueIps24h.bots), icon = "smart_toy"),
                    StatsEntry(
                        strings.scripts,
                        formatInteger(d.uniqueIps24h.scripts),
                        icon = "terminal",
                    ),
                ),
        )
    )

    add(
        StatsSection(
            key = "places",
            title = strings.places,
            icon = "storefront",
            entries = listOf(
                StatsEntry(strings.addedWindow, formatWindow(d.places.added)),
                StatsEntry(strings.updatedWindow, formatWindow(d.places.updated)),
                StatsEntry(strings.deletedWindow, formatWindow(d.places.deleted)),
            ),
        )
    )

    val pendingEvents = d.events.pending
    add(
        StatsSection(
            key = "events",
            title = strings.events,
            icon = "event",
            isError = pendingEvents > 0,
            entries = listOf(
                StatsEntry(
                    strings.createdWindow,
                    formatWindow(
                        DashboardWindow(
                            d1 = d.events.d1,
                            d7 = d.events.d7,
                            d30 = d.events.d30,
                        ),
                    ),
                ),
                StatsEntry(
                    strings.pendingApproval,
                    formatInteger(pendingEvents),
                    isError = pendingEvents > 0,
                ),
            ),
        )
    )

    if (d.imports.isEmpty()) {
        add(
            StatsSection(
                key = "imports",
                title = strings.imports,
                icon = "download",
                entries = listOf(StatsEntry(strings.origins, strings.none)),
            )
        )
    } else {
        // One card for every source; each summed row expands to its per-source
        // breakdown.
        add(
            StatsSection(
                key = "imports",
                title = strings.imports,
                icon = "download",
                entries = listOf(
                    StatsEntry(
                        strings.totalWindow,
                        formatWindow(d.imports.sumWindows { it.total }),
                        details = d.imports.map { StatsEntry(it.origin, formatWindow(it.total)) },
                    ),
                    StatsEntry(
                        strings.pendingWindow,
                        formatWindow(d.imports.sumWindows { it.pending }),
                        details = d.imports.map { StatsEntry(it.origin, formatWindow(it.pending)) },
                    ),
                    StatsEntry(
                        strings.revokedWindow,
                        formatWindow(d.imports.sumWindows { it.revoked }),
                        details = d.imports.map { StatsEntry(it.origin, formatWindow(it.revoked)) },
                    ),
                ),
            )
        )
    }

    add(
        StatsSection(
            key = "logs",
            title = strings.requestLogs,
            icon = "receipt_long",
            entries = listOf(
                StatsEntry(strings.logFileSize, formatBytes(d.logs.fileSizeBytes)),
                StatsEntry(strings.requestsWindow, formatWindow(d.logs.requests)),
            ),
        )
    )

    val rpcCalls = d.logs.topRpcs
    val restCalls = d.logs.topRestApiCalls
    // Both kinds of API call share one card; each kind's top-10 list expands
    // under its total.
    add(
        StatsSection(
            key = "api-calls",
            title = strings.apiCalls24h,
            icon = "api",
            entries = listOf(
                StatsEntry(
                    strings.rpcTop10,
                    formatInteger(rpcCalls.sumOf { it.count }),
                    details = rpcCalls.map { StatsEntry(it.method, formatInteger(it.count)) },
                ),
                StatsEntry(
                    strings.restTop10,
                    formatInteger(restCalls.sumOf { it.count }),
                    details = restCalls.map {
                        StatsEntry("${it.method} ${it.path}".trim(), formatInteger(it.count))
                    },
                ),
            ),
        )
    )

    val topUsers = d.logs.topUsers
    if (topUsers.isEmpty()) {
        add(
            StatsSection(
                key = "top-users",
                title = strings.topUsers24h,
                icon = "person",
                entries = listOf(StatsEntry(strings.users, strings.none)),
            )
        )
    } else {
        // One row per user, named where the server knows the account and
        // falling back to the id otherwise.
        add(
            StatsSection(
                key = "top-users",
                title = strings.topUsers24h,
                icon = "person",
                entries = topUsers.map { user ->
                    val label = user.name?.takeIf { it.isNotBlank() } ?: "#${user.userId}"
                    StatsEntry(label, formatInteger(user.count))
                },
            )
        )
    }

    val lnd = d.lnd
    if (lnd == null) {
        add(
            StatsSection(
                key = "lnd",
                title = strings.lightningNode,
                icon = "bolt",
                entries = listOf(StatsEntry(strings.status, strings.unavailable)),
            )
        )
    } else {
        // The node's balance and liquidity on the card, each expanding to its
        // pending or confirmation split; a total over the threshold marks the
        // card's title so the issue is visible without reading every row.
        add(
            StatsSection(
                key = "lnd",
                title = strings.lightningNode,
                icon = "bolt",
                isError = lnd.totalBalanceSat > LND_BALANCE_ALERT_SAT,
                entries = listOf(
                    StatsEntry(
                        strings.onchainTotal,
                        formatSats(lnd.onchainTotalSat),
                        details = listOf(
                            StatsEntry(strings.confirmed, formatSats(lnd.onchainConfirmedSat)),
                            StatsEntry(strings.unconfirmed, formatSats(lnd.onchainUnconfirmedSat)),
                        ),
                    ),
                    StatsEntry(
                        strings.inboundLiquidity,
                        formatSats(lnd.inboundLiquiditySat),
                        details = listOf(
                            StatsEntry(strings.pendingInbound, formatSats(lnd.pendingInboundLiquiditySat)),
                        ),
                    ),
                    StatsEntry(
                        strings.outboundLiquidity,
                        formatSats(lnd.outboundLiquiditySat),
                        details = listOf(
                            StatsEntry(strings.pendingOutbound, formatSats(lnd.pendingOutboundLiquiditySat)),
                        ),
                    ),
                    StatsEntry(
                        strings.totalBalance,
                        formatSats(lnd.totalBalanceSat),
                        isError = lnd.totalBalanceSat > LND_BALANCE_ALERT_SAT,
                    ),
                ),
            )
        )
    }

    if (d.syncRuns.isEmpty()) {
        add(
            StatsSection(
                key = "sync-runs",
                title = strings.overpassSync,
                icon = "sync",
                entries = listOf(StatsEntry(strings.runs, strings.none)),
            )
        )
    } else {
        // The success rate on the card; each run expands under it.
        val succeeded = d.syncRuns.count { it.failedAt == null }
        add(
            StatsSection(
                key = "sync-runs",
                title = strings.overpassSync,
                icon = "sync",
                entries = listOf(
                    StatsEntry(
                        strings.successRate,
                        "$succeeded/${d.syncRuns.size}",
                        details = d.syncRuns.map {
                            StatsEntry("#${it.id} · ${formatTime(it.startedAt)}", syncRunValue(it, strings))
                        },
                    ),
                ),
            )
        )
    }

    val tip = d.osmSyncTip
    if (tip == null) {
        add(
            StatsSection(
                key = "osm-sync-tip",
                title = strings.osmReplication,
                icon = "update",
                entries = listOf(StatsEntry(strings.tip, strings.none)),
            )
        )
    } else {
        // The replication mirror's cursor. `state_time` says how fresh the
        // applied data is and `updated_at` when the local tip last moved, so a
        // stalled mirror shows both timestamps falling behind; a state time
        // older than the threshold is flagged in red.
        add(
            StatsSection(
                key = "osm-sync-tip",
                title = strings.osmReplication,
                icon = "update",
                entries = listOf(
                    StatsEntry(strings.feed, tip.feed),
                    StatsEntry(strings.sequence, formatInteger(tip.sequence)),
                    StatsEntry(
                        strings.stateTime,
                        formatTime(tip.stateTime),
                        isError = isStale(tip.stateTime, now, OSM_SYNC_STALE_AFTER),
                    ),
                    StatsEntry(strings.updated, formatTime(tip.updatedAt)),
                ),
            )
        )
    }

    if (d.wallets.wallets.isEmpty()) {
        add(
            StatsSection(
                key = "wallets",
                title = strings.wallets,
                icon = "account_balance_wallet",
                entries = listOf(StatsEntry(strings.wallets, strings.none)),
            )
        )
    } else {
        // One row per wallet; each wallet expands to its cache time and
        // transactions.
        add(
            StatsSection(
                key = "wallets",
                title = strings.wallets,
                icon = "account_balance_wallet",
                entries = d.wallets.wallets.map { wallet ->
                    StatsEntry(
                        wallet.name,
                        formatSats(wallet.cachedBalanceSats),
                        details = buildList {
                            add(StatsEntry(strings.cached, formatTime(wallet.cachedAt)))
                            wallet.cachedTx.forEach { tx ->
                                add(
                                    StatsEntry(
                                        tx.id.take(12) + "…",
                                        signedSats(tx.delta),
                                        onClick = onOpenUrl?.let { open ->
                                            { open("https://mempool.space/tx/${tx.id}") }
                                        },
                                    )
                                )
                            }
                        },
                    )
                },
            )
        )
    }
}

private fun List<DashboardImport>.sumWindows(
    selector: (DashboardImport) -> DashboardWindow,
): DashboardWindow = fold(DashboardWindow()) { acc, import ->
    val window = selector(import)
    DashboardWindow(
        d1 = acc.d1 + window.d1,
        d7 = acc.d7 + window.d7,
        d30 = acc.d30 + window.d30,
    )
}

private fun formatWindow(window: DashboardWindow): String =
    "${formatInteger(window.d1)} / ${formatInteger(window.d7)} / ${formatInteger(window.d30)}"

private fun formatSats(satoshi: Long): String = "${formatInteger(satoshi)} sat"

private fun signedSats(satoshi: Long): String =
    (if (satoshi >= 0) "+" else "") + formatSats(satoshi)

private fun syncRunValue(run: DashboardSyncRun, strings: InfraDashboardStrings): String =
    if (run.failedAt != null) {
        strings.failed(run.failReason ?: strings.unknown)
    } else {
        "${formatDuration(run.durationS)} · " +
            "+${formatInteger(run.elementsCreated)} " +
            "~${formatInteger(run.elementsUpdated)} " +
            "-${formatInteger(run.elementsDeleted)}"
    }

private fun formatDuration(seconds: Double?): String =
    if (seconds == null) "—" else "${(seconds * 10).roundToLong() / 10.0}s"

private fun formatTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    val instant = runCatching { Instant.parse(raw) }.getOrNull() ?: return raw
    val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    val hour = local.hour.toString().padStart(2, '0')
    val minute = local.minute.toString().padStart(2, '0')
    return "${local.date} $hour:$minute"
}

/** Whether [raw] parses to an instant more than [threshold] before [now]. */
private fun isStale(raw: String?, now: Instant, threshold: Duration): Boolean {
    if (raw.isNullOrBlank()) return false
    val instant = runCatching { Instant.parse(raw) }.getOrNull() ?: return false
    return now - instant > threshold
}
