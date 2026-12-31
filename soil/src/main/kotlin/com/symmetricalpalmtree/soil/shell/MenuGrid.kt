package com.symmetricalpalmtree.soil.shell

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.symmetricalpalmtree.soil.R
import com.symmetricalpalmtree.soil.bootstrap.Screen
import com.symmetricalpalmtree.soil.bootstrap.Screens
import com.symmetricalpalmtree.soil.databinding.CellMenuBinding
import com.symmetricalpalmtree.soil.library.ItemApps
import com.symmetricalpalmtree.soil.seam.SeamClients
import com.symmetricalpalmtree.soil.settings.SettingsActivity

/**
 * What the side menu ([MenuOverlay]) and the quick menu ([QuickMenuActivity]) both hold: two
 * cells to a row, Home and the Scratch Pad, then the apps in their order; Settings is the
 * corner's icon (Greg, 2026-10-10). [close] takes the menu down, and runs before what was tapped.
 *
 * Everything is started from [context] in a task of its own, so it must not be an Activity that
 * [close] finishes.
 */
class MenuGrid(private val context: Context, private val themed: Context, private val close: () -> Unit) {

    private val main = Handler(Looper.getMainLooper())

    fun fill(rows: LinearLayout, settings: View, apps: List<ItemApps.SproutApp>) {
        val cells = mutableListOf<View>()
        cells += cell(rows, icon(com.symmetricalpalmtree.soil.paper.R.drawable.ic_home), themed.getString(R.string.menu_home)) {
            Screens.open(context, Screen.HOME)
        }
        cells += cell(rows, icon(com.symmetricalpalmtree.soil.paper.R.drawable.ic_scribble), themed.getString(R.string.scratch_title)) {
            // The pad is a paper screen of Soil's: the app in front releases the pipeline first.
            afterHandoff { Screens.open(context, Screen.PAD) }
        }
        for (app in apps) {
            val launch = app.launch ?: continue
            cells += cell(rows, app.icon, app.label) {
                runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { Log.w(TAG, "an app could not be started: ${it.javaClass.simpleName}") }
            }
        }
        for (pair in cells.chunked(2)) {
            val line = LinearLayout(themed).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in pair) line.addView(c, LinearLayout.LayoutParams(0, c.layoutParams.height, 1f))
            // A lone last cell keeps its half: the other half is empty.
            if (pair.size == 1) line.addView(View(themed), LinearLayout.LayoutParams(0, 1, 1f))
            rows.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        settings.setOnClickListener {
            close()
            runCatching { context.startActivity(Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Log.w(TAG, "Settings could not be started: ${it.javaClass.simpleName}") }
        }
    }

    /** Ask the app in front to release for a paper screen of Soil's, then run [then] on Main. */
    private fun afterHandoff(then: () -> Unit) {
        Thread {
            SeamClients.releaseForHandoff()
            main.post(then)
        }.start()
    }

    /** One cell: an icon over a name, and what a tap does once the menu has closed. */
    private fun cell(parent: LinearLayout, icon: Drawable?, label: String, onTap: () -> Unit): View {
        val r = CellMenuBinding.inflate(LayoutInflater.from(themed), parent, false)
        r.icon.setImageDrawable(icon)
        r.icon.scaleType = ImageView.ScaleType.FIT_CENTER
        r.label.text = label
        r.root.contentDescription = label
        r.root.setOnClickListener {
            close()
            runCatching { onTap() }.onFailure { Log.w(TAG, "a menu cell failed: ${it.javaClass.simpleName}") }
        }
        return r.root
    }

    private fun icon(res: Int): Drawable? = ContextCompat.getDrawable(themed, res)

    private companion object { const val TAG = "MenuGrid" }
}
