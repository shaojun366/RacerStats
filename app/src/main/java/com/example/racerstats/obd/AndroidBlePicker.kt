package com.example.racerstats.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
import com.example.racerstats.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** A bounded, foreground-only scan. Nothing is selected or connected automatically. */
@SuppressLint("MissingPermission") // Called after the API-specific check in ObdFragment.
internal fun showBlePicker(context: Context, select: (BluetoothDevice) -> Unit): AlertDialog {
    val builder = MaterialAlertDialogBuilder(context)
        .setNeutralButton(R.string.obd_settings) { _, _ ->
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        .setNegativeButton(R.string.cancel, null)
    val scanner = try {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
    } catch (_: SecurityException) {
        return builder.setMessage(R.string.obd_err_permission).show()
    } ?: return builder.setMessage(R.string.obd_ble_enable).show()
    val devices = mutableListOf<BluetoothDevice>()
    val names = ArrayAdapter<String>(context, android.R.layout.simple_list_item_1)
    val dialog = builder.setTitle(R.string.obd_ble_scan).setAdapter(names) { _, index ->
        select(devices[index])
    }.show()
    val handler = Handler(Looper.getMainLooper())
    val callback = object : ScanCallback() {
        var stopped = false

        fun stop() {
            if (stopped) return
            stopped = true
            handler.removeCallbacksAndMessages(null)
            runCatching { scanner.stopScan(this) }
        }

        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (stopped || result.device in devices || !result.isConnectable) return
            val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull()
                ?: context.getString(R.string.obd_unknown)
            devices += result.device
            names.add(name + "   ·   " + result.device.address.takeLast(5))
        }

        override fun onScanFailed(errorCode: Int) {
            if (stopped) return
            stop()
            dialog.setTitle(R.string.obd_ble_failed)
        }
    }
    dialog.setOnDismissListener { callback.stop() }
    try {
        scanner.startScan(callback)
        handler.postDelayed({
            callback.stop()
            dialog.setTitle(if (devices.isEmpty()) R.string.obd_ble_empty else R.string.obd_ble_select)
        }, 10_000)
    } catch (_: SecurityException) {
        callback.stop()
        dialog.setTitle(R.string.obd_err_permission)
    } catch (_: IllegalStateException) {
        callback.stop()
        dialog.setTitle(R.string.obd_ble_enable)
    }
    return dialog
}
