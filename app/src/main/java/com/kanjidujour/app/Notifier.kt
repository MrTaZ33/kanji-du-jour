package com.kanjidujour.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Persistent notification visible on the lock screen. */
object Notifier {
    private const val CHANNEL = "kanji_du_jour"
    private const val ID = 1

    fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, k: Kanji) {
        if (!canPost(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, ctx.getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = ctx.getString(R.string.channel_desc)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
        )
        val reading = if (k.mainWord != k.k) "${k.mainWord} ${k.mainKana}" else k.mainKana
        val title = "${k.k}   $reading · ${k.mainRomaji}"
        val example = if (k.exWord.isNotEmpty()) "\n${k.exWord}  ${k.exKana}  ${k.exRomaji}" else ""
        val text = k.meaningText + example
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(k.meaningText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(ID, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancel(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID)

    private const val QUIZ_CHANNEL = "quiz_reminder"
    private const val QUIZ_ID = 2

    /** Daily quiz reminder, posted only when cards are left for today. */
    fun remindQuiz(ctx: Context) {
        val count = Srs.todayCount(ctx)
        if (count == 0 || Srs.studiedToday(ctx) || !canPost(ctx)) return
        val streak = Srs.streak(ctx)
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(QUIZ_CHANNEL, ctx.getString(R.string.quiz_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            ctx, 1, Intent(ctx, QuizActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, QUIZ_CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(ctx.getString(R.string.quiz_title))
            .setContentText(
                if (streak > 0) ctx.getString(R.string.quiz_reminder_streak, count, streak)
                else ctx.getString(R.string.quiz_reminder_text, count)
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(QUIZ_ID, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancelQuizReminder(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(QUIZ_ID)
}
