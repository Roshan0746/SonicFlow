package com.minimalpulse.music.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.minimalpulse.music.data.local.dao.MusicDao
import com.minimalpulse.music.data.local.entity.RecentSearchEntity
import com.minimalpulse.music.data.local.entity.TrackEntity

@Database(
    entities = [TrackEntity::class, RecentSearchEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
}
