# Changelog

Every MetroSaavn release, newest first. The build pipeline writes this file — the entry for
each release is generated from the actual upstream diff and the patch set, then committed
alongside `status.json`. Nothing here is typed by hand.

## v14.2.0

First build against Metrolist v14.2.0, which introduced store flavours. MetroSaavn builds the
`foss` flavour, so the APK ships without Sentry, the in-app updater or install permissions.

- JioSaavn as a second source: source chips in search (All / YouTube Music / JioSaavn),
  source badges on rows, JioSaavn shelves on Home, radio from similar songs
- Real quality picker: 96 / 160 / 320 kbps, sent to the token request
- Song details show the real source; lyrics fall back to title/artist matching
- arm64-v8a only, minified release, no telemetry
