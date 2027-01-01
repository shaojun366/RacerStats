package com.example.racerstats.obd

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils.blendARGB
import com.example.racerstats.R
import com.example.racerstats.appearance.commandDisplay
import com.example.racerstats.appearance.skinBad
import com.example.racerstats.appearance.skinLine
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.appearance.skinPrimary
import com.example.racerstats.appearance.skinSecondary
import com.example.racerstats.appearance.skinSurface
import kotlin.math.roundToInt

/** Power and torque references above the bar, measured peak below. No limit inferred from scale. */
class TachometerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val command = context.commandDisplay
    private val primary = context.skinPrimary
    private val secondary = context.skinSecondary
    private val warning = context.skinBad
    private val text = context.getColor(R.color.text)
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
    private var profile = VehicleProfile()
    private var inBand = false
    private var atLimit = false
    internal val rpmColor get() = if (atLimit) warning else text

    internal fun showRpm(value: Double?, peaks: Peaks, profile: VehicleProfile) {
        val range = profile.scaleThousands(peaks)
        val next = ((value ?: 0.0) * SEGMENTS / (range * 1000)).roundToInt().coerceIn(0, SEGMENTS)
        val high = ((peaks.rpm ?: 0.0) / (range * 1000)).toFloat().coerceIn(0f, 1f)
        val active = profile.inTorqueBand(value)
        val alert = profile.atLimit(value)
        if (this.profile != profile) {
            this.profile = profile
            contentDescription = buildString {
                append(context.getString(R.string.vehicle_open))
                profile.engine.torqueBand?.let {
                    append(context.getString(R.string.vehicle_band_accessibility, it.first, it.last, profile.engine.peakPowerRpm))
                }
                val dial = profile.engine.dial
                when {
                    profile.redline != null -> append(context.getString(R.string.vehicle_mark_accessibility, profile.redline))
                    dial != null -> append(context.getString(R.string.vehicle_dial, dial.redStart, dial.fullScale))
                    profile.engine.maxRpm != null -> append(context.getString(R.string.vehicle_max_rpm, profile.engine.maxRpm))
                }
            }
            invalidate()
        }
        if (lit != next || scale != range || marker != high || inBand != active || atLimit != alert) {
            scale = range
            marker = high
            lit = next
            atLimit = alert
            inBand = active
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(density, density)
        val length = width / density - 18f
        val pitch = length / SEGMENTS
        val skip = if (length / scale < 17f) 2 else 1
        val limit = profile.limit ?: Int.MAX_VALUE
        val units = length / (scale * 1000f)
        paint.strokeWidth = 1f
        for (i in 0..scale) {
            val x = 9f + length * i / scale
            paint.color = if (i * 1000 >= limit) warning else muted
            if (i == scale || (i % skip == 0 && i <= scale - skip)) {
                canvas.drawText(i.toString(), x, 12f, paint)
            }
            paint.color = if (i * 1000 >= limit) warning else line
            canvas.drawLine(x, 16f, x, 21f, paint)
        }
        profile.engine.torqueBand?.let { band ->
            paint.color = primary
            paint.strokeWidth = if (inBand) 5f else 2.5f
            canvas.drawLine(9f + band.first * units, 19f, 9f + band.last * units, 19f, paint)
        }
        profile.engine.peakPowerRpm?.let { rpm ->
            canvas.save()
            canvas.translate(9f + rpm * units, 19f)
            canvas.rotate(45f)
            paint.color = text
            canvas.drawRect(-2.7f, -2.7f, 2.7f, 2.7f, paint)
            canvas.restore()
        }
        paint.strokeWidth = (pitch * 0.73f).coerceAtLeast(1f)
        for (i in 0 until SEGMENTS) {
            val above = (i + .5f) * scale * 1000 / SEGMENTS >= limit
            paint.color = when {
                above && i >= lit -> upperIdle
                i >= lit -> idle
                above && atLimit -> warning
                command && profile.engine != Engine.GENERIC -> text
                else -> primary
            }
            if (command) {
                val x = 9f + pitch * i
                canvas.drawRect(x + 0.6f, 24f, x + pitch - 0.6f, 49f, paint)
                paint.color = line
                canvas.drawRect(x + 0.6f, 36f, x + pitch - 0.6f, 37f, paint)
            } else {
                val x = 5.5f + pitch * (i + 0.5f)
                canvas.drawLine(x, 49f, x + 7f, 33f - 10f * i / SEGMENTS, paint)
            }
        }
        profile.limit?.let {
            val x = 9f + it * units
            paint.color = warning
            paint.strokeWidth = if (atLimit) 3f else 1.6f
            canvas.drawLine(x, 16f, x, 49f, paint)
            canvas.drawLine(x, 19f, 9f + length, 19f, paint)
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
