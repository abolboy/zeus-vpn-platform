package com.zeusvpn.app.ui

/**
 * Connection notice styling must not inspect localized message strings.
 * Positive styling is reserved for a verified tunnel (fresh handshake + HTTPS probe).
 */
internal fun connectionNoticeIsPositive(connectionVerified: Boolean): Boolean = connectionVerified
