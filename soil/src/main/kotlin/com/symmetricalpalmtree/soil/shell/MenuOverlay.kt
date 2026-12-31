package com.symmetricalpalmtree.soil.shell

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import com.symmetricalpalmtree.soil.databinding.OverlayMenuBinding
import com.symmetricalpalmtree.soil.library.ItemApps
import com.symmetricalpalmtree.soil.paper.core.Slog
import com.symmetricalpalmtree.soil.seam.SeamClients

/**
 * **Soil's side menu**: a panel on the right edge, drawn over whatever app is in front.
 *
 * It holds what Soil itself offers from anywhere, **Home** and the **Scratch Pad**, and then a
 * row for each Sprout app installed. The other apps are not listed here; they are in the home
 * screen's app drawer.
 *
 * A paper screen holds the panel, so before the panel is drawn over, whatever is in front is
 * asked to let it go: Soil's own paper through [MenuSignals], a Sprout app's through the seam
 * ([SeamClients]). The ask across the seam waits on another thread, and the menu is added once
 * it is answered.
 *
 * A tap outside the panel closes it. The panel carries no title and no close button, so that
 * every row of it is something to open.
 *
 * It is an accessibility overlay, which is what lets it sit over any app without a permission of
 * its own, and it never takes the keyboard's focus from the app underneath.
 */
class MenuOverlay(private val service: Context) {

    private val themed = ContextThemeWrapper(service, com.symmetricalpalmtree.soil.paper.R.style.Theme_Soil)
    private val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val main = Handler(Looper.getMainLooper())
    private var binding: OverlayMenuBinding? = null
    private var preparing = false

    val isShowing: Boolean get() = binding != null

    fun show() {
        if (binding != null || preparing) return
        // A hand resting on the bar while writing is not a swipe: while the pen is down or
        // hovering over Soil's own paper the menu stays away.
        if (runCatching { MenuSignals.penActive?.invoke() }.getOrDefault(false) == true) {
            Slog.d(TAG) { "the pen is active; the menu stays away" }
            return
        }
        preparing = true
        // Soil's own paper, if it is in front, lets the panel go first.
        runCatching { MenuSignals.beforeMenuShows?.invoke() }
        // Then an app's, across the seam, off this thread: the same pen question, then the
        // panel. The rows are read there too.
        Thread {
            val penActive = SeamClients.penActive()
            if (!penActive) SeamClients.releasePanel()
            val apps = ItemApps.sproutApps(service)
            main.post {
                preparing = false
                if (penActive) Slog.d(TAG) { "the pen is active in the app in front; the menu stays away" }
                else if (binding == null) add(apps)
            }
        }.start()
    }

    private fun add(apps: List<ItemApps.SproutApp>) {
        val b = OverlayMenuBinding.inflate(LayoutInflater.from(themed))
        b.scrim.setOnClickListener { hide() }
        // Every cell is in place before the window is added: nothing is built after the first
        // frame, so nothing can be left undrawn.
        MenuGrid(service, themed, ::hide).fill(b.ownRows, b.btnSettings, apps)

        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        try {
            windows.addView(b.root, params)
            binding = b
            Slog.d(TAG) { "menu shown" }
        } catch (e: Exception) {
            Log.w(TAG, "the menu could not be shown: ${e.javaClass.simpleName}")
        }
    }

    fun hide() {
        val b = binding ?: return
        binding = null
        runCatching { windows.removeView(b.root) }
        Slog.d(TAG) { "menu hidden" }
    }

    private companion object { const val TAG = "MenuOverlay" }
}
