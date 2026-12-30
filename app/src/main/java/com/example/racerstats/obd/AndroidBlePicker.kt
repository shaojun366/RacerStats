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
import com.example.racerstats.location.DragyBle
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** A bounded, foreground-only scan. Nothing is selected or connected automatically. */
@SuppressLint("MissingPermission") // Callers request the API-specific scan and connect permissions.
internal fun showBlePicker(context: Context, dragy: Boolean = false, select: (BluetoothDevice, String?) -> Unit): AlertDialog {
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
    val advertisedNames = mutableListOf<String?>()
    val names = ArrayAdapter<String>(context, android.R.layout.simple_list_item_1)
    val dialog = builder.setTitle(if (dragy) R.string.dragy_scan else R.string.obd_ble_scan).setAdapter(names) { _, index ->
        select(devices[index], advertisedNames[index])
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
            val isReceiver = result.scanRecord?.serviceUuids.orEmpty().any { it.uuid == DragyBle.SERVICE } ||
                name.contains("dragy", ignoreCase = true) || name.startsWith("DRG", ignoreCase = true)
            if (isReceiver != dragy) return
            devices += result.device
            advertisedNames += result.scanRecord?.deviceName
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
            dialog.setTitle(when {
                dragy && devices.isEmpty() -> R.string.dragy_empty
                dragy -> R.string.dragy_select
                devices.isEmpty() -> R.string.obd_ble_empty
                else -> R.string.obd_ble_select
            })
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
