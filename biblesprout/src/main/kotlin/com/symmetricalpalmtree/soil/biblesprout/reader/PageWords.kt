package com.symmetricalpalmtree.soil.biblesprout.reader

import android.graphics.Rect

/** From a char of a drawn page to the word it belongs to in the source: pure, JVM-tested. */
object PageWords {

    /**
     * The printed word that holds char [at] of [text], addressed through [sources] (sorted, as the
     * page was built), or null when that char is a space or is not the scripture's own. The word
     * runs between spaces and never past its own span, so a footnote caller printed against it is
     * left out. [line] is asked for only on a hit.
     */
    fun at(sources: List<SourceSpan>, text: CharSequence, at: Int, line: () -> Rect): WordSpot? {
        if (at !in text.indices || text[at].isWhitespace()) return null
        val index = sources.binarySearch { if (it.end <= at) -1 else if (it.start > at) 1 else 0 }
        val span = sources.getOrNull(index) ?: return null
        var start = at
        while (start > span.start && !text[start - 1].isWhitespace()) start--
        var end = at + 1
        while (end < span.end && !text[end].isWhitespace()) end++
        val shift = span.blockStart - span.start
        return WordSpot(span.blockId, start + shift, end + shift, at + shift, line())
    }
}
