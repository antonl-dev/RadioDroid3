package io.github.antonldev.radiodroid3

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val radioDroidApp = context.applicationContext as RadioDroidApp
        radioDroidApp.alarmManager.resetAllAlarms()
    }
}
