package org.btcmap.util

import kotlinx.coroutines.TimeoutCancellationException
import org.btcmap.api.ApiException
import org.btcmap.api.ApiTransportException

/**
 * Returns a message that is safe to show to the user. Only server messages for
 * client errors are user-actionable; transport, parse and server-side failures
 * fall back to [fallback] so internal details are not exposed.
 *
 * A connectivity failure can use its own [transportFallback] when the screen
 * wants to tell the user to check their connection rather than abandon the
 * action; when it is omitted, [fallback] is used as before.
 */
fun Throwable.userFacingMessage(
    fallback: String,
    transportFallback: String = fallback,
): String = when {
    this is ApiTransportException || this is TimeoutCancellationException -> transportFallback
    else -> (this as? ApiException)
        ?.takeIf { it.code in 400..499 }
        ?.message
        ?.takeIf { it.isNotBlank() }
        ?: fallback
}
