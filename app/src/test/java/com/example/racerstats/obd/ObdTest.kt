package com.example.racerstats.obd

import org.junit.Assert.assertEquals
import org.junit.Test

class ObdTest {
    @Test fun decodesRpmFromEchoedSearchReply() {
        val reply = "010C\rSEARCHING...\r\n41 0C 1A F8\r>"
        assertEquals(1726.0, Pid.RPM.decode(reply))
    }

    @Test fun handlesSingleFrameCanAndRejectsWrongPidAndDamagedPayloads() {
        assertEquals(1726.0, Pid.RPM.decode("7E8 04 41 0C 1A F8\r>"))
        assertEquals(1726.0, Pid.RPM.decode("18 DA F1 10 04 41 0c 1a f8"))
        assertEquals(1726.0, Pid.RPM.decode("410c1af8"))
        for (bad in listOf("NO DATA", "7F 01 12", "41 0D 20", "41 0C 1A", "410C-012", "410c12ff00", "7E8 03 41 0C 1A F8")) {
            assertEquals(null, Pid.RPM.decode(bad))
        }
    }

    @Test fun acceptsPaddedSingleFrameCanOnlyWhenThePciLengthMatches() {
        // 9000 rpm, plus the padding some CAN adapters leave on after the payload.
        assertEquals(9000.0, Pid.RPM.decode("7E8 04 41 0C 8C A0 00 00 00"))
        assertEquals(9000.0, Pid.RPM.decode("18 DA F1 10 04 41 0C 8C A0 AA AA AA"))
        assertEquals(setOf(12), supportedCodes(0, "7E8 06 41 00 00 10 00 00 55"))
        for (frame in listOf("7E8 03 41 0C 8C A0 00 00 00", "7E8 04 41 0C 8C A0 00",
            "41 0C 8C A0 00 00 00", "7E8 04 41 0C 8C A0 00 00 ??")) {
            assertEquals(null, Pid.RPM.decode(frame))
        }
    }

    @Test fun standardCurrentDataInDashboardUnits() {
        assertEquals(0.0, Pid.SPEED.decode("41 0D 00"))
        assertEquals(100.0, Pid.SPEED.decode("410D64"))
        assertEquals(90.0, Pid.COOLANT.decode("41 05 82"))
        assertEquals(-12.0, Pid.INTAKE.decode("41 0F 1C"))
        assertEquals(101.0, Pid.OIL.decode("41 5c 8d"))
        assertEquals(13.75, Pid.VOLTAGE.decode("41 42 35 B6"))
        assertEquals(60.0, Pid.THROTTLE.decode("41 11 99"))
        assertEquals(166.0, Pid.MAP.decode("41 0B A6"))
        assertEquals(96.0, Pid.BARO.decode("41 33 60"))
    }

    @Test fun mergesSupportMasksAndFollowsOnlyAdvertisedPages() {
        val mask = "0100\rSEARCHING...410000180001\r41 00 08 00 80 00\r>"
        assertEquals(setOf(5, 12, 13, 17, 32), supportedCodes(0, mask))
        assertEquals(setOf(51, 64), supportedCodes(32, "41 20 00 00 20 01"))
        assertEquals(setOf(66, 92), supportedCodes(64, "414040000010"))
        assertEquals(null, supportedCodes(0, "UNABLE TO CONNECT"))
        assertEquals(emptySet<Int>(), supportedCodes(0, "410000000000"))
    }

    @Test fun boostUsesMeasuredPressureAndClearsOnMissingOrStaleData() {
        val samples = Samples()
        samples.record(Pid.MAP, 166.0, 10)
        assertEquals(null, samples.snapshot(10).boostBar)
        samples.record(Pid.BARO, 96.0, 20)
        assertEquals(0.70, samples.snapshot(20).boostBar)
        samples.record(Pid.MAP, 36.0, 30)
        assertEquals(-0.60, samples.snapshot(30).boostBar)
        samples.record(Pid.MAP, null, 40)
        assertEquals(null, samples.snapshot(40).boostBar)
        samples.record(Pid.MAP, 95.0, 50)
        assertEquals(null, samples.snapshot(5_000).boostBar)
        samples.record(Pid.MAP, 95.0, 30_000)
        assertEquals(null, samples.snapshot(30_000).boostBar)
    }
}
