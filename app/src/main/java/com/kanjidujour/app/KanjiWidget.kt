package com.kanjidujour.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews

class KanjiWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Updater.refreshAll(context) { pending.finish() }
    }

    companion object {
        fun updateAll(ctx: Context, k: Kanji) {
            val manager = AppWidgetManager.getInstance(ctx)
            updateLock(ctx, manager, k)
            val ids = manager.getAppWidgetIds(ComponentName(ctx, KanjiWidget::class.java))
            if (ids.isEmpty()) return
            val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Small layout for narrow places (lock screen), full layout otherwise.
                RemoteViews(
                    mapOf(
                        SizeF(40f, 40f) to build(ctx, k, R.layout.widget_small),
                        SizeF(180f, 110f) to build(ctx, k, R.layout.widget_kanji),
                    )
                )
            } else build(ctx, k, R.layout.widget_kanji)
            manager.updateAppWidget(ids, views)
        }

        /** Samsung lock screen / AOD widget: tiny (kanji + kana) or small (kanji + kana + romaji + meaning). */
        private fun updateLock(ctx: Context, manager: AppWidgetManager, k: Kanji) {
            val ids = manager.getAppWidgetIds(ComponentName(ctx, KanjiLockWidget::class.java))
            if (ids.isEmpty()) return
            val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                RemoteViews(
                    mapOf(
                        SizeF(20f, 20f) to build(ctx, k, R.layout.widget_lock_tiny),
                        SizeF(110f, 40f) to build(ctx, k, R.layout.widget_lock),
                    )
                )
            } else build(ctx, k, R.layout.widget_lock)
            manager.updateAppWidget(ids, views)
        }

        /** Plain (non size-mapped) lock screen views, for Samsung FaceWidget. */
        fun lockViews(ctx: Context, k: Kanji): RemoteViews = build(ctx, k, R.layout.widget_lock)

        private fun build(ctx: Context, k: Kanji, layout: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, layout)
            v.setTextViewText(R.id.w_kanji, k.k)
            if (layout == R.layout.widget_lock_tiny) {
                v.setTextViewText(R.id.w_kana, k.mainKana)
            } else {
                v.setTextViewText(R.id.w_kana, if (k.mainWord != k.k) "${k.mainWord} · ${k.mainKana}" else k.mainKana)
                v.setTextViewText(R.id.w_romaji, k.mainRomaji)
            }
            if (layout == R.layout.widget_lock) v.setTextViewText(R.id.w_meaning, k.meanings.firstOrNull() ?: "")
            if (layout == R.layout.widget_kanji) {
                v.setTextViewText(R.id.w_meaning, k.meaningText)
                if (k.exWord.isNotEmpty()) {
                    v.setTextViewText(R.id.w_example, "${k.exWord}  ${k.exKana}  ${k.exRomaji}")
                    v.setViewVisibility(R.id.w_example, View.VISIBLE)
                } else v.setViewVisibility(R.id.w_example, View.GONE)
                v.setTextViewText(R.id.w_level, "N${k.level}")
            }
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            v.setOnClickPendingIntent(R.id.w_root, open)
            return v
        }
    }
}
