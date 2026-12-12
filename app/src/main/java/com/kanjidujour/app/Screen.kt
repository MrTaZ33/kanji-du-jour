package com.kanjidujour.app

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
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

/**
 * Each TextView under [root] whose android:tag holds a text (a settings card title, tag="@string/info_…")
 * gets an (i) button at its end; the button shows that text in a bubble. Keeps the settings short.
 */
fun addInfoButtons(root: View) {
    if (root is ViewGroup) {
        (0 until root.childCount).map { root.getChildAt(it) }.forEach { addInfoButtons(it) }
        return
    }
    val title = root as? TextView ?: return
    val help = title.tag as? CharSequence ?: return
    val parent = title.parent as ViewGroup
    val index = parent.indexOfChild(title)
    parent.removeViewAt(index)
    val row = LinearLayout(title.context).apply { gravity = Gravity.CENTER_VERTICAL }
    row.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    row.addView(View.inflate(title.context, R.layout.info_button, null).apply {
        contentDescription = context.getString(R.string.info_about, title.text)
        setOnClickListener { DetailBinder.showPopup(it, help) }
    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    parent.addView(row, index, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
}
