package com.kanjidujour.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var levelGroup: MaterialButtonToggleGroup
    private lateinit var notifSwitch: MaterialSwitch
    private lateinit var wallSwitch: MaterialSwitch
    private var ignoreEvents = false

    private val levelButtons = mapOf(5 to R.id.btn_n5, 4 to R.id.btn_n4, 3 to R.id.btn_n3, 2 to R.id.btn_n2, 1 to R.id.btn_n1)

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(this, R.string.notif_denied, Toast.LENGTH_LONG).show()
            setNotif(false)
        } else setNotif(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        levelGroup = findViewById(R.id.level_group)
        notifSwitch = findViewById(R.id.switch_notif)
        wallSwitch = findViewById(R.id.switch_wallpaper)

        levelGroup.addOnButtonCheckedListener { _, id, checked ->
            if (ignoreEvents || !checked) return@addOnButtonCheckedListener
            val lvl = levelButtons.entries.first { it.value == id }.key
            if (lvl == DailyKanji.level(this)) return@addOnButtonCheckedListener
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.change_level_title, lvl))
                .setMessage(R.string.change_level_msg)
                .setPositiveButton(R.string.ok) { _, _ ->
                    thread {
                        DailyKanji.setLevel(this, lvl)
                        runOnUiThread { refresh() }
                        Updater.refreshAll(this)
                    }
                }
                .setNegativeButton(R.string.cancel) { _, _ -> refresh() }
                .setOnCancelListener { refresh() }
                .show()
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

        findViewById<Button>(R.id.btn_history).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        Updater.refreshAll(this)
    }

    private fun setNotif(on: Boolean) {
        Settings.setNotificationEnabled(this, on)
        refresh()
        Updater.refreshAll(this)
    }

    private fun refresh() {
        thread {
            val k = DailyKanji.today(this)
            val lvl = DailyKanji.level(this)
            val total = KanjiData.byLevel(this, lvl).size
            val pos = DailyKanji.position(this, lvl).let { if (it == 0) total else it }
            runOnUiThread {
                ignoreEvents = true
                DetailBinder.bind(findViewById(R.id.detail), k)
                findViewById<TextView>(R.id.progress).text = getString(R.string.progress_fmt, lvl, pos, total)
                levelGroup.check(levelButtons.getValue(lvl))
                notifSwitch.isChecked = Settings.notificationEnabled(this) && Notifier.canPost(this)
                wallSwitch.isChecked = Settings.wallpaperEnabled(this)
                ignoreEvents = false
            }
        }
    }
}
