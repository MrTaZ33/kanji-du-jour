package com.kanjidujour.app

import android.app.Application

/** Applies the theme chosen in the settings before any screen opens (home, notification, widget). */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.applyTheme(this)
    }
}
