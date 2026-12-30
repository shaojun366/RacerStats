package com.example.racerstats.location

import com.example.racerstats.location.LocationManager.LocationData
import com.example.racerstats.location.LocationManager.Source
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** FD02 uses fragmented UBX NAV-PVT (u-blox M10, class 01, message 07).
 * A single decoder and monotonic clock anchor belong to one GATT connection.
 */
internal class DragyProtocol {
    private val packet = ByteArray(100)
    private val fields = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
    private var used = 0
    private var previousTow: Long? = null
    private var previousTime = 0L

    fun receive(bytes: ByteArray, receivedAt: Long): List<LocationData> = buildList {
        for (byte in bytes) {
            packet[used++] = byte
            if (used == packet.size) {
                if (validChecksum()) {
                    decode(receivedAt)?.let { add(it) }
                    used = 0
                } else discardOne()
            }
            // Resync one byte at a time, including a partial next frame inside a corrupt one.
            while (used > 0 && !matchesHeader()) discardOne()
        }
    }

    private fun matchesHeader(): Boolean {
        for (i in 0 until minOf(used, HEADER.size)) if (packet[i] != HEADER[i]) return false
        return true
    }

    private fun discardOne() {
        packet.copyInto(packet, 0, 1, used)
        used--
    }

    private fun validChecksum(): Boolean {
        var a = 0
        var b = 0
        for (i in 2 until 98) {
            a = (a + packet[i]) and 255
            b = (b + a) and 255
        }
        return packet[98] == a.toByte() && packet[99] == b.toByte()
    }

    private fun decode(now: Long): LocationData? {
        val tow = fields.getInt(6).toLong()
        val fix = packet[26].toInt()
        val satellites = packet[29].toInt() and 255
        val lon = fields.getInt(30) / 1e7
        val lat = fields.getInt(34) / 1e7
        val accuracy = fields.getInt(46) / 1000f
        val speed = fields.getInt(66) / 1000f
        if (tow !in 0 until WEEK || fix !in 2..4 || satellites == 0 ||
            packet[27].toInt() and 1 == 0 || packet[84].toInt() and 1 != 0 ||
            lon !in -180.0..180.0 || lat !in -90.0..90.0 || accuracy <= 0 || speed !in 0f..120f
        ) return null

        // iTOW is GPS time of week, never an Android elapsedRealtime timestamp.
        val timestamp = previousTow?.let { last ->
            val delta = (tow - last + WEEK) % WEEK
            if (delta == 0L || delta > WEEK / 2) return null
            val estimated = previousTime + delta
            if (estimated > now + 100 || now - estimated > 1000) now else estimated
        } ?: now
        if (previousTow != null && timestamp <= previousTime) return null
        previousTime = timestamp
        previousTow = tow
        return LocationData(timestamp, lat, lon, speed, accuracy, fields.getInt(42) / 1000.0,
            fields.getInt(70) / 1e5f, Source.DRAGY_PRO, satellites)
    }

    private companion object {
        const val WEEK = 604_800_000L
        val HEADER = byteArrayOf(0xb5.toByte(), 0x62, 1, 7, 92, 0)
    }
}
