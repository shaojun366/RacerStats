package com.example.racerstats.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.racerstats.R
import com.example.racerstats.SessionViewModel
import com.example.racerstats.location.label
import androidx.core.view.isVisible
import android.content.res.Configuration
import com.example.racerstats.appearance.openAppearance
import com.example.racerstats.databinding.DialogObdConnectionBinding
import com.example.racerstats.databinding.DialogObdWifiBinding
import com.example.racerstats.databinding.FragmentObdBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class ObdFragment : Fragment(R.layout.fragment_obd) {
    private val model: ObdViewModel by activityViewModels()
    private val timing: SessionViewModel by activityViewModels()
    private var dialog: AlertDialog? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (view != null) {
            if (it) pairedDevices() else showPermissionHelp()
        }
    }

    private val blePermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (view != null) {
            if (grants.isNotEmpty() && grants.values.all { it }) searchBle()
            else showPermissionHelp(if (Build.VERSION.SDK_INT < 31) R.string.obd_ble_legacy else R.string.obd_err_permission)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = FragmentObdBinding.bind(view)
        ui.setupMetrics()
        ui.cluster.obdSettings.isVisible = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        timing.location.receiver.observe(viewLifecycleOwner) { state ->
            ui.cluster.obdGps.isVisible = state.running
            ui.cluster.obdGps.text = state.label()
        }
        ui.cluster.obdSettings.setOnClickListener { requireActivity().openAppearance() }
        ui.actions.obdConnect.setOnClickListener {
            if (model.state.value.isConnectedOrConnecting) model.stop() else chooseAdapter()
        }
        ui.actions.obdDemo.setOnClickListener {
            if (model.state.value.phase == Phase.DEMO) model.stop() else model.demo()
        }
        ui.cluster.obdInfo.setOnClickListener { showDetails() }
        ui.metrics.obdBatteryInfo.setOnClickListener { openBatteryGuide() }
        val openVehicle = View.OnClickListener {
            if (!childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag("vehicle") == null) {
                VehicleDialog().showNow(childFragmentManager, "vehicle")
            }
        }
        ui.cluster.vehicleEntry.setOnClickListener(openVehicle)
        ui.cluster.tach.setOnClickListener(openVehicle)
        ui.metrics.obdVoltage.root.apply {
            isFocusable = true
            setOnClickListener {
                if (!childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag("runs") == null) {
                    RunDialog().showNow(childFragmentManager, "runs")
                }
            }
        }
        ui.cluster.resetPeaks.setOnClickListener { model.resetPeaks() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { ui.render(it) }
            }
        }
    }

    private fun chooseAdapter() {
        val choices = DialogObdConnectionBinding.inflate(layoutInflater)
        val horizontal = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val prompt = MaterialAlertDialogBuilder(requireContext())
            .setView(choices.root)
            .setNeutralButton(R.string.obd_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
            .setNegativeButton(R.string.cancel, null).show()
        if (horizontal || resources.configuration.screenWidthDp < 360) {
            prompt.window?.setLayout((resources.displayMetrics.widthPixels * 0.96).toInt(),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog = prompt
        choices.classic.setOnClickListener {
            prompt.dismiss()
            pairedDevices()
        }
        choices.ble.setOnClickListener {
            prompt.dismiss()
            searchBle()
        }
        choices.wifi.setOnClickListener {
            prompt.dismiss()
            showWifi()
        }
    }

    @SuppressLint("MissingPermission") // Explicit API 31+ check. Older devices use the manifest grant.
    private fun pairedDevices() {
        val ctx = requireContext()
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        val builder = MaterialAlertDialogBuilder(ctx).setTitle(R.string.obd_paired)
            .setNegativeButton(R.string.cancel, null)
        if (adapter == null) {
            dialog = builder.setMessage(R.string.obd_no_bluetooth).show()
            return
        }
        try {
            val devices = if (adapter.isEnabled) adapter.bondedDevices.orEmpty()
                .filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
                .sortedWith(compareBy<BluetoothDevice> {
                    val name = it.name.orEmpty()
                    when {
                        name.contains("konnwei", true) -> 0
                        name.contains("obd", true) || name.contains("elm327", true) -> 1
                        else -> 2
                    }
                }.thenBy { it.name }) else emptyList()
            builder.setNeutralButton(R.string.obd_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
            if (devices.isEmpty()) {
                builder.setMessage(R.string.obd_pair_first)
            } else {
                val names = devices.map {
                    (it.name ?: getString(R.string.obd_unknown)) + "   ·   " + it.address.takeLast(5)
                }
                builder.setItems(names.toTypedArray()) { _, i ->
                    val device = devices[i]
                    model.connect { classicLink(device) }
                }
            }
            dialog = builder.show()
        } catch (_: SecurityException) {
            showPermissionHelp()
        }
    }

    private fun searchBle() {
        val ctx = requireContext()
        val permissions = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (permissions.any { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }) {
            blePermission.launch(permissions)
            return
        }
        if (Build.VERSION.SDK_INT < 31 && ctx.getSystemService(LocationManager::class.java)
                ?.isProviderEnabled(LocationManager.GPS_PROVIDER) == false
        ) {
            dialog = MaterialAlertDialogBuilder(ctx).setMessage(R.string.obd_ble_legacy)
                .setPositiveButton(R.string.obd_settings_location) { _, _ ->
                    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
                .setNegativeButton(R.string.cancel, null).show()
            return
        }
        val app = ctx.applicationContext
        dialog = showBlePicker(ctx) { device, _ -> model.connect { AndroidBleLink(app, device) } }
    }

    private fun showPermissionHelp(message: Int = R.string.obd_err_permission) {
        dialog = MaterialAlertDialogBuilder(requireContext())
            .setMessage(message)
            .setPositiveButton(R.string.obd_app_settings) { _, _ ->
                val uri = Uri.fromParts("package", requireContext().packageName, null)
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun showWifi() {
        val fields = DialogObdWifiBinding.inflate(layoutInflater)
        fields.obdIp.setText(R.string.obd_default_ip)
        fields.obdPort.setText(R.string.obd_default_port)
        val prompt = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.obd_wifi_title)
            .setView(fields.root)
            .setNeutralButton(R.string.obd_wifi_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            }
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.obd_connect, null).show()
        dialog = prompt
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val address = wifiAddress(fields.obdIp.text.toString(), fields.obdPort.text.toString())
            val manager = requireContext().applicationContext.getSystemService(ConnectivityManager::class.java)
            if (address == null || manager == null) {
                fields.obdAddressError.visibility = View.VISIBLE
            } else {
                prompt.dismiss()
                model.connect { wifiLink(manager, address) }
            }
        }
    }

    private fun showDetails() {
        val state = model.state.value
        val info = buildString {
            if (state.supported.isNotEmpty()) {
                val labels = mapOf(
                    Pid.SPEED to R.string.obd_speed, Pid.RPM to R.string.obd_rpm,
                    Pid.MAP to R.string.obd_map, Pid.BARO to R.string.obd_baro,
                    (if (Pid.RELATIVE_THROTTLE in state.supported) {
                        Pid.RELATIVE_THROTTLE to R.string.obd_relative_throttle
                    } else {
                        Pid.THROTTLE to R.string.obd_throttle
                    }),
                    Pid.LOAD to R.string.obd_load, Pid.ADVANCE to R.string.obd_advance,
                    Pid.MAF to R.string.obd_flow, Pid.COOLANT to R.string.obd_coolant,
                    Pid.OIL to R.string.obd_oil, Pid.INTAKE to R.string.obd_intake,
                    Pid.VOLTAGE to R.string.obd_voltage_source
                )
                for ((pid, title) in labels) {
                    val value = state.readings.values[pid]
                    val message = when {
                        pid !in state.supported -> getString(R.string.obd_unsupported)
                        value == null -> getString(R.string.obd_no_reading)
                        pid == Pid.MAP || pid == Pid.BARO -> value.toInt().toString() + " kPa"
                        else -> continue
                    }
                    appendLine(getString(title) + "  ·  " + message)
                }
                appendLine()
            }
            append(getString(R.string.obd_details_text))
        }
        dialog = MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.obd_details)
            .setMessage(info).setPositiveButton(R.string.close, null).show()
    }

    override fun onStop() {
        dialog?.dismiss()
        super.onStop()
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        super.onDestroyView()
    }
}
