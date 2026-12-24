# Android Auto

RadioDroid3 works as a media app in Android Auto. In the car, you can browse your stations, search radio-browser.info and control playback.

<p align="center">
  <img src="screenshots/android-auto-browse.png" width="45%" alt="Favourites tab in Android Auto, with the search button" />
  <img src="screenshots/android-auto-search.png" width="45%" alt="Search results for &quot;jazz&quot; in Android Auto" />
</p>

## Browsing

The app has two tabs:

- **Favourites**: the stations you starred on the phone.
- **History**: the stations you played recently.

Each station shows its logo. Picking a station starts it. **Next** and **previous** move through the list you picked the station from.

While a stream plays, the player shows the live track title when the station sends one. Two extra buttons appear on streams that support them: **Rewind 15 seconds** and **Go to live**.

## Search

Tap the search button in the car to look up a station by name. Results list in this order, without duplicates and up to 50 stations:

1. your favourites whose name matches;
2. your history entries whose name matches;
3. stations found on radio-browser.info.

The **Show broken stations** setting applies to the radio-browser.info results. Without a network connection, only your favourites and history are searched.

## Voice

Ask Google Assistant, for example "play Rock Antenne on RadioDroid". The app picks the best name match in your favourites, then your history, then a built-in list of popular stations.

## When a station cannot start

The car shows the reason instead of a generic error:

- **Station not found**: the station is no longer in your favourites or history, or no station matches a voice request.
- **Could not connect to station**: its stream address could not be resolved.

If another station is already playing, it keeps playing and the message appears briefly next to it.

## Testing with the Desktop Head Unit

Android Auto lists apps installed outside Google Play, such as debug builds, only when **Unknown sources** is enabled in Android Auto's developer settings. To turn those settings on, tap the version number in Android Auto settings ten times.

1. Install the [Desktop Head Unit](https://developer.android.com/training/cars/testing/dhu) from the Android SDK Manager (*SDK Tools → Android Auto Desktop Head Unit Emulator*).
2. On the phone, open Android Auto settings and choose **Start head unit server** from the overflow menu.
3. Forward the port and start the head unit:

   ```bash
   adb forward tcp:5277 tcp:5277
   $ANDROID_SDK_ROOT/extras/google/auto/desktop-head-unit
   ```

4. Open RadioDroid from the app launcher in the head unit.

If the head unit then fails with `Already connected`, force-stop Android Auto on the phone and start the head unit server again.
