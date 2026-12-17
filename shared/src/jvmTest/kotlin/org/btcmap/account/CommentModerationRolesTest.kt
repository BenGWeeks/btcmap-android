package org.btcmap.account

import org.btcmap.db.table.user.User
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentModerationRolesTest {

    private fun user(vararg roles: String) = User(
        id = 1L,
        name = "tester",
        roles = roles.toList(),
        savedPlaces = emptyList(),
        savedAreas = emptyList(),
    )

    @Test
    fun moderatorsCanModerateComments() {
        assertTrue(user("area_manager").canModerateComments())
        assertTrue(user("admin").canModerateComments())
        assertTrue(user("root").canModerateComments())
        assertTrue(user("user", "area_manager").canModerateComments())
    }

    @Test
    fun regularUsersCannotModerateComments() {
        assertFalse(user("user").canModerateComments())
        assertFalse(user("event_manager").canModerateComments())
        assertFalse(user().canModerateComments())
    }
}
