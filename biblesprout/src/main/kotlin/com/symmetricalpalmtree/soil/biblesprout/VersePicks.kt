package com.symmetricalpalmtree.soil.biblesprout

import com.symmetricalpalmtree.soil.bibleref.*

/**
 * The verses picked by their numbers, as arithmetic (pure Kotlin, JVM-tested).
 *
 * What is on screen is its **runs**: one for a chapter, one for each range of a passage, each the
 * keys of the verses the source has there, in reading order. What is picked is a plain set of
 * those keys, so it may have gaps and knows nothing of pages.
 *
 * Never logged: a pick names where the user is reading.
 */
object VersePicks {

    /**
     * [picked] after a tap on the number of [key]: a picked verse is let go; a verse past either
     * end of the picks is reached, with everything between; a verse in a gap is picked alone.
     */
    fun tap(runs: List<List<Int>>, picked: Set<Int>, key: Int): Set<Int> {
        if (key in picked) return picked - key
        val order = runs.flatten().distinct()
        val at = order.indexOf(key)
        if (at < 0) return picked
        val first = order.indexOfFirst { it in picked }
        if (first < 0) return setOf(key)
        val last = order.indexOfLast { it in picked }
        return picked + when {
            at < first -> order.subList(at, first)
            at > last -> order.subList(last + 1, at + 1)
            else -> listOf(key)
        }
    }

    /**
     * [picked] as a reference, in the order it is read on screen; empty for no picks. Verses that
     * follow one another in a run are one range, across a chapter's end and over a number the
     * source leaves out (John 5:4). A verse a passage shows twice is named once.
     */
    fun passages(runs: List<List<Int>>, picked: Set<Int>): List<Passage> {
        val ranges = ArrayList<VerseRange>()
        val named = HashSet<Int>()
        for (run in runs) {
            var start = 0 // no verse has the key 0
            var end = 0
            fun close() {
                if (start != 0) ranges.add(VerseRange(start, end))
                start = 0
            }
            for (key in run) {
                if (key in picked && named.add(key)) {
                    if (start == 0) start = key
                    end = key
                } else {
                    close()
                }
            }
            close()
        }
        val out = ArrayList<Passage>()
        for (range in ranges) {
            val book = Canon.byOrdinal(VerseKey.ordinalOf(range.startKey))
            val before = out.lastOrNull()
            if (before?.book == book) out[out.size - 1] = Passage(book, before.ranges + range) else out.add(Passage(book, listOf(range)))
        }
        return out
    }
}
