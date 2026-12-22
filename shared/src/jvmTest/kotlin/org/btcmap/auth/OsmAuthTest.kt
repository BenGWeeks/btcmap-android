package org.btcmap.auth

import kotlinx.coroutines.runBlocking
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import org.btcmap.api.Api
import org.btcmap.api.ApiTestBase
import org.btcmap.db.Database
import org.btcmap.db.testDatabase
import org.btcmap.settings.Settings
import org.btcmap.settings.authToken
import org.junit.Assert
import org.junit.Test

class OsmAuthTest : ApiTestBase() {

    private fun settings(db: Database) =
        Settings(dbProvider = { db }, legacyValues = { emptyMap() })

    @Test
    fun beginSignIn_fetchesAuthorizationUrlAndStoresState() = runBlocking<Unit> {
        enqueueJson("""{"url":"https://www.openstreetmap.org/oauth2/authorize?state=abc"}""")
        val db = testDatabase()
        val prefs = settings(db)

        val url = OsmAuth.beginSignIn(api(), prefs)

        Assert.assertEquals("https://www.openstreetmap.org/oauth2/authorize?state=abc", url)
        val state = prefs.getString("osm_oauth_state", null)
        Assert.assertNotNull(state)
        Assert.assertEquals("SignIn", prefs.getString("osm_oauth_mode", null))
        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/auth/osm/authorize", request.url.encodedPath)
        Assert.assertEquals(state, request.url.queryParameter("state"))
    }

    @Test
    fun completeSignIn_exchangesCodeAndStoresSession() = runBlocking<Unit> {
        enqueueJson("""{"url":"https://www.openstreetmap.org/oauth2/authorize?state=abc"}""")
        val db = testDatabase()
        val prefs = settings(db)
        val api = api()
        OsmAuth.beginSignIn(api, prefs)
        val state = prefs.getString("osm_oauth_state", null)!!
        takeRequest()

        enqueueJson(
            """{"token":"osm-token","username":"mapper","osm_id":123,"osm_username":"Mapper"}""",
        )
        enqueueJson("""{"id":7,"name":"mapper","roles":["user"],"saved_places":[],"saved_areas":[]}""")

        val outcome = OsmAuth.complete(
            api = api,
            db = db,
            settings = prefs,
            code = "code-1",
            state = state,
        )

        Assert.assertTrue(outcome is OsmAuthOutcome.SignedIn)
        val signedIn = outcome as OsmAuthOutcome.SignedIn
        Assert.assertEquals("mapper", signedIn.username)
        Assert.assertEquals(123L, signedIn.osmId)
        Assert.assertEquals("Mapper", signedIn.osmUsername)
        Assert.assertEquals("osm-token", prefs.authToken)
        Assert.assertEquals("mapper", db.user.select()?.name)
        Assert.assertNull(prefs.getString("osm_oauth_state", null))

        val exchange = takeRequest()
        Assert.assertEquals("POST", exchange.method)
        Assert.assertEquals("/v4/auth/osm", exchange.url.encodedPath)
        Assert.assertEquals("""{"code":"code-1"}""", exchange.jsonBody())

        val profile = takeRequest()
        Assert.assertEquals("GET", profile.method)
        Assert.assertEquals("/v4/users/me", profile.url.encodedPath)
        Assert.assertEquals("Bearer osm-token", profile.headers["Authorization"])
    }

    @Test
    fun completeSignIn_rejectsStateMismatchWithoutCallingApi() = runBlocking<Unit> {
        enqueueJson("""{"url":"https://www.openstreetmap.org/oauth2/authorize?state=abc"}""")
        val db = testDatabase()
        val prefs = settings(db)
        val api = api()
        OsmAuth.beginSignIn(api, prefs)
        takeRequest()

        val outcome = OsmAuth.complete(
            api = api,
            db = db,
            settings = prefs,
            code = "code-1",
            state = "wrong",
        )

        Assert.assertTrue(outcome is OsmAuthOutcome.Failed)
        Assert.assertNull(prefs.authToken)
        Assert.assertEquals(1, server.requestCount)
    }

    @Test
    fun completeSignIn_reportsOsmError() = runBlocking<Unit> {
        enqueueJson("""{"url":"https://www.openstreetmap.org/oauth2/authorize?state=abc"}""")
        val db = testDatabase()
        val prefs = settings(db)
        val api = api()
        OsmAuth.beginSignIn(api, prefs)
        val state = prefs.getString("osm_oauth_state", null)!!
        takeRequest()

        val outcome = OsmAuth.complete(
            api = api,
            db = db,
            settings = prefs,
            code = null,
            state = state,
            error = "access_denied",
            errorDescription = "User denied access",
        )

        Assert.assertTrue(outcome is OsmAuthOutcome.Failed)
        Assert.assertEquals(
            "User denied access",
            (outcome as OsmAuthOutcome.Failed).error.message,
        )
        Assert.assertNull(prefs.authToken)
        Assert.assertEquals(1, server.requestCount)
    }

    @Test
    fun completeLink_linksOsmAccountAndRefreshesProfile() = runBlocking<Unit> {
        enqueueJson("""{"url":"https://www.openstreetmap.org/oauth2/authorize?state=abc"}""")
        val db = testDatabase()
        val prefs = settings(db)
        prefs.setAuthTokenForTesting("session-token")
        val api = Api(
            httpClient = HttpClient(CIO),
            baseUrl = { baseUrl() },
            token = { prefs.authToken },
            userAgent = userAgent,
        )
        OsmAuth.beginLink(api, prefs)
        val state = prefs.getString("osm_oauth_state", null)!!
        takeRequest()

        enqueueJson("""{"osm_id":555,"osm_username":"Mapper"}""")
        enqueueJson(
            """{"id":1,"name":"alice","roles":["user"],"saved_places":[],"saved_areas":[],"osm_id":555,"osm_username":"Mapper"}""",
        )

        val outcome = OsmAuth.complete(
            api = api,
            db = db,
            settings = prefs,
            code = "code-1",
            state = state,
        )

        Assert.assertTrue(outcome is OsmAuthOutcome.Linked)
        val linked = outcome as OsmAuthOutcome.Linked
        Assert.assertEquals(555L, linked.osmId)
        Assert.assertEquals("Mapper", linked.osmUsername)

        val link = takeRequest()
        Assert.assertEquals("PUT", link.method)
        Assert.assertEquals("/v4/users/me/osm", link.url.encodedPath)
        Assert.assertEquals("Bearer session-token", link.headers["Authorization"])
        Assert.assertEquals("""{"code":"code-1"}""", link.jsonBody())

        val profile = takeRequest()
        Assert.assertEquals("GET", profile.method)
        Assert.assertEquals("/v4/users/me", profile.url.encodedPath)
        Assert.assertEquals("alice", db.user.select()?.name)
        Assert.assertEquals(555L, db.user.select()?.osmId)
        Assert.assertEquals("Mapper", db.user.select()?.osmUsername)
    }

    @Test
    fun completeLink_marksFailuresAsLinkFailures() = runBlocking<Unit> {
        enqueueJson("""{"url":"https://www.openstreetmap.org/oauth2/authorize?state=abc"}""")
        val db = testDatabase()
        val prefs = settings(db)
        prefs.setAuthTokenForTesting("session-token")
        val api = Api(
            httpClient = HttpClient(CIO),
            baseUrl = { baseUrl() },
            token = { prefs.authToken },
            userAgent = userAgent,
        )
        OsmAuth.beginLink(api, prefs)
        takeRequest()

        val outcome = OsmAuth.complete(
            api = api,
            db = db,
            settings = prefs,
            code = "code-1",
            state = "wrong",
        )

        Assert.assertTrue(outcome is OsmAuthOutcome.Failed)
        Assert.assertTrue((outcome as OsmAuthOutcome.Failed).wasLinking)
    }
}
