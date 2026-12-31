package com.symmetricalpalmtree.soil.shell

import android.os.Bundle
import android.view.KeyEvent
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.symmetricalpalmtree.soil.R
import com.symmetricalpalmtree.soil.databinding.ActivityQuickMenuBinding
import com.symmetricalpalmtree.soil.library.ItemApps
import com.symmetricalpalmtree.soil.paper.core.DeviceButtons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * **The quick menu**: the side menu's grid as a popup, for the devices without the Supernote's
 * side bars (`QuickMenu`, Greg, 2026-12-31). The seedling on a toolbar starts it over the screen
 * that stays in view behind it. A tap outside the popup, or Back, closes it.
 */
class QuickMenuActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { ItemApps.sproutApps(applicationContext) }
            // Filled before it is on the window: nothing is built after the first frame.
            val b = ActivityQuickMenuBinding.inflate(layoutInflater)
            b.scrim.setOnClickListener { close() }
            MenuGrid(applicationContext, this@QuickMenuActivity, ::close).fill(
                b.rows, b.btnSettings, apps,
                width = resources.getDimensionPixelSize(R.dimen.menu_width) - b.panel.paddingLeft - b.panel.paddingRight,
            )
            setContentView(b.root)
        }
    }

    /** The page buttons have no pages here, and must not bring up the volume panel. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        DeviceButtons.handle(event) {} || super.dispatchKeyEvent(event)

    private fun close() {
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }
}
