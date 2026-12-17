package com.example.racerstats.track.model

/**
 * Continuous recording segments in their original order. A marked point begins the
 * next segment; there is no edge from the preceding point to it. The first point
 * always starts a segment, regardless of its flag. Original point metadata is kept.
 */
fun List<GpsPoint>.segments(): List<List<GpsPoint>> {
    if (isEmpty()) return emptyList()
    val result = mutableListOf<List<GpsPoint>>()
    var start = 0
    for (index in 1 until size) {
        if (this[index].startsNewSegment) {
            result.add(subList(start, index))
            start = index
        }
    }
    result.add(subList(start, size))
    return result
}
