package com.example.racerstats.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstrumentsTest {
    @Test fun peaksHoldAcrossGapsButDoNotMixUnitsOrSessions() {
        val start = Peaks().include(Readings(mapOf(
            Pid.RPM to 9000.0, Pid.SPEED to 126.0, Pid.MAP to 181.0, Pid.BARO to 96.0
        )))
        val next = start.include(Readings(mapOf(Pid.RPM to 7200.0, Pid.MAP to 193.0))).include(Readings())
        assertEquals(9000.0, next.rpm)
        assertEquals(126.0, next.speed)
        assertEquals(0.85, next.boostBar)
        assertEquals(193.0, next.manifoldKpa)
        assertEquals(9, next.scaleThousands)
        assertEquals(11, next.include(Readings(mapOf(Pid.RPM to 10325.0))).scaleThousands)
        val fresh = Peaks().include(Readings(mapOf(Pid.SPEED to 0.0)))
        assertEquals(0.0, fresh.speed)
        assertNull(fresh.rpm)
        assertNull(fresh.boostBar)
    }

    @Test fun onePressureDialUsesOnlyMeasuredDataAndNeverConfusesBarWithKpa() {
        assertNull(Readings().pressure)
        assertNull(Readings(mapOf(Pid.BARO to 98.0)).pressure)
        assertEquals(Pressure.Manifold(121.0), Readings(mapOf(Pid.MAP to 121.0)).pressure)
        assertEquals(Pressure.Manifold(121.0), Readings(mapOf(Pid.MAP to 121.0, Pid.BARO to 0.0)).pressure)
        assertEquals(Pressure.Boost(0.25), Readings(mapOf(Pid.MAP to 121.0, Pid.BARO to 96.0)).pressure)
        assertEquals(Pressure.Boost(-0.52), Readings(mapOf(Pid.MAP to 44.0, Pid.BARO to 96.0)).pressure)
    }

    @Test fun standardPerformanceSensorsRespectUnitsAndResponseLength() {
        assertEquals(80.0, Pid.LOAD.decode("41 04 CC"))
        assertEquals(0.0, Pid.LOAD.decode("410400"))
        assertEquals(-8.0, Pid.ADVANCE.decode("410E70"))
        assertEquals(17.5, Pid.ADVANCE.decode("7E8 03 41 0E A3 00 00 00 00"))
        assertEquals(123.45, Pid.MAF.decode("41 10 30 39"))
        assertEquals(655.35, Pid.MAF.decode("4110FFFF"))
        assertNull(Pid.MAF.decode("411030"))
        assertNull(Pid.ADVANCE.decode("NO DATA"))
        assertNull(Pid.LOAD.decode("41 11 FF"))
    }
}
