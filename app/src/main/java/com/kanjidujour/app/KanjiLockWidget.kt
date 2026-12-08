package com.kanjidujour.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/** Lock screen / Always On Display widget (Samsung One UI). */
class KanjiLockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Updater.refreshAll(context) { pending.finish() }
    }
}
