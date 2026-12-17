package com.example.racerstats.maps

import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.segments
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions

/** Draw only recorded edges; pauses and rejected GPS jumps must stay disconnected. */
fun GoogleMap.addTrackPolylines(points: List<GpsPoint>, color: Int): List<Polyline> =
    points.segments().filter { it.size >= 2 }.map { segment ->
        addPolyline(PolylineOptions().addAll(segment.map { LatLng(it.latitude, it.longitude) })
            .color(color).width(8f))
    }
