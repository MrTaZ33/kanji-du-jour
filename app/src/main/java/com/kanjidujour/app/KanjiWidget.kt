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

/** Large 3x2 widget; the subclasses below are the other sizes offered in the widget picker. */
open class KanjiWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Updater.refreshAll(context) { pending.finish() }
    }

    companion object {
        private val LAYOUTS = mapOf(
            KanjiWidgetTiny::class.java to R.layout.widget_tiny,
            KanjiWidgetCompact::class.java to R.layout.widget_small,
            KanjiWidgetSquare::class.java to R.layout.widget_square,
            KanjiWidgetWide::class.java to R.layout.widget_wide,
        )

        fun updateAll(ctx: Context, k: Kanji) {
            val manager = AppWidgetManager.getInstance(ctx)
            LAYOUTS.forEach { (cls, layout) ->
                val ids = manager.getAppWidgetIds(ComponentName(ctx, cls))
                if (ids.isNotEmpty()) manager.updateAppWidget(ids, build(ctx, k, layout))
            }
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

        private fun build(ctx: Context, k: Kanji, layout: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, layout)
            v.setInt(R.id.w_bg, "setImageAlpha", Settings.widgetOpacity(ctx) * 255 / 100)
            v.setTextViewText(R.id.w_kanji, k.k)
            if (layout == R.layout.widget_tiny) return v.also { it.setOnClickPendingIntent(R.id.w_root, open(ctx)) }
            v.setTextViewText(R.id.w_kana, if (k.mainWord != k.k) "${k.mainWord} · ${k.mainKana}" else k.mainKana)
            val romaji = Settings.showRomaji(ctx)
            v.setTextViewText(R.id.w_romaji, k.mainRomaji)
            v.setViewVisibility(R.id.w_romaji, if (romaji) View.VISIBLE else View.GONE)
            if (layout == R.layout.widget_square || layout == R.layout.widget_wide) v.setTextViewText(R.id.w_meaning, k.meaningText)
            if (layout == R.layout.widget_kanji) {
                v.setTextViewText(R.id.w_meaning, k.meaningText)
                if (k.exWord.isNotEmpty()) {
                    v.setTextViewText(R.id.w_example, "${k.exWord}  ${k.exKana}" + if (romaji) "  ${k.exRomaji}" else "")
                    v.setViewVisibility(R.id.w_example, View.VISIBLE)
                } else v.setViewVisibility(R.id.w_example, View.GONE)
                v.setTextViewText(R.id.w_level, "N${k.level}")
            }
            v.setOnClickPendingIntent(R.id.w_root, open(ctx))
            return v
        }

        private fun open(ctx: Context) = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class KanjiWidgetTiny : KanjiWidget()
class KanjiWidgetCompact : KanjiWidget()
class KanjiWidgetSquare : KanjiWidget()
class KanjiWidgetWide : KanjiWidget()
