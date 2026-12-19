package com.zeusvpn.app.network

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class TunnelConnectivityCheckerTest {
    @Test
    fun succeedsOnFirstReachableEndpoint() = runBlocking {
        var calls = 0
        val result = TunnelConnectivityChecker { calls += 1; 12L }.check()
        assertEquals(TunnelProbeStatus.REACHABLE, result.status)
        assertEquals("Google", result.successfulProvider)
        assertEquals(1, result.attempts)
        assertEquals(null, result.failure)
        assertEquals(12L, result.latencyMs)
        assertEquals(1, calls)
    }

    @Test
    fun fallsBackToSecondEndpointWhenFirstFails() = runBlocking {
        var calls = 0
        val result = TunnelConnectivityChecker {
            calls += 1
            if (calls == 1) throw IOException("first endpoint down")
            25L
        }.check()
        assertEquals(TunnelProbeStatus.REACHABLE, result.status)
        assertEquals("Cloudflare", result.successfulProvider)
        assertEquals(2, result.attempts)
        assertEquals(25L, result.latencyMs)
        assertEquals(2, calls)
    }

    @Test
    fun reportsUnreachableWhenBothEndpointsFail() = runBlocking {
        var calls = 0
        val result = TunnelConnectivityChecker {
            calls += 1
            throw IOException("http status bad")
        }.check()
        assertEquals(TunnelProbeStatus.UNREACHABLE, result.status)
        assertEquals(2, result.attempts)
        assertEquals(2, calls)
        assertEquals(null, result.successfulProvider)
        assertEquals(null, result.latencyMs)
    }

    @Test
    fun continuesFallbackAfterProbeException() = runBlocking {
        var calls = 0
        val result = TunnelConnectivityChecker {
            calls += 1
            if (calls == 1) error("simulated DNS failure")
            18L
        }.check()
        assertTrue(result.status == TunnelProbeStatus.REACHABLE)
        assertEquals("Cloudflare", result.successfulProvider)
        assertEquals(2, result.attempts)
        assertEquals(18L, result.latencyMs)
    }

    @Test
    fun classifiesDnsFailureAfterAllFallbacksFail() = runBlocking {
        val result = TunnelConnectivityChecker { throw UnknownHostException("private host detail") }.check()
        assertEquals(TunnelProbeStatus.UNREACHABLE, result.status)
        assertEquals(TunnelProbeFailure.DNS, result.failure)
        assertEquals(2, result.attempts)
    }

    @Test
    fun classifiesTimeoutAfterAllFallbacksFail() = runBlocking {
        val result = TunnelConnectivityChecker { throw SocketTimeoutException("request timed out") }.check()
        assertEquals(TunnelProbeStatus.UNREACHABLE, result.status)
        assertEquals(TunnelProbeFailure.TIMEOUT, result.failure)
    }
}
