package com.restroomfinder.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [LocationDraftEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RestroomDatabase : RoomDatabase() {
    abstract fun locationDraftDao(): LocationDraftDao
}
