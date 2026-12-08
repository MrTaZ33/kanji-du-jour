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
) {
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
            )
        }
    }
}
