package com.example.racerstats.location

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class DragyProtocolTest {
    private fun frame(
        tow: Int = 1000, flags: Int = 1, satellites: Int = 13, accuracy: Int = 1480,
        latitude: Int = 312345678, speed: Int = 25000, fix: Int = 3
    ): ByteArray {
        val packet = ByteBuffer.allocate(100).order(ByteOrder.LITTLE_ENDIAN)
        packet.put(byteArrayOf(0xb5.toByte(), 0x62, 1, 7, 92, 0)).putInt(tow)
        packet.put(26, fix.toByte()).put(27, flags.toByte()).put(29, satellites.toByte())
        packet.putInt(30, -1213456789).putInt(34, latitude).putInt(42, 7520)
        packet.putInt(46, accuracy).putInt(66, speed).putInt(70, 12345678)
        var a = 0
        var b = 0
        for (i in 2 until 98) {
            a += packet.get(i).toInt()
            b += a
        }
        packet.put(98, a.toByte()).put(99, b.toByte())
        return packet.array()
    }

    @Test fun rejectsBadDataAndRecoversFromTruncationWithoutRestarting() {
        val bad = frame().also { it[43] = 42 }
        val frames = listOf(bad, frame(1100, flags = 0), frame(1200, satellites = 0),
            frame(1300, accuracy = 0), frame(1400, latitude = 910000000), frame(1500, speed = -20),
            frame(1600, fix = 1), frame(1700).copyOf(36), frame(1800), frame(1800), frame(1799), frame(1840))
        val decoder = DragyProtocol()
        assertEquals(listOf(7000L, 7040L), frames.flatMap { decoder.receive(it, 7000) }.map { it.timestamp })
    }

    @Test fun handlesTheGpsWeekBoundary() {
        val decoder = DragyProtocol()
        val samples = decoder.receive(frame(604799960) + frame(0), 20_000)
        assertEquals(40L, samples.last().timestamp - samples.first().timestamp)
    }

    @Test fun acceptsOnlyCompleteNavigationFramesAndUsesReceiverSpacing() {
        val decoder = DragyProtocol()
        val bytes = byteArrayOf(0, 1, -75) + frame() + frame(1040) + frame(1080)
        val fixes = bytes.toList().chunked(18).flatMap { decoder.receive(it.toByteArray(), 5000L) }
        assertEquals(3, fixes.size)
        assertEquals(listOf(5000L, 5040L, 5080L), fixes.map { it.timestamp })
        val first = fixes.first()
        assertEquals(LocationManager.Source.DRAGY_PRO, first.source)
        assertEquals(31.2345678, first.latitude, 1e-7)
        assertEquals(-121.3456789, first.longitude, 1e-7)
        assertEquals(25f, first.speed, 0.001f)
        assertEquals(1.48f, first.accuracy, 0.001f)
        assertEquals(7.52, first.altitude, 0.001)
        assertEquals(123.45678f, first.bearing, 0.001f)
        assertEquals(13, first.satellites)
    }
}
