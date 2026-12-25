package io.github.antonldev.radiodroid3.players

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.util.Log
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EqualizerBandUi(
    val index: Short,
    val centerFreqHz: Int,
    val minLevelMb: Short,
    val maxLevelMb: Short,
    val levelMb: Short
)

data class EqualizerUiState(
    val isAvailable: Boolean = false,
    val enabled: Boolean = false,
    val presets: List<String> = emptyList(),
    val selectedPreset: Int = -1,
    val bands: List<EqualizerBandUi> = emptyList(),
    val bassBoostStrength: Int = 0
)

/**
 * Manages Android Equalizer and BassBoost audio effects bound to the active playback session.
 */
object EqualizerManager {
    private const val TAG = "EqualizerManager"
    private const val PREF_EQ_ENABLED = "eq_enabled"
    private const val PREF_EQ_PRESET = "eq_preset"
    private const val PREF_EQ_BAND_PREFIX = "eq_band_"
    private const val PREF_BASS_BOOST = "eq_bass_boost"
    private const val MAX_BASS_BOOST_STRENGTH = 1000
    private const val MILLIHERTZ_PER_HERTZ = 1000

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    @Synchronized
    fun attachToSession(context: Context, audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (attachedSessionId == audioSessionId && equalizer != null) {
            applyFromPrefs(context)
            return
        }

        release()
        attachedSessionId = audioSessionId

        try {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            bassBoost = try {
                BassBoost(0, audioSessionId)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "BassBoost unavailable: ${e.message}")
                null
            } catch (e: UnsupportedOperationException) {
                Log.w(TAG, "BassBoost unavailable: ${e.message}")
                null
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "BassBoost unavailable: ${e.message}")
                null
            }
            applyFromPrefs(context)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Equalizer unavailable for session $audioSessionId: ${e.message}")
            release()
        } catch (e: UnsupportedOperationException) {
            Log.w(TAG, "Equalizer unavailable for session $audioSessionId: ${e.message}")
            release()
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Equalizer unavailable for session $audioSessionId: ${e.message}")
            release()
        }
    }

    @Synchronized
    fun release() {
        try {
            equalizer?.release()
        } catch (_: IllegalStateException) {
        }
        try {
            bassBoost?.release()
        } catch (_: IllegalStateException) {
        }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
        _state.update { it.copy(isAvailable = false) }
    }

    @Synchronized
    fun setEnabled(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit()
            .putBoolean(PREF_EQ_ENABLED, enabled)
            .apply()
        try {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled
        } catch (_: Exception) {
        }
        refreshState()
    }

    @Synchronized
    fun selectPreset(context: Context, presetIndex: Int) {
        val eq = equalizer ?: return
        if (presetIndex < 0 || presetIndex >= eq.numberOfPresets) return

        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        try {
            eq.usePreset(presetIndex.toShort())
            val editor = prefs.edit().putInt(PREF_EQ_PRESET, presetIndex)
            for (band in 0 until eq.numberOfBands) {
                editor.putInt("$PREF_EQ_BAND_PREFIX$band", eq.getBandLevel(band.toShort()).toInt())
            }
            editor.apply()
        } catch (_: Exception) {
        }
        refreshState(presetIndex)
    }

    @Synchronized
    fun setBandLevel(context: Context, bandIndex: Short, levelMb: Short) {
        val eq = equalizer ?: return
        try {
            eq.setBandLevel(bandIndex, levelMb)
            PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putInt(PREF_EQ_PRESET, -1)
                .putInt("$PREF_EQ_BAND_PREFIX$bandIndex", levelMb.toInt())
                .apply()
        } catch (_: Exception) {
        }
        refreshState(-1)
    }

    @Synchronized
    fun setBassBoost(context: Context, strength: Int) {
        val clamped = strength.coerceIn(0, MAX_BASS_BOOST_STRENGTH)
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit()
            .putInt(PREF_BASS_BOOST, clamped)
            .apply()
        try {
            bassBoost?.setStrength(clamped.toShort())
        } catch (_: Exception) {
        }
        refreshState()
    }

    private fun applyFromPrefs(context: Context) {
        val eq = equalizer ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val enabled = prefs.getBoolean(PREF_EQ_ENABLED, false)
        val savedPreset = prefs.getInt(PREF_EQ_PRESET, -1)
        val bassStrength = prefs.getInt(PREF_BASS_BOOST, 0).coerceIn(0, MAX_BASS_BOOST_STRENGTH)

        try {
            if (savedPreset in 0 until eq.numberOfPresets) {
                eq.usePreset(savedPreset.toShort())
            } else {
                applySavedBandLevels(eq, prefs)
            }
            eq.enabled = enabled
            bassBoost?.let { bb ->
                bb.setStrength(bassStrength.toShort())
                bb.enabled = enabled
            }
        } catch (_: Exception) {
        }
        refreshState(savedPreset)
    }

    private fun applySavedBandLevels(eq: Equalizer, prefs: android.content.SharedPreferences) {
        val range = eq.bandLevelRange
        for (band in 0 until eq.numberOfBands) {
            val key = "$PREF_EQ_BAND_PREFIX$band"
            if (prefs.contains(key)) {
                val level = prefs.getInt(key, 0).coerceIn(range[0].toInt(), range[1].toInt())
                eq.setBandLevel(band.toShort(), level.toShort())
            }
        }
    }

    private fun refreshState(presetOverride: Int? = null) {
        val eq = equalizer
        if (eq == null) {
            _state.update { it.copy(isAvailable = false) }
            return
        }

        val presets = buildList {
            for (i in 0 until eq.numberOfPresets) {
                add(eq.getPresetName(i.toShort()))
            }
        }
        val range = eq.bandLevelRange
        val bands = buildList {
            for (i in 0 until eq.numberOfBands) {
                val band = i.toShort()
                add(
                    EqualizerBandUi(
                        index = band,
                        centerFreqHz = eq.getCenterFreq(band) / MILLIHERTZ_PER_HERTZ,
                        minLevelMb = range[0],
                        maxLevelMb = range[1],
                        levelMb = eq.getBandLevel(band)
                    )
                )
            }
        }
        val bassStrength = try {
            bassBoost?.roundedStrength?.toInt() ?: 0
        } catch (_: Exception) {
            0
        }

        _state.update { current ->
            EqualizerUiState(
                isAvailable = true,
                enabled = eq.enabled,
                presets = presets,
                selectedPreset = presetOverride ?: current.selectedPreset,
                bands = bands,
                bassBoostStrength = bassStrength
            )
        }
    }
}
