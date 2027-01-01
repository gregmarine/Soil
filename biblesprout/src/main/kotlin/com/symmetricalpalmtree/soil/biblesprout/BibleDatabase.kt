package com.symmetricalpalmtree.soil.biblesprout

import com.symmetricalpalmtree.soil.bibleref.*

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.Closeable

/**
 * Read-only accessor for the bundled Bible source (`bsb.bible`, installed by
 * [ContentInstaller]). Plain `android.database.sqlite` — **no SQLCipher and no
 * Room**: the file is public-domain scripture shipped inside the APK, not user
 * data, and it is opened `OPEN_READONLY` so nothing here can ever write to it.
 *
 * All methods are blocking; call them off the main thread (`Dispatchers.IO`).
 *
 * Search is here, over the source's **FTS4** index — see [search]; cross-references in
 * [xrefsForChapter]; the original words in [wordsIn].
 */
class BibleDatabase private constructor(
    private val db: SQLiteDatabase,
    /** The source's `metadata` table as a plain map (id, title, versification…). */
    val metadata: Map<String, String>,
) : Closeable {
    val id: String get() = metadata["id"] ?: "unknown"
    val title: String get() = metadata["title"] ?: id

    override fun close() = db.close()

    /** The source's books in canonical order, with the chapter count of each. */
    fun books(): List<BookRow> {
        val out = ArrayList<BookRow>(66)
        db.rawQuery(
            "SELECT usfm, ordinal, name, testament, chapter_count FROM book ORDER BY ordinal",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    BookRow(
                        usfm = c.getString(0),
                        ordinal = c.getInt(1),
                        name = c.getString(2),
                        testament = if (c.getString(3) == "OT") Testament.OLD else Testament.NEW,
                        chapterCount = c.getInt(4),
                    ),
                )
            }
        }
        return out
    }

    /**
     * The chapter's display blocks (paragraphs, poetry lines, headings, stanza
     * breaks) in reading order, each carrying its verse-number spans — the rich
     * layer the formatted reader renders. `usfm` is the book code (e.g. "PSA").
     */
    fun blocksForChapter(usfm: String, chapter: Int): List<RenderBlock> =
        blocksWhere("b.usfm = ? AND b.chapter = ?", arrayOf(usfm, chapter.toString()))

    /** The blocks [where] picks out of `block b`, in reading order, with their verse marks. */
    private fun blocksWhere(where: String, args: Array<String>?): List<RenderBlock> {
        val markers = HashMap<Int, MutableList<VerseMark>>()
        db.rawQuery(
            """
            SELECT vm.block_id, vm.start, vm.end, vm.verse_key, vm.number
            FROM verse_marker vm JOIN block b ON b.id = vm.block_id
            WHERE $where
            """.trimIndent(),
            args,
        ).use { c ->
            while (c.moveToNext()) {
                markers.getOrPut(c.getInt(0)) { mutableListOf() }
                    .add(VerseMark(c.getInt(1), c.getInt(2), c.getInt(3), c.getInt(4)))
            }
        }
        val out = ArrayList<RenderBlock>()
        db.rawQuery(
            "SELECT b.id, b.kind, b.start_key, b.content FROM block b WHERE $where ORDER BY b.id",
            args,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getInt(0)
                out.add(
                    RenderBlock(
                        id = id,
                        kind = c.getString(1),
                        startKey = if (c.isNull(2)) null else c.getInt(2),
                        content = c.getString(3),
                        verses = markers[id]?.sortedBy { it.start } ?: emptyList(),
                    ),
                )
            }
        }
        return out
    }

    /** The chapter's footnotes, each anchored to a block + caller offset. */
    fun footnotesForChapter(usfm: String, chapter: Int): List<Footnote> {
        val out = ArrayList<Footnote>()
        db.rawQuery(
            """
            SELECT f.id, f.block_id, f.offset, f.verse_key, f.label, f.text
            FROM footnote f JOIN block b ON b.id = f.block_id
            WHERE b.usfm = ? AND b.chapter = ?
            ORDER BY f.block_id, f.offset
            """.trimIndent(),
            arrayOf(usfm, chapter.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Footnote(
                        id = c.getInt(0),
                        blockId = c.getInt(1),
                        offset = c.getInt(2),
                        verseKey = if (c.isNull(3)) null else c.getInt(3),
                        label = if (c.isNull(4)) null else c.getString(4),
                        text = c.getString(5),
                    ),
                )
            }
        }
        return out
    }

    /**
     * The chapter's cross-references: those on its `\r` parallel-passage blocks and
     * those inside its footnotes' bodies, in one read — Biblesprout's query verbatim. Each row
     * is a char span of its source's display text plus the target verse-key range.
     */
    fun xrefsForChapter(usfm: String, chapter: Int): List<Xref> {
        val out = ArrayList<Xref>()
        db.rawQuery(
            """
            SELECT x.source_kind, x.source_id, x.start, x.end, x.target_start_key, x.target_end_key
            FROM xref x JOIN block b ON b.id = x.source_id
            WHERE x.source_kind = 'block' AND b.usfm = ? AND b.chapter = ?
            UNION ALL
            SELECT x.source_kind, x.source_id, x.start, x.end, x.target_start_key, x.target_end_key
            FROM xref x
              JOIN footnote f ON f.id = x.source_id
              JOIN block b ON b.id = f.block_id
            WHERE x.source_kind = 'note' AND b.usfm = ? AND b.chapter = ?
            """.trimIndent(),
            arrayOf(usfm, chapter.toString(), usfm, chapter.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Xref(
                        sourceKind = c.getString(0),
                        sourceId = c.getInt(1),
                        start = c.getInt(2),
                        end = c.getInt(3),
                        targetStartKey = c.getInt(4),
                        targetEndKey = c.getInt(5),
                    ),
                )
            }
        }
        return out
    }

    // --- an earlier arc: what a reference needs ----------------------------------

    /**
     * The verses whose key falls in `[startKey, endKey]`, in reading order — the `verse` table's
     * clean plain text. Keys are
     * app-controlled integers, so binding them is a formality kept anyway.
     */
    fun versesForRange(startKey: Int, endKey: Int): List<VerseRow> {
        val out = ArrayList<VerseRow>()
        db.rawQuery(
            "SELECT verse_key, usfm, chapter, verse, text FROM verse " +
                "WHERE verse_key BETWEEN ? AND ? ORDER BY verse_key",
            arrayOf(startKey.toString(), endKey.toString()),
        ).use { c -> while (c.moveToNext()) out.add(c.verseRow()) }
        return out
    }

    private fun Cursor.verseRow() = VerseRow(getInt(0), getString(1), getInt(2), getInt(3), getString(4))

    /** The verses whose key falls in `[startKey, endKey]`, in reading order, as [VerseSlice]s: the
     *  passage view's text. */
    fun slicesForRange(startKey: Int, endKey: Int): List<VerseSlice> {
        val chapters = ArrayList<Pair<String, Int>>()
        db.rawQuery(
            "SELECT usfm, chapter FROM verse WHERE verse_key BETWEEN ? AND ? " +
                "GROUP BY usfm, chapter ORDER BY MIN(verse_key)",
            arrayOf(startKey.toString(), endKey.toString()),
        ).use { c -> while (c.moveToNext()) chapters.add(c.getString(0) to c.getInt(1)) }
        return chapters.flatMap { (usfm, chapter) ->
            VerseSlice.of(usfm, chapter, blocksForChapter(usfm, chapter), startKey..endKey)
        }
    }

    // --- the original words -------------------------------------------------

    /** The original words whose English touches chars `[start, end)` of [blockId], in order. */
    fun wordsIn(blockId: Int, start: Int, end: Int): List<BibleWord> {
        val out = ArrayList<BibleWord>()
        db.rawQuery(
            """
            SELECT w.start, w.end, substr(b.content, w.start + 1, w.end - w.start),
                   w.strongs, f.original, f.translit, m.text
            FROM word w
              JOIN block b ON b.id = w.block_id
              LEFT JOIN form f ON f.id = w.form_id
              LEFT JOIN morphology m ON m.id = w.morph_id
            WHERE w.block_id = ? AND w.start < ? AND w.end > ?
            ORDER BY w.start
            """.trimIndent(),
            arrayOf(blockId.toString(), end.toString(), start.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    BibleWord(
                        start = c.getInt(0),
                        end = c.getInt(1),
                        english = c.getString(2),
                        strongs = c.getString(3),
                        original = c.getString(4),
                        translit = c.getString(5),
                        parsing = c.getString(6),
                    ),
                )
            }
        }
        return out
    }

    /**
     * Every verse whose English shows the original word [strongs], in reading order, the first
     * [WordUses.MAX] of them, each with the word's own English found in it. A verse that uses it
     * twice is here once. The source holds only words with English of their own, so the count is
     * of verses that show the word.
     */
    fun usesOf(strongs: String): WordUses {
        val total = db.rawQuery("SELECT COUNT(DISTINCT verse_key) FROM word WHERE strongs = ?", arrayOf(strongs))
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }
        // By verse, and the verses in order. Bounded in the statement: a cursor counts every row
        // it could give, and the article has ten thousand.
        val uses = LinkedHashMap<Int, MutableList<WordUse>>()
        db.rawQuery(
            "SELECT verse_key, block_id, start, end FROM word WHERE strongs = ?1 AND verse_key IN " +
                "(SELECT DISTINCT verse_key FROM word WHERE strongs = ?1 ORDER BY verse_key LIMIT ${WordUses.MAX}) " +
                "ORDER BY verse_key",
            arrayOf(strongs),
        ).use { c ->
            while (c.moveToNext()) {
                uses.getOrPut(c.getInt(0)) { ArrayList(2) }.add(WordUse(c.getInt(1), c.getInt(2), c.getInt(3)))
            }
        }
        // Only the blocks the word stands in are read, in one go: whole chapters, for a word met
        // in two hundred of them, took a second. Keys and ids are the source's own integers.
        val ids = uses.values.flatMapTo(LinkedHashSet()) { at -> at.map { it.blockId } }
        val blocks = blocksWhere("b.id IN (${ids.joinToString(",")})", null).associateBy { it.id }
        val verses = ArrayList<UseHit>(uses.size)
        db.rawQuery(
            "SELECT verse_key, usfm, chapter, verse, text FROM verse " +
                "WHERE verse_key IN (${uses.keys.joinToString(",")}) ORDER BY verse_key",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val row = c.verseRow()
                val at = uses.getValue(row.verseKey)
                val hit = UseHit.of(row, blocks, at)
                    // A line the verse says twice: its whole run of blocks says which one it is.
                    ?: slicesForRange(row.verseKey, row.verseKey).firstOrNull()?.let { UseHit.of(it, at) }
                if (hit != null) verses.add(hit)
            }
        }
        return WordUses(strongs, verses, total)
    }

    // --- an earlier arc: search ------------------------------------------------

    /**
     * The verses [query]'s words are found in, best first: Biblesprout's
     * `search()`, over FTS4 instead of FTS5 — the platform `android.database.sqlite` this file
     * is opened with carries FTS3/4 on every Android release and cannot be assumed to carry
     * FTS5, and the extension bundles no engine of its own. FTS4 has no `rank`, so the ranking is
     * ours: every matching row's `matchinfo` blob is read (rowid + a few dozen bytes — cheap even
     * for a ubiquitous prefix), scored by [SearchRank.bm25] on the caller's thread, and only the
     * best [SearchQuery.MAX_HITS] rows are then read in full. The count is the true count.
     *
     * The match expression is bound, never interpolated; [SearchQuery] guarantees it is a
     * syntax-safe list of lowercase prefix tokens. **Neither the query nor a hit is logged.**
     */
    fun search(query: String): SearchResults {
        val tokens = SearchQuery.tokens(query)
        val match = SearchQuery.matchExpression(query) ?: return SearchResults(query, tokens, emptyList(), 0)
        // A ubiquitous prefix ("the*") matches most of the book: the rows are scored into
        // primitive arrays and only the best MAX_HITS are kept, never a boxed pair per row and a
        // full sort to take a hundred.
        val scored = SearchRank.Scored()
        db.rawQuery(
            "SELECT rowid, matchinfo(verse_fts, 'pcnalx') FROM verse_fts WHERE verse_fts MATCH ?",
            arrayOf(match),
        ).use { c ->
            while (c.moveToNext()) scored.add(c.getInt(0), SearchRank.bm25(c.getBlob(1)))
        }
        if (scored.size == 0) return SearchResults(query, tokens, emptyList(), 0)
        val keys = scored.top(SearchQuery.MAX_HITS)
        val rows = HashMap<Int, SearchHit>(keys.size * 2)
        // Keys are app-controlled integers straight out of the index, so the IN list is built
        // from them directly; there is nothing user-typed in it.
        db.rawQuery(
            "SELECT verse_key, usfm, chapter, verse, text FROM verse WHERE verse_key IN (${keys.joinToString(",")})",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                rows[c.getInt(0)] = SearchHit(c.getInt(0), c.getString(1), c.getInt(2), c.getInt(3), c.getString(4))
            }
        }
        return SearchResults(query, tokens, keys.mapNotNull { rows[it] }, scored.size)
    }

    /** The chapter count of [usfm] in the source, or 0 for a book it does not carry. */
    fun chapterCount(usfm: String): Int =
        db.rawQuery("SELECT chapter_count FROM book WHERE usfm = ?", arrayOf(usfm))
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** Whether exactly this verse exists in the source. */
    fun verseExists(verseKey: Int): Boolean =
        db.rawQuery("SELECT 1 FROM verse WHERE verse_key = ? LIMIT 1", arrayOf(verseKey.toString()))
            .use { it.moveToFirst() }

    companion object {
        /** Opens an installed `.bible` file read-only. Blocking. */
        fun open(path: String): BibleDatabase {
            val db = SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY)
            val meta = try {
                readMetadata(db)
            } catch (e: Exception) {
                db.close() // a torn install: the handle must not outlive the failure
                throw e
            }
            return BibleDatabase(db, meta)
        }

        /** Reads a source database's `metadata` key/value table into a map. */
        private fun readMetadata(db: SQLiteDatabase): Map<String, String> {
            val meta = LinkedHashMap<String, String>()
            db.rawQuery("SELECT key, value FROM metadata", null).use { c ->
                while (c.moveToNext()) meta[c.getString(0)] = c.getString(1)
            }
            return meta
        }
    }
}
