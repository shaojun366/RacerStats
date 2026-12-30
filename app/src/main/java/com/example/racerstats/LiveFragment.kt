package com.example.racerstats

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.racerstats.appearance.skinBad
import com.example.racerstats.appearance.skinGood
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.databinding.FragmentLiveBinding
import com.example.racerstats.location.openReceiver
import com.example.racerstats.location.label
import com.example.racerstats.location.summary
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import androidx.core.view.isVisible
import com.example.racerstats.location.PermissionManager
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class LiveFragment : Fragment(R.layout.fragment_live) {
    private val model: SessionViewModel by activityViewModels()
    private val instruments: ObdViewModel by activityViewModels()
    private val permissions = PermissionManager(this)
    private var _binding: FragmentLiveBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentLiveBinding.bind(view)
        binding.status.tvGpsStatus.setOnClickListener { requireActivity().openReceiver() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                instruments.state.collect { dashboard ->
                    binding.status.obdSummary.isVisible = dashboard.phase != Phase.IDLE &&
                        dashboard.phase != Phase.DEMO
                    binding.status.obdSummary.showText(dashboard.summary())
                }
            }
        }
        binding.status.btnSelectTrack.setOnClickListener { showTrackSelection() }
        binding.actions.btnStart.setOnClickListener {
            when {
                model.canPause -> model.pause()
                else -> permissions.checkAndRequestPermissions { granted ->
                    if (_binding == null) return@checkAndRequestPermissions
                    if (granted) {
                        runCatching {
                            model.enableGps()
                            if (model.isPaused) model.resume() else model.start()
                        }.onFailure { showMessage("无法启动 GPS，请检查系统定位设置") }
                    } else showMessage("请授予精确位置权限并开启 GPS")
                    render()
                }
            }
            render()
        }
        binding.actions.btnLap.setOnClickListener { model.recordLap(); render() }
        binding.actions.btnStop.setOnClickListener {
            AlertDialog.Builder(requireContext()).setTitle("结束本次计时？")
                .setMessage("已完成的圈速会保留，当前未完成圈不会计入成绩。")
                .setPositiveButton("结束计时") { _, _ -> model.stop(); render() }
                .setNegativeButton("继续计时", null).show()
        }
        binding.metrics.vmaxContainer.setOnClickListener { model.resetMaxSpeed(); render() }
        model.selectedTrack.observe(viewLifecycleOwner) { render() }
        model.selectingTrack.observe(viewLifecycleOwner) { render() }
        model.availableTracks.observe(viewLifecycleOwner) { }
        model.notice.observe(viewLifecycleOwner) { message ->
            if (message != null) { showMessage(message); model.consumeNotice() }
        }
        model.location.gnssData.observe(viewLifecycleOwner) { data ->
            binding.status.quality.chipHz.showText(if (data.updateRate > 0f) String.format(Locale.US, "%.1f Hz", data.updateRate) else "-- Hz")
            binding.status.quality.chipSats.showText(when {
                data.satsInView > 0 -> "卫星 ${data.satsUsed}/${data.satsInView}"
                data.satsUsed > 0 -> "卫星 ${data.satsUsed}"
                else -> getString(R.string.gps_satellites_placeholder)
            })
            binding.status.quality.chipAcc.showText(if (data.accuracy > 0) String.format(Locale.US, "±%.1f m", data.accuracy) else "精度 --")
        }
        model.location.receiver.observe(viewLifecycleOwner) { render() }
        model.sessionLaps.observe(viewLifecycleOwner) { laps ->
            val best = laps.minByOrNull { it.duration }
            binding.metrics.tvBestLap.text = best?.let { formatLapTime(it.duration) } ?: "--:--.---"
            binding.metrics.tvLastLap.text = laps.lastOrNull()?.let { formatLapTime(it.duration) } ?: "--:--.---"
            binding.metrics.tvLapCount.text = "已完成 ${laps.size} 圈"
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    render()
                    delay(if (model.canPause) 50 else 500)
                }
            }
        }
        render()
    }

    private fun render() {
        val ui = _binding ?: return
        val timer = model.timer
        ui.metrics.tvLapTime.showText(formatLapTime(timer.lapElapsed))
        ui.metrics.tvSessionState.showText(when {
            model.isWaitingForStart -> getString(R.string.waiting_start_line)
            model.isAutomatic && model.isPaused -> getString(R.string.auto_paused)
            timer.isRunning -> "正在计时 · 第 ${model.sessionLaps.value.orEmpty().size + 1} 圈"
            timer.isPaused -> "计时已暂停"
            timer.elapsed > 0 || model.sessionLaps.value.orEmpty().isNotEmpty() -> "本次计时已结束"
            else -> "准备就绪"
        })
        ui.status.tvGpsStatus.showText(when {
            model.isAutomatic && model.hasFreshFix && (model.gpsAccuracy == null || model.gpsAccuracy!! > 20) ->
                getString(R.string.gps_accuracy_insufficient)
            else -> model.location.receiver.value?.label() ?: getString(R.string.receiver_open)
        })
        ui.actions.btnStart.showText(when {
            model.canPause -> "暂停"
            model.isPaused -> "继续计时"
            model.isAutomatic -> getString(R.string.arm_auto_timing)
            else -> "开始计时"
        })
        val selecting = model.selectingTrack.value == true
        ui.actions.btnStart.isEnabled = !selecting
        ui.status.btnSelectTrack.isEnabled = !model.isSessionActive && !selecting
        ui.status.btnSelectTrack.showText(when {
            selecting -> getString(R.string.loading_track)
            model.isAutomatic -> getString(R.string.selected_auto_track, model.selectedTrack.value!!.track.name)
            else -> getString(R.string.manual_track_selection)
        })
        ui.metrics.tvTimingHelp.showText(getString(if (model.isAutomatic) R.string.auto_timing_help else R.string.timing_help))
        ui.actions.btnLap.showText(getString(if (model.isAutomatic) R.string.automatic_crossing else R.string.record_lap))
        ui.actions.btnLap.isEnabled = !model.isAutomatic && timer.isRunning
        ui.actions.btnStop.isEnabled = model.isSessionActive
        val speed = if (model.hasFreshFix) model.speedKmh else 0f
        ui.metrics.tvSpeed.showText(if (model.hasFreshFix) String.format(Locale.US, "%.1f", speed) else "--")
        ui.metrics.tvVmax.showText(String.format(Locale.US, "%.1f", model.maxSpeedKmh))
        ui.metrics.speedBar.progress = (speed / 350 * 100).toInt().coerceIn(0, 100)
        val comparison = model.comparison.takeIf { model.hasFreshFix }
        ui.metrics.tvDelta.showText(comparison?.let { String.format(Locale.US, "%+.3f s", it.first) } ?: "--.--- s")
        ui.metrics.tvPredicted.showText(comparison?.second?.takeIf { it > 0 }?.let(::formatLapTime) ?: "--:--.---")
        val resolvedColor = when {
            comparison == null -> requireContext().skinMuted
            comparison.first > 0 -> requireContext().skinBad
            else -> requireContext().skinGood
        }
        if (ui.metrics.tvDelta.currentTextColor != resolvedColor) ui.metrics.tvDelta.setTextColor(resolvedColor)
        if ((ui.metrics.deltaIndicator.background as? ColorDrawable)?.color != resolvedColor)
            ui.metrics.deltaIndicator.setBackgroundColor(resolvedColor)
        val track = ui.metrics.deltaIndicator.parent as View
        ui.metrics.deltaIndicator.translationX = ((comparison?.first ?: 0.0) / 2.0).coerceIn(-1.0, 1.0).toFloat() *
            ((track.width - ui.metrics.deltaIndicator.width) / 2f).coerceAtLeast(0f)
        val window = requireActivity().window
        val keepScreenOn = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val screenIsKeptOn = window.attributes.flags and keepScreenOn != 0
        if (model.canPause != screenIsKeptOn) {
            if (model.canPause) window.addFlags(keepScreenOn) else window.clearFlags(keepScreenOn)
        }
    }

    private fun showTrackSelection() {
        val tracks = model.availableTracks.value.orEmpty()
        val labels = listOf(getString(R.string.manual_timing_option)) + tracks.map { it.name } +
            getString(R.string.manage_tracks)
        val selected = tracks.indexOfFirst { it.id == model.selectedTrack.value?.track?.id } + 1
        AlertDialog.Builder(requireContext()).setTitle(R.string.choose_timing_track)
            .setSingleChoiceItems(labels.toTypedArray(), selected) { dialog, which ->
                when (which) {
                    0 -> model.selectTrack(null)
                    labels.lastIndex -> requireActivity()
                        .findViewById<com.google.android.material.navigation.NavigationBarView>(R.id.bottomNav)
                        .selectedItemId = R.id.nav_track
                    else -> model.selectTrack(tracks[which - 1].id)
                }
                dialog.dismiss()
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private fun TextView.showText(value: String) {
        if (text.toString() != value) text = value
    }

    private fun showMessage(message: String) {
        _binding?.let { Snackbar.make(it.root, message, Snackbar.LENGTH_LONG).show() }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
