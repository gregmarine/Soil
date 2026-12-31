package com.symmetricalpalmtree.soil.paper.ink

import com.symmetricalpalmtree.gpaper.core.model.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PenDotTest {

    private fun points(vararg at: Pair<Float, Float>) = at.map { StrokePoint(it.first, it.second) }

    @Test fun `a trembling dot is a dot at its middle`() {
        val dot = PenDot.of(points(100f to 200f, 110f to 204f), heldMs = 90L)!!
        assertEquals(105f, dot.x, 0.01f)
        assertEquals(202f, dot.y, 0.01f)
        assertFalse(dot.held)
    }

    @Test fun `half a second is a hold`() {
        assertTrue(PenDot.of(points(1f to 1f), heldMs = 500L)!!.held)
        assertFalse(PenDot.of(points(1f to 1f), heldMs = 499L)!!.held)
    }

    @Test fun `writing is not a dot, however slow`() {
        assertNull(PenDot.of(points(100f to 200f, 125f to 200f), heldMs = 900L))
        assertNull(PenDot.of(points(100f to 200f, 100f to 230f), heldMs = 90L))
        assertNull(PenDot.of(emptyList(), heldMs = 90L))
    }
}
