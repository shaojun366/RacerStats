package com.example.racerstats.appearance

import android.content.Context
import androidx.annotation.StyleRes
import androidx.core.content.edit
import com.example.racerstats.R

/** Persist a stable key independent of the display name, resource IDs and list order. */
internal enum class Skin(private val key: String, @StyleRes val theme: Int) {
    EMBER("ember", R.style.Theme_RedArc_Ember),
    PULSE("pulse", R.style.Theme_RedArc_Pulse),
    ICE("ice", R.style.Theme_RedArc_Ice),
    NIGHT("night", R.style.Theme_RedArc_Night);

    fun save(context: Context) = preferences(context).edit { putString(SKIN, key) }

    companion object {
        private const val SKIN = "skin"
        private fun preferences(context: Context) = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

        fun current(context: Context): Skin {
            val saved = preferences(context).getString(SKIN, null)
            // Read 1.1 palette choices without exposing retired names in the interface.
            return when (saved) {
                "unit01" -> PULSE
                "zero" -> ICE
                "gt" -> NIGHT
                else -> entries.firstOrNull { it.key == saved } ?: EMBER
            }
        }
    }
}
