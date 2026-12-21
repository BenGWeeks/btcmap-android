package org.btcmap.api

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.btcmap.util.toJsonObject

/** The signed-in account returned by `POST /v4/auth/osm`. */
data class OsmAuthResponse(
    val token: String,
    val username: String,
    val osmId: Long,
    val osmUsername: String?,
)

/** The linked OpenStreetMap identity returned by the OSM link endpoints. */
data class OsmIdentity(
    val osmId: Long,
    val osmUsername: String?,
)

/**
 * Fetches the OpenStreetMap authorization URL from the API
 * (`GET /v4/auth/osm/authorize`). [state] is echoed back by OSM and verified
 * when the callback reaches the app.
 */
suspend fun Api.getOsmAuthorizeUrl(state: String? = null): String {
    val url = buildUrl("v4", "auth", "osm", "authorize") {
        state?.takeIf { it.isNotBlank() }?.let { parameters.append("state", it) }
    }
    return call(
        method = HttpMethod.Get,
        url = url,
        withoutAuth = true,
        clearSessionOnUnauthorized = false,
    ) { body ->
        val authorizeUrl = body.toJsonObject().string("url")
        if (authorizeUrl.isBlank()) {
            throw ApiParseException("OSM authorize response is missing a URL")
        }
        authorizeUrl
    }
}

/**
 * Exchanges an OSM OAuth authorization code for a BTC Map session
 * (`POST /v4/auth/osm`). Creates the BTC Map account on first sign-in.
 */
suspend fun Api.signInWithOsm(code: String): OsmAuthResponse {
    val url = buildUrl("v4", "auth", "osm")
    val req = buildJsonObject {
        put("code", code)
    }
    return call(
        method = HttpMethod.Post,
        url = url,
        withoutAuth = true,
        clearSessionOnUnauthorized = false,
        body = req,
    ) { body ->
        val parsed = body.toJsonObject()
        val token = parsed.string("token")
        if (token.isBlank()) {
            throw ApiParseException("OSM sign-in response is missing a token")
        }
        OsmAuthResponse(
            token = token,
            username = parsed.string("username"),
            osmId = parsed.long("osm_id"),
            osmUsername = parsed.stringOrNull("osm_username"),
        )
    }
}

/**
 * Links an OSM account to the signed-in BTC Map account
 * (`PUT /v4/users/me/osm`).
 */
suspend fun Api.linkOsm(code: String): OsmIdentity {
    val url = buildUrl("v4", "users", "me", "osm")
    val req = buildJsonObject {
        put("code", code)
    }
    return call(method = HttpMethod.Put, url = url, body = req) { body ->
        body.toJsonObject().toOsmIdentity()
    }
}

/** Reads the linked OSM identity (`GET /v4/users/me/osm`), or null when unlinked. */
suspend fun Api.getOsmIdentity(): OsmIdentity? {
    val url = buildUrl("v4", "users", "me", "osm")
    return call(HttpMethod.Get, url) { body -> body.toJsonObject().toOsmIdentityOrNull() }
}

/** Removes the linked OSM account (`DELETE /v4/users/me/osm`). */
suspend fun Api.unlinkOsm() {
    val url = buildUrl("v4", "users", "me", "osm")
    call(HttpMethod.Delete, url) { }
}

private fun JsonObject.toOsmIdentityOrNull(): OsmIdentity? {
    val osmId = longOrNull("osm_id") ?: return null
    return OsmIdentity(
        osmId = osmId,
        osmUsername = stringOrNull("osm_username"),
    )
}

private fun JsonObject.toOsmIdentity(): OsmIdentity =
    toOsmIdentityOrNull() ?: throw ApiParseException("OSM identity response is missing osm_id")
