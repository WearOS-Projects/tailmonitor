# Tailmonitor

A native Wear OS dashboard for your Tailscale devices. Version 0.2.0.

## What it does

- Dark round-screen design with an availability ring and compact device cards.
- Online/all-device filter, IP addresses, OS, client version, tags and device expiry.
- Automatic updates every minute while the app is visible; no refresh button.
- Available devices tile: online count, up to three online devices, last-check time,
  and a shortcut into the app. Add it from the watch tile picker. Wear OS schedules
  tile updates, so the requested 60-second freshness is not an exact guarantee.
- Optional offline alerts in Preferences. Only a successful API result reporting
  an observed online-to-offline transition triggers an alert. Internet failures,
  unknown status, newly seen offline devices and unchanged offline devices do not.
  Checks run every minute while open and approximately every 15 minutes in the
  background with WorkManager; battery saving and connectivity can delay them.

## Login from a browser

1. On the watch, choose Connect from phone (or Preferences > Change login).
2. Open the displayed URL on a phone or computer on the same trusted Wi-Fi.
3. Submit an API access token, or preferably your own OAuth client ID and secret.
4. The watch checks the credential. Confirm the account on the watch to save it.

The temporary local server uses HTTP, not HTTPS. Use a trusted network. The URL
has a random 128-bit session secret, expires after five minutes, and is closed
when the app leaves the foreground. Requests are size/time limited and checked
for host, origin and session. Submitted credentials are never returned in HTML,
logged or placed in browser URLs. The watch must confirm before storage.
Manual API-token input on the watch remains available.

## Avoid replacing API keys every 90 days

Create a personal OAuth client in the Tailscale admin console:
https://console.tailscale.com/admin/settings/trust-credentials

Select Credential > OAuth and grant only Devices > Core > Read. Send that client's
ID and secret through the local pairing page. Each user supplies their own client;
there is no shared developer secret. Tailmonitor requests devices:core:read access
and automatically obtains new short-lived access tokens. OAuth login remains
usable until the OAuth credential is revoked or otherwise invalidated. Existing
API-token logins still work but cannot be converted automatically into OAuth.

Tailscale reference: https://tailscale.com/docs/features/oauth-clients

## Security and data

Credentials are AES-GCM encrypted with an Android Keystore key. Backups and device
transfers are excluded. Login/pairing screens block screenshots; the dashboard can
be captured. Disconnect removes the saved credential and device cache and disables
background alerts. The app never enrolls the watch as a Tailscale VPN node.

This is a read-only monitor. The only Tailscale POST is OAuth token issuance; device
management calls use GET. No routing, exit-node, DNS, ping or device modification
features are implemented. Offline means disconnected from Tailscale's control
plane, not a verified reachability test. Stale data is labelled with timestamps.

## Compatibility

Minimum Android API 26 (Android 8), covering modern Wear OS 2 firmware and Wear OS
3 and later. Tile availability depends on the installed Wear OS tile provider.
No Samsung-specific API, VPN system service or CPU-specific VPN binary is needed.
Tested on Galaxy Watch Ultra SM-L705U, Android 16/API 36. Other models and older
OS releases have not been tested on physical hardware.

## Build and test

Use JDK 17/21 and Android SDK 36; set ANDROID_HOME.

    .\gradlew.bat testDebugUnitTest assembleDebug lintDebug

Run device tests in the isolated QA package so they cannot touch a real login:

    .\gradlew.bat -Pqa connectedDebugAndroidTest

The QA package ends in .qa. Do not run credential-storage tests in the main package.
The deliverable is debug-signed for sideloading. Original package ID
io.github.vladbezm.tailware.compat is retained so updates preserve the installed
login. The displayed name is Tailmonitor. Source archives contain no signing keys.

Upstream attribution: THIRD_PARTY_NOTICES.md and LICENSE.

## Install on a watch

Download `Tailmonitor-debug` from Actions, or build locally and run
`adb install -r app-debug.apk` with Wireless debugging enabled.
