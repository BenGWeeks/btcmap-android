package org.btcmap.comment

data class CommentsAdapterItem(
    val id: Long,
    val comment: String,
    val localizedDate: String,
    /** The public comment author's user id, or null when anonymous. */
    val authorId: Long? = null,
    /** The resolved public author's display name, when it could be fetched. */
    val authorName: String? = null,
    /** The public author's avatar URL, when their profile has one. */
    val authorAvatarUrl: String? = null,
)
