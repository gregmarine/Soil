package com.symmetricalpalmtree.soil.paper.chrome

import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.TooltipCompat
import com.symmetricalpalmtree.soil.paper.R
import com.symmetricalpalmtree.soil.paper.core.FingerTouch

/**
 * The toolbar buttons that stand for finger gestures on a device without finger touch (Greg,
 * 2026-12-29): Home beside Back, then Undo, Redo and the page menu after the tools. Built in code,
 * so a bar's layout is the same file on every device and nothing hidden sits in it on the others.
 */
object TouchlessTools {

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

    /** Home alone, right after Back: what a screen with no paper takes. */
    fun home(group: LinearLayout, onHome: () -> Unit) {
        if (FingerTouch.absent) button(group, 1, R.drawable.ic_home, R.string.cd_home, onHome)
    }

    /**
     * Every button a paper screen takes, into the [group] that starts with Back. Null for what the
     * screen does not have. Answers the same buttons as entries for the collapsed toolbar.
     */
    fun install(
        group: LinearLayout,
        onHome: (() -> Unit)?,
        onUndo: () -> Unit,
        onRedo: () -> Unit,
        onPageMenu: (() -> Unit)?,
    ): List<CollapsedChrome.Entry> {
        if (!FingerTouch.absent) return emptyList()
        val entries = ArrayList<CollapsedChrome.Entry>()
        fun add(index: Int, icon: Int, hint: Int, onClick: () -> Unit) {
            entries += CollapsedChrome.Entry.mirroring(icon, button(group, index, icon, hint, onClick))
        }
        if (onHome != null) add(1, R.drawable.ic_home, R.string.cd_home, onHome)
        add(group.childCount, R.drawable.ic_arrow_back_up, R.string.cd_undo, onUndo)
        add(group.childCount, R.drawable.ic_arrow_forward_up, R.string.cd_redo, onRedo)
        if (onPageMenu != null) add(group.childCount, R.drawable.ic_dots, R.string.cd_page_menu, onPageMenu)
        return entries
    }
}
