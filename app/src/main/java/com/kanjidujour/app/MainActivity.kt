package com.kanjidujour.app

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.Menu
import android.view.MenuItem
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnPreDraw
import androidx.core.widget.TextViewCompat
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlin.concurrent.thread

/** Today: the kanji of the day, level progress, quiz and history. */
class MainActivity : AppCompatActivity() {

    private lateinit var card: KanjiCard
    private var fontAtCreate = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_main, showUp = false)
        supportActionBar?.setDisplayShowTitleEnabled(false)  // the 毎日 seal stands in for the title
        findViewById<TextView>(R.id.version).text = "v" + packageManager.getPackageInfo(packageName, 0).versionName
        fontAtCreate = Settings.jpFont(this)
        // The header (kanji + reading) takes the height left in the card, so the card never scrolls;
        // the kanji's 田字格 square fills that height, up to half the width.
        val header = findViewById<View>(R.id.d_header)
        header.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        val box = findViewById<View>(R.id.d_kanji_box)
        header.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val side = minOf(header.height, header.width / 2)
            if (side > 0 && box.layoutParams.width != side) box.post { box.layoutParams = box.layoutParams.apply { width = side; height = side } }
        }
        findViewById<TextView>(R.id.d_kanji).apply {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 24, 240, 2, TypedValue.COMPLEX_UNIT_SP)
        }
        val pad = (16 * resources.displayMetrics.density).toInt()
        findViewById<View>(R.id.detail).apply { setPadding(0, pad, 0, pad) }  // on the paper: the page margin is enough
        card = KanjiCard(this, findViewById(R.id.card))
        findViewById<Button>(R.id.btn_trace).setOnClickListener { startActivity(Intent(this, TraceActivity::class.java)) }
        findViewById<Button>(R.id.btn_lessons).setOnClickListener { startActivity(Intent(this, LessonsActivity::class.java)) }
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

    /**
     * The home card never scrolls: at most 2 on and 3 kun readings (the full list one tap away), then,
     * on a short screen or a large font, the least useful lines go until the header gets 120 dp.
     */
    private fun fitCard() {
        val detail = findViewById<View>(R.id.detail)
        // room for the kanji and, next to it, the reading, the meaning and the two buttons
        val minHeight = 120 * resources.displayMetrics.density
        DetailBinder.limitReadings(detail, 2, 3)
        val steps = listOf<() -> Unit>(
            { DetailBinder.limitWords(detail, 1) },
            { DetailBinder.limitReadings(detail, 2, 3, romaji = false) },
            { DetailBinder.limitReadings(detail, 1, 1, romaji = false) },
            { DetailBinder.hideInfo(detail) },
        )
        // the header gets the height left over: the kanji square's side (the box follows a frame later)
        val header = findViewById<View>(R.id.d_header)
        fun step(i: Int) {
            if (i < steps.size && header.height < minHeight) { steps[i](); header.doOnPreDraw { step(i + 1) } }
        }
        header.doOnPreDraw { step(0) }
    }

    override fun onDestroy() {
        card.close()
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
        if (Settings.jpFont(this) != fontAtCreate) { recreate(); return }  // font changed in the settings
        refreshHome()
    }

    private fun refreshHome() {
        thread {
            val k = DailyKanji.today(this)
            val lvl = k.level
            val total = KanjiData.byLevel(this, lvl).size
            val pos = DailyKanji.position(this, lvl).let { if (it == 0) total else it }
            val kanaState = quizState(Srs)
            val kanjiState = quizState(KanjiSrs)
            val kanaStreak = Srs.streak(this) to Srs.studiedToday(this)
            val kanjiStreak = KanjiSrs.streak(this) to KanjiSrs.studiedToday(this)
            val kanjiSeen = KanjiSrs.seenCount(this)
            val kanjiUnlockAt = KanjiSrs.UNLOCK_AT
            val next = Path.next(this)
            runOnUiThread {
                findViewById<Button>(R.id.btn_next).apply {
                    visibility = if (next == null) View.GONE else View.VISIBLE
                    text = next?.first
                    setOnClickListener { next?.second?.invoke() }
                }
                card.bind(k)
                fitCard()
                findViewById<TextView>(R.id.progress).text = getString(R.string.progress_level, lvl)
                findViewById<TextView>(R.id.progress_count).text = getString(R.string.progress_count, pos, total)
                findViewById<View>(R.id.progress_row).contentDescription = getString(R.string.progress_fmt, lvl, pos, total)
                findViewById<LinearProgressIndicator>(R.id.progress_bar).apply { max = total; progress = pos }
                quizButton(R.id.btn_quiz, getString(R.string.quiz_open), kanaState.first,
                    getString(R.string.quiz_open) + ", " + kanaState.second)
                if (kanjiSeen < kanjiUnlockAt) quizButton(R.id.btn_kanji_quiz, getString(R.string.kanji_quiz_open),
                    getString(R.string.home_locked, kanjiSeen, kanjiUnlockAt), getString(R.string.kanji_quiz_open_locked, kanjiSeen, kanjiUnlockAt))
                else quizButton(R.id.btn_kanji_quiz, getString(R.string.kanji_quiz_open), kanjiState.first,
                    getString(R.string.kanji_quiz_open) + ", " + kanjiState.second)
                // at the end of a pause, "Dès 14:30" turns into "À faire" by itself
                val btn = findViewById<View>(R.id.btn_quiz)
                btn.removeCallbacks(refresh)
                listOf(Srs.waitMillis(this), KanjiSrs.waitMillis(this)).filter { it > 0 }.minOrNull()
                    ?.let { btn.postDelayed(refresh, it + 1000) }
                showStreak(R.id.quiz_streak, R.id.quiz_flame, R.id.quiz_count, kanaStreak, onFilled = true, visible = true)
                showStreak(R.id.kquiz_streak, R.id.kquiz_flame, R.id.kquiz_count, kanjiStreak, onFilled = false,
                    visible = kanjiSeen >= kanjiUnlockAt)
            }
        }
        Updater.refreshAll(this)
    }

    private val refresh = Runnable { if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) refreshHome() }

    /**
     * What the quiz button says under its name (short) and to TalkBack (a sentence): resume, done for today,
     * paused until a time, a session ready, or nothing to review. No counts: they are on the quiz screen.
     */
    private fun quizState(deck: Deck<out Card>): Pair<String, String> {
        val wait = deck.waitMillis(this)
        val (due, new) = deck.nextSession(this)
        val time = java.time.LocalTime.now().plusSeconds(wait / 1000 + 59).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        return when {
            deck.savedSession(this) != null -> getString(R.string.home_resume) to getString(R.string.home_resume_desc)
            deck.sessionsLeft(this) == 0 -> getString(R.string.home_done) to getString(R.string.home_done_desc)
            due.isEmpty() && new.isEmpty() -> getString(R.string.home_nothing) to getString(R.string.home_nothing)
            wait > 0 -> getString(R.string.home_wait, time) to getString(R.string.home_wait_desc, time)
            else -> getString(R.string.home_todo) to getString(R.string.home_todo_desc)
        }
    }

    /** Half-width quiz button: its name, and below in smaller type the cards due (or the unlock count). */
    private fun quizButton(id: Int, name: String, status: String?, description: String) = findViewById<Button>(id).apply {
        text = if (status == null) name else android.text.SpannableString("$name\n$status").apply {
            setSpan(android.text.style.RelativeSizeSpan(0.85f), name.length + 1, length, 0)
        }
        contentDescription = description
    }
}
