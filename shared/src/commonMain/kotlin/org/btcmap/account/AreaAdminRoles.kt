package org.btcmap.account

import org.btcmap.db.table.user.User

/** The roles that may manage areas. */
val AREA_ADMIN_ROLES = setOf("area_manager", "admin", "root")

/**
 * Whether [user] may manage areas. Mirrors the server's rule (`area_manager`,
 * `admin` or `root`), which stays authoritative, so a stale role cache can at
 * worst offer the screen the server then rejects.
 */
fun User.canManageAreas(): Boolean = roles.any { it in AREA_ADMIN_ROLES }

/**
 * Whether [user] may edit the area with [areaId]. A non-empty geofence limits
 * even an area manager, admin or root to the areas in the fence; an empty
 * geofence is unrestricted. Mirrors the server's `PATCH /v4/areas/{id}` rule,
 * which stays authoritative.
 */
fun User.canManageArea(areaId: Long): Boolean =
    canManageAreas() && (geofence.isEmpty() || areaId in geofence)
