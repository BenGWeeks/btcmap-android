package org.btcmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.btcmap.util.rethrowIfCancellation

/** Test tag of the my-comments list, used to scroll it in tests. */
const val MY_COMMENTS_LIST_TAG = "my-comments-list"

/** Test tag of the my-comments retry action after a failed load. */
const val MY_COMMENTS_RETRY_TAG = "my-comments-retry"

/** Test tag of the banner shown when a comment action fails. */
const val MY_COMMENTS_ERROR_TAG = "my-comments-error"

/** Test tag prefix for a whole comment card, keyed by the comment id. */
const val MY_COMMENTS_CARD_TAG_PREFIX = "my-comments-card-"

/** Test tag prefix for a comment's public segment, keyed by the comment id. */
const val MY_COMMENTS_PUBLIC_TAG_PREFIX = "my-comments-public-"

/** Test tag prefix for a comment's anonymous segment, keyed by the comment id. */
const val MY_COMMENTS_ANONYMOUS_TAG_PREFIX = "my-comments-anonymous-"

/** Test tag prefix for a comment's delete button, keyed by the comment id. */
const val MY_COMMENTS_DELETE_TAG_PREFIX = "my-comments-delete-"

/** Test tag prefix for a comment's delete confirmation button. */
const val MY_COMMENTS_DELETE_CONFIRM_TAG_PREFIX = "my-comments-delete-confirm-"

/** Test tag prefix for a comment's delete failure message. */
const val MY_COMMENTS_DELETE_ERROR_TAG_PREFIX = "my-comments-delete-error-"

/** Test tag prefix for a deleted comment's restore button, keyed by the comment id. */
const val MY_COMMENTS_RESTORE_TAG_PREFIX = "my-comments-restore-"

/** One of the signed-in user's comments, as the my-comments screen renders it. */
data class MyCommentUi(
    val id: Long,
    val placeId: Long,
    val placeName: String,
    val text: String,
    /** The RFC 3339 timestamp the comment was created at, formatted by the host. */
    val createdAt: String,
    /** Whether the comment hides the author's username. */
    val anonymous: Boolean,
    /** Whether the comment is soft-deleted and can be restored. */
    val deleted: Boolean = false,
)

/** The my-comments screen's strings, so the screen stays resource-free. */
data class MyCommentsLabels(
    val empty: String,
    val failed: String,
    val retry: String,
    /** Names a place the API comment points at but the cache does not hold. */
    val unknownPlace: (Long) -> String,
    /** Formats a comment's creation timestamp for display. */
    val date: (String) -> String,
    /** The segment label for a public comment. */
    val public: String,
    /** The segment label for an anonymous comment. */
    val anonymous: String,
    /** The status shown beside a soft-deleted comment. */
    val deleted: String,
    /** The restore action's label. */
    val restore: String,
    /** Shown when restoring a comment fails. */
    val restoreFailed: String,
    /** Shown when changing a comment's anonymity fails. */
    val actionFailed: String,
    /** The per-row delete action and its confirmation. */
    val delete: DeleteActionLabels,
)

/**
 * The signed-in user's own comments, including anonymous and soft-deleted
 * ones, newest first. Each card shows the place, the comment, its date and
 * either a public/anonymous switch with a delete action or, for a deleted
 * comment, a restore action.
 *
 * The list is loaded through [load], the anonymity changed through
 * [updateAnonymous], deleted through [delete] and restored through [restore],
 * so the host owns the API calls and the screen stays testable. A successful
 * delete marks the row deleted and a successful restore clears it, without a
 * refetch. The screen carries no title of its own: the host shows "My comments"
 * in its own title bar, and its back affordance leaves this screen.
 */
@Composable
fun MyCommentsScreen(
    labels: MyCommentsLabels,
    load: suspend () -> List<MyCommentUi>,
    updateAnonymous: suspend (id: Long, anonymous: Boolean) -> Unit,
    delete: suspend (MyCommentUi) -> Unit,
    restore: suspend (MyCommentUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    var loaded by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var busyIds by remember { mutableStateOf(emptySet<Long>()) }
    var restoringId by remember { mutableStateOf<Long?>(null) }
    val comments = remember { mutableStateListOf<MyCommentUi>() }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        loadFailed = false
        actionError = null
        try {
            val fetched = load()
            comments.clear()
            comments.addAll(fetched)
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            loadFailed = true
        } finally {
            loaded = true
        }
    }

    fun setDeleted(id: Long, deleted: Boolean) {
        val index = comments.indexOfFirst { it.id == id }
        if (index >= 0) comments[index] = comments[index].copy(deleted = deleted)
    }

    fun setAnonymous(id: Long, anonymous: Boolean) {
        val index = comments.indexOfFirst { it.id == id }
        if (index >= 0) comments[index] = comments[index].copy(anonymous = anonymous)
    }

    fun changeAnonymity(comment: MyCommentUi, anonymous: Boolean) {
        if (comment.id in busyIds) return
        actionError = null
        scope.launch {
            busyIds = busyIds + comment.id
            try {
                updateAnonymous(comment.id, anonymous)
                setAnonymous(comment.id, anonymous)
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                actionError = labels.actionFailed
            } finally {
                busyIds = busyIds - comment.id
            }
        }
    }

    fun restoreComment(comment: MyCommentUi) {
        if (restoringId != null) return
        actionError = null
        scope.launch {
            restoringId = comment.id
            try {
                restore(comment)
                setDeleted(comment.id, false)
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                actionError = labels.restoreFailed
            } finally {
                restoringId = null
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    ContentColumn(modifier = modifier) {
        actionError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag(MY_COMMENTS_ERROR_TAG),
            )
        }
        when {
            !loaded -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                CircularProgressIndicator()
            }

            loadFailed -> MyCommentsErrorState(
                message = labels.failed,
                retry = labels.retry,
                onRetry = { scope.launch { reload() } },
                modifier = Modifier.weight(1f),
            )

            comments.isEmpty() -> MyCommentsEmptyState(
                message = labels.empty,
                modifier = Modifier.weight(1f),
            )

            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag(MY_COMMENTS_LIST_TAG),
            ) {
                items(comments, key = { it.id }) { comment ->
                    MyCommentCard(
                        comment = comment,
                        labels = labels,
                        busy = comment.id in busyIds,
                        restoring = restoringId == comment.id,
                        onAnonymousChange = { changeAnonymity(comment, it) },
                        onDelete = { delete(comment) },
                        onDeleted = { setDeleted(comment.id, true) },
                        onRestore = { restoreComment(comment) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyCommentCard(
    comment: MyCommentUi,
    labels: MyCommentsLabels,
    busy: Boolean,
    restoring: Boolean,
    onAnonymousChange: (Boolean) -> Unit,
    onDelete: suspend () -> Unit,
    onDeleted: () -> Unit,
    onRestore: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(MY_COMMENTS_CARD_TAG_PREFIX + comment.id),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.placeName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (comment.deleted) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = labels.deleted,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (comment.deleted) TextDecoration.LineThrough else null,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = labels.date(comment.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                if (comment.deleted) {
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onRestore,
                        enabled = !restoring,
                        modifier = Modifier.testTag(MY_COMMENTS_RESTORE_TAG_PREFIX + comment.id),
                    ) {
                        if (restoring) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            MaterialSymbol(glyph = "restore", contentDescription = null, size = 18.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(labels.restore)
                        }
                    }
                } else {
                    SingleChoiceSegmentedButtonRow {
                        SegmentedButton(
                            selected = !comment.anonymous,
                            onClick = { onAnonymousChange(false) },
                            enabled = !busy,
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag(MY_COMMENTS_PUBLIC_TAG_PREFIX + comment.id),
                        ) {
                            Text(labels.public)
                        }
                        SegmentedButton(
                            selected = comment.anonymous,
                            onClick = { onAnonymousChange(true) },
                            enabled = !busy,
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag(MY_COMMENTS_ANONYMOUS_TAG_PREFIX + comment.id),
                        ) {
                            Text(labels.anonymous)
                        }
                    }
                    DeleteAction(
                        labels = labels.delete,
                        onDelete = onDelete,
                        onDeleted = onDeleted,
                        deleteTag = MY_COMMENTS_DELETE_TAG_PREFIX + comment.id,
                        confirmTag = MY_COMMENTS_DELETE_CONFIRM_TAG_PREFIX + comment.id,
                        errorTag = MY_COMMENTS_DELETE_ERROR_TAG_PREFIX + comment.id,
                    )
                }
            }
        }
    }
}

@Composable
private fun MyCommentsEmptyState(message: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            MaterialSymbol(
                glyph = "comment",
                contentDescription = null,
                size = 48.sp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun MyCommentsErrorState(
    message: String,
    retry: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag(MY_COMMENTS_RETRY_TAG),
            ) {
                Text(retry)
            }
        }
    }
}
