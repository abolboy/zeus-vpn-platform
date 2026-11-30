# Android connection notice color fix

## Problem
`ConnectionCard` colored `InlineNotice` by matching Persian substrings in `message` (`ذخیره شد`, `معتبر`). That breaks when copy changes and is not i18n-safe.

## Fix
1. Added `connectionNoticeIsPositive(connectionVerified)` pure helper.
2. Unit test covers true/false.
3. `ZeusDashboard.ConnectionCard` must call:

```kotlin
color = if (connectionNoticeIsPositive(connectionVerified)) Positive else Warning
```

instead of string matching.

## Status
Helper + test are on this branch. Dashboard wiring is the remaining one-line change in `apps/android/src/main/kotlin/com/zeusvpn/app/ui/ZeusDashboard.kt` around the `InlineNotice` inside `ConnectionCard`.
