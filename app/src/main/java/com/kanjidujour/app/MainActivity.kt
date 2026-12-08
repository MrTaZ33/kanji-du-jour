package com.kanjidujour.app

import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.TextViewCompat
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlin.concurrent.thread

/** Today: the kanji of the day, level progress, quiz and history. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_main, showUp = false)
        // The kanji takes the height left in the card, so the card never scrolls.
        findViewById<TextView>(R.id.d_kanji).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            gravity = Gravity.CENTER
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 48, 160, 2, TypedValue.COMPLEX_UNIT_SP)
        }
        findViewById<Button>(R.id.btn_quiz).setOnClickListener { startActivity(Intent(this, QuizActivity::class.java)) }
        findViewById<Button>(R.id.btn_history).setOnClickListener { startActivity(Intent(this, HistoryActivity::class.java)) }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.action_settings) return super.onOptionsItemSelected(item)
        startActivity(Intent(this, SettingsActivity::class.java))
        return true
    }

    override fun onResume() {
        super.onResume()
        thread {
            val k = DailyKanji.today(this)
            val lvl = DailyKanji.level(this)
            val total = KanjiData.byLevel(this, lvl).size
            val pos = DailyKanji.position(this, lvl).let { if (it == 0) total else it }
            val todo = Srs.dueCards(this).size + Srs.newCards(this).size
            runOnUiThread {
                DetailBinder.bind(findViewById(R.id.detail), k)
                findViewById<TextView>(R.id.progress).text = getString(R.string.progress_fmt, lvl, pos, total)
                findViewById<LinearProgressIndicator>(R.id.progress_bar).apply { max = total; progress = pos }
                findViewById<Button>(R.id.btn_quiz).text =
                    if (todo > 0) getString(R.string.quiz_open_due, todo) else getString(R.string.quiz_open)
            }
        }
        Updater.refreshAll(this)
    }
}
