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
import io.github.antonldev.radiodroid3.service.PlayerService
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.ui.components.showComposeDialog
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class PlayerSelectorDialog @JvmOverloads constructor(
    private val mpdClient: MPDClient,
    private val stationToPlay: DataRadioStation? = null
) : BottomSheetDialogFragment() {

    private data class UiState(
        val mpdEnabled: Boolean = false,
        val isRadioDroidPlaying: Boolean = false,
        val mpdServers: List<MPDServerData> = emptyList()
    )

    private val uiState = MutableStateFlow(UiState())
    private lateinit var updateUIReceiver: BroadcastReceiver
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

        updateUIReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (PlayerService.PLAYER_SERVICE_STATE_CHANGE == intent.action) {
                    uiState.update { it.copy(isRadioDroidPlaying = PlayerServiceUtil.isPlaying()) }
                }
            }
        }

        return ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BottomSheetDefaults.DragHandle()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val next = !mpdClient.isMpdEnabled
                                    mpdClient.setMPDEnabled(next)
                                    if (next) mpdClient.enableAutoUpdate() else mpdClient.disableAutoUpdate()
                                    uiState.update { it.copy(mpdEnabled = next) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    stringResource(
                                        if (state.mpdEnabled) R.string.action_disable_mpd
                                        else R.string.action_enable_mpd
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { editOrAddServer(null) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    stringResource(R.string.action_add_mpd_server),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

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
                                        onPlayClick = {
                                            if (PlayerServiceUtil.isPlaying()) {
                                                if (PlayerServiceUtil.isRecording()) {
                                                    PlayerServiceUtil.stopRecording()
                                                }
                                                PlayerServiceUtil.pause(PauseReason.USER)
                                            } else {
                                                Utils.playAndWarnIfMetered(
                                                    radioDroidApp,
                                                    stationToPlay,
                                                    PlayerType.RADIODROID
                                                ) {
                                                    Utils.play(radioDroidApp, stationToPlay)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            if (showPlayInExternal && stationToPlay != null) {
                                item(key = "player_external") {
                                    SimplePlayerCard(
                                        title = stringResource(R.string.action_play_in_external),
                                        isPlaying = false,
                                        onPlayClick = {
                                            Utils.playAndWarnIfMetered(
                                                radioDroidApp,
                                                stationToPlay,
                                                PlayerType.EXTERNAL
                                            ) {
                                                PlayStationTask.playExternal(stationToPlay, ctx).execute()
                                            }
                                        }
                                    )
                                }
                            }
                            if (castAvailable && stationToPlay != null) {
                                item(key = "player_cast") {
                                    SimplePlayerCard(
                                        title = stringResource(R.string.media_route_menu_title),
                                        isPlaying = false,
                                        onPlayClick = {
                                            PlayStationTask.playCAST(stationToPlay, ctx).execute()
                                        }
                                    )
                                }
                            }

                            items(
                                items = state.mpdServers,
                                key = { "mpd_${it.id}_${it.name}" }
                            ) { server ->
                                MpdServerCard(
                                    server = server,
                                    stationToPlay = stationToPlay,
                                    onPlayOrResume = {
                                        if (stationToPlay != null && server.status != MPDServerData.Status.Playing) {
                                            PlayStationTask.playMPD(mpdClient, server, stationToPlay, ctx).execute()
                                        } else {
                                            mpdClient.enqueueTask(server, MPDResumeTask(null))
                                        }
                                    },
                                    onPause = { mpdClient.enqueueTask(server, MPDPauseTask(null)) },
                                    onStop = { mpdClient.enqueueTask(server, MPDStopTask(null)) },
                                    onVolumeDelta = { delta ->
                                        mpdClient.enqueueTask(server, MPDChangeVolumeTask(delta, null, server))
                                    },
                                    onEdit = { editOrAddServer(MPDServerData(server)) },
                                    onRemove = { serversRepository.removeServer(server) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (mpdClient.isMpdEnabled) {
            mpdClient.enableAutoUpdate()
        }
        val filter = IntentFilter(PlayerService.PLAYER_SERVICE_STATE_CHANGE)
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(updateUIReceiver, filter)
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
        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver)
    }

    private fun editOrAddServer(server: MPDServerData?) {
        showComposeDialog(requireContext()) { dismiss ->
            var serverName by remember { mutableStateOf(server?.name ?: "") }
            var hostname by remember { mutableStateOf(server?.hostname ?: "") }
            var portText by remember { mutableStateOf(server?.port?.toString() ?: "6600") }
            var password by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = dismiss,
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
                        if (nameTrim.isEmpty() || hostTrim.isEmpty() || port == 0) {
                            return@Button
                        }
                        if (server != null) {
                            server.name = nameTrim
                            server.hostname = hostTrim
                            server.port = port
                            server.password = password.trim()
                            serversRepository.updatePersistentData(server)
                        } else {
                            serversRepository.addServer(MPDServerData(nameTrim, hostTrim, port, password.trim()))
                        }
                        mpdClient.launchQuickCheck()
                        dismiss()
                    }) {
                        Text(stringResource(R.string.alert_select_mpd_server_save))
                    }
                },
                dismissButton = {
                    if (server != null) {
                        TextButton(onClick = {
                            serversRepository.removeServer(server)
                            mpdClient.launchQuickCheck()
                            dismiss()
                        }) {
                            Text(stringResource(R.string.alert_select_mpd_server_remove))
                        }
                    } else {
                        TextButton(onClick = dismiss) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                }
            )
        }
    }

    companion object {
        const val FRAGMENT_TAG = "mpd_servers_dialog_fragment"
    }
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
    var menuExpanded by remember { mutableStateOf(false) }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(
                        if (server.connected) R.drawable.ic_mpd_connected_24dp
                        else R.drawable.ic_mpd_disconnected_24dp
                    ),
                    contentDescription = null,
                    tint = if (server.connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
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
                                text = {
                                    Text(stringResource(if (isPlaying) R.string.detail_pause else R.string.detail_play))
                                },
                                onClick = {
                                    menuExpanded = false
                                    if (isPlaying) onPause() else onPlayOrResume()
                                }
                            )
                        }
                    }
                }
            }

            if (!server.connected) {
                Text(
                    text = stringResource(R.string.mpd_no_connection),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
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
                            TextButton(onClick = { onVolumeDelta(-10) }) { Text("−10") }
                            Text(
                                text = "${server.volume}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            TextButton(onClick = { onVolumeDelta(10) }) { Text("+10") }
                        }
                    }
                }
            }
        }
    }
}
