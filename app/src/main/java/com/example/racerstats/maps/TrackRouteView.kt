package com.example.racerstats.maps

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.racerstats.R
import com.example.racerstats.appearance.commandDisplay
import com.example.racerstats.appearance.skinBad
import com.example.racerstats.appearance.skinGood
import com.example.racerstats.appearance.skinLine
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.appearance.skinSecondary
import com.example.racerstats.appearance.skinSurface
import com.example.racerstats.track.model.GpsPoint
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/** Local, north-up route schematic. It is not a map or an editable gate surface. */
class TrackRouteView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val route = Path()
    private var points = emptyList<GpsPoint>()
    private var start: Pair<GpsPoint, GpsPoint>? = null
    private var finish: Pair<GpsPoint, GpsPoint>? = null
    private val density = resources.displayMetrics.density
    private val command = context.commandDisplay
    private var markLastPoint = false

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    fun setRoute(
        points: List<GpsPoint>,
        startLine: Pair<GpsPoint, GpsPoint>? = null,
        finishLine: Pair<GpsPoint, GpsPoint>? = null,
        markLastPoint: Boolean = false
    ) {
        this.markLastPoint = markLastPoint
        this.points = if (points.all(::valid)) points else points.filter(::valid)
        start = startLine?.takeIf { valid(it.first) && valid(it.second) }
        finish = finishLine?.takeIf { valid(it.first) && valid(it.second) }
        contentDescription = context.getString(R.string.route_accessibility, this.points.size)
        invalidate()
    }

    private fun valid(p: GpsPoint) = p.latitude.isFinite() && p.longitude.isFinite() &&
        p.latitude in -90.0..90.0 && p.longitude in -180.0..180.0

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(context.skinSurface)
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = density
        pen.color = context.skinLine
        val step = 32 * density
        var x = 0f
        while (x < width) { canvas.drawLine(x, 0f, x, height.toFloat(), pen); x += step }
        var y = 0f
        while (y < height) { canvas.drawLine(0f, y, width.toFloat(), y, pen); y += step }
        pen.style = Paint.Style.FILL
        pen.textSize = 11 * resources.displayMetrics.scaledDensity
        pen.color = context.skinMuted
        canvas.drawText(context.getString(R.string.route_schematic), 18 * density, 26 * density, pen)
        canvas.drawText("N ↑", width - 42 * density, 26 * density, pen)
        val origin = points.firstOrNull() ?: start?.first ?: finish?.first
        if (origin == null) {
            pen.textAlign = Paint.Align.CENTER
            canvas.drawText(context.getString(R.string.route_empty), width / 2f, height / 2f, pen)
            pen.textAlign = Paint.Align.LEFT
            return
        }
        val longitudeScale = max(0.00001, cos(Math.toRadians(origin.latitude)))
        fun east(p: GpsPoint): Double = ((p.longitude - origin.longitude + 540) % 360 - 180) * longitudeScale
        fun north(p: GpsPoint): Double = p.latitude - origin.latitude
        var minX = 0.0
        var maxX = 0.0
        var minY = 0.0
        var maxY = 0.0
        fun include(point: GpsPoint) {
            val e = east(point)
            val n = north(point)
            minX = min(minX, e)
            maxX = max(maxX, e)
            minY = min(minY, n)
            maxY = max(maxY, n)
        }
        points.forEach(::include)
        start?.let { include(it.first); include(it.second) }
        finish?.let { include(it.first); include(it.second) }
        val padding = 44 * density
        val scale = min(max(1f, width - 2 * padding) / max(0.00001, maxX - minX),
            max(1f, height - 2 * padding) / max(0.00001, maxY - minY))
        fun px(p: GpsPoint) = (width / 2 + (east(p) - (minX + maxX) / 2) * scale).toFloat()
        fun py(p: GpsPoint) = (height / 2 - (north(p) - (minY + maxY) / 2) * scale).toFloat()
        route.reset()
        points.forEachIndexed { i, p -> if (i == 0 || p.startsNewSegment) route.moveTo(px(p), py(p)) else route.lineTo(px(p), py(p)) }
        pen.style = Paint.Style.STROKE
        pen.strokeJoin = Paint.Join.ROUND
        pen.strokeCap = Paint.Cap.ROUND
        // Command reserves red for the finish gate, even on very short segments.
        pen.color = if (command) context.skinMuted else context.skinSecondary
        pen.strokeWidth = 4 * density
        canvas.drawPath(route, pen)
        fun gate(line: Pair<GpsPoint, GpsPoint>?, color: Int) {
            line ?: return
            pen.color = color
            pen.strokeWidth = 5 * density
            canvas.drawLine(px(line.first), py(line.first), px(line.second), py(line.second), pen)
        }
        gate(start, context.skinGood)
        if (finish != start) gate(finish, context.skinBad)
        points.firstOrNull()?.takeIf { start == null }?.let {
            pen.style = Paint.Style.FILL
            pen.color = ContextCompat.getColor(context, R.color.text)
            canvas.drawCircle(px(it), py(it), 4 * density, pen)
        }
        if (markLastPoint && start == null) points.lastOrNull()?.let { latest ->
            pen.style = Paint.Style.FILL
            pen.color = context.skinSurface
            canvas.drawCircle(px(latest), py(latest), 7 * density, pen)
            pen.color = context.skinSecondary
            canvas.drawCircle(px(latest), py(latest), 5 * density, pen)
            pen.color = ContextCompat.getColor(context, R.color.text)
            canvas.drawCircle(px(latest), py(latest), 2.4f * density, pen)
        }
        val legend = when {
            start == null && markLastPoint -> R.string.route_latest
            start == null -> R.string.route_first
            finish == null || finish == start ->
                if (command) R.string.route_shared_command else R.string.route_shared_gate
            command -> R.string.route_legend_command
            else -> R.string.route_legend
        }
        drawLegend(canvas, context.getString(legend), scale)
    }

    private fun drawLegend(canvas: Canvas, label: String, pixelsPerDegree: Double) {
        pen.style = Paint.Style.FILL
        pen.color = context.skinMuted
        val inset = 18 * density
        val baseline = height - 16 * density
        val labelWidth = pen.measureText(label)
        if (labelWidth > width - 2 * inset) return
        canvas.drawText(label, inset, baseline, pen)
        val available = min(80 * density, width - 3 * inset - labelWidth)
        if (available < 48 * density) return
        val bar = routeScale(pixelsPerDegree, available) ?: return
        val text = if (bar.metres < 1000) "${bar.metres} m" else "${bar.metres / 1000} km"
        val textWidth = pen.measureText(text)
        if (textWidth > available) return
        val center = width - inset - max(textWidth, bar.pixels) / 2
        val left = center - bar.pixels / 2
        val right = center + bar.pixels / 2
        canvas.drawText(text, center - textWidth / 2, baseline - 3 * density, pen)
        pen.strokeWidth = 1.3f * density
        canvas.drawLine(left, baseline + 3 * density, right, baseline + 3 * density, pen)
        canvas.drawLine(left, baseline, left, baseline + 3 * density, pen)
        canvas.drawLine(right, baseline, right, baseline + 3 * density, pen)
    }
}
