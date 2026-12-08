package com.kanjidujour.app

import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
import android.view.View
import android.widget.TextView
import com.google.android.material.color.MaterialColors

/** Fills the views of layout/kanji_detail.xml. */
object DetailBinder {
    fun bind(root: View, k: Kanji) {
        fun t(id: Int) = root.findViewById<TextView>(id)
        t(R.id.d_kanji).text = k.k
        t(R.id.d_kana).text = if (k.mainWord != k.k) "${k.mainWord} · ${k.mainKana}" else k.mainKana
        t(R.id.d_romaji).text = k.mainRomaji
        t(R.id.d_meaning).text = k.meaningText
        val ctx = root.context
        t(R.id.d_info).text = buildList {
            add(ctx.getString(R.string.info_fmt, k.level, k.strokes))
            if (k.radical.isNotEmpty()) add(ctx.getString(R.string.radical_fmt, k.radical, k.radicalFr))
        }.joinToString(" · ")
        fun ordinal(n: Int, fem: Boolean) = if (n == 1) (if (fem) "1re" else "1er") else "${n}e"
        val extra = buildList {
            when (k.grade) {
                in 1..6 -> add(ctx.getString(R.string.grade_primary, ordinal(k.grade, true)))
                8 -> add(ctx.getString(R.string.grade_secondary))
                9, 10 -> add(ctx.getString(R.string.grade_names))
            }
            if (k.freq < 9999) add(ctx.getString(R.string.freq_fmt, ordinal(k.freq, false)))
        }
        t(R.id.d_extra).apply {
            text = extra.joinToString(" · ")
            visibility = if (extra.isEmpty()) View.GONE else View.VISIBLE
        }
        val readings = buildList {
            if (k.on.isNotEmpty()) add("音 on : " + k.on.joinToString("、"))
            if (k.kun.isNotEmpty()) add("訓 kun : " + k.kun.joinToString("、") { it.replace(".", "-") })
        }
        t(R.id.d_readings).text = readings.joinToString("\n")
        val ex = t(R.id.d_example)
        val words = (listOf(listOf(k.exWord, k.exKana, k.exRomaji, k.exTr)) + k.more).filter { it[0].isNotEmpty() }
        ex.visibility = if (words.isEmpty()) View.GONE else View.VISIBLE
        bindWords(ex, words)
    }

    /**
     * One line per word: word, kana, romaji. Tapping an underlined word shows its
     * translation in place of the romaji; tapping again brings the romaji back.
     */
    private fun bindWords(tv: TextView, words: List<List<String>>) {
        tv.setTag(R.id.d_example, words)
        val shown = mutableSetOf<Int>()
        val accent = MaterialColors.getColor(tv, androidx.appcompat.R.attr.colorPrimary)
        fun render() {
            val sb = SpannableStringBuilder()
            words.forEachIndexed { i, w ->
                if (i > 0) sb.append("\n")
                val start = sb.length
                val tr = w.getOrElse(3) { "" }
                sb.append(w[0])
                if (tr.isNotEmpty()) sb.setSpan(UnderlineSpan(), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.append("   ").append(w[1]).append("   ")
                if (i in shown) {
                    val from = sb.length
                    sb.append(if (tr.startsWith("en:")) tv.context.getString(R.string.word_en, tr.removePrefix("en:")) else tr)
                    sb.setSpan(ForegroundColorSpan(accent), from, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else sb.append(w[2])
                if (tr.isNotEmpty()) sb.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        if (!shown.remove(i)) shown += i
                        render()
                    }
                    override fun updateDrawState(ds: TextPaint) {}  // keep the text color, the word is underlined
                }, start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            tv.text = sb
        }
        tv.movementMethod = LinkMovementMethod.getInstance()
        tv.highlightColor = Color.TRANSPARENT
        render()
    }

    /** Keeps only the first [n] words (short screens). */
    fun limitWords(tv: TextView, n: Int) {
        @Suppress("UNCHECKED_CAST")
        val words = tv.getTag(R.id.d_example) as? List<List<String>> ?: return
        bindWords(tv, words.take(n))
    }
}
