package com.kanjidujour.app

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.TextView
import com.google.android.material.color.MaterialColors

/** Fills the views of layout/kanji_detail.xml. */
object DetailBinder {
    /**
     * "見る · 訓 みる": a small 音 / 訓 tag, then the reading with the kanji's part in bold vermillion
     * and the okurigana (the kana written after the kanji) muted, in the word and in its reading.
     */
    private fun mainReading(v: TextView, k: Kanji): CharSequence {
        val accent = MaterialColors.getColor(v, androidx.appcompat.R.attr.colorPrimary)
        val muted = MaterialColors.getColor(v, com.google.android.material.R.attr.colorOnSurfaceVariant)
        val oku = k.mainWord.removePrefix(k.k).takeIf { k.mainWord.startsWith(k.k) && k.mainKana.endsWith(it) } ?: ""
        return SpannableStringBuilder().apply {
            fun add(text: String, vararg spans: Any) {
                val start = length
                append(text)
                spans.forEach { setSpan(it, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            }
            if (k.mainWord != k.k) {
                add(k.k)
                add(oku, ForegroundColorSpan(muted))
                add(" · ")
            }
            add(if (k.mainKana in k.on) "音" else "訓", ForegroundColorSpan(accent), RelativeSizeSpan(0.6f), StyleSpan(Typeface.BOLD))
            add(" ")
            add(k.mainKana.dropLast(oku.length), ForegroundColorSpan(accent), StyleSpan(Typeface.BOLD))
            add(oku, ForegroundColorSpan(muted))
        }
    }

    fun bind(root: View, k: Kanji) {
        fun t(id: Int) = root.findViewById<TextView>(id)
        t(R.id.d_kanji).text = k.k
        t(R.id.d_stamp).apply {
            text = root.context.getString(R.string.stamp_fmt, k.level)
            contentDescription = root.context.getString(R.string.stamp_desc, k.level)
        }
        t(R.id.d_kana).text = mainReading(t(R.id.d_kana), k)
        val romaji = Settings.showRomaji(root.context)
        t(R.id.d_romaji).apply { text = k.mainRomaji; visibility = if (romaji) View.VISIBLE else View.GONE }
        t(R.id.d_meaning).text = k.meaningText
        val ctx = root.context
        // "4 traits · clé 氵 eau · famille 青 せい": the radical and the family open their kanji
        val activity = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<androidx.appcompat.app.AppCompatActivity>().firstOrNull()
        t(R.id.d_info).apply {
            text = SpannableStringBuilder(ctx.getString(R.string.info_fmt, k.strokes)).apply {
                fun link(label: String, open: (androidx.appcompat.app.AppCompatActivity) -> Unit) {
                    append(" · ")
                    val start = length
                    append(label)
                    if (activity != null) setSpan(object : android.text.style.ClickableSpan() {
                        override fun onClick(widget: View) = open(activity)
                    }, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (k.radical.isNotEmpty()) link(ctx.getString(R.string.radical_fmt, k.radicalForm, k.radicalFr)) {
                    Groups.showRadical(it, Groups.radicalOf(it, k))
                }
                Groups.familiesOf(ctx, k).firstOrNull()?.let { g ->
                    link(ctx.getString(R.string.family_fmt, g.form, g.label)) { Groups.showFamily(it, g) }
                }
            }
            movementMethod = android.text.method.LinkMovementMethod.getInstance()
        }
        (t(R.id.d_info).parent as View).visibility = View.VISIBLE
        root.setTag(R.id.d_readings, k)
        bindReadings(root, k, Int.MAX_VALUE, Int.MAX_VALUE, romaji)
        root.findViewById<View>(R.id.d_info_help).setOnClickListener { showPopup(it, ctx.getText(R.string.info_help)) }
        root.findViewById<View>(R.id.d_readings_info).setOnClickListener {
            showPopup(it, ctx.getText(R.string.readings_help))
        }
        val words = (listOf(listOf(k.exWord, k.exKana, k.exRomaji, k.exTr)) + k.more).filter { it[0].isNotEmpty() }
        root.findViewById<View>(R.id.d_example_row).visibility = if (words.isEmpty()) View.GONE else View.VISIBLE
        bindWords(root, words)
    }

    /**
     * The on and kun readings, the main reading first, at most [maxOn] / [maxKun] of each ("… +14" after);
     * cut, the line opens the full list in a popup.
     */
    private fun bindReadings(root: View, k: Kanji, maxOn: Int, maxKun: Int, romaji: Boolean) {
        // each reading in kana, then all of them in romaji: にち、じつ  (nichi, jitsu)
        // the kanji's own part in bold ink, the kana after the dot (okurigana) left muted
        val ink = MaterialColors.getColor(root, com.google.android.material.R.attr.colorOnSurface)
        fun line(label: String, all: List<String>, max: Int, romaji: Boolean) = SpannableStringBuilder(label).apply {
            val list = all.sortedBy { if (it.replace(".", "").trim('-') == k.mainKana) 0 else 1 }.take(max)
            list.forEachIndexed { i, r ->
                if (i > 0) append("、")
                val shown = r.replace(".", "-")  // た.べる -> た-べる
                val own = r.substringBefore(".").trim('-')
                val start = length + shown.indexOf(own)
                append(shown)
                setSpan(StyleSpan(Typeface.BOLD), start, start + own.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(ink), start, start + own.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                LongVowelActivity.underlineLong(this, start, own)  // こ_う_: the vowel is long
            }
            if (romaji) append("  (" + list.joinToString(", ") { Kana.toRomaji(it.replace(".", "-")) } + ")")
            if (all.size > list.size) append("  … +${all.size - list.size}")
        }
        fun text(maxOn: Int, maxKun: Int, romaji: Boolean) = SpannableStringBuilder().apply {
            if (k.on.isNotEmpty()) append(line("音 on : ", k.on, maxOn, romaji))
            if (k.kun.isNotEmpty()) { if (isNotEmpty()) append("\n"); append(line("訓 kun : ", k.kun, maxKun, romaji)) }
        }
        root.findViewById<TextView>(R.id.d_readings).apply {
            text = text(maxOn, maxKun, romaji)
            val cut = k.on.size > maxOn || k.kun.size > maxKun
            if (cut) setOnClickListener { showPopup(it, text(Int.MAX_VALUE, Int.MAX_VALUE, Settings.showRomaji(context))) }
            else setOnClickListener(null)
            isClickable = cut
            contentDescription = if (cut) context.getString(R.string.readings_all) else null
        }
    }

    /** Home screen: fewer readings (and without romaji) so the kanji keeps its room; no effect before [bind]. */
    fun limitReadings(root: View, maxOn: Int, maxKun: Int, romaji: Boolean = Settings.showRomaji(root.context)) {
        val k = root.getTag(R.id.d_readings) as? Kanji ?: return
        bindReadings(root, k, maxOn, maxKun, romaji)
    }

    /** Home screen, last resort: hides the strokes / key / family row. */
    fun hideInfo(root: View) { (root.findViewById<View>(R.id.d_info).parent as View).visibility = View.GONE }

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
    fun showPopup(anchor: View, body: CharSequence) {
        val ctx = anchor.context
        val dp = ctx.resources.displayMetrics.density
        val content = TextView(ctx).apply {
            text = body
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
            setTextColor(MaterialColors.getColor(anchor, com.google.android.material.R.attr.colorOnSurface))
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
            maxWidth = ctx.resources.displayMetrics.widthPixels - (48 * dp).toInt()
        }
        // scrolls when a long explanation is taller than the room left on screen
        val scroll = android.widget.ScrollView(ctx).apply {
            setBackgroundResource(R.drawable.bg_popup)
            addView(content)
            clipToOutline = true  // scrolled text stays inside the rounded bubble
        }
        PopupWindow(scroll, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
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
