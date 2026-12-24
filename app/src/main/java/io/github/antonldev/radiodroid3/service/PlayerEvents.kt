package io.github.antonldev.radiodroid3.service

import io.github.antonldev.radiodroid3.players.selector.PlayerType
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Typed in-process event streams replacing deprecated LocalBroadcastManager
 * for player state, metadata, timer, metered-connection, and browser-service events.
 */
object PlayerEvents {
    private val _stateChanges = MutableSharedFlow<Unit>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val stateChanges: SharedFlow<Unit> = _stateChanges.asSharedFlow()

    private val _metaUpdates = MutableSharedFlow<Unit>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val metaUpdates: SharedFlow<Unit> = _metaUpdates.asSharedFlow()

    private val _timerUpdates = MutableSharedFlow<Unit>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val timerUpdates: SharedFlow<Unit> = _timerUpdates.asSharedFlow()

    private val _serviceBound = MutableSharedFlow<Unit>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val serviceBound: SharedFlow<Unit> = _serviceBound.asSharedFlow()

    private val _meteredConnectionPrompts = MutableSharedFlow<PlayerType>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val meteredConnectionPrompts: SharedFlow<PlayerType> = _meteredConnectionPrompts.asSharedFlow()

    private val _playStationFromId = MutableSharedFlow<String>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val playStationFromId: SharedFlow<String> = _playStationFromId.asSharedFlow()

    fun notifyStateChange() {
        _stateChanges.tryEmit(Unit)
    }

    fun notifyMetaUpdate() {
        _metaUpdates.tryEmit(Unit)
    }

    fun notifyTimerUpdate() {
        _timerUpdates.tryEmit(Unit)
    }

    fun notifyServiceBound() {
        _serviceBound.tryEmit(Unit)
    }

    fun notifyMeteredConnection(playerType: PlayerType) {
        _meteredConnectionPrompts.tryEmit(playerType)
    }

    fun notifyPlayStationFromId(stationId: String) {
        _playStationFromId.tryEmit(stationId)
    }
}
