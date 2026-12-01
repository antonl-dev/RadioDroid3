package io.github.antonldev.radiodroid3.service

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.selector.PlayerType

class HeadsetConnectionReceiver : BroadcastReceiver() {

    private var headsetConnected: Boolean? = null

    override fun onReceive(context: Context, intent: Intent) {
        if (PlayerServiceUtil.getPauseReason() != PauseReason.BECAME_NOISY) {
            return
        }

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)

        val resumeOnWiredHeadset = sharedPref.getBoolean("auto_resume_on_wired_headset_connection", false)
        val resumeOnBluetoothHeadset = sharedPref.getBoolean("auto_resume_on_bluetooth_a2dp_connection", false)

        if (!resumeOnWiredHeadset && !resumeOnBluetoothHeadset) {
            return
        }

        if (PlayerServiceUtil.isPlaying()) {
            return
        }

        var play = false

        if (AudioManager.ACTION_HEADSET_PLUG == intent.action) {
            if (resumeOnWiredHeadset) {
                val state = intent.getIntExtra("state", 0)
                play = state == 1 && headsetConnected == false
                headsetConnected = state == 1
            }
        } else if (BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED == intent.action ||
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED == intent.action
        ) {
            if (resumeOnBluetoothHeadset) {
                val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                play = state == BluetoothProfile.STATE_CONNECTED && headsetConnected == false
                headsetConnected = state == BluetoothProfile.STATE_CONNECTED
            }
        }

        if (play) {
            val radioDroidApp = context.applicationContext as RadioDroidApp
            val historyManager = radioDroidApp.historyManager
            val lastStation = historyManager.getFirst()

            if (lastStation != null) {
                if (!PlayerServiceUtil.isPlaying() && !radioDroidApp.mpdClient.isMpdEnabled) {
                    Utils.playAndWarnIfMetered(
                        radioDroidApp,
                        lastStation,
                        PlayerType.RADIODROID
                    ) { Utils.play(radioDroidApp, lastStation) }
                }
            }
        }
    }
}
