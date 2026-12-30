package com.symmetricalpalmtree.soil.paper.core

import android.view.KeyEvent
import android.view.View

/**
 * MINI's hardware buttons, top to bottom, as a window receives them (Greg, 2026-12-29). The third
 * is Android's own Back and is not here.
 *
 * The last two arrive only when the person has set them in the device's own button settings: to
 * Full screen and to Contents. Out of the box the system keeps both to itself.
 */
enum class DeviceButton(val keyCode: Int) {
    PREVIOUS(KeyEvent.KEYCODE_VOLUME_UP),
    NEXT(KeyEvent.KEYCODE_VOLUME_DOWN),
    TOOLBARS(531),
    CONTENTS(529);

    companion object {
        fun of(keyCode: Int): DeviceButton? = values().firstOrNull { it.keyCode == keyCode }
    }
}

/** One way for every window to answer the buttons. Silent on a device with finger touch. */
object DeviceButtons {

    /**
     * Run [act] once for a press of a device button. Answers whether the event was one: the caller
     * then consumes it, down and up alike, or the volume panel comes up over the page.
     */
    fun handle(event: KeyEvent, act: (DeviceButton) -> Unit): Boolean {
        if (!FingerTouch.absent) return false
        val button = DeviceButton.of(event.keyCode) ?: return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) act(button)
        return true
    }

    /** A paged list: the page buttons press its own pager, which knows its ends. A pager that is
     *  not on the glass (one page) is not pressed. */
    fun pager(event: KeyEvent, previous: View?, next: View?): Boolean = handle(event) {
        when (it) {
            DeviceButton.PREVIOUS -> press(previous)
            DeviceButton.NEXT -> press(next)
            else -> Unit
        }
    }

    /** A scrolling view: the page buttons move it by a screenful, less a line's worth to keep the place. */
    fun scroller(event: KeyEvent, view: View?): Boolean = handle(event) {
        val v = view?.takeIf { it.isShown } ?: return@handle
        val step = v.height - v.paddingTop - v.paddingBottom - (OVERLAP_DP * v.resources.displayMetrics.density).toInt()
        when (it) {
            DeviceButton.PREVIOUS -> scroll(v, -step)
            DeviceButton.NEXT -> scroll(v, step)
            else -> Unit
        }
    }

    private fun press(button: View?) {
        if (button != null && button.isShown) button.performClick()
    }

    private fun scroll(v: View, dy: Int) {
        var left = dy
        // Never past an end: a text view's scrollBy does not clamp.
        while (left != 0 && v.canScrollVertically(left)) {
            val part = left.coerceIn(-PART_PX, PART_PX)
            v.scrollBy(0, part)
            left -= part
        }
    }

    private const val OVERLAP_DP = 40
    private const val PART_PX = 20
}
