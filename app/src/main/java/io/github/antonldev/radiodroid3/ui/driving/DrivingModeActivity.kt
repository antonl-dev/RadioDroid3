package io.github.antonldev.radiodroid3.ui.driving

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.service.PauseReason
import io.github.antonldev.radiodroid3.service.PlayerEvents
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import kotlinx.coroutines.flow.merge

class DrivingModeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val app = applicationContext as? RadioDroidApp
        val favouriteManager = app?.favouriteManager

        setContent {
            RadioDroidTheme {
                val favouriteUuids by favouriteManager?.stationUuidsFlow?.collectAsState()
                    ?: remember { mutableStateOf(emptySet()) }
                val favourites by favouriteManager?.stationsFlow?.collectAsState()
                    ?: remember { mutableStateOf(emptyList()) }

                var station by remember { mutableStateOf(PlayerServiceUtil.getCurrentStation()) }
                var isPlaying by remember { mutableStateOf(PlayerServiceUtil.isPlaying()) }
                var trackTitle by remember { mutableStateOf(resolveTrackTitle()) }

                fun refreshPlayerSnapshot() {
                    station = PlayerServiceUtil.getCurrentStation()
                    isPlaying = PlayerServiceUtil.isPlaying()
                    trackTitle = resolveTrackTitle()
                }

                LaunchedEffect(Unit) {
                    refreshPlayerSnapshot()
                    merge(
                        PlayerEvents.stateChanges,
                        PlayerEvents.metaUpdates,
                        PlayerEvents.serviceBound
                    ).collect {
                        refreshPlayerSnapshot()
                    }
                }

                val currentStation = station
                val isFavourite = currentStation != null && currentStation.stationUuid in favouriteUuids

                DrivingModeScreen(
                    state = DrivingModeUiState(
                        station = currentStation,
                        trackTitle = trackTitle,
                        isPlaying = isPlaying,
                        isFavourite = isFavourite,
                        favourites = favourites
                    ),
                    onExit = { finish() },
                    onPlayPause = {
                        if (PlayerServiceUtil.isPlaying()) {
                            PlayerServiceUtil.pause(PauseReason.USER)
                        } else {
                            PlayerServiceUtil.resume()
                        }
                    },
                    onPrev = { PlayerServiceUtil.skipToPrevious() },
                    onNext = { PlayerServiceUtil.skipToNext() },
                    onToggleFavourite = {
                        val target = currentStation ?: return@DrivingModeScreen
                        if (isFavourite) {
                            StationActions.removeFromFavourites(this, null, target)
                        } else {
                            StationActions.markAsFavourite(this, target)
                        }
                    },
                    onSelectFavourite = { fav: DataRadioStation ->
                        StationActions.playInRadioDroid(this, fav)
                    }
                )
            }
        }
    }

    private fun resolveTrackTitle(): String {
        val live = PlayerServiceUtil.getMetadataLive()
        val artist = live.artist.orEmpty().trim()
        val track = live.track.orEmpty().trim()
        return when {
            artist.isNotEmpty() && track.isNotEmpty() -> "$artist — $track"
            track.isNotEmpty() -> track
            else -> live.title.orEmpty().trim()
        }
    }

    companion object {
        fun launch(context: Context) {
            context.startActivity(Intent(context, DrivingModeActivity::class.java))
        }
    }
}
