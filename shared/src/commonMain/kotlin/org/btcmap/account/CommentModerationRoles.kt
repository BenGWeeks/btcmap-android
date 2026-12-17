package org.btcmap.account

import org.btcmap.db.table.user.User

/** The roles that may moderate place comments. */
val COMMENT_MODERATOR_ROLES = setOf("area_manager", "admin", "root")

/**
 * Whether [user] may use the comment moderation search, delete and restore
 * endpoints. Mirrors the server's rule, which stays authoritative; a geofence
 * still limits which comments the server returns and accepts.
 */
fun User.canModerateComments(): Boolean = roles.any { it in COMMENT_MODERATOR_ROLES }
