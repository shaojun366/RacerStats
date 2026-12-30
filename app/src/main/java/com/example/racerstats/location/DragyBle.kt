package com.example.racerstats.location

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic as Characteristic
import android.bluetooth.BluetoothGattDescriptor as Descriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.UUID

private fun bluetoothId(short: String) = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")

/** One user-selected Dragy Pro, independent of the OBD transport. All callbacks use the main handler. */
@SuppressLint("MissingPermission") // Caller checks permissions. Revocation ends this connection.
@Suppress("DEPRECATION") // The older read/write overloads are required on API 26–32.
internal class DragyBle(
    private val sample: (LocationManager.LocationData) -> Unit,
    private val state: (DragyLink) -> Unit
) : BluetoothGattCallback() {
    private var connection: BluetoothGatt? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { fail(DragyLink.LOST) }
    private val decoder = DragyProtocol()
    private var streaming = false
    private var receivedAt = 0L
    private lateinit var control: Characteristic

    fun start(context: Context, device: BluetoothDevice) {
        connection = device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE,
            BluetoothDevice.PHY_LE_1M_MASK, handler)
        if (connection == null) fail(DragyLink.LOST) else handler.postDelayed(timeout, 15_000)
    }

    fun close() {
        handler.removeCallbacks(timeout)
        val gatt = connection ?: return
        connection = null
        runCatching { gatt.disconnect() }
        runCatching { gatt.close() }
    }

    private fun fail(reason: DragyLink) {
        close()
        state(reason)
    }

    private inline fun step(gatt: BluetoothGatt, status: Int, action: () -> Boolean) {
        if (connection !== gatt) return
        try {
            if (status != BluetoothGatt.GATT_SUCCESS || !action()) fail(DragyLink.LOST)
        } catch (_: SecurityException) {
            fail(DragyLink.PERMISSION)
        } catch (_: RuntimeException) {
            fail(DragyLink.LOST)
        }
    }

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) =
        step(gatt, status) { newState == BluetoothProfile.STATE_CONNECTED && gatt.discoverServices() }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = step(gatt, status) {
        val service = gatt.getService(SERVICE)
        val data = service?.getCharacteristic(DATA)
        val descriptor = data?.getDescriptor(CCCD)
        val command = service?.getCharacteristic(CONTROL)
        if (data == null || descriptor == null || command == null ||
            data.properties and Characteristic.PROPERTY_NOTIFY == 0 ||
            command.properties and Characteristic.PROPERTY_READ == 0 ||
            command.properties and (Characteristic.PROPERTY_WRITE or Characteristic.PROPERTY_WRITE_NO_RESPONSE) == 0
        ) {
            fail(DragyLink.INCOMPATIBLE)
            return@step true
        }
        control = command
        if (!gatt.setCharacteristicNotification(data, true)) return@step false
        val enable = Descriptor.ENABLE_NOTIFICATION_VALUE
        if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeDescriptor(descriptor, enable) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = enable
            gatt.writeDescriptor(descriptor)
        }
    }

    override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: Descriptor, status: Int) = step(gatt, status) {
        descriptor.uuid == CCCD && descriptor.characteristic.uuid == DATA && gatt.readCharacteristic(control)
    }

    @Deprecated("Android 12 and earlier")
    override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: Characteristic, status: Int) {
        onCharacteristicRead(gatt, characteristic, characteristic.value ?: byteArrayOf(), status)
    }

    override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: Characteristic, value: ByteArray, status: Int) =
        step(gatt, status) {
            if (characteristic.uuid != CONTROL || value.size < 2) return@step false
            // FD03 stream startup, as documented in docs/dragy-pro.md. No configuration or history writes.
            val a = value[0].toInt()
            val b = value[1].toInt()
            val start = byteArrayOf(value[0], value[1], (a xor b).toByte(), (a and b).toByte())
            val type = if (control.properties and Characteristic.PROPERTY_WRITE != 0)
                Characteristic.WRITE_TYPE_DEFAULT else Characteristic.WRITE_TYPE_NO_RESPONSE
            if (Build.VERSION.SDK_INT >= 33) {
                gatt.writeCharacteristic(control, start, type) == BluetoothStatusCodes.SUCCESS
            } else {
                control.writeType = type
                control.value = start
                gatt.writeCharacteristic(control)
            }
        }

    override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: Characteristic, status: Int) =
        step(gatt, status) { characteristic.uuid == CONTROL }

    @Deprecated("Android 12 and earlier")
    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: Characteristic) {
        onCharacteristicChanged(gatt, characteristic, characteristic.value ?: return)
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: Characteristic, value: ByteArray) {
        if (connection !== gatt || characteristic.uuid != DATA || value.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        if (!streaming) {
            streaming = true
            state(DragyLink.STREAMING)
        }
        if (now - receivedAt > 1000 || receivedAt == 0L) {
            handler.removeCallbacks(timeout)
            handler.postDelayed(timeout, 8000)
            receivedAt = now
        }
        decoder.receive(value, now).forEach(sample)
    }

    companion object {
        val SERVICE: UUID = bluetoothId("fd00")
        private val DATA = bluetoothId("fd02")
        private val CONTROL = bluetoothId("fd03")
        private val CCCD = bluetoothId("2902")
    }
}

enum class DragyLink { OFF, CONNECTING, STREAMING, LOST, PERMISSION, DISABLED, INCOMPATIBLE }
