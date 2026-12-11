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
        t(R.id.d_stamp).apply {
            text = root.context.getString(R.string.stamp_fmt, k.level)
            contentDescription = root.context.getString(R.string.stamp_desc, k.level)
        }
        // 音 or 訓 before the main reading: which kind of reading it is
        val kind = if (k.mainKana in k.on) "音 " else "訓 "
        t(R.id.d_kana).text = if (k.mainWord != k.k) "${k.mainWord} · $kind${k.mainKana}" else kind + k.mainKana
        val romaji = Settings.showRomaji(root.context)
        t(R.id.d_romaji).apply { text = k.mainRomaji; visibility = if (romaji) View.VISIBLE else View.GONE }
        t(R.id.d_meaning).text = k.meaningText
        val ctx = root.context
        t(R.id.d_info).text = buildList {
            add(ctx.getString(R.string.info_fmt, k.strokes))
            if (k.radical.isNotEmpty()) add(ctx.getString(R.string.radical_fmt, k.radical, k.radicalFr))
        }.joinToString(" · ")
        val readings = buildList {
            // each reading in kana, then all of them in romaji: にち、じつ  (nichi, jitsu)
            fun line(label: String, list: List<String>) = label + list.joinToString("、") +
                if (romaji) "  (" + list.joinToString(", ") { Kana.toRomaji(it) } + ")" else ""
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
        val romaji = Settings.showRomaji(root.context)
        ex.text = words.joinToString("\n") { if (romaji) "${it[0]}   ${it[1]}   ${it[2]}" else "${it[0]}   ${it[1]}" }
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
