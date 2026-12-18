package org.btcmap.util

/**
 * The name to show for a user: their optional display name when set and
 * non-blank, otherwise their username.
 */
fun preferredUserName(name: String, displayName: String?): String =
    displayName?.takeIf { it.isNotBlank() } ?: name
