package com.example.racerstats.track

import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.segments
import kotlin.math.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackMatcher @Inject constructor() {
    companion object {
        // 不同场景的距离阈值配置
        const val THRESHOLD_PRECISION_TRACK = 25.0   // 精确赛道：25米
        const val THRESHOLD_STREET_CIRCUIT = 40.0    // 街道赛道：40米
        const val THRESHOLD_GENERAL_ROAD = 50.0      // 一般道路：50米
        const val THRESHOLD_HIGHWAY = 80.0           // 高速公路：80米

        private const val DEFAULT_DISTANCE_THRESHOLD = THRESHOLD_STREET_CIRCUIT
        private const val MIN_POINTS_REQUIRED = 10
        private const val EARTH_RADIUS_METRES = 6_371_000.0
    }

    /**
     * 计算两条轨迹的相似度 (0-1)
     * @param distanceThreshold 距离阈值，默认使用街道赛道标准
     */
    fun calculateSimilarity(
        track1Points: List<GpsPoint>,
        track2Points: List<GpsPoint>,
        distanceThreshold: Double = DEFAULT_DISTANCE_THRESHOLD
    ): Double {
        if (track1Points.size < MIN_POINTS_REQUIRED || track2Points.size < MIN_POINTS_REQUIRED) {
            return 0.0
        }

        if (!distanceThreshold.isFinite() || distanceThreshold <= 0) return 0.0
        // Discrete Fréchet distance keeps traversal order. Two drives with the same set of
        // vertices but different directions or connections must not replace each other.
        val row = DoubleArray(track2Points.size) { Double.POSITIVE_INFINITY }
        for ((i, point) in track1Points.withIndex()) {
            var diagonal = if (i == 0) 0.0 else Double.POSITIVE_INFINITY
            var left = Double.POSITIVE_INFINITY
            for ((j, other) in track2Points.withIndex()) {
                val above = row[j]
                left = max(calculateDistance(point, other), minOf(above, diagonal, left))
                row[j] = left
                diagonal = above
            }
        }
        return 1.0 / (1.0 + row.last() / distanceThreshold)
    }

    fun calculateDistance(point1: GpsPoint, point2: GpsPoint): Double {
        val lat1 = point1.latitude * PI / 180.0
        val lon1 = point1.longitude * PI / 180.0
        val lat2 = point2.latitude * PI / 180.0
        val lon2 = point2.longitude * PI / 180.0

        val φ1 = lat1
        val φ2 = lat2
        val Δφ = (lat2 - lat1)
        val Δλ = (lon2 - lon1)

        val a = (sin(Δφ/2) * sin(Δφ/2) +
                cos(φ1) * cos(φ2) *
                sin(Δλ/2) * sin(Δλ/2)).coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt(1-a))

        return EARTH_RADIUS_METRES * c
    }

    /**
     * Simplify each continuous recording segment independently. Segment endpoints and
     * original point metadata survive, so a recording pause never becomes a new edge.
     */
    fun simplifyTrack(points: List<GpsPoint>, epsilon: Double = 10.0): List<GpsPoint> {
        return simplifiedIndices(points, epsilon).map { points[it] }
    }

    /** Original indices let callers retain recorded cumulative distance after reducing points. */
    fun simplifiedIndices(points: List<GpsPoint>, epsilon: Double = 10.0): List<Int> {
        require(epsilon.isFinite() && epsilon >= 0.0) { "Simplification tolerance must be finite and non-negative" }
        val keep = BooleanArray(points.size)
        var start = 0
        for (segment in points.segments()) {
            val end = start + segment.size - 1
            simplifySegment(points, start, end, epsilon, keep)
            start = end + 1
        }
        return points.indices.filter { keep[it] }
    }

    private fun simplifySegment(
        points: List<GpsPoint>, segmentStart: Int, segmentEnd: Int,
        epsilon: Double, keep: BooleanArray
    ) {
        keep[segmentStart] = true
        keep[segmentEnd] = true
        if (segmentEnd <= segmentStart + 1) return
        val pending = java.util.ArrayDeque<Pair<Int, Int>>()
        pending.addLast(segmentStart to segmentEnd)

        // Explicit work stack: a long zigzag can split one point at a time and would
        // exhaust the JVM call stack in the recursive Douglas-Peucker algorithm.
        while (pending.isNotEmpty()) {
            val (start, end) = pending.removeLast()
            var maxDistance = epsilon
            var maxIndex = -1
            for (index in start + 1 until end) {
                val distance = distanceToSegment(points[index], points[start], points[end])
                if (distance > maxDistance) {
                    maxDistance = distance
                    maxIndex = index
                }
            }
            if (maxIndex >= 0) {
                keep[maxIndex] = true
                if (maxIndex > start + 1) pending.addLast(start to maxIndex)
                if (end > maxIndex + 1) pending.addLast(maxIndex to end)
            }
        }
    }

    /** Distance to the finite minor great-circle arc, including its endpoints. */
    private fun distanceToSegment(point: GpsPoint, start: GpsPoint, end: GpsPoint): Double {
        val distanceFromStart = calculateDistance(start, point)
        val arcLength = calculateDistance(start, end) / EARTH_RADIUS_METRES
        // A closed route's coincident endpoints must not erase its outward journey.
        if (arcLength < 1e-12) return distanceFromStart
        // Antipodal endpoints have no unique minor arc. Keep interior geometry rather
        // than simplify against an arbitrary bearing.
        if (PI - arcLength < 1e-10) return min(distanceFromStart, calculateDistance(end, point))

        val pointAngle = distanceFromStart / EARTH_RADIUS_METRES
        val startLat = Math.toRadians(start.latitude)
        val startLon = Math.toRadians(start.longitude)
        val bearingDifference = bearing(startLat, startLon,
            Math.toRadians(point.latitude), Math.toRadians(point.longitude)) -
            bearing(startLat, startLon, Math.toRadians(end.latitude), Math.toRadians(end.longitude))
        val alongArc = atan2(sin(pointAngle) * cos(bearingDifference), cos(pointAngle))
        if (alongArc <= 0.0) return distanceFromStart
        if (alongArc >= arcLength) return calculateDistance(end, point)
        return abs(asin((sin(pointAngle) * sin(bearingDifference)).coerceIn(-1.0, 1.0))) * EARTH_RADIUS_METRES
    }

    private fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val y = sin(lon2 - lon1) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(lon2 - lon1)
        return atan2(y, x)
    }
}
