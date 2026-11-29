package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedShlokaEntity::class,
        CachedShlokaPreviewEntity::class,
        CachedAudioMetadataEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class GitaCacheDatabase : RoomDatabase() {

    abstract fun shlokaCacheDao(): ShlokaCacheDao
    abstract fun shlokaPreviewDao(): ShlokaPreviewDao
    abstract fun audioMetadataDao(): AudioMetadataDao

    companion object {
        private const val DATABASE_NAME = "gita_bodh_cache.db"

        @Volatile
        private var instance: GitaCacheDatabase? = null

        fun getInstance(context: Context): GitaCacheDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GitaCacheDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
