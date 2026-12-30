package com.example.racerstats.track

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.racerstats.R
import com.example.racerstats.location.openReceiver
import com.example.racerstats.location.label
import com.example.racerstats.SessionViewModel
import androidx.fragment.app.activityViewModels
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.appearance.skinPrimary
import com.example.racerstats.databinding.FragmentTrackBinding
import com.example.racerstats.location.PermissionManager
import com.example.racerstats.maps.MapSupport
import com.example.racerstats.maps.addTrackPolylines
import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.TrackEditEvent
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
open class TrackFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentTrackBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TrackViewModel by viewModels()
    private val permissions = PermissionManager(this)
    private var map: GoogleMap? = null
    private var mapsConfigured = false
    private val currentTrackPolylines = mutableListOf<Polyline>()
    private var startLineMarkerPrimary: Marker? = null
    private var startLineMarkerSecondary: Marker? = null
    private var startLinePreviewMarker: Marker? = null
    private var startLinePolyline: Polyline? = null
    private var finishLineMarkerPrimary: Marker? = null
    private var finishLineMarkerSecondary: Marker? = null
    private var finishLinePreviewMarker: Marker? = null
    private var finishLinePolyline: Polyline? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTrackBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        mapsConfigured = MapSupport.bind(this, R.id.map, binding.mapStatus, binding.routePreview, this)
        val session by activityViewModels<SessionViewModel>()
        binding.recordGps.setOnClickListener { requireActivity().openReceiver() }
        session.location.receiver.observe(viewLifecycleOwner) { binding.recordGps.text = it.label() }
        binding.toolbar.setNavigationOnClickListener { requestExit() }
        setupUI()
        observeViewModel()
    }

    private fun setupUI() {
        binding.btnStartFinish.setOnClickListener {
            when (viewModel.recordingState.value) {
                is TrackRecorder.RecordingState.Idle -> {
                    permissions.checkAndRequestPermissions { granted ->
                        if (granted && _binding != null) {
                            setupMapLocation()
                            viewModel.startRecording()
                        } else if (_binding != null) showSnackbar(getString(R.string.recording_gps_required))
                    }
                }
                is TrackRecorder.RecordingState.Recording, is TrackRecorder.RecordingState.Paused -> {
                    if (!mapsConfigured && !viewModel.linePreviewState.value.generated) showGateOptions()
                    else showSaveTrackDialog()
                }
            }
        }

        binding.btnPause.setOnClickListener {
            when (viewModel.recordingState.value) {
                is TrackRecorder.RecordingState.Recording -> viewModel.pauseRecording()
                is TrackRecorder.RecordingState.Paused -> permissions.checkAndRequestPermissions { granted ->
                    if (granted && _binding != null) viewModel.resumeRecording()
                    else if (_binding != null) showSnackbar(getString(R.string.recording_gps_required))
                }
                else -> {}
            }
        }

        binding.btnSetLine.setOnClickListener {
            if (mapsConfigured) viewModel.toggleLineSettingMode() else showGateOptions()
        }

        // 宽容度设置按钮
        binding.btnTolerance.setOnClickListener {
            showToleranceSelectionDialog()
        }

        // 初始化宽容度显示
        val currentTolerance = viewModel.getCurrentTolerance()
        updateToleranceButton("", currentTolerance)
    }

    private fun checkLocationPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.isSaving.collectLatest {
                updateUI(viewModel.recordingState.value)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.recordingState.collectLatest { state ->
                updateUI(state)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.currentTrackPoints.collectLatest { points ->
                updateTrackDisplay(points)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.lineSettingState.collectLatest { state ->
                updateLineSettingUI(state)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.linePreviewState.collectLatest { state ->
                renderLinePreview(state)
                updateUI(viewModel.recordingState.value)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.events.collect { event ->
                    when (event) {
                        is TrackEditEvent.NavigateBack -> findNavController().popBackStack()
                        is TrackEditEvent.ShowError -> showSnackbar(getString(event.messageRes, *event.formatArgs))
                        is TrackEditEvent.ShowMessage -> showSnackbar(getString(event.messageRes, *event.formatArgs))
                    }
                }
            }
        }
    }

    private fun updateUI(state: TrackRecorder.RecordingState) {
        binding.btnStartFinish.isEnabled = !viewModel.isSaving.value
        binding.btnPause.isEnabled = !viewModel.isSaving.value
        val lines = viewModel.linePreviewState.value
        val active = state !is TrackRecorder.RecordingState.Idle
        binding.btnSetLine.isEnabled = (map != null || lines.generated) && active && !viewModel.isSaving.value
        binding.btnSetLine.visibility = if (mapsConfigured || lines.generated) View.VISIBLE else View.GONE
        binding.btnTolerance.isEnabled = !viewModel.isSaving.value
        if (!mapsConfigured) {
            binding.btnSetLine.setText(R.string.recording_regenerate)
            binding.lineInstructions.setText(if (lines.generated) R.string.recording_preview_help else R.string.recording_without_maps)
        }

        when (state) {
            is TrackRecorder.RecordingState.Idle -> {
                binding.btnStartFinish.setText(R.string.start_recording)
                binding.btnPause.visibility = View.GONE
                binding.recordingState.setText(R.string.recording_ready)
                updateTrackStats(0.0)
            }
            is TrackRecorder.RecordingState.Recording -> {
                binding.btnStartFinish.setText(R.string.recording_save)
                binding.btnPause.visibility = View.VISIBLE
                binding.btnPause.setText(R.string.pause)
                binding.recordingState.setText(if (state.pointCount == 0) R.string.recording_waiting else R.string.recording_active)
                updateTrackStats(state.distance)
            }
            is TrackRecorder.RecordingState.Paused -> {
                binding.btnStartFinish.setText(R.string.recording_save)
                binding.btnPause.visibility = View.VISIBLE
                binding.btnPause.setText(R.string.resume)
                binding.recordingState.setText(when {
                    !lines.generated -> R.string.recording_paused
                    lines.finishLine == null -> R.string.recording_preview_closed
                    else -> R.string.recording_preview_open
                })
                updateTrackStats(state.distance)
            }
        }
        if (active && !mapsConfigured && !lines.generated) binding.btnStartFinish.setText(R.string.recording_generate)
        if (viewModel.isSaving.value) binding.btnStartFinish.setText(R.string.recording_saving)
    }

    private fun updateTrackStats(distance: Double) {
        binding.tvDistance.text = getString(R.string.recording_distance_value, distance / 1000)
    }

    private fun updateTrackDisplay(points: List<GpsPoint>) {
        updatePointCount(points)
        val lines = viewModel.linePreviewState.value
        binding.routePreview.setRoute(points, lines.startLine, lines.finishLine, markLastPoint = true)
        currentTrackPolylines.forEach { it.remove() }
        currentTrackPolylines.clear()
        if (points.isEmpty()) {
            return
        }
        map?.addTrackPolylines(points, ContextCompat.getColor(requireContext(), R.color.track_line))
            ?.let(currentTrackPolylines::addAll)

        if (viewModel.lineSettingState.value != TrackViewModel.LineSettingState.NotSetting) return
        val lastPoint = points.last()
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(
            LatLng(lastPoint.latitude, lastPoint.longitude),
            17f
        ))
    }

    private fun renderLinePreview(state: LinePreviewState) {
        binding.routePreview.setRoute(viewModel.currentTrackPoints.value, state.startLine, state.finishLine, markLastPoint = true)
        updateStartLineDisplay(state)
        updateFinishLineDisplay(state)
    }

    private fun updateStartLineDisplay(state: LinePreviewState) {
        clearStartLineGraphics()
        val map = map ?: return

        state.startLine?.let { (point1, point2) ->
            startLineMarkerPrimary = addMarker(map, point1, BitmapDescriptorFactory.HUE_AZURE)
            startLineMarkerSecondary = addMarker(map, point2, BitmapDescriptorFactory.HUE_AZURE)
            startLinePolyline = addLine(map, point1, point2, Color.BLUE)
            return
        }

        state.startPointPreview?.let { preview ->
            startLinePreviewMarker = addMarker(map, preview, BitmapDescriptorFactory.HUE_AZURE)
        }
    }

    private fun updateFinishLineDisplay(state: LinePreviewState) {
        clearFinishLineGraphics()
        val map = map ?: return

        state.finishLine?.let { (point1, point2) ->
            finishLineMarkerPrimary = addMarker(map, point1, BitmapDescriptorFactory.HUE_ROSE)
            finishLineMarkerSecondary = addMarker(map, point2, BitmapDescriptorFactory.HUE_ROSE)
            finishLinePolyline = addLine(map, point1, point2, Color.RED)
            return
        }

        state.finishPointPreview?.let { preview ->
            finishLinePreviewMarker = addMarker(map, preview, BitmapDescriptorFactory.HUE_ROSE)
        }
    }

    private fun addMarker(map: GoogleMap, point: GpsPoint, hue: Float): Marker? {
        return map.addMarker(
            MarkerOptions()
                .position(LatLng(point.latitude, point.longitude))
                .icon(BitmapDescriptorFactory.defaultMarker(hue))
        )
    }

    private fun addLine(map: GoogleMap, start: GpsPoint, end: GpsPoint, color: Int): Polyline? {
        return map.addPolyline(
            PolylineOptions()
                .add(LatLng(start.latitude, start.longitude))
                .add(LatLng(end.latitude, end.longitude))
                .color(color)
                .width(6f)
        )
    }

    private fun clearStartLineGraphics() {
        startLineMarkerPrimary?.remove()
        startLineMarkerPrimary = null
        startLineMarkerSecondary?.remove()
        startLineMarkerSecondary = null
        startLinePreviewMarker?.remove()
        startLinePreviewMarker = null
        startLinePolyline?.remove()
        startLinePolyline = null
    }

    private fun clearFinishLineGraphics() {
        finishLineMarkerPrimary?.remove()
        finishLineMarkerPrimary = null
        finishLineMarkerSecondary?.remove()
        finishLineMarkerSecondary = null
        finishLinePreviewMarker?.remove()
        finishLinePreviewMarker = null
        finishLinePolyline?.remove()
        finishLinePolyline = null
    }

    private fun updateLineSettingUI(state: TrackViewModel.LineSettingState) {
        if (!mapsConfigured) return
        when (state) {
            is TrackViewModel.LineSettingState.SettingStartLine -> {
                binding.btnSetLine.setText(R.string.cancel)
                showLineSettingInstructions(R.string.tap_to_set_start_line)
            }
            is TrackViewModel.LineSettingState.SettingFinishLine -> {
                binding.btnSetLine.setText(R.string.recording_finish_optional)
                showLineSettingInstructions(R.string.tap_to_set_finish_line)
            }
            is TrackViewModel.LineSettingState.NotSetting -> {
                binding.btnSetLine.setText(R.string.set_line)
                hideLineSettingInstructions()
            }
        }
    }

    override fun onMapReady(googleMap: GoogleMap) {
        if (_binding == null) return
        map = googleMap
        setupMapLocation()

        map?.uiSettings?.apply {
            isMyLocationButtonEnabled = true
            isZoomControlsEnabled = true
            isCompassEnabled = true
            isMapToolbarEnabled = false
        }

        // 设置地图类型为混合模式（卫星+道路）
        map?.mapType = GoogleMap.MAP_TYPE_HYBRID

        map?.setOnMapClickListener { latLng ->
            viewModel.handleMapClick(GpsPoint(latLng.latitude, latLng.longitude))
        }

        // 设置默认位置
        setDefaultMapLocation()

        // 更新按钮文本表示地图已就绪
        updateUI(viewModel.recordingState.value)
        updateTrackDisplay(viewModel.currentTrackPoints.value)
        renderLinePreview(viewModel.linePreviewState.value)
    }

    private fun setupMapLocation() {
        if (checkLocationPermissions()) {
            try {
                map?.isMyLocationEnabled = true
            } catch (e: SecurityException) {
                showSnackbar(getString(R.string.recording_map_permission))
            }
        }
    }

    private fun setDefaultMapLocation() {
        // 设置默认位置到一个合理的位置，比如北京
        val defaultLocation = LatLng(39.9042, 116.4074)
        map?.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, 15f))
    }

    private fun updatePointCount(points: List<GpsPoint>) {
        val segments = points.count { it.startsNewSegment }
        binding.toleranceRow.visibility = if (segments > 1) View.GONE else View.VISIBLE
        binding.recordingSubtitle.setText(when {
            segments > 1 -> R.string.recording_gap_subtitle
            mapsConfigured -> R.string.recording_subtitle
            else -> R.string.recording_local_subtitle
        })
        binding.tvPointCount.text = if (segments > 1) getString(R.string.recording_segments, points.size, segments)
            else getString(R.string.recording_points, points.size)
    }

    internal fun requestExit() {
        if (viewModel.isSaving.value || !isAdded) return
        if (viewModel.recordingState.value is TrackRecorder.RecordingState.Idle) {
            findNavController().navigateUp()
            return
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.recording_discard_title)
            .setMessage(R.string.recording_discard_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.recording_discard) { _, _ ->
                viewModel.pauseRecording()
                findNavController().navigateUp()
            }.show()
    }

    private fun hasMinimumDistance(): Boolean {
        val distance = when (val state = viewModel.recordingState.value) {
            is TrackRecorder.RecordingState.Paused -> state.distance
            is TrackRecorder.RecordingState.Recording -> state.distance
            else -> 0.0
        }
        if (distance >= 100.0) return true
        showSnackbar(getString(R.string.recording_too_short, distance.toInt()))
        return false
    }

    private fun showGateOptions() {
        if (!hasMinimumDistance()) return
        fun generate(separate: Boolean) {
            viewModel.pauseRecording()
            viewModel.suggestGates(separate)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.recording_gate_title)
            .setMessage(R.string.recording_gate_message)
            .setNeutralButton(R.string.recording_gate_closed) { _, _ -> generate(false) }
            .setPositiveButton(R.string.recording_gate_open) { _, _ -> generate(true) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showSaveTrackDialog() {
        if (!hasMinimumDistance()) return
        val preview = viewModel.linePreviewState.value
        if (preview.startLine == null || preview.startPointPreview != null) {
            showSnackbar(getString(R.string.error_start_line_not_set))
            return
        }
        if (preview.finishPointPreview != null) {
            showSnackbar(getString(R.string.error_finish_line_not_set))
            return
        }
        SaveTrackDialog().show(childFragmentManager, "save_track_dialog")
    }

    fun onSaveTrack(name: String) {
        viewModel.saveTrack(name)
    }

    private fun showLineSettingInstructions(messageResId: Int) {
        binding.lineInstructions.setText(messageResId)
        binding.lineInstructions.setTextColor(requireContext().skinPrimary)
    }

    private fun hideLineSettingInstructions() {
        binding.lineInstructions.setText(R.string.recording_help)
        binding.lineInstructions.setTextColor(requireContext().skinMuted)
    }

    private fun showSnackbar(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
    }

    private fun showToleranceSelectionDialog() {
        val toleranceOptions = arrayOf(
            "精密赛道 · 25 米",
            "街道赛道 · 40 米",
            "普通道路 · 50 米",
            "高速道路 · 80 米"
        )

        val toleranceValues = arrayOf(
            TrackMatcher.THRESHOLD_PRECISION_TRACK,
            TrackMatcher.THRESHOLD_STREET_CIRCUIT,
            TrackMatcher.THRESHOLD_GENERAL_ROAD,
            TrackMatcher.THRESHOLD_HIGHWAY
        )

        val currentTolerance = viewModel.getCurrentTolerance()
        val currentIndex = toleranceValues.indexOfFirst {
            kotlin.math.abs(it - currentTolerance) < 1.0
        }.takeIf { it >= 0 } ?: 1 // 默认选择 Street Circuit

        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("重录赛道匹配容差")
            .setSingleChoiceItems(toleranceOptions, currentIndex) { dialog, which ->
                val selectedTolerance = toleranceValues[which]
                val selectedName = toleranceOptions[which]

                viewModel.setTolerance(selectedTolerance)
                updateToleranceButton(selectedName, selectedTolerance)

                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun updateToleranceButton(@Suppress("UNUSED_PARAMETER") name: String, tolerance: Double) {
        val shortName = when {
            tolerance <= 25.0 -> "精密 · ${tolerance.toInt()} 米"
            tolerance <= 40.0 -> "街道 · ${tolerance.toInt()} 米"
            tolerance <= 50.0 -> "道路 · ${tolerance.toInt()} 米"
            else -> "高速 · ${tolerance.toInt()} 米"
        }
        binding.btnTolerance.text = shortName
    }

    override fun onDestroyView() {
        map?.setOnMapClickListener(null)
        clearStartLineGraphics()
        clearFinishLineGraphics()
        currentTrackPolylines.clear()
        map = null
        super.onDestroyView()
        _binding = null
    }

    override fun onStop() {
        if (!requireActivity().isChangingConfigurations) viewModel.pauseForBackground()
        super.onStop()
    }
}
