package com.kanjidujour.app

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.util.Locale

/**
 * Lesson "Voyelles longues": the rules with examples to listen to, then "Court ou long ?",
 * 10 rounds where the voice says one word of a pair (おばさん / おばあさん) and the user picks it.
 */
class LongVowelActivity : AppCompatActivity() {
    companion object {
        private const val ROUNDS = 10
        fun done(ctx: Context) = ctx.getSharedPreferences("lessons", Context.MODE_PRIVATE).getBoolean("long_done", false)

        /**
         * Pairs of real words (checked in JMdict) that differ only by a long vowel:
         * short kana, its writing, meaning, then the same for the long word.
         */
        val PAIRS = listOf(
            listOf("おばさん", "伯母さん", "tante", "おばあさん", "お婆さん", "grand-mère"),
            listOf("おじさん", "伯父さん", "oncle", "おじいさん", "お爺さん", "grand-père"),
            listOf("ここ", "ここ", "ici", "こうこう", "高校", "lycée"),
            listOf("ゆき", "雪", "neige", "ゆうき", "勇気", "courage"),
            listOf("いえ", "家", "maison", "いいえ", "いいえ", "non"),
            listOf("とる", "取る", "prendre", "とおる", "通る", "passer"),
            listOf("へや", "部屋", "chambre", "へいや", "平野", "plaine"),
            listOf("しゅじん", "主人", "mari", "しゅうじん", "囚人", "prisonnier"),
            listOf("ビル", "ビル", "immeuble", "ビール", "ビール", "bière"),
            listOf("くろ", "黒", "noir", "くろう", "苦労", "peine, effort"),
            listOf("こい", "恋", "amour", "こうい", "好意", "bienveillance"),
            listOf("おい", "甥", "neveu", "おおい", "多い", "nombreux"),
            listOf("そこ", "そこ", "là", "そうこ", "倉庫", "entrepôt"),
        )

        /** Vowel a kana ends with; small ゃ ゅ ょ count (しゅ ends with u). */
        private fun vowel(c: Char): Char? = when (val h = Kana.toHiragana(c.toString())[0]) {
            'ゃ', 'ぁ' -> 'a'
            'ゅ', 'ぅ' -> 'u'
            'ょ', 'ぉ' -> 'o'
            'ぃ' -> 'i'
            'ぇ' -> 'e'
            else -> Kana.toRomaji(h.toString()).lastOrNull()?.takeIf { it in "aeiou" }
        }

        /**
         * Underlines the kana that lengthen the vowel before them (きょ_う_, せんせ_い_, コー_ー_ヒー_ー_)
         * in [sb] from [start], over [text]. Meant for on readings and kun stems, not for verb endings (思う).
         */
        fun underlineLong(sb: SpannableStringBuilder, start: Int, text: String) {
            for (i in 1 until text.length) {
                val v = vowel(text[i - 1]) ?: continue
                val long = when (Kana.toHiragana(text[i].toString())[0]) {
                    'ー' -> true
                    'あ' -> v == 'a'
                    'い' -> v == 'i' || v == 'e'
                    'う' -> v == 'u' || v == 'o'
                    'え' -> v == 'e'
                    'お' -> v == 'o'
                    else -> false
                }
                if (long) sb.setSpan(UnderlineSpan(), start + i, start + i + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_page)
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS &&
                (tts?.setLanguage(Locale.JAPANESE) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
        }
        showLesson()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun say(text: String, slow: Boolean = false) {
        if (!ttsReady) return
        tts?.setSpeechRate(if (slow) 0.6f else 1f)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "long")
    }

    /** A word to listen to: kana (long vowel underlined), writing and meaning, speaker button. */
    private fun LinearLayout.example(kana: String, writing: String, meaning: String) {
        val romaji = Settings.showRomaji(context)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            addView(TextView(context).apply {
                text = SpannableStringBuilder(kana).also { underlineLong(it, 0, kana) }
                setTextAppearance(R.style.Text_Kana)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            })
            addView(TextView(context).apply {
                text = listOfNotNull(writing.takeIf { it != kana }, Kana.toRomaji(kana).takeIf { romaji }, meaning).joinToString("  ·  ")
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
                setPadding(dp(12), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(speakButton { say(kana) })
        })
    }

    private fun speakButton(onClick: () -> Unit) = MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
        setIconResource(R.drawable.ic_volume_up)
        contentDescription = getString(R.string.quiz_listen)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    }

    private fun showLesson() {
        page().apply {
            removeAllViews()
            para(getText(R.string.long_intro), topDp = 16)
            example("おばさん", "伯母さん", "tante")
            example("おばあさん", "お婆さん", "grand-mère")
            section(getString(R.string.long_hira_title))
            para(getText(R.string.long_hira))
            example("おかあさん", "お母さん", "mère")
            example("おにいさん", "お兄さん", "grand frère")
            example("くうき", "空気", "air")
            example("おねえさん", "お姉さん", "grande sœur")
            example("おおきい", "大きい", "grand")
            section(getString(R.string.long_trap_title))
            para(getText(R.string.long_trap))
            example("せんせい", "先生", "professeur")
            example("おとうさん", "お父さん", "père")
            example("こうこう", "高校", "lycée")
            section(getString(R.string.long_kata_title))
            para(getText(R.string.long_kata))
            example("コーヒー", "コーヒー", "café")
            example("ビール", "ビール", "bière")
            section(getString(R.string.long_app_title))
            para(getText(R.string.long_app))
            section(getString(R.string.long_drill_title))
            para(getString(R.string.long_drill_intro, ROUNDS))
            addView(MaterialButton(context).apply {
                setText(R.string.long_drill_start)
                minimumHeight = dp(56)
                setOnClickListener { startDrill() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        }
    }

    // ---------------------------------------------------------------- "Court ou long ?"
    private var round = 0
    private var score = 0

    private fun startDrill() {
        if (!ttsReady) { DetailBinder.showPopup(page(), getString(R.string.long_no_voice)); return }
        round = 0
        score = 0
        nextRound()
    }

    private fun nextRound() {
        if (round == ROUNDS) { showScore(); return }
        round++
        val pair = PAIRS.random()
        val long = listOf(true, false).random()
        val answer = if (long) pair[3] else pair[0]
        page().apply {
            removeAllViews()
            findViewById<android.widget.ScrollView>(R.id.page_scroll)?.scrollTo(0, 0)
            para(getString(R.string.long_round, round, ROUNDS), topDp = 16).setTextColor(
                com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
            para(getString(R.string.long_question), topDp = 8).apply { setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall) }
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(16))
                addView(speakButton { say(answer) }.apply { layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)) })
                addView(MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    setText(R.string.quiz_listen_slow)
                    contentDescription = getString(R.string.quiz_listen_slow_desc)
                    setIconResource(R.drawable.ic_volume_up)
                    minimumHeight = dp(56)
                    setOnClickListener { say(answer, slow = true) }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(56)).apply { marginStart = dp(12) })
            })
            val feedback = TextView(context)
            val next = MaterialButton(context).apply {
                setText(R.string.quiz_next)
                isEnabled = false
                minimumHeight = dp(56)
                setOnClickListener { nextRound() }
            }
            val choices = listOf(pair[0] to pair[2], pair[3] to pair[5])
            val buttons = choices.map { (kana, _) ->
                MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = kana
                    setTextAppearance(R.style.Text_Kana)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
                    minimumHeight = dp(88)
                }
            }
            buttons.forEachIndexed { i, b ->
                b.setOnClickListener {
                    val right = choices[i].first == answer
                    if (right) score++
                    buttons.forEachIndexed { j, o ->
                        o.isEnabled = false
                        val color = when {
                            choices[j].first == answer -> R.color.grade_good
                            j == i -> R.color.grade_again
                            else -> return@forEachIndexed
                        }
                        o.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, color))
                        o.setTextColor(0xFFFFFFFF.toInt())
                    }
                    feedback.text = getString(if (right) R.string.long_right else R.string.long_wrong) + "\n" +
                        "${pair[1]}（${pair[0]}）: ${pair[2]}\n${pair[4]}（${pair[3]}）: ${pair[5]}"
                    feedback.announceForAccessibility(feedback.text)
                    next.isEnabled = true
                }
                addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
            addView(feedback.apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
                setLineSpacing(0f, 1.25f)
                setPadding(0, dp(16), 0, dp(8))
            })
            addView(next, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        say(answer)
    }

    private fun showScore() {
        getSharedPreferences("lessons", Context.MODE_PRIVATE).edit().putBoolean("long_done", true).apply()
        page().apply {
            removeAllViews()
            para(getString(R.string.long_score, score, ROUNDS), topDp = 24).setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall)
            para(getString(if (score >= ROUNDS - 2) R.string.long_score_good else R.string.long_score_more))
            addView(MaterialButton(context).apply {
                setText(R.string.long_again)
                minimumHeight = dp(56)
                setOnClickListener { startDrill() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
            addView(MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                setText(R.string.long_back)
                minimumHeight = dp(56)
                setOnClickListener { showLesson() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
