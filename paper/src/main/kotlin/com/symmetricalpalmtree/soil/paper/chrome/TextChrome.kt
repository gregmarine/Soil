package com.symmetricalpalmtree.soil.paper.chrome

import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.symmetricalpalmtree.soil.paper.R
import com.symmetricalpalmtree.soil.paper.core.QuickMenu
import kotlinx.coroutines.launch

/**
 * The hidden toolbars of a screen with **no paper** on it: the document and the Bible reader
 * (Greg, 2026-12-31). What the paper screens have in `ChromeToggle` and [CollapsedChrome], for a
 * screen with no pen to arm and no surface to release: the bars go, a small [CornerMark] stands
 * in the corner, and a tap on it opens the bars' own buttons as columns, Back on top.
 *
 * The state is Soil's one flag for every app ([SharedChrome]): read each time the screen comes to
 * the front ([follow]), written when the person flips it here.
 *
 * [frame] is the screen's content, under the bars: it takes their room when they go, and the
 * corner button and the columns are laid over it.
 */
class TextChrome(
    private val activity: AppCompatActivity,
    private val frame: FrameLayout,
    /** What hides: bars and the lines that go with them. */
    private val bars: List<View>,
    /** The columns' buttons, in order. Asked for once, at the first open. */
    entries: () -> List<Entry>,
    /** This app's own copy of the state, for when Soil has not answered. */
    private val local: Boolean,
    private val readShared: suspend () -> Boolean?,
    private val writeShared: (Boolean) -> Unit,
    /** Told every new state: the screen keeps its own copy of it. */
    private val onChanged: (Boolean) -> Unit,
    /** The columns are going down: what the screen hung off them goes too. */
    private val onClose: () -> Unit = {},
) {

    /**
     * One button of the columns, standing for [mirrors] on the bar: its look and whether it is
     * there are read at every open. [icon] is its glyph where the bar's button is words. A tap
     * closes the columns and presses the bar's button, unless [onTap] answers it: that one is
     * handed the column's button to hang something off, and the columns stay.
     */
    class Entry(val mirrors: View, @DrawableRes val icon: Int = 0, val onTap: ((anchor: View) -> Unit)? = null)

    private val entries: List<Entry> by lazy(LazyThreadSafetyMode.NONE, entries)
    private val density = frame.resources.displayMetrics.density
    private val buttonSize = frame.resources.getDimensionPixelSize(R.dimen.toolbar_button_size)
    private val gap = (GAP_DP * density).toInt()
    private val pad = (PAD_DP * density).toInt()

    private val knob = AppCompatImageButton(activity)
    private var columns: LinearLayout? = null

    var hidden = false
        private set

    /** Flips the person made here: an answer from Soil asked for before one is stale. */
    private var flips = 0

    /** A contact that closed the columns does nothing else until it lifts. */
    private var spent = false

    init {
        val size = ((if (QuickMenu.offered) CornerMark.SIZE_DP else FINGER_SIZE_DP) * density).toInt()
        knob.background = CornerMark(density)
        knob.stateListAnimator = null
        knob.contentDescription = activity.getString(R.string.collapsed_tools)
        TooltipCompat.setTooltipText(knob, knob.contentDescription)
        // Never the focus: a document keeps its caret.
        knob.isFocusable = false
        knob.setOnClickListener { if (columns != null) close() else open() }
        frame.addView(knob, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.END))
        put(local)
    }

    /** The person's flip. */
    fun toggle() {
        flips++
        put(!hidden)
        onChanged(hidden)
        writeShared(hidden)
    }

    /** The screen came to the front: another app may have flipped the one flag meanwhile. */
    fun follow() {
        val asked = flips
        activity.lifecycleScope.launch {
            val shared = readShared()
            if (flips != asked || activity.isFinishing) return@launch
            val target = SharedChrome.adopt(shared, hidden) ?: return@launch
            put(target)
            onChanged(target)
        }
    }

    private fun put(hidden: Boolean) {
        close()
        this.hidden = hidden
        bars.forEach { it.visibility = if (hidden) View.GONE else View.VISIBLE }
        knob.visibility = if (hidden) View.VISIBLE else View.GONE
    }

    /**
     * Fed every touch before the screen looks at it. True: the contact is used up, and goes
     * nowhere. A tap beside the open columns only closes them.
     */
    fun spend(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            spent = columns != null && !over(ev)
            if (spent) close()
        }
        return spent
    }

    /** Whether a touch is on the corner button or the columns, over whatever is under them. */
    fun over(ev: MotionEvent): Boolean = listOfNotNull(knob, columns).any {
        val at = Rect()
        it.isShown && it.getGlobalVisibleRect(at) && at.contains(ev.x.toInt(), ev.y.toInt())
    }

    fun close() {
        val open = columns ?: return
        onClose()
        frame.removeView(open)
        columns = null
    }

    private fun open() {
        val shown = entries.filter { it.mirrors.visibility == View.VISIBLE }
        val free = frame.height - knob.height - 2 * gap - 2 * pad
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        // The first column under the corner button, each further one to the left of the last.
        for (part in columns(shown, free / buttonSize)) {
            val column = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                background = ContextCompat.getDrawable(activity, R.drawable.shape_dialog_bordered)
                isClickable = true
                part.forEach { addView(button(it)) }
            }
            row.addView(column, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = gap })
        }
        frame.addView(
            row,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
                .apply { topMargin = knob.height + gap },
        )
        columns = row
    }

    private fun button(entry: Entry): AppCompatImageButton {
        val source = entry.mirrors
        lateinit var button: AppCompatImageButton
        button = AnchoredBar.button(activity, entry.icon, source.contentDescription?.toString().orEmpty()) {
            val onTap = entry.onTap
            if (onTap != null) onTap(button) else { close(); source.performClick() }
        }
        button.isFocusable = false
        button.isSelected = source.isSelected
        if (entry.icon == 0 && source is ImageView) {
            // A copy: a drawable carries its bounds, and the bar's button still owns its own.
            source.drawable?.constantState?.let { button.setImageDrawable(it.newDrawable(button.resources).mutate()) }
        }
        return button
    }

    companion object {
        private const val GAP_DP = 8f
        private const val PAD_DP = 4f

        /** The corner button where a fingertip opens it. */
        private const val FINGER_SIZE_DP = 40f

        /** [all] in columns of at most [capacity], in order, and never an empty one. */
        fun <T> columns(all: List<T>, capacity: Int): List<List<T>> = all.chunked(maxOf(1, capacity))
    }
}
