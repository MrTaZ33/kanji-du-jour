package com.kanjidujour.app

import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar

/**
 * Edge-to-edge setup shared by every screen: the layout's root (@id/root)
 * gets padding for the status / navigation bars and the display cutout, and
 * its @id/toolbar becomes the action bar.
 */
fun AppCompatActivity.setScreen(layout: Int, showUp: Boolean = true) {
    enableEdgeToEdge()
    theme.applyStyle(JpFont.current(this).overlay, true)
    setContentView(layout)
    ViewCompat.setOnApplyWindowInsetsListener(findViewById<View>(R.id.root)) { v, insets ->
        val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        v.setPadding(b.left, b.top, b.right, b.bottom)
        WindowInsetsCompat.CONSUMED
    }
    setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))
    supportActionBar?.setDisplayHomeAsUpEnabled(showUp)
}
