package com.kanjidujour.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PointF
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.graphics.PathParser
import com.google.android.material.color.MaterialColors
import kotlin.math.floor
import kotlin.math.min

/** Stroke order of one kanji, from KanjiVG: paths and stroke number positions in a 109x109 box. */
class Strokes(val paths: List<Path>, val numbers: List<PointF?>) {
    companion object {
        private const val BOX = 109f

        /** Reads the kanji's line in assets/strokes.tsv, or null if KanjiVG has no data for it. */
        fun load(ctx: Context, kanji: String): Strokes? {
            val line = ctx.assets.open("strokes.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.firstOrNull { it.startsWith(kanji + "\t") }
            } ?: return null
            val (_, paths, numbers) = line.split("\t")
            return Strokes(
                paths.split("|").map { PathParser.createPathFromPathData(it) },
                numbers.split(";").map { p ->
                    p.split(",").takeIf { it.size == 2 && it[0].isNotEmpty() }?.let { PointF(it[0].toFloat(), it[1].toFloat()) }
                },
            )
        }

        fun boxSize() = BOX
    }
}

/** Draws a kanji stroke by stroke over a light outline of the whole character. */
class StrokeOrderView(ctx: Context) : View(ctx) {
    private var strokes: Strokes? = null
    private var lengths = FloatArray(0)
    private var progress = 0f  // strokes drawn so far, fractional
    private var animator: ValueAnimator? = null
    private val segment = Path()
    private val measure = PathMeasure()

    private fun strokePaint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        this.color = color
    }
    private val ghost = strokePaint(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant), 3f)
    private val ink = strokePaint(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface), 3.5f)
    private val current = strokePaint(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary), 3.5f)
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 7f
        color = MaterialColors.getColor(this@StrokeOrderView, com.google.android.material.R.attr.colorOnSurfaceVariant)
    }

    fun setStrokes(s: Strokes) {
        strokes = s
        lengths = FloatArray(s.paths.size) { PathMeasure(s.paths[it], false).length }
        play()
    }

    /** Draws the strokes again from the first one: 0.7 s each, the last 20 % being a pause. */
    fun play() {
        val n = strokes?.paths?.size ?: return
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, n.toFloat()).apply {
            duration = n * 700L
            interpolator = LinearInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val s = strokes ?: return
        val scale = min(width, height) / Strokes.boxSize()
        canvas.save()
        canvas.translate((width - Strokes.boxSize() * scale) / 2, (height - Strokes.boxSize() * scale) / 2)
        canvas.scale(scale, scale)
        s.paths.forEach { canvas.drawPath(it, ghost) }
        val done = floor(progress).toInt()
        s.paths.forEachIndexed { i, path ->
            when {
                i < done -> canvas.drawPath(path, ink)
                i == done -> {
                    val f = min(1f, (progress - i) * 1.25f)
                    segment.reset()
                    measure.setPath(path, false)
                    measure.getSegment(0f, lengths[i] * f, segment, true)
                    canvas.drawPath(segment, current)
                }
            }
            if (i <= done) s.numbers.getOrNull(i)?.let { canvas.drawText("${i + 1}", it.x, it.y, number) }
        }
        canvas.restore()
    }
}
