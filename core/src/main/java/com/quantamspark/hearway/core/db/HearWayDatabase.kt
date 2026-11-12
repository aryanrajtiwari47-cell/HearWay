package com.quantamspark.hearway.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.quantamspark.hearway.core.model.HazardEntity
import com.quantamspark.hearway.core.data.local.HazardDao

@Database(entities = [HazardEntity::class], version = 3, exportSchema = false)
abstract class HearWayDatabase : RoomDatabase() {
    abstract fun hazardDao(): HazardDao

    companion object {
        @Volatile
        private var INSTANCE: HearWayDatabase? = null

        fun getDatabase(context: Context): HearWayDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    HearWayDatabase::class.java,
                    "hearway_corridor.db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }

        fun getInstance(context: Context): HearWayDatabase = getDatabase(context)
    }
}
