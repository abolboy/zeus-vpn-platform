# Android notice color policy

## Rule
Never color `InlineNotice` by matching localized message substrings.

Use typed state:

```kotlin
color = if (noticeIsPositive(success)) Positive else Warning
```

## Connection card
```kotlin
color = if (connectionNoticeIsPositive(connectionVerified)) Positive else Warning
```

`connectionVerified` means fresh WireGuard handshake + successful HTTPS probe.
`ENGINE_UP` alone is not Connected.

## Profile / enrollment
Use `profileSaved` (or another explicit boolean), not Persian keywords like `ثبت شد` / `ذخیره` / `معتبر`.

## Split tunnel
`SplitTunnelNotice.isSuccess` is already typed — keep it that way.
