package com.example.racerstats.track

import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.segments
import org.junit.Assert.*
import org.junit.Test

class TrackMatcherTest {
    private val matcher = TrackMatcher()
    private val metresPerDegree = 111_194.92664455873
    private fun point(east: Double, north: Double = 0.0, newSegment: Boolean = false) =
        GpsPoint(north / metresPerDegree, east / metresPerDegree, startsNewSegment = newSegment)

    @Test fun collinearReturnKeepsTheTurningPoint() {
        val points = listOf(point(0.0), point(100.0), point(50.0))
        assertEquals(points, matcher.simplifyTrack(points, 1.0))
    }

    @Test fun closedOutAndBackDoesNotCollapseToCoincidentEndpoints() {
        val points = listOf(point(0.0), point(0.0, 50.0), point(0.0, 100.0), point(0.0))
        assertEquals(listOf(points[0], points[2], points[3]), matcher.simplifyTrack(points, 1.0))
    }

    @Test fun closedCircuitKeepsCornersAndClosure() {
        val points = listOf(point(0.0), point(100.0), point(100.0, 100.0), point(0.0, 100.0), point(0.0))
        assertEquals(points, matcher.simplifyTrack(points, 1.0))
    }

    @Test fun simplifiedIndicesDistinguishRepeatedReferencesAndPreserveSegmentEndpoints() {
        val sharedOrigin = point(0.0)
        val points = listOf(sharedOrigin, point(50.0), point(100.0), sharedOrigin,
            point(1_000.0, newSegment = true), point(1_050.0), point(1_100.0))
        val indices = matcher.simplifiedIndices(points, 1.0)
        assertEquals(listOf(0, 2, 3, 4, 6), indices)
        assertSame(points[0], points[3])
        assertEquals(indices.map { points[it] }, matcher.simplifyTrack(points, 1.0))
    }

    @Test fun smallDeviationOnStraightSegmentIsRemoved() {
        val points = listOf(point(0.0), point(50.0, 1.0), point(100.0))
        assertEquals(listOf(points.first(), points.last()), matcher.simplifyTrack(points, 2.0))
    }

    @Test fun dateLineCrossingStillKeepsItsReturn() {
        val points = listOf(GpsPoint(0.0, 179.999), GpsPoint(0.0, -179.999), GpsPoint(0.0, 179.9995))
        assertEquals(points, matcher.simplifyTrack(points, 1.0))
    }

    @Test fun pauseBoundariesAndPointMetadataSurviveSimplification() {
        val points = listOf(point(0.0), point(50.0), point(100.0),
            point(1_000.0, newSegment = true).copy(altitude = 42.0), point(1_050.0), point(1_100.0))
        val simplified = matcher.simplifyTrack(points, 1_000_000.0)
        assertEquals(listOf(points[0], points[2], points[3], points[5]), simplified)
        assertEquals(2, simplified.segments().size)
        assertTrue(simplified[2].startsNewSegment)
        assertEquals(42.0, simplified[2].altitude, 0.0)
    }

    @Test fun singlePointSegmentsAndAnInitialMarkerDoNotCreateEmptySegments() {
        val points = listOf(point(0.0, newSegment = true), point(10.0, newSegment = true),
            point(20.0, newSegment = true), point(30.0))
        assertEquals(listOf(listOf(points[0]), listOf(points[1]), points.subList(2, 4)), points.segments())
        assertEquals(points, matcher.simplifyTrack(points))
        assertTrue(emptyList<GpsPoint>().segments().isEmpty())
        assertTrue(matcher.simplifyTrack(emptyList()).isEmpty())
    }

    @Test fun duplicatePositionsKeepEndpointsWithoutInvalidDistances() {
        val points = List(20) { point(0.0) }
        assertEquals(listOf(points.first(), points.last()), matcher.simplifyTrack(points))
        assertEquals(0.0, matcher.calculateDistance(points.first(), points.last()), 0.0)
    }

    @Test fun longZigzagDoesNotRequireARecursiveCallPerTurn() {
        val points = List(4_000) { index -> point(index.toDouble(), if (index % 2 == 0) -25.0 else 25.0) }
        assertEquals(points, matcher.simplifyTrack(points, 0.5))
    }

    @Test fun antipodalDistanceRemainsFiniteDespiteFloatingPointRounding() {
        for (latitude in -90..90) {
            val distance = matcher.calculateDistance(GpsPoint(latitude.toDouble(), 0.0), GpsPoint(-latitude.toDouble(), 180.0))
            assertTrue(distance.isFinite())
            assertEquals(Math.PI * 6_371_000.0, distance, 1.0)
        }
    }

    @Test fun invalidSimplificationToleranceIsRejected() {
        for (epsilon in listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            try {
                matcher.simplifyTrack(listOf(point(0.0)), epsilon)
                fail("Invalid tolerance was accepted")
            } catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun reversedOrReorderedVerticesAreNotTheSameDrive() {
        val route = List(12) { point(it * 25.0) }
        val reordered = route.toMutableList().apply { java.util.Collections.swap(this, 1, 10) }
        assertTrue(matcher.calculateSimilarity(route, route.reversed()) < 0.95)
        assertTrue(matcher.calculateSimilarity(route, reordered) < 0.95)
        assertTrue(matcher.calculateSimilarity(route, route.flatMap { listOf(it, it) }) >= 0.95)
    }

    @Test fun matchingStillRequiresTenSamples() {
        val simpleRoute = listOf(point(0.0), point(100.0))
        assertEquals(0.0, matcher.calculateSimilarity(simpleRoute, simpleRoute), 0.0)
        val sampledRoute = List(10) { point(it * 10.0) }
        assertEquals(1.0, matcher.calculateSimilarity(sampledRoute, sampledRoute), 0.0)
    }
}
