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
 *  - Raté   : back in the same session, then tomorrow; the card gets harder.
 *  - Hésité : comes back sooner than with "Bon" (interval × 1.2).
 *  - Bon    : interval grows (2 d, 4 d, then × ease ≈ 2.5).
 */
abstract class Deck<C : Card>(private val prefsName: String, private val file: String) {
    protected fun prefs(ctx: Context) = ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private fun today(): Long = LocalDate.now().toEpochDay()

    /** Cards this deck can show, in learning order. */
    abstract fun enabledCards(ctx: Context): List<C>

    // ---------------------------------------------------------------- settings
    fun newPerDay(ctx: Context) = prefs(ctx).getInt("new_per_day", 10)
    fun setNewPerDay(ctx: Context, v: Int) = prefs(ctx).edit().putInt("new_per_day", v).apply()
    fun randomOn(ctx: Context) = prefs(ctx).getBoolean("random", false)
    fun setRandomOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("random", v).apply()


    // ---------------------------------------------------------------- storage
    @Volatile private var cache: MutableMap<String, CardState>? = null

    @Synchronized
    fun states(ctx: Context): MutableMap<String, CardState> = cache ?: load(ctx).also { cache = it }

    private fun load(ctx: Context): MutableMap<String, CardState> {
        val f = File(ctx.filesDir, file)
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
    private fun save(ctx: Context) {
        val o = JSONObject()
        states(ctx).forEach { (id, s) ->
            if (s.seen) o.put(id, JSONObject().put("r", s.reps).put("i", s.interval).put("e", s.ease).put("d", s.due).put("l", s.lapses))
        }
        val tmp = File(ctx.filesDir, "$file.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(File(ctx.filesDir, file))
    }

    fun state(ctx: Context, id: String): CardState = states(ctx).getOrPut(id) { CardState() }

    // ---------------------------------------------------------------- session
    /** New cards already introduced today. */
    fun newToday(ctx: Context): Int {
        val p = prefs(ctx)
        return if (p.getLong("new_day", -1) == today()) p.getInt("new_count", 0) else 0
    }

    private fun countNewToday(ctx: Context) {
        prefs(ctx).edit().putLong("new_day", today()).putInt("new_count", newToday(ctx) + 1).apply()
    }

    fun dueCards(ctx: Context): List<C> {
        val t = today()
        return enabledCards(ctx).filter { states(ctx)[it.id]?.let { s -> s.seen && s.due <= t } == true }
    }

    fun newCards(ctx: Context): List<C> {
        val left = max(0, newPerDay(ctx) - newToday(ctx))
        val unseen = enabledCards(ctx).filter { states(ctx)[it.id]?.seen != true }
        return (if (randomOn(ctx)) unseen.shuffled() else unseen).take(left)
    }

    /** Today's cards: reviews first (shuffled), then new cards in learning order; all mixed in random mode. */
    fun buildSession(ctx: Context): MutableList<C> {
        val cards = dueCards(ctx).shuffled() + newCards(ctx)
        return (if (randomOn(ctx)) cards.shuffled() else cards).toMutableList()
    }

    /** Days until the card comes back for each grade (0 = again today). */
    fun preview(s: CardState, g: Grade): Int = when (g) {
        Grade.AGAIN -> 0
        Grade.HARD -> when (s.reps) { 0 -> 1; 1 -> 2; else -> max(s.interval + 1, (s.interval * 1.2).roundToInt()) }
        Grade.GOOD -> when (s.reps) { 0 -> 2; 1 -> 4; else -> max(s.interval + 2, (s.interval * s.ease).roundToInt()) }
    }

    fun answer(ctx: Context, id: String, g: Grade) {
        val s = state(ctx, id)
        if (!s.seen) { s.seen = true; countNewToday(ctx) }
        when (g) {
            Grade.AGAIN -> {
                s.reps = 0; s.interval = 0; s.lapses++
                s.ease = max(1.3, s.ease - 0.2)
                s.due = today()
            }
            Grade.HARD -> {
                s.interval = preview(s, g); s.reps++
                s.ease = max(1.3, s.ease - 0.15)
                s.due = today() + s.interval
            }
            Grade.GOOD -> {
                s.interval = preview(s, g); s.reps++
                s.due = today() + s.interval
            }
        }
        save(ctx)
        markStudied(ctx)
    }

    // ---------------------------------------------------------------- streak
    private fun markStudied(ctx: Context) {
        val p = prefs(ctx)
        val last = p.getLong("streak_day", -10)
        val t = today()
        if (last == t) return
        val streak = if (last == t - 1) p.getInt("streak", 0) + 1 else 1
        p.edit().putLong("streak_day", t).putInt("streak", streak).apply()
    }

    fun streak(ctx: Context): Int {
        val p = prefs(ctx)
        val last = p.getLong("streak_day", -10)
        return if (last >= today() - 1) p.getInt("streak", 0) else 0
    }

    /** 0 = never seen, 1 = learning, 2 = known (interval ≥ 7 d), 3 = mastered (≥ 21 d). */
    fun level(ctx: Context, id: String): Int {
        val s = states(ctx)[id] ?: return 0
        if (!s.seen) return 0
        return when {
            s.interval >= 21 -> 3
            s.interval >= 7 -> 2
            else -> 1
        }
    }

    fun reset(ctx: Context) {
        synchronized(this) { cache = mutableMapOf() }
        File(ctx.filesDir, file).delete()
        prefs(ctx).edit().remove("new_day").remove("new_count").remove("streak").remove("streak_day").apply()
    }
}

/** Kana deck, with its own settings (scripts, categories, daily reminder). */
object Srs : Deck<KanaCard>("quiz", "kana_srs.json") {
    fun hiraganaOn(ctx: Context) = prefs(ctx).getBoolean("hira", true)
    fun setHiraganaOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("hira", v).apply()
    fun katakanaOn(ctx: Context) = prefs(ctx).getBoolean("kata", true)
    fun setKatakanaOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("kata", v).apply()
    fun groupOn(ctx: Context, g: Int) = prefs(ctx).getBoolean("group_$g", true)
    fun setGroupOn(ctx: Context, g: Int, v: Boolean) = prefs(ctx).edit().putBoolean("group_$g", v).apply()
    fun reminderOn(ctx: Context) = prefs(ctx).getBoolean("reminder", false)
    fun setReminderOn(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("reminder", v).apply()
    /** Reminder time, in minutes after midnight. */
    fun reminderMinutes(ctx: Context) = prefs(ctx).getInt("reminder_min", 19 * 60)
    fun setReminderMinutes(ctx: Context, v: Int) = prefs(ctx).edit().putInt("reminder_min", v).apply()

    override fun enabledCards(ctx: Context) = Kana.all.filter {
        (if (it.katakana) katakanaOn(ctx) else hiraganaOn(ctx)) && groupOn(ctx, it.group)
    }
}

/**
 * Kanji deck: the kanji already shown as kanji of the day, oldest first.
 * Locked until as many kanji have been seen as the whole N5 level holds.
 */
object KanjiSrs : Deck<Kanji>("kanji_quiz", "kanji_srs.json") {
    fun unlockAt(ctx: Context) = KanjiData.byLevel(ctx, 5).size
    fun seenCount(ctx: Context) = DailyKanji.history(ctx).map { it.kanji }.distinct().size
    fun unlocked(ctx: Context) = seenCount(ctx) >= unlockAt(ctx)

    override fun enabledCards(ctx: Context): List<Kanji> {
        if (!unlocked(ctx)) return emptyList()
        val byChar = KanjiData.all(ctx).associateBy { it.k }
        return DailyKanji.history(ctx).asReversed().map { it.kanji }.distinct().mapNotNull { byChar[it] }
    }
}
