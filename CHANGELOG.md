# Tailmonitor 0.2.0

- Renamed the app to Tailmonitor with a new icon and round-screen visual design.
- Status ring, compact device cards, device detail screens and online-only filter.
- Removed the refresh button. Automatically syncs every minute while visible.
- Available devices Wear OS tile, with up to three online devices and a last-check
  timestamp. Requests 60-second freshness; the system may delay tile updates.
- Temporary local browser login for API keys or a personal OAuth client. Pairing
  expires in five minutes, closes when the app leaves the foreground, requires a
  secret URL, and needs watch confirmation before saving a verified credential.
- OAuth client credentials support with devices:core:read scope and automatic
  access-token renewal, plus one forced renewal after a 401 response.
- Optional offline alerts: observed online-to-offline transitions only. Every
  minute in-app; approximate 15-minute background WorkManager checks when enabled.
- Encrypted credential storage, backup/transfer exclusions, login screen capture
  protection, no token logging, HTTP request size/time limits and origin checks.
- Minimum Android API lowered from 30 to 26. No CPU-specific VPN binary required.
  Tested on Galaxy Watch Ultra / Android 16; other models are not certified.
- Original application ID retained to preserve installed login and update path.
