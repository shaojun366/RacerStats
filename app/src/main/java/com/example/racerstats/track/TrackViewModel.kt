package com.example.racerstats.track

import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.racerstats.R
import com.example.racerstats.timing.isValidGate
import com.example.racerstats.location.LocationManager as RacerLocationManager
import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.TrackBounds
import com.example.racerstats.track.model.TrackDetails
import com.example.racerstats.track.model.TrackEditEvent
import com.example.racerstats.track.model.TrackEditState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

@HiltViewModel
class TrackViewModel @Inject constructor(
    private val trackManager: TrackManager,
    @get:VisibleForTesting internal val trackRecorder: TrackRecorder,
    private val locationManager: RacerLocationManager
) : ViewModel() {
    
    val tracks = trackManager.getAllTracks().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )
    
    val currentTrackPoints = trackRecorder.currentPoints
    
    private val _lineSettingState = MutableStateFlow<LineSettingState>(LineSettingState.NotSetting)
    val lineSettingState = _lineSettingState.asStateFlow()

    private val _linePreviewState = MutableStateFlow(LinePreviewState())
    val linePreviewState = _linePreviewState.asStateFlow()

    private val _trackDetails = MutableStateFlow<TrackDetails?>(null)
    val trackDetails = _trackDetails.asStateFlow()

    private val _trackEdit = MutableStateFlow(TrackEditState())
    val trackEdit = _trackEdit.asStateFlow()

    // Each screen owns one ViewModel and one consumer. Queue results across view recreation.
    private val _events = Channel<TrackEditEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var editingLine: EditingLine? = null
    private var editingFirstPoint: GpsPoint? = null
    
    val recordingState = trackRecorder.recordingState
    private val _isSaving = MutableStateFlow(false)
    val isSaving = _isSaving.asStateFlow()
    private val _deletedTrackId = MutableStateFlow<String?>(null)
    val deletedTrackId = _deletedTrackId.asStateFlow()
    private var locationJob: Job? = null
    
    // 宽容度管理
    private val _currentTolerance = MutableStateFlow(TrackMatcher.THRESHOLD_STREET_CIRCUIT)
    val currentTolerance = _currentTolerance.asStateFlow()
    
    fun startRecording() {
        if (_isSaving.value || recordingState.value !is TrackRecorder.RecordingState.Idle) return
        if (!startLocation()) return
        resetState()
        trackRecorder.startRecording(SystemClock.elapsedRealtime())
    }
    
    fun pauseRecording() {
        trackRecorder.pauseRecording()
        locationJob?.cancel()
        if (locationJob != null) locationManager.stopLocationUpdates(RacerLocationManager.Owner.RECORDING)
        locationJob = null
    }
    
    fun resumeRecording() {
        if (_isSaving.value || recordingState.value !is TrackRecorder.RecordingState.Paused) return
        if (!startLocation()) return
        if (_linePreviewState.value.generated) _linePreviewState.value = LinePreviewState()
        trackRecorder.resumeRecording(SystemClock.elapsedRealtime())
    }

    private fun startLocation(): Boolean {
        try {
            locationManager.startUpdates(RacerLocationManager.Owner.RECORDING)
            locationJob = viewModelScope.launch {
                locationManager.locationUpdates.collect { data ->
                    trackRecorder.addLocation(data, SystemClock.elapsedRealtime())
                }
            }
            return true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _events.trySend(TrackEditEvent.ShowError(R.string.recording_gps_unavailable))
            return false
        }
    }

    fun pauseForBackground() {
        pauseRecording()
    }

    fun suggestGates(separateFinish: Boolean) {
        if (_isSaving.value || recordingState.value !is TrackRecorder.RecordingState.Paused) return
        val suggestion = RecordedGates.suggest(trackRecorder.getPoints(), separateFinish)
        if (suggestion == null) {
            _linePreviewState.value = LinePreviewState()
            _events.trySend(TrackEditEvent.ShowError(R.string.recording_gate_unavailable))
            return
        }
        _linePreviewState.value = suggestion
    }

    fun toggleLineSettingMode() {
        if (_isSaving.value) return
        _lineSettingState.value = when (_lineSettingState.value) {
            LineSettingState.NotSetting -> LineSettingState.SettingStartLine
            LineSettingState.SettingStartLine, LineSettingState.SettingFinishLine -> {
                _linePreviewState.update { it.copy(startPointPreview = null, finishPointPreview = null) }
                LineSettingState.NotSetting
            }
        }
    }

    fun handleMapClick(point: GpsPoint) {
        if (_isSaving.value) return
        val state = _linePreviewState.value
        when (_lineSettingState.value) {
            LineSettingState.SettingStartLine -> {
                val first = state.startPointPreview
                if (first == null) {
                    _linePreviewState.value = state.copy(startPointPreview = point)
                } else if (isValidGate(first to point)) {
                    _linePreviewState.value = LinePreviewState(startLine = first to point)
                    _lineSettingState.value = LineSettingState.SettingFinishLine
                } else _events.trySend(TrackEditEvent.ShowError(R.string.editor_line_invalid))
            }
            LineSettingState.SettingFinishLine -> {
                val first = state.finishPointPreview
                if (first == null) {
                    _linePreviewState.value = state.copy(finishPointPreview = point)
                } else if (isValidGate(first to point)) {
                    _linePreviewState.value = state.copy(finishLine = first to point, finishPointPreview = null)
                    _lineSettingState.value = LineSettingState.NotSetting
                } else _events.trySend(TrackEditEvent.ShowError(R.string.editor_line_invalid))
            }
            LineSettingState.NotSetting -> Unit
        }
    }

    fun saveTrack(name: String) {
        if (_isSaving.value) return
        val preview = _linePreviewState.value
        val startLine = preview.startLine
        if (name.isBlank()) {
            _events.trySend(TrackEditEvent.ShowError(R.string.error_track_name_empty))
            return
        }
        if (startLine == null || preview.startPointPreview != null) {
            _events.trySend(TrackEditEvent.ShowError(R.string.error_start_line_not_set))
            return
        }
        if (preview.finishPointPreview != null) {
            _events.trySend(TrackEditEvent.ShowError(R.string.error_finish_line_not_set))
            return
        }
        _isSaving.value = true
        pauseRecording()
        viewModelScope.launch {
            try {
                trackManager.saveTrack(name.trim(), trackRecorder.getPoints(), startLine, preview.finishLine, _currentTolerance.value)
                trackRecorder.stopRecording()
                resetState()
                _events.send(TrackEditEvent.ShowMessage(R.string.track_saved))
                _events.send(TrackEditEvent.NavigateBack)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _events.send(TrackEditEvent.ShowError(R.string.error_saving_track, arrayOf(e.message)))
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun resetState() {
        _lineSettingState.value = LineSettingState.NotSetting
        _linePreviewState.value = LinePreviewState()
    }

    override fun onCleared() {
        pauseRecording()
        super.onCleared()
    }

    fun deleteTrack(trackId: String) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                trackManager.deleteTrack(trackId)
                // State survives rotation; a callback to the old Fragment could lose navigation.
                _deletedTrackId.value = trackId
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _events.send(TrackEditEvent.ShowError(R.string.error_saving_track, arrayOf(e.message)))
            } finally {
                _isSaving.value = false
            }
        }
    }
    
    fun loadTrackDetails(trackId: String) {
        viewModelScope.launch {
            val details = trackManager.getTrackDetails(trackId)
            _trackDetails.value = details
        }
    }

    fun loadTrackForEdit(trackId: String) {
        viewModelScope.launch {
            _trackEdit.update { it.copy(isLoading = true) }
            val details = trackManager.getTrackDetails(trackId)
            if (details == null) {
                _events.send(TrackEditEvent.ShowError(R.string.error_saving_track, arrayOf("Track not found")))
                _trackEdit.value = TrackEditState(isLoading = false)
                return@launch
            }

            val hasSeparateFinish = details.finishLine != null && details.finishLine != details.startLine
            _trackEdit.value = TrackEditState(
                trackId = details.track.id,
                name = details.track.name,
                startLine = details.startLine,
                finishLine = if (hasSeparateFinish) details.finishLine else null,
                hasSeparateFinishLine = hasSeparateFinish,
                trackBounds = calculateBounds(details.points),
                points = details.points,
                isLoading = false
            )
        }
    }

    fun updateTrackName(name: String) {
        _trackEdit.update { it.copy(name = name) }
    }

    fun setSeparateFinishLine(isSeparate: Boolean) {
        _trackEdit.update { state ->
            if (!isSeparate) {
                state.copy(hasSeparateFinishLine = false, finishLine = null)
            } else {
                state.copy(hasSeparateFinishLine = true)
            }
        }
    }

    fun startSettingStartLine() {
        editingLine = EditingLine.START
        editingFirstPoint = null
        _trackEdit.update { it.copy(isSettingLine = true) }
    }

    fun startSettingFinishLine() {
        if (!_trackEdit.value.hasSeparateFinishLine) return
        editingLine = EditingLine.FINISH
        editingFirstPoint = null
        _trackEdit.update { it.copy(isSettingLine = true) }
    }

    fun handleStartLineClick(point: GpsPoint) {
        if (editingLine != EditingLine.START) return
        handleEditingPoint(point) { first, second ->
            _trackEdit.update { it.copy(startLine = Pair(first, second), isSettingLine = false) }
        }
    }

    fun handleFinishLineClick(point: GpsPoint) {
        if (editingLine != EditingLine.FINISH) return
        handleEditingPoint(point) { first, second ->
            _trackEdit.update { it.copy(finishLine = Pair(first, second), isSettingLine = false) }
        }
    }

    fun saveTrack() {
        if (_isSaving.value) return
        val state = _trackEdit.value
        val trackId = state.trackId
        if (trackId.isNullOrBlank()) {
            viewModelScope.launch {
                _events.send(TrackEditEvent.ShowError(R.string.error_saving_track, arrayOf("Missing track id")))
            }
            return
        }

        if (state.name.isBlank()) {
            viewModelScope.launch {
                _events.send(TrackEditEvent.ShowError(R.string.error_track_name_empty))
            }
            return
        }

        val startLine = state.startLine
        if (startLine == null) {
            viewModelScope.launch {
                _events.send(TrackEditEvent.ShowError(R.string.error_start_line_not_set))
            }
            return
        }

        val finishLine = if (state.hasSeparateFinishLine) {
            state.finishLine ?: run {
                viewModelScope.launch {
                    _events.send(TrackEditEvent.ShowError(R.string.error_finish_line_not_set))
                }
                return
            }
        } else {
            null
        }

        _isSaving.value = true
        viewModelScope.launch {
            try {
                trackManager.updateTrack(trackId, state.name, startLine, finishLine)
                _events.send(TrackEditEvent.ShowMessage(R.string.track_saved))
                _events.send(TrackEditEvent.NavigateBack)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _events.send(
                    TrackEditEvent.ShowError(
                        R.string.error_saving_track,
                        arrayOf(e.message ?: "Unknown error")
                    )
                )
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun calculateBounds(points: List<GpsPoint>): TrackBounds? {
        if (points.isEmpty()) return null
        var minLat = points.first().latitude
        var maxLat = points.first().latitude
        var minLon = points.first().longitude
        var maxLon = points.first().longitude

        for (point in points) {
            if (point.latitude < minLat) minLat = point.latitude
            if (point.latitude > maxLat) maxLat = point.latitude
            if (point.longitude < minLon) minLon = point.longitude
            if (point.longitude > maxLon) maxLon = point.longitude
        }

        return TrackBounds(
            southwest = GpsPoint(minLat, minLon),
            northeast = GpsPoint(maxLat, maxLon)
        )
    }

    private fun handleEditingPoint(point: GpsPoint, onComplete: (GpsPoint, GpsPoint) -> Unit) {
        val firstPoint = editingFirstPoint
        if (firstPoint == null) {
            editingFirstPoint = point
        } else {
            onComplete(firstPoint, point)
            editingLine = null
            editingFirstPoint = null
        }
    }
    
    sealed class LineSettingState {
        object NotSetting : LineSettingState()
        object SettingStartLine : LineSettingState()
        object SettingFinishLine : LineSettingState()
    }

    private enum class EditingLine { START, FINISH }
    
    fun getCurrentTolerance(): Double {
        return _currentTolerance.value
    }
    
    fun setTolerance(tolerance: Double) {
        _currentTolerance.value = tolerance
    }
}

data class LinePreviewState(
    val startLine: Pair<GpsPoint, GpsPoint>? = null,
    val startPointPreview: GpsPoint? = null,
    val finishLine: Pair<GpsPoint, GpsPoint>? = null,
    val finishPointPreview: GpsPoint? = null,
    val generated: Boolean = false
)
