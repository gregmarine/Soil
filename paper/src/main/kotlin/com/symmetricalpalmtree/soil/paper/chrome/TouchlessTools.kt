package com.symmetricalpalmtree.soil.paper.chrome

import android.app.Activity
import android.content.Intent
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.TooltipCompat
import com.symmetricalpalmtree.soil.paper.R
import com.symmetricalpalmtree.soil.paper.core.FingerTouch
import com.symmetricalpalmtree.soil.paper.core.QuickMenu

/**
 * The toolbar buttons only some devices take. The seedling beside Back opens the quick menu
 * wherever there is no side menu ([QuickMenu]; Greg, 2026-12-31). Undo, Redo and the page menu,
 * after the tools, stand for finger gestures on a device without finger touch ([FingerTouch];
 * Greg, 2026-12-29). Built in code,
 * so a bar's layout is the same file on every device and nothing hidden sits in it on the others.
 */
object TouchlessTools {

    /** The same buttons for the collapsed toolbar: [leading] stands right under Back, as on the
     *  bar (Greg, 2026-12-31), and [after] follows the tools. */
    class Entries(
        val leading: List<CollapsedChrome.Entry> = emptyList(),
        val after: List<CollapsedChrome.Entry> = emptyList(),
    )

    /** One toolbar button at [index] of [group], in the look of the layout's own. */
    fun button(group: LinearLayout, index: Int, @DrawableRes icon: Int, @StringRes hint: Int, onClick: () -> Unit): AppCompatImageButton {
        val ctx = group.context
        val size = ctx.resources.getDimensionPixelSize(R.dimen.toolbar_button_size)
        val pad = ctx.resources.getDimensionPixelSize(R.dimen.toolbar_button_padding)
        return AppCompatImageButton(ctx).apply {
            setImageResource(icon)
            setBackgroundResource(R.drawable.bg_toolbar_button)
            setPadding(pad, pad, pad, pad)
            scaleType = ImageView.ScaleType.FIT_CENTER
            stateListAnimator = null
            contentDescription = ctx.getString(hint)
            TooltipCompat.setTooltipText(this, contentDescription)
            setOnClickListener { onClick() }
            group.addView(this, index, LinearLayout.LayoutParams(size, size))
        }
    }

    /** The seedling alone, right after Back: what a screen with no paper takes. */
    fun menu(group: LinearLayout, from: Activity, menu: Intent): AppCompatImageButton? =
        if (QuickMenu.offered) button(group, 1, R.drawable.ic_seedling, R.string.cd_quick_menu) { QuickMenu.open(from, menu) } else null

    /**
     * Every button a paper screen takes, into the [group] that starts with Back. [menu] is null for a
     * screen without the menu, and [onPageMenu] for one without a page menu. Answers the same buttons as entries for the collapsed toolbar.
     */
    fun install(
        group: LinearLayout,
        from: Activity,
        menu: Intent?,
        onUndo: () -> Unit,
        onRedo: () -> Unit,
        onPageMenu: (() -> Unit)?,
    ): Entries {
        val seedling = if (menu != null) menu(group, from, menu)?.let { CollapsedChrome.Entry.mirroring(R.drawable.ic_seedling, it) } else null
        val leading = listOfNotNull(seedling)
        if (!FingerTouch.absent) return Entries(leading)
        val entries = ArrayList<CollapsedChrome.Entry>()
        fun add(index: Int, icon: Int, hint: Int, onClick: () -> Unit) {
            entries += CollapsedChrome.Entry.mirroring(icon, button(group, index, icon, hint, onClick))
        }
        add(group.childCount, R.drawable.ic_arrow_back_up, R.string.cd_undo, onUndo)
        add(group.childCount, R.drawable.ic_arrow_forward_up, R.string.cd_redo, onRedo)
        if (onPageMenu != null) add(group.childCount, R.drawable.ic_dots, R.string.cd_page_menu, onPageMenu)
        return Entries(leading, entries)
    }
}
