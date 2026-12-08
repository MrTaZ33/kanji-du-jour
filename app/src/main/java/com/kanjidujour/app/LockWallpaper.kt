package com.kanjidujour.app

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Draws the kanji of the day over the user's own image (or a plain dark
 * background) and sets it as lock screen wallpaper.
 */
object LockWallpaper {

    private var serifBold: Typeface? = null
    private var serifRegular: Typeface? = null

    private fun fonts(ctx: Context): Pair<Typeface, Typeface> {
        val b = serifBold ?: ResourcesCompat.getFont(ctx, R.font.serif_jp_semibold)!!.also { serifBold = it }
        val r = serifRegular ?: ResourcesCompat.getFont(ctx, R.font.serif_jp_regular)!!.also { serifRegular = it }
        return b to r
    }

    private fun isDark(ctx: Context) =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Re-applies only when the kanji or one of the settings changed. */
    @Synchronized
    fun applyIfNeeded(ctx: Context, k: Kanji, force: Boolean = false): Boolean {
        val tag = Settings.wallpaperSignature(ctx, k, isDark(ctx))
        if (!force && Settings.wallpaperKanji(ctx) == tag) return true
        return try {
            val (w, h) = screenSize(ctx)
            val bmp = render(ctx, k, w, h)
            WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, WallpaperManager.FLAG_LOCK)
            bmp.recycle()
            Settings.setWallpaperKanji(ctx, tag)
            true
        } catch (e: Exception) {
            android.util.Log.w("KanjiDuJour", "wallpaper failed", e)
            false
        }
    }

    fun screenSize(ctx: Context): Pair<Int, Int> {
        val wm = ctx.getSystemService(WindowManager::class.java)
        val (sw, sh) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            @Suppress("DEPRECATION")
            DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
        }
        return min(sw, sh) to max(sw, sh)
    }

    /** Copies (and downsizes) the picked image into the app's private storage. */
    fun importBase(ctx: Context, uri: Uri): Boolean = try {
        val (w, h) = screenSize(ctx)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / (sample * 2) >= w && opts.outHeight / (sample * 2) >= h) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("decode failed")
        val cropped = centerCrop(bmp, w, h)
        val tmp = File(ctx.filesDir, "lock_base.tmp")
        tmp.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        tmp.renameTo(Settings.baseImage(ctx))
        if (cropped !== bmp) cropped.recycle()
        bmp.recycle()
        true
    } catch (e: Exception) {
        android.util.Log.w("KanjiDuJour", "import failed", e)
        false
    }

    fun removeBase(ctx: Context) {
        Settings.baseImage(ctx).delete()
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val m = Matrix().apply {
            postScale(scale, scale)
            postTranslate((w - src.width * scale) / 2f, (h - src.height * scale) / 2f)
        }
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** Renders the wallpaper at [w] x [h] (also used, smaller, for the in-app preview). */
    fun render(ctx: Context, k: Kanji, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val baseFile = Settings.baseImage(ctx)
        val base = if (baseFile.exists()) BitmapFactory.decodeFile(baseFile.path) else null

        if (base != null) {
            val cropped = centerCrop(base, w, h)
            c.drawBitmap(cropped, 0f, 0f, null)
            if (cropped !== base) cropped.recycle()
        } else {
            val dark = isDark(ctx)
            val top = if (dark) Color.rgb(26, 23, 21) else Color.rgb(247, 243, 236)
            val bottom = if (dark) Color.rgb(10, 9, 8) else Color.rgb(232, 225, 212)
            c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP) })
        }

        val u = w / 1080f
        val sizeScale = when (Settings.wallpaperSize(ctx)) { 0 -> 0.82f; 2 -> 1.18f; else -> 1f }
        // Next to the clock: compact block, right-aligned, away from the
        // fingerprint sensor at the bottom of the screen.
        val nearClock = Settings.wallpaperPosition(ctx) == 0
        val s = u * sizeScale * (if (nearClock) 0.68f else 1f)
        val cy = h * when (Settings.wallpaperPosition(ctx)) { 0 -> 0.135f; 1 -> 0.52f; else -> 0.80f }

        // Light or dark text depending on what is under the block.
        val lum = regionLuminance(out, (cy - 140 * s).roundToInt(), (cy + 140 * s).roundToInt())
        val lightBg = lum > 0.55
        val accent = accentColor(base, lightBg)
        base?.recycle()
        val ivory = if (lightBg) Color.rgb(28, 24, 22) else Color.rgb(242, 234, 218)
        val muted = if (lightBg) Color.rgb(80, 72, 66) else Color.rgb(205, 196, 180)
        val scrimColor = if (lightBg) Color.rgb(250, 247, 240) else Color.rgb(8, 6, 5)

        val scrimAlpha = if (lightBg) 150 else 165
        if (!nearClock) {
            // Soft full-width band behind the text so it stays readable.
            val band = 0.17f * h * sizeScale
            val scrim = Paint()
            for (y in max(0, (cy - band).toInt()) until min(h, (cy + band).toInt())) {
                val t = Math.abs(y - cy) / band
                val a = (scrimAlpha * Math.pow((1 - t).toDouble(), 1.6)).toInt()
                scrim.color = ColorUtils.setAlphaComponent(scrimColor, a)
                c.drawRect(0f, y.toFloat(), w.toFloat(), y + 1f, scrim)
            }
        }

        val (bold, regular) = fonts(ctx)
        fun tp(tf: Typeface, size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; textSize = size * s; this.color = color
        }

        val kanjiP = tp(bold, 250f, ivory)
        val kb = Rect().also { kanjiP.getTextBounds(k.k, 0, k.k.length, it) }
        val kw = kb.width().toFloat()
        val kh = kb.height().toFloat()
        val sep = 46f * s
        val maxCol = if (nearClock) w * 0.50f - kw - sep else w * 0.92f - kw - sep
        val meaning = if (nearClock) k.meanings.take(2).joinToString(", ") else k.meaningText

        val reading = if (k.mainWord != k.k) "${k.mainWord}  ${k.mainKana}" else k.mainKana
        data class Line(val text: String, val paint: TextPaint, val gapAfter: Float)
        val lines = buildList {
            add(Line(reading, tp(bold, 66f, ivory), 18f * s))
            add(Line(k.mainRomaji, tp(regular, 44f, accent), 26f * s))
            add(Line(meaning, tp(regular, 34f, muted), 16f * s))
            if (k.exWord.isNotEmpty()) {
                add(Line("${k.exWord}  ${k.exKana}", tp(regular, 34f, ivory), 8f * s))
                add(Line(k.exRomaji, tp(regular, 30f, muted), 0f))
            }
        }.map { l ->
            l.copy(text = TextUtils.ellipsize(l.text, l.paint, maxCol, TextUtils.TruncateAt.END).toString())
        }
        val bounds = lines.map { l -> Rect().also { l.paint.getTextBounds(l.text, 0, l.text.length, it) } }
        val colW = lines.indices.maxOf { lines[it].paint.measureText(lines[it].text) }
        val colH = bounds.sumOf { it.height() } + lines.sumOf { it.gapAfter.toDouble() }.toFloat()

        val blockW = kw + sep + colW
        val x0 = if (nearClock) w * 0.93f - blockW else (w - blockW) / 2f

        if (nearClock) {
            // Soft elliptical scrim around the block only (keeps the clock area untouched).
            val cx = x0 + blockW / 2f
            val rx = blockW * 0.78f
            val ry = kh * 1.35f
            c.save()
            c.scale(1f, ry / rx, cx, cy)
            c.drawCircle(cx, cy, rx, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, rx,
                    intArrayOf(ColorUtils.setAlphaComponent(scrimColor, scrimAlpha - 20),
                        ColorUtils.setAlphaComponent(scrimColor, (scrimAlpha - 20) / 2),
                        ColorUtils.setAlphaComponent(scrimColor, 0)),
                    floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            })
            c.restore()
        }
        val kx = x0 - kb.left
        val ky = cy - kh / 2f - kb.top

        // Ember-like glow behind the kanji, in the accent color.
        val glow = TextPaint(kanjiP).apply {
            color = accent
            setShadowLayer(30f * s, 0f, 0f, ColorUtils.setAlphaComponent(accent, if (lightBg) 110 else 210))
        }
        c.drawText(k.k, kx, ky, glow)
        c.drawText(k.k, kx, ky, glow)
        kanjiP.setShadowLayer(6f * s, 0f, 2f * s, ColorUtils.setAlphaComponent(Color.BLACK, if (lightBg) 0 else 120))
        c.drawText(k.k, kx, ky, kanjiP)

        // Thin vertical accent line between kanji and text.
        val lx = x0 + kw + sep / 2f
        c.drawLine(lx, cy - kh * 0.42f, lx, cy + kh * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorUtils.setAlphaComponent(accent, 170); strokeWidth = max(1f, 2f * s)
        })

        // Text column, vertically centered on the kanji.
        var y = cy - colH / 2f
        val tx = x0 + kw + sep
        lines.forEachIndexed { i, l ->
            val b = bounds[i]
            l.paint.setShadowLayer(4f * s, 0f, 1f * s, ColorUtils.setAlphaComponent(Color.BLACK, if (lightBg) 0 else 110))
            c.drawText(l.text, tx - b.left, y - b.top, l.paint)
            y += b.height() + l.gapAfter
        }

        // Red hanko seal with the JLPT level.
        val hs = 54f * s
        c.save()
        val hx = x0 + kw - hs * 0.35f
        val hy = cy - kh / 2f - hs * 0.55f
        c.rotate(-6f, hx + hs / 2, hy + hs / 2)
        c.drawRoundRect(RectF(hx, hy, hx + hs, hy + hs), 8f * s, 8f * s,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 178, 34, 34) })
        val lvl = "N${k.level}"
        val hp = tp(bold, 24f, Color.rgb(242, 234, 218)).apply { textAlign = Paint.Align.CENTER }
        val hb = Rect().also { hp.getTextBounds(lvl, 0, lvl.length, it) }
        c.drawText(lvl, hx + hs / 2, hy + hs / 2 - hb.exactCenterY(), hp)
        c.restore()

        return out
    }

    /** Average relative luminance (0..1) of a horizontal band of the bitmap. */
    private fun regionLuminance(bmp: Bitmap, top: Int, bottom: Int): Double {
        val t = top.coerceIn(0, bmp.height - 1)
        val b = bottom.coerceIn(t + 1, bmp.height)
        var sum = 0.0
        var n = 0
        val step = max(4, bmp.width / 60)
        for (y in t until b step step) for (x in 0 until bmp.width step step) {
            sum += ColorUtils.calculateLuminance(bmp.getPixel(x, y)); n++
        }
        return if (n == 0) 0.0 else sum / n
    }

    /** Vivid color taken from the image (e.g. the orange of a mask), adjusted for contrast. */
    private fun accentColor(base: Bitmap?, lightBg: Boolean): Int {
        val fallback = if (lightBg) Color.rgb(176, 40, 46) else Color.rgb(232, 150, 58)
        if (base == null) return fallback
        val p = Palette.from(base).maximumColorCount(16).generate()
        val sw = p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.darkVibrantSwatch ?: p.dominantSwatch ?: return fallback
        val hsl = sw.hsl.copyOf()
        hsl[1] = max(hsl[1], 0.55f)
        hsl[2] = if (lightBg) min(hsl[2], 0.38f) else max(hsl[2], 0.58f)
        return ColorUtils.HSLToColor(hsl)
    }
}
