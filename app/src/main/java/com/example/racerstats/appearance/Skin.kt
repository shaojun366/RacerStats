package com.example.racerstats.appearance

import android.content.Context
import androidx.annotation.StyleRes
import androidx.core.content.edit
import com.example.racerstats.R

/** Persist a stable key independent of the display name, resource IDs and list order. */
internal enum class Skin(private val key: String, @StyleRes val theme: Int) {
    ASUKA("asuka", R.style.Theme_RedArc_Asuka),
    UNIT_01("unit01", R.style.Theme_RedArc_Unit01),
    ZERO("zero", R.style.Theme_RedArc_Zero),
    NIGHT_GT("gt", R.style.Theme_RedArc_GT);

    fun save(context: Context) = preferences(context).edit { putString(SKIN, key) }

    companion object {
        private const val SKIN = "skin"
        private fun preferences(context: Context) = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

        fun current(context: Context): Skin {
            val saved = preferences(context).getString(SKIN, null)
            return entries.firstOrNull { it.key == saved } ?: ASUKA
        }
    }
}
