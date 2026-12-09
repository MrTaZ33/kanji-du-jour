package com.kanjidujour.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Midnight alarm, reboot, time / timezone changes: refresh everything. */
class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val pending = goAsync()
        Updater.refreshAll(context) {
            try {
                if (intent.action == ACTION_QUIZ_REMINDER) Notifier.remindQuiz(context)
                if (intent.action == ACTION_STREAK_WARNING) Notifier.warnStreak(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_NEW_DAY = "com.kanjidujour.app.NEW_DAY"
        const val ACTION_QUIZ_REMINDER = "com.kanjidujour.app.QUIZ_REMINDER"
        const val ACTION_STREAK_WARNING = "com.kanjidujour.app.STREAK_WARNING"
        private val ACTIONS = setOf(
            ACTION_NEW_DAY,
            ACTION_STREAK_WARNING,
            ACTION_QUIZ_REMINDER,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
        )
    }
}
