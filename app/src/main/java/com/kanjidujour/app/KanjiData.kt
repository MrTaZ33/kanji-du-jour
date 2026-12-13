package com.kanjidujour.app

import android.content.Context
import org.json.JSONArray

data class Kanji(
    val k: String,
    val level: Int,
    val strokes: Int,
    val mainWord: String,
    val mainKana: String,
    val mainRomaji: String,
    val on: List<String>,
    val kun: List<String>,
    val meanings: List<String>,
    val exWord: String,
    val exKana: String,
    val exRomaji: String,
    val exTr: String,              // translation of exWord, "en:" prefix when only English exists
    val more: List<List<String>>,  // other common words: [word, kana, romaji, translation]
    val radical: String,
    val radicalFr: String,
    val radicalForm: String,       // the radical as drawn in this kanji: 氵 for 水 in 海
    val families: List<String>,    // reading families "青|せい": sound part and the on reading it gives
    val grade: Int,                // 1-6 primary school, 8 secondary, 9-10 names; 0 unknown
    val freq: Int,                 // rank in newspapers, 9999 when unknown
) : Card {
    override val id: String get() = "j:$k"
    override val char: String get() = k
    val meaningText: String get() = meanings.joinToString(", ")
}

/** All JLPT kanji, loaded once from assets/kanji.json (ordered by level, then frequency). */
object KanjiData {
    @Volatile private var cache: List<Kanji>? = null

    fun all(ctx: Context): List<Kanji> = cache ?: synchronized(this) {
        cache ?: load(ctx).also { cache = it }
    }

    fun byLevel(ctx: Context, level: Int): List<Kanji> = all(ctx).filter { it.level == level }

    fun find(ctx: Context, k: String): Kanji? = all(ctx).firstOrNull { it.k == k }

    private fun load(ctx: Context): List<Kanji> {
        val text = ctx.assets.open("kanji.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val arr = JSONArray(text)
        fun JSONArray.strings() = List(length()) { getString(it) }
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Kanji(
                k = o.getString("k"),
                level = o.getInt("lvl"),
                strokes = o.optInt("strokes"),
                mainWord = o.getString("mainWord"),
                mainKana = o.getString("mainKana"),
                mainRomaji = o.getString("mainRomaji"),
                on = o.getJSONArray("on").strings(),
                kun = o.getJSONArray("kun").strings(),
                meanings = o.getJSONArray("fr").strings(),
                exWord = o.getString("exWord"),
                exKana = o.getString("exKana"),
                exRomaji = o.getString("exRomaji"),
                exTr = o.optString("exTr"),
                more = o.optJSONArray("more")?.let { a -> List(a.length()) { a.getJSONArray(it).strings() } }.orEmpty(),
                radical = o.optString("rad"),
                radicalFr = o.optString("radFr"),
                radicalForm = o.optString("radV").ifEmpty { o.optString("rad") },
                families = o.optJSONArray("fam")?.strings().orEmpty(),
                grade = o.optInt("grade"),
                freq = o.optInt("freq", 9999),
            )
        }
    }
}
