package org.btcmap.account

import org.btcmap.db.table.user.User
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaAdminRolesTest {

    private fun user(
        vararg roles: String,
        geofence: List<Long> = emptyList(),
    ) = User(
        id = 1L,
        name = "tester",
        roles = roles.toList(),
        savedPlaces = emptyList(),
        savedAreas = emptyList(),
        geofence = geofence,
    )

    @Test
    fun areaManagerAndAdminAndRootCanManage() {
        assertTrue(user("area_manager").canManageAreas())
        assertTrue(user("admin").canManageAreas())
        assertTrue(user("root").canManageAreas())
        assertTrue(user("user", "area_manager").canManageAreas())
    }

    @Test
    fun regularUsersCannotManage() {
        assertFalse(user("user").canManageAreas())
        assertFalse(user("event_manager").canManageAreas())
        assertFalse(user().canManageAreas())
    }

    @Test
    fun geofenceRestrictsWhichAreasCanBeManaged() {
        val fenced = user("area_manager", geofence = listOf(1L, 2L))
        assertTrue(fenced.canManageArea(1L))
        assertTrue(fenced.canManageArea(2L))
        assertFalse(fenced.canManageArea(3L))

        val unrestricted = user("area_manager")
        assertTrue(unrestricted.canManageArea(3L))

        assertFalse(user("user", geofence = listOf(1L)).canManageArea(1L))
    }
}
