package com.symmetricalpalmtree.soil.paper.core

import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration

/**
 * The one-finger flip for every **paginated list**: the library and folder-picker card
 * grids, the link picker, the template browser, and the Contents / Recents panels. The pager
 * buttons stay exactly as they are; this is the same page turn, made with the hand.
 *
 * It is [SwipeMath]'s rule applied to a region instead of the whole screen, so the gesture the
 * notebook already teaches — drag left for the next page, right for the one before, about a third
 * of the way across — means the same thing on a list. A swipe at either end is a **no-op**, never a
 * bounce and never a wrap: the host's own `goToPage` clamps, exactly as a tap on a disabled-looking
 * pager button already does.
 *
 * **Observer only**, like `PageGestures`: it is fed from the host's `dispatchTouchEvent` and
 * consumes nothing, so cards keep their taps and long-presses and the chrome keeps its buttons. A
 * card cannot mistake a swipe for a tap anyway — the finger is long past the touch slop before this
 * fires, which cancels the click on the way.
 *
 * **Armed by region.** The sequence counts only if its DOWN landed inside [region] — the grid
 * container or the list body, never the bars. That is what lets the template browser live inside
 * New Notebook without a drag across the name field turning the page, and it is why the width in
 * the distance rule is the region's, not the screen's: in the sidebar form of the Contents panel
 * the list is 60 % of the glass, and a swipe should be measured against the paper it is on.
 *
 * **Finger only.** A stylus sequence turns nothing (the user's call): the pen writes, the hand
 * navigates, and that is the same division `PageGestures` draws on the page itself. Two
 * exceptions: the pen's **tap** counts on a device without finger touch ([FingerTouch]), and its
 * **hold** counts everywhere, for a host that asked for one.
 *
 * **Optionally vertical too.** A host that gives [onSwipeDown] / [onSwipeUp] gets the flip's rule
 * rotated 90° ([SwipeMath.vertical], judged against the region's *height*) — the Bible reader's
 * swipe-down for its index, the same travel the notebook teaches for its Contents. The two
 * evaluations are exclusive by dominance, so one drag is a flip or a vertical swipe, never both;
 * a host that leaves them null keeps the horizontal-only detector every list has always had.
 *
 * **Optionally two-fingered too.** A host that gives [onTwoFingerSwipeDown] gets the notebook's
 * Recents gesture (`PageGestures`' two-finger vertical rule): a second finger landing on a
 * one-finger drag that has **not** yet qualified starts a two-finger sequence measured at the
 * two-finger centroid, judged by [SwipeMath.vertical] when the sequence drops back to one finger
 * (or a third finger lands on a qualifying one), and only the **down** direction is claimed. A
 * second finger landing on an already-qualifying one-finger swipe is still the late arrival it
 * always was — the flip commits and the rest of the sequence is stood down. A host that leaves it
 * null keeps the one-finger detector exactly as it was.
 *
 * **Optionally a tap too** (the Bible reader's cross-references). A host that gives
 * [onTap] hears of a one-finger, finger, in-region sequence that ended without qualifying as
 * anything and never moved past the touch slop — with the UP's position in the **region's own
 * coordinates**. It rides the same sequence the swipe judges, so a drag that turns the page can
 * never also be a tap, and a second finger kills it the way it kills the flip. A tap on nothing
 * is the host's to ignore; this class decides only that a tap happened.
 *
 * **Optionally a long press** (the Bible's word panel). A host that gives [onLongPress] hears of
 * the same still finger while it is down, after the system's own long-press time, and the sequence
 * is then over: the lift that follows is no tap and no swipe. The pen's hold is the finger's, on
 * every device (Greg, 2027-01-01), and a hand resting on the glass does not end it: the Supernote
 * hands the two over in one stream, the pen as any pointer of it, or in two at once.
 */
class ListSwipe(
    private val region: () -> View?,
    private val onFlipNext: () -> Unit,
    private val onFlipPrevious: () -> Unit,
    private val onSwipeDown: (() -> Unit)? = null,
    private val onSwipeUp: (() -> Unit)? = null,
    private val onTwoFingerSwipeDown: (() -> Unit)? = null,
    private val onTap: ((x: Float, y: Float) -> Unit)? = null,
    private val onLongPress: ((x: Float, y: Float) -> Unit)? = null,
    /** While true the detector refuses to arm and drops a sequence in flight — an overlay, a
     *  half-built screen, anything that owns the contact instead. Default: nothing stands it down. */
    private val standDown: () -> Boolean = { false },
) {

    private var active = false
    private var startX = 0f
    private var startY = 0f
    private var regionWidth = 0f
    private var regionHeight = 0f
    private var tracker: VelocityTracker? = null
    private var minFlingVelocity = 0f
    private var touchSlop = 0f

    /** The sequence is the pen's: a hold at most, and a tap on a device without finger touch. */
    private var stylus = false

    /** The pointer the sequence follows: the first one down, or the pen's. */
    private var pointerId = 0

    /** Still a candidate tap or hold: one finger, never moved past the slop. Dead once either fails. */
    private var tapAlive = false

    /** The view the hold is being timed on, while it is. */
    private var heldOn: View? = null
    private val hold = Runnable {
        if (active && tapAlive && !standDown()) {
            val x = startX
            val y = startY
            val view = heldOn
            clear()
            if (view != null) at(view, x, y, onLongPress)
        } else {
            heldOn = null
        }
    }

    /** A pen's hold is being timed: what a hand does meanwhile is not the host's business. */
    private val penHolding get() = active && stylus && tapAlive && heldOn != null

    private val bounds = IntArray(2)

    /** The two-finger sequence, when a host asked for one: armed at the POINTER_DOWN to two. */
    private var twoFingerActive = false
    private var twoFingerStartX = 0f
    private var twoFingerStartY = 0f
    private var twoFingerTracker: VelocityTracker? = null

    fun onTouchEvent(ev: MotionEvent) {
        // The hand's own stream beside the pen's. Its cancel is not passed over: on the Supernote
        // that is how the pen's sequence is taken away.
        if (penHolding && ev.actionMasked != MotionEvent.ACTION_CANCEL &&
            (0 until ev.pointerCount).none { isStylus(ev, it) }
        ) return
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                clear()
                clearTwoFinger()
                arm(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                if (active) tracker?.addMovement(ev)
                val index = ev.findPointerIndex(pointerId)
                if (tapAlive && (index < 0 || kotlin.math.abs(ev.getRawX(index) - startX) > touchSlop ||
                        kotlin.math.abs(ev.getRawY(index) - startY) > touchSlop)
                ) tapAlive = false
                if (twoFingerActive && ev.pointerCount >= 2) twoFingerTracker?.addMovement(ev)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // The pen landing beside a resting hand begins its own sequence; a hand landing
                // beside the pen is no second finger.
                if (isStylus(ev, ev.actionIndex)) {
                    clear()
                    clearTwoFinger()
                    arm(ev)
                    return
                }
                if (stylus && active) return
                // A second finger landing on an already-qualifying swipe is a late arrival, not a
                // gesture of its own: commit the flip before it is lost, then stand the rest of
                // the sequence down. Only a one-finger drag that did NOT qualify can become a
                // two-finger sequence — and only for a host that asked for one.
                val wasArmed = active
                val committed = commit(ev)
                clear()
                if (onTwoFingerSwipeDown == null) return
                if (ev.pointerCount == 2) {
                    if (wasArmed && !committed) startTwoFinger(ev)
                } else {
                    // 3+ fingers: commit a qualifying two-finger swipe before the extra finger
                    // kills it, then stand down.
                    commitTwoFinger(ev)
                    clearTwoFinger()
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (stylus && active) {
                    if (ev.getPointerId(ev.actionIndex) == pointerId) clear()
                    return
                }
                // Back down to one finger: the two-finger swipe is over, judge it now.
                if (twoFingerActive && ev.pointerCount == 2) {
                    commitTwoFinger(ev)
                    clearTwoFinger()
                }
            }
            MotionEvent.ACTION_UP -> {
                val committed = commit(ev)
                // The pen's tap is a tap only where there is no finger to make one.
                if (!committed && tapAlive && active && !standDown() && (!stylus || FingerTouch.absent)) tap(ev)
                clear()
                clearTwoFinger()
            }
            MotionEvent.ACTION_CANCEL -> { clear(); clearTwoFinger() }
        }
    }

    /** Begins a sequence on the pointer that just landed, if the host has a use for it. */
    private fun arm(ev: MotionEvent) {
        val view = region() ?: return
        val index = ev.actionIndex
        stylus = isStylus(ev, index)
        // The pen holds, and taps where there is no finger to; its drags turn nothing.
        if (stylus && onLongPress == null && !(FingerTouch.absent && onTap != null)) return
        if (standDown() || !inRegion(view, ev.getRawX(index), ev.getRawY(index))) return
        if (minFlingVelocity == 0f) {
            val config = ViewConfiguration.get(view.context)
            minFlingVelocity = config.scaledMinimumFlingVelocity * SwipeMath.MIN_VELOCITY_MULT
            touchSlop = config.scaledTouchSlop.toFloat()
        }
        active = true
        pointerId = ev.getPointerId(index)
        tapAlive = onTap != null || onLongPress != null
        startX = ev.getRawX(index); startY = ev.getRawY(index)
        regionWidth = view.width.toFloat()
        regionHeight = view.height.toFloat()
        tracker = VelocityTracker.obtain().also { it.addMovement(ev) }
        if (onLongPress != null) {
            heldOn = view
            view.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
        }
    }

    /** Judges the one-finger sequence; true when a callback fired. */
    private fun commit(ev: MotionEvent): Boolean {
        if (!active || stylus || standDown()) return false
        val t = tracker ?: return false
        t.addMovement(ev)
        t.computeCurrentVelocity(1000)
        val dx = ev.rawX - startX
        val dy = ev.rawY - startY
        when (SwipeMath.flip(dx, dy, t.getXVelocity(0), regionWidth, minFlingVelocity)) {
            SwipeMath.FORWARD -> { onFlipNext(); return true }
            SwipeMath.BACK -> { onFlipPrevious(); return true }
        }
        if (onSwipeDown == null && onSwipeUp == null) return false
        when (SwipeMath.vertical(dx, dy, t.getYVelocity(0), regionHeight, minFlingVelocity)) {
            SwipeMath.DOWN -> { onSwipeDown?.invoke(); return true }
            SwipeMath.UP -> { onSwipeUp?.invoke(); return true }
        }
        return false
    }

    /** Arms the two-finger sequence at the centroid of the two contacts — window coordinates
     *  (`getX`/`getY`), as `PageGestures` measures its own: only the displacement is judged. */
    private fun startTwoFinger(ev: MotionEvent) {
        twoFingerActive = true
        twoFingerStartX = centroidX(ev); twoFingerStartY = centroidY(ev)
        twoFingerTracker?.recycle()
        twoFingerTracker = VelocityTracker.obtain().also { it.addMovement(ev) }
    }

    /** The two-finger centroid's vertical rule: the flip's rule rotated 90°, against the
     *  region's height, and only **down** is claimed — an upward two-finger swipe is nothing. */
    private fun commitTwoFinger(ev: MotionEvent) {
        if (!twoFingerActive || ev.pointerCount < 2 || standDown()) return
        val t = twoFingerTracker ?: return
        t.addMovement(ev)
        t.computeCurrentVelocity(1000)
        val dx = centroidX(ev) - twoFingerStartX
        val dy = centroidY(ev) - twoFingerStartY
        if (SwipeMath.vertical(dx, dy, t.getYVelocity(0), regionHeight, minFlingVelocity) == SwipeMath.DOWN) {
            onTwoFingerSwipeDown?.invoke()
        }
    }

    private fun centroidX(ev: MotionEvent) = (ev.getX(0) + ev.getX(1)) / 2f
    private fun centroidY(ev: MotionEvent) = (ev.getY(0) + ev.getY(1)) / 2f

    private fun clearTwoFinger() {
        twoFingerActive = false
        twoFingerTracker?.recycle(); twoFingerTracker = null
    }

    private fun isStylus(ev: MotionEvent, index: Int): Boolean {
        val t = ev.getToolType(index)
        return t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER
    }

    /** The DOWN in screen coordinates against the region's own place on the glass — a Dialog's
     *  window and an Activity's both report `rawX`/`rawY` there, so one test covers both. */
    private fun inRegion(view: View, x: Float, y: Float): Boolean {
        if (view.width == 0 || view.height == 0 || view.visibility != View.VISIBLE) return false
        view.getLocationOnScreen(bounds)
        return x >= bounds[0] && x < bounds[0] + view.width &&
            y >= bounds[1] && y < bounds[1] + view.height
    }

    /** The UP of an untravelled one-finger sequence, handed over in the region's coordinates. */
    private fun tap(ev: MotionEvent) {
        at(region() ?: return, ev.rawX, ev.rawY, onTap)
    }

    private fun at(view: View, rawX: Float, rawY: Float, callback: ((x: Float, y: Float) -> Unit)?) {
        view.getLocationOnScreen(bounds)
        callback?.invoke(rawX - bounds[0], rawY - bounds[1])
    }

    private fun clear() {
        active = false
        tapAlive = false
        heldOn?.removeCallbacks(hold); heldOn = null
        tracker?.recycle(); tracker = null
    }
}
