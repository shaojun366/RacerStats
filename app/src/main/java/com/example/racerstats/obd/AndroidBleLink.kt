package com.example.racerstats.obd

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
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.channels.Channel

private fun bluetoothId(short: String): UUID =
    UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")

private data class Uart(val service: UUID, val notify: UUID, val write: UUID)

// Only address known serial profiles. Never try writing to arbitrary GATT characteristics.
private val profiles = listOf(
    Uart(bluetoothId("fff0"), bluetoothId("fff1"), bluetoothId("fff2")),
    Uart(bluetoothId("ffe0"), bluetoothId("ffe1"), bluetoothId("ffe1")),
    Uart(
        UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e"),
        UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e"),
        UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    )
)

@SuppressLint("MissingPermission") // The picker checks CONNECT before use. monitor handles revocation.
@Suppress("DEPRECATION") // API 26–32 require the older callbacks and write overloads.
internal class AndroidBleLink(
    private val context: Context,
    private val device: BluetoothDevice
) : BluetoothGattCallback(), ElmLink {
    private enum class Event { CONNECTED, SERVICES, SUBSCRIBED, WRITTEN }
    private val events = Channel<Event>(4)
    private val packets = Channel<ByteArray>(64)
    @Volatile private var gatt: BluetoothGatt? = null
    private lateinit var tx: Characteristic
    private lateinit var rx: Characteristic

    override suspend fun open() {
        val connection = device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE)
            ?: throw IOException("GATT unavailable")
        gatt = connection
        await(Event.CONNECTED)
        if (!connection.discoverServices()) throw IOException("Discovery failed")
        await(Event.SERVICES)
        val serial = profiles.firstNotNullOfOrNull { profile ->
            val service = connection.getService(profile.service) ?: return@firstNotNullOfOrNull null
            val notify = service.getCharacteristic(profile.notify) ?: return@firstNotNullOfOrNull null
            val write = service.getCharacteristic(profile.write) ?: return@firstNotNullOfOrNull null
            if (notify.properties and Characteristic.PROPERTY_NOTIFY == 0 ||
                write.properties and (Characteristic.PROPERTY_WRITE or Characteristic.PROPERTY_WRITE_NO_RESPONSE) == 0
            ) return@firstNotNullOfOrNull null
            notify to write
        } ?: throw ElmFailure(Issue.BLE_PROFILE)
        rx = serial.first
        tx = serial.second
        val descriptor = rx.getDescriptor(bluetoothId("2902")) ?: throw ElmFailure(Issue.BLE_PROFILE)
        if (!connection.setCharacteristicNotification(rx, true)) throw IOException("Notifications disabled")
        val enable = Descriptor.ENABLE_NOTIFICATION_VALUE
        val started = if (Build.VERSION.SDK_INT >= 33) {
            connection.writeDescriptor(descriptor, enable) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = enable
            connection.writeDescriptor(descriptor)
        }
        if (!started) throw IOException("Subscription failed")
        await(Event.SUBSCRIBED)
    }

    override suspend fun request(command: String): String {
        val connection = gatt ?: throw IOException("BLE disconnected")
        val type = if (tx.properties and Characteristic.PROPERTY_WRITE != 0)
            Characteristic.WRITE_TYPE_DEFAULT else Characteristic.WRITE_TYPE_NO_RESPONSE
        val bytes = "$command\r".toByteArray(Charsets.US_ASCII)
        val started = if (Build.VERSION.SDK_INT >= 33) {
            connection.writeCharacteristic(tx, bytes, type) == BluetoothStatusCodes.SUCCESS
        } else {
            tx.writeType = type
            tx.value = bytes
            connection.writeCharacteristic(tx)
        }
        if (!started) throw IOException("BLE write failed")
        await(Event.WRITTEN)
        val reply = ElmPrompt()
        while (true) reply.append(packets.receive())?.let { return it }
    }

    private suspend fun await(expected: Event) {
        if (events.receive() != expected) throw IOException("Unexpected GATT event")
    }

    private fun signal(event: Event, status: Int) {
        if (status != BluetoothGatt.GATT_SUCCESS || !events.trySend(event).isSuccess) fail()
    }

    private fun fail() {
        val cause = IOException("BLE connection lost")
        events.close(cause)
        packets.close(cause)
    }

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (newState == BluetoothProfile.STATE_CONNECTED) signal(Event.CONNECTED, status)
        else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) fail()
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = signal(Event.SERVICES, status)

    override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: Descriptor, status: Int) =
        signal(Event.SUBSCRIBED, status)

    override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: Characteristic, status: Int) =
        signal(Event.WRITTEN, status)

    @Deprecated("Used on Android 12 and below")
    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: Characteristic) {
        characteristic.value?.let { onCharacteristicChanged(gatt, characteristic, it.copyOf()) }
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: Characteristic, value: ByteArray) {
        if (::rx.isInitialized && characteristic.uuid == rx.uuid && !packets.trySend(value).isSuccess) fail()
    }

    override fun close() {
        val connection = gatt ?: return
        gatt = null
        fail()
        try {
            connection.disconnect()
        } finally {
            connection.close()
        }
    }
}
