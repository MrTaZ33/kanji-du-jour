package com.kanjidujour.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

enum class Grade { AGAIN, HARD, GOOD }

/** Spaced-repetition state of one card. */
data class CardState(
    var reps: Int = 0,          // successful answers in a row
    var interval: Int = 0,      // days
    var ease: Double = 2.5,
    var due: Long = 0,          // epoch day
    var lapses: Int = 0,
    var seen: Boolean = false,
)

/** Anything a deck can quiz: a kana or a kanji. */
interface Card {
    val id: String
    val char: String
}

/**
 * Simple Anki-like scheduler, one instance per deck (own preferences and save file):
 *  - Raté   : back in the same session and in the next ones; starts over; the card gets harder.
 *  - Hésité : back in the next session (today, or tomorrow once today's are done); interval kept.
 *  - Bon    : interval grows (1 d, 4 d, then × ease ≈ 2.5).
 */
abstract class Deck<C : Card>(val prefsName: String, private val file: String) {
    companion object {
        /** "Sessions par jour" set to ∞: sessionsLeft stays huge, the counts are not shown. */
        const val UNLIMITED = Int.MAX_VALUE
    }

    protected fun prefs(ctx: Context) = ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private fun today(): Long = LocalDate.now().toEpochDay()

    /** Cards this deck can show, in learning order. */
    abstract fun enabledCards(ctx: Context): List<C>

    // ---------------------------------------------------------------- settings
    fun newPerDay(ctx: Context) = prefs(ctx).getInt("new_per_day", 10)
    fun setNewPerDay(ctx: Context, v: Int) = prefs(ctx).edit().putInt("new_per_day", v).apply()
    fun maxSessions(ctx: Context) = prefs(ctx).getInt("max_sessions", 1)
    fun unlimited(ctx: Context) = maxSessions(ctx) == UNLIMITED
    fun setMaxSessions(ctx: Context, v: Int) = prefs(ctx).edit().putInt("max_sessions", v).apply()
    /** Minimum pause between two sessions, in minutes; 0 = none. */
    fun sessionGap(ctx: Context) = prefs(ctx).getInt("session_gap", 0)
    fun setSessionGap(ctx: Context, v: Int) { prefs(ctx).edit().putInt("session_gap", v).apply(); Updater.scheduleQuizReady(ctx) }
    /** Notification when the pause is over and a new session can start. */
    fun readyNotifOn(ctx: Context) = prefs(ctx).getBoolean("ready_notif", false)
    fun setReadyNotifOn(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("ready_notif", v).apply(); Updater.scheduleQuizReady(ctx) }
    /** When the current pause ends, or null if no notification is due. */
    fun readyAt(ctx: Context): Long? {
        val at = prefs(ctx).getLong("last_session_at", 0) + sessionGap(ctx) * 60_000L
        return at.takeIf { readyNotifOn(ctx) && sessionGap(ctx) > 0 && sessionsLeft(ctx) > 0 && it > System.currentTimeMillis() }
    }

    /** Milliseconds left before the next session may start; 0 when it can start now. */
    fun waitMillis(ctx: Context): Long {
        val gap = sessionGap(ctx)
        if (gap == 0) return 0
        return max(0L, prefs(ctx).getLong("last_session_at", 0) + gap * 60_000L - System.currentTimeMillis())
    }
    /** Each card in a font drawn at random among the quiz fonts (res/font/quiz_*). */
    fun multiFontOn(ctx: Context) = prefs(ctx).getBoolean("multi_font", false)
    fun setMultiFontOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("multi_font", v).apply()
    /** "Par l'écrit" kanji cards: the meaning above the reading (off: the reading alone, the meaning comes with the answer). */
    fun reverseMeaningOn(ctx: Context) = prefs(ctx).getBoolean("reverse_meaning", true)
    fun setReverseMeaningOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("reverse_meaning", v).apply()

    /**
     * Session types allowed (QuizActivity.MODE_*): classic, reverse (pick among 4), tracing.
     * Each session takes one of them at random. "reverse" is the key of the 2.20 switch.
     */
    fun modeOn(ctx: Context, m: Int) = prefs(ctx).getBoolean(MODE_KEYS[m], m == 0)
    fun setModeOn(ctx: Context, m: Int, v: Boolean) = prefs(ctx).edit().putBoolean(MODE_KEYS[m], v).apply()
    fun pickMode(ctx: Context) = MODE_KEYS.indices.filter { modeOn(ctx, it) }.ifEmpty { listOf(0) }.random()
    /** Type of the next session, drawn once so that the counts shown before it match it. */
    fun nextMode(ctx: Context): Int {
        val m = prefs(ctx).getInt("next_mode", -1)
        if (m >= 0 && modeOn(ctx, m)) return m
        return pickMode(ctx).also { prefs(ctx).edit().putInt("next_mode", it).apply() }
    }
    /** Session types this deck offers (QuizActivity.MODE_*): all but the radical one. */
    open val modes: List<Int> = listOf(0, 1, 2, 3)
    /** Session type whose progress the quiz grids show, kept across launches; null = total of all types. */
    fun gridMode(ctx: Context): Int? = prefs(ctx).getInt("grid_mode", -1).takeIf { it >= 0 }
    fun setGridMode(ctx: Context, m: Int?) = prefs(ctx).edit().putInt("grid_mode", m ?: -1).apply()
    /** Session types to show progress for: switched on, or already practised. */
    fun modesShown(ctx: Context) = MODE_KEYS.indices.filter { modeOn(ctx, it) || states(ctx, it).isNotEmpty() }
    private val MODE_KEYS = listOf("mode_classic", "reverse", "mode_trace", "mode_listen", "mode_radical")
    /** The unfinished session (JSON, see QuizActivity), for today only: a new day starts afresh. */
    fun savedSession(ctx: Context): String? = prefs(ctx).takeIf { it.getLong("saved_day", -1) == today() }?.getString("saved_session", null)
    fun setSavedSession(ctx: Context, v: String?) =
        prefs(ctx).edit().putString("saved_session", v).putLong("saved_day", today()).apply()
    fun randomOn(ctx: Context) = prefs(ctx).getBoolean("random", false)
    fun setRandomOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("random", v).apply()


    // ---------------------------------------------------------------- storage
    // One save file per session type: each type has its own progress. Classic keeps the file of before 2.36.
    private val cache = arrayOfNulls<MutableMap<String, CardState>>(MODE_KEYS.size)
    private fun fileOf(mode: Int) = if (mode == 0) file else file.removeSuffix(".json") + "_m$mode.json"

    @Synchronized
    fun states(ctx: Context, mode: Int = 0): MutableMap<String, CardState> = cache[mode] ?: load(ctx, mode).also { cache[mode] = it }

    private fun load(ctx: Context, mode: Int): MutableMap<String, CardState> {
        val f = File(ctx.filesDir, fileOf(mode))
        val map = mutableMapOf<String, CardState>()
        if (!f.exists()) return map
        runCatching {
            val o = JSONObject(f.readText())
            o.keys().forEach { id ->
                val c = o.getJSONObject(id)
                map[id] = CardState(c.getInt("r"), c.getInt("i"), c.getDouble("e"), c.getLong("d"), c.getInt("l"), true)
            }
        }
        return map
    }

    @Synchronized
    private fun save(ctx: Context, mode: Int) {
        val o = JSONObject()
        states(ctx, mode).forEach { (id, s) ->
            if (s.seen) o.put(id, JSONObject().put("r", s.reps).put("i", s.interval).put("e", s.ease).put("d", s.due).put("l", s.lapses))
        }
        val tmp = File(ctx.filesDir, "${fileOf(mode)}.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(File(ctx.filesDir, fileOf(mode)))
    }

    fun state(ctx: Context, id: String, mode: Int = 0): CardState = states(ctx, mode).getOrPut(id) { CardState() }

    // ---------------------------------------------------------------- session
    fun dueCards(ctx: Context, mode: Int = nextMode(ctx)): List<C> {
        val t = today()
        return enabledCards(ctx).filter { states(ctx, mode)[it.id]?.let { s -> s.seen && s.due <= t } == true }
    }

    /** Sessions finished today. */
    fun sessionsToday(ctx: Context): Int {
        val p = prefs(ctx)
        return if (p.getLong("session_day", -1) == today()) p.getInt("session_count", 0) else 0
    }

    fun sessionsLeft(ctx: Context) = max(0, maxSessions(ctx) - sessionsToday(ctx))

    /** Cards the next session would hold; 0 once today's sessions are used up or during the pause. */
    fun todayCount(ctx: Context) = if (sessionsLeft(ctx) == 0 || waitMillis(ctx) > 0) 0 else nextSession(ctx).let { it.first.size + it.second.size }

    /**
     * The next session: at most [newPerDay] cards ("cartes par session"). Reviews come first, the most
     * overdue first; the rest wait for a later session. New cards fill the places left.
     */
    fun nextSession(ctx: Context, mode: Int = nextMode(ctx)): Pair<List<C>, List<C>> {
        val size = newPerDay(ctx)
        val due = dueCards(ctx, mode).sortedBy { states(ctx, mode)[it.id]?.due ?: 0 }.take(size)
        val unseen = enabledCards(ctx).filter { states(ctx, mode)[it.id]?.seen != true }
        return due to (if (randomOn(ctx)) unseen.shuffled() else unseen).take(size - due.size)
    }

    /** The next session's cards: reviews (shuffled), then new cards in learning order; all mixed in random mode. */
    fun buildSession(ctx: Context, mode: Int = nextMode(ctx)): MutableList<C> {
        val (due, new) = nextSession(ctx, mode)
        val cards = due.shuffled() + new
        return (if (randomOn(ctx)) cards.shuffled() else cards).toMutableList()
    }

    /**
     * "Session libre": cards already seen in [mode], graded without touching the schedule. About half are the
     * weakest (most lapses, then due soonest), the rest drawn at random among the other seen cards; all shuffled.
     */
    fun freeSession(ctx: Context, mode: Int): MutableList<C> {
        val st = states(ctx, mode)
        val seen = enabledCards(ctx).filter { st[it.id]?.seen == true }
        val size = newPerDay(ctx)
        val weak = seen.sortedWith(compareByDescending<C> { st[it.id]!!.lapses }.thenBy { st[it.id]!!.due }).take((size + 1) / 2)
        return (weak + (seen - weak.toSet()).shuffled().take(size - weak.size)).shuffled().toMutableList()
    }

    /** Modes on in the settings where a free session has cards. */
    fun freeModes(ctx: Context): List<Int> {
        val ids = enabledCards(ctx).map { it.id }
        return modes.filter { m -> modeOn(ctx, m) && ids.any { states(ctx, m)[it]?.seen == true } }
    }

    /** Days until the card comes back for each grade (0 = again today, in a later session). */
    fun preview(s: CardState, g: Grade): Int = when (g) {
        Grade.AGAIN, Grade.HARD -> 0
        Grade.GOOD -> when (s.reps) { 0 -> 1; 1 -> 4; else -> max(s.interval + 2, (s.interval * s.ease).roundToInt()) }
    }

    fun answer(ctx: Context, id: String, g: Grade, mode: Int = 0) {
        val s = state(ctx, id, mode)
        s.seen = true
        when (g) {
            Grade.AGAIN -> {
                s.reps = 0; s.interval = 0; s.lapses++
                s.ease = max(1.3, s.ease - 0.2)
                s.due = today()
            }
            Grade.HARD -> {
                // due today: not again in this session, but in the next one
                s.ease = max(1.3, s.ease - 0.15)
                s.due = today()
            }
            Grade.GOOD -> {
                s.interval = preview(s, g); s.reps++
                s.due = today() + s.interval
            }
        }
        save(ctx, mode)
    }

    // ---------------------------------------------------------------- streak
    /** Days (epoch days) with a finished session, the last 60 at most. */
    private fun studyDays(ctx: Context): Set<Long> {
        val p = prefs(ctx)
        p.getStringSet("days", null)?.let { set -> return set.map { it.toLong() }.toSet() }
        // before 2.11.0 only the streak length and its last day were stored
        val last = p.getLong("streak_day", -10)
        return (0 until p.getInt("streak", 0)).map { last - it }.toSet()
    }

    /** Call when a session ends: counts it and marks today as studied. */
    fun finishSession(ctx: Context) {
        val t = today()
        val days = (studyDays(ctx) + t).filter { it > t - 60 }.map { it.toString() }.toSet()
        val p = prefs(ctx)
        p.edit().putStringSet("days", days)
            .putLong("session_day", t).putInt("session_count", sessionsToday(ctx) + 1)
            .putLong("last_session_at", System.currentTimeMillis()).remove("next_mode").apply()
        p.edit().putInt("best", best(ctx)).apply()
        Updater.scheduleQuizReady(ctx)
    }

    /** Days in a row with a finished session, ending today or yesterday. */
    fun streak(ctx: Context): Int {
        val days = studyDays(ctx)
        var day = if (today() in days) today() else today() - 1
        var n = 0
        while (day in days) { n++; day-- }
        return n
    }

    fun best(ctx: Context) = max(prefs(ctx).getInt("best", 0), streak(ctx))
    fun studiedToday(ctx: Context) = today() in studyDays(ctx)


    /**
     * 0 = never seen, 1 = learning, 2 = known (interval ≥ 7 d), 3 = mastered (≥ 21 d).
     * In session type [mode]; without one, the best of all types.
     */
    fun level(ctx: Context, id: String, mode: Int? = null): Int =
        if (mode == null) MODE_KEYS.indices.maxOf { level(ctx, id, it) } else level(states(ctx, mode)[id])

    private fun level(s: CardState?): Int {
        if (s == null) return 0
        if (!s.seen) return 0
        return when {
            s.interval >= 21 -> 3
            s.interval >= 7 -> 2
            else -> 1
        }
    }

    fun reset(ctx: Context) {
        synchronized(this) { cache.fill(null) }
        MODE_KEYS.indices.forEach { File(ctx.filesDir, fileOf(it)).delete() }
        prefs(ctx).edit().remove("new_day").remove("new_count").remove("streak").remove("streak_day")
            .remove("days").remove("best").remove("session_day").remove("session_count")
            .remove("last_session_at").remove("saved_session").remove("next_mode").apply()
    }
}

/** Kana deck, with its own settings (scripts, categories, daily reminder). */
object Srs : Deck<KanaCard>("quiz", "kana_srs.json") {
    fun hiraganaOn(ctx: Context) = prefs(ctx).getBoolean("hira", true)
    fun setHiraganaOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("hira", v).apply()
    fun katakanaOn(ctx: Context) = prefs(ctx).getBoolean("kata", true)
    fun setKatakanaOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("kata", v).apply()
    /** Category [g] of one script; until set, it keeps the value of the shared switch of before 2.21.0. */
    fun groupOn(ctx: Context, kata: Boolean, g: Int) =
        prefs(ctx).getBoolean(groupKey(kata, g), prefs(ctx).getBoolean("group_$g", true))
    fun setGroupOn(ctx: Context, kata: Boolean, g: Int, v: Boolean) = prefs(ctx).edit().putBoolean(groupKey(kata, g), v).apply()
    private fun groupKey(kata: Boolean, g: Int) = if (kata) "group_k_$g" else "group_h_$g"
    /** Evening warning when a streak would end at midnight; for both quizzes. */
    fun streakWarnOn(ctx: Context) = prefs(ctx).getBoolean("streak_warn", true)
    fun setStreakWarnOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("streak_warn", v).apply()
    fun reminderOn(ctx: Context) = prefs(ctx).getBoolean("reminder", false)
    fun setReminderOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("reminder", v).apply()
    /** Reminder time, in minutes after midnight. */
    fun reminderMinutes(ctx: Context) = prefs(ctx).getInt("reminder_min", 19 * 60)
    fun setReminderMinutes(ctx: Context, v: Int) = prefs(ctx).edit().putInt("reminder_min", v).apply()

    override fun enabledCards(ctx: Context) = Kana.all.filter {
        (if (it.katakana) katakanaOn(ctx) else hiraganaOn(ctx)) && groupOn(ctx, it.katakana, it.group)
    }
}

/**
 * Kanji deck: the kanji already shown as kanji of the day, oldest first.
 * Locked until [UNLOCK_AT] kanji have been seen: enough for a first session of mixed cards.
 */
object KanjiSrs : Deck<Kanji>("kanji_quiz", "kanji_srs.json") {
    const val UNLOCK_AT = 15
    override val modes = listOf(0, 1, 2, 3, 4)
    fun seenCount(ctx: Context) = DailyKanji.history(ctx).map { it.kanji }.distinct().size
    fun unlocked(ctx: Context) = seenCount(ctx) >= UNLOCK_AT

    override fun enabledCards(ctx: Context): List<Kanji> = if (unlocked(ctx)) seenKanji(ctx) else emptyList()

    /** Kanji shown as kanji of the day, oldest first, quiz unlocked or not. */
    fun seenKanji(ctx: Context): List<Kanji> {
        val byChar = KanjiData.all(ctx).associateBy { it.k }
        return DailyKanji.history(ctx).asReversed().map { it.kanji }.distinct().mapNotNull { byChar[it] }
    }
}
