package com.kanjidujour.app

import android.content.Context
import java.io.File

object Settings {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun notificationEnabled(ctx: Context) = prefs(ctx).getBoolean("notif", false)
    fun setNotificationEnabled(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("notif", v).apply()

    /** Romaji shown next to the kana everywhere; off to train reading kana alone. */
    fun showRomaji(ctx: Context) = prefs(ctx).getBoolean("romaji", true)
    fun setShowRomaji(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("romaji", v).apply()

    /** App theme: 0 = the phone's, 1 = light, 2 = dark. */
    fun theme(ctx: Context) = prefs(ctx).getInt("theme", 0)
    fun setTheme(ctx: Context, v: Int) { prefs(ctx).edit().putInt("theme", v).apply(); applyTheme(ctx) }
    fun applyTheme(ctx: Context) = androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(when (theme(ctx)) {
        1 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        2 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
        else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    })

    /** Index of the app's Japanese font in [JpFont.choices]. */
    fun jpFont(ctx: Context) = prefs(ctx).getInt("jp_font", 0)
    fun setJpFont(ctx: Context, v: Int) = prefs(ctx).edit().putInt("jp_font", v).apply()

    /** Widget background opacity, in percent. */
    fun widgetOpacity(ctx: Context) = prefs(ctx).getInt("widget_opacity", 90)
    fun setWidgetOpacity(ctx: Context, v: Int) = prefs(ctx).edit().putInt("widget_opacity", v).apply()

    fun wallpaperEnabled(ctx: Context) = prefs(ctx).getBoolean("wallpaper", false)
    fun setWallpaperEnabled(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("wallpaper", v).apply()

    /** Signature of the last wallpaper applied, to avoid re-setting it needlessly. */
    fun wallpaperKanji(ctx: Context) = prefs(ctx).getString("wallpaper_k", null)
    fun setWallpaperKanji(ctx: Context, v: String?) = prefs(ctx).edit().putString("wallpaper_k", v).apply()

    /** Text block placement: 0 = next to the clock (top right), 1 = center, 2 = bottom. */
    fun wallpaperPosition(ctx: Context) = prefs(ctx).getInt("wp_pos2", 0)
    fun setWallpaperPosition(ctx: Context, v: Int) = prefs(ctx).edit().putInt("wp_pos2", v).apply()

    /** Text size: 0 = small, 1 = medium, 2 = large. */
    fun wallpaperSize(ctx: Context) = prefs(ctx).getInt("wp_size", 1)
    fun setWallpaperSize(ctx: Context, v: Int) = prefs(ctx).edit().putInt("wp_size", v).apply()

    /** The user's own image, used as background under the kanji. */
    fun baseImage(ctx: Context) = File(ctx.filesDir, "lock_base.jpg")

    /** Changes whenever something that affects the rendered wallpaper changes. */
    fun wallpaperSignature(ctx: Context, k: Kanji, dark: Boolean): String {
        val base = baseImage(ctx)
        return listOf(k.k, dark, wallpaperPosition(ctx), wallpaperSize(ctx), jpFont(ctx), showRomaji(ctx),
            if (base.exists()) base.lastModified() else 0).joinToString("|")
    }
}
