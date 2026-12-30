package com.example.racerstats.location

import com.example.racerstats.location.LocationManager.LocationData
import com.example.racerstats.location.LocationManager.Source

enum class GpsMode { PHONE, AUTO, DRAGY }

/** One stream feeds both consumers. Never replay a cached phone fix on a handover. */
internal class FixSelector(private var mode: GpsMode) {
    private var stream = 0L
    private var lastEmitted = Long.MIN_VALUE
    private var lastExternal: Long? = null
    var active: Source? = null
        private set

    fun receive(fix: LocationData, now: Long): LocationData? {
        expire(now)
        if (fix.timestamp <= lastEmitted || fix.timestamp > now + 100 || now - fix.timestamp > 3000 ||
            fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0 ||
            !fix.accuracy.isFinite() || fix.accuracy < 0f) return null
        when (fix.source) {
            Source.PHONE_GPS -> if (mode == GpsMode.DRAGY || active == Source.DRAGY_PRO) return null
            Source.DRAGY_PRO -> {
                if (mode == GpsMode.PHONE || fix.accuracy <= 0 || fix.accuracy > 20 ||
                    fix.speed !in 0f..120f || now - fix.timestamp >= SILENCE_MS) return null
                val previous = lastExternal
                if (previous != null && fix.timestamp <= previous) return null
                lastExternal = fix.timestamp
                // A solitary fix in a weak-signal area must not repeatedly break a phone lap.
                if (active != Source.DRAGY_PRO && (previous == null || fix.timestamp - previous > 500)) return null
            }
        }
        if (active != fix.source) stream++
        active = fix.source
        lastEmitted = fix.timestamp
        return fix.copy(stream = stream)
    }

    fun expire(now: Long) {
        when (active) {
            Source.DRAGY_PRO -> if (now - lastEmitted >= SILENCE_MS) disconnectDragy()
            Source.PHONE_GPS -> if (now - lastEmitted > 3000) active = null
            null -> Unit
        }
    }

    /** Editing standby GPS must leave an active external lap and its clock intact. */
    fun setFallback(enabled: Boolean) {
        if (mode == GpsMode.PHONE) return
        mode = if (enabled) GpsMode.AUTO else GpsMode.DRAGY
        if (!enabled && active == Source.PHONE_GPS) active = null
    }

    fun reset(next: GpsMode) {
        mode = next
        active = null
        lastExternal = null
    }

    fun disconnectDragy() {
        if (active == Source.DRAGY_PRO) active = null
        lastExternal = null
    }

    companion object { const val SILENCE_MS = 1_500L }
}
