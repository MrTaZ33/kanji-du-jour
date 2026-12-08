package com.kanjidujour.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Midnight alarm, reboot, time / timezone changes: refresh everything. */
class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Updater.refreshAll(context) { pending.finish() }
    }

    companion object {
        const val ACTION_NEW_DAY = "com.kanjidujour.app.NEW_DAY"
    }
}
