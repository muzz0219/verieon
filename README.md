# Verieon

Verieon is an Android music player — YouTube Music playback, library, downloads and lyrics, with an ad-free experience. Built with Kotlin, Jetpack Compose and Media3 (ExoPlayer).

**Developed by Mozammil Siddiqui.**

## Features

- YouTube Music playback (InnerTube) with background play
- Library with Songs / Albums / Artists / Playlists, sort and multi-select
- Downloads for offline listening
- Lyrics support
- Player as a bottom sheet, with queue, sleep timer and EQ

## Building

```sh
./gradlew assembleDebug
```

Release builds are signed from environment variables (`OCTAVE_KEYSTORE_FILE`, `OCTAVE_KEYSTORE_PASSWORD`, `OCTAVE_KEY_ALIAS`, `OCTAVE_KEY_PASSWORD`); the keystore itself is never in this repository.

## Licence

Verieon is free software licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).

Anyone may use this code, but you must keep the copyright notice and share any changes under GPL-3.0.

Copyright (C) 2026 Mohammad Mozammil Siddiqui.
