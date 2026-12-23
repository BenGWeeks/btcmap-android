package org.btcmap.ui

import androidx.compose.ui.test.*
import kotlin.test.*
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import org.btcmap.db.table.place.Place
import org.btcmap.db.table.user.SavedItem
import org.btcmap.db.table.user.User
import org.btcmap.ui.map.BusinessType

class NearbyAlertsTest {
    private val now = Instant.parse("2026-12-01T12:00:00Z")
    private val fix = NearbyFix(52.2, 0.12, 12.0, 1.4, now)
    private val db = testDatabase()
    private val settings = testSettings(db)
    private val empty = AlertHistory(null, now)
    private val cafe = place(1, "Coffee", 52.201, 0.12)
    private val pizza = place(2, "Pizza", 52.202, 0.12).copy(icon = "local_pizza", verifiedAt = now)

    @Test
    fun onlyEligibleMerchantsInsideTheCircleAreGroupedNearestFirst() = runBlocking {
        db.place.insert(listOf(
            pizza.copy(boostedUntil = now + 1.days), cafe,
            cafe.copy(id = 3, lat = 52.202, lon = 0.123),
            cafe.copy(id = 4, icon = "local_atm"),
            cafe.copy(id = 5, icon = "currency_exchange"),
            cafe.copy(id = 6, deletedAt = now),
        ))
        val batch = assertNotNull(findNearby(db, AlertOptions(), fix, empty, now, 12))
        assertEquals(listOf(1L, 2L), batch.ids)
        assertEquals("Coffee", batch.name)
        assertEquals(111, batch.meters)
        assertNull(findNearby(db, AlertOptions(radius = 100), fix, empty, now, 12))
    }

    @Test
    fun respectsLocalFiltersAndNeverBroadensSavedWhenSignedOut() = runBlocking {
        db.place.insert(listOf(cafe, pizza))
        suspend fun ids(options: AlertOptions) = findNearby(db, options, fix, empty, now, 12)?.ids
        assertEquals(listOf(2L), ids(AlertOptions(types = setOf(BusinessType.Restaurant))))
        assertEquals(listOf(2L), ids(AlertOptions(recent = true)))
        assertNull(ids(AlertOptions(saved = true)))
        db.user.insert(User(42, "user", emptyList(), listOf(SavedItem(1, "Coffee")), emptyList()))
        assertEquals(listOf(1L), ids(AlertOptions(saved = true)))
        assertEquals(listOf(2L), ids(AlertOptions(discovery = true)))
        assertNull(ids(AlertOptions(recent = true, saved = true)))
    }

    @Test
    fun ignoresStaleInaccurateFastNightAndExpiredFixes() = runBlocking {
        db.place.insert(listOf(cafe))
        suspend fun match(point: NearbyFix = fix, hour: Int = 12, options: AlertOptions = AlertOptions()) =
            findNearby(db, options, point, empty, now, hour)
        assertNull(match(fix.copy(time = now - 2.minutes)))
        assertNull(match(fix.copy(accuracy = 150.0)))
        assertNull(match(fix.copy(speed = 16.0)))
        assertNull(match(fix.copy(lat = Double.NaN)))
        assertNull(match(hour = 21))
        assertNull(match(hour = 7))
        assertNotNull(match(hour = 8))
        assertNotNull(match(hour = 20))
        assertNotNull(match(hour = 23, options = AlertOptions(quiet = false)))
        assertNull(match(options = AlertOptions(until = now.epochSeconds)))
    }

    @Test
    fun cooldownSurvivesRestartAndExpires() = runBlocking {
        db.place.insert(listOf(cafe, pizza))
        val batch = assertNotNull(findNearby(db, AlertOptions(), fix, empty, now, 12))
        val stored = empty.record(batch, now)
        db.place.insert(listOf(cafe.copy(id = 3)))
        suspend fun at(t: Instant) = findNearby(db, AlertOptions(), fix.copy(time = t), AlertHistory(stored, t), t, 12)
        assertNull(at(now + 9.minutes))
        assertEquals(listOf(3L), at(now + 10.minutes)?.ids)
        assertEquals(3, at(now + 30.days)?.ids?.size)
    }

    @Test
    fun crossesTheDateLine() = runBlocking<Unit> {
        db.place.insert(listOf(cafe.copy(lon = -179.999, lat = fix.lat)))
        assertNotNull(findNearby(db, AlertOptions(), fix.copy(lon = 179.999), empty, now, 12))
    }

    @Test
    fun defaultOnWaitsForConsentAndOptOutPersists() {
        val session = NearbySession(db, settings)
        val starts = mutableListOf<Boolean>()
        val starter = object : NearbyStarter {
            override fun start(session: NearbySession, requestPermissions: Boolean) { starts.add(requestPermissions) }
        }
        assertTrue(session.enabled)
        session.resume(starter)
        assertTrue(starts.isEmpty())
        session.start(starter)
        assertEquals(listOf(true), starts)
        session.unavailable()
        session.resume(starter)
        assertTrue(session.failed)
        val next = NearbySession(db, settings)
        next.resume(starter)
        assertEquals(listOf(true, false), starts)
        next.disable()
        val reopened = NearbySession(db, settings)
        reopened.resume(starter)
        assertFalse(reopened.enabled)
        assertFalse(reopened.needsDisclosure)
        assertEquals(2, starts.size)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun decliningDisclosureDoesNotRequestPermissionsAndPreferencesPersist() = runComposeUiTest {
        val session = NearbySession(db, settings)
        val starter = object : NearbyStarter {
            override fun start(session: NearbySession, requestPermissions: Boolean) = error("Unexpected permission request")
        }
        setContent {
            AppTheme {
                if (session.needsDisclosure) NearbySetup(session, starter)
                else NearbySettings(session, starter, true) {}
            }
        }
        onNodeWithText("No thanks").performClick()
        onNodeWithText("Notify me nearby").assertIsOff()
        onNodeWithText("500 m").performClick()
        onNodeWithText("All business types").performClick()
        onNodeWithText("Restaurants").performClick()
        onNodeWithText("Close").performClick()
        val options = AlertOptions.read(settings)
        assertEquals(500, options.radius)
        assertEquals(setOf(BusinessType.Restaurant), options.types)
    }

    private fun place(id: Long, name: String, lat: Double, lon: Double) = Place(
        id = id,
        updatedAt = Instant.parse("2024-01-01T00:00:00Z"),
        lat = lat,
        lon = lon,
        icon = "local_cafe",
        name = name,
        localizedName = null,
        verifiedAt = null,
        address = null,
        openingHours = null,
        phone = null,
        website = null,
        email = null,
        twitter = null,
        facebook = null,
        instagram = null,
        line = null,
        requiredAppUrl = null,
        boostedUntil = null,
        comments = null,
        telegram = null,
        osmId = null,
    )
}
