package com.example.racerstats.track.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.racerstats.track.dao.TrackDao
import com.example.racerstats.track.model.Track
import com.example.racerstats.track.model.TrackLine
import com.example.racerstats.track.model.TrackPoint

@Database(
    entities = [Track::class, TrackPoint::class, TrackLine::class],
    version = 2,
    exportSchema = false
)
abstract class RacerStatsDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Old recordings have no pause markers. Preserve the original geometry and distances.
                db.execSQL("ALTER TABLE track_points ADD COLUMN startsNewSegment INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun open(context: Context, name: String = "racerstats.db"): RacerStatsDatabase =
            Room.databaseBuilder(context, RacerStatsDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
