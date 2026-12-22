package org.btcmap.db.table.user

import kotlinx.serialization.Serializable
import org.btcmap.util.preferredUserName

@Serializable
data class User(
    val id: Long,
    val name: String,
    val roles: List<String>,
    val savedPlaces: List<SavedItem>,
    val savedAreas: List<SavedItem>,
    /**
     * The area ids the account is restricted to, or empty when unrestricted.
     * The default keeps pre-geofence cached profiles decodable.
     */
    val geofence: List<Long> = emptyList(),
    /** Optional public display name; null falls back to [name]. */
    val displayName: String? = null,
    /** Numeric OpenStreetMap user id linked to the account, or null. */
    val osmId: Long? = null,
    /** OpenStreetMap display name cached at link/login time, or null. */
    val osmUsername: String? = null,
)

/** The name to show for this user: the display name when set, else the username. */
val User.preferredName: String
    get() = preferredUserName(name, displayName)
