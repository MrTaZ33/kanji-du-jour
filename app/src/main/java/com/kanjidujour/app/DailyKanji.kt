package com.kanjidujour.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class HistoryEntry(val date: String, val kanji: String)

/**
 * Keeps track of the chosen JLPT levels, the position in each level and the
 * kanji of the day. The kanji changes once per calendar day, taking the chosen
 * levels in turn; a level starts again from its first kanji after its last one.
 */
object DailyKanji {
    private const val PREFS = "daily"
    private const val KEY_LEVEL = "level"     // single level chosen before 2.3.0
    private const val KEY_LEVELS = "levels"
    private const val KEY_TURN = "turn"
    private const val KEY_INDEX = "index_"   // + level
    private const val KEY_DATE = "date"
    private const val KEY_TODAY = "today"
    private const val KEY_HISTORY = "history"
    private const val MAX_HISTORY = 2000

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Chosen levels, N5 first. Defaults to the single level of older versions. */
    fun levels(ctx: Context): List<Int> =
        prefs(ctx).getStringSet(KEY_LEVELS, null)?.map { it.toInt() }?.sortedDescending()
            ?: listOf(prefs(ctx).getInt(KEY_LEVEL, 5))

    /** Number of kanji already shown in the current pass of [level]. */
    fun position(ctx: Context, level: Int): Int = prefs(ctx).getInt(KEY_INDEX + level, 0)

    /** Today's kanji, picking a new one if the day changed. */
    @Synchronized
    fun today(ctx: Context): Kanji {
        val p = prefs(ctx)
        val todayStr = LocalDate.now().toString()
        val stored = p.getString(KEY_TODAY, null)?.let { KanjiData.find(ctx, it) }
        if (stored != null && p.getString(KEY_DATE, null) == todayStr && stored.level in levels(ctx)) {
            return stored
        }
        return pickNext(ctx, todayStr)
    }

    /** Change the chosen levels. Today's kanji is replaced only if its level is no longer chosen. */
    @Synchronized
    fun setLevels(ctx: Context, levels: Set<Int>) {
        require(levels.isNotEmpty() && levels.all { it in 1..5 })
        prefs(ctx).edit().putStringSet(KEY_LEVELS, levels.map { it.toString() }.toSet()).apply()
        val stored = prefs(ctx).getString(KEY_TODAY, null)?.let { KanjiData.find(ctx, it) }
        if (stored == null || stored.level !in levels) pickNext(ctx, LocalDate.now().toString())
    }

    private fun pickNext(ctx: Context, dateStr: String): Kanji {
        val p = prefs(ctx)
        val levels = levels(ctx)
        val turn = p.getInt(KEY_TURN, 0)
        val lvl = levels[turn % levels.size]
        val list = KanjiData.byLevel(ctx, lvl)
        val idx = p.getInt(KEY_INDEX + lvl, 0) % list.size
        val k = list[idx]
        val history = history(ctx).toMutableList()
        // replace an entry from the same day (e.g. after a level change)
        if (history.firstOrNull()?.date == dateStr) history.removeAt(0)
        history.add(0, HistoryEntry(dateStr, k.k))
        p.edit()
            .putInt(KEY_INDEX + lvl, (idx + 1) % list.size)
            .putInt(KEY_TURN, (turn + 1) % 60)  // 60 is a multiple of every selection size (1 to 5)
            .putString(KEY_DATE, dateStr)
            .putString(KEY_TODAY, k.k)
            .putString(KEY_HISTORY, encode(history.take(MAX_HISTORY)))
            .apply()
        return k
    }

    fun history(ctx: Context): List<HistoryEntry> {
        val raw = prefs(ctx).getString(KEY_HISTORY, null) ?: return emptyList()
        val arr = JSONArray(raw)
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            HistoryEntry(o.getString("d"), o.getString("k"))
        }
    }

    private fun encode(list: List<HistoryEntry>): String {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("d", it.date).put("k", it.kanji)) }
        return arr.toString()
    }
}
