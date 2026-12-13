package com.kanjidujour.app

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One exercise of assets/grammar.json (tools/build_grammar.py): "order", "particle" or "form". */
class GrammarCard(val lesson: Int, val o: JSONObject) : Card {
    override val id: String get() = o.getString("id")
    override val char: String get() = o.optString("jp", o.optString("verb"))
    val type: String get() = o.getString("t")
}

class GrammarLesson(val mark: String, val title: String, val sub: String, val rule: String,
                    val examples: List<JSONObject>, val cards: List<GrammarCard>)

object Grammar {
    @Volatile private var cache: Pair<List<String>, List<GrammarLesson>>? = null

    private fun data(ctx: Context) = cache ?: synchronized(this) {
        cache ?: JSONObject(ctx.assets.open("grammar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }).let { root ->
            fun JSONArray.objects() = List(length()) { getJSONObject(it) }
            val forms = root.getJSONArray("forms").let { a -> List(a.length()) { a.getString(it) } }
            forms to root.getJSONArray("lessons").objects().mapIndexed { n, l ->
                GrammarLesson(l.getString("mark"), l.getString("title"), l.getString("sub"), l.getString("rule"),
                    l.getJSONArray("examples").objects(), l.getJSONArray("cards").objects().map { GrammarCard(n, it) })
            }
        }.also { cache = it }
    }

    fun lessons(ctx: Context) = data(ctx).second
    /** Names of the -ます forms: présent, négatif, passé, passé négatif. */
    fun formNames(ctx: Context) = data(ctx).first

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lessons", Context.MODE_PRIVATE)
    fun done(ctx: Context, n: Int) = prefs(ctx).getBoolean("grammar_$n", false)
    fun setDone(ctx: Context, n: Int) = prefs(ctx).edit().putBoolean("grammar_$n", true).apply()

    /**
     * An "order" answer is right when it is the sentence, or the same groups in another order with the last one
     * (the verb, or です) still last: Japanese lets the phrases marked by a particle move.
     */
    fun orderRight(o: JSONObject, answer: List<Int>): Boolean {
        val tiles = o.getJSONArray("tiles").let { a -> List(a.length()) { a.getString(it) } }
        if (answer.joinToString("") { tiles[it] } == tiles.joinToString("")) return true
        val groups = o.getJSONArray("groups").let { a -> List(a.length()) { i -> a.getJSONArray(i).let { g -> List(g.length()) { g.getInt(it) } } } }
        val last = groups.last()
        if (answer.takeLast(last.size) != last) return false
        var rest = answer.dropLast(last.size)
        val left = groups.dropLast(1).toMutableList()
        while (rest.isNotEmpty()) {
            val g = left.firstOrNull { rest.take(it.size) == it } ?: return false
            left.remove(g)
            rest = rest.drop(g.size)
        }
        return left.isEmpty()
    }
}

/** Spaced review of the exercises of the lessons done. */
object GrammarSrs : Deck<GrammarCard>("grammar", "grammar_srs.json") {
    override fun enabledCards(ctx: Context) =
        Grammar.lessons(ctx).filterIndexed { n, _ -> Grammar.done(ctx, n) }.flatMap { it.cards }
}

/**
 * A grammar lesson (rule, examples to listen to, then 8 exercises) or, with [EXTRA_REVIEW], the review session.
 * Exercises: put the pieces of a sentence in order, pick the missing particle, pick a verb form.
 */
class GrammarActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_LESSON = "lesson"
        const val EXTRA_REVIEW = "review"
        private const val PER_LESSON = 8

        /** The grammar review row of the lessons screen, once a lesson is done. */
        fun addReviewRow(a: AppCompatActivity, list: LinearLayout) {
            val due = GrammarSrs.dueCards(a).size
            if (Grammar.lessons(a).indices.any { Grammar.done(a, it) }) list.row("復", a.getString(R.string.grammar_review),
                if (due > 0) a.resources.getQuantityString(R.plurals.grammar_due, due, due) else a.getString(R.string.grammar_review_sub)) {
                a.startActivity(Intent(a, GrammarActivity::class.java).putExtra(EXTRA_REVIEW, true))
            }
        }
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lessonIndex = -1
    private val session = mutableListOf<GrammarCard>()
    private val failed = mutableSetOf<String>()
    private var total = 0
    private var done = 0
    private var firstTry = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_page)
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS &&
                (tts?.setLanguage(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
        }
        if (intent.getBooleanExtra(EXTRA_REVIEW, false)) {
            supportActionBar?.setTitle(R.string.grammar_review)
            start(GrammarSrs.buildSession(this))
        } else {
            lessonIndex = intent.getIntExtra(EXTRA_LESSON, 0)
            showLesson()
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val full get() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun say(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "grammar")
    }

    private fun clear(): LinearLayout = page().apply {
        removeAllViews()
        findViewById<ScrollView>(R.id.page_scroll)?.scrollTo(0, 0)
    }

    private fun makeButton(text: String, outlined: Boolean = false, onClick: () -> Unit) =
        MaterialButton(this, null, if (outlined) com.google.android.material.R.attr.materialButtonOutlinedStyle
            else com.google.android.material.R.attr.materialButtonStyle).apply {
            this.text = text
            minimumHeight = dp(56)
            setOnClickListener { onClick() }
        }

    private fun LinearLayout.button(text: String, outlined: Boolean = false, onClick: () -> Unit) =
        makeButton(text, outlined, onClick).also { addView(it, LinearLayout.LayoutParams(full).apply { topMargin = dp(12) }) }

    /** A sentence block: Japanese (tap to hear), reading, romaji when on, French. */
    private fun LinearLayout.sentence(o: JSONObject) {
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, 0)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(context).apply {
                    text = o.getString("jp")
                    setTextAppearance(R.style.Text_Kana)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(MaterialButton(context, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
                    setIconResource(R.drawable.ic_volume_up)
                    contentDescription = getString(R.string.quiz_listen)
                    setOnClickListener { say(o.getString("jp")) }
                }, LinearLayout.LayoutParams(dp(48), dp(48)))
            })
            val kana = o.getString("kana")
            addView(TextView(context).apply {
                text = kana + if (Settings.showRomaji(context)) "\n" + Kana.toRomaji(kana) else ""
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
                setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
            })
            addView(TextView(context).apply {
                text = o.getString("fr")
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
            })
        })
    }

    // ---------------------------------------------------------------- lesson
    private fun showLesson() {
        val l = Grammar.lessons(this)[lessonIndex]
        supportActionBar?.title = l.title
        Path.markRead(this, "grammar_$lessonIndex")
        clear().apply {
            para(l.rule, topDp = 16)
            section(getString(R.string.grammar_examples))
            l.examples.forEach { sentence(it) }
            section(getString(R.string.grammar_practice))
            para(getString(R.string.grammar_practice_intro, PER_LESSON))
            addWithNext(this, "grammar_$lessonIndex", makeButton(getString(R.string.grammar_start_short)) {
                // a mix of each kind; the rest comes back in the reviews
                val kinds = l.cards.groupBy { it.type }.values.map { it.shuffled() }
                val pick = (0 until PER_LESSON).mapNotNull { i -> kinds[i % kinds.size].getOrNull(i / kinds.size) }
                start(pick.shuffled())
            })
        }
    }

    // ---------------------------------------------------------------- exercises
    private fun start(cards: List<GrammarCard>) {
        session.clear()
        session.addAll(cards)
        failed.clear()
        total = cards.size
        done = 0
        firstTry = 0
        if (cards.isEmpty()) { showEnd(); return }
        showCard()
    }

    private fun showCard() {
        val card = session.firstOrNull() ?: run { showEnd(); return }
        clear().apply {
            para(getString(R.string.grammar_count, done + 1, total), topDp = 16)
                .setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
            when (card.type) {
                "order" -> showOrder(this, card)
                "particle" -> showParticle(this, card)
                else -> showForm(this, card)
            }
        }
    }

    private fun LinearLayout.instruction(res: Int) = para(getString(res), topDp = 4)
        .apply { setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge) }

    private fun showOrder(list: LinearLayout, card: GrammarCard) = list.apply {
        val o = card.o
        instruction(R.string.grammar_order)
        para("« ${o.getString("fr")} »")
        val tiles = o.getJSONArray("tiles").let { a -> List(a.length()) { a.getString(it) } }
        val answer = mutableListOf<Int>()
        val box = TextView(context).apply {
            setTextAppearance(R.style.Text_Kana)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            minHeight = dp(72)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setBackgroundResource(R.drawable.bg_answer)
        }
        addView(box, LinearLayout.LayoutParams(full).apply { topMargin = dp(16) })
        val chips = ChipGroup(context)
        lateinit var undo: MaterialButton
        fun refresh() {
            box.text = answer.joinToString("") { tiles[it] }
            undo.isEnabled = answer.isNotEmpty()
        }
        // shuffled, but never already in order
        val shown = tiles.indices.shuffled().let { if (it == tiles.indices.toList() && tiles.size > 1) it.reversed() else it }
        shown.forEach { i ->
            chips.addView(Chip(context).apply {
                text = tiles[i]
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setOnClickListener {
                    answer += i
                    visibility = View.GONE
                    refresh()
                    if (answer.size == tiles.size) {
                        undo.isEnabled = false
                        box.text = box.text.toString() + o.getString("punct")
                        result(card, Grammar.orderRight(o, answer))
                    }
                }
            })
        }
        addView(chips, LinearLayout.LayoutParams(full).apply { topMargin = dp(12) })
        undo = button(getString(R.string.grammar_undo), outlined = true) {
            val i = answer.removeLastOrNull() ?: return@button
            (0 until chips.childCount).map { chips.getChildAt(it) as Chip }.first { it.text.toString() == tiles[i] && it.visibility == View.GONE }
                .visibility = View.VISIBLE
            refresh()
        }
        refresh()
    }

    /** Choice buttons; the pick colors the right one green and a wrong pick red, then shows the result. */
    private fun LinearLayout.choices(card: GrammarCard, options: List<String>, right: String, big: Boolean) {
        val buttons = options.map { opt ->
            MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = opt
                setTextAppearance(R.style.Text_Kana)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) 32f else 22f)
                minimumHeight = dp(if (big) 80 else 64)
            }
        }
        buttons.forEach { b ->
            b.setOnClickListener {
                buttons.forEach { o ->
                    o.isEnabled = false
                    val color = when {
                        o.text.toString() == right -> R.color.grade_good
                        o === b -> R.color.grade_again
                        else -> return@forEach
                    }
                    o.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, color))
                    o.setTextColor(0xFFFFFFFF.toInt())
                }
                result(card, b.text.toString() == right)
            }
        }
        if (big) addView(LinearLayout(context).apply {
            buttons.forEachIndexed { i, b ->
                addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = dp(8) })
            }
        }, LinearLayout.LayoutParams(full).apply { topMargin = dp(16) })
        else buttons.forEach { addView(it, LinearLayout.LayoutParams(full).apply { topMargin = dp(8) }) }
    }

    private fun showParticle(list: LinearLayout, card: GrammarCard) = list.apply {
        val o = card.o
        instruction(R.string.grammar_particle)
        addView(TextView(context).apply {
            text = o.getString("before") + "＿＿" + o.getString("after")
            setTextAppearance(R.style.Text_Kana)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setPadding(0, dp(16), 0, 0)
        })
        para("« ${o.getString("fr")} »")
        val opts = o.getJSONArray("opts").let { a -> List(a.length()) { a.getString(it) } } + o.getString("ans")
        choices(card, opts.shuffled(), o.getString("ans"), big = true)
    }

    private fun showForm(list: LinearLayout, card: GrammarCard) = list.apply {
        val o = card.o
        val forms = o.getJSONArray("forms").let { a -> List(a.length()) { a.getJSONArray(it).getString(0) } }
        val target = o.getInt("target")
        instruction(R.string.grammar_form)
        addView(TextView(context).apply {
            text = forms[0]
            setTextAppearance(R.style.Text_Kana)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
            setPadding(0, dp(16), 0, 0)
        })
        para(o.getJSONArray("forms").getJSONArray(0).getString(1) + "  ·  " + o.getString("fr"), topDp = 0)
        para(getString(R.string.grammar_form_target, Grammar.formNames(context)[target]), topDp = 16)
            .apply { setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium) }
        choices(card, forms.shuffled(), forms[target], big = false)
    }

    /** Grades the card (first answer only), shows the full sentence and "Suivant". */
    private fun result(card: GrammarCard, right: Boolean) {
        val first = card.id !in failed
        if (first) GrammarSrs.answer(this, card.id, if (right) Grade.GOOD else Grade.AGAIN)
        session.removeAt(0)
        if (right) {
            done++
            if (first) firstTry++
        } else if (first) {
            failed += card.id
            session += card  // once more at the end
        }
        page().apply {
            para(getString(if (right) R.string.grammar_right else R.string.grammar_wrong), topDp = 16).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
                setTextColor(ContextCompat.getColor(context, if (right) R.color.trace_good else R.color.trace_bad))
                announceForAccessibility(text)
            }
            if (card.type == "form") {
                val f = card.o.getJSONArray("forms").getJSONArray(card.o.getInt("target"))
                para("${f.getString(0)}（${f.getString(1)}）")
                say(f.getString(0))
            } else {
                sentence(card.o)
                say(card.o.getString("jp"))
            }
            button(getString(R.string.quiz_next)) { showCard() }
        }
        findViewById<ScrollView>(R.id.page_scroll)?.post { findViewById<ScrollView>(R.id.page_scroll)?.fullScroll(View.FOCUS_DOWN) }
    }

    private fun showEnd() {
        if (lessonIndex >= 0) Grammar.setDone(this, lessonIndex)
        clear().apply {
            para(getString(R.string.grammar_end, firstTry, total), topDp = 24)
                .setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall)
            para(getString(if (total == 0) R.string.grammar_nothing else if (lessonIndex >= 0) R.string.grammar_end_lesson else R.string.grammar_end_review))
            if (lessonIndex >= 0) addWithNext(this, "grammar_$lessonIndex", makeButton(getString(R.string.grammar_back_short)) { finish() })
            else button(getString(R.string.grammar_back)) { finish() }
        }
    }
}
