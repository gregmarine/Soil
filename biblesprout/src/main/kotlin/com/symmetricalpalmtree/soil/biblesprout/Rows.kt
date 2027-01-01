package com.symmetricalpalmtree.soil.biblesprout

import com.symmetricalpalmtree.soil.bibleref.*

/**
 * The rows [BibleDatabase] reads out of a `.bible` source. Pure data — no
 * Android, no SQLite — so the paginator that consumes them is JVM-testable.
 *
 * Ported from Biblesprout (`data/BibleDatabase.kt`), trimmed to the reader's
 * shapes; cross-references joined at an earlier arc.
 */

/** One book of the source's `book` table, in canonical order. */
data class BookRow(
    val usfm: String,
    val ordinal: Int,
    val name: String,
    val testament: Testament,
    val chapterCount: Int,
)

/** A superscript verse-number span within a [RenderBlock]'s [RenderBlock.content]. */
data class VerseMark(val start: Int, val end: Int, val verseKey: Int, val number: Int)

/**
 * One display block from the rich layer: a paragraph, a poetry line, a section
 * heading or a stanza break, in document order. [content] is the display text
 * (verse-number digits inlined; [verses] locates them); [kind] is the USFM marker
 * (`p`, `pmo`, `q1`, `q2`, `b`, `s1`, `s2`, `d`, `r`, `li1`, …).
 */
data class RenderBlock(
    val id: Int,
    val kind: String,
    val startKey: Int?,
    val content: String,
    val verses: List<VerseMark>,
)

/**
 * A footnote: its caller sits at [offset] chars into block [blockId]'s content;
 * [text] is the body, [label] the origin reference (e.g. "1:6"). The reader
 * renders the caller as a superscript `*`; since an earlier arc a finger tap on it opens
 * [text] in a popup, with the note's own cross-references tappable inside it.
 */
data class Footnote(
    val id: Int,
    val blockId: Int,
    val offset: Int,
    val verseKey: Int?,
    val label: String?,
    val text: String,
)

/**
 * One cross-reference span: `[start, end)` chars of its source's display text — a
 * `\r` parallel-passage block's `content` when [sourceKind] is `block`, a footnote's `text`
 * when it is `note` — pointing at the inclusive verse-key range [targetStartKey]..[targetEndKey].
 * The builder resolved the target from the USFM code or, failing that, the display text's own
 * book name, and refused anything outside the canon — so a row here always lands somewhere
 * (`tools/bible/build_bible_db.py`, `_check_xrefs`).
 */
data class Xref(
    val sourceKind: String,
    val sourceId: Int,
    val start: Int,
    val end: Int,
    val targetStartKey: Int,
    val targetEndKey: Int,
) {
    val fromBlock: Boolean get() = sourceKind == KIND_BLOCK
    val fromNote: Boolean get() = sourceKind == KIND_NOTE

    companion object {
        const val KIND_BLOCK = "block"
        const val KIND_NOTE = "note"
    }
}

/**
 * One verse of the source's `verse` table — the plain-text layer, clean of block structure
. Copy and the
 * passage service put these into words; the passage view flows [VerseSlice]s, which are the same
 * text with its address kept.
 */
data class VerseRow(
    val verseKey: Int,
    val usfm: String,
    val chapter: Int,
    val verse: Int,
    val text: String,
)

/** Part of a verse's text as it stands in one block: [text] is block [blockId]'s content from
 *  [start] on. */
data class SliceSpan(val blockId: Int, val start: Int, val text: String)

/**
 * One verse as the spans of the blocks its text is printed in: [VerseRow.text] word for word
 * (the builder fails if any verse is not: `_check_slices`), with every word's address.
 */
data class VerseSlice(
    val verseKey: Int,
    val usfm: String,
    val chapter: Int,
    val verse: Int,
    val spans: List<SliceSpan>,
) {
    companion object {
        /** The block kinds whose text is a verse's own: `BODY_KINDS` in the builder, and the two
         *  must agree. A psalm's superscription (`d`) is verse 1's. */
        private val BODY_KINDS = setOf(
            "p", "pmo", "pc", "pi", "pm", "mi", "nb", "q1", "q2", "q3", "qr", "qc", "li1", "li2", "li3", "d",
        )

        /**
         * The verses of one chapter whose key is in [keys], out of the chapter's [blocks] in
         * reading order. A verse marker moves the verse in a block of any kind; only the body
         * kinds give it text. A verse with no text is still here, with no spans.
         */
        fun of(usfm: String, chapter: Int, blocks: List<RenderBlock>, keys: IntRange): List<VerseSlice> {
            val spans = LinkedHashMap<Int, Pair<Int, MutableList<SliceSpan>>>()
            var current: MutableList<SliceSpan>? = null
            for (block in blocks) {
                var from = 0
                fun take(to: Int) {
                    if (block.kind !in BODY_KINDS || to <= from) return
                    val text = block.content.substring(from, to)
                    if (text.isNotBlank()) current?.add(SliceSpan(block.id, from, text))
                }
                for (mark in block.verses) {
                    take(mark.start)
                    current = if (mark.verseKey in keys) {
                        spans.getOrPut(mark.verseKey) { mark.number to ArrayList() }.second
                    } else {
                        null
                    }
                    from = mark.end
                }
                take(block.content.length)
            }
            return spans.map { (key, slice) -> VerseSlice(key, usfm, chapter, slice.first, slice.second) }
                .sortedBy { it.verseKey }
        }
    }
}

/**
 * An original-language word and the English it became: chars `[start, end)` of a block, which may
 * be several printed words ("In the beginning"). [original] is the form that stands in the verse,
 * not the dictionary's. A few words have no Strong's number.
 */
data class BibleWord(
    val start: Int,
    val end: Int,
    val english: String,
    val strongs: String?,
    val original: String?,
    val translit: String?,
    val parsing: String?,
) {
    companion object {
        /**
         * The one of [words], all printed in the word pressed, that the char at [offset] is in.
         * One printed word can hold two ("earth—the"), and a press on the punctuation between or
         * around them means the nearest.
         */
        fun pressed(words: List<BibleWord>, offset: Int): BibleWord? =
            words.minByOrNull { if (offset < it.start) it.start - offset else maxOf(0, offset - it.end + 1) }
    }
}

/** Where an original word stands in English: chars `[start, end)` of block [blockId]. */
data class WordUse(val blockId: Int, val start: Int, val end: Int)

/** A verse that uses a word, with the word's English in it: [found], ranges of the hit's text. */
data class UseHit(val hit: SearchHit, val found: List<IntRange>) {
    companion object {
        /**
         * [slice] as the plain line `verse.text` holds, with [uses] found in it by their
         * addresses: the word itself, and not another that is spelled as it is ("and" is in most
         * verses twice, and seldom from the same word).
         */
        fun of(slice: VerseSlice, uses: List<WordUse>): UseHit {
            val text = StringBuilder()
            val found = ArrayList<IntRange>()
            for (span in slice.spans) {
                val here = uses.filter { it.blockId == span.blockId && it.start < span.start + span.text.length && it.end > span.start }
                val at = IntArray(here.size) { -1 }
                var gap = text.isNotEmpty()
                span.text.forEachIndexed { i, c ->
                    if (c.isWhitespace()) { gap = text.isNotEmpty(); return@forEachIndexed }
                    if (gap) text.append(' ')
                    gap = false
                    here.forEachIndexed { n, use -> if (at[n] < 0 && span.start + i in use.start until use.end) at[n] = text.length }
                    text.append(c)
                    here.forEachIndexed { n, use -> if (span.start + i == use.end - 1) found.add(at[n] until text.length) }
                }
            }
            return UseHit(
                SearchHit(slice.verseKey, slice.usfm, slice.chapter, slice.verse, text.toString()),
                found.sortedBy { it.first },
            )
        }

        /**
         * The same out of the verse's plain [row] and only the [blocks] its [uses] stand in: each
         * block's part of the verse is looked for in the verse. Null when a part is not there
         * exactly once, and where the word stands cannot be told without the rest of the blocks.
         */
        fun of(row: VerseRow, blocks: Map<Int, RenderBlock>, uses: List<WordUse>): UseHit? {
            val found = ArrayList<IntRange>()
            for ((id, here) in uses.groupBy { it.blockId }) {
                val block = blocks[id] ?: return null
                val from = block.verses.firstOrNull { it.verseKey == row.verseKey }?.end ?: 0
                val to = block.verses.firstOrNull { it.start >= from }?.start ?: block.content.length
                val span = SliceSpan(id, from, block.content.substring(from, to))
                val part = of(VerseSlice(row.verseKey, row.usfm, row.chapter, row.verse, listOf(span)), here)
                val at = row.text.indexOf(part.hit.text)
                if (at < 0 || row.text.indexOf(part.hit.text, at + 1) >= 0) return null
                part.found.mapTo(found) { it.first + at..it.last + at }
            }
            return UseHit(
                SearchHit(row.verseKey, row.usfm, row.chapter, row.verse, row.text),
                found.sortedBy { it.first },
            )
        }
    }
}

/** The verses that use one Strong's number, in reading order: at most [MAX], and the true
 *  [total] of them. */
data class WordUses(val strongs: String, val verses: List<UseHit>, val total: Int) {
    val capped: Boolean get() = total > verses.size

    companion object {
        /** Most numbers stand in a handful of verses; the Greek article in more than five
         *  thousand, which no one turns through. */
        const val MAX = 300
    }
}

/** One entry of the dictionary, under its Strong's number ("H7225", "G976"). */
data class LexiconEntry(
    val strongs: String,
    val lemma: String?,
    val pronounce: String?,
    val derivation: String?,
    val definition: String?,
    val usage: String?,
)

/** What the word panel shows: the word, and its entry when the dictionary has one. */
data class WordStudy(val word: BibleWord, val entry: LexiconEntry?)
