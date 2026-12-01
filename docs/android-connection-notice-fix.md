# Android connection notice color

## Rule
`ConnectionCard` must not color notices by matching localized Persian substrings.

Use:

```kotlin
color = if (connectionNoticeIsPositive(connectionVerified)) Positive else Warning
```

`connectionVerified` already means fresh WireGuard handshake + successful HTTPS probe.

## Files
- `ConnectionNoticeStyle.kt` — pure helper
- `ConnectionNoticeStyleTest.kt` — unit tests
- `ZeusDashboard.kt` — `ConnectionCard` InlineNotice color (apply helper)

## Safety
Draft only. No merge/deploy. Tor untouched.
