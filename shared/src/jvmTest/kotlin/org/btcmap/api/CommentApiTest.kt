package org.btcmap.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Test
import kotlin.time.Instant

class CommentApiTest : ApiTestBase() {
    @Test
    fun getComments_sendsParametersAndParsesAllFields() = runTest {
        enqueueJson(COMMENTS)

        val updatedSince = Instant.parse("2026-01-01T00:00:00Z")
        val comments = api().getComments(updatedSince = updatedSince, limit = 100)

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/place-comments", request.url.encodedPath)
        Assert.assertEquals("100", request.url.queryParameter("limit"))
        Assert.assertEquals("true", request.url.queryParameter("include_deleted"))
        Assert.assertEquals(
            updatedSince.toString(),
            request.url.queryParameter("updated_since"),
        )

        Assert.assertEquals(2, comments.size)
        val comment = comments[0]
        Assert.assertEquals(1L, comment.id)
        Assert.assertEquals(100L, comment.placeId)
        Assert.assertEquals("Great coffee!", comment.comment)
        Assert.assertEquals("2026-01-01T10:00:00Z", comment.createdAt)
        Assert.assertEquals("2026-01-02T10:00:00Z", comment.updatedAt)
        Assert.assertEquals("2026-01-03T10:00:00Z", comment.deletedAt)
    }

    @Test
    fun getComments_parsesPublicAuthorId() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 1,
                    "place_id": 100,
                    "text": "Great coffee!",
                    "anonymous": false,
                    "user_id": 42,
                    "created_at": "2026-01-01T10:00:00Z",
                    "updated_at": "2026-01-02T10:00:00Z",
                    "deleted_at": null
                }
            ]
            """.trimIndent()
        )

        val comment = api().getComments(updatedSince = null, limit = 10).single()

        Assert.assertEquals(42L, comment.authorId)
        Assert.assertFalse(comment.anonymous)
    }

    @Test
    fun getComments_omitsUpdatedSinceAndParsesFields() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 1,
                    "place_id": 100,
                    "text": "Nice spot",
                    "created_at": "2026-01-01T10:00:00Z",
                    "updated_at": "2026-01-02T10:00:00Z",
                    "deleted_at": null
                }
            ]
            """.trimIndent()
        )

        val comment = api().getComments(updatedSince = null, limit = 10).single()

        val request = takeRequest()
        Assert.assertNull(request.url.queryParameter("updated_since"))
        Assert.assertEquals(100L, comment.placeId)
        Assert.assertEquals("Nice spot", comment.comment)
        Assert.assertEquals("2026-01-01T10:00:00Z", comment.createdAt)
        Assert.assertNull(comment.deletedAt)
    }

    @Test
    fun searchComments_sendsFiltersAndParsesDeletedComments() = runTest {
        enqueueJson(COMMENTS)

        val comments = api().searchComments(
            includeDeleted = true,
            areaIds = listOf(12, 34),
            limit = 50,
            offset = 10,
        )

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/place-comments/search", request.url.encodedPath)
        Assert.assertEquals("true", request.url.queryParameter("include_deleted"))
        Assert.assertEquals("12,34", request.url.queryParameter("area_ids"))
        Assert.assertEquals("50", request.url.queryParameter("limit"))
        Assert.assertEquals("10", request.url.queryParameter("offset"))

        Assert.assertEquals(2, comments.size)
        Assert.assertEquals("Great coffee!", comments[0].comment)
        Assert.assertEquals("2026-01-03T10:00:00Z", comments[0].deletedAt)
        Assert.assertNull(comments[1].deletedAt)
    }

    @Test
    fun searchComments_defaultsOmitFiltersAndUseFirstPage() = runTest {
        enqueueJson("[]")

        api().searchComments()

        val request = takeRequest()
        Assert.assertNull(request.url.queryParameter("include_deleted"))
        Assert.assertNull(request.url.queryParameter("area_ids"))
        Assert.assertEquals("100", request.url.queryParameter("limit"))
        Assert.assertEquals("0", request.url.queryParameter("offset"))
    }

    @Test
    fun deleteComment_deletesAndParsesTheComment() = runTest {
        enqueueJson(
            """
            {
                "id": 7,
                "place_id": 100,
                "text": "Spam",
                "created_at": "2026-01-01T10:00:00Z",
                "updated_at": "2026-01-02T10:00:00Z",
                "deleted_at": "2026-01-03T10:00:00Z"
            }
            """.trimIndent()
        )

        val comment = api().deleteComment(7)

        val request = takeRequest()
        Assert.assertEquals("DELETE", request.method)
        Assert.assertEquals("/v4/place-comments/7", request.url.encodedPath)
        Assert.assertEquals(7L, comment.id)
        Assert.assertEquals("2026-01-03T10:00:00Z", comment.deletedAt)
    }

    @Test
    fun restoreComment_postsAndParsesTheRestoredComment() = runTest {
        enqueueJson(
            """
            {
                "id": 7,
                "place_id": 100,
                "text": "Spam",
                "created_at": "2026-01-01T10:00:00Z",
                "updated_at": "2026-01-04T10:00:00Z",
                "deleted_at": null
            }
            """.trimIndent()
        )

        val comment = api().restoreComment(7)

        val request = takeRequest()
        Assert.assertEquals("POST", request.method)
        Assert.assertEquals("/v4/place-comments/7/restore", request.url.encodedPath)
        Assert.assertEquals(7L, comment.id)
        Assert.assertNull(comment.deletedAt)
    }

    @Test
    fun getMyComments_sendsIncludeDeletedAndParsesAnonymity() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 1,
                    "place_id": 100,
                    "text": "Anonymous tip",
                    "anonymous": true,
                    "created_at": "2026-01-01T10:00:00Z",
                    "updated_at": "2026-01-02T10:00:00Z"
                },
                {
                    "id": 2,
                    "place_id": 101,
                    "text": "Public tip",
                    "anonymous": false,
                    "user_id": 42,
                    "created_at": "2026-01-03T10:00:00Z",
                    "updated_at": "2026-01-04T10:00:00Z"
                }
            ]
            """.trimIndent()
        )

        val comments = api().getMyComments(includeDeleted = true)

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/users/me/comments", request.url.encodedPath)
        Assert.assertEquals("true", request.url.queryParameter("include_deleted"))
        Assert.assertEquals(2, comments.size)
        Assert.assertTrue(comments[0].anonymous)
        Assert.assertNull(comments[0].authorId)
        Assert.assertFalse(comments[1].anonymous)
        Assert.assertEquals(42L, comments[1].authorId)
    }

    @Test
    fun getMyComments_defaultsToExcludingDeleted() = runTest {
        enqueueJson("[]")

        api().getMyComments()

        val request = takeRequest()
        Assert.assertNull(request.url.queryParameter("include_deleted"))
    }

    @Test
    fun updateCommentAnonymity_patchesAnonymousAndParsesComment() = runTest {
        enqueueJson(
            """
            {
                "id": 7,
                "place_id": 100,
                "text": "Now public",
                "anonymous": false,
                "user_id": 42,
                "created_at": "2026-01-01T10:00:00Z",
                "updated_at": "2026-01-04T10:00:00Z"
            }
            """.trimIndent()
        )

        val comment = api().updateCommentAnonymity(7L, anonymous = false)

        val request = takeRequest()
        Assert.assertEquals("PATCH", request.method)
        Assert.assertEquals("/v4/place-comments/7", request.url.encodedPath)
        Assert.assertEquals("""{"anonymous":false}""", request.jsonBody())
        Assert.assertEquals(7L, comment.id)
        Assert.assertFalse(comment.anonymous)
        Assert.assertEquals(42L, comment.authorId)
    }

    @Test
    fun getCommentQuote_parsesQuote() = runTest {
        enqueueJson("""{"quote_sat":500,"admin_quote_sat":1}""")

        val quote = api().getCommentQuote()

        val request = takeRequest()
        Assert.assertEquals("/v4/place-comments/quote", request.url.encodedPath)
        Assert.assertEquals(500L, quote.quoteSat)
        Assert.assertEquals(1L, quote.adminQuoteSat)
    }

    @Test
    fun getCommentQuote_fallsBackWhenAdminQuoteIsAbsent() = runTest {
        enqueueJson("""{"quote_sat":500}""")

        val quote = api().getCommentQuote()

        Assert.assertEquals(500L, quote.quoteSat)
        Assert.assertEquals(500L, quote.adminQuoteSat)
    }

    @Test
    fun addComment_postsPublicFlagAndParsesInvoice() = runTest {
        enqueueJson("""{"invoice_id":"inv-2","invoice":"lnbc2..."}""")

        val response = api().addComment(
            placeId = 12345,
            comment = "Amazing view!",
            anonymous = false,
        )

        val request = takeRequest()
        Assert.assertEquals("POST", request.method)
        Assert.assertEquals("/v4/place-comments", request.url.encodedPath)
        Assert.assertEquals(
            """{"place_id":"12345","comment":"Amazing view!","anonymous":false}""",
            request.jsonBody(),
        )
        Assert.assertEquals("inv-2", response.invoiceId)
        Assert.assertEquals("lnbc2...", response.invoice)
    }

    @Test
    fun addComment_postsAnonymousFlagWhenRequested() = runTest {
        enqueueJson("""{"invoice_id":"inv-3","invoice":"lnbc3..."}""")

        api().addComment(placeId = 12345, comment = "Anonymous tip", anonymous = true)

        val request = takeRequest()
        Assert.assertEquals(
            """{"place_id":"12345","comment":"Anonymous tip","anonymous":true}""",
            request.jsonBody(),
        )
    }

    private companion object {
        const val COMMENTS = """
            [
                {
                    "id": 1,
                    "place_id": 100,
                    "text": "Great coffee!",
                    "created_at": "2026-01-01T10:00:00Z",
                    "updated_at": "2026-01-02T10:00:00Z",
                    "deleted_at": "2026-01-03T10:00:00Z"
                },
                {
                    "id": 2,
                    "place_id": 100,
                    "text": "Updated",
                    "created_at": "2026-01-01T10:00:00Z",
                    "updated_at": "2026-01-02T10:00:00Z",
                    "deleted_at": null
                }
            ]
        """
    }
}
