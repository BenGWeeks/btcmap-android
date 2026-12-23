package org.btcmap.api

import org.btcmap.db.table.user.SavedItem as DbSavedItem
import org.junit.Assert
import org.junit.Test

class UserExtTest {
    @Test
    fun toDbUser_copiesIdentityRolesAndSavedItems() {
        val user = User(
            id = 124,
            name = "Satoshi",
            roles = listOf("admin", "user"),
            savedPlaces = listOf(
                SavedItem(id = 1, name = "Bitcoin Cafe"),
                SavedItem(id = 1, name = "Duplicate"),
            ),
            savedAreas = listOf(SavedItem(id = 2, name = "Downtown")),
            geofence = listOf(3L, 7L),
            displayName = "Nati",
            osmId = 12345L,
            osmUsername = "Mapper",
        )

        val dbUser = user.toDbUser()

        Assert.assertEquals(124L, dbUser.id)
        Assert.assertEquals("Satoshi", dbUser.name)
        Assert.assertEquals(listOf("admin", "user"), dbUser.roles)
        Assert.assertEquals(
            listOf(DbSavedItem(id = 1, name = "Bitcoin Cafe")),
            dbUser.savedPlaces,
        )
        Assert.assertEquals(
            listOf(DbSavedItem(id = 2, name = "Downtown")),
            dbUser.savedAreas,
        )
        Assert.assertEquals(listOf(3L, 7L), dbUser.geofence)
        Assert.assertEquals("Nati", dbUser.displayName)
        Assert.assertEquals(12345L, dbUser.osmId)
        Assert.assertEquals("Mapper", dbUser.osmUsername)
    }
}
