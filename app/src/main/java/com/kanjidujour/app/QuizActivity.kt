package com.kanjidujour.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import com.google.android.material.color.MaterialColors
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Daily flashcards with spaced repetition: kana, or with [EXTRA_KANJI] the kanji already seen. */
class QuizActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_KANJI = "kanji"
    }

    private val kanjiMode by lazy { intent.getBooleanExtra(EXTRA_KANJI, false) }
    private val deck: Deck<out Card> get() = if (kanjiMode) KanjiSrs else Srs

    private var session = mutableListOf<Card>()
    private var total = 0
    private var answered = 0
    private var firstTryGood = 0
    private val failedThisSession = mutableSetOf<String>()
    private var revealed = false

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val serif by lazy { ResourcesCompat.getFont(this, R.font.serif_jp_semibold) }

    private val newButtons = mapOf(5 to R.id.q_new5, 10 to R.id.q_new10, 20 to R.id.q_new20)
    private val sessionButtons = mapOf(1 to R.id.q_s1, 2 to R.id.q_s2, 3 to R.id.q_s3, 5 to R.id.q_s5)
    private var ignoreEvents = false
    private val groupSwitches = mutableListOf<MaterialSwitch>()

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(this, R.string.notif_denied, Toast.LENGTH_LONG).show()
        setReminder(granted)
    }

    private fun setReminder(on: Boolean) {
        Srs.setReminderOn(this, on)
        Updater.scheduleQuizReminder(this)
        showHome()
    }

    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showHome()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_quiz)
        if (kanjiMode) {
            title = getString(R.string.kanji_quiz_title)
            listOf(R.id.q_kana_settings, R.id.q_kana_settings2).forEach { findViewById<View>(it).visibility = View.GONE }
            findViewById<View>(R.id.q_kanji_how).visibility = View.VISIBLE
        }
        onBackPressedDispatcher.addCallback(this, backToHome)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED
                ttsReady = r >= TextToSpeech.LANG_AVAILABLE
            }
        }

        findViewById<Button>(R.id.q_start).setOnClickListener { startSession() }
        findViewById<Button>(R.id.q_back).setOnClickListener { showHome() }
        findViewById<View>(R.id.q_tap).setOnClickListener { if (!revealed) reveal() }
        findViewById<Button>(R.id.q_show).setOnClickListener { reveal() }
        findViewById<Button>(R.id.q_speak).setOnClickListener { speak() }
        findViewById<Button>(R.id.q_again).setOnClickListener { grade(Grade.AGAIN) }
        findViewById<Button>(R.id.q_hard).setOnClickListener { grade(Grade.HARD) }
        findViewById<Button>(R.id.q_good).setOnClickListener { grade(Grade.GOOD) }

        findViewById<MaterialSwitch>(R.id.q_hira).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) { Srs.setHiraganaOn(this, on); showHome() }
        }
        findViewById<MaterialSwitch>(R.id.q_kata).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) { Srs.setKatakanaOn(this, on); showHome() }
        }
        val groups = findViewById<LinearLayout>(R.id.q_groups)
        Kana.GROUP_NAMES.forEachIndexed { g, name ->
            groupSwitches += MaterialSwitch(this).apply {
                text = name
                setOnCheckedChangeListener { _, on -> if (!ignoreEvents) { Srs.setGroupOn(this@QuizActivity, g, on); showHome() } }
                groups.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
        findViewById<MaterialSwitch>(R.id.q_random).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) Srs.setRandomOn(this, on)
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_new_group).addOnButtonCheckedListener { _, id, checked ->
            if (ignoreEvents || !checked) return@addOnButtonCheckedListener
            deck.setNewPerDay(this, newButtons.entries.first { it.value == id }.key)
            showHome()
        }
        Notifier.cancelQuizReminder(this)
        findViewById<MaterialSwitch>(R.id.q_reminder).setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            if (on && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(this)) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            else setReminder(on)
        }
        findViewById<Button>(R.id.q_reminder_time).setOnClickListener {
            val m = Srs.reminderMinutes(this)
            val picker = MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H).setHour(m / 60).setMinute(m % 60)
                .setTitleText(R.string.quiz_reminder_pick).build()
            picker.addOnPositiveButtonClickListener {
                Srs.setReminderMinutes(this, picker.hour * 60 + picker.minute)
                Updater.scheduleQuizReminder(this)
                showHome()
            }
            picker.show(supportFragmentManager, "reminder_time")
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_sessions_group).addOnButtonCheckedListener { _, id, checked ->
            if (ignoreEvents || !checked) return@addOnButtonCheckedListener
            deck.setMaxSessions(this, sessionButtons.entries.first { it.value == id }.key)
            showHome()
        }
        findViewById<Button>(R.id.q_reset).setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.quiz_reset)
                .setMessage(R.string.quiz_reset_confirm)
                .setPositiveButton(R.string.ok) { _, _ -> deck.reset(this); showHome() }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        showHome()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onSupportNavigateUp(): Boolean {
        if (backToHome.isEnabled) showHome() else finish()
        return true
    }

    // ------------------------------------------------------------------ home
    private fun show(id: Int) {
        listOf(R.id.q_home, R.id.q_card, R.id.q_done).forEach {
            findViewById<View>(it).visibility = if (it == id) View.VISIBLE else View.GONE
        }
        backToHome.isEnabled = id != R.id.q_home
    }

    private fun showHome() {
        show(R.id.q_home)
        val due = deck.dueCards(this).size
        val new = deck.newCards(this).size
        val start = findViewById<Button>(R.id.q_start)
        val sessionsLeft = deck.sessionsLeft(this)
        findViewById<TextView>(R.id.q_today).text = when {
            sessionsLeft == 0 -> getString(R.string.quiz_sessions_done, deck.maxSessions(this))
            due + new > 0 -> getString(R.string.quiz_today, due, new)
            kanjiMode && !KanjiSrs.unlocked(this) ->
                getString(R.string.kanji_quiz_locked, KanjiSrs.unlockAt(this), KanjiSrs.seenCount(this))
            else -> getString(R.string.quiz_nothing)
        }
        start.isEnabled = sessionsLeft > 0 && due + new > 0
        showStreak()
        ignoreEvents = true
        findViewById<MaterialSwitch>(R.id.q_hira).isChecked = Srs.hiraganaOn(this)
        findViewById<MaterialSwitch>(R.id.q_kata).isChecked = Srs.katakanaOn(this)
        findViewById<MaterialSwitch>(R.id.q_random).isChecked = Srs.randomOn(this)
        groupSwitches.forEachIndexed { g, sw -> sw.isChecked = Srs.groupOn(this, g) }
        val reminderOn = Srs.reminderOn(this) && Notifier.canPost(this)
        findViewById<MaterialSwitch>(R.id.q_reminder).isChecked = reminderOn
        findViewById<Button>(R.id.q_reminder_time).apply {
            isEnabled = reminderOn
            val m = Srs.reminderMinutes(this@QuizActivity)
            text = getString(R.string.quiz_reminder_time, String.format(Locale.FRANCE, "%02d:%02d", m / 60, m % 60))
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_new_group).check(newButtons[deck.newPerDay(this)] ?: R.id.q_new10)
        findViewById<MaterialButtonToggleGroup>(R.id.q_sessions_group).check(sessionButtons[deck.maxSessions(this)] ?: R.id.q_s1)
        ignoreEvents = false
        buildGrids()
    }

    /** Streak, record, a dot per day of the last week (green when a session was finished). */
    private fun showStreak() {
        val streak = deck.streak(this)
        val best = deck.best(this)
        findViewById<TextView>(R.id.q_streak).text = when {
            streak == 0 -> getString(R.string.quiz_streak_none)
            best > streak -> getString(R.string.quiz_streak_best, streak, best)
            else -> getString(R.string.quiz_streak, streak)
        }
        findViewById<TextView>(R.id.q_streak_hint).text = getString(
            when {
                deck.studiedToday(this) -> R.string.quiz_streak_done
                streak > 0 -> R.string.quiz_streak_keep
                else -> R.string.quiz_streak_start
            }
        )
        val week = findViewById<LinearLayout>(R.id.q_week)
        week.removeAllViews()
        val today = LocalDate.now()
        deck.week(this).forEachIndexed { i, done ->
            val day = today.minusDays(6L - i).dayOfWeek
            week.addView(TextView(this).apply {
                text = day.getDisplayName(TextStyle.NARROW, Locale.FRANCE)
                gravity = Gravity.CENTER
                setBackgroundResource(if (done) R.drawable.bg_day_done else R.drawable.bg_day_empty)
                setTextColor(if (done) 0xFFFFFFFF.toInt() else MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
                if (i == 6) setTypeface(typeface, android.graphics.Typeface.BOLD)
                contentDescription = getString(
                    if (done) R.string.quiz_day_done else R.string.quiz_day_missed,
                    day.getDisplayName(TextStyle.FULL, Locale.FRANCE),
                )
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { setMargins(dp(3), 0, dp(3), 0) }
            })
        }
    }

    private fun buildGrids() {
        val container = findViewById<LinearLayout>(R.id.q_grids)
        container.removeAllViews()
        if (kanjiMode) {
            addGrid(container, KanjiSrs.enabledCards(this)) { "${it.k}, ${it.mainKana}" }
            return
        }
        for (kata in listOf(false, true)) {
            if (kata && !Srs.katakanaOn(this) || !kata && !Srs.hiraganaOn(this)) continue
            container.addView(TextView(this).apply {
                text = getString(if (kata) R.string.quiz_kind_kata else R.string.quiz_kind_hira)
                setTextAppearanceCompat(this)
                setPadding(0, dp(14), 0, dp(6))
            })
            Kana.all.filter { it.katakana == kata }.groupBy { it.group }.forEach { (group, cards) ->
                if (!Srs.groupOn(this, group)) return@forEach
                container.addView(TextView(this).apply {
                    text = Kana.GROUP_NAMES[group]
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelMedium)
                    setPadding(0, dp(8), 0, dp(2))
                })
                addGrid(container, cards) { "${it.char}, ${it.romaji}" }
            }
        }
    }

    /** One colored cell per card, by learning level. */
    private fun <C : Card> addGrid(container: LinearLayout, cards: List<C>, describe: (C) -> String) {
        val cell = dp(40)
        val colors = listOf(R.color.kana_new, R.color.kana_learning, R.color.kana_known, R.color.kana_mastered)
            .map { ContextCompat.getColor(this, it) }
        val grid = GridLayout(this).apply { columnCount = 8 }
        cards.forEach { card ->
            val lvl = deck.level(this, card.id)
            grid.addView(TextView(this).apply {
                text = card.char
                typeface = serif
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (card.char.length > 1) 14f else 18f)
                setBackgroundColor(colors[lvl])
                setTextColor(if (lvl == 3) 0xFFFFFFFF.toInt() else ContextCompat.getColor(context, R.color.ink))
                contentDescription = "${describe(card)}, ${levelNames[lvl]}"
                layoutParams = GridLayout.LayoutParams().apply {
                    width = cell; height = cell; setMargins(dp(2), dp(2), dp(2), dp(2))
                }
            })
        }
        container.addView(grid)
    }

    private val levelNames by lazy { resources.getStringArray(R.array.kana_levels) }

    private fun setTextAppearanceCompat(tv: TextView) {
        tv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
        tv.setTextColor(MaterialColors.getColor(tv, androidx.appcompat.R.attr.colorPrimary))
        ViewCompat.setAccessibilityHeading(tv, true)
    }

    // ------------------------------------------------------------------ session
    private fun startSession() {
        if (deck.enabledCards(this).isEmpty()) {
            if (!kanjiMode) Toast.makeText(this, R.string.quiz_none_enabled, Toast.LENGTH_SHORT).show()
            return
        }
        session = deck.buildSession(this).toMutableList()
        if (session.isEmpty()) { showHome(); return }
        total = session.size
        answered = 0
        firstTryGood = 0
        failedThisSession.clear()
        show(R.id.q_card)
        showCard()
    }

    private fun showCard() {
        val card = session.first()
        revealed = false
        val isNew = deck.states(this)[card.id]?.seen != true
        val kind: String
        val answer: String
        val detail: String
        when (card) {
            is KanaCard -> {
                kind = getString(if (card.katakana) R.string.quiz_kind_kata else R.string.quiz_kind_hira) +
                    " · " + Kana.GROUP_NAMES[card.group].uppercase()
                answer = card.romaji
                detail = getString(if (card.katakana) R.string.quiz_other_hira else R.string.quiz_other_kata, card.counterpart)
            }
            is Kanji -> {
                kind = getString(R.string.quiz_kind_kanji, card.level)
                answer = if (card.mainWord != card.k) "${card.mainWord} ${card.mainKana}" else card.mainKana
                detail = listOfNotNull(
                    card.mainRomaji, card.meaningText,
                    card.exWord.takeIf { it.isNotEmpty() }?.let { "$it  ${card.exKana}  ${card.exRomaji}" },
                    card.exTr.takeIf { it.isNotEmpty() && !it.startsWith("en:") },
                ).joinToString("\n")
            }
            else -> error("unknown card ${card.id}")
        }
        findViewById<TextView>(R.id.q_kind).text = kind + if (isNew) " " + getString(R.string.quiz_kind_new) else ""
        findViewById<TextView>(R.id.q_char).text = card.char
        findViewById<TextView>(R.id.q_romaji).apply { text = answer; visibility = View.INVISIBLE }
        findViewById<TextView>(R.id.q_other).apply { text = detail; visibility = View.INVISIBLE }
        findViewById<View>(R.id.q_speak).visibility = View.INVISIBLE
        findViewById<View>(R.id.q_show).visibility = View.VISIBLE
        findViewById<View>(R.id.q_grades).visibility = View.GONE
        findViewById<TextView>(R.id.q_remaining).text = getString(R.string.quiz_remaining, session.size)
        findViewById<LinearProgressIndicator>(R.id.q_progress).apply {
            max = total
            setProgressCompat(total - distinctLeft(), true)
        }
    }

    /** Cards not yet cleared (a failed card counts once even if queued again). */
    private fun distinctLeft() = session.map { it.id }.distinct().size

    private fun reveal() {
        if (revealed) return
        revealed = true
        val card = session.first()
        findViewById<View>(R.id.q_romaji).visibility = View.VISIBLE
        findViewById<View>(R.id.q_other).visibility = View.VISIBLE
        findViewById<View>(R.id.q_speak).visibility = if (ttsReady) View.VISIBLE else View.INVISIBLE
        findViewById<View>(R.id.q_show).visibility = View.GONE
        findViewById<View>(R.id.q_grades).visibility = View.VISIBLE
        val s = deck.state(this, card.id)
        fun label(g: Grade) = deck.preview(s, g).let { if (it == 0) getString(R.string.quiz_now) else getString(R.string.quiz_days, it) }
        findViewById<Button>(R.id.q_again).text = getString(R.string.quiz_again, label(Grade.AGAIN))
        findViewById<Button>(R.id.q_hard).text = getString(R.string.quiz_hard, label(Grade.HARD))
        findViewById<Button>(R.id.q_good).text = getString(R.string.quiz_good, label(Grade.GOOD))
        speak()
    }

    private fun speak() {
        if (!ttsReady) return
        val card = session.firstOrNull() ?: return
        val text = if (card is Kanji) card.mainKana else card.char
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kana")
    }

    private fun grade(g: Grade) {
        val card = session.removeAt(0)
        deck.answer(this, card.id, g)
        answered++
        if (g == Grade.AGAIN) {
            failedThisSession += card.id
            // Comes back a few cards later in this same session.
            session.add(minOf(3, session.size), card)
        } else if (card.id !in failedThisSession) {
            if (g == Grade.GOOD) firstTryGood++
        }
        if (session.isEmpty()) {
            show(R.id.q_done)
            deck.finishSession(this)
            val streak = deck.streak(this)
            findViewById<TextView>(R.id.q_done_text).text = listOfNotNull(
                getString(R.string.quiz_done, total, firstTryGood),
                getString(R.string.quiz_streak, streak),
                getString(R.string.quiz_new_record).takeIf { streak > 1 && streak >= deck.best(this) },
            ).joinToString("\n\n")
        } else showCard()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
