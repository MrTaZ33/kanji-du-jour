package com.kanjidujour.app

import android.Manifest
import android.os.Build
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.util.Locale

/** Settings of the kana quiz or of the kanji quiz (layout/quiz_settings_content.xml), in a SettingsActivity tab. */
class QuizSettingsPanel(private val a: AppCompatActivity) {

    private var kanjiMode = false
    private fun <T : View> findViewById(id: Int): T = a.findViewById(id)
    private val deck: Deck<out Card> get() = if (kanjiMode) KanjiSrs else Srs
    private val newButtons = mapOf(5 to R.id.q_new5, 10 to R.id.q_new10, 15 to R.id.q_new15, 20 to R.id.q_new20, 25 to R.id.q_new25, 30 to R.id.q_new30)
    private val sessionButtons = mapOf(1 to R.id.q_s1, 2 to R.id.q_s2, 3 to R.id.q_s3, 5 to R.id.q_s5, 7 to R.id.q_s7, 10 to R.id.q_s10, 15 to R.id.q_s15, Deck.UNLIMITED to R.id.q_s_inf)
    private val gapButtons = mapOf(0 to R.id.q_g0, 10 to R.id.q_g10, 30 to R.id.q_g30, 60 to R.id.q_g60, 120 to R.id.q_g120, 240 to R.id.q_g240)
    /** What to switch on once the notification permission is answered. */
    private var afterPermission: (Boolean) -> Unit = {}
    /** Category switches of each script: hiragana (false) and katakana (true). */
    private val groupSwitches = mapOf(false to mutableListOf<MaterialSwitch>(), true to mutableListOf())
    private var ignoreEvents = false
    /** Session types, in QuizActivity.MODE_* order. */
    private val modeSwitches by lazy { listOf(R.id.q_mode_classic, R.id.q_reverse, R.id.q_mode_trace, R.id.q_mode_listen, R.id.q_mode_radical).map { findViewById<MaterialSwitch>(it) } }

    private val askNotif = a.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(a, R.string.notif_denied, Toast.LENGTH_LONG).show()
        afterPermission(granted)
    }

    private fun setReminder(on: Boolean) {
        Srs.setReminderOn(a, on)
        Updater.scheduleQuizReminder(a)
        refresh()
    }

    /** Shows the settings of the kanji quiz ([kanji]) or of the kana quiz. */
    fun show(kanji: Boolean) {
        kanjiMode = kanji
        listOf(R.id.qs_cards, R.id.qs_reminder, R.id.qs_random).forEach {
            findViewById<View>(it).visibility = if (kanji) View.GONE else View.VISIBLE
        }
        // the kana have no radical: kanji quiz only
        findViewById<View>(R.id.q_mode_radical).visibility = if (kanji) View.VISIBLE else View.GONE
        findViewById<View>(R.id.q_reverse_meaning).visibility = if (kanji) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.qs_how_text).setText(if (kanji) R.string.kanji_quiz_how else R.string.quiz_how)
        findViewById<ScrollView>(R.id.settings_quiz).scrollTo(0, 0)
        refresh()
    }

    init {

        findViewById<MaterialSwitch>(R.id.q_hira).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) { Srs.setHiraganaOn(a, on); refresh() }
        }
        findViewById<MaterialSwitch>(R.id.q_kata).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) { Srs.setKatakanaOn(a, on); refresh() }
        }
        for ((kata, switches) in groupSwitches) {
            val groups = findViewById<LinearLayout>(if (kata) R.id.q_groups_k else R.id.q_groups_h)
            Kana.GROUP_NAMES.forEachIndexed { g, name ->
                switches += MaterialSwitch(a).apply apply@{
                    text = name
                    setOnCheckedChangeListener { _, on -> if (!ignoreEvents) Srs.setGroupOn(a, kata, g, on) }
                    groups.addView(this@apply, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                }
            }
        }
        findViewById<MaterialSwitch>(R.id.q_random).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) Srs.setRandomOn(a, on)
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_new_group).addOnButtonCheckedListener { _, id, checked ->
            if (!ignoreEvents && checked) deck.setNewPerDay(a, newButtons.entries.first { it.value == id }.key)
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_sessions_group).addOnButtonCheckedListener { _, id, checked ->
            if (!ignoreEvents && checked) deck.setMaxSessions(a, sessionButtons.entries.first { it.value == id }.key)
        }
        findViewById<MaterialSwitch>(R.id.q_reminder).setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            if (on && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(a)) {
                afterPermission = ::setReminder
                askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else setReminder(on)
        }
        findViewById<MaterialSwitch>(R.id.q_ready_notif).setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            val set = { v: Boolean -> deck.setReadyNotifOn(a, v); refresh() }
            if (on && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(a)) {
                afterPermission = set
                askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else set(on)
        }
        findViewById<MaterialSwitch>(R.id.q_streak_warn).setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            val set = { v: Boolean -> Srs.setStreakWarnOn(a, v); refresh() }
            if (on && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(a)) {
                afterPermission = set
                askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else set(on)
        }
        modeSwitches.forEachIndexed { m, sw ->
            sw.setOnCheckedChangeListener { _, on ->
                if (ignoreEvents) return@setOnCheckedChangeListener
                // at least one type stays on
                if (!on && modeSwitches.none { it.isChecked }) { sw.isChecked = true; return@setOnCheckedChangeListener }
                deck.setModeOn(a, m, on)
            }
        }
        findViewById<MaterialSwitch>(R.id.q_multi_font).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) deck.setMultiFontOn(a, on)
        }
        findViewById<MaterialSwitch>(R.id.q_reverse_meaning).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) deck.setReverseMeaningOn(a, on)
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_gap_group).addOnButtonCheckedListener { _, id, checked ->
            if (!ignoreEvents && checked) { deck.setSessionGap(a, gapButtons.entries.first { it.value == id }.key); refresh() }
        }
        findViewById<Button>(R.id.q_reminder_time).setOnClickListener {
            val m = Srs.reminderMinutes(a)
            val picker = MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H).setHour(m / 60).setMinute(m % 60)
                .setTitleText(R.string.quiz_reminder_pick).build()
            picker.addOnPositiveButtonClickListener {
                Srs.setReminderMinutes(a, picker.hour * 60 + picker.minute)
                Updater.scheduleQuizReminder(a)
                refresh()
            }
            picker.show(a.supportFragmentManager, "reminder_time")
        }
        findViewById<Button>(R.id.q_reset).setOnClickListener {
            MaterialAlertDialogBuilder(a)
                .setTitle(R.string.quiz_reset)
                .setMessage(R.string.quiz_reset_confirm)
                .setPositiveButton(R.string.ok) { _, _ -> deck.reset(a) }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    fun refresh() {
        ignoreEvents = true
        findViewById<MaterialSwitch>(R.id.q_hira).isChecked = Srs.hiraganaOn(a)
        findViewById<MaterialSwitch>(R.id.q_kata).isChecked = Srs.katakanaOn(a)
        findViewById<MaterialSwitch>(R.id.q_random).isChecked = Srs.randomOn(a)
        findViewById<MaterialSwitch>(R.id.q_multi_font).isChecked = deck.multiFontOn(a)
        findViewById<MaterialSwitch>(R.id.q_reverse_meaning).isChecked = deck.reverseMeaningOn(a)
        modeSwitches.forEachIndexed { m, sw -> sw.isChecked = deck.modeOn(a, m) }
        for ((kata, switches) in groupSwitches) {
            val scriptOn = if (kata) Srs.katakanaOn(a) else Srs.hiraganaOn(a)
            switches.forEachIndexed { g, sw -> sw.isChecked = Srs.groupOn(a, kata, g); sw.isEnabled = scriptOn }
        }
        val reminderOn = Srs.reminderOn(a) && Notifier.canPost(a)
        findViewById<MaterialSwitch>(R.id.q_reminder).isChecked = reminderOn
        findViewById<Button>(R.id.q_reminder_time).apply {
            isEnabled = reminderOn
            val m = Srs.reminderMinutes(a)
            text = a.getString(R.string.quiz_reminder_time, String.format(Locale.FRANCE, "%02d:%02d", m / 60, m % 60))
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_new_group).check(newButtons[deck.newPerDay(a)] ?: R.id.q_new10)
        findViewById<MaterialButtonToggleGroup>(R.id.q_sessions_group).check(sessionButtons[deck.maxSessions(a)] ?: R.id.q_s1)
        findViewById<MaterialButtonToggleGroup>(R.id.q_gap_group).check(gapButtons[deck.sessionGap(a)] ?: R.id.q_g0)
        findViewById<MaterialSwitch>(R.id.q_ready_notif).apply {
            isChecked = deck.readyNotifOn(a) && Notifier.canPost(a)
            isEnabled = deck.sessionGap(a) > 0
        }
        findViewById<MaterialSwitch>(R.id.q_streak_warn).isChecked = Srs.streakWarnOn(a) && Notifier.canPost(a)
        ignoreEvents = false
    }
}
