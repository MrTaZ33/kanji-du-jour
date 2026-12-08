package com.kanjidujour.app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class HistoryActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val entries = DailyKanji.history(this).mapNotNull { h -> KanjiData.find(this, h.kanji)?.let { h to it } }
        findViewById<TextView>(R.id.empty).visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.count).text = getString(R.string.history_count, entries.map { it.second.k }.distinct().size)
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.FRENCH)

        val list = findViewById<ListView>(R.id.list)
        list.adapter = object : BaseAdapter() {
            override fun getCount() = entries.size
            override fun getItem(p: Int) = entries[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
                val v = convert ?: LayoutInflater.from(parent.context).inflate(R.layout.item_history, parent, false)
                val (h, k) = entries[p]
                v.findViewById<TextView>(R.id.h_kanji).text = k.k
                v.findViewById<TextView>(R.id.h_reading).text = "${k.mainKana} · ${k.mainRomaji}"
                v.findViewById<TextView>(R.id.h_meaning).text = k.meaningText
                v.findViewById<TextView>(R.id.h_date).text =
                    runCatching { LocalDate.parse(h.date).format(fmt) }.getOrDefault(h.date) + "  ·  N${k.level}"
                return v
            }
        }
        list.setOnItemClickListener { _, _, p, _ ->
            val view = layoutInflater.inflate(R.layout.kanji_detail, null)
            DetailBinder.bind(view, entries[p].second)
            MaterialAlertDialogBuilder(this).setView(view).setPositiveButton(R.string.ok, null).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish(); return true
    }
}
