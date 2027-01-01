package com.symmetricalpalmtree.soil.biblesprout

import android.graphics.Rect
import com.symmetricalpalmtree.soil.biblesprout.reader.PageWords
import com.symmetricalpalmtree.soil.biblesprout.reader.SourceSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** From a press to a word: the verse's slices, the printed word under it, the original behind it. */
class WordsTest {

    private val v1 = 19051001
    private val v2 = 19051002

    private val psalm = listOf(
        RenderBlock(1, "s1", null, "Create in Me", emptyList()),
        RenderBlock(2, "d", v1, "1 A Psalm of David.", listOf(VerseMark(0, 1, v1, 1))),
        RenderBlock(3, "q1", v1, "Have mercy on me,", emptyList()),
        RenderBlock(4, "qa", null, "ALEPH", emptyList()),
        RenderBlock(5, "q1", v1, "O God. 2 Wash me", listOf(VerseMark(7, 8, v2, 2))),
    )

    @Test
    fun `a verse is its spans, superscription and all, and no heading`() {
        val slices = VerseSlice.of("PSA", 51, psalm, v1..v2)
        assertEquals(listOf(v1, v2), slices.map { it.verseKey })
        assertEquals(
            listOf(SliceSpan(2, 1, " A Psalm of David."), SliceSpan(3, 0, "Have mercy on me,"), SliceSpan(5, 0, "O God. ")),
            slices[0].spans,
        )
        assertEquals(listOf(SliceSpan(5, 8, " Wash me")), slices[1].spans)
    }

    @Test
    fun `a range leaves the other verses out, and text before the first verse is no one's`() {
        assertEquals(listOf(v2), VerseSlice.of("PSA", 51, psalm, v2..v2).map { it.verseKey })
        assertEquals(1, VerseSlice.of("PSA", 51, psalm, v2..v2).single().spans.size)
        val stray = listOf(RenderBlock(1, "p", null, "Stray", emptyList()))
        assertEquals(emptyList<VerseSlice>(), VerseSlice.of("PSA", 51, stray, v1..v2))
    }

    @Test
    fun `a verse with no text is kept`() {
        val blocks = listOf(RenderBlock(1, "p", v1, "1", listOf(VerseMark(0, 1, v1, 1))))
        assertEquals(emptyList<SliceSpan>(), VerseSlice.of("PSA", 51, blocks, v1..v1).single().spans)
    }

    // The page "1 the earth—* and": a number, two words of block 9, the caller, a word of block 10.
    private val text = "1 the earth—* and"
    private val sources = listOf(SourceSpan(2, 5, 9, 20), SourceSpan(6, 12, 9, 24), SourceSpan(14, 17, 10, 0))

    private fun at(index: Int) = PageWords.at(sources, text, index) { Rect() }?.let { listOf(it.blockId, it.start, it.end, it.offset) }

    @Test
    fun `a press finds the printed word and nothing that is not one`() {
        assertEquals(listOf(9, 20, 23, 22), at(4))
        assertEquals(listOf(9, 24, 30, 29), at(11)) // the dash against the word is the word's
        assertEquals(listOf(10, 0, 3, 0), at(14))
        assertNull(at(0)) // the verse number
        assertNull(at(5)) // a space
        assertNull(at(12)) // the footnote caller
        assertNull(at(17)) // past the end
        assertNull(at(-1))
    }

    @Test
    fun `inside a span of many words the word is the one between its spaces`() {
        val line = "A Psalm of David."
        val spot = PageWords.at(listOf(SourceSpan(0, line.length, 2, 2)), line, 4) { Rect() }!!
        assertEquals(listOf(4, 9, 6), listOf(spot.start, spot.end, spot.offset))
    }

    @Test
    fun `a use is the word at its address, in the verse as one line`() {
        val slice = VerseSlice("X".length, "PSA", 51, 1, listOf(SliceSpan(2, 1, " and light  and"), SliceSpan(3, 0, " life, and breath ")))
        val use = UseHit.of(slice, listOf(WordUse(3, 7, 17), WordUse(2, 13, 16)))
        assertEquals("and light and life, and breath", use.hit.text)
        assertEquals(listOf("and", "and breath"), use.found.map { use.hit.text.substring(it.first, it.last + 1) })
        assertEquals(listOf(10, 20), use.found.map { it.first })
    }

    @Test
    fun `a use in another verse of the same block is not this one's`() {
        val slice = VerseSlice(1, "GEN", 1, 1, listOf(SliceSpan(5, 10, "the earth")))
        assertEquals(emptyList<IntRange>(), UseHit.of(slice, listOf(WordUse(5, 2, 5), WordUse(5, 30, 35))).found)
    }

    @Test
    fun `a use is found in the plain verse from its own block alone`() {
        val row = VerseRow(v2, "PSA", 51, 2, "Wash me clean and wash me white")
        val blocks = mapOf(
            5 to psalm[4],
            6 to RenderBlock(6, "q2", v2, " clean and wash me white 3 For I", listOf(VerseMark(25, 26, v2 + 1, 3))),
        )
        val use = UseHit.of(row, blocks, listOf(WordUse(6, 11, 15), WordUse(5, 9, 13)))!!
        assertEquals(row.text, use.hit.text)
        assertEquals(listOf(0..3, 18..21), use.found)
    }

    @Test
    fun `a line its verse says twice is not guessed at`() {
        val row = VerseRow(v1, "PSA", 51, 1, "O God. O God.")
        val blocks = mapOf(7 to RenderBlock(7, "q1", v1, "O God.", emptyList()))
        assertNull(UseHit.of(row, blocks, listOf(WordUse(7, 2, 5))))
    }

    private fun word(start: Int, end: Int) = BibleWord(start, end, "", null, null, null, null)

    @Test
    fun `the original is the one pressed, or the nearest to the punctuation`() {
        val earth = word(24, 29)
        val the = word(30, 33)
        assertEquals(earth, BibleWord.pressed(listOf(earth, the), 28))
        assertEquals(the, BibleWord.pressed(listOf(earth, the), 30))
        assertEquals(the, BibleWord.pressed(listOf(earth, the), 35))
        assertEquals(earth, BibleWord.pressed(listOf(earth, the), 22))
        assertNull(BibleWord.pressed(emptyList(), 22))
    }
}
