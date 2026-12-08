package com.kanjidujour.app

import android.content.Context

object Settings {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun notificationEnabled(ctx: Context) = prefs(ctx).getBoolean("notif", false)
    fun setNotificationEnabled(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("notif", v).apply()

    fun wallpaperEnabled(ctx: Context) = prefs(ctx).getBoolean("wallpaper", false)
    fun setWallpaperEnabled(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("wallpaper", v).apply()

    /** Last kanji drawn as lock screen wallpaper, to avoid re-setting it needlessly. */
    fun wallpaperKanji(ctx: Context) = prefs(ctx).getString("wallpaper_k", null)
    fun setWallpaperKanji(ctx: Context, v: String?) = prefs(ctx).edit().putString("wallpaper_k", v).apply()
}
