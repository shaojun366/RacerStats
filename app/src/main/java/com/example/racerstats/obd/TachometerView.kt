package com.example.racerstats.obd

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils.blendARGB
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.appearance.skinPrimary
import com.example.racerstats.appearance.skinSecondary
import com.example.racerstats.appearance.skinSurface
import com.example.racerstats.appearance.skinWarning
import kotlin.math.roundToInt

/** Profile-specific display scale in thousands of rpm. Never clamp the numeric readout. */
class TachometerView(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    init {
        setWillNotDraw(false)
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val panel = Path()
    private val cells = List(40) { Path() }
    private val density = resources.displayMetrics.density
    private val primary = context.skinPrimary
    private val secondary = context.skinSecondary
    private val warning = context.skinWarning
    private val muted = context.skinMuted
    private val surface = blendARGB(context.skinSurface, secondary, 0.045f)
    private val grid = blendARGB(surface, secondary, 0.055f)
    private val outline = blendARGB(surface, secondary, 0.55f)
    private val dimmed = blendARGB(surface, secondary, 0.26f)
    private val dimmedWarning = blendARGB(surface, warning, 0.3f)
    private var lit = 0
    private var scale = VehicleProfile.GHIBLI.scaleThousands

    internal fun showRpm(value: Double?, scaleThousands: Int) {
        val fraction = (value ?: 0.0) / (scaleThousands * 1000)
        val next = (fraction * cells.size).roundToInt().coerceIn(0, cells.size)
        if (lit != next || scale != scaleThousands) {
            scale = scaleThousands
            lit = next
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val width = w / density
        val height = h / density
        panel.apply {
            rewind()
            moveTo(1f, 1f)
            lineTo(width - 18f, 1f)
            lineTo(width - 1f, 18f)
            lineTo(width - 1f, height - 1f)
            lineTo(16f, height - 1f)
            lineTo(1f, height - 16f)
            close()
        }
        val pitch = (width - 40f) / cells.size
        cells.forEachIndexed { index, path ->
            val x = 16f + pitch * index
            val top = 43f - index * 0.38f
            path.rewind()
            path.moveTo(x, 56f)
            path.lineTo(x + pitch - 1.6f, 56f)
            path.lineTo(x + pitch + 4.4f, top)
            path.lineTo(x + 6f, top)
            path.close()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.save()
        canvas.scale(density, density)
        val w = width / density
        val h = height / density
        paint.style = Paint.Style.FILL
        paint.color = surface
        canvas.drawPath(panel, paint)
        canvas.save()
        canvas.clipPath(panel)
        paint.color = grid
        paint.strokeWidth = 0.75f
        for (x in 0..w.toInt() step 16) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h, paint)
        for (y in 0..h.toInt() step 16) canvas.drawLine(0f, y.toFloat(), w, y.toFloat(), paint)
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = outline
        canvas.drawPath(panel, paint)
        paint.style = Paint.Style.FILL
        paint.color = secondary
        canvas.drawRect(1f, 0f, 54f, 3f, paint)
        canvas.drawRect(w - 54f, h - 3f, w - 1f, h, paint)
        paint.textSize = 11f
        for (i in 0..scale) {
            val x = 19f + (w - 40f) * i / scale
            paint.color = if (i >= scale - 1) warning else muted
            canvas.drawText(i.toString(), x, 21f, paint)
            if (i < scale) canvas.drawLine(x, 26f, x, 36f - i * 12f / scale, paint)
        }
        val lastBand = cells.size * (scale - 1) / scale
        val penultimateBand = cells.size * (scale - 2) / scale
        cells.forEachIndexed { i, path ->
            paint.color = when {
                i >= lit -> if (i >= lastBand) dimmedWarning else dimmed
                i >= lastBand -> warning
                i >= penultimateBand -> secondary
                else -> primary
            }
            canvas.drawPath(path, paint)
        }
        paint.strokeWidth = 3f
        paint.color = secondary
        val mid = w * 0.45f
        for (i in 0..2) {
            val x = mid + 6 * i
            canvas.drawLine(x - 5, h - 27, x + 2, h - 44, paint)
        }
        canvas.restore()
    }
}
