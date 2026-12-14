package com.kanjidujour.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.concurrent.thread

/** Refreshes every place where the kanji of the day is shown. */
object Updater {

    fun refreshAll(ctx: Context, done: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        thread(name = "kanji-refresh") {
            try {
                val k = DailyKanji.today(app)
                KanjiWidget.updateAll(app, k)
                if (Settings.notificationEnabled(app)) Notifier.show(app, k) else Notifier.cancel(app)
                if (Settings.wallpaperEnabled(app)) LockWallpaper.applyIfNeeded(app, k)
                scheduleNextDay(app)
                scheduleQuizReminder(app)
                scheduleStreakWarning(app)
                scheduleQuizReady(app)
            } finally {
                done?.invoke()
            }
        }
    }

    /** Wakes the app just after midnight to switch to the next kanji. */
    fun scheduleNextDay(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault())
            .toInstant().toEpochMilli() + 5_000
        val pi = PendingIntent.getBroadcast(
            ctx, 0,
            Intent(ctx, DailyReceiver::class.java).setAction(DailyReceiver.ACTION_NEW_DAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
    }

    /** Every evening at [STREAK_WARNING_HOUR]:30, warns about streaks that would end at midnight. */
    private fun scheduleStreakWarning(ctx: Context) {
        val pi = PendingIntent.getBroadcast(
            ctx, 2,
            Intent(ctx, DailyReceiver::class.java).setAction(DailyReceiver.ACTION_STREAK_WARNING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        var at = LocalDate.now().atTime(STREAK_WARNING_HOUR, 30).atZone(ZoneId.systemDefault())
        if (!at.isAfter(ZonedDateTime.now())) at = at.plusDays(1)
        ctx.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), pi)
    }

    private const val STREAK_WARNING_HOUR = 21

    /** Quizzes that can notify the end of their pause; the index sets the alarm request code. */
    val READY_DECKS = listOf(Srs, KanjiSrs)

    /** One alarm per quiz at the end of its pause, or none if its notification is off. */
    fun scheduleQuizReady(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        READY_DECKS.forEachIndexed { i, deck ->
            val pi = PendingIntent.getBroadcast(
                ctx, 3 + i,
                Intent(ctx, DailyReceiver::class.java).setAction(DailyReceiver.ACTION_QUIZ_READY)
                    .putExtra(DailyReceiver.EXTRA_DECK, deck.prefsName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val at = deck.readyAt(ctx)
            if (at == null) am.cancel(pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + 5_000, pi)
        }
    }

    /** Next quiz reminder at the chosen time, or none if the reminder is off. */
    fun scheduleQuizReminder(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, 1,
            Intent(ctx, DailyReceiver::class.java).setAction(DailyReceiver.ACTION_QUIZ_REMINDER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (!Srs.reminderOn(ctx)) { am.cancel(pi); return }
        val m = Srs.reminderMinutes(ctx)
        var at = LocalDate.now().atTime(m / 60, m % 60).atZone(ZoneId.systemDefault())
        if (!at.isAfter(ZonedDateTime.now())) at = at.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), pi)
    }
}
