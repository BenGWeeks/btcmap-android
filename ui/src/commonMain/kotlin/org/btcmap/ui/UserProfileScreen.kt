package org.btcmap.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.util.preferredUserName

/** The already-resolved strings [UserProfileScreen] renders. */
data class UserProfileLabels(
    val username: String,
    val password: String,
    val savedPlaces: String,
    val savedAreas: String,
    val logOut: String,
    val editUsername: String,
    val editPassword: String,
    val uploadedImages: String,
    val myEvents: String,
    val mySubmissions: String,
    val myNotes: String,
    val myComments: String,
    val profilePhoto: String = org.btcmap.i18n.Strings.current()["profile_photo"],
    val deletePhoto: String = org.btcmap.i18n.Strings.current()["delete_photo"],
    /** The account card's display-name edit row. */
    val editDisplayName: String = org.btcmap.i18n.Strings.current()["change_display_name"],
    /** The profile header's label when a display name is set. */
    val displayName: String = org.btcmap.i18n.Strings.current()["display_name"],
    /** The account card's OpenStreetMap row once an OSM account is linked. */
    val openStreetMap: String = org.btcmap.i18n.Strings.current()["openstreetmap"],
    /** The account card's call to action while no OSM account is linked. */
    val linkOpenStreetMap: String = org.btcmap.i18n.Strings.current()["link_openstreetmap"],
    /** The supporting text under [linkOpenStreetMap]. */
    val osmNotLinked: String = org.btcmap.i18n.Strings.current()["osm_not_linked"],
    /** The linked-row text when OpenStreetMap returned no display name. */
    val osmLinked: String = org.btcmap.i18n.Strings.current()["osm_linked"],
    /** Formats the linked OpenStreetMap display name. */
    val osmLinkedAs: (String) -> String = { username -> org.btcmap.i18n.Strings.current().format("osm_linked_as", username) },
)

data class UserProfileUiState(
    val username: String,
    val password: String,
    val labels: UserProfileLabels,
    val avatarUrl: String? = null,
    /** Bumped to reload [avatarUrl] after its cached copies were evicted. */
    val avatarReloadKey: Int = 0,
    val hasAvatar: Boolean = false,
    /** The optional public display name; null shows the username publicly. */
    val displayName: String? = null,
    /** The linked OpenStreetMap account, or null when none is linked. */
    val osmId: Long? = null,
    val osmUsername: String? = null,
)

/** The window width at or above which the account uses its two-pane layout. */
private val PROFILE_EXPANDED_WIDTH = 840.dp

/** The widest the two-pane layout grows before it stops and centres. */
private val PROFILE_MAX_WIDTH = 1000.dp

/**
 * The signed-in account page: the avatar (initials until a picture is set) and
 * username above the account's edit actions, with the user's saved and
 * submitted content in a second group. [message] is an optional confirmation
 * banner, such as the one shown after a username or password change.
 *
 * The layout follows the Material 3 window size classes: a single column on a
 * phone, and two panes once the window is as wide as [PROFILE_EXPANDED_WIDTH],
 * so a desktop or tablet window uses its width instead of stretching one
 * narrow column across it.
 */
@Composable
fun UserProfileScreen(
    state: UserProfileUiState,
    onEditUsername: () -> Unit,
    onEditPassword: () -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onOpenSavedAreas: () -> Unit,
    onOpenUploadedImages: () -> Unit,
    onOpenMyEvents: () -> Unit,
    onOpenMySubmissions: () -> Unit,
    onOpenMyNotes: () -> Unit,
    onOpenMyComments: () -> Unit,
    onLogOut: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    errorMessage: String? = null,
    onEditAvatar: () -> Unit = {},
    onDeleteAvatar: () -> Unit = {},
    onAvatarAvailability: (Boolean) -> Unit = {},
    onEditDisplayName: () -> Unit = {},
    /** Starts linking an OpenStreetMap account; null hides the row. */
    onLinkOpenStreetMap: (() -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoPane = maxWidth >= PROFILE_EXPANDED_WIDTH
        val contentWidth = if (twoPane) PROFILE_MAX_WIDTH else CONTENT_MAX_WIDTH
        val horizontal = if (maxWidth >= 600.dp) 24.dp else 16.dp

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = contentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontal, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                message?.let { MessageBanner(it) }
                errorMessage?.let { ErrorBanner(it) }

                if (twoPane) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ProfileHeader(
                                state,
                                onEditAvatar,
                                onDeleteAvatar,
                                onAvatarAvailability,
                            )
                            AccountCard(
                                state,
                                onEditUsername,
                                onEditPassword,
                                onEditDisplayName,
                                onLinkOpenStreetMap,
                            )
                            LogOutButton(state.labels.logOut, onLogOut)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            ContentCard(
                                state = state,
                                onOpenSavedPlaces = onOpenSavedPlaces,
                                onOpenSavedAreas = onOpenSavedAreas,
                                onOpenMyEvents = onOpenMyEvents,
                                onOpenMySubmissions = onOpenMySubmissions,
                                onOpenMyNotes = onOpenMyNotes,
                                onOpenMyComments = onOpenMyComments,
                                onOpenUploadedImages = onOpenUploadedImages,
                            )
                        }
                    }
                } else {
                    ProfileHeader(state, onEditAvatar, onDeleteAvatar, onAvatarAvailability)
                    AccountCard(
                        state,
                        onEditUsername,
                        onEditPassword,
                        onEditDisplayName,
                        onLinkOpenStreetMap,
                    )
                    ContentCard(
                        state = state,
                        onOpenSavedPlaces = onOpenSavedPlaces,
                        onOpenSavedAreas = onOpenSavedAreas,
                        onOpenMyEvents = onOpenMyEvents,
                        onOpenMySubmissions = onOpenMySubmissions,
                        onOpenMyNotes = onOpenMyNotes,
                        onOpenMyComments = onOpenMyComments,
                        onOpenUploadedImages = onOpenUploadedImages,
                    )
                    LogOutButton(state.labels.logOut, onLogOut)
                }
            }
        }
    }
}

/** The avatar and preferred name at the top of the account page. */
@Composable
private fun ProfileHeader(
    state: UserProfileUiState,
    onEditAvatar: () -> Unit,
    onDeleteAvatar: () -> Unit,
    onAvatarAvailability: (Boolean) -> Unit,
) {
    val displayName = state.displayName?.takeIf { it.isNotBlank() }
    val primaryName = preferredUserName(state.username, state.displayName)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .semantics { contentDescription = state.labels.profilePhoto }
                .clickable(role = Role.Button, onClick = onEditAvatar),
        ) {
            UserAvatar(
                name = primaryName,
                imageUrl = state.avatarUrl,
                textStyle = MaterialTheme.typography.headlineMedium,
                size = 80.dp,
                onImageAvailability = onAvatarAvailability,
                reloadKey = state.avatarReloadKey,
                revalidate = true,
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MaterialSymbol(glyph = "edit", contentDescription = null, size = 16.sp)
                }
            }
            if (state.hasAvatar) {
                Surface(
                    onClick = onDeleteAvatar,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp)
                        .semantics {
                            contentDescription = state.labels.deletePhoto
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MaterialSymbol(glyph = "delete", contentDescription = null, size = 16.sp)
                    }
                }
            }
        }
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (displayName != null) state.labels.displayName else state.labels.username,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = primaryName,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The username, display name, OpenStreetMap and password rows. */
@Composable
private fun AccountCard(
    state: UserProfileUiState,
    onEditUsername: () -> Unit,
    onEditPassword: () -> Unit,
    onEditDisplayName: () -> Unit,
    onLinkOpenStreetMap: (() -> Unit)?,
) {
    ProfileCard {
        EditRow(
            glyph = "person",
            title = state.labels.editUsername,
            value = state.username,
            onClick = onEditUsername,
        )
        ListDivider()
        EditRow(
            glyph = "badge",
            title = state.labels.editDisplayName,
            value = state.displayName,
            onClick = onEditDisplayName,
        )
        if (state.osmId != null || onLinkOpenStreetMap != null) {
            ListDivider()
            OpenStreetMapRow(state = state, onLink = onLinkOpenStreetMap)
        }
        ListDivider()
        EditRow(
            glyph = "lock",
            title = state.labels.editPassword,
            value = state.password,
            onClick = onEditPassword,
        )
    }
}

/** Shows the linked OSM identity, or starts the OAuth link flow when unlinked. */
@Composable
private fun OpenStreetMapRow(
    state: UserProfileUiState,
    onLink: (() -> Unit)?,
) {
    val linked = state.osmId != null
    val canLink = !linked && onLink != null
    val supporting = if (linked) {
        state.osmUsername
            ?.takeIf { it.isNotBlank() }
            ?.let(state.labels.osmLinkedAs)
            ?: state.labels.osmLinked
    } else {
        state.labels.osmNotLinked
    }
    ListItem(
        headlineContent = {
            Text(
                if (linked) state.labels.openStreetMap else state.labels.linkOpenStreetMap,
            )
        },
        supportingContent = { Text(supporting) },
        leadingContent = { LeadingIcon(if (linked) "public" else "link") },
        trailingContent = {
            MaterialSymbol(
                glyph = if (linked) "check_circle" else "chevron_right",
                contentDescription = null,
                tint = if (linked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .testTag(PROFILE_LINK_OSM_TAG)
            .then(
                if (canLink) {
                    Modifier.clickable(role = Role.Button, onClick = onLink)
                } else {
                    Modifier
                },
            ),
    )
}

/** The saved and submitted content the account owns. */
@Composable
private fun ContentCard(
    state: UserProfileUiState,
    onOpenSavedPlaces: () -> Unit,
    onOpenSavedAreas: () -> Unit,
    onOpenUploadedImages: () -> Unit,
    onOpenMyEvents: () -> Unit,
    onOpenMySubmissions: () -> Unit,
    onOpenMyNotes: () -> Unit,
    onOpenMyComments: () -> Unit,
) {
    ProfileCard {
        NavRow(
            glyph = "bookmark",
            text = state.labels.savedPlaces,
            onClick = onOpenSavedPlaces,
        )
        ListDivider()
        NavRow(
            glyph = "public",
            text = state.labels.savedAreas,
            onClick = onOpenSavedAreas,
        )
        ListDivider()
        NavRow(
            glyph = "storefront",
            text = state.labels.mySubmissions,
            onClick = onOpenMySubmissions,
        )
        ListDivider()
        NavRow(
            glyph = "event",
            text = state.labels.myEvents,
            onClick = onOpenMyEvents,
        )
        ListDivider()
        NavRow(
            glyph = "notes",
            text = state.labels.myNotes,
            onClick = onOpenMyNotes,
        )
        ListDivider()
        NavRow(
            glyph = "comment",
            text = state.labels.myComments,
            onClick = onOpenMyComments,
        )
        ListDivider()
        NavRow(
            glyph = "photo_library",
            text = state.labels.uploadedImages,
            onClick = onOpenUploadedImages,
        )
    }
}

/** A grouped card of account rows. */
@Composable
private fun ProfileCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        content = content,
    )
}

/** A row that opens an edit form, showing the current value underneath when present. */
@Composable
private fun EditRow(
    glyph: String,
    title: String,
    value: String?,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = value?.let {
            {
                Text(
                    text = it,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = { LeadingIcon(glyph) },
        trailingContent = {
            MaterialSymbol(
                glyph = "edit",
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** A row that opens one of the user's content lists. */
@Composable
private fun NavRow(glyph: String, text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        leadingContent = { LeadingIcon(glyph) },
        trailingContent = {
            MaterialSymbol(
                glyph = "chevron_right",
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** A row's leading glyph in a tonal, rounded container. */
@Composable
private fun LeadingIcon(glyph: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            MaterialSymbol(glyph = glyph, contentDescription = null, size = 22.sp)
        }
    }
}

/** A divider inset to start where the row's text starts, past the leading icon. */
@Composable
private fun ListDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 72.dp))
}

@Composable
private fun LogOutButton(label: String, onLogOut: () -> Unit) {
    OutlinedButton(
        onClick = onLogOut,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
        ),
    ) {
        MaterialSymbol(glyph = "logout", contentDescription = null, size = 20.sp)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

/** A confirmation banner, such as the one after a username change. */
@Composable
private fun MessageBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            MaterialSymbol(glyph = "check_circle", contentDescription = null, size = 20.sp)
            Spacer(Modifier.width(12.dp))
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A failure banner, such as the one when a profile photo upload fails. */
@Composable
private fun ErrorBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            MaterialSymbol(glyph = "error", contentDescription = null, size = 20.sp)
            Spacer(Modifier.width(12.dp))
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
