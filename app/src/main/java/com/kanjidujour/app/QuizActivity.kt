package com.kanjidujour.app

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.content.res.ColorStateList
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.util.Locale
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/** Daily flashcards with spaced repetition: kana, or with [EXTRA_KANJI] the kanji already seen. */
class QuizActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_KANJI = "kanji"
        const val MODE_CLASSIC = 0
        const val MODE_REVERSE = 1
        const val MODE_TRACE = 2
        const val MODE_LISTEN = 3
        const val MODE_RADICAL = 4
    }

    private val kanjiMode by lazy { intent.getBooleanExtra(EXTRA_KANJI, false) }
    private val deck: Deck<out Card> get() = if (kanjiMode) KanjiSrs else Srs

    private var session = mutableListOf<Card>()
    private var total = 0
    private var answered = 0
    private var firstTryGood = 0
    private val failedThisSession = mutableSetOf<String>()
    private var revealed = false
    /** "Session libre": the answers change nothing (schedule, streak, sessions of the day); not saved either. */
    private var free = false
    /**
     * Session type: [MODE_CLASSIC], [MODE_REVERSE] (pick the character among 4), [MODE_TRACE] (draw it)
     * or [MODE_LISTEN] (hear it, pick it among 4).
     */
    private var mode = MODE_CLASSIC
    private val trace by lazy {
        TraceView(this).also { v ->
            findViewById<FrameLayout>(R.id.q_trace).addView(v, 0, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
    }
    private var choiceGrade = Grade.GOOD
    private val choiceButtons by lazy { listOf(R.id.q_c0, R.id.q_c1, R.id.q_c2, R.id.q_c3).map { findViewById<Button>(it) } }
    private val choiceTint by lazy { choiceButtons[0].backgroundTintList }
    private val choiceStroke by lazy { (choiceButtons[0] as com.google.android.material.button.MaterialButton).strokeColor }

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val serif by lazy { JpFont.bold(this) }
    /** "Polices variées": rounded, pencil, felt pen, brush (tools/build_fonts.py). */
    private val quizFonts by lazy { JpFont.quizFonts.map { ResourcesCompat.getFont(this, it) } }


    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showHome()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_quiz)
        if (kanjiMode) {
            supportActionBar?.title = getString(R.string.kanji_quiz_title)  // the activity title stays on the label
        }
        onBackPressedDispatcher.addCallback(this, backToHome)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED
                ttsReady = r >= TextToSpeech.LANG_AVAILABLE
            }
        }

        // each session takes one of the types allowed in the settings, at random: the user finds out on the first card
        findViewById<Button>(R.id.q_start).setOnClickListener {
            if (!resumeSession()) startSession(deck.nextMode(this))
        }
        // before validating: start over; after: the official stroke order, animated, to compare and grade
        findViewById<Button>(R.id.q_trace_clear).setOnClickListener {
            val s = traceStrokes
            if (!trace.finished && !trace.practicing) trace.clear()
            else if (s != null) session.firstOrNull()?.let { KanjiCard.showStrokes(this, it.char, s) }
        }
        findViewById<Button>(R.id.q_trace_again).setOnClickListener {
            trace.practice()
            findViewById<View>(R.id.q_trace_why).visibility = View.GONE
        }
        trace.onPracticeDone = { findViewById<View>(R.id.q_trace_why).visibility = if (trace.explanation() != null) View.VISIBLE else View.GONE }
        findViewById<Button>(R.id.q_trace_why).setOnClickListener { v -> trace.explanation()?.let { DetailBinder.showPopup(v, it) } }
        findViewById<Button>(R.id.q_back).setOnClickListener { showHome() }
        findViewById<Button>(R.id.q_free).apply {
            setOnClickListener { startFreeSession() }
            val t = getString(R.string.quiz_free)  // the subtitle smaller, on the second line
            text = android.text.SpannableString(t).apply { setSpan(android.text.style.RelativeSizeSpan(0.75f), t.indexOf('\n') + 1, t.length, 0) }
        }
        findViewById<Button>(R.id.q_free_again).setOnClickListener { startFreeSession() }
        findViewById<View>(R.id.q_tap).setOnClickListener { if (!revealed) reveal() }
        findViewById<Button>(R.id.q_show).setOnClickListener {
            when (mode) {
                MODE_CLASSIC -> reveal()
                MODE_TRACE -> trace.finish()
                else -> grade(choiceGrade)
            }
        }
        findViewById<Button>(R.id.q_speak).setOnClickListener { speak() }
        findViewById<Button>(R.id.q_speak_slow).setOnClickListener { speak(slow = true) }
        // the on readings, the one of the main word first; then the kun readings
        findViewById<Button>(R.id.q_speak_on).setOnClickListener {
            (session.firstOrNull() as? Kanji)?.let { k -> sayReadings(k.on.sortedBy { if (it == k.mainKana) 0 else 1 }) }
        }
        findViewById<Button>(R.id.q_speak_kun).setOnClickListener { (session.firstOrNull() as? Kanji)?.let { sayReadings(it.kun) } }
        findViewById<Button>(R.id.q_again).setOnClickListener { grade(Grade.AGAIN) }
        findViewById<Button>(R.id.q_hard).setOnClickListener { grade(Grade.HARD) }
        findViewById<Button>(R.id.q_good).setOnClickListener { grade(Grade.GOOD) }
        Notifier.cancelQuizReminder(this)
        resumeSession()  // also after a rotation: the session in memory is gone
    }

    override fun onResume() {
        super.onResume()
        if (!backToHome.isEnabled) showHome()  // settings may have changed
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    // gear: the settings, on this quiz's tab
    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menu.add(0, 1, 0, R.string.quiz_settings_open).setIcon(R.drawable.ic_settings)
            .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId != 1) return super.onOptionsItemSelected(item)
        startActivity(android.content.Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.KEY_TAB, if (kanjiMode) 2 else 1))
        return true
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

    private val refreshHome = Runnable { if (!backToHome.isEnabled) showHome() }

    private fun showHome() {
        show(R.id.q_home)
        val (dueCards, newCards) = deck.nextSession(this)
        val due = dueCards.size
        val new = newCards.size
        val start = findViewById<Button>(R.id.q_start)
        val sessionsLeft = deck.sessionsLeft(this)
        val wait = deck.waitMillis(this)
        findViewById<TextView>(R.id.q_today).text = when {
            sessionsLeft == 0 -> getString(R.string.quiz_sessions_done, deck.maxSessions(this))
            wait > 0 && due + new > 0 && deck.unlimited(this) -> getString(R.string.quiz_wait_unlimited,
                java.time.LocalTime.now().plusSeconds(wait / 1000 + 59).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")))
            wait > 0 && due + new > 0 -> getString(
                R.string.quiz_wait,
                java.time.LocalTime.now().plusSeconds(wait / 1000 + 59).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                sessionsLeft, deck.maxSessions(this)
            )
            due + new > 0 -> getString(R.string.quiz_today, due, new)
            kanjiMode && !KanjiSrs.unlocked(this) ->
                getString(R.string.kanji_quiz_locked, KanjiSrs.UNLOCK_AT, KanjiSrs.seenCount(this))
            else -> getString(R.string.quiz_nothing)
        } + if (sessionsLeft > 0 && wait == 0L && !deck.unlimited(this)) "\n" + getString(R.string.quiz_sessions_left, sessionsLeft, deck.maxSessions(this)) else ""
        start.isEnabled = sessionsLeft > 0 && due + new > 0 && wait == 0L
        // nothing to do now: practice anyway, without touching the schedule
        findViewById<View>(R.id.q_free).visibility =
            if (!start.isEnabled && deck.savedSession(this) == null && deck.freeModes(this).isNotEmpty()) View.VISIBLE else View.GONE
        deck.savedSession(this)?.let {
            start.isEnabled = true
            start.text = getString(R.string.quiz_resume)
        } ?: start.setText(R.string.quiz_start)
        // reopen the start button by itself when the pause ends
        start.removeCallbacks(refreshHome)
        if (wait > 0) start.postDelayed(refreshHome, wait + 1000)
        showStreak()
        buildGrids()
    }

    /** Flame with the streak inside: vermillion once a session is finished today, grey until then. */
    private fun showStreak() {
        val streak = deck.streak(this)
        val best = deck.best(this)
        val done = deck.studiedToday(this)
        val ring = MaterialColors.getColor(this, if (done) androidx.appcompat.R.attr.colorPrimary else com.google.android.material.R.attr.colorOutline, 0)
        findViewById<TextView>(R.id.q_streak_count).apply { text = streak.toString(); setTextColor(ring) }
        findViewById<ImageView>(R.id.q_flame_icon).imageTintList = ColorStateList.valueOf(ring)
        findViewById<View>(R.id.q_flame).background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setStroke(dp(2), ring)
        }
        val label = if (best > streak) getString(R.string.quiz_streak_best, streak, best) else getString(R.string.quiz_streak, streak)
        findViewById<TextView>(R.id.q_streak).text = label
        findViewById<View>(R.id.q_flame).contentDescription = label
        findViewById<TextView>(R.id.q_streak_hint).text = getString(
            when {
                done -> R.string.quiz_streak_done
                streak > 0 -> R.string.quiz_streak_keep
                else -> R.string.quiz_streak_start
            }
        )
    }

    private fun buildGrids() {
        val container = findViewById<LinearLayout>(R.id.q_grids)
        container.removeAllViews()
        findViewById<LinearLayout>(R.id.q_legend).apply {
            if (childCount == 0) listOf(R.color.kana_new, R.color.kana_learning, R.color.kana_known, R.color.kana_mastered).forEachIndexed { i, c ->
                addView(TextView(context).apply {
                    text = levelNames[i].replaceFirstChar { it.uppercase() }
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                    setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
                    val swatch = android.graphics.drawable.GradientDrawable().apply {
                        setColor(ContextCompat.getColor(context, c)); cornerRadius = dp(3).toFloat()
                        if (i == 0) setStroke(1, MaterialColors.getColor(context, com.google.android.material.R.attr.colorOutlineVariant, 0))
                        setBounds(0, 0, dp(12), dp(12))
                    }
                    setCompoundDrawablesRelative(swatch, null, null, null)
                    compoundDrawablePadding = dp(6)
                    gravity = Gravity.CENTER_VERTICAL
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
            }
        }
        addModePicker(container)
        if (kanjiMode) {
            KanjiSrs.seenKanji(this).groupBy { it.level }.toSortedMap(compareByDescending { it }).forEach { (lvl, cards) ->
                // progress over the whole level, grid of the kanji already met
                addProgress(container, getString(R.string.quiz_grid_level_title, lvl), KanjiData.byLevel(this, lvl).map { it.id }, big = true)
                addGrid(container, cards) { "${it.k}, ${it.mainKana}" }
            }
            return
        }
        for (kata in listOf(false, true)) {
            if (kata && !Srs.katakanaOn(this) || !kata && !Srs.hiraganaOn(this)) continue
            val script = Kana.all.filter { it.katakana == kata }
            addProgress(container, getString(if (kata) R.string.quiz_kind_kata else R.string.quiz_kind_hira), script.map { it.id }, big = true)
            script.groupBy { it.group }.forEach { (group, cards) ->
                if (!Srs.groupOn(this, kata, group)) return@forEach
                addProgress(container, Kana.GROUP_NAMES[group], cards.map { it.id }, big = false)
                addGrid(container, cards, Kana.tablePositions(cards)) { "${it.char}, ${it.romaji}" }
            }
        }
    }

    /** Session type whose progress the grids show; null = the total of all types. Saved per quiz. */
    private var gridMode: Int?
        get() = deck.gridMode(this)
        set(v) = deck.setGridMode(this, v)
    /** Sideways scroll of the tiles, kept when a tile is picked (the row is rebuilt). */
    private var tilesScrollX = 0
    private val modeNames by lazy {
        listOf(R.string.quiz_mode_classic, R.string.quiz_reverse_short, R.string.trace_short, R.string.quiz_listen_short, R.string.quiz_radical_short).map { getString(it) }
    }

    /**
     * One tile per session type, in a row that scrolls sideways: name and share of known cards, bar by level.
     * The selected tile (outlined in the accent color) sets what the grids, bars and seals below show.
     */
    private fun addModePicker(container: LinearLayout) {
        val modes = deck.modes
        if (gridMode !in modes) gridMode = null
        val ids = deck.enabledCards(this).map { it.id }
        // title, and an (i) that explains the grids and their colors
        container.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
            addView(TextView(context).apply {
                setText(R.string.quiz_mode_pick)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
                typeface = serif
                ViewCompat.setAccessibilityHeading(this, true)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(com.google.android.material.button.MaterialButton(context, null,
                com.google.android.material.R.attr.materialIconButtonStyle).apply {
                setIconResource(R.drawable.ic_info)
                iconTint = ColorStateList.valueOf(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary))
                contentDescription = getString(R.string.quiz_progress_info)
                setOnClickListener {
                    DetailBinder.showPopup(it, getString(if (kanjiMode) R.string.quiz_progress_help_kanji else R.string.quiz_progress_help) +
                        "\n\n" + getString(R.string.quiz_legend))
                }
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
        })
        // one row of tiles that scrolls sideways, so the grid stays in sight
        val grid = LinearLayout(this)
        val accent = MaterialColors.getColor(container, androidx.appcompat.R.attr.colorPrimary)
        val muted = MaterialColors.getColor(container, com.google.android.material.R.attr.colorOnSurfaceVariant)
        (listOf<Int?>(null) + modes).forEach { m ->
            val levels = levelsOf(ids, m)
            val pct = if (levels.isEmpty()) 0 else levels.count { it >= 2 } * 100 / levels.size
            val name = if (m == null) getString(R.string.quiz_mode_all) else modeNames[m]
            val selected = m == gridMode
            // a type switched off in the settings stays visible, with a dashed border and a pause sign: its progress is kept
            val off = m != null && !deck.modeOn(this, m)
            grid.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(10))
                minimumHeight = dp(52)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    when {
                        selected -> { setColor(MaterialColors.getColor(container, com.google.android.material.R.attr.colorSurface)); setStroke(dp(2), accent) }
                        off -> { setColor(MaterialColors.getColor(container, com.google.android.material.R.attr.colorSurface))
                            setStroke(dp(2), MaterialColors.getColor(container, com.google.android.material.R.attr.colorOutline), dp(4).toFloat(), dp(3).toFloat()) }
                        else -> setColor(MaterialColors.getColor(container, com.google.android.material.R.attr.colorSurfaceContainer))
                    }
                }
                foreground = ContextCompat.getDrawable(context,
                    TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId)
                isClickable = true
                isSelected = selected
                contentDescription = getString(R.string.quiz_mode_pct, name, pct) + if (off) ", " + getString(R.string.quiz_mode_off) else ""
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                setOnClickListener {
                    if (gridMode == m) return@setOnClickListener
                    gridMode = m
                    tilesScrollX = (grid.parent as View).scrollX
                    val home = this@QuizActivity.findViewById<View>(R.id.q_home)  // not the tile's own lookup
                    val y = home.scrollY
                    buildGrids()
                    home.post { home.scrollTo(0, y) }  // the page stays where it was
                }
                // name, pause sign when off, and the share on one line
                addView(LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    addView(TextView(context).apply {
                        text = name
                        maxLines = 1
                        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                        setTextColor(if (off && !selected) muted else MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
                        if (off) {
                            val icon = ContextCompat.getDrawable(context, R.drawable.ic_pause_circle)!!.mutate().apply {
                                setTint(muted)
                                setBounds(0, 0, dp(14), dp(14))
                            }
                            setCompoundDrawablesRelative(null, null, icon, null)
                            compoundDrawablePadding = dp(4)
                        }
                    })
                    addView(TextView(context).apply {
                        text = getString(R.string.quiz_pct, pct)
                        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
                        setPadding(dp(8), 0, 0, 0)
                        gravity = Gravity.END
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                })
                addView(levelBar(levels).apply { if (off) alpha = 0.45f },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply { topMargin = dp(6) })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(0, dp(4), dp(8), dp(4)) })
            (grid.getChildAt(grid.childCount - 1)).minimumWidth = dp(132)
        }
        container.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(grid)
            val x = tilesScrollX
            post { scrollTo(x, 0) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    /**
     * Title with its progress: "Hiragana · 52 %  (37/71)", a bar split by learning level (the grid's colors),
     * and a 合格 stamp once every card is known (reviewed after a week or more).
     */
    private fun addProgress(container: LinearLayout, title: String, ids: List<String>, big: Boolean) {
        val levels = levelsOf(ids, gridMode)
        val known = levels.count { it >= 2 }
        val pct = if (levels.isEmpty()) 0 else known * 100 / levels.size
        container.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(if (big) 16 else 8), 0, dp(4))
            addView(TextView(context).apply {
                text = title
                if (big) setTextAppearanceCompat(this) else setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            // the same red seal as the JLPT level of the kanji card; faded until everything is known
            val all = known == levels.size && levels.isNotEmpty()
            // in a 48 dp frame: a tap shows what the seal means
            addView(android.widget.FrameLayout(context).apply {
                minimumWidth = dp(48)
                minimumHeight = dp(48)
                isClickable = true
                foreground = ContextCompat.getDrawable(context,
                    TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true) }.resourceId)
                setOnClickListener { DetailBinder.showPopup(it, getText(R.string.quiz_stamp_help)) }
                addView(TextView(context).apply {
                    text = "合格"
                    setTextColor(MaterialColors.getColor(this,
                        if (all) com.google.android.material.R.attr.colorOnPrimary else androidx.appcompat.R.attr.colorPrimary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(serif, android.graphics.Typeface.BOLD)
                    setBackgroundResource(if (all) R.drawable.bg_stamp else R.drawable.bg_stamp_outline)
                    setPadding(dp(6), dp(2), dp(6), dp(2))
                    rotation = -6f
                    alpha = if (all) 1f else 0.35f
                    contentDescription = getString(if (all) R.string.quiz_progress_stamp else R.string.quiz_progress_stamp_todo)
                }, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            addView(TextView(context).apply {
                text = getString(R.string.quiz_progress_fmt, pct, known, levels.size)
                setTextAppearance(if (big) com.google.android.material.R.style.TextAppearance_Material3_TitleSmall
                    else com.google.android.material.R.style.TextAppearance_Material3_LabelMedium)
                contentDescription = getString(R.string.quiz_progress_desc, title, pct, known, levels.size)
            })
        })
        val bar = levelBar(levels)
        container.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(if (big) 8 else 5))
            .apply { bottomMargin = dp(6) })
    }

    /** Session types switched on in the settings: the ones "Total" adds up. */
    private fun activeModes() = deck.modes.filter { deck.modeOn(this, it) }.ifEmpty { listOf(0) }

    /** One level per card in type [m]; for "Total" (null), one per card and active type, so the share is cumulated. */
    private fun levelsOf(ids: List<String>, m: Int?): List<Int> =
        if (m != null) ids.map { deck.level(this, it, m) }
        else activeModes().let { ms -> ids.flatMap { id -> ms.map { deck.level(this, id, it) } } }

    /** Bar split by learning level, in the grid's colors: mastered, known, learning, then the cards not seen yet. */
    private fun levelBar(levels: List<Int>) = LinearLayout(this).apply {
        setBackgroundResource(R.drawable.bg_progress)
        clipToOutline = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        listOf(3 to R.color.kana_mastered, 2 to R.color.kana_known, 1 to R.color.kana_learning).forEach { (lvl, color) ->
            val n = levels.count { it == lvl }
            if (n > 0) addView(View(context).apply { setBackgroundColor(ContextCompat.getColor(context, color)) },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, n.toFloat()))
        }
        levels.count { it == 0 }.takeIf { it > 0 }?.let {
            addView(View(context), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, it.toFloat()))
        }
    }

    /**
     * One colored cell per card, by learning level. Cells share the width; a tap shows the card.
     * [table]: column count and (row, column) of each card (kana alphabet table); else 8 columns in order.
     */
    private fun <C : Card> addGrid(container: LinearLayout, cards: List<C>, table: Pair<Int, List<Pair<Int, Int>>>? = null, describe: (C) -> String) {
        val ripple = TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId
        val colors = listOf(R.color.kana_new, R.color.kana_learning, R.color.kana_known, R.color.kana_mastered)
            .map { ContextCompat.getColor(this, it) }
        val grid = GridLayout(this).apply { columnCount = table?.first ?: 8 }
        // square cells: the page width (minus its 16dp margins) shared by the columns
        val cell = (resources.displayMetrics.widthPixels - dp(32)) / grid.columnCount - dp(4)
        cards.forEachIndexed { i, card ->
            val at = table?.second?.get(i)
            // Total: the mean level over the active types, rounded down
            val lvl = gridMode?.let { deck.level(this, card.id, it) } ?: activeModes().let { ms -> ms.sumOf { deck.level(this, card.id, it) } / ms.size }
            grid.addView(TextView(this).apply {
                text = card.char
                typeface = serif
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (card.char.length > 1) 14f else 18f) + if (table != null) 4f else 0f)
                background = android.graphics.drawable.GradientDrawable().apply { setColor(colors[lvl]); cornerRadius = dp(8).toFloat() }
                setTextColor(ContextCompat.getColor(context, R.color.ink))  // one ink color; the cell colors keep the contrast
                contentDescription = "${describe(card)}, ${levelNames[lvl]}"
                foreground = ContextCompat.getDrawable(context, ripple)
                setOnClickListener { showCardDetail(card) }
                layoutParams = GridLayout.LayoutParams(
                    GridLayout.spec(at?.first ?: GridLayout.UNDEFINED), GridLayout.spec(at?.second ?: GridLayout.UNDEFINED, 1f)
                ).apply { width = 0; height = cell; setMargins(dp(2), dp(2), dp(2), dp(2)) }
            })
        }
        container.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    /** Big view of a grid card: the kanji sheet, or the kana with its romaji; then its learning level. */
    private fun showCardDetail(card: Card) {
        // one line per session type: "Tracé : en cours · à revoir aujourd'hui"
        fun line(m: Int): String {
            val state = deck.states(this, m)[card.id]
            val days = state?.due?.minus(java.time.LocalDate.now().toEpochDay())
            return levelNames[deck.level(this, card.id, m)] + when {
                state?.seen != true || days == null -> ""
                days <= 0 -> "  ·  " + getString(R.string.quiz_card_due_today)
                else -> "  ·  " + getString(R.string.quiz_card_due_in, days)
            }
        }
        val modes = deck.modesShown(this).ifEmpty { listOf(0) }
        val levelLine = TextView(this).apply {
            text = if (modes.size == 1) line(modes[0]).replaceFirstChar { it.uppercase() }
                else modes.joinToString("\n") { "${modeNames[it]} : ${line(it)}" }
            gravity = Gravity.CENTER
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
            setPadding(0, dp(12), 0, 0)
        }
        if (card is Kanji) { KanjiCard.showDialog(this, card, levelLine); return }
        val kana = card as KanaCard
        val root = layoutInflater.inflate(R.layout.kana_card, null)
        val view = root.findViewById<LinearLayout>(R.id.kana_body)
        root.findViewById<View>(R.id.kana_speak).apply {
            visibility = if (ttsReady) View.VISIBLE else View.GONE
            setOnClickListener { tts?.speak(kana.char, TextToSpeech.QUEUE_FLUSH, null, "kana") }
        }
        val strokesButton = root.findViewById<View>(R.id.kana_strokes)
        thread(name = "strokes") {
            val s = Strokes.load(this, kana.char) ?: return@thread
            runOnUiThread {
                strokesButton.visibility = View.VISIBLE
                strokesButton.setOnClickListener { KanjiCard.showStrokes(this, kana.char, s) }
            }
        }
        view.addView(TextView(this).apply {
            text = kana.char
            typeface = serif
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (kana.char.length > 1) 72f else 112f)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        view.addView(TextView(this).apply {
            text = kana.romaji
            visibility = if (Settings.showRomaji(this@QuizActivity)) View.VISIBLE else View.GONE
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
            setTextColor(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary))
        })
        view.addView(TextView(this).apply {
            text = getString(if (kana.katakana) R.string.quiz_card_hira else R.string.quiz_card_kata, kana.counterpart) +
                "  ·  " + Kana.GROUP_NAMES[kana.group]
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
            setPadding(0, dp(12), 0, 0)
        })
        view.addView(levelLine)
        MaterialAlertDialogBuilder(this).setView(root).setPositiveButton(R.string.ok, null).show()
    }

    private val levelNames by lazy { resources.getStringArray(R.array.kana_levels) }

    private fun setTextAppearanceCompat(tv: TextView) {
        tv.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
        tv.setTextColor(MaterialColors.getColor(tv, androidx.appcompat.R.attr.colorPrimary))
        ViewCompat.setAccessibilityHeading(tv, true)
    }

    // ------------------------------------------------------------------ session
    private fun startFreeSession() {
        mode = deck.freeModes(this).randomOrNull() ?: return showHome()
        session = deck.freeSession(this, mode).toMutableList()
        if (session.isEmpty()) return showHome()
        free = true
        total = session.size
        answered = 0
        firstTryGood = 0
        failedThisSession.clear()
        show(R.id.q_card)
        showCard()
    }

    private fun startSession(mode: Int) {
        free = false
        this.mode = mode
        if (deck.enabledCards(this).isEmpty()) {
            if (!kanjiMode) Toast.makeText(this, R.string.quiz_none_enabled, Toast.LENGTH_SHORT).show()
            return
        }
        session = deck.buildSession(this, mode).toMutableList()
        if (session.isEmpty()) { showHome(); return }
        total = session.size
        answered = 0
        firstTryGood = 0
        failedThisSession.clear()
        saveSession()
        show(R.id.q_card)
        showCard()
    }

    // A session left unfinished (app closed, back to the home screen) is kept until it is finished: same cards, same type.
    private fun saveSession() = deck.setSavedSession(this, JSONObject()
        .put("cards", JSONArray(session.map { it.id }))
        .put("total", total).put("answered", answered).put("good", firstTryGood)
        .put("failed", JSONArray(failedThisSession.toList())).put("mode", mode).toString())

    /** Picks up the unfinished session, if any; false when there is none. */
    private fun resumeSession(): Boolean {
        val o = deck.savedSession(this)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return false
        val byId = (if (kanjiMode) KanjiData.all(this) else Kana.all).associateBy { it.id }
        val ids = o.getJSONArray("cards")
        session = (0 until ids.length()).mapNotNull { byId[ids.getString(it)] }.toMutableList()
        if (session.isEmpty()) { deck.setSavedSession(this, null); return false }
        total = o.getInt("total")
        answered = o.getInt("answered")
        firstTryGood = o.getInt("good")
        failedThisSession.clear()
        o.getJSONArray("failed").let { f -> (0 until f.length()).forEach { failedThisSession += f.getString(it) } }
        mode = o.optInt("mode", if (o.optBoolean("reverse")) MODE_REVERSE else MODE_CLASSIC)
        free = false
        show(R.id.q_card)
        showCard()
        return true
    }

    private fun showCard() {
        val card = session.first()
        revealed = false
        val isNew = deck.states(this, mode)[card.id]?.seen != true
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
                val romaji = Settings.showRomaji(this)
                kind = getString(R.string.quiz_kind_kanji, card.level)
                answer = if (card.mainWord != card.k) "${card.mainWord} ${card.mainKana}" else card.mainKana
                detail = listOfNotNull(
                    card.mainRomaji.takeIf { romaji }, card.meaningText,
                    card.exWord.takeIf { it.isNotEmpty() }?.let { if (romaji) "$it  ${card.exKana}  ${card.exRomaji}" else "$it  ${card.exKana}" },
                    card.exTr.takeIf { it.isNotEmpty() && !it.startsWith("en:") },
                ).joinToString("\n")
            }
            else -> error("unknown card ${card.id}")
        }
        findViewById<TextView>(R.id.q_kind).text = kind + (if (isNew) " " + getString(R.string.quiz_kind_new) else "") +
            when (mode) {
                MODE_REVERSE -> " · " + getString(R.string.quiz_reverse_short)
                MODE_TRACE -> " · " + getString(R.string.trace_title)
                MODE_LISTEN -> " · " + getString(R.string.quiz_listen_short)
                MODE_RADICAL -> " · " + getString(R.string.quiz_radical_short)
                else -> ""
            }
        val multiFont = deck.multiFontOn(this)
        charBox(card.char.length == 1)  // before the text size, which autosize would ignore
        findViewById<TextView>(R.id.q_char).apply {
            visibility = View.VISIBLE
            text = card.char
            typeface = if (multiFont) quizFonts.random() else serif
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 150f)
        }
        findViewById<TextView>(R.id.q_romaji).apply { text = answer; visibility = View.INVISIBLE }
        findViewById<TextView>(R.id.q_other).apply { text = detail; visibility = View.INVISIBLE }
        findViewById<View>(R.id.q_speak).visibility = View.INVISIBLE
        findViewById<View>(R.id.q_speak_slow).visibility = View.GONE
        showReadingButtons(null)
        findViewById<View>(R.id.q_script).visibility = View.GONE
        findViewById<Button>(R.id.q_show).apply { visibility = View.VISIBLE; isEnabled = true; setText(R.string.quiz_show) }
        findViewById<View>(R.id.q_grades).visibility = View.GONE
        findViewById<View>(R.id.q_choices).visibility = View.GONE
        // the tracing area takes the room of the big character
        findViewById<View>(R.id.q_tap).layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, if (mode == MODE_TRACE) LinearLayout.LayoutParams.WRAP_CONTENT else 0,
            if (mode == MODE_TRACE) 0f else 1f)
        findViewById<View>(R.id.q_trace).visibility = if (mode == MODE_TRACE) View.VISIBLE else View.GONE
        when (mode) {
            MODE_REVERSE -> showChoices(card, multiFont)
            MODE_TRACE -> showTrace(card, multiFont)
            MODE_LISTEN -> showListen(card, multiFont)
            MODE_RADICAL -> showChoices(card, multiFont)
        }
        findViewById<TextView>(R.id.q_remaining).text = getString(R.string.quiz_remaining, session.size) +
            if (free) "  ·  " + getString(R.string.quiz_free_tag) else ""
        findViewById<LinearProgressIndicator>(R.id.q_progress).apply {
            // ink grey in a free session: green is for the real progress
            setIndicatorColor(if (free) MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)
                else ContextCompat.getColor(context, R.color.progress))
            max = total
            setProgressCompat(total - distinctLeft(), true)
        }
    }

    /**
     * Reverse card: the romaji (kana) or the meaning and reading (kanji) in place of the character,
     * and 4 characters to pick from. The pick grades the card: right is "good", wrong is "again".
     */
    private fun showChoices(card: Card, multiFont: Boolean) {
        val radical = mode == MODE_RADICAL && card is Kanji
        if (radical) showRadicalPrompt(card as Kanji, multiFont) else showPrompt(card)
        findViewById<View>(R.id.q_choices).visibility = View.VISIBLE
        val options = ((if (radical) radicalDistractors(card as Kanji) else distractors(card)).take(3) + card).shuffled()
        choiceButtons.forEachIndexed { i, b ->
            val option = options.getOrNull(i)
            b.visibility = if (option == null) View.INVISIBLE else View.VISIBLE
            b.text = if (radical) (option as? Kanji)?.radicalForm else option?.char
            b.typeface = if (multiFont && !radical) quizFonts.random() else serif
            b.isEnabled = true
            b.backgroundTintList = choiceTint
            (b as com.google.android.material.button.MaterialButton).apply { strokeColor = choiceStroke; strokeWidth = dp(1); icon = null; foreground = null }
            b.setTextColor(MaterialColors.getColor(b, com.google.android.material.R.attr.colorOnSurface))
            b.setOnClickListener { pick(card, option ?: return@setOnClickListener, options) }
        }
    }

    /**
     * Tracing card: the sound (played at once), the romaji or the reading and meaning; the user draws the
     * character from memory. The tracing grades the card: green "good", orange "hard", red "again".
     */
    /** Stroke data of the card being traced, for the "Tracé officiel" button once it is validated. */
    private var traceStrokes: Strokes? = null

    private fun showTrace(card: Card, multiFont: Boolean) {
        showPrompt(card)
        if (card is KanaCard && !Settings.showRomaji(this)) findViewById<TextView>(R.id.q_char).apply {
            setText(R.string.quiz_trace_listen)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        }
        findViewById<View>(R.id.q_speak).visibility = if (ttsReady) View.VISIBLE else View.INVISIBLE
        speak()
        trace.showGuide = false
        trace.onResult = null
        trace.clear()
        findViewById<View>(R.id.q_trace_why).visibility = View.GONE
        findViewById<View>(R.id.q_trace_again).visibility = View.GONE
        traceStrokes = null
        findViewById<Button>(R.id.q_trace_clear).setText(R.string.trace_clear)
        thread(name = "strokes") {
            val s = Strokes.load(this, card.char)
            runOnUiThread {
                if (session.firstOrNull() !== card) return@runOnUiThread
                // a kanji without stroke data falls back to the 4 choices
                if (s == null) { findViewById<View>(R.id.q_trace).visibility = View.GONE; showChoices(card, multiFont); return@runOnUiThread }
                trace.setStrokes(s)
                traceStrokes = s
                // the user grades; the app's opinion only highlights a button
                trace.onResult = { v ->
                    trace.showGuide = true  // the model shows under the tracing
                    findViewById<Button>(R.id.q_trace_clear).setText(R.string.quiz_trace_model)
                    findViewById<View>(R.id.q_trace_why).visibility = if (trace.explanation() != null) View.VISIBLE else View.GONE
                    findViewById<View>(R.id.q_trace_again).visibility = View.VISIBLE
                    findViewById<TextView>(R.id.q_other).apply {
                        text = getString(R.string.quiz_trace_advice, getString(listOf(R.string.quiz_good_word, R.string.quiz_hard_word, R.string.quiz_again_word)[v])) + "\n" + text
                        visibility = View.VISIBLE
                    }
                    findViewById<View>(R.id.q_show).visibility = View.GONE
                    showGrades(card, suggested = listOf(Grade.GOOD, Grade.HARD, Grade.AGAIN)[v])
                }
                findViewById<Button>(R.id.q_show).apply { isEnabled = true; setText(R.string.quiz_trace_done) }
            }
        }
    }

    /**
     * Listening card: only the sound (played at once, again with the button), then 4 characters to pick from.
     * Without a Japanese voice on the phone, the card falls back to the reverse prompt.
     */
    private fun showListen(card: Card, multiFont: Boolean) {
        showChoices(card, multiFont)
        if (!ttsReady) return
        findViewById<TextView>(R.id.q_char).apply {
            setText(R.string.quiz_listen_prompt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        }
        findViewById<View>(R.id.q_romaji).visibility = View.INVISIBLE  // the kanji's reading would give the sound away
        findViewById<View>(R.id.q_speak).visibility = View.VISIBLE
        findViewById<View>(R.id.q_speak_slow).visibility = View.VISIBLE
        speak()
    }

    /** "Retrouver la clé" card: the kanji, its reading and meaning; the 4 choices are radicals. */
    private fun showRadicalPrompt(card: Kanji, multiFont: Boolean) {
        showPrompt(card)
        findViewById<TextView>(R.id.q_char).apply {
            text = card.k
            typeface = if (multiFont) quizFonts.random() else serif
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 120f)
        }
        charBox(true, 120)
        findViewById<TextView>(R.id.q_romaji).text = card.mainKana + "  ·  " + card.meanings.first()
        findViewById<TextView>(R.id.q_other).text = getString(R.string.quiz_radical_answer, card.radicalForm, card.radicalFr)
    }

    /** A single character sits in a 田字格 square (shrunk to fit); prompts in text get their natural size. */
    private fun charBox(on: Boolean, maxSp: Int = 150) = findViewById<TextView>(R.id.q_char).apply {
        val size = if (on) dp(200) else LinearLayout.LayoutParams.WRAP_CONTENT
        layoutParams = LinearLayout.LayoutParams(size, size).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = if (on) dp(8) else 0 }
        setBackgroundResource(if (on) R.drawable.bg_grid else 0)
        gravity = Gravity.CENTER
        includeFontPadding = !on
        // Text.Kanji's fixed 64sp line height, computed at 150sp, turns negative: a 2-line meaning would collapse
        setLineSpacing(0f, 1f)
        if (on) androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 24, maxSp, 2, TypedValue.COMPLEX_UNIT_SP)
        else androidx.core.widget.TextViewCompat.setAutoSizeTextTypeWithDefaults(this, TextView.AUTO_SIZE_TEXT_TYPE_NONE)
    }

    /** Other radicals, the common ones first: kanji with a different radical, one per radical. */
    private fun radicalDistractors(card: Kanji): List<Kanji> {
        val common = Groups.radicals(this).map { it.kanji.first().radicalForm }.toSet()
        return KanjiData.all(this).filter { it.radicalForm != card.radicalForm && it.radical != card.radical }
            .shuffled().sortedBy { if (it.radicalForm in common) 0 else 1 }.distinctBy { it.radicalForm }
    }

    /** Prompt of the reverse and tracing cards: the romaji (kana) or the meaning and reading (kanji); "Suivant" greyed out. */
    private fun showPrompt(card: Card) {
        revealed = true  // no tap-to-reveal: the pick or the tracing reveals
        charBox(false)
        val romaji = Settings.showRomaji(this)
        findViewById<TextView>(R.id.q_char).apply {
            typeface = serif
            when (card) {
                is KanaCard -> { text = card.romaji; setTextSize(TypedValue.COMPLEX_UNIT_SP, 72f) }
                is Kanji -> { text = card.meaningText; setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f); gravity = Gravity.CENTER }
            }
        }
        if (card is KanaCard) showScript(card.katakana)
        if (card is Kanji) findViewById<TextView>(R.id.q_romaji).apply {
            text = card.mainKana + if (romaji) "  ·  ${card.mainRomaji}" else ""
            visibility = View.VISIBLE
        }
        // "Par l'écrit" without the meaning: the reading alone, the meaning comes with the answer
        val hideMeaning = card is Kanji && mode == MODE_REVERSE && !deck.reverseMeaningOn(this)
        if (hideMeaning) findViewById<View>(R.id.q_char).visibility = View.GONE
        // what the pick reveals under the prompt
        findViewById<TextView>(R.id.q_other).text = (if (hideMeaning) (card as Kanji).meaningText + "\n" else "") + when (card) {
            is Kanji -> (if (card.mainWord != card.k) "${card.mainWord}  ${card.mainKana}" else card.k) +
                (card.exWord.takeIf { it.isNotEmpty() }?.let { "\n$it  ${card.exKana}" } ?: "")
            is KanaCard -> "${card.char}  ·  " + getString(if (card.katakana) R.string.quiz_other_hira else R.string.quiz_other_kata, card.counterpart)
            else -> ""
        }
        // "Suivant" stays in place, greyed out until the answer
        findViewById<Button>(R.id.q_show).apply { visibility = View.VISIBLE; isEnabled = false; setText(R.string.quiz_next) }
    }

    /**
     * Badge above a romaji or sound prompt: the script the answer is in. Hiragana in a round outline,
     * katakana in an angular block of ink, like the shapes of the two scripts.
     */
    private fun showScript(katakana: Boolean) = findViewById<TextView>(R.id.q_script).apply {
        val ink = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
        text = getString(if (katakana) R.string.quiz_script_kata else R.string.quiz_script_hira)
        contentDescription = getString(if (katakana) R.string.quiz_script_kata_desc else R.string.quiz_script_hira_desc)
        background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(if (katakana) 4 else 18).toFloat()
            if (katakana) setColor(ink) else setStroke(dp(2), ink)
        }
        setTextColor(if (katakana) MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface) else ink)
        visibility = View.VISIBLE
    }

    private fun pick(card: Card, option: Card, options: List<Card>) {
        choiceGrade = if (option.id == card.id) Grade.GOOD else Grade.AGAIN
        if (mode == MODE_RADICAL && choiceGrade == Grade.GOOD && !free) Path.addRadicalRight(this)
        choiceButtons.forEachIndexed { i, b ->
            b.isEnabled = false
            // light tint, 2dp border and a sign (check or cross), the ink stays readable
            val (fill, line, sign) = when (options.getOrNull(i)?.id) {
                card.id -> Triple(R.color.progress_container, R.color.grade_good, R.drawable.ic_check)
                option.id -> Triple(R.color.vermillion_container, R.color.grade_again, R.drawable.ic_close)
                else -> return@forEachIndexed
            }
            (b as com.google.android.material.button.MaterialButton).apply {
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, fill))
                strokeColor = ColorStateList.valueOf(ContextCompat.getColor(context, line))
                strokeWidth = dp(2)
                // the sign sits in the top corner, over the button: the text does not move
                foreground = android.graphics.drawable.LayerDrawable(arrayOf(
                    ContextCompat.getDrawable(context, sign)!!.mutate().apply { setTint(ContextCompat.getColor(context, line)) }
                )).apply {
                    setLayerGravity(0, Gravity.TOP or Gravity.END)
                    setLayerSize(0, dp(20), dp(20))
                    setLayerInsetTop(0, dp(8))
                    setLayerInsetEnd(0, dp(8))
                }
                setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
            }
        }
        findViewById<View>(R.id.q_other).visibility = View.VISIBLE
        if (mode == MODE_LISTEN && (card is Kanji || Settings.showRomaji(this))) findViewById<View>(R.id.q_romaji).visibility = View.VISIBLE
        findViewById<View>(R.id.q_speak).visibility = if (ttsReady) View.VISIBLE else View.INVISIBLE
        showReadingButtons(card)
        findViewById<Button>(R.id.q_show).isEnabled = true
        findViewById<View>(R.id.q_choices).announceForAccessibility(
            getString(if (choiceGrade == Grade.GOOD) R.string.quiz_choice_good else R.string.quiz_choice_bad)
        )
        speak()
    }

    /** Wrong answers that look plausible: kana of the same script, same group first; kanji already seen first. */
    private fun distractors(card: Card): List<Card> = when (card) {
        is KanaCard -> {
            // じ "ji" and ぢ "ji (di)" sound the same: never offer both
            fun sounds(k: KanaCard) = k.romaji.split(' ', '(', ')').filter { it.isNotEmpty() }.toSet()
            Kana.all.filter { it.katakana == card.katakana && it.char.length == card.char.length && (sounds(it) intersect sounds(card)).isEmpty() }
                .shuffled().sortedBy { if (it.group == card.group) 0 else 1 }
        }
        is Kanji -> (KanjiSrs.seenKanji(this).shuffled() + KanjiData.byLevel(this, card.level).shuffled())
            .filter { it.k != card.k && it.meaningText != card.meaningText && it.mainKana != card.mainKana }.distinctBy { it.k }
        else -> emptyList()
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
        showReadingButtons(card)
        showGrades(card)
        speak()
    }

    /** Raté / Hésité / Bon with their delays; [suggested] (tracing) stands out, the others are dimmed. */
    private fun showGrades(card: Card, suggested: Grade? = null) {
        findViewById<View>(R.id.q_grades).visibility = View.VISIBLE
        mapOf(Grade.AGAIN to R.id.q_again, Grade.HARD to R.id.q_hard, Grade.GOOD to R.id.q_good).forEach { (g, id) ->
            findViewById<View>(id).alpha = if (suggested == null || suggested == g) 1f else 0.45f
        }
        val s = deck.state(this, card.id, mode)
        fun label(g: Grade) = deck.preview(s, g).let {
            when {
                free -> getString(R.string.quiz_free_short)  // nothing is rescheduled
                g == Grade.HARD -> getString(R.string.quiz_next_session)
                it == 0 -> getString(R.string.quiz_now)
                else -> getString(R.string.quiz_days, it)
            }
        }
        // grade on the first line, delay smaller on the second
        fun text(res: Int, g: Grade) = getString(res, label(g)).let { t ->
            android.text.SpannableString(t).apply {
                setSpan(android.text.style.RelativeSizeSpan(0.75f), t.indexOf('\n') + 1, t.length, 0)
            }
        }
        findViewById<Button>(R.id.q_again).text = text(R.string.quiz_again, Grade.AGAIN)
        findViewById<Button>(R.id.q_hard).text = text(R.string.quiz_hard, Grade.HARD)
        findViewById<Button>(R.id.q_good).text = text(R.string.quiz_good, Grade.GOOD)
    }

    /** "音 on" and "訓 kun" next to the sound button, for a kanji whose answer shows; hidden otherwise. */
    private fun showReadingButtons(card: Card?) {
        val k = card as? Kanji
        listOf(R.id.q_speak_on to k?.on, R.id.q_speak_kun to k?.kun).forEach { (id, list) ->
            findViewById<View>(id).visibility = if (ttsReady && !list.isNullOrEmpty()) View.VISIBLE else View.GONE
        }
    }

    /** Readings said one after the other: the 、 makes the voice pause; ひと.つ is said ひとつ, ひと- is said ひと. */
    private fun sayReadings(list: List<String>) {
        tts?.setSpeechRate(1f)
        tts?.speak(list.map { it.replace(".", "").trim('-') }.distinct().joinToString("、"), TextToSpeech.QUEUE_FLUSH, null, "kanji")
    }

    private fun speak(slow: Boolean = false) {
        if (!ttsReady) return
        val card = session.firstOrNull() ?: return
        val text = if (card is Kanji) card.mainKana else card.char
        tts?.setSpeechRate(if (slow) 0.6f else 1f)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kana")
    }

    private fun grade(g: Grade) {
        val card = session.removeAt(0)
        if (!free) deck.answer(this, card.id, g, mode)
        answered++
        if (g == Grade.AGAIN) {
            failedThisSession += card.id
            // Comes back a few cards later in this same session.
            session.add(minOf(3, session.size), card)
        } else if (card.id !in failedThisSession) {
            if (g == Grade.GOOD) firstTryGood++
        }
        if (session.isEmpty() && free) {
            show(R.id.q_done)
            val weak = failedThisSession.mapNotNull { id -> (if (kanjiMode) KanjiData.all(this) else Kana.all).firstOrNull { it.id == id }?.char }
            findViewById<TextView>(R.id.q_done_text).text = listOfNotNull(
                getString(R.string.quiz_free_done, firstTryGood, total),
                weak.takeIf { it.isNotEmpty() }?.let { getString(R.string.quiz_free_weak, it.joinToString("  ")) },
                getString(R.string.quiz_free_unchanged),
            ).joinToString("\n\n")
            findViewById<View>(R.id.q_free_again).visibility = View.VISIBLE
        } else if (session.isEmpty()) {
            findViewById<View>(R.id.q_free_again).visibility = View.GONE
            deck.setSavedSession(this, null)
            show(R.id.q_done)
            deck.finishSession(this)
            val streak = deck.streak(this)
            findViewById<TextView>(R.id.q_done_text).text = listOfNotNull(
                getString(R.string.quiz_done, total, firstTryGood),
                getString(R.string.quiz_streak, streak),
                getString(R.string.quiz_new_record).takeIf { streak > 1 && streak >= deck.best(this) },
            ).joinToString("\n\n")
        } else { if (!free) saveSession(); showCard() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
