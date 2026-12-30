package com.symmetricalpalmtree.soil.paper.ink

import com.symmetricalpalmtree.gpaper.penstar.PenstarEngine
import com.symmetricalpalmtree.gpaper.ratta.RattaEngine

/**
 * The g-paper engines a stroke page runs on, registered once from each app's `Application`.
 * Each engine answers only on its own hardware, so all of them are registered everywhere and
 * `GPaper.create` picks: Supernote's on a Nomad or a Manta, Penstar's on MINI.
 *
 * Sketchsprout does not use this: its raster page has no Penstar engine yet, so it registers
 * Supernote's alone.
 */
object PaperEngines {
    fun register() {
        RattaEngine.register()
        PenstarEngine.register()
    }
}
