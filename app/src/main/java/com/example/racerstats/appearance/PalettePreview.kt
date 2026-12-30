package com.example.racerstats.appearance

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils.blendARGB

/** A static instrument sample rendered in the card's own theme. */
class PalettePreview(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val primary = context.skinPrimary
    private val secondary = context.skinSecondary
    private val idle = blendARGB(context.skinSurface, secondary, 0.24f)
    private val digits = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC)
    private val labels = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val display = if (context.commandDisplay) SegmentDisplay(context) else null

    override fun onDraw(canvas: Canvas) {
        val scale = minOf(width / 160f, height / 76f)
        canvas.save()
        canvas.translate((width - 160 * scale) / 2, (height - 76 * scale) / 2)
        canvas.scale(scale, scale)
        if (display != null) {
            display.draw(canvas, "6420", 112f, 46f, primary)
            paint.typeface = labels
            paint.textSize = 13f
            paint.color = secondary
            canvas.drawText("RPM", 119f, 43f, paint)
            for (i in 0..19) {
                paint.color = when {
                    i < 12 -> primary
                    i < 15 -> secondary
                    else -> idle
                }
                canvas.drawRect(i * 8f, 55f, i * 8f + 6f, 71f, paint)
            }
            canvas.restore()
            return
        }
        paint.strokeWidth = 5.6f
        for (i in 0 until 20) {
            paint.color = when {
                i < 12 -> primary
                i < 15 -> secondary
                else -> idle
            }
            val x = 4f + i * 7.8f
            canvas.drawLine(x, 70f, x + 4, 59f - i * 0.37f, paint)
        }
        paint.typeface = digits
        paint.textSize = 44f
        paint.color = primary
        canvas.drawText("6420", 2f, 46f, paint)
        paint.color = secondary
        paint.typeface = labels
        paint.textSize = 13f
        canvas.drawText("RPM", 108f, 44f, paint)
        canvas.restore()
    }
}
