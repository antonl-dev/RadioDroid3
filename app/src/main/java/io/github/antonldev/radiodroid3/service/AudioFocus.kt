package io.github.antonldev.radiodroid3.service

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/** What the player does when another app takes or gives back audio focus. */
object AudioFocusPolicy {
    const val FULL_VOLUME = 100f
    const val DUCK_VOLUME = 40f

    /** Every field is optional; apply them in order: resume, pause, then set the volume. */
    data class Reaction(
        val resume: Boolean = false,
        val pauseFor: PauseReason? = null,
        val volume: Float? = null
    )

    fun react(focusChange: Int, pausedFor: PauseReason, isPlaying: Boolean): Reaction = when (focusChange) {
        AudioManager.AUDIOFOCUS_GAIN ->
            Reaction(resume = pausedFor == PauseReason.FOCUS_LOSS_TRANSIENT, volume = FULL_VOLUME)
        AudioManager.AUDIOFOCUS_LOSS ->
            if (isPlaying) Reaction(pauseFor = PauseReason.FOCUS_LOSS) else Reaction()
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ->
            if (isPlaying) Reaction(pauseFor = PauseReason.FOCUS_LOSS_TRANSIENT) else Reaction()
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> Reaction(volume = DUCK_VOLUME)
        else -> Reaction()
    }
}

/** Requests and abandons media audio focus, reporting changes to [listener]. */
class AudioFocus(
    private val audioManager: AudioManager,
    private val listener: AudioManager.OnAudioFocusChangeListener
) {
    private var request: AudioFocusRequest? = null
    private var requestUsage = AudioAttributes.USAGE_MEDIA

    /**
     * Returns true when focus was granted. An alarm asks with the alarm usage, which it
     * also plays with.
     */
    fun request(forAlarm: Boolean = false): Boolean {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val usage = if (forAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA
            if (request != null && requestUsage != usage) abandon()
            val cached = request?.takeIf { requestUsage == usage }
            val req = cached ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(listener)
                .build()
                .also {
                    request = it
                    requestUsage = usage
                }
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            val stream = if (forAlarm) AudioManager.STREAM_ALARM else AudioManager.STREAM_MUSIC
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(listener, stream, AudioManager.AUDIOFOCUS_GAIN)
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    fun abandon() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            request?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(listener)
        }
    }
}
