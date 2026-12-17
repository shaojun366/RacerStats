package com.example.racerstats.track

import com.example.racerstats.timing.isValidGate
import com.example.racerstats.track.dao.TrackDao
import com.example.racerstats.track.model.GpsPoint
import com.example.racerstats.track.model.Track
import com.example.racerstats.track.model.TrackDetails
import com.example.racerstats.track.model.TrackLine
import com.example.racerstats.track.model.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackManager @Inject constructor(
    private val trackDao: TrackDao,
    private val trackMatcher: TrackMatcher
) {
    fun getAllTracks(): Flow<List<Track>> = trackDao.getAllTracks()

    suspend fun saveTrack(
        name: String,
        points: List<GpsPoint>,
        startLine: Pair<GpsPoint, GpsPoint>,
        finishLine: Pair<GpsPoint, GpsPoint>? = null,
        tolerance: Double = TrackMatcher.THRESHOLD_STREET_CIRCUIT
    ): String? = withContext(Dispatchers.Default) {
        require(name.isNotBlank()) { "请输入赛道名称" }
        require(points.size >= 2) { "请先录制赛道轨迹" }
        require(points.all { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 &&
            it.altitude.isFinite() }) { "轨迹包含无效坐标" }
        // Measure the recorded path first. Simplification only reduces the geometry we store.
        val distances = DoubleArray(points.size)
        for (index in 1 until points.size) {
            val step = if (points[index].startsNewSegment) 0.0
                else trackMatcher.calculateDistance(points[index - 1], points[index])
            distances[index] = distances[index - 1] + step
        }
        val length = distances.last().toFloat()
        require(length >= 100f) { "赛道至少需要 100 米，当前为 ${length.toInt()} 米" }
        val retained = trackMatcher.simplifiedIndices(points)
        val existing = findMatchingTrack(retained.map(points::get), tolerance)
        val track = existing?.copy(name = name.trim(), length = length)
            ?: Track(name = name.trim(), length = length)
        val stored = retained.mapIndexed { sequence, index ->
            val point = points[index]
            TrackPoint(trackId = track.id, latitude = point.latitude, longitude = point.longitude,
                altitude = point.altitude, distance = distances[index].toFloat(), sequence = sequence,
                startsNewSegment = point.startsNewSegment)
        }
        trackDao.saveTrackWithDetails(track, stored, buildLine(track.id, startLine, finishLine))
        existing?.id
    }

    private suspend fun findMatchingTrack(points: List<GpsPoint>, tolerance: Double): Track? {
        // Point comparisons cannot distinguish a gap from a driven edge.
        if (points.hasGaps()) return null
        // Room's observable Flow never completes. Take one snapshot before comparing.
        for (track in trackDao.getAllTracks().first()) {
            val reference = loadPoints(track.id)
            if (reference.hasGaps()) continue
            if (trackMatcher.calculateSimilarity(points, reference, tolerance) >= track.similarity) return track
        }
        return null
    }

    private fun List<GpsPoint>.hasGaps() = (1 until size).any { this[it].startsNewSegment }

    private suspend fun loadPoints(id: String) = trackDao.getTrackPoints(id).map {
        GpsPoint(it.latitude, it.longitude, it.altitude, it.startsNewSegment)
    }

    private fun buildLine(id: String, start: Pair<GpsPoint, GpsPoint>, finish: Pair<GpsPoint, GpsPoint>?): TrackLine {
        require(isValidGate(start) && (finish == null || isValidGate(finish))) { "起终点线长度需要在 2 到 500 米之间" }
        return TrackLine(
            trackId = id, startPoint1Lat = start.first.latitude, startPoint1Lon = start.first.longitude,
            startPoint2Lat = start.second.latitude, startPoint2Lon = start.second.longitude,
            finishPoint1Lat = finish?.first?.latitude, finishPoint1Lon = finish?.first?.longitude,
            finishPoint2Lat = finish?.second?.latitude, finishPoint2Lon = finish?.second?.longitude
        )
    }

    suspend fun deleteTrack(trackId: String) {
        trackDao.getTrackById(trackId)?.let { trackDao.deleteTrackWithDetails(it) }
    }

    suspend fun getTrackDetails(trackId: String): TrackDetails? = withContext(Dispatchers.IO) {
        val track = trackDao.getTrackById(trackId) ?: return@withContext null
        val points = loadPoints(trackId)
        val line = trackDao.getTrackLine(trackId)
        val start = line?.let { GpsPoint(it.startPoint1Lat, it.startPoint1Lon) to GpsPoint(it.startPoint2Lat, it.startPoint2Lon) }
        val finish = if (line?.finishPoint1Lat != null && line.finishPoint1Lon != null &&
            line.finishPoint2Lat != null && line.finishPoint2Lon != null) {
            GpsPoint(line.finishPoint1Lat, line.finishPoint1Lon) to GpsPoint(line.finishPoint2Lat, line.finishPoint2Lon)
        } else null
        TrackDetails(track, points, start, finish, bestLapTimeMillis = null)
    }

    suspend fun updateTrack(
        trackId: String, name: String, startLine: Pair<GpsPoint, GpsPoint>, finishLine: Pair<GpsPoint, GpsPoint>?
    ) {
        require(name.isNotBlank()) { "请输入赛道名称" }
        trackDao.updateTrackWithLine(trackId, name.trim(), buildLine(trackId, startLine, finishLine))
    }
}
