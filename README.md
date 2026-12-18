# MetroSaavn

A patchwork build of [Metrolist](https://github.com/MetrolistGroup/Metrolist) (GPL-3.0) with
[JioSaavn](https://www.jiosaavn.com) streaming added: search JioSaavn, play at the highest
bitrate it serves, keep everything else from upstream.

This repository contains **no Metrolist source**. It holds only the JioSaavn integration:

```
overlay/     new files, copied into the checkout (never conflict on sync)
patches/     edits to upstream files, one concern per patch
scripts/     apply.sh fetches upstream and layers the integration on top,
             then prune.sh trims the checkout to the Android build
upstream.ref the Metrolist tag this build tracks (currently v14.2.0)
```

That split is the point: an upstream release is a one-line change to `upstream.ref`, so the
integration is not a fork you have to keep merging.

## Build

Locally:

```bash
./scripts/apply.sh                 # clones Metrolist @ upstream.ref into .upstream
cd .upstream
./gradlew :androidApp:assembleDebug
# APK: androidApp/build/outputs/apk/debug/
```

On GitHub: push to `main`, or run **Actions → Build MetroSaavn APK → Run workflow**. The APK
lands in the run's artifacts as `MetroSaavn-<ref>-arm64`. You can pass a different upstream
tag/branch/sha as the `upstream_ref` input to try a newer Metrolist without touching the repo.

Requirements: JDK 21, Android SDK with NDK `30.0.16248370` and CMake `3.22.1` (the workflow
installs these).

## Android-only checkout

`apply.sh` runs `scripts/prune.sh` after patching, which deletes what an Android build never
touches: `desktopApp/`, `iosApp/`, `metro-wv2-helper/`, `aur/`, `flatpak/`, `packaging/`,
`docs/`, `fastlane/`, `skills/`, `.githooks/`, upstream's `.github/`, and the Nix/Make/agent
docs. `settings.gradle.kts` loses `include(":desktopApp")` through patch `0006`, so the two
stay in step.

Kept because the build reads them: `metroproto` and `listenTogetherProto` (used by `shared`),
`opusDecoder` (used by `androidApp`), `scripts/` (referenced from `shared/build.gradle.kts`).

`prune.sh` fails if any Gradle script still points at a removed module. To build the full
upstream tree instead, pass `--keep-full` (or set `KEEP_FULL=1`).

## What the integration does

| Piece | Where | Purpose |
| --- | --- | --- |
| `JioSaavnApi` | `overlay/.../jiosaavn/` | Search, song details, signed CDN URL via `song.generateAuthToken` at 320 kbps |
| `JioSaavnRepository` | same | Maps JioSaavn songs to Metrolist `SongItem`s, ids prefixed `jiosaavn:` |
| `JioSaavnStreamResolver` | same | Decorates Metrolist's `StreamResolver`: `jiosaavn:` ids resolve from JioSaavn, everything else falls through to YouTube untouched |
| `JioSaavnSearch` | same | Merges JioSaavn songs into Metrolist's own search pages, so both sources appear in one list |
| `JioSaavnSourceBadge` | same | Small "JioSaavn" pill on rows that come from JioSaavn |
| `JioSaavnScreen` | `overlay/.../ui/screens/` | Single-source browse screen, built from the app's own `SongListItem` and `SongMenu` |
| DI + route + entry point | `patches/` | Binds the resolver in Koin, adds the `Screen.JioSaavn` route and a music-note button on the Search screen |
| `0006-android-only-modules` | `patches/` | Drops the desktop app module so the checkout can be pruned to Android |

Playback quality is always the highest JioSaavn serves (320 kbps). There is no download
support, by design.

## Choosing a source

Search carries a source selector under the search bar:

```
[ All sources ] [ YouTube Music ] [ JioSaavn ]
```

- **All sources** — YouTube Music's sections as usual, plus a JioSaavn section, every row
  badged with the source it came from.
- **YouTube Music** — JioSaavn is not queried at all.
- **JioSaavn** — the results are JioSaavn only; YouTube sections are suppressed.

The choice is stored in `Settings.searchSource` and re-runs the current query when switched.
Settings → Content → **Sources → JioSaavn** decides whether that source exists at all.
This mirrors how multi-source players such as MetroFuse treat sources — a first-class choice
rather than a hidden merge — without adopting their plugin runtime.

## How the two sources behave together

- **One search, two sources.** A query returns YouTube Music's sections as before, plus a
  `JioSaavn` section at the end of the top results, and JioSaavn songs appended to the Songs
  filter. YouTube paging keeps working — the JioSaavn rows ride along in the same page.
- **Source is always visible.** Rows from JioSaavn carry a small badge next to the usual
  status icons, in search, queue and playlists alike.
- **One toggle.** Settings → Content → Sources → "Show JioSaavn results in search"
  (`Settings.jioSaavnSearch`, on by default). Off means pure YouTube Music.
- **Menus match the source.** For JioSaavn rows the YouTube-only actions disappear: start
  radio, go to artist, go to album, download and edit are hidden, because none of them can
  work against a catalogue YouTube does not have. Play next, add to queue, add to playlist,
  like, share and details keep working. Artist and album names still show on the row, they
  just are not links into an empty YouTube page.
- **Quality is real.** JioSaavn chips for 96 / 160 / 320 kbps in the JioSaavn screen, stored in
  `Settings.jioSaavnQuality` and sent as the `bitrate` of the token request, so the CDN URL is
  actually the chosen bitrate. 320 is the default.
- **The CDN needs a referer.** JioSaavn's CDN answers `403` to requests without
  `Referer: https://www.jiosaavn.com/`, so the resolved stream carries that header (plus a
  browser user agent) into ExoPlayer.
- **A real home.** The JioSaavn screen opens on browse sections built from JioSaavn's launch
  payload (trending, new releases, charts, ...), each a playable queue, and falls back to search.
- **Share links stay on JioSaavn.** `ShareUrls.song(song)` gained a source-aware overload, so
  sharing from search, the player, the library and the shared mobile menu all produce the
  JioSaavn perma link instead of a broken `music.youtube.com/watch?v=jiosaavn:...` URL.
- **Metadata is mapped, not faked.** Title, artists, album, duration, year, explicit flag and
  artwork (upgraded to 500x500) come from JioSaavn's own fields, so rows sort, wrap and
  subtitle the same way YouTube rows do.
- **Playback routes by id.** `jiosaavn:` ids resolve through the decorator; everything else
  goes to YouTube untouched. Queue, miniplayer, notification and Android Auto treat them like
  any other song.

## Automation

Every build resolves upstream itself instead of trusting a pinned file:

1. **Resolve** — `scripts/upstream-latest.sh` asks GitHub for the newest Metrolist
   *release* (falling back to the newest tag). Manual runs can pass any tag, branch or sha.
   The nightly job compares it with `status.json` and skips the build when nothing moved.
2. **Apply strictly** — `scripts/apply.sh --strict` applies every patch with `git apply
   --3way`, refuses the fuzz fallback, then proves each patch by reversing it
   (`git apply --reverse --check`). A patch that applied only approximately fails the build
   instead of shipping a half-patched app.
3. **Check compatibility** — `scripts/verify-compat.sh` asserts that every upstream symbol we
   hook into still exists (`StreamResolver`, `PlaybackResource`, `SearchSummary`,
   `getSearchSummary`, `SongStatusBadges`, `SongMenu`, the settings `switch(` DSL, and so on).
   A refactor that would silently disable the integration stops the build with the exact
   symbol that moved.
4. **Build and verify the APK** — versionName is `<upstream>-ms.<run>`, versionCode is the run
   number so installs update in place. Before upload the APK is checked: `arm64-v8a` only, and
   the JioSaavn classes must be present in the dex.
5. **Record** — `scripts/publish.sh` writes `status.json` (upstream, commit, build time, APK,
   run link) and `upstream.ref`, commits them back with `[skip ci]`, and tries to update the
   repository description.

### Releases

Every successful build publishes a GitHub release tagged with the Metrolist version
(`v14.1.0`, `v14.2.0`, ...). Rebuilding the same version replaces the APK asset instead of
piling up releases, so the Releases page always holds the newest working build per upstream
version. Opt out per run with `skip_release: true`, or globally with the repository variable
`AUTO_RELEASE=false`.

## Updating upstream

```bash
# 1. try a new tag
./scripts/apply.sh v14.2.0

# 2. if a patch no longer applies, fix the checkout by hand
cd .upstream && ./gradlew :androidApp:assembleDebug   # iterate until it builds

# 3. regenerate the patch set from the fixed checkout
cd .. && ./scripts/regenerate.sh

# 4. commit, bump upstream.ref, rebuild
```

`apply.sh` applies with `git apply --3way` and falls back to `patch -F3`, then verifies that
every integration point is present. It fails loudly rather than producing a silently
unpatched build.

## Branding

- App name: **MetroSaavn**
- Application id: `com.broda.metrosaavn` (`com.broda.metrosaavn.debug` for debug builds)
- ABI: `arm64-v8a` only
- Builds the upstream **foss** flavor, which ships without Sentry, the self-updater or install permissions

Kotlin namespaces stay `com.metrolist.*` on purpose: keeping them means the patches stay small
and rebase cleanly against upstream.

## Status and caveats

- JioSaavn's API is unofficial and unsigned by us. If it changes its token flow, playback
  breaks until `JioSaavnApi` is updated. Search and stream URL resolution are the only parts
  that touch it.
- JioSaavn search results are not in your YouTube Music library, playlists, history or
  scrobbles. They play as a queue and nothing else.
- This is a personal build. It is shared in case it is useful, with no support promise.
  Using it may breach JioSaavn's and YouTube Music's terms of service; you use it at your
  own risk.
- No APK is committed here — build it yourself, or take it from the Actions artifacts.

## Licence

Metrolist is GPL-3.0; so is this integration, and any build made from it must stay GPL-3.0
with source available. Metrolist is by Mo Agamy and the Metrolist contributors; the JioSaavn
integration approach follows
[Metrolist-Plus](https://github.com/SamuelAdmand/Metrolist-Plus) by SamuelAdmand.

## How this was actually built

I'm not going to pretend I sat and typed every line. Most of the code in `overlay/` and
`patches/` was written by an AI assistant, working from my direction. I described what I
wanted — JioSaavn next to YouTube Music, a source picker in search, shelves on Home, no
telemetry in the APK — and it wrote the patches, wired the hooks and kept the thing building
against upstream. I reviewed what it did, argued with it when it was wrong, and tested the
result on a phone.

So what does that mean if you're about to install this?

The build proves it compiles, and the pipeline refuses to publish if a patch lands
approximately or if a symbol it depends on has moved upstream. It also proves the APK is
arm64-only and carries no Sentry. What it does *not* prove is that every line has been
audited by a human, because it hasn't. Treat it like any small personal project: fine to use,
worth reading before you trust it with anything.

A few things I'd rather say out loud than bury:

- No warranty of any kind. If it eats your library or your battery, that's on you.
- Bugs are mine to fix. "The AI wrote it" is not an excuse, and I won't use it as one.
- The JioSaavn side leans on their unofficial web API. It works today. It can break tomorrow,
  and when it does the fix belongs here, not with JioSaavn.
- Not affiliated with JioSaavn, Saavn Media, YouTube, Google, or the Metrolist project. Just a
  person patching an app they use.
- Using this may breach the terms of service of both services. That risk is yours to weigh.

## Credits

MetroSaavn is Metrolist (by **Mo Agamy** and the Metrolist contributors) plus a patch set.
The JioSaavn integration was informed by **Metrolist-Plus** (SamuelAdmand),
**SpotiFlyer** (Shabinder Singh), **jiosaavn-api** (Sumit Kolhe),
**shnwazdev-jiosaavn-api**, **JioSaavnAPI** (Sumanjay) and **MetroFuse** (956tris).

Full attribution, what each project contributed, and the licence position: **[CREDITS.md](CREDITS.md)**.
