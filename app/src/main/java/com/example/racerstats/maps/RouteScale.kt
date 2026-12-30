package com.example.racerstats.maps

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

internal data class RouteScale(val metres: Int, val pixels: Float)

/** The north-up projection scales longitude by cos(latitude) before computing its pixels per degree. */
internal fun routeScale(pixelsPerDegree: Double, availablePixels: Float): RouteScale? {
    if (!pixelsPerDegree.isFinite() || pixelsPerDegree <= 0 || availablePixels <= 0) return null
    val pixelsPerMetre = pixelsPerDegree / (Math.toRadians(1.0) * 6_371_000)
    val limit = availablePixels / pixelsPerMetre
    if (!limit.isFinite() || limit < 1.0 || limit > Int.MAX_VALUE) return null
    val step = 10.0.pow(floor(log10(limit))).toInt()
    val metres = when {
        limit >= 5.0 * step -> 5 * step
        limit >= 2.0 * step -> 2 * step
        else -> step
    }
    return RouteScale(metres, (metres * pixelsPerMetre).toFloat())
}
