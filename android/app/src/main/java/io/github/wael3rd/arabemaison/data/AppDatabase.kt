package io.github.wael3rd.arabemaison.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [PingEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun pingDao(): PingDao
}
