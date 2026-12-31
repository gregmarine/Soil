package com.symmetricalpalmtree.soil.biblesprout

import android.content.Context

/** What Biblesprout remembers on this device alone. Where the reader was is in Soil's store. */
class BiblesproutPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("biblesprout", Context.MODE_PRIVATE)

    /** The bars' hidden state as it last was here: used only when Soil cannot say
     *  (`SharedChrome`). */
    var chromeHidden: Boolean
        get() = prefs.getBoolean(KEY_CHROME_HIDDEN, false)
        set(value) { prefs.edit().putBoolean(KEY_CHROME_HIDDEN, value).apply() }

    private companion object {
        const val KEY_CHROME_HIDDEN = "chromeHidden"
    }
}
