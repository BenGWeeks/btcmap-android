package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.random.Random
import org.btcmap.api.Api
import org.btcmap.api.userAvatarUrl

/** The pixel bound avatars are requested at, matching the largest surface drawing one. */
internal const val USER_AVATAR_IMAGE_SIZE = 320

/** The pixel bound comment-row avatars are requested at. */
internal const val COMMENT_AVATAR_IMAGE_SIZE = 120

/**
 * A small avatar URL for a user id shown beside their content. A fresh query
 * nonce avoids reusing a cached missing-avatar response when the user has since
 * added one.
 */
fun Api.avatarThumbnailUrl(userId: Long): String {
    return userAvatarUrl(
        userId = userId,
        width = COMMENT_AVATAR_IMAGE_SIZE,
        height = COMMENT_AVATAR_IMAGE_SIZE,
    ) + "&v=${Random.nextInt(1, Int.MAX_VALUE)}"
}

/** The URL of a public comment author's avatar. */
fun Api.commentAuthorAvatarUrl(userId: Long): String = avatarThumbnailUrl(userId)

/**
 * The letters shown in an avatar circle: the initials of up to two
 * separator-delimited parts ("foo-bar" -> "FB"), or the first two characters
 * of a single-part username ("johnsmith" -> "JO").
 */
internal fun avatarInitials(username: String): String {
    val parts = username.trim()
        .map { if (it.isLetterOrDigit()) it else ' ' }
        .joinToString("")
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
    return when (parts.size) {
        0 -> ""
        1 -> parts[0].take(2).uppercase()
        else -> parts.take(2).map { it.first() }.joinToString("").uppercase()
    }
}

/**
 * A tonal circular avatar showing [name]'s initials, with [imageUrl] drawn over
 * them when the account has a profile picture. It is decorative, so the name
 * rendered beside it is the only announcement.
 *
 * [onImageAvailability] reports whether the picture loaded, so the account
 * screen can offer deleting it only when one is actually set.
 */
@Composable
internal fun UserAvatar(
    name: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    size: Dp = 40.dp,
    onImageAvailability: ((Boolean) -> Unit)? = null,
) {
    var failed by remember(imageUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clearAndSetSemantics {},
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = avatarInitials(name),
                    style = textStyle,
                    maxLines = 1,
                )
            }
        }
        if (imageUrl != null && !failed) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { onImageAvailability?.invoke(true) },
                onError = {
                    failed = true
                    onImageAvailability?.invoke(false)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The anonymous-person avatar shown when a comment or activity has no public author. */
@Composable
internal fun AnonymousAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .size(size)
            .clearAndSetSemantics {},
    ) {
        Box(contentAlignment = Alignment.Center) {
            MaterialSymbol(
                glyph = "person",
                contentDescription = null,
            )
        }
    }
}

/** A tonal circular avatar showing [name]'s initials, with no profile picture. */
@Composable
internal fun InitialsAvatar(
    name: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    UserAvatar(
        name = name,
        textStyle = textStyle,
        modifier = modifier,
        size = size,
    )
}
