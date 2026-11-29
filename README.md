<div align="center">
  <img src="https://user-images.githubusercontent.com/38007519/39290477-e1bac174-4959-11e8-9229-836355a74a7c.png" alt="RadioDroid Logo" />

  <h1>RadioDroid — Modern Material 3 Internet Radio Player for Android</h1>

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

## Features

- **Material 3 & Material You:** Dynamic wallpaper-based color theming on Android 12+, modernized light/dark themes, tonal navigation bar & tabs, and Jetpack Compose UI.
- **30,000+ Live Radio Stations:** Browse by Local, Top Clicks, Top Votes, Recently Changed, Currently Listening, Tags, Countries, and Languages via Radio Browser.
- **Smart Tag & Category Discovery:** Live search filter and one-tap sorting (`Count ↓`, `Count ↑`, `A–Z`) on Tags, Countries, and Languages.
- **Modern Playback & Rewind:** Powered by **AndroidX Media3 (ExoPlayer)** with a 15-second live stream rewind / back-to-live toggle, stream recording, sleep timer, and radio alarms.
- **Favorites & History:** Swipe-to-remove with Undo, list or icon-grid favorites view, `.m3u` playlist import/export, and Room-backed track history with Last.fm album art lookup.
- **100% Kotlin Architecture:** Built with Kotlin Coroutines, `StateFlow`, Room + KSP, and Jetpack Compose.
- **Zero Ads & Privacy-First:** No tracking, no ads (`free` flavor has no Google Play Services; `play` flavor adds Google Cast support).

---

## Download & Install

Grab the latest APK from [GitHub Releases](https://github.com/antonl-dev/RadioDroid/releases):

- **`RadioDroid-free-*.apk`** — Recommended for most users (FOSS, no Google Play Services).
- **`RadioDroid-play-*.apk`** — Includes Google Cast support.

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
