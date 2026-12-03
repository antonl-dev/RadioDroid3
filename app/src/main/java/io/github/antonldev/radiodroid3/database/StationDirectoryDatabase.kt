package io.github.antonldev.radiodroid3.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [DirectoryStationEntity::class], version = 1, exportSchema = false)
abstract class StationDirectoryDatabase : RoomDatabase() {
    abstract fun stationDirectoryDao(): StationDirectoryDao

    companion object {
        @Volatile
        private var INSTANCE: StationDirectoryDatabase? = null

        @JvmStatic
        fun getDatabase(context: Context): StationDirectoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StationDirectoryDatabase::class.java,
                    "station_directory_database"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
