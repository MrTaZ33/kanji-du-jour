package com.kanjidujour.app

import android.view.View
import android.widget.TextView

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
        val words = (listOf(listOf(k.exWord, k.exKana, k.exRomaji)) + k.more).filter { it[0].isNotEmpty() }
        ex.visibility = if (words.isEmpty()) View.GONE else View.VISIBLE
        ex.text = words.joinToString("\n") { (w, kana, r) -> "$w   $kana   $r" }
    }
}
