package com.example.viewmodel

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ads.AdConfig
import com.example.ads.AdMobManager
import com.example.audio.GitaStoryVoiceEngine
import com.example.audio.IndianClassicalAmbientEngine
import com.example.data.AmbientMusicStyle
import com.example.data.CuratedShlokaCatalog
import com.example.data.GitaAiRepository
import com.example.data.GitaFirestoreRepository
import com.example.data.GitaQuestionRecord
import com.example.data.GitaVoicePersona
import com.example.data.NarrationStage
import com.example.data.PartnerAiCheckResult
import com.example.data.PartnerCategory
import com.example.data.PartnerPlacementType
import com.example.data.PartnerRequest
import com.example.data.PartnerStatus
import com.example.data.PreferencesRepository
import com.example.data.ShlokaContent
import com.example.data.ShlokaLocalCache
import com.example.data.ShlokaPreview
import com.example.data.UserAudioPreferences
import com.example.data.UserBookmark
import com.example.data.VoicePlaybackStatus
import com.example.data.local.GitaCacheRepository
import com.example.notifications.DailySadhanaReminderScheduler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class VoiceUiState(
    val activeShlokaId: String? = null,
    val activeQaId: String? = null,
    val stage: NarrationStage = NarrationStage.IDLE,
    val status: VoicePlaybackStatus = VoicePlaybackStatus.STOPPED,
    val playbackProgress: Float = 0f,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val errorMessage: String? = null
)

data class GitaUiState(
    val selectedChapterFilter: Int? = null,
    val generatedShlokas: Map<String, ShlokaContent> = emptyMap(),
    val chapterPreviews: Map<Int, Map<Int, ShlokaPreview>> = emptyMap(),
    val cachedAudioShlokaIds: Set<String> = emptySet(),
    val isLoadingChapterPreviews: Boolean = false,
    val isGeneratingShloka: Boolean = false,
    val loadingShlokaId: String? = null,
    val shlokaGenError: String? = null,
    val voiceState: VoiceUiState = VoiceUiState(),
    val isAskingGita: Boolean = false,
    val askGitaError: String? = null,
    val askGitaDeclineNotice: String? = null,
    val askGitaAcceptedCount: Long = 0L,
    val isCheckingPartner: Boolean = false,
    val partnerAiCheck: PartnerAiCheckResult? = null,
    val isSubmittingPartner: Boolean = false,
    val snackbarMessage: String? = null,
    val shouldPromptInterstitial: Boolean = false
)

class GitaViewModel(
    private val appContext: Context,
    private val isAuthenticated: Boolean,
    private val firestoreRepository: GitaFirestoreRepository,
    private val aiRepository: GitaAiRepository,
    private val cacheRepository: GitaCacheRepository,
    private val shlokaCache: ShlokaLocalCache,
    private val preferencesRepository: PreferencesRepository,
    private val voiceEngine: GitaStoryVoiceEngine,
    private val ambientEngine: IndianClassicalAmbientEngine,
    private val adMobManager: AdMobManager
) : ViewModel() {

    companion object {
        private const val TAG = "GitaViewModel"
    }

    private val _uiState = MutableStateFlow(GitaUiState())
    val uiState: StateFlow<GitaUiState> = _uiState.asStateFlow()

    val isOwnerAdmin: Boolean = isAuthenticated && firestoreRepository.isCurrentUserBootstrapAdmin()

    private val guestBookmarks = MutableStateFlow<List<UserBookmark>>(emptyList())
    private val guestQuestions = MutableStateFlow<List<GitaQuestionRecord>>(emptyList())

    val preferences: StateFlow<UserAudioPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UserAudioPreferences()
        )

    val bookmarksState: StateFlow<DataUiState<List<UserBookmark>>> = if (isAuthenticated) {
        firestoreRepository.observeBookmarks()
            .map<List<UserBookmark>, DataUiState<List<UserBookmark>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreException(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsErr ?: error).message ?: "जतन केलेले श्लोक लोड करता आले नाहीत."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)
    } else {
        guestBookmarks
            .map<List<UserBookmark>, DataUiState<List<UserBookmark>>> { DataUiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, DataUiState.Success(emptyList()))
    }

    val questionsState: StateFlow<DataUiState<List<GitaQuestionRecord>>> = if (isAuthenticated) {
        firestoreRepository.observeQuestions()
            .map<List<GitaQuestionRecord>, DataUiState<List<GitaQuestionRecord>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreException(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsErr ?: error).message ?: "गीता प्रश्नोत्तरे लोड करता आली नाहीत."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)
    } else {
        guestQuestions
            .map<List<GitaQuestionRecord>, DataUiState<List<GitaQuestionRecord>>> { DataUiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, DataUiState.Success(emptyList()))
    }

    val approvedPartnersState: StateFlow<DataUiState<List<PartnerRequest>>> = if (isAuthenticated) {
        firestoreRepository.observeApprovedPartners()
            .map<List<PartnerRequest>, DataUiState<List<PartnerRequest>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreException(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsErr ?: error).message ?: "प्रायोजक सेवा लोड करता आल्या नाहीत."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)
    } else {
        MutableStateFlow(DataUiState.Success(emptyList()))
    }

    val myPartnerRequestsState: StateFlow<DataUiState<List<PartnerRequest>>> = if (isAuthenticated) {
        firestoreRepository.observeMyPartnerRequests()
            .map<List<PartnerRequest>, DataUiState<List<PartnerRequest>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreException(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsErr ?: error).message ?: "तुमच्या विनंत्या लोड करता आल्या नाहीत."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)
    } else {
        MutableStateFlow(DataUiState.Success(emptyList()))
    }

    val pendingAdminRequestsState: StateFlow<DataUiState<List<PartnerRequest>>> = if (isAuthenticated) {
        firestoreRepository.observePendingAdminRequests()
            .map<List<PartnerRequest>, DataUiState<List<PartnerRequest>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreException(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsErr ?: error).message ?: "तपासणी रांग लोड करता आली नाही."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)
    } else {
        MutableStateFlow(DataUiState.Success(emptyList()))
    }

    private var narrationJob: Job? = null
    private var prefetchJob: Job? = null
    private var nextShlokaPrefetchJob: Job? = null
    private var progressTickerJob: Job? = null
    private var activeShlokaForResume: ShlokaContent? = null
    private var lastCheckpointElapsedMs: Long = 0L
    private var adClearedShlokaId: String? = null
    private var isPreListenAdInProgress: Boolean = false
    private var audioClipsCompletedSinceAd: Int = 0
    private var pendingNextStageAfterAd: Pair<ShlokaContent, NarrationStage>? = null
    private val inFlightShlokaFetches = mutableMapOf<String, Deferred<Result<ShlokaContent>>>()
    private val inFlightPreviewBatches = mutableSetOf<String>()

    fun clearPreListenAdSession() {
        adClearedShlokaId = null
        isPreListenAdInProgress = false
    }

    private fun persistResumeCheckpoint(
        shloka: ShlokaContent,
        stage: NarrationStage,
        positionMs: Int,
        durationMs: Int
    ) {
        val safeStage = if (stage == NarrationStage.IDLE) NarrationStage.SANSKRIT else stage
        viewModelScope.launch {
            preferencesRepository.savePlaybackResumeState(
                chapter = shloka.chapter,
                verse = shloka.verse,
                stage = safeStage,
                positionMs = positionMs,
                durationMs = durationMs
            )
        }
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        lastCheckpointElapsedMs = System.currentTimeMillis()
        progressTickerJob = viewModelScope.launch {
            while (isActive) {
                val (posMs, durMs) = voiceEngine.getPositionAndDurationMs()
                val p = if (durMs > 0) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
                _uiState.update { state ->
                    if (state.voiceState.status == VoicePlaybackStatus.PLAYING) {
                        state.copy(
                            voiceState = state.voiceState.copy(
                                playbackProgress = p,
                                positionMs = posMs,
                                durationMs = durMs
                            )
                        )
                    } else {
                        state
                    }
                }
                val now = System.currentTimeMillis()
                val currentShloka = activeShlokaForResume
                val currentStage = _uiState.value.voiceState.stage
                if (currentShloka != null && durMs > 0 && now - lastCheckpointElapsedMs >= 1800L) {
                    lastCheckpointElapsedMs = now
                    preferencesRepository.savePlaybackResumeState(
                        chapter = currentShloka.chapter,
                        verse = currentShloka.verse,
                        stage = currentStage,
                        positionMs = posMs,
                        durationMs = durMs
                    )
                }
                delay(120L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                ambientEngine.updateSettings(
                    isEnabled = prefs.ambientMusicEnabled,
                    musicStyle = prefs.ambientMusicStyle,
                    volume = prefs.ambientVolume
                )
            }
        }
        // Seed curated shlokas, migrate any legacy JSON cache into Room, and observe Room reactive Flows
        viewModelScope.launch {
            try {
                cacheRepository.warmUpAndMigrateCache(shlokaCache)
                if (!isAuthenticated) {
                    val savedGuestQa = shlokaCache.loadGuestQuestions()
                    if (savedGuestQa.isNotEmpty()) {
                        guestQuestions.value = savedGuestQa
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Initial cache warm-up skipped: ${e.message}")
            }
        }
        viewModelScope.launch {
            cacheRepository.observeCachedShlokas()
                .catch { e -> Log.w(TAG, "Shloka cache observation error: ${e.message}") }
                .collect { cachedMap ->
                    _uiState.update { state ->
                        state.copy(generatedShlokas = state.generatedShlokas + cachedMap)
                    }
                }
        }
        viewModelScope.launch {
            cacheRepository.observeAllChapterPreviews()
                .catch { e -> Log.w(TAG, "Chapter preview cache observation error: ${e.message}") }
                .collect { previewMap ->
                    _uiState.update { state ->
                        state.copy(chapterPreviews = previewMap)
                    }
                }
        }
        viewModelScope.launch {
            cacheRepository.observeCachedAudioShlokaIds()
                .catch { e -> Log.w(TAG, "Audio metadata cache observation error: ${e.message}") }
                .collect { audioIds ->
                    _uiState.update { state ->
                        state.copy(cachedAudioShlokaIds = audioIds)
                    }
                }
        }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun getShlokaById(id: String): ShlokaContent? =
        CuratedShlokaCatalog.findById(id) ?: _uiState.value.generatedShlokas[id]

    fun selectChapterFilter(chapter: Int?) {
        _uiState.update { it.copy(selectedChapterFilter = chapter, shlokaGenError = null) }
        if (chapter != null) {
            ensureChapterPreviewsLoaded(chapter, targetMaxVerse = 16)
        }
    }

    fun loadMoreChapterPreviews(chapter: Int, upToVerse: Int) {
        ensureChapterPreviewsLoaded(chapter, targetMaxVerse = upToVerse)
    }

    private fun ensureChapterPreviewsLoaded(chapter: Int, targetMaxVerse: Int) {
        val chapterInfo = CuratedShlokaCatalog.findChapterInfo(chapter)
        val clampedMax = targetMaxVerse.coerceAtMost(chapterInfo.totalVerses)

        viewModelScope.launch {
            // Step 1: Load Room-cached previews for this chapter immediately
            val existingInState = _uiState.value.chapterPreviews[chapter].orEmpty()
            val mergedLocal = if (existingInState.isEmpty()) {
                val roomPreviews = cacheRepository.getChapterPreviews(chapter)
                if (roomPreviews.isNotEmpty()) {
                    _uiState.update { state ->
                        val updatedMap = state.chapterPreviews.toMutableMap()
                        updatedMap[chapter] = roomPreviews + existingInState
                        state.copy(chapterPreviews = updatedMap)
                    }
                }
                roomPreviews
            } else {
                existingInState
            }

            // Step 2: Determine which verses up to clampedMax still lack a bundled, cached, or preview line
            val missingVerses = (1..clampedMax).filter { v ->
                val id = "ch${chapter}_v$v"
                getShlokaById(id) == null && !mergedLocal.containsKey(v)
            }.take(14)

            if (missingVerses.isEmpty()) return@launch

            val batchKey = "ch${chapter}_${missingVerses.first()}_${missingVerses.last()}"
            if (!inFlightPreviewBatches.add(batchKey)) return@launch

            _uiState.update { it.copy(isLoadingChapterPreviews = true) }
            try {
                aiRepository.generateChapterPreviews(chapter, missingVerses).onSuccess { fetched ->
                    if (fetched.isNotEmpty()) {
                        cacheRepository.saveChapterPreviews(chapter, fetched)
                        _uiState.update { state ->
                            val currentChapterMap = state.chapterPreviews[chapter].orEmpty().toMutableMap()
                            fetched.forEach { currentChapterMap[it.verse] = it }
                            val updatedAll = state.chapterPreviews.toMutableMap()
                            updatedAll[chapter] = currentChapterMap
                            state.copy(chapterPreviews = updatedAll)
                        }
                    }
                }
            } finally {
                inFlightPreviewBatches.remove(batchKey)
                _uiState.update { it.copy(isLoadingChapterPreviews = inFlightPreviewBatches.isNotEmpty()) }
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearShlokaGenError() {
        _uiState.update { it.copy(shlokaGenError = null) }
    }

    // --- SHLOKA ON-DEMAND EXPLORER + PERSISTENT CACHE + PARALLEL MONETIZATION ---

    private fun fetchOrLoadShlokaDeferred(chapter: Int, verse: Int): Deferred<Result<ShlokaContent>> {
        val targetId = "ch${chapter}_v${verse}"
        inFlightShlokaFetches[targetId]?.let { existingJob ->
            if (existingJob.isActive) return existingJob
        }

        val deferred = viewModelScope.async {
            try {
                // Fast path 1: Memory / bundled catalog
                getShlokaById(targetId)?.let { return@async Result.success(it) }

                // Fast path 2: Room SQLite indexed shloka cache
                cacheRepository.getShloka(chapter, verse)?.let { fromRoom ->
                    _uiState.update { state ->
                        state.copy(generatedShlokas = state.generatedShlokas + (fromRoom.id to fromRoom))
                    }
                    return@async Result.success(fromRoom)
                }

                // Slow path: Generate and persist immediately into Room SQLite cache
                val result = aiRepository.generateShloka(chapter, verse)
                result.onSuccess { generated ->
                    cacheRepository.saveShloka(generated)
                    _uiState.update { state ->
                        state.copy(generatedShlokas = state.generatedShlokas + (generated.id to generated))
                    }
                }
                result
            } finally {
                inFlightShlokaFetches.remove(targetId)
            }
        }
        inFlightShlokaFetches[targetId] = deferred
        return deferred
    }

    fun openOrGenerateShloka(chapter: Int, verse: Int, onReady: (String) -> Unit) {
        val targetId = "ch${chapter}_v${verse}"
        val existing = getShlokaById(targetId)
        if (existing != null) {
            onReady(existing.id)
            prefetchNextShlokaAndAudio(chapter, verse)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isGeneratingShloka = true, loadingShlokaId = targetId, shlokaGenError = null)
            }
            val result = fetchOrLoadShlokaDeferred(chapter, verse).await()
            result.onSuccess { generated ->
                _uiState.update { it.copy(isGeneratingShloka = false, loadingShlokaId = null) }
                onReady(generated.id)
                prefetchNextShlokaAndAudio(chapter, verse)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGeneratingShloka = false,
                        loadingShlokaId = null,
                        shlokaGenError = err.message ?: "श्लोक लोड करता आला नाही."
                    )
                }
            }
        }
    }

    /**
     * Latency-hiding monetization transition:
     * When opening an uncached shloka, starts fetching/caching the shloka IN PARALLEL while the
     * preloaded interstitial ad is displayed, so by the time the user closes the ad, the shloka
     * is ready immediately with zero extra wait!
     */
    fun openShlokaWithParallelAd(
        activity: Activity,
        chapter: Int,
        verse: Int,
        autoPlaySanskrit: Boolean = false,
        onOpenPlayer: (String) -> Unit
    ) {
        val targetId = "ch${chapter}_v${verse}"
        nextShlokaPrefetchJob?.cancel()
        val alreadyReady = getShlokaById(targetId)

        if (!autoPlaySanskrit) {
            // Opening player without immediately starting audio: open swiftly and require ad when Play is tapped.
            adClearedShlokaId = null
            if (alreadyReady != null) {
                recordOpenedShlokaForResume(alreadyReady)
                onOpenPlayer(alreadyReady.id)
                prefetchNextShlokaAndAudio(chapter, verse)
                return
            }

            _uiState.update {
                it.copy(isGeneratingShloka = true, loadingShlokaId = targetId, shlokaGenError = null)
            }
            viewModelScope.launch {
                val result = fetchOrLoadShlokaDeferred(chapter, verse).await()
                result.onSuccess { shloka ->
                    _uiState.update { it.copy(isGeneratingShloka = false, loadingShlokaId = null) }
                    recordOpenedShlokaForResume(shloka)
                    onOpenPlayer(shloka.id)
                    prefetchNextShlokaAndAudio(chapter, verse)
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isGeneratingShloka = false,
                            loadingShlokaId = null,
                            shlokaGenError = err.message ?: "श्लोक लोड करता आला नाही."
                        )
                    }
                }
            }
            return
        }

        // Direct listen flow (autoPlaySanskrit == true): always show pre-listen ad before audio starts,
        // while silently fetching shloka content & preparing voice audio in parallel.
        if (isPreListenAdInProgress) return
        isPreListenAdInProgress = true

        if (alreadyReady != null) {
            recordOpenedShlokaForResume(alreadyReady)
            val persona = preferences.value.voicePersona
            viewModelScope.launch {
                voiceEngine.prepareStageAudio(alreadyReady, NarrationStage.SANSKRIT, persona)
            }
            adMobManager.interstitialAdHelper.loadAndShowAd(
                activity = activity,
                ignoreCooldown = true,
                waitTimeoutMs = 5_000L,
                onAdShowing = { ambientEngine.setAdMuted(true) },
                onAdCompleted = {
                    ambientEngine.setAdMuted(false)
                    isPreListenAdInProgress = false
                    adClearedShlokaId = alreadyReady.id
                    onOpenPlayer(alreadyReady.id)
                    playShlokaStage(alreadyReady, NarrationStage.SANSKRIT)
                    prefetchNextShlokaAndAudio(chapter, verse)
                }
            )
            return
        }

        _uiState.update {
            it.copy(isGeneratingShloka = true, loadingShlokaId = targetId, shlokaGenError = null)
        }
        val fetchDeferred = fetchOrLoadShlokaDeferred(chapter, verse)

        adMobManager.interstitialAdHelper.loadAndShowAd(
            activity = activity,
            ignoreCooldown = true,
            waitTimeoutMs = 5_000L,
            onAdShowing = { ambientEngine.setAdMuted(true) },
            onAdCompleted = {
                ambientEngine.setAdMuted(false)
                isPreListenAdInProgress = false
                viewModelScope.launch {
                    val result = fetchDeferred.await()
                    result.onSuccess { shloka ->
                        _uiState.update { it.copy(isGeneratingShloka = false, loadingShlokaId = null) }
                        recordOpenedShlokaForResume(shloka)
                        adClearedShlokaId = shloka.id
                        onOpenPlayer(shloka.id)
                        playShlokaStage(shloka, NarrationStage.SANSKRIT)
                        prefetchNextShlokaAndAudio(chapter, verse)
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isGeneratingShloka = false,
                                loadingShlokaId = null,
                                shlokaGenError = err.message ?: "श्लोक लोड करता आला नाही."
                            )
                        }
                    }
                }
            }
        )
    }

    private fun recordOpenedShlokaForResume(shloka: ShlokaContent) {
        val prefs = preferences.value
        val isSameSavedShloka = prefs.hasListeningHistory &&
            prefs.lastPlayedChapter == shloka.chapter &&
            prefs.lastPlayedVerse == shloka.verse
        if (!isSameSavedShloka) {
            persistResumeCheckpoint(
                shloka = shloka,
                stage = NarrationStage.SANSKRIT,
                positionMs = 0,
                durationMs = 0
            )
        }
    }

    /**
     * Triggered from the center Audio Player icon in the bottom navigation bar.
     * Reopens the exact shloka, narration stage, and millisecond position where the user
     * previously left off, presenting the pre-listen interstitial before playback resumes.
     */
    fun resumeFromCenterPlayer(
        activity: Activity,
        onOpenPlayer: (String) -> Unit
    ) {
        if (isPreListenAdInProgress) return
        isPreListenAdInProgress = true
        nextShlokaPrefetchJob?.cancel()

        val prefs = preferences.value
        val chapter = prefs.lastPlayedChapter
        val verse = prefs.lastPlayedVerse
        val stage = prefs.lastPlayedStage
        val resumePositionMs = prefs.lastPlayedPositionMs
        val targetId = "ch${chapter}_v${verse}"

        val alreadyReady = getShlokaById(targetId)
        if (alreadyReady != null) {
            val persona = preferences.value.voicePersona
            viewModelScope.launch {
                voiceEngine.prepareStageAudio(alreadyReady, stage, persona)
            }
            adMobManager.interstitialAdHelper.loadAndShowAd(
                activity = activity,
                ignoreCooldown = true,
                waitTimeoutMs = 5_000L,
                onAdShowing = { ambientEngine.setAdMuted(true) },
                onAdCompleted = {
                    ambientEngine.setAdMuted(false)
                    isPreListenAdInProgress = false
                    adClearedShlokaId = alreadyReady.id
                    onOpenPlayer(alreadyReady.id)
                    playShlokaStage(alreadyReady, stage, startPositionMs = resumePositionMs)
                    prefetchNextShlokaAndAudio(chapter, verse)
                }
            )
            return
        }

        _uiState.update {
            it.copy(isGeneratingShloka = true, loadingShlokaId = targetId, shlokaGenError = null)
        }
        val fetchDeferred = fetchOrLoadShlokaDeferred(chapter, verse)
        adMobManager.interstitialAdHelper.loadAndShowAd(
            activity = activity,
            ignoreCooldown = true,
            waitTimeoutMs = 5_000L,
            onAdShowing = { ambientEngine.setAdMuted(true) },
            onAdCompleted = {
                ambientEngine.setAdMuted(false)
                isPreListenAdInProgress = false
                viewModelScope.launch {
                    val result = fetchDeferred.await()
                    result.onSuccess { shloka ->
                        _uiState.update { it.copy(isGeneratingShloka = false, loadingShlokaId = null) }
                        adClearedShlokaId = shloka.id
                        onOpenPlayer(shloka.id)
                        playShlokaStage(shloka, stage, startPositionMs = resumePositionMs)
                        prefetchNextShlokaAndAudio(chapter, verse)
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isGeneratingShloka = false,
                                loadingShlokaId = null,
                                snackbarMessage = err.message ?: "मागील श्लोक पुन्हा सुरू करता आला नाही."
                            )
                        }
                    }
                }
            }
        )
    }

    /**
     * Ensures a full-screen interstitial ad is presented silently before shloka audio starts
     * listening for the current shloka session, while pre-generating the audio in parallel.
     */
    fun playShlokaStageWithAd(
        activity: Activity,
        shloka: ShlokaContent,
        stage: NarrationStage,
        startPositionMs: Int = 0
    ) {
        val currentVoice = _uiState.value.voiceState
        val isActivePauseResume = currentVoice.activeShlokaId == shloka.id &&
            currentVoice.stage == stage &&
            startPositionMs == 0 &&
            (currentVoice.status == VoicePlaybackStatus.PLAYING || currentVoice.status == VoicePlaybackStatus.PAUSED)

        if (adClearedShlokaId == shloka.id || isActivePauseResume) {
            playShlokaStage(shloka, stage, startPositionMs)
            return
        }

        if (isPreListenAdInProgress) return
        isPreListenAdInProgress = true

        // Show subtle neutral preparing indicator (never mention ads) and pre-prepare audio in parallel
        _uiState.update {
            it.copy(
                voiceState = VoiceUiState(
                    activeShlokaId = shloka.id,
                    activeQaId = null,
                    stage = stage,
                    status = VoicePlaybackStatus.PREPARING,
                    playbackProgress = 0f,
                    positionMs = startPositionMs,
                    errorMessage = null
                )
            )
        }
        val persona = preferences.value.voicePersona
        viewModelScope.launch {
            voiceEngine.prepareStageAudio(shloka, stage, persona)
        }

        adMobManager.interstitialAdHelper.loadAndShowAd(
            activity = activity,
            ignoreCooldown = true,
            waitTimeoutMs = 5_000L,
            onAdShowing = { ambientEngine.setAdMuted(true) },
            onAdCompleted = {
                ambientEngine.setAdMuted(false)
                isPreListenAdInProgress = false
                adClearedShlokaId = shloka.id
                playShlokaStage(shloka, stage, startPositionMs)
            }
        )
    }

    /**
     * Silently preloads the next sequential shloka (verse + 1) and its Stage 1 gentle voice WAV
     * into local cache in the background after a short delay so foreground requests always get priority.
     */
    fun prefetchNextShlokaAndAudio(chapter: Int, currentVerse: Int) {
        val chapterInfo = CuratedShlokaCatalog.findChapterInfo(chapter)
        val nextVerse = currentVerse + 1
        if (nextVerse > chapterInfo.totalVerses) return

        nextShlokaPrefetchJob?.cancel()
        nextShlokaPrefetchJob = viewModelScope.launch {
            delay(2_500L)
            if (_uiState.value.isGeneratingShloka) return@launch
            val nextRes = fetchOrLoadShlokaDeferred(chapter, nextVerse).await()
            nextRes.onSuccess { nextShloka ->
                voiceEngine.prepareStageAudio(
                    shloka = nextShloka,
                    stage = NarrationStage.SANSKRIT,
                    persona = preferences.value.voicePersona
                )
            }
        }
    }

    // --- 3-STAGE GENTLE FEMALE STORYTELLING VOICE ENGINE ---

    fun playShlokaStage(
        shloka: ShlokaContent,
        stage: NarrationStage,
        startPositionMs: Int = 0
    ) {
        val currentVoice = _uiState.value.voiceState
        // Toggle pause/resume if tapping active stage
        if (currentVoice.activeShlokaId == shloka.id && currentVoice.stage == stage && startPositionMs == 0) {
            if (currentVoice.status == VoicePlaybackStatus.PLAYING) {
                val (posMs, durMs) = voiceEngine.getPositionAndDurationMs()
                if (voiceEngine.pausePlayback()) {
                    stopProgressTicker()
                    ambientEngine.setDucked(false)
                    persistResumeCheckpoint(shloka, stage, posMs, durMs)
                    _uiState.update {
                        it.copy(voiceState = it.voiceState.copy(status = VoicePlaybackStatus.PAUSED))
                    }
                    return
                }
            } else if (currentVoice.status == VoicePlaybackStatus.PAUSED) {
                if (voiceEngine.resumePlayback()) {
                    ambientEngine.setDucked(true)
                    startProgressTicker()
                    _uiState.update {
                        it.copy(voiceState = it.voiceState.copy(status = VoicePlaybackStatus.PLAYING))
                    }
                    return
                }
            }
        }

        narrationJob?.cancel()
        prefetchJob?.cancel()
        stopProgressTicker()
        voiceEngine.stopPlayback()
        ambientEngine.setDucked(false)
        activeShlokaForResume = shloka

        val persona = preferences.value.voicePersona
        narrationJob = viewModelScope.launch {
            val cachedDurationMs = voiceEngine.getCachedStageDurationMs(shloka.id, stage, persona) ?: 0
            val initialCachedProgress = if (cachedDurationMs > 0) {
                (startPositionMs.toFloat() / cachedDurationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            _uiState.update {
                it.copy(
                    voiceState = VoiceUiState(
                        activeShlokaId = shloka.id,
                        activeQaId = null,
                        stage = stage,
                        status = VoicePlaybackStatus.PREPARING,
                        playbackProgress = initialCachedProgress,
                        positionMs = startPositionMs,
                        durationMs = cachedDurationMs,
                        errorMessage = null
                    )
                )
            }

            val audioResult = voiceEngine.prepareStageAudio(shloka, stage, persona)
            audioResult.onSuccess { audioFile ->
                // Pre-fetch the upcoming stage silently so transitions feel effortless
                val nextStage = nextStageOf(stage)
                if (nextStage != null && preferences.value.autoAdvanceStages) {
                    prefetchJob = viewModelScope.launch {
                        voiceEngine.prepareStageAudio(shloka, nextStage, persona)
                    }
                }

                ambientEngine.setDucked(true)
                voiceEngine.playAudioFile(
                    file = audioFile,
                    startPositionMs = startPositionMs,
                    onStarted = {
                        val (posMs, durMs) = voiceEngine.getPositionAndDurationMs()
                        val initialProgress = if (durMs > 0) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
                        viewModelScope.launch {
                            preferencesRepository.recordSadhanaActivity(completedShlokaId = null)
                            preferencesRepository.savePlaybackResumeState(
                                chapter = shloka.chapter,
                                verse = shloka.verse,
                                stage = stage,
                                positionMs = posMs,
                                durationMs = durMs
                            )
                        }
                        _uiState.update {
                            it.copy(
                                voiceState = it.voiceState.copy(
                                    status = VoicePlaybackStatus.PLAYING,
                                    playbackProgress = initialProgress,
                                    positionMs = posMs,
                                    durationMs = durMs
                                )
                            )
                        }
                        startProgressTicker()
                    },
                    onCompleted = {
                        stopProgressTicker()
                        ambientEngine.setDucked(false)

                        val upcoming = nextStageOf(stage)
                        if (upcoming != null && preferences.value.autoAdvanceStages) {
                            persistResumeCheckpoint(shloka, upcoming, positionMs = 0, durationMs = 0)
                            playShlokaStage(shloka, upcoming)
                        } else {
                            _uiState.update {
                                it.copy(
                                    voiceState = VoiceUiState(
                                        activeShlokaId = shloka.id,
                                        stage = NarrationStage.IDLE,
                                        status = VoicePlaybackStatus.STOPPED,
                                        playbackProgress = 1f
                                    )
                                )
                            }
                            if (stage == NarrationStage.SEEKH_AND_EXAMPLES) {
                                onFullShlokaCompleted(shloka)
                                // Advance saved resume pointer to the next verse in this chapter
                                val chapterInfo = CuratedShlokaCatalog.findChapterInfo(shloka.chapter)
                                val nextVerse = if (shloka.verse < chapterInfo.totalVerses) shloka.verse + 1 else shloka.verse
                                viewModelScope.launch {
                                    preferencesRepository.savePlaybackResumeState(
                                        chapter = shloka.chapter,
                                        verse = nextVerse,
                                        stage = NarrationStage.SANSKRIT,
                                        positionMs = 0,
                                        durationMs = 0
                                    )
                                }
                            } else if (upcoming != null) {
                                persistResumeCheckpoint(shloka, upcoming, positionMs = 0, durationMs = 0)
                            }
                        }
                    },
                    onError = { errMsg ->
                        stopProgressTicker()
                        ambientEngine.setDucked(false)
                        _uiState.update {
                            it.copy(
                                voiceState = it.voiceState.copy(
                                    status = VoicePlaybackStatus.ERROR,
                                    errorMessage = errMsg
                                )
                            )
                        }
                    }
                )
            }.onFailure { err ->
                stopProgressTicker()
                ambientEngine.setDucked(false)
                _uiState.update {
                    it.copy(
                        voiceState = it.voiceState.copy(
                            status = VoicePlaybackStatus.ERROR,
                            errorMessage = err.message ?: "मृदू आवाज तयार करताना त्रुटी आली."
                        )
                    )
                }
            }
        }
    }

    fun playQaAnswerInGentleVoice(record: GitaQuestionRecord) {
        val current = _uiState.value.voiceState
        if (current.activeQaId == record.id && current.status == VoicePlaybackStatus.PLAYING) {
            stopVoiceNarration()
            return
        }

        narrationJob?.cancel()
        prefetchJob?.cancel()
        voiceEngine.stopPlayback()
        ambientEngine.setDucked(false)

        val persona = preferences.value.voicePersona
        narrationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    voiceState = VoiceUiState(
                        activeShlokaId = null,
                        activeQaId = record.id,
                        stage = NarrationStage.MARATHI_MEANING,
                        status = VoicePlaybackStatus.PREPARING,
                        errorMessage = null
                    )
                )
            }

            val combinedMarathi = buildString {
                appendLine(record.marathiAnswer)
                appendLine("शिकवण: ${record.seekhSummary}")
            }
            val audioResult = voiceEngine.prepareCustomMarathiNarration(
                cacheKey = record.id.ifBlank { record.shlokaRef },
                sanskritVerse = record.sanskritVerse,
                marathiText = combinedMarathi,
                persona = persona
            )
            audioResult.onSuccess { audioFile ->
                ambientEngine.setDucked(true)
                voiceEngine.playAudioFile(
                    file = audioFile,
                    onStarted = {
                        _uiState.update {
                            it.copy(voiceState = it.voiceState.copy(status = VoicePlaybackStatus.PLAYING))
                        }
                    },
                    onCompleted = {
                        ambientEngine.setDucked(false)
                        audioClipsCompletedSinceAd++
                        val shouldShowAdNow = audioClipsCompletedSinceAd >= AdConfig.AUDIO_CLIPS_PER_INTERSTITIAL
                        if (shouldShowAdNow) {
                            audioClipsCompletedSinceAd = 0
                        }
                        _uiState.update {
                            it.copy(
                                shouldPromptInterstitial = it.shouldPromptInterstitial || shouldShowAdNow,
                                voiceState = VoiceUiState()
                            )
                        }
                    },
                    onError = { errMsg ->
                        ambientEngine.setDucked(false)
                        _uiState.update {
                            it.copy(
                                voiceState = it.voiceState.copy(
                                    status = VoicePlaybackStatus.ERROR,
                                    errorMessage = errMsg
                                )
                            )
                        }
                    }
                )
            }.onFailure { err ->
                ambientEngine.setDucked(false)
                _uiState.update {
                    it.copy(
                        voiceState = it.voiceState.copy(
                            status = VoicePlaybackStatus.ERROR,
                            errorMessage = err.message ?: "आवाज प्ले करता आला नाही."
                        )
                    )
                }
            }
        }
    }

    fun seekVoiceTo(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        if (voiceEngine.seekToFraction(clamped)) {
            val (posMs, durMs) = voiceEngine.getPositionAndDurationMs()
            activeShlokaForResume?.let { shloka ->
                val stage = _uiState.value.voiceState.stage
                if (stage != NarrationStage.IDLE) {
                    persistResumeCheckpoint(shloka, stage, posMs, durMs)
                }
            }
            _uiState.update { state ->
                state.copy(
                    voiceState = state.voiceState.copy(
                        playbackProgress = clamped,
                        positionMs = posMs,
                        durationMs = durMs
                    )
                )
            }
        }
    }

    fun stopVoiceNarration() {
        // Capture exact playback position BEFORE releasing MediaPlayer so center button resumes seamlessly
        val currentVoice = _uiState.value.voiceState
        val activeShloka = activeShlokaForResume
        if (activeShloka != null &&
            currentVoice.activeShlokaId == activeShloka.id &&
            currentVoice.stage != NarrationStage.IDLE &&
            (currentVoice.status == VoicePlaybackStatus.PLAYING || currentVoice.status == VoicePlaybackStatus.PAUSED)
        ) {
            val (livePos, liveDur) = voiceEngine.getPositionAndDurationMs()
            val posToSave = if (liveDur > 0) livePos else currentVoice.positionMs
            val durToSave = if (liveDur > 0) liveDur else currentVoice.durationMs
            persistResumeCheckpoint(activeShloka, currentVoice.stage, posToSave, durToSave)
        }

        narrationJob?.cancel()
        prefetchJob?.cancel()
        stopProgressTicker()
        pendingNextStageAfterAd = null
        voiceEngine.stopPlayback()
        ambientEngine.setDucked(false)
        _uiState.update { it.copy(voiceState = VoiceUiState()) }
    }

    private fun nextStageOf(stage: NarrationStage): NarrationStage? = when (stage) {
        NarrationStage.SANSKRIT -> NarrationStage.MARATHI_MEANING
        NarrationStage.MARATHI_MEANING -> NarrationStage.SEEKH_AND_EXAMPLES
        NarrationStage.SEEKH_AND_EXAMPLES, NarrationStage.IDLE -> null
    }

    fun markShlokaCompleted(shloka: ShlokaContent) {
        onFullShlokaCompleted(shloka)
    }

    /**
     * Manual checklist checkbox toggle (instant optimistic update in DataStore + cloud sync if signed in).
     */
    fun toggleShlokaCompleted(chapter: Int, verse: Int) {
        val shlokaId = "ch${chapter}_v${verse}"
        viewModelScope.launch {
            val nowCompleted = preferencesRepository.toggleShlokaCompleted(shlokaId)
            val currentList = (bookmarksState.value as? DataUiState.Success)?.data.orEmpty()
            val existingBookmark = currentList.firstOrNull { it.id == shlokaId }
            val shlokaContent = getShlokaById(shlokaId)

            if (isAuthenticated) {
                if (existingBookmark != null && shlokaContent != null) {
                    firestoreRepository.saveOrUpdateBookmark(
                        shloka = shlokaContent,
                        completed = nowCompleted,
                        personalNote = existingBookmark.personalNote,
                        alreadyExists = true
                    )
                } else if (nowCompleted && shlokaContent != null) {
                    firestoreRepository.saveOrUpdateBookmark(
                        shloka = shlokaContent,
                        completed = true,
                        personalNote = null,
                        alreadyExists = false
                    )
                }
            } else if (existingBookmark != null) {
                guestBookmarks.update { list ->
                    list.map { item ->
                        if (item.id == shlokaId) item.copy(completed = nowCompleted) else item
                    }
                }
            }
        }
    }

    private fun onFullShlokaCompleted(shloka: ShlokaContent) {
        viewModelScope.launch {
            preferencesRepository.recordSadhanaActivity(completedShlokaId = shloka.id)
            val currentList = (bookmarksState.value as? DataUiState.Success)?.data.orEmpty()
            val existing = currentList.firstOrNull { it.id == shloka.id }
            if (isAuthenticated) {
                firestoreRepository.saveOrUpdateBookmark(
                    shloka = shloka,
                    completed = true,
                    personalNote = existing?.personalNote,
                    alreadyExists = existing != null
                )
            } else {
                upsertGuestBookmark(shloka, completed = true, personalNote = existing?.personalNote ?: "")
            }
            _uiState.update {
                it.copy(snackbarMessage = "अभिनंदन! आजची साधना नोंदवली गेली.")
            }
        }
    }

    fun consumeInterstitialIfPending(activity: Activity) {
        if (!_uiState.value.shouldPromptInterstitial) return
        _uiState.update { it.copy(shouldPromptInterstitial = false) }
        adMobManager.interstitialAdHelper.showAd(
            activity = activity,
            ignoreCooldown = true,
            onAdShowing = { ambientEngine.setAdMuted(true) },
            onAdCompleted = {
                ambientEngine.setAdMuted(false)
                val next = pendingNextStageAfterAd
                pendingNextStageAfterAd = null
                if (next != null) {
                    playShlokaStage(next.first, next.second)
                }
            }
        )
    }

    /**
     * Triggers an interstitial ad via [InterstitialAdHelper] when transitioning between
     * the chapter list and the recitation audio player. Smoothly mutes background classical
     * music while the full-screen ad is open and always invokes [onTransitionReady] so
     * navigation completes seamlessly even if an ad is not yet cached.
     */
    fun showTransitionInterstitial(
        activity: Activity,
        onTransitionReady: () -> Unit
    ) {
        adMobManager.interstitialAdHelper.showAd(
            activity = activity,
            ignoreCooldown = false,
            onAdShowing = { ambientEngine.setAdMuted(true) },
            onAdCompleted = {
                ambientEngine.setAdMuted(false)
                onTransitionReady()
            }
        )
    }

    // --- BOOKMARKS & NOTES ---

    private fun upsertGuestBookmark(shloka: ShlokaContent, completed: Boolean, personalNote: String) {
        guestBookmarks.update { list ->
            val filtered = list.filterNot { it.id == shloka.id }
            val updated = UserBookmark(
                id = shloka.id,
                chapter = shloka.chapter,
                verse = shloka.verse,
                sanskritPreview = shloka.sanskritDevanagari.trim().take(290),
                marathiSummary = shloka.marathiMeaning.trim().take(390),
                completed = completed,
                personalNote = personalNote.trim().take(500)
            )
            listOf(updated) + filtered
        }
    }

    fun toggleBookmark(shloka: ShlokaContent) {
        viewModelScope.launch {
            val currentList = (bookmarksState.value as? DataUiState.Success)?.data.orEmpty()
            val existing = currentList.firstOrNull { it.id == shloka.id }
            if (!isAuthenticated) {
                if (existing != null) {
                    guestBookmarks.update { list -> list.filterNot { it.id == shloka.id } }
                    _uiState.update { it.copy(snackbarMessage = "जतन यादीतून काढले.") }
                } else {
                    upsertGuestBookmark(shloka, completed = false, personalNote = "")
                    _uiState.update { it.copy(snackbarMessage = "श्लोक तात्पुरता जतन केला!") }
                }
                return@launch
            }
            val result = if (existing != null) {
                firestoreRepository.removeBookmark(shloka.id)
            } else {
                firestoreRepository.saveOrUpdateBookmark(
                    shloka = shloka,
                    completed = false,
                    personalNote = null,
                    alreadyExists = false
                )
            }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        snackbarMessage = if (existing != null) "जतन यादीतून काढले." else "श्लोक जतन केला!"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbarMessage = err.message ?: "जतन करताना त्रुटी आली.")
                }
            }
        }
    }

    fun removeBookmarkById(shlokaId: String) {
        viewModelScope.launch {
            if (!isAuthenticated) {
                guestBookmarks.update { list -> list.filterNot { it.id == shlokaId } }
                _uiState.update { it.copy(snackbarMessage = "जतन यादीतून काढले.") }
                return@launch
            }
            firestoreRepository.removeBookmark(shlokaId).onSuccess {
                _uiState.update { it.copy(snackbarMessage = "जतन यादीतून काढले.") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbarMessage = err.message ?: "काढताना त्रुटी आली.")
                }
            }
        }
    }

    fun saveReflectionNote(shloka: ShlokaContent, note: String) {
        viewModelScope.launch {
            val currentList = (bookmarksState.value as? DataUiState.Success)?.data.orEmpty()
            val existing = currentList.firstOrNull { it.id == shloka.id }
            if (!isAuthenticated) {
                upsertGuestBookmark(shloka, completed = existing?.completed ?: false, personalNote = note)
                _uiState.update { it.copy(snackbarMessage = "तुमची मनन नोंद जतन झाली.") }
                return@launch
            }
            val result = firestoreRepository.saveOrUpdateBookmark(
                shloka = shloka,
                completed = existing?.completed ?: false,
                personalNote = note,
                alreadyExists = existing != null
            )
            result.onSuccess {
                _uiState.update { it.copy(snackbarMessage = "तुमची मनन नोंद जतन झाली.") }
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message ?: "नोंद जतन करता आली नाही.") }
            }
        }
    }

    // --- ASK GITA Q&A + STRICT DHARMA GUARDRAIL + REWARDED AD CREDITS ---

    fun clearAskGitaNotices() {
        _uiState.update { it.copy(askGitaError = null, askGitaDeclineNotice = null) }
    }

    fun submitGitaQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.length < 3) {
            _uiState.update {
                it.copy(
                    askGitaError = "कृपया किमान ३ अक्षरांचा भगवद्गीता किंवा धर्मविषयक प्रश्न विचारा.",
                    askGitaDeclineNotice = null
                )
            }
            return
        }
        if (preferences.value.bonusQaCredits <= 0) {
            _uiState.update {
                it.copy(
                    askGitaError = "तुमचे मोफत प्रश्न संपले आहेत. खालील छोटी जाहिरात पाहून +२ प्रश्न अनलॉक करा.",
                    askGitaDeclineNotice = null
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAskingGita = true,
                    askGitaError = null,
                    askGitaDeclineNotice = null
                )
            }
            val aiResult = aiRepository.askGitaQuestion(trimmed)
            aiResult.onSuccess { answer ->
                // Strict Gita & Dharma-only guardrail: politely decline off-topic questions
                // WITHOUT consuming the user's Q&A credit.
                if (!answer.isDharmaRelated) {
                    _uiState.update {
                        it.copy(
                            isAskingGita = false,
                            askGitaDeclineNotice = answer.refusalMessageMarathi.ifBlank {
                                "हा प्रश्न श्रीमद्भगवद्गीता किंवा धर्मविषयक नाही. कृपया केवळ भगवद्गीतेचे श्लोक, धर्म, कर्म, भक्ती व मनःशांती यांविषयी प्रश्न विचारा."
                            }
                        )
                    }
                    return@onSuccess
                }

                preferencesRepository.consumeQaCredit()
                if (!isAuthenticated) {
                    val localRecord = GitaQuestionRecord(
                        id = "guest_qa_${System.currentTimeMillis()}",
                        questionText = trimmed,
                        shlokaRef = answer.shlokaRef,
                        sanskritVerse = answer.sanskritVerse,
                        marathiAnswer = answer.marathiAnswer,
                        seekhSummary = answer.seekhSummary,
                        actionSteps = answer.actionSteps
                    )
                    val updatedList = listOf(localRecord) + guestQuestions.value
                    guestQuestions.value = updatedList
                    shlokaCache.saveGuestQuestions(updatedList)
                    _uiState.update {
                        it.copy(
                            isAskingGita = false,
                            askGitaAcceptedCount = it.askGitaAcceptedCount + 1,
                            snackbarMessage = "गीता मार्गदर्शन तयार झाले!"
                        )
                    }
                    return@onSuccess
                }
                val saveRes = firestoreRepository.saveQuestionAnswer(trimmed, answer)
                saveRes.onSuccess {
                    _uiState.update {
                        it.copy(
                            isAskingGita = false,
                            askGitaAcceptedCount = it.askGitaAcceptedCount + 1,
                            snackbarMessage = "गीता मार्गदर्शन तयार व जतन झाले!"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAskingGita = false,
                            askGitaError = err.message ?: "उत्तर जतन करताना त्रुटी आली."
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAskingGita = false,
                        askGitaError = err.message ?: "मार्गदर्शन तयार करताना त्रुटी आली."
                    )
                }
            }
        }
    }

    fun unlockBonusQaCreditsWithRewardedAd(activity: Activity) {
        adMobManager.showRewardedAd(
            activity = activity,
            onAdShowing = { ambientEngine.setAdMuted(true) },
            onAdDismissed = { ambientEngine.setAdMuted(false) },
            onRewardEarned = {
                viewModelScope.launch {
                    preferencesRepository.addBonusQaCredits(2)
                    _uiState.update {
                        it.copy(
                            askGitaError = null,
                            snackbarMessage = "+२ गीता प्रश्नोत्तरे यशस्वीरित्या अनलॉक झाली!"
                        )
                    }
                }
            },
            onNotReady = { msg ->
                _uiState.update { it.copy(snackbarMessage = msg) }
            }
        )
    }

    fun deleteQuestion(questionId: String) {
        viewModelScope.launch {
            if (_uiState.value.voiceState.activeQaId == questionId) {
                stopVoiceNarration()
            }
            if (!isAuthenticated) {
                val updated = guestQuestions.value.filterNot { it.id == questionId }
                guestQuestions.value = updated
                shlokaCache.saveGuestQuestions(updated)
                return@launch
            }
            firestoreRepository.deleteQuestion(questionId)
        }
    }

    /**
     * Google Play Generative Content Compliance: allows users to flag/report any answer
     * that feels inaccurate or inappropriate, immediately removing it from their view.
     */
    fun reportQaAnswer(questionId: String, reason: String) {
        Log.i(TAG, "User reported Ask Gita answer ($questionId): $reason")
        viewModelScope.launch {
            if (_uiState.value.voiceState.activeQaId == questionId) {
                stopVoiceNarration()
            }
            if (!isAuthenticated) {
                val updated = guestQuestions.value.filterNot { it.id == questionId }
                guestQuestions.value = updated
                shlokaCache.saveGuestQuestions(updated)
            } else {
                firestoreRepository.deleteQuestion(questionId)
            }
            _uiState.update {
                it.copy(snackbarMessage = "तुमची तक्रार नोंदवली गेली आहे व हे उत्तर यादीतून काढले आहे. धन्यवाद.")
            }
        }
    }

    /**
     * Parses Marathi or English chapter & verse numbers (e.g. "अध्याय २, श्लोक ४७" or "Chapter 2, Verse 47")
     * so users can tap a shloka reference inside Ask Gita to open the full recitation player directly.
     */
    fun parseShlokaReference(shlokaRef: String): Pair<Int, Int>? {
        val normalized = buildString(shlokaRef.length) {
            for (ch in shlokaRef) {
                if (ch in '०'..'९') append(('0'.code + (ch.code - '०'.code)).toChar())
                else append(ch)
            }
        }
        val numbers = Regex("\\d+").findAll(normalized)
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
        if (numbers.size < 2) return null
        val chapter = numbers[0]
        val verse = numbers[1]
        if (chapter !in 1..18) return null
        val maxVerses = CuratedShlokaCatalog.findChapterInfo(chapter).totalVerses
        if (verse !in 1..maxVerses) return null
        return chapter to verse
    }

    // --- PLAY STORE PRIVACY & DATA CONTROLS ---

    fun clearLocalAppData() {
        stopVoiceNarration()
        viewModelScope.launch {
            cacheRepository.clearAllCaches()
            shlokaCache.clearAllCache()
            guestQuestions.value = emptyList()
            guestBookmarks.value = emptyList()
            runCatching {
                appContext.cacheDir.listFiles { file ->
                    file.name.endsWith(".wav") || file.name.startsWith("gita_tts_")
                }?.forEach { it.delete() }
            }
            _uiState.update {
                it.copy(
                    generatedShlokas = emptyMap(),
                    chapterPreviews = emptyMap(),
                    cachedAudioShlokaIds = emptySet(),
                    snackbarMessage = "स्थानिक कॅश व तात्पुरता डेटा स्वच्छ केला गेला आहे."
                )
            }
        }
    }

    fun deleteMyCloudData() {
        if (!isAuthenticated) return
        stopVoiceNarration()
        viewModelScope.launch {
            firestoreRepository.deleteAllUserData().onSuccess {
                _uiState.update {
                    it.copy(snackbarMessage = "तुमचे सर्व क्लाउड बुकमार्क्स व प्रश्नोत्तरे हटवली गेली आहेत.")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbarMessage = err.message ?: "क्लाउड डेटा हटवताना त्रुटी आली.")
                }
            }
        }
    }

    // --- PARTNER PORTAL (AI ALIGNMENT CHECK, SUBMIT, ADMIN MODERATION) ---

    fun runPartnerAlignmentCheck(
        organizationName: String,
        category: PartnerCategory,
        headline: String,
        description: String
    ) {
        if (organizationName.trim().length < 2 || headline.trim().length < 5 || description.trim().length < 10) {
            _uiState.update {
                it.copy(snackbarMessage = "कृपया संस्थेचे नाव, शीर्षक आणि माहिती पूर्ण भरा.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingPartner = true, partnerAiCheck = null) }
            val result = aiRepository.evaluatePartnerAlignment(
                organizationName = organizationName,
                category = category,
                headline = headline,
                description = description
            )
            result.onSuccess { check ->
                _uiState.update { it.copy(isCheckingPartner = false, partnerAiCheck = check) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCheckingPartner = false,
                        snackbarMessage = err.message ?: "आध्यात्मिक तपासणी होऊ शकली नाही."
                    )
                }
            }
        }
    }

    fun clearPartnerCheck() {
        _uiState.update { it.copy(partnerAiCheck = null) }
    }

    fun submitPartnerRequest(
        organizationName: String,
        category: PartnerCategory,
        headline: String,
        description: String,
        placementType: PartnerPlacementType,
        destinationUrl: String,
        onSubmitted: () -> Unit
    ) {
        val check = _uiState.value.partnerAiCheck
        if (check == null) {
            _uiState.update { it.copy(snackbarMessage = "कृपया प्रथम आध्यात्मिक तपासणी करा.") }
            return
        }
        if (!check.aligned || check.score < 60) {
            _uiState.update {
                it.copy(snackbarMessage = "कृपया आध्यात्मिक मार्गदर्शक तत्त्वांनुसार मजकूर सुधारा आणि पुन्हा तपासा.")
            }
            return
        }
        val cleanUrl = destinationUrl.trim()
        if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
            _uiState.update { it.copy(snackbarMessage = "वेबसाइट लिंक https:// ने सुरू व्हावी.") }
            return
        }
        if (!isAuthenticated) {
            _uiState.update {
                it.copy(snackbarMessage = "विनंती क्लाउडवर पाठवण्यासाठी कृपया Google ने साइन इन करा.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingPartner = true) }
            val result = firestoreRepository.submitPartnerRequest(
                organizationName = organizationName,
                category = category,
                headlineMarathi = headline,
                descriptionMarathi = description,
                placementType = placementType,
                destinationUrl = cleanUrl,
                aiCheck = check
            )
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isSubmittingPartner = false,
                        partnerAiCheck = null,
                        snackbarMessage = "प्रायोजकत्व विनंती तपासणीसाठी पाठवली गेली आहे!"
                    )
                }
                onSubmitted()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingPartner = false,
                        snackbarMessage = err.message ?: "विनंती पाठवताना त्रुटी आली."
                    )
                }
            }
        }
    }

    fun moderatePartnerRequest(requestId: String, approve: Boolean, note: String) {
        viewModelScope.launch {
            val status = if (approve) PartnerStatus.APPROVED else PartnerStatus.REJECTED
            val res = firestoreRepository.moderatePartnerRequest(requestId, status, note)
            res.onSuccess {
                _uiState.update {
                    it.copy(
                        snackbarMessage = if (approve) "प्रायोजकत्व मंजूर व सक्रिय झाले!" else "विनंती सुधारणेसाठी परत पाठवली."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbarMessage = err.message ?: "स्थिती बदलताना त्रुटी आली.")
                }
            }
        }
    }

    fun deletePartnerRequest(requestId: String) {
        viewModelScope.launch {
            firestoreRepository.deletePartnerRequest(requestId)
        }
    }

    // --- AMBIENT MUSIC & VOICE PREFERENCES ---

    fun setAmbientMusicEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAmbientMusicEnabled(enabled) }
    }

    fun setAmbientMusicStyle(style: AmbientMusicStyle) {
        viewModelScope.launch { preferencesRepository.setAmbientMusicStyle(style) }
    }

    fun setAmbientVolume(volume: Float) {
        viewModelScope.launch { preferencesRepository.setAmbientVolume(volume) }
    }

    fun setVoicePersona(persona: GitaVoicePersona) {
        viewModelScope.launch { preferencesRepository.setVoicePersona(persona) }
    }

    fun setAutoAdvance(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoAdvance(enabled) }
    }

    fun setDarkSandhyaTheme(dark: Boolean) {
        viewModelScope.launch { preferencesRepository.setDarkSandhyaTheme(dark) }
    }

    fun updateDailyReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.setDailyReminder(enabled, hour, minute)
            if (enabled) {
                DailySadhanaReminderScheduler.scheduleDailyReminder(appContext, hour, minute)
                val timeLabel = formatReminderTimeMarathi(hour, minute)
                _uiState.update {
                    it.copy(snackbarMessage = "दैनिक साधना स्मरणपत्र $timeLabel ला सेट झाले!")
                }
            } else {
                DailySadhanaReminderScheduler.cancelDailyReminder(appContext)
                _uiState.update {
                    it.copy(snackbarMessage = "दैनिक स्मरणपत्र बंद केले.")
                }
            }
        }
    }

    fun sendTestReminderNotification() {
        val posted = DailySadhanaReminderScheduler.postDailySadhanaNotification(
            context = appContext,
            isTestPreview = true
        )
        _uiState.update {
            it.copy(
                snackbarMessage = if (posted) {
                    "चाचणी साधना सूचना पाठवली गेली!"
                } else {
                    "सूचना पाठवण्यासाठी कृपया Notification परवानगी द्या."
                }
            )
        }
    }

    private fun formatReminderTimeMarathi(hour: Int, minute: Int): String {
        val period = if (hour < 12) "सकाळी" else "संध्याकाळी"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return "$period $displayHour:${minute.toString().padStart(2, '0')}"
    }

    override fun onCleared() {
        super.onCleared()
        stopProgressTicker()
        voiceEngine.release()
        Log.d(TAG, "GitaViewModel cleared and voice playback released.")
    }

    class Factory(
        private val context: Context,
        private val isAuthenticated: Boolean,
        private val ambientEngine: IndianClassicalAmbientEngine,
        private val adMobManager: AdMobManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            val cacheRepo = GitaCacheRepository(appCtx)
            return GitaViewModel(
                appContext = appCtx,
                isAuthenticated = isAuthenticated,
                firestoreRepository = GitaFirestoreRepository(appCtx),
                aiRepository = GitaAiRepository(),
                cacheRepository = cacheRepo,
                shlokaCache = ShlokaLocalCache(appCtx),
                preferencesRepository = PreferencesRepository(appCtx),
                voiceEngine = GitaStoryVoiceEngine(appCtx, cacheRepo),
                ambientEngine = ambientEngine,
                adMobManager = adMobManager
            ) as T
        }
    }
}
