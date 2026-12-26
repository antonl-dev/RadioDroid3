# Changelog
All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [Unreleased]

### Added

- Android Auto: search stations by name from the car; results list matching favourites and history first, then radio-browser.info stations (see [docs/android-auto.md](docs/android-auto.md))
- Radio alarms: while an alarm rings, a full-screen alarm screen shows over the lock screen with **Snooze** and **Stop**, also available from its notification; the snooze duration is set in **Settings > Alarm** (10 minutes by default) (see [docs/alarms.md](docs/alarms.md))

### Changed

- Internal: the player service delegates the sleep timer, audio focus, wake and Wi-Fi locks, the metered-connection warning bypass and volume fades to dedicated, unit-tested classes; playback behaves as before
- Android Auto: the Favourites and History lists update in the car as soon as they change on the phone (station added, removed or played); before, the car kept showing the list it had loaded when the app was opened
- Internal: the main screen decides its toolbar actions in a unit-tested `MainMenu`; the screens behave as before
- Internal: station lists no longer handle their own storage or M3U import/export; persistence goes through a `StationStore` and playlists through `M3uImporter`, `M3uWriter`, `PlaylistFiles` and `PlaylistTransfer`. Saved favourites and history are read as before

### Fixed

- Radio alarms play again on recent Android versions: the system refused audio focus to the app woken by the alarm, so the station never started and the alarm stayed silent; the alarm now asks for focus as an alarm, and still plays if focus is refused
- Radio alarms: when the station cannot be heard (no network, server down, stream stuck buffering, player error, stream dropping for more than 30 seconds, or headphones disconnecting), a local alarm sound now rings until you stop it, for up to the alarm duration; before, the alarm stayed silent unless the stream address itself could not be fetched (see [docs/alarms.md](docs/alarms.md))
- Station search (by name, country, language or tag) returns results again when the offline station directory is synced; since 1.0.12 every station read from the directory came back empty, so searches showed no station
- Turning "Show station icons" off now hides icons everywhere right away; before, the first screen to ask still showed icons and the change only fully applied after restarting the app
- Playback no longer stays stuck on "buffering" after an unrecoverable player error (for example an audio decoder failure, or a stream that keeps failing after the retry timeout); it now stops and shows "Unable to play stream", including in Android Auto
- Android Auto: stations that are only in Favourites now play when picked in the car; previously only stations also present in History started, because the station cache only kept the last tab Android Auto loaded
- Android Auto: a station that cannot be started (removed from Favourites, no stream URL, or no voice search match) now shows "Station not found" or "Could not connect to station" in the car instead of the generic "can't load your selection"; a station already playing keeps playing
- Android Auto: the History tab has a history icon instead of the Favourites star
- Android Auto: station lists show the country and first tags under each name
- Now playing (Android Auto, lock screen) no longer repeats the station name as title and subtitle when the stream sends no track title
- French translation of the "Rewind 15 seconds" and "Go to live" actions
- Next and previous now work on stations restored from a backup, and on the bundled fallback stations, without restarting the app

## Development snapshot [0.86.905-morckx] - 2026-09-06
- Radio alarms: tapping the next alarm on the lock screen or in the quick settings opens the Alarm tab; before, it set the alarm off right away

### Added

- Rewind live radio: a time-shift buffer lets you jump back (−15 s) while listening, e.g. to re-hear something in a talk/news programme, and a "go to live" button to jump back to the live edge
  - Available on phones for progressive (non-HLS) streams, both as buttons in the full player and as actions in the media notification / lock screen
  - Retains up to ~120 s of audio; rewind is aligned to ICY metadata boundaries so playback stays clean

## Development snapshot [0.86.904-morckx] - 2026-09-05

### Fixed

- Only accept radio-browser.info mirrors from reverse DNS lookups, so hosts outside that domain are no longer used as API servers (#243)

### Changed

- Upgraded to compileSdk/targetSdk 37 (Gradle 9.7.1, Android Gradle Plugin 9.4.0)
- Raised minSdk from 21 to 23 (Android 6.0)
- Updated Media3 to 1.11.0
- Updated OkHttp to 5.5.0
- Updated Glide to 5.0.9
- Updated Iconics to 5.6.0
- Updated AppCompat, Material, ConstraintLayout, Tracing and Gson
- Dropped the redundant androidx.multidex dependency (native at minSdk 23)

## Development snapshot [0.86.903-morckx] - 2025-07-05

### Fixed

- Fixed app crash when importing playlists with failed network requests
- Fixed fragment context crash in FragmentPlayerFull when called after detachment
- Fixed fragment deselection behavior for all devices (not just TV)
- Migrated back navigation to AndroidX OnBackPressedDispatcher for Android 16+ compatibility
- Resolved lint errors for gesture back navigation compatibility

### Added

- New setting to enable/disable radio-browser server availability checking
  - You can try this if your connection to the radio-browser server is is broken. It helps, however, only when the problem is that mirrors are listed in the DNS record, which do not work.

### Changed

- Updated OkHttp to version 5.0.0
- Updated Iconics library to version 5.4.0
- Updated Gradle to version 8.13
- Updated all other dependencies to latest versions
- Improved radio-browser server management: skip unavailable servers automatically
- Improved error handling in playlist import functionality
- Updated back button handling to use modern AndroidX APIs
- Enhanced TV remote control compatibility for drawer navigation

## Development snapshot [0.86.902-morckx] - 2025-06-11

- Fixed recording on newer Android versions
- Fixed playlist loading and saving on newer Android versions
- Fixed radio-browser server fallback
- Migrated from abandoned ExoPlayer to Media3
- Migrated from abandoned Picasso library to Glide
- Target SDK bumped from 34 to 36
- All dependencies updated
- Improved navigation on Android TV:
  - Station list can now be navigated with Channel Up/Down keys
  - Fast forward and rewind skips to the next/previous station
  - Use the 0 to key to open the drawer
- Improved UI updates in full player mode

## Development snapshot [0.86.900-morckx] - 2025-01-05

- Fixed radio-browser server fallback
- ExoPlayer library updated to 2.18.7
- All dependencies updated
- Target SDK updated to 34
  - but still tested and working on API level 16 (Jelly Bean)
- Norwegian Bokmål translation added
- Galician translation added
- Esperanto translation added
- Brazilian Portuguese translation updated

### Added
- Android Auto support
  - (you need to allow *Unknown Sources* in the Android Auto development settings as described [here](https://developer.android.com/training/cars/testing#step1))
- Option to call battery optimization settings

## [0.86] - 2023-09-28
### Added
- Auto stop support for auto start-play

### Changed
- Enabled android tv again
- Distribute package as AAB on play store from now on
- Sorting of entries from loaded files is now the same as the file

## [0.85] - 2023-09-27
### Fixed
- Building works again
- File dialog on android 13 uses system dialog and works now

### Added
- Translations: norwegian(nb), basque(eu)

### Changed
- Server fallback should work now even when the server return 502

## [0.84] - 2020-12-28
### Added
- Refreshable favorites and history lists
- Mark removed stations red, and broken stations yellow
- Translation updates
- Adaptive launcher icon
- Testing framework
- Stop button to MPD
- Very basic android TV support
- LastFM Api key changeable by user in settings menu

### Fixed
- Recording in android 10
- Correctly display audio players in list of external play
- Play audio warnings as music and not as alarm
- False negatives in hls stream detection

## [0.83] - 2020-04-15
### Changed
- "Remove from favorites" usability
- Track history with icons disabled (#774)

### Fixed
- Added fallback if dns resolve does not return anything
- Fix state updating of record button (#785)
- Show previously picked time when editing alarm's time (#784)
- Start recording after storage permissions are granted (#783)

## [0.82] - 2020-03-07
### Fixed
- Audio focus on pause
- Sudden stop of playback after it beeing resumed after connection loss

### Changed
- Swap station name and track name in full screen player

## [0.81] - 2020-03-03
### Added
- Export history to m3u

### Fixed
- Make sure all.api.radio-browser.info is not used directly
- Play time in fullscreen player
- Some crashes
- Stop notification relaunch after stop
- External player interactions
- Autostart of notification

### Changed
- Library: material 1.2.0-alpha05
- Library: gson 2.8.6
- Library: cast 18.1.0
- Library: lifecycle 2.2.0
- Library: searchpreference 2.0.0

## [0.80] - 2020-02-10
### Added
- Fullscreen player
- Password support for MPD
- Show warning for use of metered connections
- Flag symbols in countries tab
- History of the played tracks
- Stations search now shows results as you type
- Option to resume on wired or bluetooth device reconnection

### Fixed
- Connection issues with android 4 for most people

### Changed
- Library: OKhttp 3.12.8
- Library: Cast 18.0.0
- Use countrycode field from API instead of country field
- Reworked user interface for MPD which now allows explicit management of several servers
- Improved user interface of recordings

### Removed
- Server selection from settings. There is an automatic fallback now.
- Old main server is not used anymore (www.radio-browser.info/webservice)

