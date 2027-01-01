package com.example.racerstats.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleProfileTest {
    @Test fun ghibliUsesTheEightThousandDialEvenAfterAPeakAndRestoresItsMarkWhenCleared() {
        val high = Peaks(rpm = 8200.0)
        val custom = requireNotNull(VehicleProfile.fromInput(Engine.GHIBLI_330, "6750"))
        assertFalse(custom.atLimit(6500.0))
        assertTrue(custom.atLimit(6750.0))
        assertEquals(8, custom.scaleThousands(high))
        val restored = requireNotNull(VehicleProfile.fromInput(custom.engine, ""))
        assertEquals(6500, restored.limit)
        assertEquals(8, restored.scaleThousands(high))
        val legacy = requireNotNull(VehicleProfile.fromInput(custom.engine, "8600"))
        assertEquals(8600, legacy.limit)
        assertTrue(legacy.scaleThousands(Peaks()) >= 9)
    }

    @Test fun customMarksNeverReplaceFactoryDataOrTurnPeakHistoryIntoALimit() {
        val revved = Peaks(rpm = 10420.0)
        val generic = VehicleProfile()
        assertEquals(9, generic.scaleThousands(Peaks()))
        assertEquals(11, generic.scaleThousands(revved))
        assertFalse(generic.atLimit(10420.0))
        val other = requireNotNull(VehicleProfile.fromInput(Engine.GENERIC, "4400"))
        assertEquals(5, other.scaleThousands(Peaks()))
        assertTrue(other.atLimit(4400.0))
        assertEquals(11, other.scaleThousands(revved))
        val car = requireNotNull(VehicleProfile.fromInput(Engine.CARRERA_S_2, "7100"))
        assertEquals(8, car.scaleThousands(Peaks()))
        assertEquals(7500, car.engine.maxRpm)
        assertFalse(car.atLimit(7099.75))
        assertTrue(car.atLimit(7100.0))
        assertEquals(VehicleProfile(Engine.GHIBLI_330), VehicleProfile.fromInput(Engine.GHIBLI_330, ""))
        assertEquals(8, VehicleProfile(Engine.GHIBLI_330).scaleThousands(Peaks()))
        for (invalid in listOf("0", "-1", "3.2", "abc", "99999", "7501")) {
            assertNull(VehicleProfile.fromInput(Engine.CARRERA_S_1, invalid))
        }
    }

    @Test fun sameRpmHasDifferentMeaningForEachFactoryEngine() {
        val ghibli = VehicleProfile(Engine.GHIBLI_330)
        val early = VehicleProfile(Engine.CARRERA_S_1)
        val late = VehicleProfile(Engine.CARRERA_S_2)
        assertEquals(1750..4500, ghibli.engine.torqueBand)
        assertEquals(5000, ghibli.engine.peakPowerRpm)
        assertFalse(ghibli.inTorqueBand(5000.0))
        assertNull(ghibli.engine.maxRpm)
        assertNull(ghibli.redline)
        assertEquals(6500, ghibli.limit)
        assertFalse(ghibli.atLimit(6499.75))
        assertTrue(ghibli.atLimit(6500.0))
        assertFalse(ghibli.atLimit(null))
        assertEquals(2300..5000, early.engine.torqueBand)
        assertEquals(2200..6000, late.engine.torqueBand)
        assertFalse(early.inTorqueBand(5000.25))
        assertTrue(late.inTorqueBand(5000.25))
        for (car in listOf(early, late)) {
            assertTrue(car.inTorqueBand(5000.0))
            assertEquals(6500, car.engine.peakPowerRpm)
            assertFalse(car.atLimit(7499.75))
            assertTrue(car.atLimit(7500.0))
            assertFalse(car.atLimit(null))
            assertFalse(car.inTorqueBand(null))
        }
    }
}
