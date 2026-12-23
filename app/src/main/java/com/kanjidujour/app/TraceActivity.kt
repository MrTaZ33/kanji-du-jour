package com.kanjidujour.app

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButtonToggleGroup
import kotlin.concurrent.thread

/** Free practice, outside the quiz sessions: trace a kana (all categories, digraphs included) or a kanji already seen. */
class TraceActivity : AppCompatActivity() {
    private lateinit var trace: TraceView
    private var char = ""
    private var strokes: Strokes? = null
    /** The kanji being traced, null for a kana. */
    private var kanji: Kanji? = null
    private val prefs by lazy { getSharedPreferences("trace", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_trace)
        trace = TraceView(this)
        findViewById<FrameLayout>(R.id.t_frame).addView(trace, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        trace.onResult = ::showVerdict

        findViewById<com.google.android.material.button.MaterialButton>(R.id.t_guide).apply {
            isChecked = prefs.getBoolean("guide", true)
            trace.showGuide = isChecked
            addOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("guide", on).apply(); trace.showGuide = on }
        }
        val sets = listOf(R.id.t_hira, R.id.t_kata, R.id.t_kanji)
        prefs.edit().putInt("set", 2).apply()  // opens on the kanji of the day; "Suivant" then draws among the chosen set
        findViewById<MaterialButtonToggleGroup>(R.id.t_set).apply {
            check(sets[prefs.getInt("set", 0)])
            addOnButtonCheckedListener { _, id, checked ->
                if (!checked) return@addOnButtonCheckedListener
                prefs.edit().putInt("set", sets.indexOf(id)).apply()
                next()
            }
        }
        findViewById<Button>(R.id.t_clear).setOnClickListener { trace.clear(); showHint() }
        findViewById<Button>(R.id.t_next).setOnClickListener { next() }
        findViewById<Button>(R.id.t_why).setOnClickListener { v -> trace.explanation()?.let { DetailBinder.showPopup(v, it) } }
        findViewById<Button>(R.id.t_card).setOnClickListener { kanji?.let { KanjiCard.showDialog(this, it) } }
        findViewById<Button>(R.id.t_order).setOnClickListener { strokes?.let { KanjiCard.showStrokes(this, char, it) } }
        next(today = true)
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    /**
     * Next card of the set's deck: the set shuffled once, every character drawn before any comes back,
     * then shuffled again. Position kept across launches; kanji seen since then join at the end.
     * Returns the character and its place in the deck, from 1.
     */
    private fun draw(set: Int, pool: List<String>): Pair<String, Int> {
        val order = prefs.getString("deck_$set", null)?.split(' ')?.filter { it in pool }.orEmpty().toMutableList()
        order += pool.filter { it !in order }.shuffled()
        var pos = prefs.getInt("pos_$set", 0)
        if (pos >= order.size) {
            order.shuffle()
            if (order.size > 1 && order[0] == char) order.add(order.removeAt(0))  // no repeat across two shuffles
            pos = 0
        }
        // the kanji of the day was just traced at opening: no need to draw it again right away
        if (order[pos] == char && pos + 1 < order.size) order.add(order.removeAt(pos))
        prefs.edit().putString("deck_$set", order.joinToString(" ")).putInt("pos_$set", pos + 1).apply()
        return order[pos] to pos + 1
    }

    /** The kanji of the day at opening, then the next card of the chosen set's deck (one with stroke data). */
    private fun next(today: Boolean = false) {
        val set = prefs.getInt("set", 0)
        val romaji = Settings.showRomaji(this)
        val pool: List<Pair<String, String>> = when {
            today -> listOf(DailyKanji.today(this))
            set == 2 -> KanjiSrs.seenKanji(this).ifEmpty { listOf(DailyKanji.today(this)) }
            else -> emptyList()
        }.map { it.k to it.mainKana + (if (romaji) " · ${it.mainRomaji}" else "") + "\n" + it.meaningText }.ifEmpty {
            Kana.all.filter { it.katakana == (set == 1) }.map { it.char to (if (romaji) it.romaji else "") }
        }
        val (drawn, place) = if (today) pool[0].first to 0 else draw(set, pool.map { it.first })
        val pick = pool.first { it.first == drawn }
        char = pick.first
        strokes = null
        kanji = if (today || set == 2) KanjiData.all(this).firstOrNull { it.k == char } else null
        findViewById<View>(R.id.t_card).visibility = if (kanji != null) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.t_char).text = char
        // "12 / 46": where the deck is, so the user sees every character comes in turn
        findViewById<TextView>(R.id.t_info).text = if (place == 0) pick.second else android.text.SpannableStringBuilder(pick.second).apply {
            val start = length
            append((if (isEmpty()) "" else "\n") + getString(R.string.trace_deck_pos, place, pool.size))
            setSpan(android.text.style.RelativeSizeSpan(0.85f), start, length, 0)
            setSpan(android.text.style.ForegroundColorSpan(com.google.android.material.color.MaterialColors.getColor(
                this@TraceActivity, com.google.android.material.R.attr.colorOnSurfaceVariant, 0)), start, length, 0)
        }
        thread(name = "strokes") {
            val s = Strokes.load(this, pick.first)
            runOnUiThread {
                if (char != pick.first) return@runOnUiThread
                if (s == null) { next(); return@runOnUiThread }
                strokes = s
                trace.setStrokes(s)
                showHint()
            }
        }
    }

    private fun showHint() {
        findViewById<View>(R.id.t_why).visibility = View.GONE
        findViewById<View>(R.id.t_verdict_icon).visibility = View.GONE
        findViewById<View>(R.id.t_verdict_row).background = null
        findViewById<TextView>(R.id.t_verdict).setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, 0))
        findViewById<TextView>(R.id.t_verdict).text =
            resources.getQuantityString(R.plurals.trace_hint, trace.strokeCount, trace.strokeCount)
    }

    private fun showVerdict(v: Int) {
        val (icon, color, text) = listOf(
            Triple(R.drawable.ic_check, R.color.trace_good, R.string.trace_good),
            Triple(R.drawable.ic_check, R.color.trace_medium, R.string.trace_medium),
            Triple(R.drawable.ic_close, R.color.trace_bad, R.string.trace_bad),
        )[v]
        findViewById<ImageView>(R.id.t_verdict_icon).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@TraceActivity, color))
            visibility = View.VISIBLE
        }
        findViewById<Button>(R.id.t_why).apply {
            visibility = if (trace.explanation() != null) View.VISIBLE else View.GONE
            setTextColor(ContextCompat.getColor(context, R.color.verdict_text))  // on the light verdict band
        }
        findViewById<TextView>(R.id.t_verdict).apply { setText(text); setTextColor(ContextCompat.getColor(context, R.color.verdict_text)) }
        // a light band in the verdict's color, the text in ink (light in both themes, so ink stays dark)
        findViewById<View>(R.id.t_verdict_row).background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = 12 * resources.displayMetrics.density
            setColor(ContextCompat.getColor(this@TraceActivity, listOf(R.color.verdict_good, R.color.verdict_medium, R.color.verdict_bad)[v]))
        }
    }
}
