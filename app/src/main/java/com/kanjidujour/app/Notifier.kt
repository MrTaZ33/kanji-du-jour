package com.kanjidujour.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TaskStackBuilder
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
        val romaji = Settings.showRomaji(ctx)
        val title = "${k.k}   $reading" + if (romaji) " · ${k.mainRomaji}" else ""
        val example = if (k.exWord.isNotEmpty()) "\n${k.exWord}  ${k.exKana}" + if (romaji) "  ${k.exRomaji}" else "" else ""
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
        val open = quizIntent(ctx, 1, Intent(ctx, QuizActivity::class.java))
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

    private const val STREAK_CHANNEL = "streak_warning"
    private const val STREAK_ID = 3

    /** Late-evening warning: a quiz with a running streak has no session today. */
    fun warnStreak(ctx: Context) {
        if (!Srs.streakWarnOn(ctx) || !canPost(ctx)) return
        val lines = listOf(Srs to R.string.quiz_title, KanjiSrs to R.string.kanji_quiz_title)
            .filter { (deck, _) -> deck.streak(ctx) > 0 && !deck.studiedToday(ctx) }
            .map { (deck, name) -> ctx.getString(R.string.streak_warn_line, ctx.getString(name), deck.streak(ctx)) }
        if (lines.isEmpty()) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(STREAK_CHANNEL, ctx.getString(R.string.streak_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val kanjiOnly = lines.size == 1 && !(Srs.streak(ctx) > 0 && !Srs.studiedToday(ctx))
        val open = quizIntent(ctx, 2, Intent(ctx, QuizActivity::class.java).putExtra(QuizActivity.EXTRA_KANJI, kanjiOnly))
        val text = lines.joinToString("\n")
        val n = NotificationCompat.Builder(ctx, STREAK_CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(ctx.getString(R.string.streak_warn_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(STREAK_ID, n)
        } catch (_: SecurityException) {
        }
    }

    private const val READY_CHANNEL = "quiz_ready"

    /** End of the pause of the quiz whose prefs are [deckName]: a new session can start. */
    fun quizReady(ctx: Context, deckName: String?) {
        val i = Updater.READY_DECKS.indexOfFirst { it.prefsName == deckName }
        if (i < 0) return
        val deck = Updater.READY_DECKS[i]
        val count = deck.todayCount(ctx)
        if (!deck.readyNotifOn(ctx) || count == 0 || !canPost(ctx)) return
        val kanji = deck === KanjiSrs
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(READY_CHANNEL, ctx.getString(R.string.ready_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = quizIntent(ctx, 3 + i, Intent(ctx, QuizActivity::class.java).putExtra(QuizActivity.EXTRA_KANJI, kanji))
        val n = NotificationCompat.Builder(ctx, READY_CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(ctx.getString(if (kanji) R.string.kanji_quiz_title else R.string.quiz_title))
            .setContentText(ctx.getString(R.string.ready_text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(4 + i, n)
        } catch (_: SecurityException) {
        }
    }

    /** Opens the quiz above the home screen in a fresh task: Back then leads home, not to a quiz left open before. */
    private fun quizIntent(ctx: Context, code: Int, intent: Intent): PendingIntent =
        TaskStackBuilder.create(ctx).addNextIntentWithParentStack(intent)
            .getPendingIntent(code, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)!!

    fun cancelQuizReminder(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(QUIZ_ID)
}
