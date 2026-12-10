package com.kanjidujour.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import kotlin.math.hypot
import kotlin.math.max

/**
 * Square where the user traces a character with a finger, stroke after stroke.
 * Once as many strokes as the model has are drawn, each one is compared to the model's
 * stroke of the same rank and colored green, orange or red; [onResult] gets the worst.
 */
class TraceView(ctx: Context) : View(ctx) {
    var onResult: ((Int) -> Unit)? = null
    var showGuide = true
        set(v) { field = v; invalidate() }

    private var strokes: Strokes? = null
    private val drawn = mutableListOf<MutableList<PointF>>()  // in model units (109 box)
    private var verdicts: List<Int>? = null

    val strokeCount get() = strokes?.paths?.size ?: 0
    val finished get() = verdicts != null

    private fun paint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        this.color = color
    }
    private val frame = paint(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline), 0.6f)
    private val grid = paint(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant), 0.5f)
        .apply { pathEffect = DashPathEffect(floatArrayOf(2f, 2f), 0f) }
    private val guide = paint(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant), 5f)
    private val ink = paint(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface), 5f)
    private val verdictPaints = listOf(R.color.trace_good, R.color.trace_medium, R.color.trace_bad)
        .map { paint(ContextCompat.getColor(ctx, it), 5f) }

    init {
        contentDescription = ctx.getString(R.string.trace_area)
    }

    fun setStrokes(s: Strokes) {
        strokes = s
        requestLayout()  // a digraph (きゃ) is wider than tall
        clear()
    }

    fun clear() {
        drawn.clear()
        verdicts = null
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val ratio = boxWidth / BOX
        if (w / ratio <= h) setMeasuredDimension(w, (w / ratio).toInt()) else setMeasuredDimension((h * ratio).toInt(), h)
    }

    private val boxWidth get() = strokes?.width ?: BOX
    private val scale get() = width / boxWidth

    @SuppressLint("ClickableViewAccessibility")  // drawing surface, nothing to click
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val s = strokes ?: return false
        if (verdicts != null) return false
        val p = PointF(e.x / scale, e.y / scale)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); drawn += mutableListOf(p) }
            MotionEvent.ACTION_MOVE -> drawn.lastOrNull()?.add(p)
            MotionEvent.ACTION_UP -> {
                drawn.lastOrNull()?.add(p)
                if (drawn.size == s.paths.size) {
                    verdicts = Trace.grade(s.paths, drawn).also { v -> onResult?.invoke(v.max()) }
                }
            }
            else -> return true
        }
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(scale, scale)
        val bw = boxWidth
        canvas.drawRect(0.5f, 0.5f, bw - 0.5f, BOX - 0.5f, frame)
        if (bw == BOX) canvas.drawLine(BOX / 2, 0f, BOX / 2, BOX, grid)
        canvas.drawLine(0f, BOX / 2, bw, BOX / 2, grid)
        if (showGuide) strokes?.paths?.forEach { canvas.drawPath(it, guide) }
        drawn.forEachIndexed { i, pts ->
            val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            if (pts.size == 1) path.lineTo(pts[0].x + 0.1f, pts[0].y)
            canvas.drawPath(path, verdicts?.let { verdictPaints[it[i]] } ?: ink)
        }
        canvas.restore()
    }

    companion object {
        private const val BOX = 109f
    }
}

/** Scores a traced character against the KanjiVG model: 0 good, 1 almost, 2 wrong, per stroke. */
object Trace {
    private const val N = 32
    // shortcut: thresholds in model units (box 109) checked on simulated tracings only (wobble ±7 green, ±13 orange); retune from real finger tracings
    private const val GOOD = 7f
    private const val ALMOST = 13f

    fun grade(model: List<Path>, drawn: List<List<PointF>>): List<Int> {
        val ref = model.map { resample(pathPoints(it)) }
        val user = fit(drawn.map { resample(it) }, ref)
        return ref.indices.map { i ->
            val forward = mean(user[i], ref[i])
            val backward = mean(user[i].asReversed(), ref[i])
            when {
                backward < forward * 0.7f && forward > GOOD -> 2  // drawn the wrong way
                forward <= GOOD -> 0
                forward <= ALMOST -> 1
                else -> 2
            }
        }
    }

    /** Moves and scales the whole tracing onto the model's box, so a character drawn a bit off-center or small still counts. */
    private fun fit(user: List<List<PointF>>, ref: List<List<PointF>>): List<List<PointF>> {
        fun bounds(l: List<List<PointF>>) = l.flatten().let { p ->
            floatArrayOf(p.minOf { it.x }, p.minOf { it.y }, p.maxOf { it.x }, p.maxOf { it.y })
        }
        val u = bounds(user)
        val r = bounds(ref)
        val uSize = max(u[2] - u[0], u[3] - u[1])
        val k = if (uSize < 1f) 1f else max(r[2] - r[0], r[3] - r[1]) / uSize
        val ucx = (u[0] + u[2]) / 2; val ucy = (u[1] + u[3]) / 2
        val rcx = (r[0] + r[2]) / 2; val rcy = (r[1] + r[3]) / 2
        return user.map { s -> s.map { PointF((it.x - ucx) * k + rcx, (it.y - ucy) * k + rcy) } }
    }

    private fun mean(a: List<PointF>, b: List<PointF>) = a.indices.sumOf { hypot(a[it].x - b[it].x, a[it].y - b[it].y).toDouble() }.toFloat() / a.size

    private fun pathPoints(p: Path): List<PointF> {
        val m = PathMeasure(p, false)
        val pos = FloatArray(2)
        return (0..N).map { m.getPosTan(m.length * it / N, pos, null); PointF(pos[0], pos[1]) }
    }

    /** N points evenly spaced along the polyline. */
    fun resample(pts: List<PointF>): List<PointF> {
        if (pts.size < 2) return List(N) { pts[0] }
        val cum = FloatArray(pts.size)
        for (i in 1 until pts.size) cum[i] = cum[i - 1] + hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        val total = cum.last()
        if (total == 0f) return List(N) { pts[0] }
        var j = 1
        return (0 until N).map { n ->
            val d = total * n / (N - 1)
            while (j < pts.size - 1 && cum[j] < d) j++
            val seg = cum[j] - cum[j - 1]
            val t = if (seg == 0f) 0f else ((d - cum[j - 1]) / seg).coerceIn(0f, 1f)
            PointF(pts[j - 1].x + (pts[j].x - pts[j - 1].x) * t, pts[j - 1].y + (pts[j].y - pts[j - 1].y) * t)
        }
    }
}
