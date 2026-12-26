package com.example.racerstats.obd

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.widget.FrameLayout
import com.example.racerstats.R
import kotlin.math.roundToInt

/** Segmented 0–8 × 1,000 rpm scale. The numeric readout remains unbounded. */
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
    private val violet = context.getColor(R.color.obd_violet)
    private val green = context.getColor(R.color.obd_green)
    private val orange = context.getColor(R.color.obd_orange)
    private val muted = context.getColor(R.color.obd_muted)
    private var lit = 0

    fun showRpm(value: Double?) {
        val next = ((value ?: 0.0) / 200).roundToInt().coerceIn(0, cells.size)
        if (lit != next) {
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
        paint.color = 0xFF211935.toInt()
        canvas.drawPath(panel, paint)
        canvas.save()
        canvas.clipPath(panel)
        paint.color = 0x164E4580
        paint.strokeWidth = 0.75f
        for (x in 0..w.toInt() step 16) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h, paint)
        for (y in 0..h.toInt() step 16) canvas.drawLine(0f, y.toFloat(), w, y.toFloat(), paint)
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = 0xFF7254A5.toInt()
        canvas.drawPath(panel, paint)
        paint.style = Paint.Style.FILL
        paint.color = violet
        canvas.drawRect(1f, 0f, 54f, 3f, paint)
        canvas.drawRect(w - 54f, h - 3f, w - 1f, h, paint)
        paint.textSize = 11f
        for (i in 0..8) {
            val x = 19f + (w - 40f) * i / 8
            paint.color = if (i >= 7) orange else muted
            canvas.drawText(i.toString(), x, 21f, paint)
            if (i < 8) canvas.drawLine(x, 26f, x, 36f - i * 1.55f, paint)
        }
        cells.forEachIndexed { i, path ->
            paint.color = when {
                i >= lit -> if (i >= 35) 0xFF674039.toInt() else 0xFF504369.toInt()
                i >= 35 -> orange
                i >= 30 -> violet
                else -> green
            }
            canvas.drawPath(path, paint)
        }
        paint.strokeWidth = 3f
        paint.color = violet
        val mid = w * 0.45f
        for (i in 0..2) {
            val x = mid + 6 * i
            canvas.drawLine(x - 5, h - 27, x + 2, h - 44, paint)
        }
        canvas.restore()
    }
}
