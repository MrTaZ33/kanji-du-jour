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
        t(R.id.d_info).text = root.context.getString(R.string.info_fmt, k.level, k.strokes)
        val readings = buildList {
            if (k.on.isNotEmpty()) add("音 on : " + k.on.joinToString("、"))
            if (k.kun.isNotEmpty()) add("訓 kun : " + k.kun.joinToString("、") { it.replace(".", "-") })
        }
        t(R.id.d_readings).text = readings.joinToString("\n")
        val ex = t(R.id.d_example)
        if (k.exWord.isNotEmpty()) {
            ex.visibility = View.VISIBLE
            ex.text = "${k.exWord}   ${k.exKana}   ${k.exRomaji}"
        } else ex.visibility = View.GONE
    }
}
