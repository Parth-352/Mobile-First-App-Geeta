package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity storing complete Bhagavad Gita shloka content locally so previously opened
 * or bundled shlokas open instantaneously without network latency.
 */
@Entity(
    tableName = "cached_shlokas",
    indices = [
        Index(value = ["chapter", "verse"], unique = true),
        Index(value = ["chapter"])
    ]
)
data class CachedShlokaEntity(
    @PrimaryKey val id: String,
    val chapter: Int,
    val verse: Int,
    val chapterNameMarathi: String,
    val themeTagMarathi: String,
    val sanskritDevanagari: String,
    val transliteration: String,
    val marathiMeaning: String,
    val wordMeaningsJson: String,
    val keyTeachingsJson: String,
    val seekhStoryTitle: String,
    val seekhStorySetup: String,
    val seekhStoryTurningPoint: String,
    val seekhStoryMoralLesson: String,
    val realLifeExamplesJson: String,
    val generatedByAi: Boolean,
    val cachedAtMs: Long = System.currentTimeMillis(),
    val lastAccessedAtMs: Long = System.currentTimeMillis()
)

/**
 * Lightweight chapter verse preview cached in Room so the full chapter checklist
 * renders authentic Sanskrit opening lines and Marathi theme tags instantly.
 */
@Entity(
    tableName = "cached_shloka_previews",
    indices = [
        Index(value = ["chapter", "verse"], unique = true),
        Index(value = ["chapter"])
    ]
)
data class CachedShlokaPreviewEntity(
    @PrimaryKey val id: String,
    val chapter: Int,
    val verse: Int,
    val sanskritFirstLine: String,
    val themeTagMarathi: String,
    val cachedAtMs: Long = System.currentTimeMillis()
)

/**
 * Room entity indexing locally cached narration audio files along with exact duration,
 * sample rate, persona, stage, and file path so audio playback starts immediately even on
 * slow or offline connections.
 */
@Entity(
    tableName = "cached_audio_metadata",
    indices = [
        Index(value = ["shlokaId"]),
        Index(value = ["shlokaId", "stage", "voicePersona"]),
        Index(value = ["lastPlayedAtMs"])
    ]
)
data class CachedAudioMetadataEntity(
    @PrimaryKey val cacheKey: String,
    val shlokaId: String,
    val chapter: Int,
    val verse: Int,
    val stage: String,
    val voicePersona: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val durationMs: Int,
    val sampleRateHz: Int,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastPlayedAtMs: Long = System.currentTimeMillis()
)
