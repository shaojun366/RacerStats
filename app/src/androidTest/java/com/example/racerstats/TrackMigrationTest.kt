package com.example.racerstats

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.racerstats.track.TrackManager
import com.example.racerstats.track.TrackMatcher
import com.example.racerstats.track.db.RacerStatsDatabase
import com.example.racerstats.track.model.GpsPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TrackMigrationTest {
    @Test fun upgradesVersionOneInPlaceAndReopensSegmentedRoutes(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-${UUID.randomUUID()}.db"
        try {
            // The v1 schema is intentionally independent of the current Room entities.
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
                old.execSQL("""CREATE TABLE tracks (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL,
                    length REAL NOT NULL, similarity REAL NOT NULL, createdAt INTEGER NOT NULL)""")
                old.execSQL("""CREATE TABLE track_points (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    trackId TEXT NOT NULL, latitude REAL NOT NULL, longitude REAL NOT NULL,
                    altitude REAL NOT NULL, distance REAL NOT NULL, sequence INTEGER NOT NULL)""")
                old.execSQL("""CREATE TABLE track_lines (trackId TEXT NOT NULL PRIMARY KEY,
                    startPoint1Lat REAL NOT NULL, startPoint1Lon REAL NOT NULL,
                    startPoint2Lat REAL NOT NULL, startPoint2Lon REAL NOT NULL,
                    finishPoint1Lat REAL, finishPoint1Lon REAL, finishPoint2Lat REAL, finishPoint2Lon REAL)""")
                old.execSQL("INSERT INTO tracks VALUES ('old', 'Test course', 111, 0.95, 123)")
                old.execSQL("INSERT INTO track_points VALUES (1, 'old', 0, 0, 5, 0, 0), (2, 'old', 0, 0.001, 6, 111, 1)")
                old.execSQL("INSERT INTO track_lines VALUES ('old', 0, 0, 0.0001, 0, 0, 0.001, 0.0001, 0.001)")
                old.version = 1
            }
            val line = GpsPoint(0.0, 0.0) to GpsPoint(0.0001, 0.0)
            val split = listOf(line.first, GpsPoint(0.0, 0.0006),
                GpsPoint(0.0, 0.01, startsNewSegment = true), GpsPoint(0.0, 0.0106))
            val db = RacerStatsDatabase.open(context, name)
            try {
                val manager = TrackManager(db.trackDao(), TrackMatcher())
                val old = requireNotNull(manager.getTrackDetails("old"))
                assertEquals("Test course", old.track.name)
                assertEquals(123L, old.track.createdAt)
                assertEquals(listOf(GpsPoint(0.0, 0.0, 5.0), GpsPoint(0.0, 0.001, 6.0)), old.points)
                assertEquals(111f, db.trackDao().getTrackPoints("old").last().distance, 0f)
                assertEquals(line, old.startLine)
                assertEquals(GpsPoint(0.0, 0.001) to GpsPoint(0.0001, 0.001), old.finishLine)
                manager.saveTrack("Split", split, line)
            } finally { db.close() }
            val reopened = RacerStatsDatabase.open(context, name)
            try {
                val dao = reopened.trackDao()
                val saved = dao.getAllTracks().first().single { it.name == "Split" }
                assertEquals(split, TrackManager(dao, TrackMatcher()).getTrackDetails(saved.id)!!.points)
                assertEquals(133.43f, saved.length, 0.1f)
                assertNotNull(dao.getTrackById("old"))
            } finally { reopened.close() }
        } finally { context.deleteDatabase(name) }
    }
}
