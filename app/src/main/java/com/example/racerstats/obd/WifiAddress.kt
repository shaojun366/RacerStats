package com.example.racerstats.obd

import java.net.InetAddress
import java.net.InetSocketAddress

/** Direct adapter connections only. Never send commands to a hostname or a public IP. */
internal fun wifiAddress(ip: String, port: String): InetSocketAddress? {
    val number = port.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    val octets = ip.trim().split('.')
    if (octets.size != 4) return null
    val bytes = ByteArray(4) { i ->
        val part = octets[i]
        if (part.length !in 1..3 || part.any { it !in '0'..'9' }) return null
        (part.toInt().takeIf { it in 0..255 } ?: return null).toByte()
    }
    val address = InetAddress.getByAddress(bytes)
    if (!address.isSiteLocalAddress) return null
    return InetSocketAddress(address, number)
}
