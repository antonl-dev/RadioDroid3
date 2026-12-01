<div align="center">
  <img src="https://user-images.githubusercontent.com/38007519/39290477-e1bac174-4959-11e8-9229-836355a74a7c.png" alt="RadioDroid Logo" />

  <h1>RadioDroid2 — Modern Material 3 Internet Radio Player for Android</h1>

  <p>
    An ad-free, open-source Android radio streaming app powered by
    <a href="https://www.radio-browser.info" target="_blank">Radio Browser</a>,
    modernized with <strong>100% Kotlin</strong>, <strong>Jetpack Compose</strong>, and <strong>Material 3 (Material You)</strong>.
  </p>

  <p>
    <a href="https://github.com/antonl-dev/RadioDroid/releases"><strong>Download Latest APK (GitHub Releases)</strong></a>
  </p>

  <a href="https://www.gnu.org/licenses/gpl-3.0.html" target="_blank">
    <img src="https://www.gnu.org/graphics/gplv3-with-text-84x42.png" alt="GPLv3 License" />
  </a>
</div>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/stations.png" width="18%" alt="Stations with Group Duplicates and Bitrate/Codec Filters" />
  <img src="docs/screenshots/player.png" width="18%" alt="Full Player with Equalizer and Track Lookup" />
  <img src="docs/screenshots/favorites.png" width="18%" alt="Favorites Grid View" />
  <img src="docs/screenshots/history.png" width="18%" alt="Station History" />
  <img src="docs/screenshots/settings.png" width="18%" alt="Material 3 Settings" />
</p>

---

## Project Overview & Features

- **Material 3 & Material You:** Dynamic wallpaper-based color theming on Android 12+, modernized light/dark themes, tonal navigation bar & tabs, and Jetpack Compose UI.
- **30,000+ Live Radio Stations:** Browse by Local, Top Clicks, Top Votes, Recently Changed, Currently Listening, Tags, Countries, and Languages via Radio Browser.
- **Smart Discovery & Filtering:** Live search filter and sorting (`Count ↓`, `Count ↑`, `A–Z`) on Tags, Countries, and Languages, plus `Group duplicates` (`N×` stream picker), `128+ kbps`, and codec (`MP3`, `AAC`, `FLAC`, `OGG`) filter chips on station lists.
- **Data Saver & Metered Data Protection:** Detects Android Data Saver and metered connections to automatically switch to a lower-bitrate stream (`64` / `128` / `192 kbps` configurable) or warn before playing high-bitrate streams.
- **Built-in Audio Equalizer & Bass Boost:** Multi-band equalizer with presets and Bass Boost directly inside the Full Player.
- **Modern Playback, Rewind & Track Lookup:** Powered by **AndroidX Media3 (ExoPlayer)** with 15-second live stream rewind, stream recording, sleep timer, radio alarms, and one-tap **Copy track** / **Search track** chips.
- **Material You Home Screen Widget:** Play/pause and view the active station and live track metadata right from your home screen.
- **Favorites, History & One-Tap Backup:** Swipe-to-remove with Undo, list or icon-grid favorites view, `.m3u` playlist import/export, Room-backed track history with Last.fm album art, and one-tap JSON backup & restore in Settings.
- **Android Auto & 100% Kotlin:** Built with Kotlin Coroutines, `StateFlow`, Room + KSP, Jetpack Compose, and Android Auto `MediaBrowserService` support.
- **Zero Ads & Privacy-First:** No tracking, no ads (`free` flavor has no Google Play Services; `play` flavor adds Google Cast support).

---

## Download & Install

Grab the latest APK from [GitHub Releases](https://github.com/antonl-dev/RadioDroid/releases):

- **`RadioDroid2-free-*.apk`** — Recommended for most users (FOSS, no Google Play Services).
- **`RadioDroid2-play-*.apk`** — Includes Google Cast support.

> **Note:** If you are switching from another fork or F-Droid build signed with a different key, uninstall the previous version first before installing.

---

## Building from Source

```bash
git clone https://github.com/antonl-dev/RadioDroid.git
cd RadioDroid
./gradlew testFreeDebugUnitTest testPlayDebugUnitTest
./gradlew assembleFreeDebug assemblePlayDebug
```

---

## Credits & License

Forked from [morckx/RadioDroid](https://github.com/morckx/RadioDroid) (originally created by [segler-alex/RadioDroid](https://github.com/segler-alex/RadioDroid)).  
Licensed under the **GNU General Public License v3.0 (GPLv3)**. See [LICENSE](LICENSE) for details.
