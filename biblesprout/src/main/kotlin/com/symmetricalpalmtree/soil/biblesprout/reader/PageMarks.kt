package com.symmetricalpalmtree.soil.biblesprout.reader

import com.symmetricalpalmtree.soil.bibleref.*

/**
 * A tappable span in a drawn page body: chars `[start, end)` of the body's text. Three
 * kinds — a cross-reference in a `\r` parallel-passage line, a footnote caller `*`, and a
 * verse's number.
 */
sealed interface PageMark {
    val start: Int
    val end: Int

    /** A cross-reference: a tap opens the inclusive verse-key range as a passage. */
    data class Reference(
        override val start: Int,
        override val end: Int,
        val targetStartKey: Int,
        val targetEndKey: Int,
    ) : PageMark

    /** A footnote caller: a tap opens footnote [footnoteId] in a popup. */
    data class Caller(override val start: Int, override val end: Int, val footnoteId: Int) : PageMark

    /** A verse's number: a tap picks verse [verseKey], or lets it go. */
    data class Number(override val start: Int, override val end: Int, val verseKey: Int) : PageMark
}

/**
 * Where verse [verseKey] stands on a page: chars `[start, end)` of the body's text, its number
 * included. A verse with a heading inside it has one on either side; a verse that runs on from
 * the page before has one from this page's first word.
 */
data class VerseSpan(val verseKey: Int, val start: Int, val end: Int)

/** A verse's number as it is drawn, in the view's coordinates: the line's height, the digits' width. */
class NumberBox(val verseKey: Int, val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * The hit rules — pure, JVM-tested. A reference span hits on `offset in start until end`, the
 * ordinary "which char is under the finger"; a caller is one superscript glyph, a target no wider
 * than a hyphen, so it also hits on the offset right after it (`start..end`) — the boundary the
 * layout answers for a finger landing on its right half. A verse's number is never found here: it
 * is small, and nothing else is near it to be tapped, so [numberAt] gives it room.
 */
object PageMarks {
    fun at(marks: List<PageMark>, offset: Int): PageMark? {
        for (mark in marks) {
            when (mark) {
                is PageMark.Reference -> if (offset >= mark.start && offset < mark.end) return mark
                is PageMark.Caller -> if (offset >= mark.start && offset <= mark.end) return mark
                is PageMark.Number -> Unit
            }
        }
        return null
    }

    /** The verse whose number is nearest ([x], [y]), within [roomX] and [roomY] of it, or null. */
    fun numberAt(boxes: List<NumberBox>, x: Float, y: Float, roomX: Float, roomY: Float): Int? {
        var nearest: NumberBox? = null
        var least = Float.MAX_VALUE
        for (box in boxes) {
            val dx = maxOf(box.left - x, x - box.right, 0f)
            val dy = maxOf(box.top - y, y - box.bottom, 0f)
            if (dx > roomX || dy > roomY || dx + dy >= least) continue
            nearest = box
            least = dx + dy
        }
        return nearest?.verseKey
    }
}
