package com.kanjidujour.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.util.Locale

/** Settings of the kana quiz, or with [QuizActivity.EXTRA_KANJI] of the kanji quiz, grouped by topic. */
class QuizSettingsActivity : AppCompatActivity() {

    private val kanjiMode by lazy { intent.getBooleanExtra(QuizActivity.EXTRA_KANJI, false) }
    private val deck: Deck<out Card> get() = if (kanjiMode) KanjiSrs else Srs
    private val newButtons = mapOf(5 to R.id.q_new5, 10 to R.id.q_new10, 20 to R.id.q_new20)
    private val sessionButtons = mapOf(1 to R.id.q_s1, 2 to R.id.q_s2, 3 to R.id.q_s3, 5 to R.id.q_s5)
    private val gapButtons = mapOf(0 to R.id.q_g0, 30 to R.id.q_g30, 60 to R.id.q_g60, 120 to R.id.q_g120, 240 to R.id.q_g240)
    /** What to switch on once the notification permission is answered. */
    private var afterPermission: (Boolean) -> Unit = {}
    private val groupSwitches = mutableListOf<MaterialSwitch>()
    private var ignoreEvents = false

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(this, R.string.notif_denied, Toast.LENGTH_LONG).show()
        afterPermission(granted)
    }

    private fun setReminder(on: Boolean) {
        Srs.setReminderOn(this, on)
        Updater.scheduleQuizReminder(this)
        refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_quiz_settings)
        if (kanjiMode) {
            listOf(R.id.qs_cards, R.id.qs_reminder, R.id.qs_random).forEach { findViewById<View>(it).visibility = View.GONE }
            findViewById<android.widget.TextView>(R.id.qs_how_text).setText(R.string.kanji_quiz_how)
        }

        findViewById<MaterialSwitch>(R.id.q_hira).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) Srs.setHiraganaOn(this, on)
        }
        findViewById<MaterialSwitch>(R.id.q_kata).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) Srs.setKatakanaOn(this, on)
        }
        val groups = findViewById<LinearLayout>(R.id.q_groups)
        Kana.GROUP_NAMES.forEachIndexed { g, name ->
            groupSwitches += MaterialSwitch(this).apply {
                text = name
                setOnCheckedChangeListener { _, on -> if (!ignoreEvents) Srs.setGroupOn(this@QuizSettingsActivity, g, on) }
                groups.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
        findViewById<MaterialSwitch>(R.id.q_random).setOnCheckedChangeListener { _, on ->
            if (!ignoreEvents) Srs.setRandomOn(this, on)
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_new_group).addOnButtonCheckedListener { _, id, checked ->
            if (!ignoreEvents && checked) deck.setNewPerDay(this, newButtons.entries.first { it.value == id }.key)
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_sessions_group).addOnButtonCheckedListener { _, id, checked ->
            if (!ignoreEvents && checked) deck.setMaxSessions(this, sessionButtons.entries.first { it.value == id }.key)
        }
        findViewById<MaterialSwitch>(R.id.q_reminder).setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            if (on && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(this)) {
                afterPermission = ::setReminder
                askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else setReminder(on)
        }
        findViewById<MaterialSwitch>(R.id.q_streak_warn).setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            val set = { v: Boolean -> Srs.setStreakWarnOn(this, v); refresh() }
            if (on && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(this)) {
                afterPermission = set
                askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else set(on)
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_gap_group).addOnButtonCheckedListener { _, id, checked ->
            if (!ignoreEvents && checked) deck.setSessionGap(this, gapButtons.entries.first { it.value == id }.key)
        }
        findViewById<Button>(R.id.q_reminder_time).setOnClickListener {
            val m = Srs.reminderMinutes(this)
            val picker = MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H).setHour(m / 60).setMinute(m % 60)
                .setTitleText(R.string.quiz_reminder_pick).build()
            picker.addOnPositiveButtonClickListener {
                Srs.setReminderMinutes(this, picker.hour * 60 + picker.minute)
                Updater.scheduleQuizReminder(this)
                refresh()
            }
            picker.show(supportFragmentManager, "reminder_time")
        }
        findViewById<Button>(R.id.q_reset).setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.quiz_reset)
                .setMessage(R.string.quiz_reset_confirm)
                .setPositiveButton(R.string.ok) { _, _ -> deck.reset(this) }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        refresh()
    }

    private fun refresh() {
        ignoreEvents = true
        findViewById<MaterialSwitch>(R.id.q_hira).isChecked = Srs.hiraganaOn(this)
        findViewById<MaterialSwitch>(R.id.q_kata).isChecked = Srs.katakanaOn(this)
        findViewById<MaterialSwitch>(R.id.q_random).isChecked = Srs.randomOn(this)
        groupSwitches.forEachIndexed { g, sw -> sw.isChecked = Srs.groupOn(this, g) }
        val reminderOn = Srs.reminderOn(this) && Notifier.canPost(this)
        findViewById<MaterialSwitch>(R.id.q_reminder).isChecked = reminderOn
        findViewById<Button>(R.id.q_reminder_time).apply {
            isEnabled = reminderOn
            val m = Srs.reminderMinutes(this@QuizSettingsActivity)
            text = getString(R.string.quiz_reminder_time, String.format(Locale.FRANCE, "%02d:%02d", m / 60, m % 60))
        }
        findViewById<MaterialButtonToggleGroup>(R.id.q_new_group).check(newButtons[deck.newPerDay(this)] ?: R.id.q_new10)
        findViewById<MaterialButtonToggleGroup>(R.id.q_sessions_group).check(sessionButtons[deck.maxSessions(this)] ?: R.id.q_s1)
        findViewById<MaterialButtonToggleGroup>(R.id.q_gap_group).check(gapButtons[deck.sessionGap(this)] ?: R.id.q_g0)
        findViewById<MaterialSwitch>(R.id.q_streak_warn).isChecked = Srs.streakWarnOn(this) && Notifier.canPost(this)
        ignoreEvents = false
    }

    override fun onSupportNavigateUp(): Boolean {
        finish(); return true
    }
}
