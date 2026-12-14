package com.kanjidujour.app

import android.content.Intent
import android.os.Bundle
import android.text.Html
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Kanji sharing a radical (form 氵, label "eau") or a sound part (form 青, label "せい"). */
data class Group(val form: String, val label: String, val kanji: List<Kanji>)

object Groups {
    const val RADICALS_SHOWN = 40
    @Volatile private var radicalCache: List<Group>? = null
    @Volatile private var familyCache: List<Group>? = null

    /** The [RADICALS_SHOWN] radicals with the most JLPT kanji; the form shows its variants (氵 水). */
    fun radicals(ctx: android.content.Context): List<Group> = radicalCache ?: KanjiData.all(ctx)
        .groupBy { it.radical to it.radicalFr }.values
        .sortedByDescending { it.size }.take(RADICALS_SHOWN)
        .map { ks ->
            val forms = ks.groupingBy { it.radicalForm }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
            Group(forms.joinToString(" "), ks.first().radicalFr, ks)
        }.also { radicalCache = it }

    /** Every reading family, the biggest first. */
    fun families(ctx: android.content.Context): List<Group> = familyCache ?: KanjiData.all(ctx)
        .flatMap { k -> k.families.map { it to k } }
        .groupBy({ it.first }, { it.second })
        .map { (key, ks) -> Group(key.substringBefore('|'), key.substringAfter('|'), ks) }
        .sortedByDescending { it.kanji.size }.also { familyCache = it }

    fun radicalOf(ctx: android.content.Context, k: Kanji) =
        KanjiData.all(ctx).filter { it.radical == k.radical && it.radicalFr == k.radicalFr }
            .let { Group(k.radicalForm, k.radicalFr, it) }

    fun familiesOf(ctx: android.content.Context, k: Kanji) =
        families(ctx).filter { g -> k.families.any { it == "${g.form}|${g.label}" } }

    /** The group's kanji in a dialog, the ones already seen first; a tap opens the kanji card. */
    fun show(activity: AppCompatActivity, title: String, intro: String, g: Group) {
        val seen = KanjiSrs.seenKanji(activity).map { it.k }.toSet()
        val dp = activity.resources.displayMetrics.density
        val chips = ChipGroup(activity).apply {
            g.kanji.sortedBy { if (it.k in seen) 0 else 1 }.forEach { k ->
                addView(Chip(activity).apply {
                    text = k.k
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    // a filled chip for the kanji already met
                    isCheckable = false
                    isChipIconVisible = false
                    if (k.k in seen) chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                        androidx.core.graphics.ColorUtils.setAlphaComponent(activity.getColor(R.color.trace_good), 0x40))
                    contentDescription = "${k.k} ${k.mainKana} ${k.meanings.firstOrNull().orEmpty()}"
                    setOnClickListener { KanjiCard.showDialog(activity, k) }
                })
            }
        }
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * dp).toInt(), (8 * dp).toInt(), (24 * dp).toInt(), 0)
            addView(TextView(activity).apply {
                text = intro + "\n" + activity.resources.getQuantityString(R.plurals.group_seen, g.kanji.count { it.k in seen }, g.kanji.count { it.k in seen }, g.kanji.size)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            })
            addView(chips)
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setView(ScrollView(activity).apply { addView(body) })
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    fun showRadical(activity: AppCompatActivity, g: Group) = show(activity,
        activity.getString(R.string.radical_title, g.form, g.label), activity.getString(R.string.radical_intro, g.label), g)

    fun showFamily(activity: AppCompatActivity, g: Group) = Path.markFamilyOpened(activity, g).also { show(activity,
        activity.getString(R.string.family_title, g.form, g.label), activity.getString(R.string.family_intro, g.form, g.label), g) }
}

/** Builds the pages of activity_page.xml. */
fun AppCompatActivity.page(): LinearLayout = findViewById(R.id.page)

fun LinearLayout.section(text: CharSequence) = addView(TextView(context, null, 0, R.style.Section).apply {
    this.text = text
    setPadding(0, (24 * resources.displayMetrics.density).toInt(), 0, (8 * resources.displayMetrics.density).toInt())
})

/** A paragraph; [html] may hold <b> and line breaks (\n). */
fun LinearLayout.para(html: CharSequence, topDp: Int = 8) = TextView(context).apply {
    text = if (html is String) Html.fromHtml(html.replace("\n", "<br>"), Html.FROM_HTML_MODE_LEGACY) else html
    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
    setLineSpacing(0f, 1.25f)
    setPadding(0, (topDp * resources.displayMetrics.density).toInt(), 0, 0)
}.also { addView(it) }

/**
 * A tappable row (layout/item_lesson.xml). [stamp]: 0 none, 1 read (outlined 合格), 2 done (vermillion 合格),
 * 3 mastered (green 合格). A [locked] row has a padlock.
 */
fun LinearLayout.row(mark: String, title: CharSequence, sub: CharSequence, stamp: Int = 0, locked: Boolean = false, onClick: () -> Unit): View =
    View.inflate(context, R.layout.item_lesson, null).apply {
        findViewById<TextView>(R.id.l_mark).text = mark
        findViewById<TextView>(R.id.l_title).text = title
        findViewById<TextView>(R.id.l_sub).apply { text = sub; visibility = if (sub.isEmpty()) View.GONE else View.VISIBLE }
        findViewById<android.widget.ImageView>(R.id.l_stamp).apply {
            visibility = if (locked) View.VISIBLE else View.GONE
            setImageResource(R.drawable.ic_lock)
            imageTintList = android.content.res.ColorStateList.valueOf(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
            contentDescription = context.getString(R.string.path_locked)
        }
        findViewById<TextView>(R.id.l_seal).apply {
            visibility = if (stamp > 0 && !locked) View.VISIBLE else View.GONE
            if (stamp == 0 || locked) return@apply
            val primary = com.google.android.material.color.MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
            val fill = if (stamp == 3) androidx.core.content.ContextCompat.getColor(context, R.color.trace_good) else primary
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 6 * resources.displayMetrics.density
                if (stamp == 1) setStroke((2 * resources.displayMetrics.density).toInt(), primary) else setColor(fill)
            }
            setTextColor(if (stamp == 1) primary else 0xFFFFFFFF.toInt())
            contentDescription = context.getString(listOf(R.string.stamp_read, R.string.stamp_done, R.string.stamp_mastered)[stamp - 1])
        }
        setOnClickListener { onClick() }
    }.also {
        addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

/** The "Leçons" home: the path of steps, then the grammar review. */
class LessonsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_page)
        supportActionBar?.setTitle(R.string.lessons_title)
    }

    override fun onResume() {
        super.onResume()
        page().apply {
            removeAllViews()
            // the most useful next step, in the accent color, before the path (as on the home screen)
            Path.next(this@LessonsActivity)?.let { (label, open) ->
                addView(com.google.android.material.button.MaterialButton(context).apply {
                    text = label
                    setIconResource(R.drawable.ic_book)
                    minimumHeight = (64 * resources.displayMetrics.density).toInt()
                    cornerRadius = (20 * resources.displayMetrics.density).toInt()
                    setOnClickListener { open() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = (8 * resources.displayMetrics.density).toInt() })
            }
            para(getText(R.string.path_intro), topDp = 16)
            section(getString(R.string.path_title))
            with(Path) {
                steps(context).forEachIndexed { i, s ->
                    val open = s.isOpen()
                    row(s.mark, "${i + 1}. ${s.title}", if (open) s.sub else s.lock.orEmpty(), s.stamp, locked = !open) {
                        if (open) s.open(this@LessonsActivity)
                        else DetailBinder.showPopup(findViewById(R.id.page), s.lock.orEmpty())
                    }
                }
            }
            GrammarActivity.addReviewRow(this@LessonsActivity, this)
        }
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }
}

/** The radicals (default) or the reading families: an explanation, then one row per group. */
class GroupsActivity : AppCompatActivity() {
    companion object { const val EXTRA_FAMILIES = "families" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_page)
        val families = intent.getBooleanExtra(EXTRA_FAMILIES, false)
        supportActionBar?.setTitle(if (families) R.string.families_title else R.string.radicals_title)
        Path.markRead(this, if (families) "families" else "radicals")
        page().apply {
            para(getText(if (families) R.string.families_lesson else R.string.radicals_lesson), topDp = 16)
            if (!families && KanjiSrs.unlocked(context)) addView(com.google.android.material.button.MaterialButton(context).apply {
                setText(R.string.radicals_practice)
                minimumHeight = (56 * resources.displayMetrics.density).toInt()
                setOnClickListener {
                    // switches the "Retrouver la clé" session type on, then opens the kanji quiz
                    KanjiSrs.setModeOn(context, QuizActivity.MODE_RADICAL, true)
                    startActivity(Intent(context, QuizActivity::class.java).putExtra(QuizActivity.EXTRA_KANJI, true))
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (12 * resources.displayMetrics.density).toInt() })
            section(getString(if (families) R.string.families_list else R.string.radicals_list))
            val groups = if (families) Groups.families(context) else Groups.radicals(context)
            groups.forEach { g ->
                val sample = g.kanji.sortedBy { it.freq }.take(10).joinToString(" ") { it.k }
                val title = if (families) "${g.form} → ${g.label}" else g.label
                val sub = resources.getQuantityString(R.plurals.group_count, g.kanji.size, g.kanji.size) + "\n" + sample
                row(g.form.substringBefore(' '), title, sub) {
                    if (families) Groups.showFamily(this@GroupsActivity, g) else Groups.showRadical(this@GroupsActivity, g)
                }.findViewById<TextView>(R.id.l_title).apply {
                    // the radical's other forms after its name: "eau  氵 水"
                    if (!families && g.form.contains(' ')) text = "${g.label}   ${g.form}"
                }
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }
}

/**
 * Adds [primary] to [list] with, beside it, a "Leçon suivante" button when the path step after [key] is open
 * (the button opens it and closes this screen). Without [primary], the button takes the whole width.
 */
fun AppCompatActivity.addWithNext(list: LinearLayout, key: String, primary: View?) {
    val dp = resources.displayMetrics.density
    val next = Path.steps(this).let { s -> s.getOrNull(s.indexOfFirst { it.key == key } + 1) }?.takeIf { with(Path) { it.isOpen() } }
    val row = LinearLayout(this)
    fun add(v: View, first: Boolean) = row.addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        .apply { if (!first) marginStart = (8 * dp).toInt() })
    primary?.let { add(it, true) }
    next?.let { step ->
        add(com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.path_next_lesson)
            contentDescription = getString(R.string.path_next_lesson_desc, step.title)
            minimumHeight = (56 * dp).toInt()
            setOnClickListener { step.open(this@addWithNext); finish() }
        }, primary == null)
    }
    if (row.childCount > 0) list.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = (12 * dp).toInt() })
}
