package com.example.racerstats.obd

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.racerstats.R
import com.example.racerstats.appearance.Skin
import com.example.racerstats.appearance.installCommandGrid
import com.example.racerstats.appearance.skinGood
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.databinding.DialogRunsBinding
import com.example.racerstats.databinding.ItemRunBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

class RunDialog : DialogFragment(R.layout.dialog_runs) {
    private val model: ObdViewModel by activityViewModels()
    private val date = DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.US).withZone(ZoneId.systemDefault())
    private val fullDate = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.US).withZone(ZoneId.systemDefault())
    private var selection: String? = null
    private val missing get() = getString(R.string.obd_missing)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selection = savedInstanceState?.getString("selection")
        setStyle(STYLE_NO_TITLE, Skin.current(requireContext()).theme)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("selection", selection)
        super.onSaveInstanceState(outState)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = DialogRunsBinding.bind(view)
        view.installCommandGrid()
        ui.runBack.setOnClickListener { dismiss() }
        ui.runBatteryInfo.setOnClickListener { openBatteryGuide() }
        ui.runInfo.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.run_info)
                .setMessage(R.string.run_description).setPositiveButton(R.string.close, null).show()
        }
        val rows = List(3) { ItemRunBinding.inflate(layoutInflater, ui.runRows, true) }
        var saved = model.records()
        var last = model.state.value
        var visible: RunBook? = null
        fun render(frame: Dashboard) {
            val live = frame.isConnectedOrConnecting
            if (last.isConnectedOrConnecting && !live) saved = model.records()
            last = frame
            val selected = selection?.let { key -> saved.find { it.key.orEmpty() == key } }
            val current = live && (selected == null || frame.book?.key == selected.key && frame.book != null)
            val book = if (current) frame.book else selected ?: saved.firstOrNull()
            visible = book
            ui.renderBook(book, rows, frame.takeIf { current })
            ui.runPicker.isEnabled = book != null || saved.isNotEmpty()
        }
        ui.runPicker.setOnClickListener {
            val active = model.state.value.book
            val choices = listOfNotNull(active) + saved.filterNot { active != null && it.key == active.key }
            if (choices.isEmpty()) return@setOnClickListener
            val names = choices.map { book ->
                val car = if (book.key == null) getString(R.string.run_anon) else engineName(book.recent.first().engine)
                if (book === active) getString(R.string.run_car_live, car)
                else getString(R.string.run_car_log, car, stamp(book.recent.first().startedAt))
            }
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.run_pick)
                .setItems(names.toTypedArray()) { _, index ->
                    val choice = choices[index]
                    selection = if (choice === active) null else choice.key.orEmpty()
                    render(model.state.value)
                }.show()
        }
        ui.runMore.setOnClickListener {
            val runs = visible?.recent ?: return@setOnClickListener
            val labels = runs.map { getString(R.string.run_item, stamp(it.startedAt), duration(it.runningMs), volts(it.zero)) }
            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.run_recent)
                .setItems(labels.toTypedArray()) { _, index -> details(runs[index]) }.show()
        }
        rows.forEachIndexed { index, row ->
            row.root.setOnClickListener { visible?.recent?.getOrNull(index)?.let(::details) }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { frame ->
                    if (frame.book !== last.book || frame.phase != last.phase ||
                        frame.readings.supply != last.readings.supply || status(frame) != status(last)) {
                        render(frame)
                    }
                }
            }
        }
        render(last)
    }

    private fun DialogRunsBinding.renderBook(book: RunBook?, rows: List<ItemRunBinding>, live: Dashboard?) {
        val runs = book?.recent.orEmpty()
        val run = runs.firstOrNull()
        val car = when {
            run == null -> getString(R.string.run_empty)
            book?.key == null -> getString(R.string.run_anon)
            else -> engineName(run.engine)
        }
        runPicker.text = if (book == null) car else getString(R.string.run_car_choice, car)
        runDurationTitle.setText(when {
            live != null -> R.string.run_current
            run != null -> R.string.run_last
            else -> R.string.run_duration
        })
        runStatus.text = when {
            live != null -> getString(status(live))
            run != null -> stamp(run.startedAt)
            else -> getString(R.string.obd_idle)
        }
        runStatus.setTextColor(if (live != null && status(live) == R.string.run_active) root.context.skinGood
            else root.context.skinMuted)
        runDuration.text = duration(run?.runningMs)
        runTotal.text = book?.totalMs?.div(1000L)?.let {
            String.format(Locale.US, "%d h %02d m %02d s", it / 3600, it / 60 % 60, it % 60)
        } ?: missing
        runEcu.text = hours(run?.ecuSeconds)
        val latest = if (live != null) live.readings.supply else run?.latest
        val zeroes = if (book?.key == null) listOfNotNull(run?.zero) else runs.mapNotNull { it.zero }
        val zero = zeroes.firstOrNull()
        val before = zeroes.drop(1).firstOrNull { it.adapter == zero?.adapter }
        runVoltTitle.setText(if (live != null) R.string.run_now_volts else R.string.run_last_volts)
        runVolts.text = volts(latest)
        runVoltTime.text = source(latest)
        runZero.text = volts(zero)
        runZeroTime.text = source(zero)
        runCompare.text = when {
            zero == null -> getString(R.string.run_no_zero)
            before == null -> getString(R.string.run_reference)
            else -> getString(R.string.run_compare, String.format(Locale.US, if (zero.adapter) "%+.1f" else "%+.2f",
                zero.volts - before.volts))
        }
        runEmpty.isVisible = runs.isEmpty()
        runColumns.isVisible = runs.isNotEmpty()
        runMore.visibility = if (runs.isEmpty()) View.INVISIBLE else View.VISIBLE
        runMore.text = getString(R.string.run_more, runs.size)
        rows.forEachIndexed { index, row ->
            val entry = runs.getOrNull(index)
            row.root.isVisible = entry != null
            if (entry != null) {
                row.runDate.text = stamp(entry.startedAt)
                row.runTime.text = duration(entry.runningMs)
                row.runVoltage.text = volts(entry.zero)
            }
        }
        runHint.setText(if (book?.key == null) R.string.run_unbound_hint else R.string.run_hint)
    }

    private fun status(frame: Dashboard): Int {
        val rpm = frame.readings.values[Pid.RPM] ?: return R.string.run_no_rpm
        return when {
            rpm == 0.0 -> R.string.run_stopped
            rpm < RunMeter.RUNNING_RPM -> R.string.run_starting
            else -> R.string.run_active
        }
    }

    private fun details(run: EngineRun) {
        val name = getString(R.string.run_car_log, engineName(run.engine),
            fullDate.format(Instant.ofEpochMilli(run.startedAt)))
        MaterialAlertDialogBuilder(requireContext()).setTitle(name)
            .setMessage(getString(R.string.run_details, duration(run.runningMs), hours(run.ecuSeconds),
                volts(run.latest), source(run.latest), volts(run.zero), source(run.zero)))
            .setPositiveButton(R.string.close, null).show()
    }

    private fun engineName(engine: Engine) = getString(when (engine) {
        Engine.GENERIC -> R.string.run_generic
        Engine.GHIBLI_330 -> R.string.vehicle_ghibli
        Engine.CARRERA_S_1 -> R.string.vehicle_first
        Engine.CARRERA_S_2 -> R.string.vehicle_second
    }).removeSuffix(" ›")

    private fun stamp(time: Long) = date.format(Instant.ofEpochMilli(time))

    private fun source(sample: Voltage?): String {
        if (sample == null) return missing
        val label = getString(if (sample.adapter) R.string.run_adapter_source else R.string.run_ecu_source)
        return getString(R.string.run_stamp, label, stamp(sample.atMs))
    }

    private fun duration(ms: Long?) = ms?.div(1000L)?.let {
        String.format(Locale.US, "%02d:%02d:%02d", it / 3600, (it / 60) % 60, it % 60)
    } ?: missing

    private fun hours(seconds: Long?) = seconds?.let {
        String.format(Locale.US, "%d h %02d m", it / 3600, (it / 60) % 60)
    } ?: missing

    private fun volts(value: Voltage?) = value?.let {
        String.format(Locale.US, if (it.adapter) "%.1f V" else "%.2f V", it.volts)
    } ?: missing
}
