package com.kanjidujour.app

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Menu
import android.view.MenuItem
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnLayout
import androidx.core.view.doOnNextLayout
import androidx.core.widget.TextViewCompat
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.util.Locale
import kotlin.concurrent.thread

/** Today: the kanji of the day, level progress, quiz and history. */
class MainActivity : AppCompatActivity() {

    private var tts: TextToSpeech? = null
    private var today: Kanji? = null
    private var todayStrokes: Strokes? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_main, showUp = false)
        // The header (kanji + reading) takes the height left in the card, so the card never scrolls;
        // the kanji fills its half of the header.
        findViewById<View>(R.id.d_header).layoutParams =
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        findViewById<TextView>(R.id.d_kanji).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.2f)
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 24, 240, 2, TypedValue.COMPLEX_UNIT_SP)
        }
        val pad = (16 * resources.displayMetrics.density).toInt()
        findViewById<View>(R.id.detail).apply { setPadding(paddingLeft, pad, paddingRight, pad) }
        val speak = findViewById<View>(R.id.d_speak)
        tts = TextToSpeech(this) { status ->
            val ok = status == TextToSpeech.SUCCESS &&
                (tts?.setLanguage(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
            speak.visibility = if (ok) View.VISIBLE else View.GONE
        }
        speak.setOnClickListener {
            today?.let { tts?.speak(it.mainKana, TextToSpeech.QUEUE_FLUSH, null, "kanji") }
        }
        findViewById<View>(R.id.d_strokes).setOnClickListener {
            val k = today ?: return@setOnClickListener
            todayStrokes?.let { showStrokes(k, it) }
        }
        findViewById<Button>(R.id.btn_quiz).setOnClickListener { startActivity(Intent(this, QuizActivity::class.java)) }
        findViewById<Button>(R.id.btn_kanji_quiz).setOnClickListener {
            startActivity(Intent(this, QuizActivity::class.java).putExtra(QuizActivity.EXTRA_KANJI, true))
        }
    }

    /**
     * Flame and streak count over a quiz button: full color once today's session is done,
     * faded until then. [onFilled] is for the vermillion button, where the flame is white.
     */
    private fun showStreak(badge: Int, flame: Int, count: Int, streak: Pair<Int, Boolean>, onFilled: Boolean, visible: Boolean) {
        findViewById<View>(badge).visibility = if (visible) View.VISIBLE else View.GONE
        val color = MaterialColors.getColor(
            this, if (onFilled) com.google.android.material.R.attr.colorOnPrimary else androidx.appcompat.R.attr.colorPrimary, 0
        )
        findViewById<View>(badge).alpha = if (streak.second) 1f else 0.5f
        findViewById<ImageView>(flame).imageTintList = ColorStateList.valueOf(color)
        findViewById<TextView>(count).apply { text = streak.first.toString(); setTextColor(color) }
    }

    /** On a short screen or a large font, drop the least useful lines until the kanji gets 72 dp. */
    private fun fitCard() {
        val kanji = findViewById<TextView>(R.id.d_kanji)
        val minHeight = 72 * resources.displayMetrics.density
        val steps = listOf<() -> Unit>(
            { DetailBinder.limitWords(findViewById(R.id.detail), 1) },
            { findViewById<View>(R.id.d_extra).visibility = View.GONE },
        )
        fun step(i: Int) {
            if (i < steps.size && kanji.height < minHeight) { steps[i](); kanji.doOnNextLayout { step(i + 1) } }
        }
        kanji.doOnLayout { step(0) }
    }

    /** Dialog where the kanji draws itself stroke by stroke; "Rejouer" starts it again. */
    private fun showStrokes(k: Kanji, s: Strokes) {
        val size = (280 * resources.displayMetrics.density).toInt()
        val view = StrokeOrderView(this).apply { setStrokes(s) }
        val frame = FrameLayout(this).apply {
            setPadding(0, size / 12, 0, 0)
            addView(view, FrameLayout.LayoutParams(size, size, Gravity.CENTER_HORIZONTAL))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.strokes_title, k.k, s.paths.size))
            .setView(frame)
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.strokes_replay, null)
            .show()
            .getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { view.play() }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val target = when (item.itemId) {
            R.id.action_settings -> SettingsActivity::class.java
            R.id.action_history -> HistoryActivity::class.java
            else -> return super.onOptionsItemSelected(item)
        }
        startActivity(Intent(this, target))
        return true
    }

    override fun onResume() {
        super.onResume()
        thread {
            val k = DailyKanji.today(this)
            val lvl = k.level
            val total = KanjiData.byLevel(this, lvl).size
            val pos = DailyKanji.position(this, lvl).let { if (it == 0) total else it }
            val todo = Srs.todayCount(this)
            val kanaStreak = Srs.streak(this) to Srs.studiedToday(this)
            val kanjiStreak = KanjiSrs.streak(this) to KanjiSrs.studiedToday(this)
            val kanjiTodo = KanjiSrs.todayCount(this)
            val strokes = Strokes.load(this, k.k)
            val kanjiSeen = KanjiSrs.seenCount(this)
            val kanjiUnlockAt = KanjiSrs.unlockAt(this)
            runOnUiThread {
                DetailBinder.bind(findViewById(R.id.detail), k)
                fitCard()
                findViewById<TextView>(R.id.progress).text = getString(R.string.progress_fmt, lvl, pos, total)
                findViewById<LinearProgressIndicator>(R.id.progress_bar).apply { max = total; progress = pos }
                findViewById<Button>(R.id.btn_quiz).text =
                    if (todo > 0) getString(R.string.quiz_open_due, todo) else getString(R.string.quiz_open)
                findViewById<Button>(R.id.btn_kanji_quiz).text = when {
                    kanjiSeen < kanjiUnlockAt -> getString(R.string.kanji_quiz_open_locked, kanjiSeen, kanjiUnlockAt)
                    kanjiTodo > 0 -> getString(R.string.kanji_quiz_open_due, kanjiTodo)
                    else -> getString(R.string.kanji_quiz_open)
                }
                today = k
                showStreak(R.id.quiz_streak, R.id.quiz_flame, R.id.quiz_count, kanaStreak, onFilled = true, visible = true)
                showStreak(R.id.kquiz_streak, R.id.kquiz_flame, R.id.kquiz_count, kanjiStreak, onFilled = false,
                    visible = kanjiSeen >= kanjiUnlockAt)
                todayStrokes = strokes
                findViewById<View>(R.id.d_strokes).visibility = if (strokes != null) View.VISIBLE else View.GONE
            }
        }
        Updater.refreshAll(this)
    }
}
