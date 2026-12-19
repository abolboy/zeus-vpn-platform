package com.zeusvpn.app.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelVerificationPolicyTest {
    @Test
    fun verifiesWhenEngineAndHttpsAreHealthy() {
        assertTrue(
            isTunnelConnectionVerified(
                engineRunning = true,
                latestHandshakeEpochMillis = 1_000_000L,
                nowEpochMillis = 1_120_000L,
                httpsProbeSucceeded = true,
            ),
        )
    }

    @Test
    fun verifiesHttpsEvenWithoutHandshakeCounter() {
        // Some devices delay handshake stats; HTTPS through the tunnel is enough.
        assertTrue(
            isTunnelConnectionVerified(
                engineRunning = true,
                latestHandshakeEpochMillis = 0L,
                nowEpochMillis = 1_120_000L,
                httpsProbeSucceeded = true,
            ),
        )
    }

    @Test
    fun verifiesFreshHandshakeWithoutHttps() {
        assertTrue(
            isTunnelConnectionVerified(
                engineRunning = true,
                latestHandshakeEpochMillis = 1_100_000L,
                nowEpochMillis = 1_120_000L,
                httpsProbeSucceeded = false,
            ),
        )
    }

    @Test
    fun doesNotTreatAnUpEngineAloneAsVerified() {
        assertFalse(
            isTunnelConnectionVerified(
                engineRunning = true,
                latestHandshakeEpochMillis = 0L,
                nowEpochMillis = 1_120_000L,
                httpsProbeSucceeded = false,
            ),
        )
    }

    @Test
    fun rejectsStaleOrFutureHandshakesWhenHttpsFailed() {
        assertFalse(
            isTunnelConnectionVerified(
                engineRunning = true,
                latestHandshakeEpochMillis = 800_000L,
                nowEpochMillis = 1_120_001L,
                httpsProbeSucceeded = false,
            ),
        )
        assertFalse(
            isTunnelConnectionVerified(
                engineRunning = true,
                latestHandshakeEpochMillis = 1_130_000L,
                nowEpochMillis = 1_120_000L,
                httpsProbeSucceeded = false,
            ),
        )
    }

    @Test
    fun requiresEngineToBeRunning() {
        assertFalse(
            isTunnelConnectionVerified(
                engineRunning = false,
                latestHandshakeEpochMillis = 1_100_000L,
                nowEpochMillis = 1_120_000L,
                httpsProbeSucceeded = true,
            ),
        )
    }
}
