package io.github.antonldev.radiodroid3;

import io.github.antonldev.radiodroid3.service.PauseReason;
import io.github.antonldev.radiodroid3.station.DataRadioStation;
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo;
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo;
import io.github.antonldev.radiodroid3.players.PlayState;
import io.github.antonldev.radiodroid3.players.selector.PlayerType;
import android.support.v4.media.session.MediaSessionCompat;

interface IPlayerService
{
void SetStation(in DataRadioStation station);
void Play(boolean isAlarm);
void Pause(in PauseReason pauseReason);
void Resume();
void Stop();
void SkipToNext();
void SkipToPrevious();
void SeekBackward(long ms);
boolean canSeekBackward();
void SeekToLive();
boolean isBehindLive();
void addTimer(int secondsAdd);
void clearTimer();
long getTimerSeconds();
String getCurrentStationID();
DataRadioStation getCurrentStation();
StreamLiveInfo getMetadataLive();
ShoutcastInfo getShoutcastInfo();
MediaSessionCompat.Token getMediaSessionToken();
boolean isPlaying();
PlayState getPlayerState();
void startRecording();
void stopRecording();
boolean isRecording();
String getCurrentRecordFileName();
long getTransferredBytes();
long getBufferedSeconds();
long getLastPlayStartTime();
boolean getIsHls();
PauseReason getPauseReason();
boolean isNotificationActive();

void enableMPD(String hostname, int port);
void disableMPD();

void warnAboutMeteredConnection(in PlayerType playerType);
}
