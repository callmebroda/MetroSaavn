# Credits

MetroSaavn is a patch set, not a fork. Nothing here would exist without the projects below,
and every one of them is credited for what it actually contributed.

## Base application

- **[Metrolist](https://github.com/MetrolistGroup/Metrolist)** — the app itself: playback,
  queue, library, search, settings, Compose UI. Licensed GPL-3.0. Originally by **Mo Agamy**
  and maintained by the Metrolist contributors. Every build in this repository is that code
  plus the patches in `patches/`.

## JioSaavn integration references

The JioSaavn support was written for this project, but the approach — endpoints, request
shape, bitrate handling and UI placement — was learned from these:

- **[Metrolist-Plus](https://github.com/SamuelAdmand/Metrolist-Plus)** by **SamuelAdmand** —
  the first Metrolist fork to add JioSaavn: search, stream URL resolution via
  `song.generateAuthToken`, and the idea of a prefixed song id (`jiosaavn:`) routed through a
  separate resolver.
- **[SpotiFlyer](https://github.com/Shabinder/SpotiFlyer)** by **Shabinder Singh** (GPL-3.0) —
  `SaavnProvider` and its `SaavnSong` / `SaavnAlbum` / `SaavnPlaylist` / `SaavnSearchResult`
  models, the `content.getAlbumDetails` and `playlist.getDetails` endpoints, and the DES
  URL-decryption reference in `decryptURL.kt`.
- **[jiosaavn-api](https://github.com/sumitkolhe/jiosaavn-api)** by **Sumit Kolhe** — the
  albums / artists / playlists / search / songs module split that our API layer mirrors.
- **[shnwazdev-jiosaavn-api](https://github.com/shnwazdev/shnwazdev-jiosaavn-api)** — the
  endpoint map: `search.getResults` / `getAlbumResults` / `getArtistResults` /
  `getPlaylistResults`, `lyrics.getLyrics`, `webradio.getSong`, `webradio.createEntityStation`,
  `artist.getArtistPageDetails`, `artist.getArtistMoreSong`, `webapi.get`.
- **[JioSaavnAPI](https://github.com/cyberboysumanjay/JioSaavnAPI)** by **Sumanjay** — an
  independent confirmation of the same endpoint behaviour.
- **[MetroFuse](https://github.com/956tris/MetroFuse)** and
  **[MetroFuse-JioSaavn](https://github.com/956tris/MetroFuse-JioSaavn)** by **956tris**
  (GPL-3.0, itself based on Metrolist KMP) — the multi-source model this project follows:
  sources as first-class choices, per-source metadata and settings, and shelves on Home.

No source files were copied verbatim from these projects; the endpoints, request parameters
and UI patterns were re-implemented against Metrolist's own architecture. Where a project is
GPL-3.0 and code was adapted rather than re-derived, that is noted in the commit that
introduced it.

## Service

- **[JioSaavn](https://www.jiosaavn.com)** — the music service this integration talks to,
  through its public web API. Unofficial: not affiliated with, endorsed by, or supported by
  JioSaavn / Saavn Media. Using it may breach their terms of service.
- **[YouTube Music](https://music.youtube.com)** — the other source, via Metrolist's own
  InnerTube client. Metrolist's own warning applies: usage may violate YouTube's terms.

## Libraries

Everything else comes from Metrolist's dependency set — Kotlin Multiplatform, Compose
Multiplatform, Ktor, kotlinx.serialization, Coil, Room, Koin — each under its own licence.
MetroSaavn adds **no new dependencies**.

## Licence

Metrolist is GPL-3.0, so MetroSaavn and every build made from it are GPL-3.0. If you
distribute an APK built here, you must also make the corresponding source available — this
repository plus the Metrolist tag recorded in `upstream.ref` is exactly that source.

## Who wrote what

Metrolist is human work — a lot of it, from a lot of people. The JioSaavn layer on top is
mostly AI-written: an assistant produced the patches and the overlay sources under my
direction, and I reviewed and tested the behaviour. The endpoints and patterns it borrowed
came from the projects above. Where something is adapted rather than re-derived, the commit
says so.

If you're checking whether this repo is "AI slop": it builds, it runs, it's honest about what
it is, and the source is right here for you to judge.
