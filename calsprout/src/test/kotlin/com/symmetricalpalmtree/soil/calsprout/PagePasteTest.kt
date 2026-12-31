package com.symmetricalpalmtree.soil.calsprout

import com.symmetricalpalmtree.gpaper.core.model.Stroke
import com.symmetricalpalmtree.gpaper.core.model.StrokePoint
import com.symmetricalpalmtree.soil.paper.core.CalendarTarget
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

    private fun pasted(am: List<String>, pm: List<String>, half: Int) = PagePaste.strokes(day(am, pm), half).map { it.id }

    @Test fun `afternoon ink pastes though the morning is empty`() {
        assertEquals(listOf("p"), pasted(emptyList(), listOf("p"), CalendarTarget.HALF_PM))
        assertEquals(listOf("p"), pasted(emptyList(), listOf("p"), CalendarTarget.HALF_AM))
    }

    @Test fun `each half takes its own half's ink`() {
        assertEquals(listOf("a"), pasted(listOf("a"), listOf("p"), CalendarTarget.HALF_AM))
        assertEquals(listOf("p"), pasted(listOf("a"), listOf("p"), CalendarTarget.HALF_PM))
    }

    @Test fun `a day with no ink pastes none`() {
        assertEquals(emptyList<String>(), pasted(emptyList(), emptyList(), CalendarTarget.HALF_AM))
    }
}
