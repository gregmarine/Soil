package com.symmetricalpalmtree.soil.shell

import org.junit.Assert.assertEquals
import org.junit.Test

class MenuColumnsTest {

    @Test fun `the paper outside the widest names is the same on both sides`() {
        val (left, right) = MenuColumns.shares(600, 140f, 200f)
        assertEquals(600f, left + right, 0.01f)
        assertEquals((left - 140f) / 2, (right - 200f) / 2, 0.01f)
    }

    @Test fun `names too wide for the popup share it evenly`() {
        assertEquals(listOf(1f, 1f), MenuColumns.shares(300, 200f, 200f))
    }
}
