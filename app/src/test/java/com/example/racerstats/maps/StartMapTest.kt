package com.example.racerstats.maps

import com.example.racerstats.track.model.GpsPoint
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class StartMapTest {
    @Test fun handlesMissingEndpointsInvalidCoordinatesAndTheDateLine() {
        val bad = GpsPoint(Double.NaN, 130.0)
        assertNull(startMarker(bad to bad, null))
        assertNull(startMarker(null, GpsPoint(2.0, 192.0)))
        assertTrue(startMarker(null, GpsPoint(-5.0, 12.0))!!.contains("12.0000000,-5.0000000"))
        assertTrue(startMarker(GpsPoint(1.0, 179.9999) to GpsPoint(1.0, -179.9999), null)!!
            .contains("-180.0000000,1.0000000"))
    }

    @Test fun onlyTheGateMidpointIsSentAsRawGpsLongitudeThenLatitude() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val start = GpsPoint(30.011, 120.001) to GpsPoint(30.013, 120.005)
            val target = startMarker(start, GpsPoint(43.0, 11.0))!!
            assertTrue(target.startsWith("https://uri.amap.com/marker?position=120.0030000,30.0120000&"))
            assertTrue(target.contains("coordinate=wgs84"))
            assertFalse(target.contains("43.0"))
        } finally { Locale.setDefault(previous) }
    }
}
