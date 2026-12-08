package com.kanjidujour.app

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager

/** Draws the kanji of the day into an image and sets it as lock screen wallpaper. */
object LockWallpaper {

    private fun isDark(ctx: Context) =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Re-applies only when the kanji or the light/dark theme changed. */
    fun applyIfNeeded(ctx: Context, k: Kanji, force: Boolean = false) {
        val tag = "${k.k}|${isDark(ctx)}"
        if (!force && Settings.wallpaperKanji(ctx) == tag) return
        try {
            val bmp = render(ctx, k)
            WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, WallpaperManager.FLAG_LOCK)
            bmp.recycle()
            Settings.setWallpaperKanji(ctx, tag)
        } catch (e: Exception) {
            android.util.Log.w("KanjiDuJour", "wallpaper failed", e)
        }
    }

    fun render(ctx: Context, k: Kanji): Bitmap {
        val wm = ctx.getSystemService(WindowManager::class.java)
        val (sw, sh) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            @Suppress("DEPRECATION")
            DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
        }
        val w = minOf(sw, sh)
        val h = maxOf(sw, sh)
        val dark = isDark(ctx)
        val bg = if (dark) Color.rgb(16, 17, 20) else Color.rgb(247, 244, 238)
        val fg = if (dark) Color.rgb(240, 240, 240) else Color.rgb(28, 28, 30)
        val sub = if (dark) Color.rgb(160, 160, 168) else Color.rgb(100, 100, 108)
        val accent = if (dark) Color.rgb(239, 98, 98) else Color.rgb(196, 30, 58)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bg)

        fun paint(color: Int, size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            textAlign = Paint.Align.CENTER
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

        val cx = w / 2f
        // The clock sits in the upper part of the lock screen: draw below it.
        var y = h * 0.42f
        val kanjiP = paint(fg, w * 0.42f)
        c.drawText(k.k, cx, y + kanjiP.textSize * 0.8f, kanjiP)
        y += kanjiP.textSize * 1.12f

        val reading = if (k.mainWord != k.k) "${k.mainWord}  ${k.mainKana}" else k.mainKana
        val readP = paint(fg, w * 0.075f)
        c.drawText(reading, cx, y, readP)
        y += w * 0.075f
        c.drawText(k.mainRomaji, cx, y, paint(accent, w * 0.055f))
        y += w * 0.085f

        val meanP = paint(sub, w * 0.045f)
        wrap(k.meaningText, meanP, w * 0.85f).forEach { line ->
            c.drawText(line, cx, y, meanP); y += w * 0.06f
        }
        if (k.exWord.isNotEmpty()) {
            y += w * 0.03f
            c.drawText("${k.exWord}  ${k.exKana}", cx, y, paint(fg, w * 0.05f))
            y += w * 0.06f
            c.drawText(k.exRomaji, cx, y, paint(sub, w * 0.04f))
        }
        c.drawText("N${k.level}", cx, h * 0.95f, paint(sub, w * 0.035f))
        return bmp
    }

    private fun wrap(text: String, p: Paint, max: Float): List<String> {
        val lines = mutableListOf<String>()
        var cur = ""
        for (word in text.split(" ")) {
            val t = if (cur.isEmpty()) word else "$cur $word"
            if (p.measureText(t) > max && cur.isNotEmpty()) { lines += cur; cur = word } else cur = t
        }
        if (cur.isNotEmpty()) lines += cur
        return lines.take(3)
    }
}
