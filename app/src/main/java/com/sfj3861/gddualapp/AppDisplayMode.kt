package com.sfj3861.gddualapp

import android.app.Activity
import android.view.View

object AppDisplayMode {
    const val PREFS = "app_display_preferences"
    const val KEY_IMMERSIVE = "immersive_mode"

    fun enabled(activity: Activity): Boolean =
        activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
            .getBoolean(KEY_IMMERSIVE, false)

    fun apply(activity: Activity, immersive: Boolean = enabled(activity)) {
        val decor = activity.window.decorView
        decor.systemUiVisibility = if (immersive) {
            (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        } else {
            View.SYSTEM_UI_FLAG_VISIBLE
        }
    }
}
