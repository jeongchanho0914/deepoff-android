package pony.tothemoon.focusguard.ui.screens

import android.content.Context

/** The chosen character id kept on the phone, so the lock overlay can show it without the network. */
object LocalCharacter {
    private const val PREFS = "deepoff_profile_local"
    private const val KEY = "character_id"

    fun get(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    fun set(context: Context, id: String?) {
        if (id == null || id == get(context)) return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, id).apply()
    }
}
