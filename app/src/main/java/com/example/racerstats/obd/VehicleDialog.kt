package com.example.racerstats.obd

import android.app.Dialog
import android.os.Bundle
import android.widget.ArrayAdapter
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.racerstats.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal fun Fragment.chooseVehicle() {
    val manager = childFragmentManager
    if (!manager.isStateSaved && manager.findFragmentByTag("vehicle") == null) {
        VehicleDialog().showNow(manager, "vehicle")
    }
}

class VehicleDialog : DialogFragment() {
    private val model: ObdViewModel by activityViewModels()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val builder = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.vehicle_title)
        if (model.state.value.isConnectedOrConnecting) {
            return builder.setMessage(R.string.vehicle_disconnect)
                .setPositiveButton(R.string.close, null).create()
        }
        val profiles = VehicleProfile.entries
        val labels = profiles.map { getString(it.label) }
        val adapter = ArrayAdapter(builder.context, R.layout.item_vehicle, labels)
        return builder.setSingleChoiceItems(adapter, profiles.indexOf(model.currentVehicle)) { _, index ->
            model.selectVehicle(profiles[index])
            dismiss()
        }.setNegativeButton(R.string.cancel, null).create()
    }
}
