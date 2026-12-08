package com.kanjidujour.app

/** One flashcard: a hiragana or katakana character (or combination). */
data class KanaCard(
    override val id: String,          // "h:あ" or "k:ア"
    override val char: String,
    val romaji: String,
    val katakana: Boolean,
    val group: Int,          // index in Kana.GROUP_NAMES
) : Card {
    /** The same sound in the other script (あ <-> ア). */
    val counterpart: String get() = if (katakana) Kana.toHiragana(char) else Kana.toKatakana(char)
}

object Kana {
    private val BASE = listOf(
        "あ" to "a", "い" to "i", "う" to "u", "え" to "e", "お" to "o",
        "か" to "ka", "き" to "ki", "く" to "ku", "け" to "ke", "こ" to "ko",
        "さ" to "sa", "し" to "shi", "す" to "su", "せ" to "se", "そ" to "so",
        "た" to "ta", "ち" to "chi", "つ" to "tsu", "て" to "te", "と" to "to",
        "な" to "na", "に" to "ni", "ぬ" to "nu", "ね" to "ne", "の" to "no",
        "は" to "ha", "ひ" to "hi", "ふ" to "fu", "へ" to "he", "ほ" to "ho",
        "ま" to "ma", "み" to "mi", "む" to "mu", "め" to "me", "も" to "mo",
        "や" to "ya", "ゆ" to "yu", "よ" to "yo",
        "ら" to "ra", "り" to "ri", "る" to "ru", "れ" to "re", "ろ" to "ro",
        "わ" to "wa", "を" to "wo (o)", "ん" to "n",
    )
    private val ACCENTS = listOf(
        "が" to "ga", "ぎ" to "gi", "ぐ" to "gu", "げ" to "ge", "ご" to "go",
        "ざ" to "za", "じ" to "ji", "ず" to "zu", "ぜ" to "ze", "ぞ" to "zo",
        "だ" to "da", "ぢ" to "ji (di)", "づ" to "zu (du)", "で" to "de", "ど" to "do",
        "ば" to "ba", "び" to "bi", "ぶ" to "bu", "べ" to "be", "ぼ" to "bo",
        "ぱ" to "pa", "ぴ" to "pi", "ぷ" to "pu", "ぺ" to "pe", "ぽ" to "po",
    )
    private fun digraphs(vararg rows: Pair<String, String>) = rows.flatMap { (c, r) ->
        listOf("ゃ" to "a", "ゅ" to "u", "ょ" to "o").map { (s, v) -> c + s to r + v }
    }
    private val DIGRAPHS = digraphs(
        "き" to "ky", "し" to "sh", "ち" to "ch", "に" to "ny", "ひ" to "hy", "み" to "my", "り" to "ry",
    )
    private val DIGRAPHS_DIACRITIC = digraphs("ぎ" to "gy", "じ" to "j", "び" to "by", "ぴ" to "py")

    val GROUP_NAMES = listOf("Monographes", "Monographes diacritiques", "Digrammes", "Digrammes diacritiques")

    fun toKatakana(s: String) = s.map { if (it in 'ぁ'..'ゖ') it + 0x60 else it }.joinToString("")
    fun toHiragana(s: String) = s.map { if (it in 'ァ'..'ヶ') it - 0x60 else it }.joinToString("")

    /** All cards, in learning order of GROUP_NAMES (hiragana before katakana). */
    val all: List<KanaCard> by lazy {
        val groups = listOf(BASE, ACCENTS, DIGRAPHS, DIGRAPHS_DIACRITIC)
        buildList {
            groups.forEachIndexed { g, list ->
                list.forEach { (c, r) -> add(KanaCard("h:$c", c, r, false, g)) }
                list.forEach { (c, r) -> add(KanaCard("k:${toKatakana(c)}", toKatakana(c), r, true, g)) }
            }
        }
    }

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
