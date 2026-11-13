package com.quantamspark.hearway.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.quantamspark.hearway.core.data.local.HazardDao
import com.quantamspark.hearway.core.model.HazardConfirmationEntity
import com.quantamspark.hearway.core.model.HazardEntity

@Database(entities = [HazardEntity::class, HazardConfirmationEntity::class], version = 4, exportSchema = false)
abstract class HearWayDatabase : RoomDatabase() {
    abstract fun hazardDao(): HazardDao

    companion object {
        @Volatile
        private var INSTANCE: HearWayDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hazard_confirmations` (
                        `hazardId` TEXT NOT NULL,
                        `deviceHash` TEXT NOT NULL,
                        `confirmedAtEpoch` INTEGER NOT NULL,
                        PRIMARY KEY(`hazardId`, `deviceHash`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_hazard_confirmations_hazardId_deviceHash` ON `hazard_confirmations` (`hazardId`, `deviceHash`)"
                )
            }
        }

        fun getDatabase(context: Context): HearWayDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    HearWayDatabase::class.java,
                    "hearway_corridor.db"
                )
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }

        fun getInstance(context: Context): HearWayDatabase = getDatabase(context)
    }
}
