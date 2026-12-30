package com.example.racerstats.location

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.racerstats.R
import com.example.racerstats.SessionViewModel
import com.example.racerstats.appearance.Skin
import com.example.racerstats.appearance.installCommandGrid
import com.example.racerstats.databinding.DialogReceiverBinding
import com.example.racerstats.obd.Dashboard
import com.example.racerstats.obd.ObdViewModel
import com.example.racerstats.obd.Phase
import com.example.racerstats.obd.Pid
import com.example.racerstats.obd.showBlePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

internal fun FragmentActivity.openReceiver() {
    val manager = supportFragmentManager
    if (!manager.isStateSaved && manager.findFragmentByTag("gps") == null) ReceiverDialog().showNow(manager, "gps")
}

internal fun ReceiverState.label(): String = when {
    !running -> if (mode == GpsMode.PHONE) "手机 GPS · 点击设置定位" else "Dragy Pro · 点击连接"
    source == LocationManager.Source.DRAGY_PRO -> "Dragy Pro · 已定位"
    source == LocationManager.Source.PHONE_GPS -> if (mode == GpsMode.AUTO) "手机 GPS · 回退中" else "手机 GPS · 已定位"
    phoneError && mode != GpsMode.DRAGY -> "手机 GPS 不可用"
    mode == GpsMode.DRAGY -> when (link) {
        DragyLink.CONNECTING -> "Dragy Pro · 连接中"
        DragyLink.STREAMING -> "Dragy Pro · 等待定位"
        else -> "Dragy Pro · 未连接"
    }
    mode == GpsMode.AUTO -> "等待定位 · 允许手机回退"
    else -> "手机 GPS · 等待定位"
}

internal fun Dashboard.summary(): String = when (phase) {
    Phase.LIVE -> {
        val rpm = readings.values[Pid.RPM]?.roundToInt()?.toString() ?: "--"
        val speed = readings.values[Pid.SPEED]?.roundToInt()?.toString() ?: "--"
        "OBD  ·  $rpm RPM   /   $speed km/h"
    }
    Phase.CONNECTING -> "OBD  ·  连接中"
    Phase.SEARCHING -> "OBD  ·  等待读数"
    Phase.ERROR -> "OBD  ·  连接中断"
    Phase.DEMO -> "OBD  ·  演示数据"
    Phase.IDLE -> "OBD  ·  未连接"
}

class ReceiverDialog : DialogFragment(R.layout.dialog_receiver) {
    private val session: SessionViewModel by activityViewModels()
    private val instruments: ObdViewModel by activityViewModels()
    private val permissions = PermissionManager(this)
    private var popup: AlertDialog? = null
    private var scanning = false
    private val nearby = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (view != null) {
            if (hasNearbyPermissions()) findDevice() else explain(R.string.receiver_nearby_help)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scanning = savedInstanceState?.getBoolean("scanning") ?: false
        setStyle(STYLE_NO_TITLE, Skin.current(requireContext()).theme)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("scanning", scanning)
        super.onSaveInstanceState(outState)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = DialogReceiverBinding.bind(view)
        view.installCommandGrid()
        val location = session.location
        ui.receiverBar.setNavigationOnClickListener { dismiss() }
        ui.fallback.isChecked = location.allowFallback
        ui.fallback.setOnCheckedChangeListener { _, enabled -> location.setFallback(enabled) }
        ui.usePhone.setOnClickListener { request(phone = true) }
        ui.findDragy.setOnClickListener { request(scan = true) }
        ui.useSaved.setOnClickListener { request() }
        ui.stopLocation.setOnClickListener { session.disableGps() }
        ui.forgetDragy.setOnClickListener { location.select(GpsMode.PHONE, null) }

        location.receiver.observe(viewLifecycleOwner) { state ->
            ui.currentReceiver.text = if (state.running) state.label() else "尚未启动定位"
            ui.dragyState.text = when (state.link) {
                DragyLink.OFF -> if (state.hasDevice) "Dragy Pro · 已保存" else "Dragy Pro · 未连接"
                DragyLink.CONNECTING -> "正在连接 Dragy Pro…"
                DragyLink.STREAMING -> if (state.source == LocationManager.Source.DRAGY_PRO)
                    "正在使用外接接收器" else "Dragy 已连接 · 等待有效定位"
                DragyLink.LOST -> "Dragy 连接中断 · 正在重试"
                DragyLink.DISABLED -> "蓝牙未开启 · 开启后自动重试"
                DragyLink.PERMISSION -> "缺少附近设备权限 · 请重新连接"
                DragyLink.INCOMPATIBLE -> "设备不兼容 · 请核对 Dragy Pro 型号"
            }
            val locked = session.isSessionActive || location.inUseByRecorder
            ui.stopLocation.isVisible = state.running
            ui.stopLocation.isEnabled = !locked
            ui.stopLocation.setText(if (locked) R.string.receiver_in_use else R.string.receiver_stop)
            ui.useSaved.isVisible = state.hasDevice && (!state.running || state.link != DragyLink.STREAMING)
            ui.useSaved.text = getString(R.string.receiver_reconnect, location.rememberedDevice.orEmpty())
            ui.forgetDragy.isVisible = state.hasDevice
        }
        location.gnssData.observe(viewLifecycleOwner) { stats ->
            val hz = if (stats.updateRate > 0f) String.format(Locale.US, "%.1f", stats.updateRate) else "--"
            val acc = if (stats.accuracy > 0f) String.format(Locale.US, "±%.1f", stats.accuracy) else "--"
            val sats = stats.satsUsed.takeIf { it > 0 }?.toString() ?: "--"
            ui.fixQuality.text = getString(R.string.receiver_quality, hz, sats, acc)
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                instruments.state.collect { ui.vehicleState.text = it.summary() }
            }
        }
    }

    private fun request(phone: Boolean = false, scan: Boolean = false) {
        permissions.checkAndRequestPermissions { granted ->
            if (view == null) return@checkAndRequestPermissions
            scanning = scan
            when {
                !granted -> explain(R.string.receiver_location_help)
                phone -> start(GpsMode.PHONE)
                hasNearbyPermissions() -> findDevice()
                else -> nearby.launch(neededPermissions())
            }
        }
    }

    private fun neededPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT < 31 -> emptyArray()
        scanning -> arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        else -> arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun hasNearbyPermissions() = neededPermissions().all {
        ContextCompat.checkSelfPermission(requireContext(), it) == PackageManager.PERMISSION_GRANTED
    }

    private fun findDevice() {
        fun preferred() = if (session.location.allowFallback) GpsMode.AUTO else GpsMode.DRAGY
        if (scanning) {
            popup = showBlePicker(requireContext(), dragy = true) { device, name ->
                if (view != null) start(preferred(), device.address, name)
            }
        } else start(preferred())
    }

    private fun start(mode: GpsMode, address: String? = null, name: String? = null) {
        try {
            if (address != null) session.location.select(mode, address, name) else session.location.select(mode)
            session.enableGps()
        } catch (_: RuntimeException) {
            explain(R.string.receiver_location_help)
        }
    }

    private fun explain(message: Int) {
        popup = MaterialAlertDialogBuilder(requireContext()).setMessage(message)
            .setPositiveButton(R.string.obd_app_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().packageName, null)))
            }.setNegativeButton(R.string.cancel, null).show()
    }

    override fun onStop() {
        popup?.dismiss()
        popup = null
        super.onStop()
    }
}
