package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RouteEntity::class,
        UserEntity::class,
        GreenZoneCacheEntity::class,
        LocationPointEntity::class,
        StayEntity::class,
        DailyReportEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(RouteConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun routeDao(): RouteDao
    abstract fun userDao(): UserDao
    abstract fun greenZoneDao(): GreenZoneDao
    abstract fun locationPointDao(): LocationPointDao
    abstract fun stayDao(): StayDao
    abstract fun dailyReportDao(): DailyReportDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        @Volatile
        private var INSTANCE_APP_CONTEXT: Context? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE routes ADD COLUMN journeyId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE routes ADD COLUMN journeyTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE routes ADD COLUMN originLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE routes ADD COLUMN destinationLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE routes ADD COLUMN segmentUuid TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS location_points (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        speedKmh REAL NOT NULL,
                        accuracyMeters REAL NOT NULL,
                        altitude REAL NOT NULL,
                        provider TEXT NOT NULL,
                        dateKey TEXT NOT NULL,
                        segmentUuid TEXT NOT NULL,
                        isProcessed INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_location_points_timestamp ON location_points(timestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_location_points_dateKey ON location_points(dateKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_location_points_isProcessed ON location_points(isProcessed)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stays (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        stayUuid TEXT NOT NULL,
                        label TEXT NOT NULL,
                        category TEXT NOT NULL,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        startTime INTEGER NOT NULL,
                        endTime INTEGER NOT NULL,
                        durationSeconds INTEGER NOT NULL,
                        dateKey TEXT NOT NULL,
                        isActive INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stays_dateKey ON stays(dateKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stays_startTime ON stays(startTime)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_stays_stayUuid ON stays(stayUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_reports (
                        dateKey TEXT NOT NULL PRIMARY KEY,
                        generatedAtMs INTEGER NOT NULL,
                        lastUpdatedAtMs INTEGER NOT NULL,
                        walkingMinutes INTEGER NOT NULL,
                        runningMinutes INTEGER NOT NULL,
                        cyclingMinutes INTEGER NOT NULL,
                        drivingMinutes INTEGER NOT NULL,
                        transitMinutes INTEGER NOT NULL,
                        stayMinutes INTEGER NOT NULL,
                        tripCount INTEGER NOT NULL,
                        totalDistanceMeters INTEGER NOT NULL,
                        summaryText TEXT NOT NULL,
                        journeysJson TEXT NOT NULL,
                        staysJson TEXT NOT NULL,
                        notified INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && INSTANCE_APP_CONTEXT === appCtx) {
                return existing
            }
            return synchronized(this) {
                val cur = INSTANCE
                if (cur != null && INSTANCE_APP_CONTEXT === appCtx) {
                    cur
                } else {
                    val instance = Room.databaseBuilder(
                        appCtx,
                        AppDatabase::class.java,
                        "road_guide_database"
                    )
                        .addMigrations(MIGRATION_3_4)
                        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                        .build()
                    INSTANCE = instance
                    INSTANCE_APP_CONTEXT = appCtx
                    instance
                }
            }
        }
    }
}
