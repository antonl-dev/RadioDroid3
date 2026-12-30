<div align="center">
  <img src="docs/logo.svg" width="128" height="128" alt="RadioDroid3 Logo" />

  <h1>RadioDroid3 — Modern Material 3 Internet Radio Player for Android</h1>

  <p>
    An ad-free, open-source Android radio streaming app powered by
    <a href="https://www.radio-browser.info" target="_blank">Radio Browser</a>,
    modernized with <strong>100% Kotlin</strong>, <strong>Jetpack Compose</strong>, and <strong>Material 3 (Material You)</strong>.
  </p>

  <p>
    <a href="https://github.com/antonl-dev/RadioDroid3/releases/latest">
      <img src="https://img.shields.io/github/v/release/antonl-dev/RadioDroid3?style=flat-square&color=6750A4" alt="Latest Release" />
    </a>
    <a href="https://github.com/antonl-dev/RadioDroid3/releases">
      <img src="https://img.shields.io/github/downloads/antonl-dev/RadioDroid3/total?style=flat-square&color=6750A4" alt="Total Downloads" />
    </a>
    <img src="https://img.shields.io/badge/Android-6.0%2B%20(API%2023%2B)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 6.0+" />
    <a href="https://www.gnu.org/licenses/gpl-3.0.html">
      <img src="https://img.shields.io/badge/License-GPLv3-blue?style=flat-square" alt="GPLv3 License" />
    </a>
  </p>

  <p>
    <a href="https://github.com/antonl-dev/RadioDroid3/releases"><strong>Download Latest APK (GitHub Releases)</strong></a>
    &nbsp;·&nbsp;
    <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/antonl-dev/RadioDroid3"><strong>Install with Obtainium</strong></a>
  </p>
</div>

---

## Screenshots

### <img src="docs/icons/phone.svg" width="20" height="20" alt="" /> Phone

<p align="center">
  <img src="docs/screenshots/stations.png" width="28%" alt="Stations with Group Duplicates and Bitrate/Codec Filters" />
  &nbsp;
  <img src="docs/screenshots/player.png" width="28%" alt="Full Player with Equalizer and Track Lookup" />
  &nbsp;
  <img src="docs/screenshots/favorites.png" width="28%" alt="Favorites Grid View" />
</p>
<p align="center">
  <img src="docs/screenshots/history.png" width="28%" alt="Station History" />
  &nbsp;
  <img src="docs/screenshots/settings.png" width="28%" alt="Material 3 Settings" />
</p>

<br />

### <img src="docs/icons/android-auto.svg" width="20" height="20" alt="" /> Android Auto

<p align="center">
  <img src="docs/screenshots/android-auto-browse.png" width="43%" alt="Android Auto Favorites and History Browse" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/android-auto-player.png" width="43%" alt="Android Auto Now Playing with 15s Rewind" />
</p>

<br />

### <img src="docs/icons/android-tv.svg" width="20" height="20" alt="" /> Android TV

<p align="center">
  <img src="docs/screenshots/android-tv-stations.png" width="43%" alt="Android TV Station Browser" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/android-tv-player.png" width="43%" alt="Android TV Now Playing" />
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
- **Android Auto, Android TV & 100% Kotlin:** Built with Kotlin Coroutines, `StateFlow`, Room + KSP, Jetpack Compose, Android Auto `MediaBrowserService`, and Android TV D-pad navigation.
- **Zero Ads & Privacy-First:** No tracking, no ads (`free` flavor has no Google Play Services; `play` flavor adds Google Cast support).

---

## Download & Install

Grab the latest APK from [GitHub Releases](https://github.com/antonl-dev/RadioDroid3/releases):

- **`RadioDroid3-free-*.apk`** — Recommended for most users (FOSS, no Google Play Services).
- **`RadioDroid3-play-*.apk`** — Includes Google Cast support.

> **Note:** If you are switching from another fork or F-Droid build signed with a different key, uninstall the previous version first before installing.

---

## Building from Source

```bash
git clone https://github.com/antonl-dev/RadioDroid3.git
cd RadioDroid3
./gradlew testFreeDebugUnitTest testPlayDebugUnitTest
./gradlew assembleFreeDebug assemblePlayDebug
```

---

## Credits & License

Originally based on [morckx/RadioDroid](https://github.com/morckx/RadioDroid) and [segler-alex/RadioDroid](https://github.com/segler-alex/RadioDroid).  
Licensed under the **GNU General Public License v3.0 (GPLv3)**. See [LICENCE](LICENCE) for details.
