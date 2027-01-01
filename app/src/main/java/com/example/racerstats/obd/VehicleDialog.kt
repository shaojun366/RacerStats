package com.example.racerstats.obd

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.racerstats.R
import com.example.racerstats.appearance.Skin
import com.example.racerstats.appearance.installCommandGrid
import com.example.racerstats.appearance.skinBad
import com.example.racerstats.appearance.skinMuted
import com.example.racerstats.databinding.DialogVehicleBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val engines = mapOf(
    R.id.engineGeneric to Engine.GENERIC,
    R.id.engineGhibli to Engine.GHIBLI_330,
    R.id.engineCarrera1 to Engine.CARRERA_S_1,
    R.id.engineCarrera2 to Engine.CARRERA_S_2
)

internal val Dashboard.profileLabel: Int get() = when (profile.engine) {
    Engine.GENERIC -> when {
        profile.redline != null -> R.string.vehicle_manual
        vehicle is VehicleId.Known -> R.string.vehicle_identified
        vehicle == VehicleId.Unavailable -> R.string.vehicle_fallback
        else -> R.string.vehicle_entry
    }
    Engine.GHIBLI_330 -> R.string.vehicle_ghibli
    Engine.CARRERA_S_1 -> R.string.vehicle_first
    Engine.CARRERA_S_2 -> R.string.vehicle_second
}

class VehicleDialog : DialogFragment(R.layout.dialog_vehicle) {
    private val model: ObdViewModel by activityViewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, Skin.current(requireContext()).theme)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = DialogVehicleBinding.bind(view)
        view.installCommandGrid()
        ui.vehicleBar.setNavigationOnClickListener { dismiss() }
        ui.vehicleAuto.isChecked = model.automatic
        var displayed = model.state.value
        fun load(profile: VehicleProfile) {
            ui.enginePicker.check(engines.entries.first { it.value == profile.engine }.key)
            ui.vehicleMark.setText(profile.redline?.toString().orEmpty())
        }
        load(displayed.profile)
        fun refresh() = ui.render(displayed)
        ui.enginePicker.setOnCheckedChangeListener { _, _ ->
            ui.vehicleMark.text.clear()
            refresh()
        }
        ui.vehicleMark.doAfterTextChanged { refresh() }
        ui.vehicleAuto.setOnCheckedChangeListener { _, enabled ->
            model.setAutomatic(enabled)
            displayed = model.state.value
            if (!enabled && displayed.isConnectedOrConnecting) load(displayed.profile)
            refresh()
        }
        ui.forgetVehicles.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext()).setMessage(R.string.vehicle_forget_question)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.vehicle_forget) { _, _ ->
                    model.forgetAll()
                    dismiss()
                }.show()
        }
        ui.applyVehicle.setOnClickListener {
            val selected = ui.selection() ?: return@setOnClickListener
            val now = model.state.value
            if (now.phase != displayed.phase || now.vehicle !== displayed.vehicle) return@setOnClickListener
            if (now.phase == Phase.LIVE && now.vehicle is VehicleId.Known &&
                now.profile != VehicleProfile() && selected == VehicleProfile()) {
                MaterialAlertDialogBuilder(requireContext()).setMessage(R.string.vehicle_unbind_question)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.vehicle_remove) { _, _ ->
                        if (model.state.value.vehicle === now.vehicle && model.applyProfile(selected)) dismiss()
                    }.show()
                return@setOnClickListener
            }
            when (now.phase) {
                Phase.IDLE, Phase.ERROR -> model.demo(selected)
                else -> if (!model.applyProfile(selected)) return@setOnClickListener
            }
            dismiss()
        }
        refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.map { Triple(it.phase, it.vehicle, it.profile) }.distinctUntilChanged().collect {
                    val previous = displayed
                    displayed = model.state.value
                    if (previous.isConnectedOrConnecting && !displayed.isConnectedOrConnecting) {
                        dismiss()
                    } else {
                        // Enabling VIN lookup may finish while the driver is editing a first draft.
                        // A saved match or a new connection always replaces the previous selection.
                        val firstLookup = previous.phase == Phase.LIVE && previous.vehicle == VehicleId.NotRead &&
                            displayed.vehicle != VehicleId.NotRead && displayed.profile == VehicleProfile()
                        if (displayed.phase == Phase.CONNECTING ||
                            (previous.vehicle !== displayed.vehicle && !firstLookup)) load(displayed.profile)
                        refresh()
                    }
                }
            }
        }
    }

    private fun DialogVehicleBinding.selection() = VehicleProfile.fromInput(
        engines.getValue(enginePicker.checkedRadioButtonId), vehicleMark.text.toString()
    )

    private fun DialogVehicleBinding.render(state: Dashboard) {
        val engine = engines.getValue(enginePicker.checkedRadioButtonId)
        val draft = selection()
        profileTach.showRpm(null, Peaks(), draft ?: VehicleProfile(engine))
        val band = engine.torqueBand
        vehicleNoRef.isVisible = band == null
        vehicleTorque.isVisible = band != null
        vehiclePower.isVisible = band != null
        vehicleMax.isVisible = band != null
        if (band != null) {
            vehicleTorque.text = getString(
                if (engine == Engine.GHIBLI_330) R.string.vehicle_torque_ghibli else R.string.vehicle_torque_porsche,
                band.first, band.last
            )
            vehiclePower.text = getString(R.string.vehicle_peak_power, engine.peakPowerRpm)
            vehicleMax.text = engine.dial?.let { getString(R.string.vehicle_dial, it.redStart, it.fullScale) }
                ?: getString(R.string.vehicle_max_rpm, engine.maxRpm)
        }
        vehicleCaution.text = when {
            draft == null -> getString(R.string.vehicle_mark_error, engine.markRange.first, engine.markRange.last)
            engine.dial != null -> getString(R.string.vehicle_dial_caution, engine.dial.redStart)
            else -> getString(R.string.vehicle_caution)
        }
        vehicleCaution.setTextColor(if (draft != null) root.context.skinMuted else root.context.skinBad)
        val identified = model.automatic && state.vehicle is VehicleId.Known
        val bound = identified && state.profile != VehicleProfile()
        val pending = state.isConnectedOrConnecting &&
            (state.phase != Phase.LIVE || (model.automatic && state.vehicle == VehicleId.NotRead))
        vehicleStatus.setText(when {
            !model.automatic -> R.string.vehicle_off
            !state.isConnectedOrConnecting -> R.string.vehicle_idle
            pending -> R.string.vehicle_wait
            bound -> R.string.vehicle_known
            identified -> R.string.vehicle_new
            else -> R.string.vehicle_unknown
        })
        forgetVehicles.isVisible = model.hasBindings
        applyVehicle.isEnabled = draft != null && !pending
        applyVehicle.setText(when {
            state.phase == Phase.DEMO -> R.string.vehicle_demo_apply
            !state.isConnectedOrConnecting -> R.string.vehicle_preview
            bound && draft == VehicleProfile() -> R.string.vehicle_remove
            identified && draft == VehicleProfile() -> R.string.vehicle_stay_generic
            identified -> R.string.vehicle_save
            else -> R.string.vehicle_apply
        })
    }
}
