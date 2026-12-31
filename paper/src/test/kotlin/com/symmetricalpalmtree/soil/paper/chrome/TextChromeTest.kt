package com.symmetricalpalmtree.soil.paper.chrome

import org.junit.Assert.assertEquals
import org.junit.Test

class TextChromeTest {

    @Test fun `what fits is one column`() {
        assertEquals(listOf(listOf(1, 2, 3)), TextChrome.columns(listOf(1, 2, 3), 3))
    }

    @Test fun `what does not fit goes on in as many columns as it takes, in order`() {
        assertEquals(listOf(listOf(1, 2), listOf(3, 4), listOf(5)), TextChrome.columns(listOf(1, 2, 3, 4, 5), 2))
    }

    @Test fun `no room at all is still one button a column`() {
        assertEquals(listOf(listOf(1), listOf(2)), TextChrome.columns(listOf(1, 2), 0))
    }

    @Test fun `nothing to show is no column`() {
        assertEquals(emptyList<List<Int>>(), TextChrome.columns(emptyList<Int>(), 4))
    }
}
