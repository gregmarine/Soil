package com.symmetricalpalmtree.soil.biblesprout

import com.symmetricalpalmtree.soil.bibleref.ReferenceCodec
import com.symmetricalpalmtree.soil.biblesprout.reader.ChapterPaginator
import com.symmetricalpalmtree.soil.biblesprout.reader.NumberAtom
import com.symmetricalpalmtree.soil.biblesprout.reader.NumberBox
import com.symmetricalpalmtree.soil.biblesprout.reader.PageMarks
import com.symmetricalpalmtree.soil.biblesprout.reader.WordAtom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VersePicksTest {

    private fun jhn(chapter: Int, verse: Int) = 43_000_000 + chapter * 1000 + verse
    private val john3 = listOf((1..36).map { jhn(3, it) })

    /** John 3's verses after taps on [taps], as numbers. */
    private fun taps(vararg taps: Int) =
        taps.fold(emptySet<Int>()) { at, v -> VersePicks.tap(john3, at, jhn(3, v)) }.map { it % 1000 }.sorted()

    private fun label(runs: List<List<Int>>, picked: Set<Int>) = ReferenceCodec.label(VersePicks.passages(runs, picked))

    @Test
    fun `a tap outside the picks reaches it, a tap on one lets it go`() {
        assertEquals(listOf(16), taps(16))
        assertEquals(listOf(16, 17, 18), taps(16, 18))
        assertEquals(listOf(14, 15, 16), taps(16, 14))
        assertEquals(listOf(14, 16), taps(16, 14, 15))
        assertEquals(emptyList<Int>(), taps(16, 16))
    }

    @Test
    fun `a tap in a gap picks that verse alone, and one past the end leaves the gap`() {
        assertEquals(listOf(1, 3, 5), taps(1, 5, 2, 3, 4, 3))
        assertEquals(listOf(1, 3, 4), taps(1, 3, 2, 4))
    }

    @Test
    fun `a verse that is not on screen picks nothing`() {
        assertEquals(emptySet<Int>(), VersePicks.tap(john3, emptySet(), jhn(4, 1)))
    }

    @Test
    fun `picks are named as ranges, in order`() {
        assertEquals("", label(john3, emptySet()))
        val picked = listOf(18, 14, 16, 15).map { jhn(3, it) }.toSet()
        assertEquals("John 3:14–16, 18", label(john3, picked))
        assertEquals("JHN:3:14-3:16,JHN:3:18-3:18", ReferenceCodec.encode(VersePicks.passages(john3, picked)))
    }

    @Test
    fun `a range runs over a verse the source leaves out, and across a chapter's end`() {
        val john5 = listOf(listOf(jhn(5, 2), jhn(5, 3), jhn(5, 5), jhn(5, 6)))
        assertEquals("John 5:3–5", label(john5, setOf(jhn(5, 3), jhn(5, 5))))
        val across = listOf(listOf(jhn(3, 35), jhn(3, 36), jhn(4, 1), jhn(4, 2)))
        assertEquals("John 3:36–4:1", label(across, setOf(jhn(3, 36), jhn(4, 1))))
    }

    @Test
    fun `a passage's ranges stay apart, and a verse shown twice is named once`() {
        val proverbs = listOf(20_003_005, 20_003_006)
        val runs = listOf(listOf(jhn(3, 16)), listOf(jhn(3, 18)), proverbs)
        assertEquals("John 3:16, 18; Proverbs 3:5–6", label(runs, runs.flatten().toSet()))
        // Reaching from John to Proverbs takes what is between them on the screen, and no more.
        assertEquals(setOf(jhn(3, 18), 20_003_005), VersePicks.tap(runs, setOf(jhn(3, 18)), 20_003_005))
        val twice = listOf(listOf(jhn(3, 16)), (14..18).map { jhn(3, it) })
        assertEquals("John 3:16, 14–15, 17", label(twice, listOf(14, 15, 16, 17).map { jhn(3, it) }.toSet()))
    }

    @Test
    fun `a page runs on with the last verse numbered before it`() {
        val pages = listOf(
            listOf(NumberAtom(1, jhn(3, 1)), WordAtom("a"), NumberAtom(2, jhn(3, 2)), WordAtom("b")),
            listOf(WordAtom("c")),
            listOf(WordAtom("d"), NumberAtom(3, jhn(3, 3)), WordAtom("e")),
        )
        assertEquals(listOf(0, jhn(3, 2), jhn(3, 2)), ChapterPaginator.runningVerses(pages))
    }

    @Test
    fun `a psalm's first verse is numbered where its words begin, once`() {
        val v1 = 19_023_001
        val title = RenderBlock(1, "d", v1, "1 A Psalm of David.", listOf(VerseMark(0, 1, v1, 1)))
        val body = RenderBlock(2, "q1", v1, "The LORD is my shepherd;", emptyList())
        val rest = RenderBlock(3, "q2", v1, "I shall not want.", emptyList())
        fun numbers(vararg blocks: RenderBlock) =
            ChapterPaginator.atomsForBlocks(blocks.toList(), emptyList()).filterIsInstance<NumberAtom>().map { it.number }
        assertEquals(listOf(1), numbers(title, body, rest))
        val second = RenderBlock(2, "q1", v1 + 1, "2 He makes me", listOf(VerseMark(0, 1, v1 + 1, 2)))
        assertEquals(listOf(2), numbers(title, second))
    }

    @Test
    fun `a tap near a number is on it, and the nearer of two wins`() {
        val boxes = listOf(NumberBox(1, 100f, 0f, 110f, 40f), NumberBox(2, 140f, 0f, 150f, 40f))
        fun at(x: Float, y: Float) = PageMarks.numberAt(boxes, x, y, 20f, 8f)
        assertEquals(1, at(105f, 20f))
        assertEquals(1, at(82f, 46f))
        assertEquals(1, at(122f, 20f))
        assertEquals(2, at(128f, 20f))
        assertNull(at(75f, 20f))
        assertNull(at(105f, 50f))
    }
}
