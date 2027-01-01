package com.symmetricalpalmtree.soil.biblesprout

import android.database.sqlite.SQLiteDatabase
import java.io.Closeable

/**
 * Read-only accessor for the bundled dictionary (`strongs.lexicon`, installed by
 * [ContentInstaller]): Strong's Hebrew, Aramaic and Greek (1890, public domain), keyed by the
 * numbers the Bible's word layer stores. Opened as [BibleDatabase] is, and for the same reasons.
 * Blocking; call it off the main thread.
 */
class LexiconDatabase private constructor(private val db: SQLiteDatabase) : Closeable {

    override fun close() = db.close()

    /** The entry for a Strong's number ("H7225"), or null for one it does not have. */
    fun entry(strongs: String): LexiconEntry? =
        db.rawQuery(
            "SELECT lemma, pronounce, derivation, definition, usage FROM entry WHERE strongs = ?",
            arrayOf(strongs),
        ).use { c ->
            if (!c.moveToFirst()) return null
            LexiconEntry(
                strongs = strongs,
                lemma = c.getString(0),
                pronounce = c.getString(1),
                derivation = c.getString(2),
                definition = c.getString(3),
                usage = c.getString(4),
            )
        }

    companion object {
        /** Opens an installed `.lexicon` file read-only. Blocking. */
        fun open(path: String): LexiconDatabase =
            LexiconDatabase(SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY))
    }
}
