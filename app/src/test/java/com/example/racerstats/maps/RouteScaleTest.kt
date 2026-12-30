package com.example.racerstats.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteScaleTest {
    @Test fun keepsTheScaleInsideTheFreeSpaceUsingRoundMetricDistances() {
        val pixelsPerDegree = 111_194.92664455873
        for ((available, expected) in listOf(1.1 to 1, 3.6 to 2, 7.2 to 5, 14.9 to 10,
            37.1 to 20, 65.0 to 50, 116.0 to 100, 5105.0 to 5000)) {
            val bar = routeScale(pixelsPerDegree, available.toFloat())!!
            assertEquals(expected, bar.metres)
            assertTrue(bar.pixels <= available)
            assertEquals(expected.toFloat(), bar.pixels, 0.002f)
        }
        val zoomed = routeScale(pixelsPerDegree * 3, 75f)!!
        assertEquals(20, zoomed.metres)
        assertEquals(60f, zoomed.pixels, 0.01f)
    }

    @Test fun noScaleForInvalidOrUnmeasurableExtents() {
        assertNull(routeScale(0.0, 80f))
        assertNull(routeScale(Double.NaN, 80f))
        assertNull(routeScale(1e12, 60f))
        assertNull(routeScale(10.0, -5f))
    }
}
