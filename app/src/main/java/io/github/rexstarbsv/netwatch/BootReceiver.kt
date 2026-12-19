package io.github.rexstarbsv.netwatch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val boot = intent.action == Intent.ACTION_BOOT_COMPLETED && Prefs.onBoot(context)
        val updated = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if ((boot || updated) && Prefs.watching(context)) {
            try {
                EventLog.get(context).add(Ev.WATCH, if (updated) "started after update" else "started at boot")
                WatchService.start(context)
            } catch (e: RuntimeException) {
                android.util.Log.w("NetWatch", "could not start: " + e.message)
            }
        }
    }
}
