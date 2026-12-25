package io.github.antonldev.radiodroid3.players.selector

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.Utils.parseIntWithDefault
import io.github.antonldev.radiodroid3.players.PlayStationTask
import io.github.antonldev.radiodroid3.players.mpd.MPDClient
import io.github.antonldev.radiodroid3.players.mpd.MPDServerData
import io.github.antonldev.radiodroid3.players.mpd.MPDServersRepository
import io.github.antonldev.radiodroid3.players.mpd.tasks.MPDChangeVolumeTask
import io.github.antonldev.radiodroid3.players.mpd.tasks.MPDPauseTask
import io.github.antonldev.radiodroid3.players.mpd.tasks.MPDResumeTask
import io.github.antonldev.radiodroid3.players.mpd.tasks.MPDStopTask
import io.github.antonldev.radiodroid3.service.PauseReason
import io.github.antonldev.radiodroid3.service.PlayerEvents
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.ui.components.showComposeDialog
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PlayerSelectorDialog @JvmOverloads constructor(
    private val mpdClient: MPDClient,
    private val stationToPlay: DataRadioStation? = null
) : BottomSheetDialogFragment() {

    internal data class UiState(
        val mpdEnabled: Boolean = false,
        val isRadioDroidPlaying: Boolean = false,
        val mpdServers: List<MPDServerData> = emptyList()
    )

    private val uiState = MutableStateFlow(UiState())
    private lateinit var serversRepository: MPDServersRepository

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val radioDroidApp = requireActivity().application as RadioDroidApp
        serversRepository = radioDroidApp.mpdClient.mpdServersRepository

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        val showPlayInExternal = sharedPref.getBoolean("play_external", false) && stationToPlay != null
        val castAvailable = radioDroidApp.castHandler.isCastSessionAvailable

        uiState.update {
            it.copy(
                mpdEnabled = mpdClient.isMpdEnabled,
                isRadioDroidPlaying = PlayerServiceUtil.isPlaying()
            )
        }

        serversRepository.allServers.observe(viewLifecycleOwner) { mpdServers ->
            uiState.update { it.copy(mpdServers = mpdServers ?: emptyList()) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                PlayerEvents.stateChanges.collect {
                    uiState.update { it.copy(isRadioDroidPlaying = PlayerServiceUtil.isPlaying()) }
                }
            }
        }

        return ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    PlayerSelectorSheetContent(
                        state = state,
                        stationToPlay = stationToPlay,
                        showPlayInExternal = showPlayInExternal,
                        castAvailable = castAvailable,
                        onToggleMpd = {
                            val next = !mpdClient.isMpdEnabled
                            mpdClient.setMPDEnabled(next)
                            if (next) mpdClient.enableAutoUpdate() else mpdClient.disableAutoUpdate()
                            uiState.update { it.copy(mpdEnabled = next) }
                        },
                        onAddServer = { editOrAddServer(null) },
                        onRadioDroidPlayClick = { station ->
                            if (PlayerServiceUtil.isPlaying()) {
                                if (PlayerServiceUtil.isRecording()) {
                                    PlayerServiceUtil.stopRecording()
                                }
                                PlayerServiceUtil.pause(PauseReason.USER)
                            } else {
                                Utils.playAndWarnIfMetered(radioDroidApp, station, PlayerType.RADIODROID) {
                                    Utils.play(radioDroidApp, station)
                                }
                            }
                        },
                        onExternalPlayClick = { station ->
                            Utils.playAndWarnIfMetered(radioDroidApp, station, PlayerType.EXTERNAL) {
                                PlayStationTask.playExternal(station, ctx).execute()
                            }
                        },
                        onCastPlayClick = { station ->
                            PlayStationTask.playCAST(station, ctx).execute()
                        },
                        onMpdPlayOrResume = { server ->
                            if (stationToPlay != null && server.status != MPDServerData.Status.Playing) {
                                PlayStationTask.playMPD(mpdClient, server, stationToPlay, ctx).execute()
                            } else {
                                mpdClient.enqueueTask(server, MPDResumeTask(null))
                            }
                        },
                        onMpdPause = { server -> mpdClient.enqueueTask(server, MPDPauseTask(null)) },
                        onMpdStop = { server -> mpdClient.enqueueTask(server, MPDStopTask(null)) },
                        onMpdVolumeDelta = { server, delta ->
                            mpdClient.enqueueTask(server, MPDChangeVolumeTask(delta, null))
                        },
                        onMpdEdit = { server -> editOrAddServer(MPDServerData(server)) },
                        onMpdRemove = { server -> serversRepository.removeServer(server) }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (mpdClient.isMpdEnabled) {
            mpdClient.enableAutoUpdate()
        }
        uiState.update {
            it.copy(
                mpdEnabled = mpdClient.isMpdEnabled,
                isRadioDroidPlaying = PlayerServiceUtil.isPlaying()
            )
        }
    }

    override fun onPause() {
        super.onPause()
        mpdClient.disableAutoUpdate()
    }

    private fun editOrAddServer(server: MPDServerData?) {
        showComposeDialog(requireContext()) { dismiss ->
            MpdServerEditorDialog(
                server = server,
                onDismiss = dismiss,
                onSave = { nameTrim, hostTrim, port, passwordTrim ->
                    if (server != null) {
                        server.name = nameTrim
                        server.hostname = hostTrim
                        server.port = port
                        server.password = passwordTrim
                        serversRepository.updatePersistentData(server)
                    } else {
                        serversRepository.addServer(MPDServerData(nameTrim, hostTrim, port, passwordTrim))
                    }
                    mpdClient.launchQuickCheck()
                    dismiss()
                },
                onRemove = { target ->
                    serversRepository.removeServer(target)
                    mpdClient.launchQuickCheck()
                    dismiss()
                }
            )
        }
    }

    companion object {
        const val FRAGMENT_TAG = "mpd_servers_dialog_fragment"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSelectorSheetContent(
    state: PlayerSelectorDialog.UiState,
    stationToPlay: DataRadioStation?,
    showPlayInExternal: Boolean,
    castAvailable: Boolean,
    onToggleMpd: () -> Unit,
    onAddServer: () -> Unit,
    onRadioDroidPlayClick: (DataRadioStation) -> Unit,
    onExternalPlayClick: (DataRadioStation) -> Unit,
    onCastPlayClick: (DataRadioStation) -> Unit,
    onMpdPlayOrResume: (MPDServerData) -> Unit,
    onMpdPause: (MPDServerData) -> Unit,
    onMpdStop: (MPDServerData) -> Unit,
    onMpdVolumeDelta: (MPDServerData, Int) -> Unit,
    onMpdEdit: (MPDServerData) -> Unit,
    onMpdRemove: (MPDServerData) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BottomSheetDefaults.DragHandle()

        PlayerSelectorActionRow(
            mpdEnabled = state.mpdEnabled,
            onToggleMpd = onToggleMpd,
            onAddServer = onAddServer
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (stationToPlay != null) {
                item(key = "player_radiodroid") {
                    SimplePlayerCard(
                        title = stringResource(R.string.app_name),
                        isPlaying = state.isRadioDroidPlaying,
                        onPlayClick = { onRadioDroidPlayClick(stationToPlay) }
                    )
                }
            }
            if (showPlayInExternal && stationToPlay != null) {
                item(key = "player_external") {
                    SimplePlayerCard(
                        title = stringResource(R.string.action_play_in_external),
                        isPlaying = false,
                        onPlayClick = { onExternalPlayClick(stationToPlay) }
                    )
                }
            }
            if (castAvailable && stationToPlay != null) {
                item(key = "player_cast") {
                    SimplePlayerCard(
                        title = stringResource(R.string.media_route_menu_title),
                        isPlaying = false,
                        onPlayClick = { onCastPlayClick(stationToPlay) }
                    )
                }
            }
            items(items = state.mpdServers, key = { "mpd_${it.id}_${it.name}" }) { server ->
                MpdServerCard(
                    server = server,
                    stationToPlay = stationToPlay,
                    onPlayOrResume = { onMpdPlayOrResume(server) },
                    onPause = { onMpdPause(server) },
                    onStop = { onMpdStop(server) },
                    onVolumeDelta = { delta -> onMpdVolumeDelta(server, delta) },
                    onEdit = { onMpdEdit(server) },
                    onRemove = { onMpdRemove(server) }
                )
            }
        }
    }
}

@Composable
private fun PlayerSelectorActionRow(
    mpdEnabled: Boolean,
    onToggleMpd: () -> Unit,
    onAddServer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FilledTonalButton(onClick = onToggleMpd, modifier = Modifier.weight(1f)) {
            Text(
                stringResource(if (mpdEnabled) R.string.action_disable_mpd else R.string.action_enable_mpd),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Button(onClick = onAddServer, modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.action_add_mpd_server),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MpdServerEditorDialog(
    server: MPDServerData?,
    onDismiss: () -> Unit,
    onSave: (name: String, hostname: String, port: Int, password: String) -> Unit,
    onRemove: (MPDServerData) -> Unit
) {
    var serverName by remember { mutableStateOf(server?.name ?: "") }
    var hostname by remember { mutableStateOf(server?.hostname ?: "") }
    var portText by remember { mutableStateOf(server?.port?.toString() ?: "6600") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.alert_add_or_edit_mpd_server)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = serverName,
                    onValueChange = { serverName = it },
                    label = { Text(stringResource(R.string.alert_select_mpd_server_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = hostname,
                        onValueChange = { hostname = it },
                        label = { Text(stringResource(R.string.hostname)) },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it },
                        label = { Text(stringResource(R.string.port)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.alert_select_mpd_server_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val nameTrim = serverName.trim()
                val hostTrim = hostname.trim()
                val port = parseIntWithDefault(portText.trim(), 0)
                if (nameTrim.isNotEmpty() && hostTrim.isNotEmpty() && port != 0) {
                    onSave(nameTrim, hostTrim, port, password.trim())
                }
            }) {
                Text(stringResource(R.string.alert_select_mpd_server_save))
            }
        },
        dismissButton = {
            if (server != null) {
                TextButton(onClick = { onRemove(server) }) {
                    Text(stringResource(R.string.alert_select_mpd_server_remove))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        }
    )
}

@Composable
private fun SimplePlayerCard(
    title: String,
    isPlaying: Boolean,
    onPlayClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onPlayClick) {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.ic_pause_circle else R.drawable.ic_play_circle
                    ),
                    contentDescription = stringResource(
                        if (isPlaying) R.string.detail_pause else R.string.detail_play
                    ),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun MpdServerCard(
    server: MPDServerData,
    stationToPlay: DataRadioStation?,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onVolumeDelta: (Int) -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    val isPlaying = server.status == MPDServerData.Status.Playing
    val isActive = server.connected && server.status != MPDServerData.Status.Idle

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MpdServerHeaderRow(
                server = server,
                stationToPlay = stationToPlay,
                isPlaying = isPlaying,
                onPlayOrResume = onPlayOrResume,
                onPause = onPause,
                onEdit = onEdit,
                onRemove = onRemove
            )

            if (!server.connected) {
                Text(
                    text = stringResource(R.string.mpd_no_connection),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                MpdServerControlsRow(
                    server = server,
                    stationToPlay = stationToPlay,
                    isPlaying = isPlaying,
                    isActive = isActive,
                    onPlayOrResume = onPlayOrResume,
                    onPause = onPause,
                    onStop = onStop,
                    onVolumeDelta = onVolumeDelta
                )
            }
        }
    }
}

@Composable
private fun MpdServerHeaderRow(
    server: MPDServerData,
    stationToPlay: DataRadioStation?,
    isPlaying: Boolean,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            painter = painterResource(
                if (server.connected) R.drawable.ic_mpd_connected_24dp else R.drawable.ic_mpd_disconnected_24dp
            ),
            contentDescription = null,
            tint = if (server.connected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = server.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    painter = painterResource(R.drawable.ic_more_vert_black_24dp),
                    contentDescription = stringResource(R.string.image_button_more)
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit)) },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete)) },
                    onClick = {
                        menuExpanded = false
                        onRemove()
                    }
                )
                if (stationToPlay != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (isPlaying) R.string.detail_pause else R.string.detail_play)) },
                        onClick = {
                            menuExpanded = false
                            if (isPlaying) onPause() else onPlayOrResume()
                        }
                    )
                }
            }
        }
    }
}

private const val MPD_VOLUME_STEP = 10

@Composable
private fun MpdServerControlsRow(
    server: MPDServerData,
    stationToPlay: DataRadioStation?,
    isPlaying: Boolean,
    isActive: Boolean,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onVolumeDelta: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (stationToPlay != null || isPlaying) {
                IconButton(onClick = { if (isPlaying) onPause() else onPlayOrResume() }) {
                    Icon(
                        painter = painterResource(
                            if (isPlaying) R.drawable.ic_pause_circle else R.drawable.ic_play_circle
                        ),
                        contentDescription = stringResource(
                            if (isPlaying) R.string.detail_pause else R.string.detail_play
                        ),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (isActive) {
                IconButton(onClick = onStop) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stop_24dp),
                        contentDescription = stringResource(R.string.detail_stop)
                    )
                }
            }
        }
        if (isActive) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onVolumeDelta(-MPD_VOLUME_STEP) }) { Text("−10") }
                Text(
                    text = "${server.volume}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                TextButton(onClick = { onVolumeDelta(MPD_VOLUME_STEP) }) { Text("+10") }
            }
        }
    }
}
