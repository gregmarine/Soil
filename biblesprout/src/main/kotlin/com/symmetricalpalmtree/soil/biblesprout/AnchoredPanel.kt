package com.symmetricalpalmtree.soil.biblesprout

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import com.symmetricalpalmtree.soil.paper.core.DeviceButtons
import com.symmetricalpalmtree.soil.paper.core.Immersive
import kotlin.math.roundToInt

/**
 * A bordered paper box just **under a line of the page**, or over it when there is no room below:
 * the footnote's popup and the word's. A tap anywhere outside dismisses it.
 *
 * The shape is the panels' (`RecentsPanel`): a full-window `Dialog` on `Theme_Soil`, transparent,
 * no dim, no elevation, no animation. The whole window is the dismissing scrim, so nothing leaks
 * to the reader behind and the page never turns under it. The box is placed only after the root
 * has laid out, from the anchor's **screen** coordinates against the root's own, so the
 * activity's inset padding cannot skew it; it stays `INVISIBLE` until then, because a box drawn
 * once in the wrong place is a ghost on e-ink.
 */
class AnchoredPanel(
    private val activity: Activity,
    /** The line on the page, in screen coordinates. */
    private val anchor: Rect,
    private val widthDp: Float,
    private val onDismissed: () -> Unit,
) {
    private val dialog = Dialog(activity, R.style.Theme_Soil)

    /** Shows the box, its rows put in by [fill]. */
    fun show(fill: (LinearLayout) -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) { onDismissed(); return }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(activity, R.drawable.shape_dialog_bordered)
            setPadding(dp(20f), dp(14f), dp(20f), dp(16f))
            visibility = View.INVISIBLE
            // A tap on the box itself is not one outside it.
            isClickable = true
        }
        fill(panel)
        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { dialog.dismiss() }
            addView(panel, FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        dialog.setOnKeyListener { _, _, event -> DeviceButtons.handle(event) {} }
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dialog.setOnDismissListener { onDismissed() }
        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setElevation(0f)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        root.doOnLayout { place(root, panel) }
        dialog.window?.let { Immersive.hideBars(it) }
        dialog.show()
    }

    /**
     * Under the anchor line when it fits, else over it, else against the side with more room;
     * horizontally centred on the line and clamped inside the window with [MARGIN_DP] of air. The
     * width is the lesser of [widthDp] and what the window leaves, the height never more than it.
     */
    private fun place(root: FrameLayout, panel: View) {
        val margin = dp(MARGIN_DP)
        val width = minOf(dp(widthDp), root.width - 2 * margin).coerceAtLeast(1)
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((root.height - 2 * margin).coerceAtLeast(1), View.MeasureSpec.AT_MOST),
        )
        val height = panel.measuredHeight
        val at = IntArray(2)
        root.getLocationOnScreen(at)
        val lineTop = anchor.top - at[1]
        val lineBottom = anchor.bottom - at[1]
        val gap = dp(GAP_DP)
        val under = root.height - margin - lineBottom - gap
        val over = lineTop - gap - margin
        var top = if (height <= under || (height > over && under >= over)) lineBottom + gap else lineTop - gap - height
        top = top.coerceIn(margin, (root.height - margin - height).coerceAtLeast(margin))
        val centre = (anchor.left + anchor.right) / 2 - at[0]
        val left = (centre - width / 2).coerceIn(margin, (root.width - margin - width).coerceAtLeast(margin))
        panel.layoutParams = FrameLayout.LayoutParams(width, height).apply {
            leftMargin = left
            topMargin = top
        }
        panel.visibility = View.VISIBLE
    }

    fun dismiss() {
        if (dialog.isShowing) dialog.dismiss()
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, activity.resources.displayMetrics).roundToInt()

    companion object {
        private const val MARGIN_DP = 16f
        private const val GAP_DP = 6f
    }
}
