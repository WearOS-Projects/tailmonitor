# Tailmonitor

![Tailmonitor icon](docs/icon.svg)

> A quick Tailscale device glance from your wrist.

I made Tailmonitor for the times when I only want to see which devices are
online. It is intentionally read-only: it does not try to replace the Tailscale
VPN app or manage your network.

## Status

The dashboard, tile, phone-browser login and offline transition alerts are in
place. It has been tested on a Galaxy Watch Ultra; testing on other Wear OS
models is still welcome.

## What is included

- A round-watch friendly device list.
- Online/all-device filtering, IP addresses, OS, client version and tags.
- Automatic refresh while the app is open (there is deliberately no refresh
  button).
- A tile showing the online count and a few devices.
- Optional alerts when a device is seen going from online to offline.
- Login from a phone or computer using a short-lived local pairing page.

## Signing in

From the watch, choose **Connect from phone**. Open the URL it shows on a
trusted Wi-Fi network and send either an API access token or your own Tailscale
OAuth client. OAuth is the better option if you do not want to replace an API
token every 90 days. Only grant the client read access to Devices / Core.

The watch stores credentials encrypted with Android Keystore. Tailmonitor is a
read-only monitor: it does not turn the watch into a Tailscale VPN node and it
does not change devices, routes or DNS settings.

## Requirements

- Wear OS watch running Android API 26 or newer
- Internet access from the watch
- A Tailscale API token or your own OAuth client with Devices / Core / Read

## Install it

Download `Tailmonitor-debug` from the Actions tab, then install it over Wireless
debugging:

```text
adb install -r app-debug.apk
```

## Build and test

```text
gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

The QA package uses a `.qa` application ID so credential-storage tests do not
touch a real login. Tile scheduling is controlled by Wear OS, so a one-minute
refresh is best-effort in the background.

More detailed legal and upstream information is in `LICENSE` and
`THIRD_PARTY_NOTICES.md`.
