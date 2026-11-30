package com.zeusvpn.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionNoticeStyleTest {
    @Test
    fun positiveOnlyWhenTunnelIsVerified() {
        assertTrue(connectionNoticeIsPositive(connectionVerified = true))
        assertFalse(connectionNoticeIsPositive(connectionVerified = false))
    }
}
