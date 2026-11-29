package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ShlokaCacheDao {
    @Query("SELECT * FROM cached_shlokas ORDER BY chapter ASC, verse ASC")
    fun observeAllShlokas(): Flow<List<CachedShlokaEntity>>

    @Query("SELECT * FROM cached_shlokas WHERE chapter = :chapter ORDER BY verse ASC")
    fun observeShlokasByChapter(chapter: Int): Flow<List<CachedShlokaEntity>>

    @Query("SELECT * FROM cached_shlokas WHERE id = :id LIMIT 1")
    suspend fun getShlokaById(id: String): CachedShlokaEntity?

    @Query("SELECT * FROM cached_shlokas WHERE chapter = :chapter AND verse = :verse LIMIT 1")
    suspend fun getShloka(chapter: Int, verse: Int): CachedShlokaEntity?

    @Query("SELECT COUNT(*) FROM cached_shlokas")
    suspend fun getCachedShlokaCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShloka(entity: CachedShlokaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShlokas(entities: List<CachedShlokaEntity>)

    @Query("UPDATE cached_shlokas SET lastAccessedAtMs = :timestampMs WHERE id = :id")
    suspend fun touchLastAccessed(id: String, timestampMs: Long)

    @Query("DELETE FROM cached_shlokas")
    suspend fun clearAllShlokas()
}

@Dao
interface ShlokaPreviewDao {
    @Query("SELECT * FROM cached_shloka_previews ORDER BY chapter ASC, verse ASC")
    fun observeAllPreviews(): Flow<List<CachedShlokaPreviewEntity>>

    @Query("SELECT * FROM cached_shloka_previews WHERE chapter = :chapter ORDER BY verse ASC")
    fun observeChapterPreviews(chapter: Int): Flow<List<CachedShlokaPreviewEntity>>

    @Query("SELECT * FROM cached_shloka_previews WHERE chapter = :chapter ORDER BY verse ASC")
    suspend fun getChapterPreviews(chapter: Int): List<CachedShlokaPreviewEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreview(entity: CachedShlokaPreviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreviews(entities: List<CachedShlokaPreviewEntity>)

    @Query("DELETE FROM cached_shloka_previews")
    suspend fun clearAllPreviews()
}

@Dao
interface AudioMetadataDao {
    @Query("SELECT * FROM cached_audio_metadata ORDER BY lastPlayedAtMs DESC")
    fun observeAllAudioMetadata(): Flow<List<CachedAudioMetadataEntity>>

    @Query("SELECT * FROM cached_audio_metadata WHERE shlokaId = :shlokaId")
    fun observeAudioForShloka(shlokaId: String): Flow<List<CachedAudioMetadataEntity>>

    @Query("SELECT * FROM cached_audio_metadata WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getAudioMetadata(cacheKey: String): CachedAudioMetadataEntity?

    @Query("SELECT * FROM cached_audio_metadata")
    suspend fun getAllAudioMetadataOnce(): List<CachedAudioMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAudioMetadata(entity: CachedAudioMetadataEntity)

    @Query("UPDATE cached_audio_metadata SET lastPlayedAtMs = :timestampMs WHERE cacheKey = :cacheKey")
    suspend fun touchLastPlayed(cacheKey: String, timestampMs: Long)

    @Query("DELETE FROM cached_audio_metadata WHERE cacheKey = :cacheKey")
    suspend fun deleteAudioMetadata(cacheKey: String)

    @Query("DELETE FROM cached_audio_metadata")
    suspend fun clearAllAudioMetadata()
}
