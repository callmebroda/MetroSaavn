# MetroSaavn

**Metrolist, with JioSaavn as a second source.** Same app you know — playback, queue, library,
lyrics, casting, the lot — plus an Indian catalogue that YouTube Music doesn't carry, selectable
right where you search.

[![release](https://img.shields.io/github/v/release/callmebroda/MetroSaavn?label=release&color=blueviolet)](https://github.com/callmebroda/MetroSaavn/releases/latest)
[![build](https://img.shields.io/github/actions/workflow/status/callmebroda/MetroSaavn/build-apk.yml?label=build)](https://github.com/callmebroda/MetroSaavn/actions/workflows/build-apk.yml)
[![license](https://img.shields.io/github/license/callmebroda/MetroSaavn?color=green)](LICENSE)
[![telemetry](https://img.shields.io/badge/telemetry-none-success)](CREDITS.md)
[![platform](https://img.shields.io/badge/platform-arm64--v8a-informational)](https://github.com/callmebroda/MetroSaavn/releases/latest)

---

## What you get

Two catalogues, one app. Not a second app bolted on — JioSaavn shows up in the places you
already use:

| Where | What happens |
| --- | --- |
| **Search** | Chips under the search bar: *All sources · YouTube Music · JioSaavn*. Pick one and the query re-runs. |
| **Results** | YouTube Music's sections as usual, plus a JioSaavn section. Every JioSaavn row carries a small **JioSaavn** badge. |
| **Home** | JioSaavn shelves (Trending, New releases, Charts) sit alongside your YouTube shelves and follow the same selector. |
| **Song menu** | Radio works from JioSaavn's similar-songs feed. YouTube-only actions (go to artist, download, edit) are hidden instead of failing. |
| **Song details** | Shows the real source. No more "YouTube Music" under a JioSaavn track. |
| **Playback** | Highest bitrate JioSaavn serves — pick 96 / 160 / 320 kbps in the JioSaavn screen or in Settings → Content → Sources. |
| **Sharing** | A JioSaavn row shares its JioSaavn link, not a dead YouTube URL. |

Shuffle, repeat, sleep timer, equalizer, normalisation, skip silence, casting and Android Auto
all behave exactly as they do for YouTube Music — they act on the audio stream, so the source
is irrelevant to them.

### What it deliberately doesn't do

No downloads for JioSaavn. No JioTunes (that needs a Jio SIM and carrier integration). No
JioSaavn podcasts. No telemetry of any kind — the build uses upstream's `foss` flavour, so
there's no Sentry SDK in the APK at all, and CI fails the build if one ever creeps back in.

---

## Install

Grab the APK from [**Releases**](https://github.com/callmebroda/MetroSaavn/releases/latest) —
`MetroSaavn-<version>-arm64-ms.<build>.apk`. One release per Metrolist version, and a rebuild
replaces the APK rather than piling up duplicates.

- **arm64-v8a only** (64-bit phones, Android 7.0+)
- Package `com.broda.metrosaavn`, signed with a key kept in CI
- If you're coming from an older debug install (`…metrosaavn.debug`) or a build signed with a
  different key, uninstall first — Android won't update across signing keys

---

## How it's put together

This repo is a **patch set**, not a fork. There's no Metrolist source in here — that would be
thousands of files to keep in sync and a merge conflict every week. Instead:

```
overlay/       new files, copied into a fresh checkout (never conflict)
patches/       small diffs against upstream files, one concern each
scripts/       apply.sh fetches upstream and layers everything on
upstream.ref   the Metrolist tag this build tracks
status.json    what the last successful build actually built
```

A new Metrolist release is a one-line change to `upstream.ref` — or nothing at all, because
the pipeline does it for you.

### Fully automatic

Every six hours (03:00 / 09:00 / 15:00 / 21:00 IST) a workflow asks GitHub for the newest
Metrolist release:

1. **Unchanged?** It stops in seconds. No wasted build.
2. **New version?** It clones that tag, applies every patch with `git apply --3way`, refuses
   any patch that lands only approximately, and proves each one by reverse-applying it.
3. **Compatibility check.** Fifteen upstream symbols this integration depends on are asserted
   to still exist. If Metrolist renamed `StreamResolver` or moved `SearchSummary`, the build
   stops and names the symbol — instead of shipping an app where JioSaavn silently vanished.
4. **Build.** The `foss` flavour, minified, arm64 only. Version is stamped from the run.
5. **Gate the APK.** arm64-only, JioSaavn code present, no `io/sentry` in the dex.
6. **Publish.** A release tagged with the upstream version, `status.json` committed back, repo
   description updated.

You don't have to touch anything. When upstream moves and a patch breaks, the run fails loudly
with the reason — that's the one case that needs a human.

### Building it yourself

```bash
./scripts/apply.sh                 # clone upstream @ upstream.ref into .upstream
cd .upstream && ./gradlew :androidApp:assembleFossRelease
```

Needs JDK 21 and the Android SDK with NDK `30.0.16248370` (the workflow installs both). If a
patch stops applying, `./scripts/regenerate.sh` rebuilds the patch set from a checkout you've
fixed by hand.

---

## Credits

MetroSaavn is [Metrolist](https://github.com/MetrolistGroup/Metrolist) — by **Mo Agamy** and
the Metrolist contributors — with a JioSaavn layer on top. The endpoints, models and UI
patterns in that layer were learned from people who did it first:

- [**Metrolist-Plus**](https://github.com/SamuelAdmand/Metrolist-Plus) — SamuelAdmand. The first Metrolist fork to add JioSaavn.
- [**SpotiFlyer**](https://github.com/Shabinder/SpotiFlyer) — Shabinder Singh. Saavn models, endpoints, DES URL reference.
- [**jiosaavn-api**](https://github.com/sumitkolhe/jiosaavn-api) — Sumit Kolhe. The module split our API mirrors.
- [**shnwazdev-jiosaavn-api**](https://github.com/shnwazdev/shnwazdev-jiosaavn-api) — the endpoint map.
- [**JioSaavnAPI**](https://github.com/cyberboysumanjay/JioSaavnAPI) — Sumanjay.
- [**MetroFuse**](https://github.com/956tris/MetroFuse) — 956tris. The multi-source model this follows.

Full attribution — what each project contributed and the licence position — is in
[**CREDITS.md**](CREDITS.md).

---

## Straight talk

Most of the JioSaavn layer was written by an AI assistant under my direction. I described the
behaviour, argued when it was wrong, and tested the result on a phone. The pipeline proves it
compiles, that patches applied exactly, that upstream symbols still exist, and that the APK
carries no telemetry. It does **not** prove a human audited every line, because nobody has.

So: no warranty. If it eats your battery or your library, that's on you. Bugs are mine to fix —
"the AI wrote it" isn't an excuse and I won't use it as one. The JioSaavn side rides an
unofficial web API that works today and can break tomorrow; when it does, the fix belongs
here.

Not affiliated with JioSaavn, Saavn Media, YouTube, Google or the Metrolist project. Using
this may breach the terms of service of both services — that risk is yours to weigh.

## Licence

GPL-3.0, inherited from Metrolist. If you distribute an APK built from this, the corresponding
source is this repository plus the Metrolist tag recorded in `upstream.ref`.
