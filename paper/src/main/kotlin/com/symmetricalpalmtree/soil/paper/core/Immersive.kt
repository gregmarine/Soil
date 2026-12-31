package com.symmetricalpalmtree.soil.paper.core

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.View
import android.view.Window
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * The system bars are hidden on **every** screen, panel, sheet and dialog of every Sprout app
 * (Greg, 2026-12-31), transient-by-swipe to peek them back.
 *
 * The window in front decides about the bars, so each window asks for itself: an app's activities
 * through [everywhere], every `AlertDialog` through [Dialogs.style], and a full-window `Dialog`
 * through [hideBars] of its own.
 */
object Immersive {

    /** Every activity of [app], from here on: called once, in the application's `onCreate`. */
    fun everywhere(app: Application) = app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        // Once the screen has built its window: asking earlier would build it under the screen.
        override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) = hideBars(activity.window)
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    })

    /** Hide the bars and leave the window's layout alone, so a window that gives way to the
     *  keyboard still does. For a dialog, call it once its content is set, before `show()`. */
    fun hideBars(window: Window, anchor: View = window.decorView) {
        WindowInsetsControllerCompat(window, anchor).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** A paper screen's window: no bars, and the page edge to edge whatever the keyboard does. */
    fun apply(window: Window, anchor: View) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars(window, anchor)
    }
}
