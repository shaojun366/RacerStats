package com.example.racerstats.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleProfileTest {
    @Test fun keepsTheGhibliAsTheUpgradeDefaultAndRestoresBoth992Configurations() {
        assertEquals(VehicleProfile.GHIBLI, VehicleProfile.fromKey(null))
        assertEquals(VehicleProfile.GHIBLI, VehicleProfile.fromKey("unknown"))
        for (profile in VehicleProfile.entries) assertEquals(profile, VehicleProfile.fromKey(profile.key))
    }

    @Test fun pressureNeedsARealAmbientSampleOnlyForBoost() {
        val mapOnly = Readings(mapOf(Pid.MAP to 95.0))
        val withAmbient = Readings(mapOf(Pid.MAP to 154.0, Pid.BARO to 93.0))
        for (profile in listOf(VehicleProfile.GHIBLI, VehicleProfile.TURBO_992)) {
            assertNull(profile.pressure(mapOnly))
            assertEquals(0.61, profile.pressure(withAmbient))
        }
        assertEquals(95.0, VehicleProfile.NA_992.pressure(mapOnly))
        for (profile in VehicleProfile.entries) assertNull(profile.pressure(Readings()))
    }

    @Test fun scalesFitTheSelectedDashboard() {
        assertEquals(8, VehicleProfile.GHIBLI.scaleThousands)
        assertEquals(9, VehicleProfile.TURBO_992.scaleThousands)
        assertEquals(9, VehicleProfile.NA_992.scaleThousands)
    }
}
