package com.example.racerstats.appearance

import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.activityViewModels
import com.example.racerstats.R
import com.example.racerstats.databinding.DialogAppearanceBinding
import com.example.racerstats.databinding.ItemSkinBinding
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.chooseVehicle

private const val SETTINGS_TAG = "appearance"

internal fun FragmentActivity.openAppearance() {
    val manager = supportFragmentManager
    if (!manager.isStateSaved && manager.findFragmentByTag(SETTINGS_TAG) == null) {
        AppearanceDialog().showNow(manager, SETTINGS_TAG)
    }
}

/** A dialog keeps the active pager page, timer and OBD connection in the foreground. */
class AppearanceDialog : DialogFragment(R.layout.dialog_appearance) {
    private val monitor: ObdViewModel by activityViewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, Skin.current(requireContext()).theme)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = DialogAppearanceBinding.bind(view)
        ui.settingsBar.setNavigationOnClickListener { dismiss() }
        ui.vehicleRow.setOnClickListener { chooseVehicle() }
        monitor.vehicle.observe(viewLifecycleOwner) { ui.vehicleLabel.setText(it.label) }
        ui.skinList.columnCount = if (resources.configuration.screenWidthDp >= 600) 2 else 1
        val current = Skin.current(requireContext())
        for (skin in Skin.entries) {
            val context = ContextThemeWrapper(requireContext(), skin.theme)
            val item = ItemSkinBinding.inflate(layoutInflater.cloneInContext(context), ui.skinList, false)
            if (skin == Skin.NIGHT_GT) {
                monitor.vehicle.observe(viewLifecycleOwner) { item.skinArt.setImageResource(it.artwork) }
            }
            val selected = skin == current
            item.selectedMark.isVisible = selected
            item.root.isSelected = selected
            if (selected) {
                item.root.strokeColor = context.skinPrimary
                item.root.strokeWidth = (2 * resources.displayMetrics.density).toInt()
            }
            item.root.setOnClickListener {
                val host = requireActivity()
                dismiss()
                if (!selected) {
                    skin.save(host)
                    host.recreate()
                }
            }
            ui.skinList.addView(item.root)
        }
    }
}
