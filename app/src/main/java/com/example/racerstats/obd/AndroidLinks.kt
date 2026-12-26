package com.example.racerstats.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.RequiresPermission
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

private val serialPort = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

@SuppressLint("InlinedApi") // Permission annotation only. Pre-S devices use the manifest grant.
@RequiresPermission(value = Manifest.permission.BLUETOOTH_CONNECT, conditional = true)
internal fun classicLink(device: BluetoothDevice): ElmLink {
    val socket = device.createRfcommSocketToServiceRecord(serialPort)
    return StreamLink(socket) {
        socket.connect()
        ElmStreams(socket.inputStream, socket.outputStream)
    }
}

@Suppress("DEPRECATION") // One snapshot on explicit connect. No network monitoring or background scans.
internal fun wifiLink(manager: ConnectivityManager, address: InetSocketAddress): ElmLink {
    val socket = Socket()
    return StreamLink(socket) {
        // A local-only hotspot may leave mobile data as Android's default route.
        val network = manager.allNetworks.firstOrNull {
            manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: throw ElmFailure(Issue.NO_WIFI)
        network.bindSocket(socket)
        socket.connect(address, 8_000)
        socket.tcpNoDelay = true
        ElmStreams(socket.getInputStream(), socket.getOutputStream())
    }
}
