package com.zeusvpn.app.ui

/**
 * Notice styling must not inspect localized message strings.
 * Call sites pass an explicit success/verified boolean from domain state.
 */
internal fun noticeIsPositive(success: Boolean): Boolean = success

/**
 * Positive styling for the connection card is reserved for a verified tunnel
 * (fresh WireGuard handshake + successful HTTPS probe while the engine is up).
 */
internal fun connectionNoticeIsPositive(connectionVerified: Boolean): Boolean =
    noticeIsPositive(connectionVerified)
