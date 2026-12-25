package org.btcmap.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import org.btcmap.api.Dashboard
import org.btcmap.api.DashboardEndpointCount
import org.btcmap.api.DashboardImport
import org.btcmap.api.DashboardLogs
import org.btcmap.api.DashboardLnd
import org.btcmap.api.DashboardMethodCount
import org.btcmap.api.DashboardOsmSyncTip
import org.btcmap.api.DashboardSyncRun
import org.btcmap.api.DashboardTopUser
import org.btcmap.api.DashboardWallet
import org.btcmap.api.DashboardWalletTx
import org.btcmap.api.DashboardWallets
import org.btcmap.api.DashboardWindow

class InfraDashboardScreenTest {

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun importsCardExpandsTheSources() {
        val dashboard = Dashboard(
            imports = listOf(
                DashboardImport(
                    origin = "square",
                    total = DashboardWindow(d30 = 7),
                ),
            ),
        )

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard })
            }

            onNodeWithText("Unique IPs (24h)").assertIsDisplayed()
            // The source is hidden until its summed row is tapped.
            onNodeWithText("square").assertDoesNotExist()
            onNodeWithText("Total (1d / 7d / 30d)").performClick()
            onNodeWithText("square").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun apiCallsCardExpandsTheLists() {
        val dashboard = Dashboard(
            logs = DashboardLogs(
                topRpcs = listOf(DashboardMethodCount("get_area", 5)),
                topRestApiCalls = listOf(
                    DashboardEndpointCount(method = "GET", path = "/v4/places", count = 3),
                ),
            ),
        )

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard })
            }

            onNodeWithText("RPC (top 10)").performClick()
            onNodeWithText("get_area").assertIsDisplayed()
            onNodeWithText("REST (top 10)").performClick()
            onNodeWithText("GET /v4/places").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun topUsersCardListsTheUsers() {
        val dashboard = Dashboard(
            logs = DashboardLogs(
                topUsers = listOf(
                    DashboardTopUser(userId = 10, name = "Scheduler", count = 1819),
                    DashboardTopUser(userId = 42, name = null, count = 7),
                ),
            ),
        )

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard })
            }

            onNodeWithText("Top users (24h)").assertIsDisplayed()
            onNodeWithText("Scheduler").assertIsDisplayed()
            // A nameless account falls back to its id.
            onNodeWithText("#42").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun lightningCardExpandsTheSplits() {
        val dashboard = Dashboard(
            lnd = DashboardLnd(
                outboundLiquiditySat = 1,
                inboundLiquiditySat = 2,
                totalBalanceSat = 3,
            ),
        )

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard })
            }

            onNodeWithText("Outbound liquidity").performScrollTo().assertIsDisplayed()
            onNodeWithText("Inbound liquidity").performScrollTo().assertIsDisplayed()
            onNodeWithText("Total balance").performScrollTo().assertIsDisplayed()
            onNodeWithText("On-chain total").performScrollTo().performClick()
            onNodeWithText("Confirmed").performScrollTo().assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun walletRowExpandsItsTransactions() {
        val dashboard = Dashboard(
            wallets = DashboardWallets(
                wallets = listOf(
                    DashboardWallet(id = 1, name = "Spending", cachedBalanceSats = 10),
                ),
            ),
        )

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard })
            }

            onNode(hasScrollAction()).performScrollToNode(hasText("Spending"))
            onNodeWithText("Spending").assertIsDisplayed()
            onNodeWithText("Cached").assertDoesNotExist()
            onNodeWithText("Spending").performClick()
            onNode(hasScrollAction()).performScrollToNode(hasText("Cached"))
            onNodeWithText("Cached").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun walletTransactionOpensInMempool() {
        val txId = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"
        val dashboard = Dashboard(
            wallets = DashboardWallets(
                wallets = listOf(
                    DashboardWallet(
                        id = 1,
                        name = "Spending",
                        cachedBalanceSats = 10,
                        cachedTx = listOf(
                            DashboardWalletTx(id = txId, sent = 5, delta = -5),
                        ),
                    ),
                ),
            ),
        )
        var opened: String? = null

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard }, onOpenUrl = { opened = it })
            }

            onNode(hasScrollAction()).performScrollToNode(hasText("Spending"))
            onNodeWithText("Spending").performClick()
            onNode(hasScrollAction()).performScrollToNode(hasText("abcdef012345…"))
            onNodeWithText("abcdef012345…").performClick()
        }

        assertEquals("https://mempool.space/tx/$txId", opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun syncRunsRowExpandsTheRuns() {
        val dashboard = Dashboard(
            syncRuns = listOf(
                DashboardSyncRun(
                    id = 42,
                    durationS = 10.0,
                    elementsCreated = 3,
                    elementsUpdated = 4,
                    elementsDeleted = 5,
                ),
            ),
        )

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard })
            }

            onNode(hasScrollAction()).performScrollToNode(hasText("Success rate"))
            onNodeWithText("1/1").assertIsDisplayed()
            onNodeWithText("10.0s · +3 ~4 -5").assertDoesNotExist()
            onNodeWithText("Success rate").performClick()
            onNode(hasScrollAction()).performScrollToNode(hasText("10.0s · +3 ~4 -5"))
            onNodeWithText("10.0s · +3 ~4 -5").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun osmReplicationCardShowsTheTip() {
        val dashboard = Dashboard(
            osmSyncTip = DashboardOsmSyncTip(
                feed = "minute",
                sequence = 42,
                stateTime = "2026-12-13T06:49:06Z",
                updatedAt = "2026-12-13T06:49:45.662Z",
            ),
        )

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(load = { dashboard })
            }

            onNodeWithText("OSM replication").performScrollTo().assertIsDisplayed()
            onNodeWithText("Feed").performScrollTo().assertIsDisplayed()
            onNodeWithText("minute").performScrollTo().assertIsDisplayed()
            onNodeWithText("42").performScrollTo().assertIsDisplayed()
            onNodeWithText("State time").performScrollTo().assertIsDisplayed()
            onNodeWithText("Updated").performScrollTo().assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun refreshKeyReloadsTheDashboard() {
        var loads = 0

        runComposeUiTest {
            val key = mutableStateOf(0)
            setContent {
                InfraDashboardScreen(load = { loads++; Dashboard() }, refreshKey = key.value)
            }

            waitForIdle()
            assertEquals(1, loads)

            key.value = 1
            waitForIdle()
            assertEquals(2, loads)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun autoRefreshReloadsAfterTheInterval() {
        var loads = 0

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(
                    load = { loads++; Dashboard() },
                    autoRefreshInterval = 100.milliseconds,
                )
            }

            waitUntil(timeoutMillis = 5_000) { loads >= 2 }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun autoRefreshNeverOverlapsLoads() {
        var active = 0
        var maxActive = 0
        var completed = 0

        runComposeUiTest {
            setContent {
                InfraDashboardScreen(
                    load = {
                        active++
                        maxActive = maxOf(maxActive, active)
                        delay(300)
                        active--
                        completed++
                        Dashboard()
                    },
                    autoRefreshInterval = 50.milliseconds,
                )
            }

            // The interval is shorter than a load, so an open-loop timer would
            // pile up requests. Waiting must only ever show one in flight.
            waitUntil(timeoutMillis = 10_000) { completed >= 2 }
        }

        assertEquals(1, maxActive)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun actionsMenuPicksAnInterval() {
        fun label(interval: InfraRefreshInterval): String = when (interval) {
            InfraRefreshInterval.Off -> "Off"
            InfraRefreshInterval.TenSeconds -> "Every 10 seconds"
            InfraRefreshInterval.ThirtySeconds -> "Every 30 seconds"
            InfraRefreshInterval.OneMinute -> "Every minute"
        }

        runComposeUiTest {
            val interval = mutableStateOf(InfraRefreshInterval.Off)
            setContent {
                InfraDashboardActions(
                    actionState = InfraDashboardActionState.Ready,
                    interval = interval.value,
                    onIntervalChange = { interval.value = it },
                    onRefresh = {},
                    refreshLabel = "Refresh",
                    intervalLabel = ::label,
                )
            }

            onNodeWithText("Off").performClick()
            onNodeWithText("Every 10 seconds").performClick()

            assertEquals(InfraRefreshInterval.TenSeconds, interval.value)
            onNodeWithText("Every 10 seconds").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun actionsHideTheIntervalMenuBeforeTheFirstSnapshot() {
        runComposeUiTest {
            setContent {
                InfraDashboardActions(
                    actionState = InfraDashboardActionState.Hidden,
                    interval = InfraRefreshInterval.Off,
                    onIntervalChange = {},
                    onRefresh = {},
                    refreshLabel = "Refresh",
                    intervalLabel = { "Off" },
                )
            }

            onNodeWithText("Off").assertDoesNotExist()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun hidesTheHostActionUntilTheFirstSnapshotArrives() {
        val states = mutableListOf<InfraDashboardActionState>()

        runComposeUiTest {
            val key = mutableStateOf(0)
            setContent {
                InfraDashboardScreen(
                    load = { Dashboard() },
                    refreshKey = key.value,
                    onActionStateChange = { states += it },
                )
            }
            waitForIdle()

            // The initial load shows the screen's own spinner and must not
            // leave a refresh button (or a second spinner) in the action bar.
            assertEquals(
                listOf(
                    InfraDashboardActionState.Hidden,
                    InfraDashboardActionState.Ready,
                ),
                states,
            )

            states.clear()
            key.value = 1
            waitForIdle()
        }

        // A refresh keeps the old content on screen, so the host swaps its
        // refresh action for a spinner around the load.
        assertEquals(
            listOf(
                InfraDashboardActionState.Refreshing,
                InfraDashboardActionState.Ready,
            ),
            states,
        )
    }
}
