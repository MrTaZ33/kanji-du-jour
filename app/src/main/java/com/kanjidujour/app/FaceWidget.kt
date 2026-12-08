package com.kanjidujour.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Samsung "FaceWidget" (lock screen widgets listed in
 * Settings > Lock screen > Widgets). Undocumented Samsung mechanism: SystemUI
 * asks for the views with REQUEST_SERVICEBOX_REMOTEVIEWS and we answer with
 * RESPONSE_SERVICEBOX_REMOTEVIEWS carrying RemoteViews.
 */
object FaceWidget {
    const val ACTION_REQUEST = "com.samsung.android.intent.action.REQUEST_SERVICEBOX_REMOTEVIEWS"
    private const val ACTION_RESPONSE = "com.samsung.android.intent.action.RESPONSE_SERVICEBOX_REMOTEVIEWS"
    private const val SYSTEMUI = "com.android.systemui"
    private const val PAGE_ID = "record"

    fun send(ctx: Context, k: Kanji) {
        try {
            val views = KanjiWidget.lockViews(ctx, k)
            val intent = Intent(ACTION_RESPONSE)
                .setPackage(SYSTEMUI)
                .putExtra("package", ctx.packageName)
                .putExtra("pageId", PAGE_ID)
                .putExtra("show", true)
                .putExtra("origin", views)
                .putExtra("aod", KanjiWidget.lockViews(ctx, k))
            ctx.sendBroadcast(intent)
        } catch (e: Exception) {
            android.util.Log.w("KanjiDuJour", "facewidget failed", e)
        }
    }
}

class FaceWidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FaceWidget.ACTION_REQUEST) return
        val pending = goAsync()
        Updater.refreshAll(context) { pending.finish() }
    }
}
