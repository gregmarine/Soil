package com.symmetricalpalmtree.soil.calsprout

import com.symmetricalpalmtree.gpaper.core.model.Stroke
import com.symmetricalpalmtree.soil.seamkit.clip.ClipEnvelope
import com.symmetricalpalmtree.soil.seamkit.clip.InkClip

/**
 * What Paste page lays on the calendar, by what was copied (Greg, 2026-12-31): one page's ink on
 * the page showing; a full day's on both halves of the day showing. Pure, JVM-tested.
 */
object PagePaste {

    /** A copied full day: each half's ink. */
    class Day(val am: List<Stroke>, val pm: List<Stroke>)

    /** The full day in [env], or null when it holds one page. */
    fun day(env: ClipEnvelope): Day? =
        InkClip.pagesOf(env).takeIf { it.size == 2 }?.let { (am, pm) -> Day(am.strokes, pm.strokes) }

    /** The ink for a page that takes one: the first copied page that has any. A full day pasted on
     *  a month or a week is this; two pages' ink never lands on one. */
    fun strokes(env: ClipEnvelope): List<Stroke> =
        InkClip.pagesOf(env).firstOrNull { it.strokes.isNotEmpty() }?.strokes.orEmpty()
}
