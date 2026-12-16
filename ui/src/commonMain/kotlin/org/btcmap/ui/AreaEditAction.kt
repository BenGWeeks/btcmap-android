package org.btcmap.ui

import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.withContext
import org.btcmap.account.canManageArea
import org.btcmap.db.Database
import org.btcmap.platform.ioDispatcher

/** Test tag for the area screen's edit action. */
const val AREA_EDIT_TAG = "area-edit"

/**
 * Whether the signed-in user may edit the area with [areaId]: an area manager,
 * admin or root whose geofence is empty or names this area. Reading it needs the
 * cached user, so it starts false and resolves off the main thread; the server
 * stays authoritative.
 *
 * [reloadKey] lets a host re-read the cached profile when the session changes
 * without leaving the screen.
 */
@Composable
internal fun rememberCanManageArea(
    db: Database,
    areaId: Long,
    reloadKey: Int = 0,
): Boolean {
    var canManage by remember(areaId) { mutableStateOf(false) }

    LaunchedEffect(db, areaId, reloadKey) {
        canManage = withContext(ioDispatcher) {
            db.user.select()?.canManageArea(areaId) == true
        }
    }

    return canManage
}

/**
 * The area screen's edit action for a top bar: an edit icon when [onEdit] is not
 * null (the user may manage this area), nothing otherwise.
 */
@Composable
fun AreaEditAction(
    contentDescription: String,
    onEdit: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (onEdit == null) return

    IconButton(
        onClick = onEdit,
        modifier = modifier.testTag(AREA_EDIT_TAG),
    ) {
        MaterialSymbol(glyph = "edit", contentDescription = contentDescription)
    }
}
