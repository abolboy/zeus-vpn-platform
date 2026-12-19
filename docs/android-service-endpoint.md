# Android Control Plane endpoint

End users should not need a WireGuard `.conf` file for first-time setup.

## Resolution order
1. Runtime HTTPS base URL saved in `ServiceEndpointRepository`
2. `BuildConfig.ZEUS_API_BASE_URL` from the release/CI build

## Enrollment path (preferred)
1. App has a valid Control Plane HTTPS origin
2. User enters a one-time invite code **or** signs in via OIDC (when configured)
3. Client generates keys on-device, enrolls, receives peer assignment
4. Profile is stored encrypted locally — reconnect works offline afterward

## Fallback
Advanced import of a `.conf` / manual profile text remains available for recovery and lab use only.

## Security notes
- The base URL is public (same as any API host)
- Private keys never leave the encrypted on-device store
- Only `https://` origins without userinfo/query/fragment/path are accepted
