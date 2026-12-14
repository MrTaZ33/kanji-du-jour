package com.kanjidujour.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CompoundButton
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.slider.Slider
import com.google.android.material.tabs.TabLayout
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * All settings, one tab per feature: kanji of the day (levels, wallpaper, notification, widgets),
 * kana quiz and kanji quiz (the same [QuizSettingsPanel], filled for one quiz or the other).
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var levelGroup: MaterialButtonToggleGroup
    private lateinit var notifSwitch: MaterialSwitch
    private lateinit var wallSwitch: MaterialSwitch
    private var ignoreEvents = false
    private lateinit var quizPanel: QuizSettingsPanel

    private lateinit var posGroup: MaterialButtonToggleGroup
    private lateinit var sizeGroup: MaterialButtonToggleGroup
    private val posButtons = mapOf(0 to R.id.pos_top, 1 to R.id.pos_center, 2 to R.id.pos_bottom)
    private val sizeButtons = mapOf(0 to R.id.size_s, 1 to R.id.size_m, 2 to R.id.size_l)

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        thread {
            val ok = LockWallpaper.importBase(this, uri)
            runOnUiThread {
                if (!ok) Toast.makeText(this, R.string.wp_import_failed, Toast.LENGTH_LONG).show()
                wallpaperChanged()
            }
        }
    }

    private val levelButtons = mapOf(5 to R.id.btn_n5, 4 to R.id.btn_n4, 3 to R.id.btn_n3, 2 to R.id.btn_n2, 1 to R.id.btn_n1)

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(this, R.string.notif_denied, Toast.LENGTH_LONG).show()
            setNotif(false)
        } else setNotif(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setScreen(R.layout.activity_settings)
        addInfoButtons(findViewById(R.id.root))
        levelGroup = findViewById(R.id.level_group)
        notifSwitch = findViewById(R.id.switch_notif)
        wallSwitch = findViewById(R.id.switch_wallpaper)
        quizPanel = QuizSettingsPanel(this)
        findViewById<CompoundButton>(R.id.switch_romaji).apply {
            isChecked = Settings.showRomaji(this@SettingsActivity)
            setOnCheckedChangeListener { _, on ->
                Settings.setShowRomaji(this@SettingsActivity, on)
                updatePreview()
                Updater.refreshAll(this@SettingsActivity)  // widgets, notification, wallpaper
            }
        }
        // one tile per font, two per row: a sample in the font, its name below
        val fontGroup = findViewById<GridLayout>(R.id.font_group)
        val dp = resources.displayMetrics.density
        val tiles = JpFont.choices.mapIndexed { i, c ->
            MaterialRadioButton(this).apply {
                buttonDrawable = null
                setBackgroundResource(R.drawable.bg_choice)
                setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
                // same size for every tile: one line of sample, one line of name
                maxLines = 2
                gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
                ellipsize = android.text.TextUtils.TruncateAt.END
                typeface = ResourcesCompat.getFont(this@SettingsActivity, c.bold)
                textSize = 20f
                val sample = getString(R.string.jp_font_sample_short)
                text = android.text.SpannableString(sample + "\n" + c.name).apply {
                    val name = sample.length + 1
                    setSpan(android.text.style.RelativeSizeSpan(0.6f), name, length, 0)
                    setSpan(android.text.style.ForegroundColorSpan(
                        com.google.android.material.color.MaterialColors.getColor(this@SettingsActivity,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, 0)), name, length, 0)
                }
                isChecked = i == Settings.jpFont(this@SettingsActivity)
                layoutParams = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f))
                    .apply { width = 0; height = (76 * dp).toInt(); val m = (4 * dp).toInt(); setMargins(m, m, m, m) }
            }.also { fontGroup.addView(it) }
        }
        tiles.forEachIndexed { i, tile ->
            tile.setOnClickListener {
                tiles.forEachIndexed { j, t -> t.isChecked = j == i }
                if (i == Settings.jpFont(this)) return@setOnClickListener
                Settings.setJpFont(this, i)
                wallpaperChanged()
            }
        }
        val tabs = findViewById<TabLayout>(R.id.settings_tabs)
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = showTab(tab.position)
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        val start = savedInstanceState?.getInt(KEY_TAB) ?: intent.getIntExtra(KEY_TAB, 0)  // the quiz gear opens its own tab
        tabs.getTabAt(start)?.select()
        showTab(start)

        levelGroup.addOnButtonCheckedListener { group, _, _ ->
            if (ignoreEvents) return@addOnButtonCheckedListener
            val chosen = levelButtons.filterValues { it in group.checkedButtonIds }.keys
            if (chosen.isEmpty()) return@addOnButtonCheckedListener
            thread {
                DailyKanji.setLevels(this, chosen)
                Updater.refreshAll(this)
            }
        }

        notifSwitch.setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            if (on && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            else setNotif(on)
        }

        wallSwitch.setOnCheckedChangeListener { _, on ->
            if (ignoreEvents) return@setOnCheckedChangeListener
            if (on) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.wallpaper_title)
                    .setMessage(R.string.wallpaper_msg)
                    .setPositiveButton(R.string.ok) { _, _ ->
                        Settings.setWallpaperEnabled(this, true)
                        Settings.setWallpaperKanji(this, null)
                        Updater.refreshAll(this) {
                            runOnUiThread { Toast.makeText(this, R.string.wallpaper_done, Toast.LENGTH_SHORT).show() }
                        }
                    }
                    .setNegativeButton(R.string.cancel) { _, _ -> refresh() }
                    .setOnCancelListener { refresh() }
                    .show()
            } else {
                Settings.setWallpaperEnabled(this, false)
                Settings.setWallpaperKanji(this, null)
                Toast.makeText(this, R.string.wallpaper_off, Toast.LENGTH_LONG).show()
            }
        }

        val opacityLabel = findViewById<TextView>(R.id.widget_opacity_label)
        findViewById<Slider>(R.id.widget_opacity).apply {
            value = Settings.widgetOpacity(this@SettingsActivity).toFloat()
            opacityLabel.text = getString(R.string.widget_opacity, value.toInt())
            setLabelFormatter { "${it.toInt()} %" }
            addOnChangeListener { _, v, _ -> opacityLabel.text = getString(R.string.widget_opacity, v.toInt()) }
            addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) {}
                override fun onStopTrackingTouch(slider: Slider) {
                    Settings.setWidgetOpacity(this@SettingsActivity, slider.value.toInt())
                    Updater.refreshAll(this@SettingsActivity)
                }
            })
        }
        val themeButtons = listOf(R.id.theme_system, R.id.theme_light, R.id.theme_dark)
        findViewById<com.google.android.material.button.MaterialButtonToggleGroup>(R.id.theme_group).apply {
            check(themeButtons[Settings.theme(this@SettingsActivity)])
            addOnButtonCheckedListener { _, id, checked ->
                if (checked && themeButtons.indexOf(id) != Settings.theme(this@SettingsActivity))
                    Settings.setTheme(this@SettingsActivity, themeButtons.indexOf(id))  // AppCompat recreates the open screens
            }
        }
        posGroup = findViewById(R.id.pos_group)
        sizeGroup = findViewById(R.id.size_group)
        posGroup.addOnButtonCheckedListener { _, id, checked ->
            if (ignoreEvents || !checked) return@addOnButtonCheckedListener
            Settings.setWallpaperPosition(this, posButtons.entries.first { it.value == id }.key)
            wallpaperChanged()
        }
        sizeGroup.addOnButtonCheckedListener { _, id, checked ->
            if (ignoreEvents || !checked) return@addOnButtonCheckedListener
            Settings.setWallpaperSize(this, sizeButtons.entries.first { it.value == id }.key)
            wallpaperChanged()
        }
        findViewById<Button>(R.id.btn_pick).setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        findViewById<Button>(R.id.btn_remove).setOnClickListener {
            LockWallpaper.removeBase(this)
            wallpaperChanged()
        }
        findViewById<Button>(R.id.btn_apply).setOnClickListener { btn ->
            btn.isEnabled = false  // applying takes a second or two
            thread {
                val ok = LockWallpaper.applyIfNeeded(this, DailyKanji.today(this), force = true)
                runOnUiThread {
                    btn.isEnabled = true
                    Toast.makeText(this, if (ok) R.string.wallpaper_done else R.string.wp_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showTab(position: Int) {
        findViewById<View>(R.id.settings_daily).visibility = if (position == 0) View.VISIBLE else View.GONE
        findViewById<View>(R.id.settings_quiz).visibility = if (position == 0) View.GONE else View.VISIBLE
        if (position > 0) quizPanel.show(kanji = position == 2)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, findViewById<TabLayout>(R.id.settings_tabs).selectedTabPosition)
    }

    companion object {
        const val KEY_TAB = "tab"
    }

    override fun onSupportNavigateUp(): Boolean {
        finish(); return true
    }

    override fun onResume() {
        super.onResume()
        refresh()
        quizPanel.refresh()  // notification permission may have changed
        Updater.refreshAll(this)
    }

    private fun setNotif(on: Boolean) {
        Settings.setNotificationEnabled(this, on)
        refresh()
        Updater.refreshAll(this)
    }

    private fun refresh() {
        thread {
            val levels = DailyKanji.levels(this)
            runOnUiThread {
                ignoreEvents = true
                // check before unchecking so selectionRequired never blocks
                levelButtons.entries.sortedBy { it.key !in levels }.forEach { (l, id) ->
                    if (l in levels) levelGroup.check(id) else levelGroup.uncheck(id)
                }
                notifSwitch.isChecked = Settings.notificationEnabled(this) && Notifier.canPost(this)
                wallSwitch.isChecked = Settings.wallpaperEnabled(this)
                posGroup.check(posButtons.getValue(Settings.wallpaperPosition(this)))
                sizeGroup.check(sizeButtons.getValue(Settings.wallpaperSize(this)))
                ignoreEvents = false
            }
        }
        updatePreview()
    }

    /** A wallpaper setting changed: refresh the preview, and the wallpaper itself if enabled. */
    private fun wallpaperChanged() {
        updatePreview()
        if (Settings.wallpaperEnabled(this)) Updater.refreshAll(this)
    }

    private fun updatePreview() {
        thread {
            val k = DailyKanji.today(this)
            val (w, h) = LockWallpaper.screenSize(this)
            val scale = 720f / h
            val bmp = LockWallpaper.render(this, k, (w * scale).toInt(), (h * scale).toInt())
            runOnUiThread { findViewById<ImageView>(R.id.wp_preview).setImageBitmap(bmp) }
        }
    }
}
