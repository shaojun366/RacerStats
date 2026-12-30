package com.example.racerstats.location

import com.example.racerstats.location.LocationManager.LocationData
import com.example.racerstats.location.LocationManager.Source
import org.junit.Assert.*
import org.junit.Test

class FixSelectorTest {
    private fun phone(time: Long) = LocationData(time, 31.0, 120.0, 10f, 5f, 12.0, 0f, Source.PHONE_GPS)
    private fun dragy(time: Long) = phone(time).copy(source = Source.DRAGY_PRO, satellites = 14)
    private fun FixSelector.accept(fix: LocationData) = receive(fix, fix.timestamp)

    @Test fun exclusiveModesNeverMixFixesOrReplayOldSamples() {
        val local = FixSelector(GpsMode.PHONE)
        assertNull(local.accept(dragy(1000)))
        assertNull(local.accept(dragy(1040)))
        assertNotNull(local.accept(phone(1200)))
        assertNull(local.accept(phone(1100)))
        assertNull(local.receive(phone(1500), 5500))
        val external = FixSelector(GpsMode.DRAGY)
        assertNull(external.accept(phone(1000)))
        assertNull(external.accept(dragy(1200)))
        val original = external.accept(dragy(1240))!!
        external.disconnectDragy()
        assertNull(external.active)
        assertNull(external.accept(phone(1300)))
        assertNull(external.accept(dragy(1340)))
        assertNotEquals(original.stream, external.accept(dragy(1380))!!.stream)
        external.expire(2900)
        assertNull(external.active)
        assertNull(external.accept(phone(3000)))
    }

    @Test fun lossAllowsNextFreshPhoneFixImmediatelyButNotACachedOne() {
        val router = FixSelector(GpsMode.AUTO)
        router.accept(dragy(1000))
        router.accept(dragy(1040))
        router.disconnectDragy()
        assertNull(router.receive(phone(990), 1050))
        assertEquals(Source.PHONE_GPS, router.accept(phone(1060))?.source)
    }

    @Test fun editingFallbackDoesNotBreakAHealthyDragyStream() {
        val router = FixSelector(GpsMode.AUTO)
        router.accept(dragy(1000))
        val first = router.accept(dragy(1040))!!
        router.setFallback(false)
        assertEquals(Source.DRAGY_PRO, router.active)
        assertEquals(first.stream, router.accept(dragy(1080))?.stream)
        router.setFallback(true)
        assertEquals(first.stream, router.accept(dragy(1120))?.stream)
        router.disconnectDragy()
        val second = router.accept(phone(1200))!!
        router.setFallback(false)
        assertNull(router.active)
        assertNull(router.accept(phone(2200)))
        router.setFallback(true)
        assertNotEquals(second.stream, router.accept(phone(3200))!!.stream)
    }

    @Test fun preferDragyKeepsPhoneUntilStableThenFallsBackOnSilence() {
        val router = FixSelector(GpsMode.AUTO)
        assertEquals(Source.PHONE_GPS, router.accept(phone(1000))?.source)
        assertNull(router.accept(dragy(2000)))
        assertNotNull(router.accept(phone(2010)))
        val first = router.accept(dragy(2040))!!
        assertEquals(Source.DRAGY_PRO, first.source)
        assertNull(router.accept(phone(2100)))
        assertNull(router.accept(dragy(3200).copy(accuracy = 30f)))
        val phone = router.accept(phone(3600))!!
        assertNotEquals(first.stream, phone.stream)
        assertNull(router.accept(dragy(4000)))
        assertEquals(Source.DRAGY_PRO, router.accept(dragy(4040))?.source)
    }
}
