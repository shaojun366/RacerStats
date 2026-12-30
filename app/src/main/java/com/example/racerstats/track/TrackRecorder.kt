package com.example.racerstats.track

import com.example.racerstats.location.LocationManager.LocationData
import com.example.racerstats.track.model.GpsPoint
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** One recorder belongs to one recording ViewModel, including across screen rotation. */
@ViewModelScoped
class TrackRecorder @Inject constructor(private val matcher: TrackMatcher) {
    private val points = mutableListOf<GpsPoint>()
    private val _currentPoints = MutableStateFlow<List<GpsPoint>>(emptyList())
    val currentPoints = _currentPoints.asStateFlow()
    private var lastPreviewAt = 0L
    private var distance = 0.0
    private var lastPoint: GpsPoint? = null
    private var lastFix: LocationData? = null
    private var lastTimestamp = Long.MIN_VALUE
    private var acceptAfter = 0L
    private val _recordingState = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val recordingState = _recordingState.asStateFlow()

    fun startRecording(nowMillis: Long = 0L) {
        points.clear()
        _currentPoints.value = emptyList()
        distance = 0.0
        lastTimestamp = Long.MIN_VALUE
        acceptAfter = nowMillis
        breakSegment()
        _recordingState.value = RecordingState.Recording(0.0, 0)
    }

    fun stopRecording(): List<GpsPoint> {
        breakSegment()
        _recordingState.value = RecordingState.Idle
        val result = getPoints()
        _currentPoints.value = emptyList()
        points.clear()
        return result
    }

    fun pauseRecording() {
        if (_recordingState.value !is RecordingState.Recording) return
        breakSegment()
        _currentPoints.value = getPoints()
        _recordingState.value = RecordingState.Paused(distance, points.size)
    }

    fun resumeRecording(nowMillis: Long = 0L) {
        if (_recordingState.value !is RecordingState.Paused) return
        acceptAfter = nowMillis
        _recordingState.value = RecordingState.Recording(distance, points.size)
    }

    /** Snapshot all accepted points, including those since the last visual refresh. */
    fun getPoints(): List<GpsPoint> = currentPoints.value.takeIf { it.size == points.size } ?: points.toList()

    /** Reject cached/invalid fixes and keep discontinuities out of the recorded route length. */
    fun addLocation(data: LocationData, receivedAt: Long): Boolean {
        if (_recordingState.value !is RecordingState.Recording) return false
        if (data.timestamp < acceptAfter || data.timestamp <= lastTimestamp ||
            data.timestamp > receivedAt + 100 || receivedAt - data.timestamp > 5_000) return false
        lastTimestamp = data.timestamp
        if (!data.latitude.isFinite() || !data.longitude.isFinite() ||
            data.latitude !in -90.0..90.0 || data.longitude !in -180.0..180.0 ||
            !data.accuracy.isFinite() || data.accuracy <= 0f || data.accuracy > 20f ||
            !data.speed.isFinite() || data.speed < 0f || data.speed > 120f) {
            breakSegment()
            return false
        }
        val point = GpsPoint(data.latitude, data.longitude, data.altitude.takeIf { it.isFinite() } ?: 0.0)
        lastFix?.let { previous ->
            val dt = data.timestamp - previous.timestamp
            if (previous.source != data.source || previous.stream != data.stream || dt > 3_000) {
                breakSegment()
            } else if (matcher.calculateDistance(GpsPoint(previous.latitude, previous.longitude), point) * 1000 / dt > 120) {
                breakSegment()
                return false
            }
        }
        lastFix = data
        // A reported stationary fix is authoritative; it must not grow a parked route through drift.
        lastPoint?.let { previous ->
            if (data.speed < 0.5f) return false
            val step = matcher.calculateDistance(previous, point)
            if (step < 0.5) return false
            distance += step
        }
        val recorded = point.copy(startsNewSegment = lastPoint == null)
        points.add(recorded)
        // Redrawing the entire route at 25 Hz is expensive on older phones.
        if (recorded.startsNewSegment || receivedAt - lastPreviewAt >= 200) {
            _currentPoints.value = points.toList()
            lastPreviewAt = receivedAt
        }
        lastPoint = recorded
        _recordingState.value = RecordingState.Recording(distance, points.size)
        return true
    }

    private fun breakSegment() {
        lastPoint = null
        lastFix = null
    }

    sealed class RecordingState {
        object Idle : RecordingState()
        data class Recording(val distance: Double, val pointCount: Int) : RecordingState()
        data class Paused(val distance: Double, val pointCount: Int) : RecordingState()
    }
}
