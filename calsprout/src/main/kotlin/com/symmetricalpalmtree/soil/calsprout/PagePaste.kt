package com.symmetricalpalmtree.soil.calsprout

import com.symmetricalpalmtree.gpaper.core.model.Stroke
import com.symmetricalpalmtree.soil.seamkit.clip.ClipEnvelope
import com.symmetricalpalmtree.soil.seamkit.clip.InkClip

/**
 * Which of a copied page's ink Paste page lays on the showing calendar page: pure, JVM-tested.
 *
 * A Day is copied as two pages, AM then PM, and only one half shows at a time. The half that
 * shows takes its own half's ink; where that half is empty, the first page that has any. Always
 * taking the first said "no ink" for a day written on in the afternoon (Greg, 2026-12-31).
 */
object PagePaste {

    /** [half] is the showing Day's, or 0 for a Month or a Week. */
    fun strokes(env: ClipEnvelope, half: Int): List<Stroke> {
        val all = InkClip.strokesOf(env)
        val pages = env.rows.filter { it.type == "page" }.sortedBy { it.order }.map { it.id }
        if (pages.isEmpty()) return all
        val pageOf = env.rows.associate { it.id to it.parentId }
        val byPage = pages.map { page -> all.filter { pageOf[it.id] == page } }
        return byPage.getOrNull(half)?.takeIf { it.isNotEmpty() } ?: byPage.firstOrNull { it.isNotEmpty() } ?: emptyList()
    }
}
