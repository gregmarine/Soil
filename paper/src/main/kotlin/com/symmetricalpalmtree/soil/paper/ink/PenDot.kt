package com.symmetricalpalmtree.soil.paper.ink

import com.symmetricalpalmtree.gpaper.core.model.StrokePoint

/**
 * A pen stroke that went nowhere: a tap. On a device without finger touch a dot on a link or a
 * sticky note is the person opening it (Greg, 2026-12-31). Anywhere else a dot is ink.
 */
class PenDot(val x: Float, val y: Float) {

    companion object {
        /** About 2 mm on a 300 ppi glass: a resting hand's tremor, under the smallest letter. */
        const val MAX_EXTENT_PX = 24f

        /** How long the pen rests in one place to be a hold rather than a dot. */
        const val HOLD_MS = 500L

        /** The dot a stroke's [points] are, or null when it is writing. */
        fun of(points: List<StrokePoint>): PenDot? {
            if (points.isEmpty()) return null
            val left = points.minOf { it.x }
            val right = points.maxOf { it.x }
            val top = points.minOf { it.y }
            val bottom = points.maxOf { it.y }
            if (right - left > MAX_EXTENT_PX || bottom - top > MAX_EXTENT_PX) return null
            return PenDot((left + right) / 2, (top + bottom) / 2)
        }
    }
}
