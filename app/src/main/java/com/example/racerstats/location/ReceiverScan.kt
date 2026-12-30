package com.example.racerstats.location

import android.annotation.SuppressLint
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid

/** A short foreground lookup of the selected name and service after a failed direct reconnect. */
@SuppressLint("MissingPermission")
internal class ReceiverScan(
    private val scanner: BluetoothLeScanner,
    private val target: ReceiverIdentity,
    private val result: (String?) -> Unit
) : ScanCallback() {
    private var ended = false
    private val handler = Handler(Looper.getMainLooper())
    private val finish = Runnable { finish(target.uniqueAddress) }

    fun start() {
        val filter = ScanFilter.Builder().setDeviceName(target.distinctName)
            .setServiceUuid(ParcelUuid(DragyBle.SERVICE)).build()
        val config = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        try {
            scanner.startScan(listOf(filter), config, this)
            handler.postDelayed(finish, 4_000)
        } catch (_: RuntimeException) { finish(null) }
    }

    override fun onScanResult(callbackType: Int, result: ScanResult) {
        if (ended || !result.isConnectable) return
        val record = result.scanRecord ?: return
        target.see(result.device.address, record.deviceName, record.serviceUuids.orEmpty().any { it.uuid == DragyBle.SERVICE })
    }

    override fun onScanFailed(errorCode: Int) = finish(null)

    private fun finish(address: String?) {
        if (ended) return
        close()
        result(address)
    }

    fun close() {
        ended = true
        handler.removeCallbacks(finish)
        runCatching { scanner.stopScan(this) }
    }
}
