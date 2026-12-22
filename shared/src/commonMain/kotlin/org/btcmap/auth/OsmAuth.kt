package org.btcmap.auth

import kotlin.random.Random
import org.btcmap.account.AccountSession
import org.btcmap.api.Api
import org.btcmap.api.CreateTokenResponse
import org.btcmap.api.getUserWithToken
import org.btcmap.api.getOsmAuthorizeUrl
import org.btcmap.api.linkOsm
import org.btcmap.api.signInWithOsm
import org.btcmap.db.Database
import org.btcmap.settings.Settings
import org.btcmap.util.rethrowIfCancellation

private const val KEY_OSM_PENDING_STATE = "osm_oauth_state"
private const val KEY_OSM_PENDING_MODE = "osm_oauth_mode"

private enum class OsmAuthMode { SignIn, Link }

sealed interface OsmAuthOutcome {
    /** OSM sign-in succeeded and the new session is stored. */
    data class SignedIn(
        val username: String,
        val osmId: Long,
        val osmUsername: String?,
    ) : OsmAuthOutcome

    /** The authenticated account was linked to its OSM account. */
    data class Linked(
        val osmId: Long,
        val osmUsername: String?,
    ) : OsmAuthOutcome

    /** The flow failed; [error] is suitable for reporting to the user. */
    data class Failed(
        val error: Throwable,
        /** Whether the failed flow was linking an OSM account rather than signing in. */
        val wasLinking: Boolean = false,
    ) : OsmAuthOutcome
}

/** A user-facing OAuth flow failure that is not an API error. */
class OsmAuthException(message: String) : Exception(message)

/**
 * The OpenStreetMap OAuth 2.0 flow: builds the API-provided authorization URL,
 * remembers the CSRF `state` and what the user was doing across the browser
 * round-trip, and exchanges the callback `code` for a BTC Map session or an
 * identity link.
 *
 * The callback is hosted at `https://app.btcmap.org/osm/callback` (served by
 * the web app and intercepted by the Android App Link), so the same flow works
 * on both hosts.
 */
object OsmAuth {

    /**
     * Starts a sign-in flow and returns the OSM authorization URL to open in the
     * browser. [OsmAuth.complete] verifies the returned `state` against the one
     * stored here.
     */
    suspend fun beginSignIn(api: Api, settings: Settings): String =
        begin(api, settings, OsmAuthMode.SignIn)

    /** Starts linking an OSM account to the signed-in BTC Map account. */
    suspend fun beginLink(api: Api, settings: Settings): String =
        begin(api, settings, OsmAuthMode.Link)

    private suspend fun begin(api: Api, settings: Settings, mode: OsmAuthMode): String {
        val state = randomState()
        settings.putAllDurable(
            mapOf(
                KEY_OSM_PENDING_STATE to state,
                KEY_OSM_PENDING_MODE to mode.name,
            ),
        )
        return try {
            api.getOsmAuthorizeUrl(state)
        } catch (t: Throwable) {
            clearPending(settings)
            throw t
        }
    }

    /**
     * Finishes the flow from the `/osm/callback` query parameters. The pending
     * state and mode are consumed even when the callback is invalid, so a stale
     * callback cannot be replayed.
     */
    suspend fun complete(
        api: Api,
        db: Database,
        settings: Settings,
        code: String?,
        state: String?,
        error: String? = null,
        errorDescription: String? = null,
    ): OsmAuthOutcome {
        val expectedState = settings.getString(KEY_OSM_PENDING_STATE, null)
        val mode = settings.getString(KEY_OSM_PENDING_MODE, null)
            ?.let { stored -> OsmAuthMode.entries.firstOrNull { it.name == stored } }
        clearPending(settings)

        val wasLinking = mode == OsmAuthMode.Link
        if (error != null) {
            return OsmAuthOutcome.Failed(
                OsmAuthException(errorDescription?.takeIf { it.isNotBlank() } ?: error),
                wasLinking = wasLinking,
            )
        }
        if (expectedState.isNullOrBlank() || state.isNullOrBlank() || state != expectedState) {
            return OsmAuthOutcome.Failed(
                OsmAuthException("OpenStreetMap login expired or was tampered with. Please try again."),
                wasLinking = wasLinking,
            )
        }
        if (code.isNullOrBlank()) {
            return OsmAuthOutcome.Failed(
                OsmAuthException("OpenStreetMap did not return an authorization code."),
                wasLinking = wasLinking,
            )
        }
        if (mode == null) {
            return OsmAuthOutcome.Failed(
                OsmAuthException("No OpenStreetMap login is in progress."),
            )
        }

        return when (mode) {
            OsmAuthMode.SignIn -> try {
                val response = api.signInWithOsm(code)
                val user = api.getUserWithToken(response.token)
                storeSignedInSession(
                    db = db,
                    prefs = settings,
                    response = CreateTokenResponse(token = response.token, user = user),
                )
                OsmAuthOutcome.SignedIn(
                    username = response.username,
                    osmId = response.osmId,
                    osmUsername = response.osmUsername,
                )
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                OsmAuthOutcome.Failed(t)
            }

            OsmAuthMode.Link -> try {
                val identity = api.linkOsm(code)
                try {
                    AccountSession.refresh(api, db, settings)
                } catch (t: Throwable) {
                    t.rethrowIfCancellation()
                }
                OsmAuthOutcome.Linked(
                    osmId = identity.osmId,
                    osmUsername = identity.osmUsername,
                )
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                OsmAuthOutcome.Failed(t, wasLinking = true)
            }
        }
    }

    private suspend fun clearPending(settings: Settings) {
        settings.putAllDurable(
            mapOf(
                KEY_OSM_PENDING_STATE to null,
                KEY_OSM_PENDING_MODE to null,
            ),
        )
    }

    private fun randomState(): String {
        val alphabet = "0123456789abcdef"
        return buildString(32) {
            repeat(32) { append(alphabet[Random.nextInt(alphabet.length)]) }
        }
    }
}
