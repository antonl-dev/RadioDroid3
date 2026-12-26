# Radio alarms

RadioDroid3 can wake you up with a radio station. Alarms are set in the **Alarm** tab: pick a station, a time and, if the alarm repeats, the days of the week.

## How an alarm plays

- The alarm uses Android's alarm clock service, so the next alarm shows in the status bar, on the lock screen and in the quick settings, and it goes off even when the phone is asleep.
- The station plays on the **alarm** volume, not the media volume. With **Increasing alarm volume** on, it starts quietly and gets louder.
- The station stops by itself after the alarm duration: 10 minutes by default, or the **Sleep timer** value under **Settings > Alarm**.

## Stopping or snoozing an alarm

While an alarm rings, an alarm screen opens, even over the lock screen. It shows the time and the station, with two buttons:

- **Snooze**: stops the alarm now and rings it again after the snooze duration (10 minutes by default, set with **Snooze duration** under **Settings > Alarm**). The regular schedule of the alarm does not change.
- **Stop**: stops the station, or the fallback sound below.

The same two buttons are in the alarm's notification. The alarm screen closes by itself when the alarm duration is over, or when you stop the station another way.

If the alarm screen does not open over the lock screen, allow **full-screen notifications** for RadioDroid3 in Android's settings. The alarm still rings and its notification still shows the buttons.

Tapping the next alarm on the lock screen or in the quick settings opens the Alarm tab.

![Alarm screen with Snooze and Stop](screenshots/alarm-ringing.png)

## Fallback alarm sound

A radio alarm needs the network and a working stream. When the station cannot be heard, RadioDroid3 rings a local alarm sound instead. That sound needs no network.

The fallback sound rings when:

- the stream address cannot be fetched (no network, radio-browser.info unreachable);
- the station has not started playing 30 seconds after the alarm went off (server down, stream stuck buffering, player error);
- the stream stops for more than 30 seconds while the alarm plays, or the player gives up;
- headphones or a Bluetooth speaker disconnect while the alarm plays;
- the alarm goes off on mobile data while **Off-Wi-Fi warning** is on.

It does not ring when you pause, stop or change the station yourself, or when another app takes over the audio. A phone call only pauses the station: it comes back after the call.

The fallback sound is your phone's alarm sound, or your ringtone or notification sound when no alarm sound is set. It plays on the alarm volume and repeats until you tap **Stop**, open the notification or pull down the notification shade. It stops by itself after the alarm duration. Do Not Disturb lets it through as long as alarms are allowed.

Notifications must be allowed for RadioDroid3, otherwise the fallback sound cannot play. You can change its sound or vibration in Android's notification settings, under the **Alternative Alarm** category.

When **Enable external app** is on, the alarm opens the stream in another app. RadioDroid3 then cannot tell whether it plays, so only a missing stream address triggers the fallback sound.
