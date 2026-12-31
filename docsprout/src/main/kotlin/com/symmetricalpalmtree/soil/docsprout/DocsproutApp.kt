package com.symmetricalpalmtree.soil.docsprout

import android.app.Application
import com.symmetricalpalmtree.soil.paper.core.Immersive
import com.symmetricalpalmtree.soil.seamkit.SeamConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DocsproutApp : Application() {

    /** The one way to Soil, for the process. */
    lateinit var soil: SeamConnection
        private set

    override fun onCreate() {
        super.onCreate()
        Immersive.everywhere(this)
        soil = SeamConnection(this, BuildConfig.SOIL_PACKAGE)
    }

    /** One call at a time, so a flip and the ask after it cross the seam in the order they were made. */
    private val seamSerial = Dispatchers.IO.limitedParallelism(1)

    /** The bars' hidden state, Soil's one flag for every app (`SharedChrome`), or null when Soil
     *  cannot say. */
    suspend fun sharedChromeHidden(): Boolean? =
        withContext(seamSerial) { runCatching { soil.seam().chromeHidden() }.getOrNull() }

    /** The person hid or showed the bars here: Soil's flag follows. */
    fun putSharedChromeHidden(hidden: Boolean) {
        appScope.launch(seamSerial) { runCatching { soil.seam().setChromeHidden(hidden) } }
    }

    companion object {
        /** Outlives every screen, so a save that must finish always does. */
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}
