package com.example.racerstats.appearance

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.view.View
import kotlin.math.roundToInt

/** Tile one small, static grid. Scrolling or updating the stopwatch never rebuilds it. */
internal fun View.installCommandGrid() {
    if (!context.commandDisplay) return
    val density = resources.displayMetrics.density
    val step = (24 * density).roundToInt()
    val tile = Bitmap.createBitmap(step * 4, step * 4, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(tile)
    val pen = Paint().apply {
        color = context.skinLine
        alpha = 48
        strokeWidth = 1f
    }
    for (i in 0..3) {
        val v = (i + 0.5f) * step
        canvas.drawLine(v, 0f, v, tile.height.toFloat(), pen)
        canvas.drawLine(0f, v, tile.width.toFloat(), v, pen)
    }
    val center = 1.5f * step
    pen.alpha = 148
    pen.strokeWidth = density * 0.65f
    canvas.drawLine(center - 3 * density, center, center + 3 * density, center, pen)
    canvas.drawLine(center, center - 3 * density, center, center + 3 * density, pen)
    background = BitmapDrawable(resources, tile).apply { setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
}
