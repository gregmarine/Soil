package com.symmetricalpalmtree.soil.paper.ink

import com.symmetricalpalmtree.gpaper.core.model.Stroke
import com.symmetricalpalmtree.gpaper.core.model.StrokePoint

/**
 * A pen stroke that went nowhere: a tap, or a hold when the pen stayed down. On a device without
 * finger touch a dot on something that opens is the person opening it (Greg, 2026-12-31): a dot of
 * any length on a link or a sticky note, a hold on a day of the calendar's Month or Week. Anywhere
 * else a dot is ink.
 */
class PenDot(val x: Float, val y: Float, val heldMs: Long) {

    val held: Boolean get() = heldMs >= HOLD_MS

    companion object {
        /** How long the pen rests to be a hold. */
        const val HOLD_MS = 500L

        /** About 2 mm on a 300 ppi glass: a resting hand's tremor, under the smallest letter. */
        const val MAX_EXTENT_PX = 24f

        /** The dot [stroke] is, or null when it is writing. */
        fun of(stroke: Stroke, heldMs: Long): PenDot? = of(stroke.points, heldMs)

        fun of(points: List<StrokePoint>, heldMs: Long): PenDot? {
            if (points.isEmpty()) return null
            val left = points.minOf { it.x }
            val right = points.maxOf { it.x }
            val top = points.minOf { it.y }
            val bottom = points.maxOf { it.y }
            if (right - left > MAX_EXTENT_PX || bottom - top > MAX_EXTENT_PX) return null
            return PenDot((left + right) / 2, (top + bottom) / 2, heldMs)
        }
    }
}
