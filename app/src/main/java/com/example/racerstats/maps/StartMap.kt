package com.example.racerstats.maps

import com.example.racerstats.track.model.GpsPoint
import java.util.Locale

/** AMap URI uses raw GPS longitude first. Share one marker only, never the track, its name or the current fix. */
internal fun startMarker(gate: Pair<GpsPoint, GpsPoint>?, first: GpsPoint?): String? {
    fun GpsPoint.valid() = latitude in -90.0..90.0 && longitude in -180.0..180.0
    val point = if (gate != null && gate.first.valid() && gate.second.valid()) {
        val (a, b) = gate
        val delta = (b.longitude - a.longitude + 540) % 360 - 180
        GpsPoint((a.latitude + b.latitude) / 2, (a.longitude + delta / 2 + 540) % 360 - 180)
    } else first?.takeIf { it.valid() } ?: return null
    val position = String.format(Locale.US, "%.7f,%.7f", point.longitude, point.latitude)
    return "https://uri.amap.com/marker?position=$position&name=START&coordinate=wgs84&src=redarc&callnative=1"
}
