package com.kanjidujour.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Midnight alarm, reboot, time / timezone changes: refresh everything. */
class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val pending = goAsync()
        Updater.refreshAll(context) { pending.finish() }
    }

    companion object {
        const val ACTION_NEW_DAY = "com.kanjidujour.app.NEW_DAY"
        private val ACTIONS = setOf(
            ACTION_NEW_DAY,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
        )
    }
}
