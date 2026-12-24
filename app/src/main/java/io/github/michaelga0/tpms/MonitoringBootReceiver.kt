package io.github.michaelga0.tpms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

internal class MonitoringBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) MonitoringService.start(context)
    }
}
