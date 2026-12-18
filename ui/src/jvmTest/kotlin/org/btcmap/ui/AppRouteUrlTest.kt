package org.btcmap.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import org.btcmap.db.table.event.Event
import kotlin.time.Instant

/** The browser paths the web host mirrors as the app navigates. */
class AppRouteUrlTest {

    private val event = Event(
        id = 42L,
        lat = 7.8,
        lon = 98.3,
        name = "Phuket Bitcoin Meetup",
        website = null,
        startsAt = Instant.parse("2026-11-01T18:00:00Z"),
        endsAt = null,
    )

    @Test
    fun map_hasTheRootPath() {
        assertEquals("/", AppRoute.Map.urlPath())
    }

    @Test
    fun event_hasItsEventPath() {
        assertEquals("/events/42", AppRoute.EventDetails(event).urlPath())
    }

    @Test
    fun place_hasItsMerchantPath() {
        assertEquals("/merchant/6556", AppRoute.Place(6556L).urlPath())
        assertEquals("/merchant/6556", AppRoute.Place(6556L, "Cafe").urlPath())
    }

    @Test
    fun area_hasItsAreaPath() {
        assertEquals("/area/7", AppRoute.Area(7L).urlPath())
        assertEquals("/area/7", AppRoute.Area(7L, "Grand Paris").urlPath())
        assertEquals(
            "/areas/grand-paris",
            AppRoute.Area(7L, "Grand Paris", "grand-paris").urlPath(),
        )
    }

    @Test
    fun screensWithoutAnAddressUseTheRootPath() {
        assertEquals("/", AppRoute.Settings.urlPath())
        assertEquals("/", AppRoute.UserProfile.urlPath())
        assertEquals("/", AppRoute.AreaClaim(7L, "Grand Paris").urlPath())
        assertEquals("/", AppRoute.AreaIssues(7L, "Grand Paris").urlPath())
    }
}
