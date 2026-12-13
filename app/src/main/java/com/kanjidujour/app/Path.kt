package com.kanjidujour.app

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity

/**
 * The lessons as a path: each step opens when the user's progress makes it useful,
 * and carries a stamp: 0 not opened, 1 read, 2 exercises done, 3 mastered. A step once read never locks again.
 */
class Step(
    val key: String,
    val mark: String,
    val title: String,
    val sub: String,
    /** Null when open, else what is missing ("S'ouvre à 40 kanji vus (encore 12)"). */
    val lock: String?,
    val stamp: Int,
    val open: (AppCompatActivity) -> Unit,
)

object Path {
    const val KANA_BASICS = 30   // hiragana monographs seen before the first lessons
    const val RADICALS_AT = 15   // kanji seen, as for the kanji quiz
    const val FAMILIES_AT = 40
    const val GRAMMAR_HELD = 6   // exercises of the previous lesson passed twice in review
    const val RADICAL_DONE = 10  // right answers in "Retrouver la clé"
    const val RADICAL_MASTERED = 50
    const val FAMILIES_DONE = 5  // families opened
    const val FAMILIES_MASTERED = 20

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lessons", Context.MODE_PRIVATE)
    fun read(ctx: Context, key: String) = prefs(ctx).getBoolean("read_$key", false)
    fun markRead(ctx: Context, key: String) = prefs(ctx).edit().putBoolean("read_$key", true).apply()

    fun radicalRight(ctx: Context) = prefs(ctx).getInt("radical_right", 0)
    fun addRadicalRight(ctx: Context) = prefs(ctx).edit().putInt("radical_right", radicalRight(ctx) + 1).apply()

    fun familiesOpened(ctx: Context): Set<String> = prefs(ctx).getStringSet("families_opened", emptySet())!!
    fun markFamilyOpened(ctx: Context, g: Group) =
        prefs(ctx).edit().putStringSet("families_opened", familiesOpened(ctx) + "${g.form}|${g.label}").apply()

    fun longBest(ctx: Context) = prefs(ctx).getInt("long_best", 0)
    fun setLongScore(ctx: Context, score: Int) =
        prefs(ctx).edit().putBoolean("long_done", true).putInt("long_best", maxOf(score, longBest(ctx))).apply()

    private fun hiraganaSeen(ctx: Context) = Kana.all.count { !it.katakana && it.group == 0 && Srs.level(ctx, it.id) >= 1 }

    private fun stamp(ctx: Context, key: String, done: Boolean, mastered: Boolean) = when {
        mastered -> 3
        done -> 2
        read(ctx, key) -> 1
        else -> 0
    }

    fun steps(ctx: Context): List<Step> {
        val seen = KanjiSrs.seenCount(ctx)
        val kana = hiraganaSeen(ctx)
        val kanaLock = if (kana >= KANA_BASICS) null else ctx.getString(R.string.path_lock_kana, KANA_BASICS, KANA_BASICS - kana)
        fun kanjiLock(at: Int) = if (seen >= at) null else ctx.getString(R.string.path_lock_kanji, at, at - seen)
        val lessons = Grammar.lessons(ctx)

        fun grammar(n: Int): Step {
            val l = lessons[n]
            val key = "grammar_$n"
            val lock = when {
                n == 0 -> kanaLock
                Grammar.done(ctx, n - 1) -> lessons[n - 1].cards.count { (GrammarSrs.states(ctx)[it.id]?.reps ?: 0) >= 2 }
                    .let { if (it >= GRAMMAR_HELD) null else ctx.getString(R.string.path_lock_grammar_held, GRAMMAR_HELD - it) }
                else -> ctx.getString(R.string.path_lock_grammar, lessons[n - 1].title)
            }
            val mastered = l.cards.all { GrammarSrs.level(ctx, it.id) >= 2 }
            return Step(key, l.mark, l.title, l.sub, lock, stamp(ctx, key, Grammar.done(ctx, n), mastered)) {
                it.startActivity(Intent(it, GrammarActivity::class.java).putExtra(GrammarActivity.EXTRA_LESSON, n))
            }
        }

        val radicals = radicalRight(ctx)
        val families = familiesOpened(ctx).size
        return listOf(
            Step("long", "ー", ctx.getString(R.string.long_title), ctx.getString(R.string.long_sub), kanaLock,
                stamp(ctx, "long", LongVowelActivity.done(ctx), longBest(ctx) >= 9)) {
                it.startActivity(Intent(it, LongVowelActivity::class.java))
            },
            grammar(0),
            Step("radicals", "氵", ctx.getString(R.string.radicals_title), ctx.getString(R.string.radicals_sub, Groups.RADICALS_SHOWN),
                kanjiLock(RADICALS_AT), stamp(ctx, "radicals", radicals >= RADICAL_DONE, radicals >= RADICAL_MASTERED)) {
                it.startActivity(Intent(it, GroupsActivity::class.java))
            },
            grammar(1),
            grammar(2),
            Step("families", "青", ctx.getString(R.string.families_title), ctx.getString(R.string.families_sub),
                kanjiLock(FAMILIES_AT), stamp(ctx, "families", families >= FAMILIES_DONE, families >= FAMILIES_MASTERED)) {
                it.startActivity(Intent(it, GroupsActivity::class.java).putExtra(GroupsActivity.EXTRA_FAMILIES, true))
            },
        ) + (3 until lessons.size).map { grammar(it) }
    }

    /** A step is open once read, or when its condition is met. */
    fun Step.isOpen() = stamp > 0 || lock == null

    /**
     * The most useful thing to do now, for the home screen: grammar reviews due, else the next open lesson not
     * finished, else a reading family of the kanji of the day whose members the user has met. Null when nothing.
     */
    fun next(a: AppCompatActivity): Pair<String, () -> Unit>? {
        val due = GrammarSrs.dueCards(a).size
        if (due > 0) return a.resources.getQuantityString(R.plurals.path_next_review, due, due) to {
            a.startActivity(Intent(a, GrammarActivity::class.java).putExtra(GrammarActivity.EXTRA_REVIEW, true))
        }
        steps(a).firstOrNull { it.isOpen() && it.stamp < 2 && !(it.key in listOf("radicals", "families") && it.stamp == 1) }?.let { s ->
            return a.getString(if (s.stamp == 0) R.string.path_next_new else R.string.path_next_continue, s.title) to { s.open(a) }
        }
        if (KanjiSrs.seenCount(a) < FAMILIES_AT) return null
        val today = DailyKanji.today(a)
        val seen = KanjiSrs.seenKanji(a).map { it.k }.toSet() + today.k
        val opened = familiesOpened(a)
        Groups.familiesOf(a, today).forEach { g ->
            val met = g.kanji.filter { it.k in seen }
            if (met.size >= 2 && "${g.form}|${g.label}" !in opened)
                return a.getString(R.string.path_next_family, met.take(2).joinToString(" et ") { it.k }, g.label) to { Groups.showFamily(a, g) }
        }
        return null
    }
}
