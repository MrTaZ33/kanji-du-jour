package com.kanjidujour.app

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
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
            // each reading in kana, then all of them in romaji: にち、じつ  (nichi, jitsu)
            fun line(label: String, list: List<String>) = label + list.joinToString("、") +
                "  (" + list.joinToString(", ") { Kana.toRomaji(it) } + ")"
            if (k.on.isNotEmpty()) add(line("音 on : ", k.on))
            if (k.kun.isNotEmpty()) add(line("訓 kun : ", k.kun.map { it.replace(".", "-") }))
        }
        t(R.id.d_readings).text = readings.joinToString("\n")
        root.findViewById<View>(R.id.d_info_help).setOnClickListener { showPopup(it, ctx.getText(R.string.info_help)) }
        root.findViewById<View>(R.id.d_readings_info).setOnClickListener {
            showPopup(it, ctx.getText(R.string.readings_help))
        }
        val words = (listOf(listOf(k.exWord, k.exKana, k.exRomaji, k.exTr)) + k.more).filter { it[0].isNotEmpty() }
        root.findViewById<View>(R.id.d_example_row).visibility = if (words.isEmpty()) View.GONE else View.VISIBLE
        bindWords(root, words)
    }

    /** One line per word (word, kana, romaji); the info button opens their translations. */
    private fun bindWords(root: View, words: List<List<String>>) {
        val ex = root.findViewById<TextView>(R.id.d_example)
        ex.setTag(R.id.d_example, words)
        ex.text = words.joinToString("\n") { "${it[0]}   ${it[1]}   ${it[2]}" }
        root.findViewById<View>(R.id.d_words_info).apply {
            visibility = if (words.any { it.getOrElse(3) { "" }.isNotEmpty() }) View.VISIBLE else View.GONE
            setOnClickListener { showTranslations(it, words) }
        }
    }

    /** Translations of the example words, in bold word + muted kana + meaning blocks. */
    private fun showTranslations(anchor: View, words: List<List<String>>) {
        val ctx = anchor.context
        val muted = MaterialColors.getColor(anchor, com.google.android.material.R.attr.colorOnSurfaceVariant)
        val sb = SpannableStringBuilder()
        words.forEachIndexed { i, w ->
            val tr = w.getOrElse(3) { "" }.ifEmpty { return@forEachIndexed }
            if (sb.isNotEmpty()) sb.append("\n\n")
            val start = sb.length
            sb.append(w[0])
            sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val kana = sb.length
            sb.append("  ").append(w[1])
            sb.setSpan(ForegroundColorSpan(muted), kana, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append("\n").append(if (tr.startsWith("en:")) ctx.getString(R.string.word_en, tr.removePrefix("en:")) else tr)
        }
        showPopup(anchor, sb)
    }

    /** Small popup sized to its content, below the button (above when there is no room). */
    private fun showPopup(anchor: View, body: CharSequence) {
        val ctx = anchor.context
        val dp = ctx.resources.displayMetrics.density
        val content = TextView(ctx).apply {
            text = body
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
            setTextColor(MaterialColors.getColor(anchor, com.google.android.material.R.attr.colorOnSurface))
            setBackgroundResource(R.drawable.bg_popup)
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
            maxWidth = ctx.resources.displayMetrics.widthPixels - (48 * dp).toInt()
        }
        PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = 8 * dp
            showAsDropDown(anchor)
        }
    }

    /** Keeps only the first [n] words (short screens). */
    fun limitWords(root: View, n: Int) {
        @Suppress("UNCHECKED_CAST")
        val words = root.findViewById<TextView>(R.id.d_example).getTag(R.id.d_example) as? List<List<String>> ?: return
        bindWords(root, words.take(n))
    }
}
