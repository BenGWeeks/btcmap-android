package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.btcmap.db.table.place.Marker
import org.btcmap.util.rethrowIfCancellation

/** The test tag prefix of a row's delete action on the manage-comments screen. */
const val MANAGE_COMMENTS_DELETE_TAG_PREFIX = "manage-comments-delete-"

/** The test tag prefix of a row's restore action on the manage-comments screen. */
const val MANAGE_COMMENTS_RESTORE_TAG_PREFIX = "manage-comments-restore-"

/** The test tag of the banner shown when restoring a comment fails. */
const val MANAGE_COMMENTS_RESTORE_ERROR_TAG = "manage-comments-restore-error"

/** The test tag prefix of a whole row on the manage-comments screen. */
const val MANAGE_COMMENTS_ROW_TAG_PREFIX = "manage-comments-row-"

/** The test tag of the manage-comments list, used to scroll it in tests. */
const val MANAGE_COMMENTS_LIST_TAG = "manage-comments-list"

/** The test tag of the load-more (or retry) footer action. */
const val MANAGE_COMMENTS_LOAD_MORE_TAG = "manage-comments-load-more"

/** The test tag of the footer spinner shown while the next page loads. */
const val MANAGE_COMMENTS_LOADING_MORE_TAG = "manage-comments-loading-more"

/** The number of comments requested per page from the moderation search. */
const val MANAGE_COMMENTS_PAGE_SIZE = 100

private const val MANAGE_COMMENTS_LOAD_MORE_KEY = "manage-comments-load-more"

/**
 * The window width at or above which the list splits off a map pane. It is the
 * Material 3 expanded breakpoint, so phones and small tablets keep the
 * single-column list.
 */
private val MANAGE_COMMENTS_WIDE_LAYOUT_WIDTH = 840.dp

/** The width of the comment rail beside the map on a wide window. */
private val MANAGE_COMMENTS_LIST_PANE_WIDTH = 400.dp

/** One comment as the moderation list renders it. */
data class ManageCommentUi(
    val id: Long,
    val placeId: Long,
    val placeName: String,
    val text: String,
    /** The RFC 3339 timestamp the comment was created at, formatted by the host. */
    val createdAt: String,
    /** Whether the comment is soft-deleted and can be restored. */
    val deleted: Boolean = false,
    /** The cached place marker, used to plot the comment on the wide map pane. */
    val placeMarker: Marker? = null,
)

/** The manage-comments screen's strings, so the screen stays resource-free. */
data class ManageCommentsLabels(
    val empty: String,
    val failed: String,
    val retry: String,
    /** Names a place the API comment points at but the cache does not hold. */
    val unknownPlace: (Long) -> String,
    /** Formats a comment's creation timestamp for display. */
    val date: (String) -> String,
    /** The status shown beside a soft-deleted comment. */
    val deleted: String,
    /** The restore action's accessibility label. */
    val restore: String,
    /** Shown when restoring a comment fails. */
    val restoreFailed: String,
    /** The footer action that loads the next page of comments. */
    val loadMore: String,
    /** Shown in the footer when loading the next page fails. */
    val loadMoreFailed: String,
    /** The per-row delete action and its confirmation. */
    val delete: DeleteActionLabels,
)

/**
 * The "manage comments" screen: place comments across the areas the signed-in
 * moderator may see, newest updated first, including soft-deleted comments so
 * they can be restored. Each row shows the place, the comment text, its date
 * and either a delete action or, for a deleted comment, a restore action.
 * Area managers, admins and roots reach it: the settings row is hidden for
 * everyone else, and the server enforces the role and geofence on the search,
 * delete and restore calls.
 *
 * The list is loaded page by page through [load] (offset, limit), deleted
 * through [delete] and restored through [restore], so the host owns the API
 * calls and the screen stays testable. A full page offers a "Load more" footer
 * that fetches the next page and appends it, deduplicating rows that shifted
 * between pages; a successful delete marks the row deleted and a successful
 * restore clears it, without a refetch.
 *
 * Below [MANAGE_COMMENTS_WIDE_LAYOUT_WIDTH] the rows sit in one column. Above
 * it the screen splits into a row rail beside [overviewMap], which plots the
 * comments' places and follows the row selection: picking a row highlights it
 * and flies the map to that place, and a click on the map drops the selection.
 * The screen carries no title of its own: the host shows "Manage comments" in
 * its own bar, and its back affordance leaves this screen.
 */
@Composable
fun ManageCommentsScreen(
    labels: ManageCommentsLabels,
    /** Loads one page of comments: [offset] rows to skip, up to [limit] rows. */
    load: suspend (offset: Int, limit: Int) -> List<ManageCommentUi>,
    delete: suspend (ManageCommentUi) -> Unit,
    restore: suspend (ManageCommentUi) -> Unit,
    pageSize: Int = MANAGE_COMMENTS_PAGE_SIZE,
    modifier: Modifier = Modifier,
    /**
     * The wide layout's map pane. [comments] are the pins to plot — all listed
     * comments, or only the row the user picked — while [fitComments] frame the
     * pane. [onDeselect] runs when the map itself is clicked, so a selection can
     * be dropped and the pane restored to [fitComments].
     */
    overviewMap: @Composable (
        comments: List<ManageCommentUi>,
        fitComments: List<ManageCommentUi>,
        selectedId: Long?,
        onSelect: (Long) -> Unit,
        onDeselect: () -> Unit,
        modifier: Modifier,
    ) -> Unit = { _, _, _, _, _, _ -> },
) {
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var restoreFailed by remember { mutableStateOf(false) }
    var restoringId by remember { mutableStateOf<Long?>(null) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreFailed by remember { mutableStateOf(false) }
    var nextOffset by remember { mutableStateOf(0) }
    val comments = remember { mutableStateListOf<ManageCommentUi>() }
    val scope = rememberCoroutineScope()

    fun setDeleted(id: Long, deleted: Boolean) {
        val index = comments.indexOfFirst { it.id == id }
        if (index >= 0) comments[index] = comments[index].copy(deleted = deleted)
    }

    LaunchedEffect(reloadKey) {
        failed = false
        loaded = false
        restoreFailed = false
        hasMore = false
        loadingMore = false
        loadMoreFailed = false
        nextOffset = 0
        selectedId = null
        try {
            val fetched = load(0, pageSize)
            comments.clear()
            comments.addAll(fetched)
            nextOffset = fetched.size
            hasMore = fetched.size >= pageSize
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            failed = true
        } finally {
            loaded = true
        }
    }

    fun loadMore() {
        if (loadingMore || !hasMore) return
        loadingMore = true
        loadMoreFailed = false
        val offset = nextOffset
        scope.launch {
            try {
                val fetched = load(offset, pageSize)
                nextOffset = offset + fetched.size
                val existingIds = comments.mapTo(mutableSetOf()) { it.id }
                comments.addAll(fetched.filter { it.id !in existingIds })
                hasMore = fetched.size >= pageSize
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                loadMoreFailed = true
            } finally {
                loadingMore = false
            }
        }
    }

    fun restoreComment(comment: ManageCommentUi) {
        if (restoringId != null) return
        restoreFailed = false
        scope.launch {
            restoringId = comment.id
            try {
                restore(comment)
                setDeleted(comment.id, false)
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                restoreFailed = true
            } finally {
                restoringId = null
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        when {
            !loaded -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                CircularProgressIndicator()
            }

            failed -> ManageCommentsStateMessage(
                icon = "error",
                text = labels.failed,
                modifier = Modifier.fillMaxSize(),
                action = {
                    TextButton(onClick = { reloadKey++ }) { Text(labels.retry) }
                },
            )

            comments.isEmpty() -> ManageCommentsStateMessage(
                icon = "comment",
                text = labels.empty,
                modifier = Modifier.fillMaxSize(),
            )

            else -> {
                val listState = rememberLazyListState()
                val selected = comments.firstOrNull { it.id == selectedId }
                val commentList = comments.toList()

                LaunchedEffect(selected?.id) {
                    val id = selected?.id ?: return@LaunchedEffect
                    val index = comments.indexOfFirst { it.id == id }
                    if (index < 0) return@LaunchedEffect
                    if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                        listState.animateScrollToItem(index)
                    }
                }

                if (maxWidth >= MANAGE_COMMENTS_WIDE_LAYOUT_WIDTH) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .width(MANAGE_COMMENTS_LIST_PANE_WIDTH)
                                .fillMaxHeight(),
                        ) {
                            if (restoreFailed) RestoreErrorBanner(labels)
                            ManageCommentsList(
                                comments = comments,
                                labels = labels,
                                listState = listState,
                                selectedId = selected?.id,
                                onSelect = { selectedId = it },
                                restoringId = restoringId,
                                onDelete = { delete(it) },
                                onDeleted = { setDeleted(it, true) },
                                onRestore = { restoreComment(it) },
                                hasMore = hasMore,
                                loadingMore = loadingMore,
                                loadMoreFailed = loadMoreFailed,
                                onLoadMore = { loadMore() },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        VerticalDivider(modifier = Modifier.fillMaxHeight())
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            overviewMap(
                                selected?.let { listOf(it) } ?: commentList,
                                commentList,
                                selected?.id,
                                { selectedId = it },
                                { selectedId = null },
                                Modifier.fillMaxSize(),
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = CONTENT_MAX_WIDTH)
                            .fillMaxWidth()
                            .fillMaxHeight(),
                    ) {
                        if (restoreFailed) RestoreErrorBanner(labels)
                        ManageCommentsList(
                            comments = comments,
                            labels = labels,
                            listState = listState,
                            selectedId = null,
                            onSelect = null,
                            restoringId = restoringId,
                            onDelete = { delete(it) },
                            onDeleted = { setDeleted(it, true) },
                            onRestore = { restoreComment(it) },
                            hasMore = hasMore,
                            loadingMore = loadingMore,
                            loadMoreFailed = loadMoreFailed,
                            onLoadMore = { loadMore() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestoreErrorBanner(labels: ManageCommentsLabels) {
    Text(
        text = labels.restoreFailed,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(MANAGE_COMMENTS_RESTORE_ERROR_TAG),
    )
}

/** The comment rows themselves, shared by the single-column and the rail layouts. */
@Composable
private fun ManageCommentsList(
    comments: List<ManageCommentUi>,
    labels: ManageCommentsLabels,
    listState: LazyListState,
    selectedId: Long?,
    onSelect: ((Long) -> Unit)?,
    restoringId: Long?,
    onDelete: suspend (ManageCommentUi) -> Unit,
    onDeleted: (Long) -> Unit,
    onRestore: (ManageCommentUi) -> Unit,
    hasMore: Boolean,
    loadingMore: Boolean,
    loadMoreFailed: Boolean,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 8.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(MANAGE_COMMENTS_LIST_TAG),
    ) {
        items(comments, key = { it.id }) { comment ->
            ManageCommentRow(
                comment = comment,
                labels = labels,
                selected = comment.id == selectedId,
                onClick = onSelect?.let { select -> { select(comment.id) } },
                restoring = restoringId == comment.id,
                onDelete = { onDelete(comment) },
                onDeleted = { onDeleted(comment.id) },
                onRestore = { onRestore(comment) },
            )
        }
        if (hasMore) {
            item(key = MANAGE_COMMENTS_LOAD_MORE_KEY) {
                ManageCommentsLoadMoreFooter(
                    labels = labels,
                    loading = loadingMore,
                    failed = loadMoreFailed,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

/** The pagination footer: load-more/retry action or the next-page spinner. */
@Composable
private fun ManageCommentsLoadMoreFooter(
    labels: ManageCommentsLabels,
    loading: Boolean,
    failed: Boolean,
    onLoadMore: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
        when {
            loading -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .size(24.dp)
                    .testTag(MANAGE_COMMENTS_LOADING_MORE_TAG),
            )

            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = labels.loadMoreFailed,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(
                    onClick = onLoadMore,
                    modifier = Modifier.testTag(MANAGE_COMMENTS_LOAD_MORE_TAG),
                ) {
                    Text(labels.retry)
                }
            }

            else -> TextButton(
                onClick = onLoadMore,
                modifier = Modifier.testTag(MANAGE_COMMENTS_LOAD_MORE_TAG),
            ) {
                Text(labels.loadMore)
            }
        }
    }
}

/** One comment: its place, text, date and delete or restore action. */
@Composable
private fun ManageCommentRow(
    comment: ManageCommentUi,
    labels: ManageCommentsLabels,
    selected: Boolean,
    onClick: (() -> Unit)?,
    restoring: Boolean,
    onDelete: suspend () -> Unit,
    onDeleted: () -> Unit,
    onRestore: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag(MANAGE_COMMENTS_ROW_TAG_PREFIX + comment.id)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = comment.placeName,
                style = MaterialTheme.typography.bodyLarge,
                color = if (comment.deleted) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = if (comment.deleted) TextDecoration.LineThrough else null,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = labels.date(comment.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (comment.deleted) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = labels.deleted,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (comment.deleted) {
            IconButton(
                onClick = onRestore,
                enabled = !restoring,
                modifier = Modifier.testTag(MANAGE_COMMENTS_RESTORE_TAG_PREFIX + comment.id),
            ) {
                if (restoring) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                    )
                } else {
                    MaterialSymbol(glyph = "restore", contentDescription = labels.restore)
                }
            }
        } else {
            DeleteAction(
                labels = labels.delete,
                onDelete = onDelete,
                onDeleted = onDeleted,
                deleteTag = MANAGE_COMMENTS_DELETE_TAG_PREFIX + comment.id,
            )
        }
    }
}

/**
 * One centred state: a symbol over a message and, for a failure, a retry action.
 */
@Composable
private fun ManageCommentsStateMessage(
    icon: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.fillMaxWidth().padding(24.dp),
    ) {
        MaterialSymbol(
            glyph = icon,
            contentDescription = null,
            size = 48.sp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.let {
            Spacer(modifier = Modifier.height(8.dp))
            it()
        }
    }
}
