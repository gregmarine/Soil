package com.symmetricalpalmtree.soil.paper.core

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.util.Log

/**
 * **The quick menu**: what the Supernote's side menu holds, as a popup behind the seedling on
 * every toolbar (Greg, 2026-12-31), on every device (Greg, 2027-01-01). A Supernote has side bars to
 * swipe and keeps its side menu beside this.
 *
 * The popup is one screen of Soil's, started over whatever is in front, so its contents are the
 * same in every app and an app needs to know nothing of the others.
 */
object QuickMenu {

    /** Whether there is a side menu as well: only where there are side bars to swipe. */
    val besideSideMenu: Boolean by lazy { hasSideMenu(Build.MANUFACTURER) }

    /** The manufacturer is the one property that tells a Supernote, as g-paper's engine reads it. */
    fun hasSideMenu(manufacturer: String?): Boolean =
        manufacturer?.contains("supernote", ignoreCase = true) == true

    /** [menu] is the seam's `ACTION_QUICK_MENU` to Soil: the caller's, since `:paper` knows no seam. */
    fun open(from: Activity, menu: Intent) {
        runCatching { from.startActivity(menu) }
            .onFailure { Log.w("QuickMenu", "the quick menu could not be opened: ${it.javaClass.simpleName}") }
    }
}
