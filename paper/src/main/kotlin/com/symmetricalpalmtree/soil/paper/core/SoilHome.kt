package com.symmetricalpalmtree.soil.paper.core

import android.content.Context
import android.util.Log

/** The way back to the Garden from any app: Soil's own launcher entry, brought to the front. */
object SoilHome {
    fun open(context: Context, soilPackage: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(soilPackage)
        if (intent == null) { Log.w("SoilHome", "Soil has no launcher entry"); return }
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w("SoilHome", "the Garden could not be opened: ${it.javaClass.simpleName}") }
    }
}
