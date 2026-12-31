package com.symmetricalpalmtree.soil.paper.core

import android.os.Build

/**
 * Whether the device answers a finger at all.
 *
 * The Penstar eNote Mini ("MINI") has a pen and five hardware buttons and no finger touch, by
 * design. Android cannot be asked: it reports a multi-touch screen there all the same, so the
 * devices are named. Where this is true the buttons ([DeviceButtons]) and a few toolbar buttons
 * stand where the finger gestures were (Greg, 2026-12-29); everywhere else nothing changes.
 */
object FingerTouch {

    val absent: Boolean by lazy { isAbsentOn(Build.BRAND, Build.MODEL) }

    fun isAbsentOn(brand: String?, model: String?): Boolean =
        brand.equals("HANVON", ignoreCase = true) && model == "N10mini"
}
