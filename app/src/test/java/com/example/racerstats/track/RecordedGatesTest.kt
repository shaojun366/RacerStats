package com.example.racerstats.track

import com.example.racerstats.timing.*
import com.example.racerstats.track.model.GpsPoint
import org.junit.Assert.*
import org.junit.Test

class RecordedGatesTest {
    private val metres = 111194.92664455873
    private fun point(x: Double, y: Double = 0.0, split: Boolean = false) =
        GpsPoint(y / metres, x / metres, startsNewSegment = split)

    @Test fun generatedGatesWorkWithTheAutomaticTimer() {
        val route = listOf(point(0.0), point(1.0, 1.0), point(40.0), point(120.0))
        val lines = requireNotNull(RecordedGates.suggest(route, true))
        val start = requireNotNull(lines.startLine)
        val finish = requireNotNull(lines.finishLine)
        for (gate in listOf(start, finish)) {
            assertEquals(24.0, gpsDistance(gate.first, gate.second), 0.01)
            assertEquals(gate.first.longitude, gate.second.longitude, 0.0000001)
        }
        val timer = AutomaticLapTimer(TimingCourse(start, finish, 120f))
        val events = (0..7).flatMap { i ->
            timer.update(TimingFix(i * 1000L, 0.0, (20 * i - 10) / metres, 20f, 1f))
        }
        assertEquals(2, events.size)
        assertTrue(events.first() is AutomaticTimingEvent.Started)
        assertEquals(6000L, (events.last() as AutomaticTimingEvent.Completed).duration)
    }

    @Test fun closedCoursesShareOneGateAndOpenCoursesRequireDistinctEnds() {
        val loop = listOf(point(0.0), point(0.0, 60.0), point(0.0))
        val lines = requireNotNull(RecordedGates.suggest(loop, false))
        assertNull(lines.finishLine)
        assertTrue(isValidGate(requireNotNull(lines.startLine)))
        assertNull(RecordedGates.suggest(loop, true))
    }

    @Test fun missingHeadingNeverUsesTheOtherSideOfAGap() {
        assertNull(RecordedGates.suggest(emptyList(), false))
        assertNull(RecordedGates.suggest(listOf(point(0.0), point(4.0), point(300.0, split = true),
            point(500.0)), true))
        assertNull(RecordedGates.suggest(listOf(point(0.0), point(140.0), point(300.0, split = true),
            point(305.0)), true))
        val split = listOf(point(0.0), point(70.0), point(90.0, split = true), point(90.0, 80.0))
        val gates = requireNotNull(RecordedGates.suggest(split, true))
        assertEquals(0.0, GateCrossingDetector(gates.startLine!!).distanceFromGate(split.first()), 0.01)
        assertEquals(0.0, GateCrossingDetector(gates.finishLine!!).distanceFromGate(split.last()), 0.01)
    }

    @Test fun aGateStraddlingTheDateLineRemainsValid() {
        val route = listOf(GpsPoint(45.0, 179.99999), GpsPoint(45.002, 179.99999))
        val gate = requireNotNull(RecordedGates.suggest(route, false)?.startLine)
        assertTrue(isValidGate(gate))
        assertEquals(0.0, GateCrossingDetector(gate).distanceFromGate(route.first()), 0.01)
    }
}
