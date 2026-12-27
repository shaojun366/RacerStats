package com.example.racerstats.appearance

import android.content.Context
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import com.google.android.material.R.attr
import com.google.android.material.color.MaterialColors

// Resolve against the view's current theme, including per-card preview contexts.
@ColorInt
private fun Context.color(@AttrRes attribute: Int) = MaterialColors.getColor(this, attribute, "Red Arc")

internal val Context.skinPrimary get() = color(attr.colorPrimary)
internal val Context.skinSecondary get() = color(attr.colorSecondary)
internal val Context.skinWarning get() = color(attr.colorTertiary)
internal val Context.skinSurface get() = color(attr.colorSurface)
internal val Context.skinLine get() = color(attr.colorOutlineVariant)
internal val Context.skinMuted get() = color(attr.colorOnSurfaceVariant)
