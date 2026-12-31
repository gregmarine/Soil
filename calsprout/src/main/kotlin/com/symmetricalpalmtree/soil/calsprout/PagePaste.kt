package com.symmetricalpalmtree.soil.calsprout

import com.symmetricalpalmtree.gpaper.core.model.Stroke
import com.symmetricalpalmtree.soil.seamkit.clip.ClipEnvelope
import com.symmetricalpalmtree.soil.seamkit.clip.InkClip

/**
 * Which ink Paste page lays on the showing calendar page: the first copied page that has any.
 * Pure, JVM-tested. A copy is one page; a Day copied by 1.0.0 is two, AM then PM, and taking
 * AM's alone said "no ink" for a day written on in the afternoon (Greg, 2026-12-31).
 */
object PagePaste {

    fun strokes(env: ClipEnvelope): List<Stroke> {
        val all = InkClip.strokesOf(env)
        val pageOf = env.rows.associate { it.id to it.parentId }
        val first = all.firstOrNull() ?: return emptyList()
        return all.filter { pageOf[it.id] == pageOf[first.id] }
    }
}
