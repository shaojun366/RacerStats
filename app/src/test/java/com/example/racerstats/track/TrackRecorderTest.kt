package com.example.racerstats.track

import com.example.racerstats.location.LocationManager
import org.junit.Assert.*
import org.junit.Test

class TrackRecorderTest {
    private val recorder = TrackRecorder(TrackMatcher())
    private fun fix(time: Long, longitude: Double, speed: Float = 10f, accuracy: Float = 1f,
                    latitude: Double = 0.0) = LocationManager.LocationData(
        time, latitude, longitude, speed, accuracy, 0.0, 0f, LocationManager.Source.PHONE_GPS)
    private fun add(time: Long, longitude: Double, speed: Float = 10f, accuracy: Float = 1f) =
        recorder.addLocation(fix(time, longitude, speed, accuracy), time)
    private fun distance() = (recorder.recordingState.value as TrackRecorder.RecordingState.Recording).distance

    @Test fun pausedMovementStartsANewSegmentAndCachedFixesAreRejected() {
        recorder.startRecording(1_000)
        assertTrue(add(1_000, 0.0))
        assertTrue(add(2_000, 0.0005))
        val before = distance()
        recorder.pauseRecording()
        assertFalse(add(3_000, 1.0))
        recorder.resumeRecording(5_000)
        assertFalse(recorder.addLocation(fix(4_000, 1.0), 5_000))
        assertTrue(add(5_000, 0.01))
        assertEquals(before, distance(), 0.01)
        assertTrue(recorder.getPoints().last().startsNewSegment)
        assertTrue(add(6_000, 0.0105))
        assertFalse(recorder.getPoints().last().startsNewSegment)
        assertEquals(before * 2, distance(), 0.01)
    }

    @Test fun duplicateOutOfOrderFutureAndOldFixesDoNotEnterTheRoute() {
        recorder.startRecording(1_000)
        assertFalse(recorder.addLocation(fix(999, 0.0), 1_000))
        assertFalse(recorder.addLocation(fix(1_200, 0.0), 1_000))
        assertFalse(recorder.addLocation(fix(1_000, 0.0), 7_000))
        assertTrue(add(7_000, 0.0))
        assertFalse(add(7_000, 0.0001))
        assertFalse(add(6_999, 0.0001))
        assertEquals(1, recorder.getPoints().size)
    }

    @Test fun badAccuracyAndGpsGapsDoNotCreateDistanceBridges() {
        recorder.startRecording()
        add(1_000, 0.0)
        add(2_000, 0.0005)
        val before = distance()
        assertFalse(add(3_000, 0.005, accuracy = 50f))
        assertTrue(add(4_000, 0.01))
        assertTrue(recorder.getPoints().last().startsNewSegment)
        assertTrue(add(8_000, 0.02))
        assertTrue(recorder.getPoints().last().startsNewSegment)
        assertEquals(before, distance(), 0.01)
    }

    @Test fun impossibleJumpIsRejectedAndNextFixStartsANewSegment() {
        recorder.startRecording()
        add(1_000, 0.0)
        assertFalse(add(2_000, 1.0))
        assertTrue(add(3_000, 0.0001))
        assertTrue(recorder.getPoints().last().startsNewSegment)
        assertEquals(0.0, distance(), 0.0)
    }

    @Test fun stationaryDriftDoesNotGrowTheTrack() {
        recorder.startRecording()
        add(1_000, 0.0, speed = 0f)
        assertFalse(add(2_000, 0.00005, speed = 0f))
        assertFalse(add(3_000, -0.00005, speed = 0f))
        assertEquals(1, recorder.getPoints().size)
        assertEquals(0.0, distance(), 0.0)
    }

    @Test fun invalidCoordinatesAccuracyAndSpeedAreRejected() {
        recorder.startRecording()
        assertFalse(recorder.addLocation(fix(1_000, 0.0, latitude = Double.NaN), 1_000))
        assertFalse(add(2_000, 181.0))
        assertFalse(add(3_000, 0.0, accuracy = 0f))
        assertFalse(add(4_000, 0.0, accuracy = Float.NaN))
        assertFalse(add(5_000, 0.0, speed = -1f))
        assertTrue(recorder.getPoints().isEmpty())
    }

    @Test fun stoppedRecorderCannotResumeAndNewRecordingClearsData() {
        recorder.startRecording()
        add(1_000, 0.0)
        recorder.stopRecording()
        recorder.resumeRecording()
        assertFalse(add(2_000, 0.0001))
        recorder.startRecording(3_000)
        assertTrue(recorder.getPoints().isEmpty())
        assertTrue(add(3_000, 0.0))
        assertEquals(0.0, distance(), 0.0)
    }
}
