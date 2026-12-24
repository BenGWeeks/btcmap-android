package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import org.btcmap.api.Api
import org.btcmap.api.userAvatarUrl

/** The pixel bound avatars are requested at, matching the largest surface drawing one. */
internal const val USER_AVATAR_IMAGE_SIZE = 320

/** The pixel bound comment-row avatars are requested at. */
internal const val COMMENT_AVATAR_IMAGE_SIZE = 120

/**
 * A small avatar URL for a user id shown beside their content. The URL is
 * stable so Coil can cache it; the signed-in user's avatar is evicted on change
 * by [evictUserAvatar].
 */
fun Api.avatarThumbnailUrl(userId: Long): String {
    return userAvatarUrl(
        userId = userId,
        width = COMMENT_AVATAR_IMAGE_SIZE,
        height = COMMENT_AVATAR_IMAGE_SIZE,
    )
}

/** The URL of a public comment author's avatar. */
fun Api.commentAuthorAvatarUrl(userId: Long): String = avatarThumbnailUrl(userId)

/**
 * Every avatar URL variant the app loads for [userId], so replacing or removing
 * the picture can evict all cached copies.
 */
internal fun Api.avatarCacheUrls(userId: Long): List<String> = listOf(
    userAvatarUrl(
        userId = userId,
        width = USER_AVATAR_IMAGE_SIZE,
        height = USER_AVATAR_IMAGE_SIZE,
    ),
    avatarThumbnailUrl(userId),
)

/**
 * Drops [userId]'s cached avatars from Coil's memory and disk caches so the
 * next load fetches the picture that is actually stored.
 */
fun ImageLoader.evictUserAvatar(api: Api, userId: Long) {
    for (url in api.avatarCacheUrls(userId)) {
        memoryCache?.remove(MemoryCache.Key(url))
        diskCache?.remove(url)
    }
}

/** Whether [url] already has a copy in Coil's memory or disk cache. */
private fun ImageLoader.hasCachedImage(url: String): Boolean {
    if (memoryCache?.get(MemoryCache.Key(url)) != null) return true
    val snapshot = diskCache?.openSnapshot(url) ?: return false
    snapshot.close()
    return true
}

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
 * screen can offer deleting it only when one is actually set. Changing
 * [reloadKey] restarts the load even though [imageUrl] is unchanged.
 * [fallbackImageUrl] is tried when [imageUrl] is null or fails to load, so a
 * linked account without a picture can still fall back to an OSM avatar.
 *
 * When [revalidate] is true and [imageUrl] is already cached, the cached copy
 * is drawn immediately while a background request checks the server; a fresh
 * response replaces it, and a failed check leaves the cached copy in place.
 */
@Composable
internal fun UserAvatar(
    name: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    fallbackImageUrl: String? = null,
    size: Dp = 40.dp,
    onImageAvailability: ((Boolean) -> Unit)? = null,
    reloadKey: Any? = null,
    revalidate: Boolean = false,
) {
    var usingFallback by remember(imageUrl, fallbackImageUrl, reloadKey) { mutableStateOf(false) }
    var failed by remember(imageUrl, fallbackImageUrl, reloadKey) { mutableStateOf(false) }
    // Bumped after a background revalidation stores a fresh image, restarting
    // the AsyncImage even though its URL did not change.
    var refreshedKey by remember(imageUrl, reloadKey) { mutableStateOf(0) }
    val activeUrl = if (usingFallback) fallbackImageUrl else imageUrl ?: fallbackImageUrl
    val context = LocalPlatformContext.current
    LaunchedEffect(imageUrl, reloadKey, revalidate) {
        if (!revalidate || imageUrl == null) return@LaunchedEffect
        val imageLoader = SingletonImageLoader.get(context)
        // Without a cached copy AsyncImage below is already checking the server.
        if (!imageLoader.hasCachedImage(imageUrl)) return@LaunchedEffect
        val result = imageLoader.execute(
            ImageRequest.Builder(context)
                .data(imageUrl)
                // Bypass both caches for the read side so the request reaches
                // the server, while still storing the fresh response.
                .memoryCachePolicy(CachePolicy.WRITE_ONLY)
                .diskCachePolicy(CachePolicy.WRITE_ONLY)
                .build(),
        )
        if (result is SuccessResult) {
            failed = false
            refreshedKey++
        }
    }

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
        if (activeUrl != null && !failed) {
            key(activeUrl, reloadKey, refreshedKey) {
                AsyncImage(
                    model = activeUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { onImageAvailability?.invoke(true) },
                    onError = {
                        if (!usingFallback && imageUrl != null && fallbackImageUrl != null) {
                            usingFallback = true
                        } else {
                            failed = true
                            onImageAvailability?.invoke(false)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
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
