package com.symmetricalpalmtree.soil.shell

/** How the quick menu's two columns share its width. */
object MenuColumns {

    /** Each column takes its widest name and an equal part of what is left, so the gap from the
     *  widest name to the edge is the same on both sides. Halves when the names do not fit. */
    fun shares(width: Int, left: Float, right: Float): List<Float> {
        val spare = width - left - right
        if (spare <= 0f) return listOf(1f, 1f)
        return listOf(left + spare / 2, right + spare / 2)
    }
}
