package com.example.racerstats.appearance

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import com.example.racerstats.R
import com.google.android.material.textview.MaterialTextView

// Resolve from the view theme so previews do not depend on the saved skin.
internal val Context.commandDisplay: Boolean
    get() {
        val value = TypedValue()
        return theme.resolveAttribute(R.attr.commandDisplay, value, true) && value.data != 0
    }

/** Preserve TextView's actual reading, font fallback and accessibility semantics. */
class InstrumentReadout(context: Context, attrs: AttributeSet?) : MaterialTextView(context, attrs) {
    private val display = if (context.commandDisplay) SegmentDisplay(context) else null

    override fun onDraw(canvas: Canvas) {
        val digits = display
        val value = text
        if (digits == null || value.isEmpty() || value.any { it !in "0123456789:.-" }) {
            super.onDraw(canvas)
            return
        }
        val density = resources.displayMetrics.density
        val inset = 4f * density
        val side = if (':' in value) 0f else 6f * density
        val w = width - paddingLeft - paddingRight - 2f * side
        val h = height - paddingTop - paddingBottom - 2f * inset
        if (w <= 0 || h <= 0) return
        canvas.save()
        canvas.translate(paddingLeft + side, paddingTop + inset)
        digits.draw(canvas, value, w, h, currentTextColor)
        canvas.restore()
    }
}

/** A fixed cell width keeps the decimal point still while the stopwatch ticks. */
internal class SegmentDisplay(context: Context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val punctuation = context.skinSecondary
    private val unlit = androidx.core.graphics.ColorUtils.blendARGB(context.skinSurface, context.skinLine, 0.40f)

    fun draw(canvas: Canvas, value: CharSequence, width: Float, height: Float, color: Int) {
        val decimal = if (':' in value) value.indexOf('.') else -1
        fun size(i: Int) = if (decimal >= 0 && i > decimal) 0.76f else 1f
        fun advance(i: Int) = if (value[i] == ':' || value[i] == '.') 10f else 26f * size(i)
        var length = 0f
        for (i in value.indices) length += advance(i)
        val scale = minOf(width / length, height / 40f)
        canvas.save()
        canvas.translate((width - length * scale) / 2f, (height - 40f * scale) / 2f)
        canvas.scale(scale, scale)
        for (i in value.indices) {
            val c = value[i]
            if (c == '.' || c == ':') {
                ink.color = punctuation
                if (c == ':') canvas.drawRect(2f, 10f, 8f, 16f, ink)
                val y = if (c == ':') 24f else 34f
                canvas.drawRect(2f, y, 8f, y + 6f, ink)
            } else {
                val mask = if (c == '-') 0x40 else masks[c - '0']
                canvas.save()
                canvas.translate(0f, 40f * (1f - size(i)))
                canvas.scale(size(i), size(i))
                for (j in segments.indices) {
                    ink.color = if (mask and (1 shl j) != 0) color else unlit
                    canvas.drawPath(segments[j], ink)
                }
                canvas.restore()
            }
            canvas.translate(advance(i), 0f)
        }
        canvas.restore()
    }

    private companion object {
        val masks = intArrayOf(0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f)
        fun cross(y: Float) = Path().apply {
            moveTo(3f, y)
            lineTo(5.6f, y - 2.5f)
            lineTo(20.4f, y - 2.5f)
            lineTo(23f, y)
            lineTo(20.4f, y + 2.5f)
            lineTo(5.6f, y + 2.5f)
            close()
        }
        fun upright(x: Float, y: Float) = Path().apply {
            moveTo(x, y + 1f)
            lineTo(x + 2.5f, y + 3.5f)
            lineTo(x + 2.5f, y + 16.5f)
            lineTo(x, y + 19f)
            lineTo(x - 2.5f, y + 16.5f)
            lineTo(x - 2.5f, y + 3.5f)
            close()
        }
        val segments = arrayOf(
            cross(2.5f), upright(21.5f, 0f), upright(21.5f, 20f), cross(37.5f),
            upright(4.5f, 20f), upright(4.5f, 0f), cross(20f)
        )
    }
}
