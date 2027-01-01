package com.symmetricalpalmtree.soil.biblesprout

import com.symmetricalpalmtree.soil.bibleref.*

import com.symmetricalpalmtree.soil.biblesprout.reader.Atom
import com.symmetricalpalmtree.soil.biblesprout.reader.BreakAtom
import com.symmetricalpalmtree.soil.biblesprout.reader.ChapterPaginator
import com.symmetricalpalmtree.soil.biblesprout.reader.Flow
import com.symmetricalpalmtree.soil.biblesprout.reader.HeadingAtom
import com.symmetricalpalmtree.soil.biblesprout.reader.HeadingKind
import com.symmetricalpalmtree.soil.biblesprout.reader.NumberAtom
import com.symmetricalpalmtree.soil.biblesprout.reader.ReaderPage
import com.symmetricalpalmtree.soil.biblesprout.reader.WordAtom

/**
 * One paginated **passage**, ready to page through — [ChapterPages]' sibling for
 * the reference the notebook followed here. It carries no anchors and no [ChapterRef] of its
 * own: a passage is not a place the reader can be left, so **no position is written from it**
 * (`REFERENCE_PLAN.md`), and there is nothing to flow into off either end.
 *
 * [openAt] / [openVerse] are the **first verse shown** ([PassageAtoms.openAt]) — where the Full
 * chapter door goes, and the one thing a passage says about the wider book. Not the first
 * range's start: a range the source has nothing for is skipped, and its chapter is not there.
 */
class PassagePages(
    /** The wire the host handed us, kept verbatim: it is this showing's identity in the recents. */
    val wire: String,
    /** The canonical label — the screen's title ("John 3:14–18; Proverbs 3:5–6"). */
    val label: String,
    val pages: List<List<Atom>>,
    val rendered: List<ReaderPage>,
    val openAt: ChapterRef,
    val openVerse: Int,
    /** The verses each range of the reference shows, as the runs [VersePicks] works over. */
    val verseRuns: List<List<Int>>,
) {
    val size: Int get() = pages.size
}

/**
 * The passage view's atom stream, as arithmetic — pure Kotlin over
 * [VerseSlice]s, so it is JVM-tested without a database or a font.
 *
 * A passage is **not** a chapter: the rich block layer (paragraphs, poetry lines, section
 * headings, footnote callers) describes a whole chapter's typesetting, and half a chapter of it
 * read out of the middle would open on a hanging poetry indent or a heading belonging to verses
 * that are not here. So the passage view flows each verse's own text instead — the
 * reader's own **paragraph** — and marks structure only where the reference itself changes
 * subject: a MAJOR heading naming the book and chapter at every crossing, the shape Biblesprout's
 * passage view had.
 *
 * **Never logged**: what these atoms carry is scripture, and where they come from is a reference.
 */
object PassageAtoms {

    /**
     * [verses] (already in reading order, the ranges concatenated as written) as atoms: at every
     * (book, chapter) change a heading and a fresh paragraph, then each verse's superscript
     * number and its words. Words split on spaces — the paginator cuts on atom boundaries, so a
     * word is the smallest thing a page can end on.
     */
    fun atomsFor(verses: List<VerseSlice>): List<Atom> {
        val atoms = ArrayList<Atom>()
        var usfm: String? = null
        var chapter = 0
        for (row in verses) {
            if (row.usfm != usfm || row.chapter != chapter) {
                usfm = row.usfm
                chapter = row.chapter
                atoms.add(
                    HeadingAtom("${Canon.chapterTitleName(row.usfm)} ${row.chapter}", HeadingKind.MAJOR),
                )
                // One paragraph per chapter run: the verses of one chapter read as one block of
                // prose, and the next crossing opens its own.
                atoms.add(BreakAtom(Flow.PARAGRAPH))
            }
            atoms.add(NumberAtom(row.verse, row.verseKey))
            for (span in row.spans) {
                var i = 0
                while (i < span.text.length) {
                    if (span.text[i] == ' ') { i++; continue }
                    val end = span.text.indexOf(' ', i).let { if (it < 0) span.text.length else it }
                    atoms.add(WordAtom(span.text.substring(i, end), span.blockId, span.start + i))
                    i = end
                }
            }
        }
        return atoms
    }

    /**
     * Where the Full chapter door opens: the chapter and verse of the first of [verses], the
     * first verse actually shown. Null for none.
     */
    fun openAt(verses: List<VerseSlice>): Pair<ChapterRef, Int>? =
        verses.firstOrNull()?.let { ChapterRef(it.usfm, it.chapter) to it.verse.coerceAtLeast(1) }
}

/**
 * Builds a [PassagePages] out of a wire — the passage view's whole IO half.
 *
 * It owns nothing: the source, the typography and the build monitor are [ChapterLoader]'s
 * ([ChapterLoader.withSource]), so one screen has one open database, one `TextPaint`, and one
 * thread measuring it at a time. Closing is the chapter loader's too.
 *
 * **Every method here blocks — call it on `Dispatchers.IO`, never Main.**
 */
class PassageLoader(private val chapters: ChapterLoader) {

    /**
     * [wire] read, flowed and paginated for a page of [width] × [height] px. A range the source
     * has nothing for is **skipped** — a reference can outlive a source that omits a book — but a
     * wire that yields no verses at all throws: there is no passage to show, and the screen says
     * so with its problem dialog.
     *
     * Both page heights are the same: a passage has no big chapter number over its first page,
     * because it usually does not start at a chapter's beginning.
     */
    fun passage(wire: String, width: Int, height: Int): PassagePages {
        val passages = ReferenceCodec.decode(wire) ?: error("unreadable reference")
        return chapters.withSource { db, typo ->
            val ranges = passages.flatMap { it.ranges }.map { db.slicesForRange(it.startKey, it.endKey) }
            val verses = ranges.flatten()
            val (openAt, openVerse) = PassageAtoms.openAt(verses) ?: error("no verses for the reference")
            val atoms = PassageAtoms.atomsFor(verses)
            val safety = typo.dp(ChapterLoader.SAFETY_PAD_DP)
            val pages = ChapterPaginator.paginate(
                atoms,
                typo,
                width,
                firstPageHeight = height - safety,
                otherPageHeight = height - safety,
            )
            check(pages.isNotEmpty()) { "no pages for the reference" }
            // Laid out here, on IO: a page turn then costs one invalidate on Main.
            val running = ChapterPaginator.runningVerses(pages)
            val rendered = pages.mapIndexed { index, page -> typo.bodyPage(page, width, running[index]) }
            PassagePages(
                wire = wire,
                label = ReferenceCodec.label(passages),
                pages = pages,
                rendered = rendered,
                openAt = openAt,
                openVerse = openVerse,
                verseRuns = ranges.map { range -> range.map { it.verseKey } },
            )
        }
    }
}
