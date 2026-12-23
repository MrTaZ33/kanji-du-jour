package com.kanjidujour.app

import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import kotlin.concurrent.thread

/**
 * The kanji card of layout/kanji_card.xml, the same on the home screen and in popups:
 * the kanji sheet, plus the stroke-order and listen buttons over its top corners.
 */
class KanjiCard(private val activity: AppCompatActivity, root: View) {
    val detail: LinearLayout = root.findViewById(R.id.detail)
    private val strokesButton: View = root.findViewById(R.id.d_strokes)
    private val speakButton: View = root.findViewById(R.id.d_speak)
    private var kanji: Kanji? = null
    private var strokes: Strokes? = null
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(activity) { status ->
            val ok = status == TextToSpeech.SUCCESS &&
                (tts?.setLanguage(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
            speakButton.visibility = if (ok) View.VISIBLE else View.GONE
        }
        speakButton.setOnClickListener { v ->
            val k = kanji ?: return@setOnClickListener
            // the 、 between readings makes the voice pause; ひと.つ is said ひとつ, ひと- is said ひと
            fun say(list: List<String>) =
                tts?.speak(list.map { it.replace(".", "").trim('-') }.distinct().joinToString("、"), TextToSpeech.QUEUE_FLUSH, null, "kanji")
            // every on reading, the one of the word shown next to the kanji first
            val on = k.on.sortedBy { if (it == k.mainKana) 0 else 1 }
            val choices = listOf("音 on : " to on, "訓 kun : " to k.kun).filter { it.second.isNotEmpty() }
            if (choices.size < 2) { say(choices.firstOrNull()?.second ?: listOf(k.mainKana)); return@setOnClickListener }
            PopupMenu(activity, v).apply {
                choices.forEachIndexed { i, (label, list) ->
                    menu.add(0, i, i, label + list.joinToString("、") { it.replace(".", "-") })
                }
                setOnMenuItemClickListener { say(choices[it.itemId].second); true }
            }.show()
        }
        strokesButton.setOnClickListener {
            val k = kanji ?: return@setOnClickListener
            strokes?.let { showStrokes(activity, k.k, it) }
        }
    }

    fun bind(k: Kanji) {
        kanji = k
        strokes = null
        DetailBinder.bind(detail, k)
        strokesButton.visibility = View.GONE
        thread(name = "strokes") {
            val s = Strokes.load(activity, k.k)
            activity.runOnUiThread {
                if (kanji != k) return@runOnUiThread
                strokes = s
                strokesButton.visibility = if (s != null) View.VISIBLE else View.GONE
            }
        }
    }

    fun close() {
        tts?.shutdown()
        tts = null
    }

    companion object {
        /** Dialog where the kanji (or kana) draws itself stroke by stroke; "Rejouer" starts it again. */
        fun showStrokes(activity: AppCompatActivity, char: String, s: Strokes) {
            val size = (280 * activity.resources.displayMetrics.density).toInt()
            val view = StrokeOrderView(activity).apply { setStrokes(s) }
            val frame = FrameLayout(activity).apply {
                setPadding(0, size / 12, 0, 0)
                // a digraph is wider than tall: same width, less height
                addView(view, FrameLayout.LayoutParams(size, (size * Strokes.boxSize() / s.width).toInt(), Gravity.CENTER_HORIZONTAL))
            }
            MaterialAlertDialogBuilder(activity)
                .setTitle(activity.resources.getQuantityString(R.plurals.strokes_title, s.paths.size, char, s.paths.size))
                .setView(frame)
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton(R.string.strokes_replay, null)
                .show()
                .getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { view.play() }
        }

        /** The card in a popup (history, kanji quiz grid); [extra] goes under the sheet. */
        fun showDialog(activity: AppCompatActivity, k: Kanji, extra: View? = null) {
            val root = activity.layoutInflater.inflate(R.layout.kanji_card, null)
            val card = KanjiCard(activity, root).apply { bind(k) }
            // no height to share here, unlike the home screen: the meaning gets its full lines, the header grows
            root.findViewById<android.widget.TextView>(R.id.d_meaning).apply {
                androidx.core.widget.TextViewCompat.setAutoSizeTextTypeWithDefaults(this, android.widget.TextView.AUTO_SIZE_TEXT_TYPE_NONE)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = (8 * resources.displayMetrics.density).toInt() }
                (parent as View).layoutParams = (parent as View).layoutParams.apply { height = LinearLayout.LayoutParams.WRAP_CONTENT }
            }
            // the kanji stays in sight; what is below it scrolls when the popup is too short
            val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            while (card.detail.childCount > 1) card.detail.getChildAt(1).let { card.detail.removeView(it); body.addView(it) }
            extra?.let { body.addView(it) }
            // narrow phones (Flip): a smaller kanji leaves room for the stroke and listen buttons
            val d = activity.resources.displayMetrics.density
            root.findViewById<View>(R.id.d_kanji_box).layoutParams.apply { width = (128 * d).toInt(); height = width }
            (root.findViewById<View>(R.id.d_meaning).parent as View).layoutParams =
                ((root.findViewById<View>(R.id.d_meaning).parent as View).layoutParams as LinearLayout.LayoutParams).apply { marginStart = (14 * d).toInt() }
            card.detail.addView(androidx.core.widget.NestedScrollView(activity).apply {
                addView(body)
                // the card's root lets the seal overflow (clipChildren off): without this, scrolled text runs over the kanji
                outlineProvider = android.view.ViewOutlineProvider.BOUNDS
                clipToOutline = true
            },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            MaterialAlertDialogBuilder(activity)
                .setView(root)
                .setPositiveButton(R.string.ok, null)
                .setOnDismissListener { card.close() }
                .show()
        }
    }
}
