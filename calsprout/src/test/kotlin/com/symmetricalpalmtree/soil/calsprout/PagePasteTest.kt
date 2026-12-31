package com.symmetricalpalmtree.soil.calsprout

import com.symmetricalpalmtree.gpaper.core.model.Stroke
import com.symmetricalpalmtree.gpaper.core.model.StrokePoint
import com.symmetricalpalmtree.soil.seamkit.clip.InkClip
import org.junit.Assert.assertEquals
import org.junit.Test

class PagePasteTest {

    private fun stroke(id: String) = Stroke(id = id, points = listOf(StrokePoint(1f, 1f), StrokePoint(9f, 9f)))

    private fun day(am: List<String>, pm: List<String>) = InkClip.pageEnvelopeOf(
        listOf(am, pm).map { ids -> InkClip.PageInk(100f, 200f, null, ids.mapIndexed { i, id -> i.toLong() to stroke(id) }) },
        now = 1L, newId = ids.iterator()::next,
    )!!

    private val ids = generateSequence(1) { it + 1 }.map { "page$it" }

    private fun pasted(am: List<String>, pm: List<String>) = PagePaste.strokes(day(am, pm)).map { it.id }

    @Test fun `the first page with ink pastes, an empty one before it passed over`() {
        assertEquals(listOf("p"), pasted(emptyList(), listOf("p")))
    }

    @Test fun `two pages with ink never land on one`() {
        assertEquals(listOf("a", "b"), pasted(listOf("a", "b"), listOf("p")))
    }

    @Test fun `no ink pastes none`() {
        assertEquals(emptyList<String>(), pasted(emptyList(), emptyList()))
    }

    @Test fun `a full day is read as its halves, a blank one kept blank`() {
        val day = PagePaste.day(day(emptyList(), listOf("p")))!!
        assertEquals(emptyList<String>(), day.am.map { it.id })
        assertEquals(listOf("p"), day.pm.map { it.id })
    }

    @Test fun `one page is no day`() {
        val one = InkClip.pageEnvelopeOf(listOf(InkClip.PageInk(100f, 200f, null, listOf(0L to stroke("a")))), now = 1L, newId = ids.iterator()::next)!!
        assertEquals(null, PagePaste.day(one))
        assertEquals(listOf("a"), PagePaste.strokes(one).map { it.id })
    }
}
