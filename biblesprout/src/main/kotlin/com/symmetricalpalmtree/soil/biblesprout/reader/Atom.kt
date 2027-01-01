package com.symmetricalpalmtree.soil.biblesprout.reader

import com.symmetricalpalmtree.soil.bibleref.*

/**
 * The smallest unit the paginator moves around: a raised verse number or a
 * single word of body text. Pages are always cut on atom boundaries, so words
 * are never split and no fragile character-offset math is needed.
 *
 * Ported from Biblesprout (`reader/Atom.kt`). This reader
 * has no highlights, so their bookkeeping came out; the words' addresses in the
 * source came back with the word panel (2027-01-01); the heading's `minor` boolean grew into [HeadingKind], because the four
 * heading kinds render differently (decision 8: psalm superscriptions italic,
 * parallel-passage lines small italic). The heading's cross-reference links came
 * back at an earlier arc, when the parallel-passage lines became tappable.
 */
sealed interface Atom

/**
 * A verse number. [verseKey] is the canonical key it heads — what the reader
 * writes as its last-read position.
 */
data class NumberAtom(val number: Int, val verseKey: Int) : Atom

/**
 * A single word of body text, with the punctuation printed against it. It is chars
 * `[blockStart, blockStart + word.length)` of block [blockId]'s content, which is how a press on
 * it reaches the word layer; [blockId] 0 is a word with no address.
 */
data class WordAtom(val word: String, val blockId: Int = 0, val blockStart: Int = 0) : Atom

/**
 * A run of drawn text that stands in the source as it is drawn: its chars `[start, end)` are
 * block [blockId]'s content from [blockStart] on.
 */
data class SourceSpan(val start: Int, val end: Int, val blockId: Int, val blockStart: Int)

/**
 * How a [BreakAtom] starts a new line — the print structure carried over from the
 * USFM block `kind`. PARAGRAPH is prose (first-line indent); POETRY levels are
 * indented, wrapped-line-hanging poetry; STANZA is a blank separator line.
 */
enum class Flow { PARAGRAPH, POETRY1, POETRY2, POETRY_REFRAIN, LIST1, LIST2, STANZA }

/** Forces a new line in the flow, styled by [flow] (poetry indent, paragraph…). */
data class BreakAtom(val flow: Flow) : Atom

/**
 * What a centered heading line is, and therefore how it renders: a section
 * heading (`s1`/`ms`), a minor one (`s2`, `mr`, `qa`…), a `\r` parallel-passage
 * reference line, or a psalm superscription (`\d`).
 */
enum class HeadingKind { MAJOR, MINOR, REFERENCE, SUPERSCRIPTION }

/**
 * A tappable cross-reference inside a heading's text: chars `[start, end)` of
 * [HeadingAtom.text] point at the inclusive verse-key range [targetStartKey]..[targetEndKey].
 * Only `\r` parallel-passage lines carry any.
 */
data class XrefLink(val start: Int, val end: Int, val targetStartKey: Int, val targetEndKey: Int)

/** A centered heading rendered inline in the flow (e.g. "The Creation"), with any
 *  cross-reference [links] its text carries (a `\r` line's "(John 1:1–5; …)"). [sources] is
 *  set on a psalm's superscription alone: it is scripture, with Hebrew behind it. */
data class HeadingAtom(
    val text: String,
    val kind: HeadingKind,
    val links: List<XrefLink> = emptyList(),
    val sources: List<SourceSpan> = emptyList(),
) : Atom

/**
 * A footnote caller anchored between words. Rendered as a superscript `*`; a
 * finger tap opens footnote [id] in a popup.
 */
data class FootnoteAtom(val id: Int) : Atom
