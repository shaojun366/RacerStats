package com.example.racerstats.obd

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils.blendARGB
import com.example.racerstats.appearance.commandDisplay
import com.example.racerstats.appearance.skinLine
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.appearance.skinPrimary
import com.example.racerstats.appearance.skinSecondary
import com.example.racerstats.appearance.skinSurface
import com.example.racerstats.appearance.skinWarning
import kotlin.math.roundToInt

/** Thousands of RPM. The final bands are a display scale, never an engine redline. */
class TachometerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val command = context.commandDisplay
    private val primary = context.skinPrimary
    private val secondary = context.skinSecondary
    private val warning = context.skinWarning
    private val idle = blendARGB(context.skinSurface, context.skinMuted, 0.22f)
    private val upperIdle = blendARGB(idle, warning, 0.28f)
    private val muted = context.skinMuted
    private val line = context.skinLine
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 11f
    }
    private var scale = 9
    private var lit = 0
    private var marker = 0f

    internal fun showRpm(value: Double?, peaks: Peaks) {
        val range = peaks.scaleThousands
        val next = ((value ?: 0.0) * SEGMENTS / (range * 1000)).roundToInt().coerceIn(0, SEGMENTS)
        val high = ((peaks.rpm ?: 0.0) / (range * 1000)).toFloat().coerceIn(0f, 1f)
        if (lit != next || scale != range || marker != high) {
            scale = range
            marker = high
            lit = next
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(density, density)
        val length = width / density - 18f
        val pitch = length / SEGMENTS
        val skip = if (length / scale < 17f) 2 else 1
        paint.strokeWidth = 1f
        for (i in 0..scale) {
            val x = 9f + length * i / scale
            paint.color = if (i >= scale - 1) warning else muted
            if (i == scale || (i % skip == 0 && i <= scale - skip)) {
                canvas.drawText(i.toString(), x, 12f, paint)
            }
            paint.color = if (command && i >= scale - 1) warning else line
            canvas.drawLine(x, 16f, x, 21f, paint)
        }
        paint.strokeWidth = (pitch * 0.73f).coerceAtLeast(1f)
        for (i in 0 until SEGMENTS) {
            paint.color = when {
                i >= lit -> idle
                i >= SEGMENTS * (scale - 1) / scale -> warning
                i >= SEGMENTS * (scale - 2) / scale -> secondary
                else -> primary
            }
            if (command) {
                val x = 9f + pitch * i
                if (i >= lit && i >= SEGMENTS * (scale - 1) / scale) {
                    paint.color = upperIdle
                }
                canvas.drawRect(x + 0.6f, 24f, x + pitch - 0.6f, 49f, paint)
                paint.color = line
                canvas.drawRect(x + 0.6f, 36f, x + pitch - 0.6f, 37f, paint)
            } else {
                val x = 5.5f + pitch * (i + 0.5f)
                canvas.drawLine(x, 49f, x + 7f, 33f - 10f * i / SEGMENTS, paint)
            }
        }
        // A narrow marker stays at the session maximum as instantaneous revs fall.
        if (marker > 0f) {
            val x = 9f + marker * length
            paint.color = secondary
            paint.strokeWidth = 3f
            canvas.drawLine(x - 4f, 53f, x + 4f, 53f, paint)
        }
        canvas.restore()
    }

    private companion object {
        const val SEGMENTS = 45
    }
}
