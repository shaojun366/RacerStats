package com.example.racerstats.track

import com.example.racerstats.timing.gpsDistance
import com.example.racerstats.timing.isValidGate
import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.segments
import kotlin.math.*

/** Suggest perpendicular 24 m gates without a basemap. The driver chooses the course type. */
internal object RecordedGates {
    private const val MIN_BASELINE = 10.0
    private const val HALF_WIDTH = 12.0

    fun suggest(points: List<GpsPoint>, separateFinish: Boolean): LinePreviewState? {
        val segments = points.segments()
        val first = segments.firstOrNull { it.size > 1 } ?: return null
        val start = gate(first) ?: return null
        val finish = if (separateFinish) {
            val last = segments.last { it.size > 1 }
            if (gpsDistance(first.first(), last.last()) < MIN_BASELINE) return null
            gate(last.asReversed()) ?: return null
        } else null
        return LinePreviewState(startLine = start, finishLine = finish, generated = true)
    }

    private fun gate(segment: List<GpsPoint>): Pair<GpsPoint, GpsPoint>? {
        val center = segment.first()
        // Never infer a heading from points on opposite sides of a pause.
        val reference = segment.firstOrNull { gpsDistance(center, it) >= MIN_BASELINE } ?: return null
        val lat = Math.toRadians(center.latitude)
        val target = Math.toRadians(reference.latitude)
        val delta = Math.toRadians(reference.longitude - center.longitude)
        val bearing = atan2(sin(delta) * cos(target),
            cos(lat) * sin(target) - sin(lat) * cos(target) * cos(delta))
        val angle = HALF_WIDTH / 6_371_000.0
        fun offset(direction: Double): GpsPoint {
            val y = asin(sin(lat) * cos(angle) + cos(lat) * sin(angle) * cos(direction))
            val x = atan2(sin(direction) * sin(angle) * cos(lat), cos(angle) - sin(lat) * sin(y))
            return GpsPoint(Math.toDegrees(y), (center.longitude + Math.toDegrees(x) + 540) % 360 - 180)
        }
        return (offset(bearing - PI / 2) to offset(bearing + PI / 2)).takeIf(::isValidGate)
    }
}
