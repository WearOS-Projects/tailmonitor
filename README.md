# Tailmonitor

![Tailmonitor icon](docs/icon.svg)

Tailmonitor is a little Tailscale dashboard for Wear OS. I made it because I
usually only want to glance at which of my devices are online, not open the
full Tailscale app every time.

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

## Install it

Download `Tailmonitor-debug` from the Actions tab, then install it over Wireless
debugging:

```text
adb install -r app-debug.apk
```

Or build it locally with:

```text
gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

It supports Android API 26 and newer. I have tested the current build on a
Galaxy Watch Ultra; other Wear OS watches should work, but tile support can vary
slightly by Wear OS version.

More detailed legal and upstream information is in `LICENSE` and
`THIRD_PARTY_NOTICES.md`.
