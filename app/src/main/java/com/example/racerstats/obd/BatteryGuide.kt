package com.example.racerstats.obd

import android.os.Bundle
import android.view.View
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import com.example.racerstats.R
import com.example.racerstats.appearance.Skin
import com.example.racerstats.appearance.installCommandGrid

internal fun Fragment.openBatteryGuide() {
    if (!childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag("battery") == null) {
        BatteryGuide().showNow(childFragmentManager, "battery")
    }
}

/** Offline reference only. Never compute state of charge from a live control-module or adapter voltage. */
class BatteryGuide : DialogFragment(R.layout.dialog_battery) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, Skin.current(requireContext()).theme)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.installCommandGrid()
        view.findViewById<View>(R.id.batteryBack).setOnClickListener { dismiss() }
    }
}
