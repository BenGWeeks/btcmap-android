package org.btcmap.util

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.btcmap.api.ApiException
import org.btcmap.api.ApiTransportException
import org.junit.Assert
import org.junit.Test

class ThrowableExtTest {

    @Test
    fun returnsServerMessageForClientError() {
        Assert.assertEquals(
            "Invalid credentials",
            ApiException(401, "Invalid credentials").userFacingMessage("fallback"),
        )
    }

    @Test
    fun fallsBackForServerError() {
        Assert.assertEquals(
            "fallback",
            ApiException(500, "database exploded").userFacingMessage("fallback"),
        )
    }

    @Test
    fun fallsBackForBlankMessage() {
        Assert.assertEquals(
            "fallback",
            ApiException(400, "  ").userFacingMessage("fallback"),
        )
    }

    @Test
    fun fallsBackForNonApiException() {
        Assert.assertEquals(
            "fallback",
            IllegalStateException("Failed to reach https://api.btcmap.org").userFacingMessage("fallback"),
        )
    }

    @Test
    fun usesTransportFallbackForConnectivityFailures() {
        val transport = ApiTransportException("Failed to reach https://api.btcmap.org/v4/users/a/tokens")
        Assert.assertEquals(
            "offline",
            transport.userFacingMessage("fallback", "offline"),
        )
        val timeout = try {
            runBlocking<Unit> { withTimeout(1) { delay(1_000) } }
            error("Expected a timeout")
        } catch (e: TimeoutCancellationException) {
            e
        }
        Assert.assertEquals(
            "offline",
            timeout.userFacingMessage("fallback", "offline"),
        )
        Assert.assertEquals(
            "Invalid credentials",
            ApiException(400, "Invalid credentials").userFacingMessage("fallback", "offline"),
        )
    }
}
