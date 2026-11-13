package com.quantamspark.hearway.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [HazardEntity::class],
    version = 2,
    exportSchema = false
)
abstract class HearWayDatabase : RoomDatabase() {

    abstract fun hazardDao(): HazardDao

    companion object {
        @Volatile
        private var INSTANCE: HearWayDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE corridor_hazards ADD COLUMN imu_jolt_count INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE corridor_hazards ADD COLUMN ghost_brake_count INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun getInstance(context: Context): HearWayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HearWayDatabase::class.java,
                    "hearway_corridor_cache.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
