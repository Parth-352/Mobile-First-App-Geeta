package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.Locale

private val Context.gitaDataStore: DataStore<Preferences> by preferencesDataStore(name = "gita_bodh_prefs")

data class UserAudioPreferences(
    val ambientMusicEnabled: Boolean = true,
    val ambientMusicStyle: AmbientMusicStyle = AmbientMusicStyle.FLUTE_AND_SITAR,
    val ambientVolume: Float = 0.20f,
    val voicePersona: GitaVoicePersona = GitaVoicePersona.VINDEMIATRIX,
    val autoAdvanceStages: Boolean = true,
    val darkSandhyaTheme: Boolean = false,
    val bonusQaCredits: Int = 3,
    val completedSinceLastInterstitial: Int = 0,
    val streakDays: Int = 0,
    val lastSadhanaDate: String = "",
    val completedShlokaIds: Set<String> = emptySet(),
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 7,
    val reminderMinute: Int = 0,
    val lastPlayedChapter: Int = 2,
    val lastPlayedVerse: Int = 47,
    val lastPlayedStageName: String = NarrationStage.SANSKRIT.name,
    val lastPlayedPositionMs: Int = 0,
    val lastPlayedDurationMs: Int = 0,
    val hasListeningHistory: Boolean = false,
    val initialPermissionsPrompted: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val hostedAudioBaseUrl: String = "",
    val freeVoiceOnlyMode: Boolean = false
) {
    val isTodaySadhanaDone: Boolean
        get() = lastSadhanaDate == SadhanaDateHelper.todayIsoDate()

    val effectiveStreakDays: Int
        get() {
            if (streakDays <= 0 || lastSadhanaDate.isBlank()) return 0
            val today = SadhanaDateHelper.todayIsoDate()
            val yesterday = SadhanaDateHelper.yesterdayIsoDate()
            return if (lastSadhanaDate == today || lastSadhanaDate == yesterday) streakDays else 0
        }

    val lastPlayedStage: NarrationStage
        get() = NarrationStage.entries.firstOrNull {
            it.name == lastPlayedStageName && it != NarrationStage.IDLE
        } ?: NarrationStage.SANSKRIT

    val lastPlayedProgressFraction: Float
        get() = if (lastPlayedDurationMs > 0) {
            (lastPlayedPositionMs.toFloat() / lastPlayedDurationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val lastPlayedShortRef: String
        get() = "$lastPlayedChapter.$lastPlayedVerse"
}

object SadhanaDateHelper {
    fun todayIsoDate(): String = formatCalendar(Calendar.getInstance())

    fun yesterdayIsoDate(): String = formatCalendar(
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    )

    private fun formatCalendar(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val AMBIENT_ENABLED = booleanPreferencesKey("ambient_enabled")
        val AMBIENT_STYLE = stringPreferencesKey("ambient_style")
        val AMBIENT_VOLUME = floatPreferencesKey("ambient_volume")
        val VOICE_PERSONA = stringPreferencesKey("voice_persona")
        val AUTO_ADVANCE = booleanPreferencesKey("auto_advance")
        val DARK_SANDHYA = booleanPreferencesKey("dark_sandhya")
        val BONUS_QA_CREDITS = intPreferencesKey("bonus_qa_credits")
        val COMPLETED_SINCE_AD = intPreferencesKey("completed_since_ad")
        val STREAK_DAYS = intPreferencesKey("sadhana_streak_days")
        val LAST_SADHANA_DATE = stringPreferencesKey("last_sadhana_date")
        val COMPLETED_SHLOKA_IDS = stringSetPreferencesKey("completed_shloka_ids")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val LAST_PLAYED_CHAPTER = intPreferencesKey("last_played_chapter")
        val LAST_PLAYED_VERSE = intPreferencesKey("last_played_verse")
        val LAST_PLAYED_STAGE = stringPreferencesKey("last_played_stage")
        val LAST_PLAYED_POS_MS = intPreferencesKey("last_played_pos_ms")
        val LAST_PLAYED_DUR_MS = intPreferencesKey("last_played_dur_ms")
        val HAS_LISTENING_HISTORY = booleanPreferencesKey("has_listening_history")
        val INITIAL_PERMISSIONS_PROMPTED = booleanPreferencesKey("initial_permissions_prompted")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val HOSTED_AUDIO_BASE_URL = stringPreferencesKey("hosted_audio_base_url")
        val FREE_VOICE_ONLY_MODE = booleanPreferencesKey("free_voice_only_mode")
    }

    val preferencesFlow: Flow<UserAudioPreferences> = context.gitaDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            UserAudioPreferences(
                ambientMusicEnabled = prefs[Keys.AMBIENT_ENABLED] ?: true,
                ambientMusicStyle = AmbientMusicStyle.fromNameSafe(prefs[Keys.AMBIENT_STYLE]),
                ambientVolume = prefs[Keys.AMBIENT_VOLUME] ?: 0.20f,
                voicePersona = GitaVoicePersona.fromNameSafe(prefs[Keys.VOICE_PERSONA]),
                autoAdvanceStages = prefs[Keys.AUTO_ADVANCE] ?: true,
                darkSandhyaTheme = prefs[Keys.DARK_SANDHYA] ?: false,
                bonusQaCredits = prefs[Keys.BONUS_QA_CREDITS] ?: 3,
                completedSinceLastInterstitial = prefs[Keys.COMPLETED_SINCE_AD] ?: 0,
                streakDays = prefs[Keys.STREAK_DAYS] ?: 0,
                lastSadhanaDate = prefs[Keys.LAST_SADHANA_DATE] ?: "",
                completedShlokaIds = prefs[Keys.COMPLETED_SHLOKA_IDS] ?: emptySet(),
                reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: false,
                reminderHour = prefs[Keys.REMINDER_HOUR] ?: 7,
                reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0,
                lastPlayedChapter = (prefs[Keys.LAST_PLAYED_CHAPTER] ?: 2).coerceIn(1, 18),
                lastPlayedVerse = (prefs[Keys.LAST_PLAYED_VERSE] ?: 47).coerceAtLeast(1),
                lastPlayedStageName = prefs[Keys.LAST_PLAYED_STAGE] ?: NarrationStage.SANSKRIT.name,
                lastPlayedPositionMs = (prefs[Keys.LAST_PLAYED_POS_MS] ?: 0).coerceAtLeast(0),
                lastPlayedDurationMs = (prefs[Keys.LAST_PLAYED_DUR_MS] ?: 0).coerceAtLeast(0),
                hasListeningHistory = prefs[Keys.HAS_LISTENING_HISTORY] ?: false,
                initialPermissionsPrompted = prefs[Keys.INITIAL_PERMISSIONS_PROMPTED] ?: false,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                hostedAudioBaseUrl = prefs[Keys.HOSTED_AUDIO_BASE_URL] ?: "",
                freeVoiceOnlyMode = prefs[Keys.FREE_VOICE_ONLY_MODE] ?: false
            )
        }

    suspend fun setAmbientMusicEnabled(enabled: Boolean) {
        context.gitaDataStore.edit { it[Keys.AMBIENT_ENABLED] = enabled }
    }

    suspend fun setAmbientMusicStyle(style: AmbientMusicStyle) {
        context.gitaDataStore.edit { it[Keys.AMBIENT_STYLE] = style.name }
    }

    suspend fun setAmbientVolume(volume: Float) {
        context.gitaDataStore.edit { it[Keys.AMBIENT_VOLUME] = volume.coerceIn(0.05f, 0.45f) }
    }

    suspend fun setVoicePersona(persona: GitaVoicePersona) {
        context.gitaDataStore.edit { it[Keys.VOICE_PERSONA] = persona.name }
    }

    suspend fun setAutoAdvance(enabled: Boolean) {
        context.gitaDataStore.edit { it[Keys.AUTO_ADVANCE] = enabled }
    }

    suspend fun setDarkSandhyaTheme(dark: Boolean) {
        context.gitaDataStore.edit { it[Keys.DARK_SANDHYA] = dark }
    }

    suspend fun consumeQaCredit() {
        context.gitaDataStore.edit { prefs ->
            val current = prefs[Keys.BONUS_QA_CREDITS] ?: 3
            prefs[Keys.BONUS_QA_CREDITS] = (current - 1).coerceAtLeast(0)
        }
    }

    suspend fun addBonusQaCredits(amount: Int) {
        context.gitaDataStore.edit { prefs ->
            val current = prefs[Keys.BONUS_QA_CREDITS] ?: 0
            prefs[Keys.BONUS_QA_CREDITS] = (current + amount).coerceAtMost(20)
        }
    }

    suspend fun incrementCompletedCounter(): Int {
        var updated = 0
        context.gitaDataStore.edit { prefs ->
            val next = (prefs[Keys.COMPLETED_SINCE_AD] ?: 0) + 1
            updated = next
            prefs[Keys.COMPLETED_SINCE_AD] = next
        }
        return updated
    }

    suspend fun resetCompletedCounter() {
        context.gitaDataStore.edit { it[Keys.COMPLETED_SINCE_AD] = 0 }
    }

    /**
     * Records today's Sadhana activity, safely advancing the consecutive day streak
     * once per day and optionally recording a completed shloka ID for chapter progress rings.
     */
    suspend fun recordSadhanaActivity(completedShlokaId: String? = null) {
        val today = SadhanaDateHelper.todayIsoDate()
        val yesterday = SadhanaDateHelper.yesterdayIsoDate()
        context.gitaDataStore.edit { prefs ->
            val lastDate = prefs[Keys.LAST_SADHANA_DATE] ?: ""
            val currentStreak = prefs[Keys.STREAK_DAYS] ?: 0
            if (lastDate != today) {
                val nextStreak = if (lastDate == yesterday) currentStreak + 1 else 1
                prefs[Keys.STREAK_DAYS] = nextStreak
                prefs[Keys.LAST_SADHANA_DATE] = today
            }
            if (!completedShlokaId.isNullOrBlank()) {
                val existing = prefs[Keys.COMPLETED_SHLOKA_IDS] ?: emptySet()
                prefs[Keys.COMPLETED_SHLOKA_IDS] = existing + completedShlokaId
            }
        }
    }

    /**
     * Toggles a shloka's completion status in the local checklist.
     * Returns true if the shloka is now marked completed, false if unchecked.
     */
    suspend fun toggleShlokaCompleted(shlokaId: String): Boolean {
        var nowCompleted = false
        val today = SadhanaDateHelper.todayIsoDate()
        val yesterday = SadhanaDateHelper.yesterdayIsoDate()
        context.gitaDataStore.edit { prefs ->
            val existing = prefs[Keys.COMPLETED_SHLOKA_IDS] ?: emptySet()
            if (existing.contains(shlokaId)) {
                prefs[Keys.COMPLETED_SHLOKA_IDS] = existing - shlokaId
                nowCompleted = false
            } else {
                prefs[Keys.COMPLETED_SHLOKA_IDS] = existing + shlokaId
                nowCompleted = true
                val lastDate = prefs[Keys.LAST_SADHANA_DATE] ?: ""
                val currentStreak = prefs[Keys.STREAK_DAYS] ?: 0
                if (lastDate != today) {
                    val nextStreak = if (lastDate == yesterday) currentStreak + 1 else 1
                    prefs[Keys.STREAK_DAYS] = nextStreak
                    prefs[Keys.LAST_SADHANA_DATE] = today
                }
            }
        }
        return nowCompleted
    }

    suspend fun setDailyReminder(enabled: Boolean, hour: Int, minute: Int) {
        context.gitaDataStore.edit { prefs ->
            prefs[Keys.REMINDER_ENABLED] = enabled
            prefs[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun savePlaybackResumeState(
        chapter: Int,
        verse: Int,
        stage: NarrationStage,
        positionMs: Int,
        durationMs: Int
    ) {
        val safeStage = if (stage == NarrationStage.IDLE) NarrationStage.SANSKRIT else stage
        context.gitaDataStore.edit { prefs ->
            prefs[Keys.LAST_PLAYED_CHAPTER] = chapter.coerceIn(1, 18)
            prefs[Keys.LAST_PLAYED_VERSE] = verse.coerceAtLeast(1)
            prefs[Keys.LAST_PLAYED_STAGE] = safeStage.name
            prefs[Keys.LAST_PLAYED_POS_MS] = positionMs.coerceAtLeast(0)
            prefs[Keys.LAST_PLAYED_DUR_MS] = durationMs.coerceAtLeast(0)
            prefs[Keys.HAS_LISTENING_HISTORY] = true
        }
    }

    suspend fun markInitialPermissionsPrompted() {
        context.gitaDataStore.edit { prefs ->
            prefs[Keys.INITIAL_PERMISSIONS_PROMPTED] = true
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.gitaDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setHostedAudioBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        context.gitaDataStore.edit { prefs ->
            prefs[Keys.HOSTED_AUDIO_BASE_URL] = cleaned
        }
    }

    suspend fun setFreeVoiceOnlyMode(enabled: Boolean) {
        context.gitaDataStore.edit { prefs ->
            prefs[Keys.FREE_VOICE_ONLY_MODE] = enabled
        }
    }
}
