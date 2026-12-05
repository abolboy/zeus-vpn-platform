package com.zeusvpn.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionNoticeStyleTest {
    @Test
    fun noticeIsPositiveFollowsBooleanStateOnly() {
        assertTrue(noticeIsPositive(success = true))
        assertFalse(noticeIsPositive(success = false))
    }

    @Test
    fun connectionNoticeIsPositiveOnlyWhenTunnelIsVerified() {
        assertTrue(connectionNoticeIsPositive(connectionVerified = true))
        assertFalse(connectionNoticeIsPositive(connectionVerified = false))
    }
}
