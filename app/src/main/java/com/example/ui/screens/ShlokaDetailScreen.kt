package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import com.example.R
import com.example.data.NarrationStage
import com.example.data.PartnerRequest
import com.example.data.ShlokaContent
import com.example.data.UserAudioPreferences
import com.example.data.UserBookmark
import com.example.data.VoicePlaybackStatus
import com.example.ui.components.CompactMiniPlayerBar
import com.example.ui.components.DiyaGlowAudioVisualizer
import com.example.ui.components.LiveReadingLineBanner
import com.example.ui.components.ReflectionAndPatronSheetContent
import com.example.ui.components.StoryAndExamplesSheetContent
import com.example.ui.components.SyncedLyricLine
import com.example.ui.components.SyncedLyricsPanel
import com.example.ui.components.buildStageLyricLines
import com.example.ui.components.findActiveLyricIndex
import com.example.ui.theme.DarkSaffronContainer
import com.example.ui.theme.LuminousSaffron
import com.example.ui.theme.SandhyaBackground
import com.example.ui.theme.SandhyaElevated
import com.example.ui.theme.SandhyaOutline
import com.example.ui.theme.SandhyaSurface
import com.example.ui.theme.SoftJade
import com.example.ui.theme.WarmGoldAccent
import com.example.ui.theme.WarmParchmentText
import com.example.ui.theme.WarmStoneMuted
import com.example.viewmodel.VoiceUiState

private enum class PlayerModeTab(val labelMarathi: String, val tag: String) {
    PLAYER("ऐका", "drawer_tab_player"),
    LYRICS("शब्द", "drawer_tab_lyrics"),
    STORY("कथा", "drawer_tab_story"),
    REFLECTION("मनन", "drawer_tab_reflection")
}

@Composable
fun ShlokaDetailScreen(
    shloka: ShlokaContent,
    bookmark: UserBookmark?,
    isCompleted: Boolean,
    voiceState: VoiceUiState,
    preferences: UserAudioPreferences,
    patronSponsor: PartnerRequest?,
    onBack: () -> Unit,
    onPlayStage: (NarrationStage) -> Unit,
    onSeekVoice: (Float) -> Unit,
    onStopVoice: () -> Unit,
    onToggleBookmark: () -> Unit,
    onMarkCompleted: () -> Unit,
    onShareShloka: () -> Unit,
    onSaveNote: (String) -> Unit,
    onOpenSoundSettings: () -> Unit,
    embeddedInScaffold: Boolean = false
) {
    var activeTab by remember(shloka.id) { mutableStateOf(PlayerModeTab.PLAYER) }
    var lyricsStage by remember(shloka.id) { mutableStateOf(NarrationStage.SANSKRIT) }
    var noteText by remember(shloka.id, bookmark?.personalNote) {
        mutableStateOf(bookmark?.personalNote ?: "")
    }
    var selectedExampleIndex by remember(shloka.id) { mutableIntStateOf(0) }

    val isActiveForThisShloka = voiceState.activeShlokaId == shloka.id
    val activeStage = if (isActiveForThisShloka) voiceState.stage else NarrationStage.IDLE
    val activeStatus = if (isActiveForThisShloka) voiceState.status else VoicePlaybackStatus.STOPPED
    val playbackProgress = if (isActiveForThisShloka) voiceState.playbackProgress else 0f
    val positionMs = if (isActiveForThisShloka) voiceState.positionMs else 0
    val durationMs = if (isActiveForThisShloka) voiceState.durationMs else 0
    val errorMessage = if (isActiveForThisShloka) voiceState.errorMessage else null

    val isPlaying = activeStatus == VoicePlaybackStatus.PLAYING
    val isPreparing = activeStatus == VoicePlaybackStatus.PREPARING
    val displayStage = if (activeStage == NarrationStage.IDLE) NarrationStage.SANSKRIT else activeStage

    LaunchedEffect(activeStage) {
        if (activeStage != NarrationStage.IDLE) {
            lyricsStage = activeStage
        }
    }

    BackHandler {
        if (activeTab != PlayerModeTab.PLAYER) {
            activeTab = PlayerModeTab.PLAYER
        } else {
            onBack()
        }
    }

    var isScrubbingRing by remember(shloka.id) { mutableStateOf(false) }
    var scrubPreviewFraction by remember(shloka.id) { mutableFloatStateOf(0f) }

    // Build currently spoken line for live single-line caption (updates live even while scrubbing the circular ring!)
    val currentStageLines = remember(shloka.id, displayStage) {
        buildStageLyricLines(shloka, displayStage)
    }
    val effectiveLyricProgress = if (isScrubbingRing) scrubPreviewFraction else playbackProgress
    val activeLineIndex = if (isPlaying || isScrubbingRing) {
        findActiveLyricIndex(currentStageLines, effectiveLyricProgress)
    } else {
        -1
    }
    val currentlySpokenLine = currentStageLines.getOrNull(activeLineIndex)

    // Breathing twilight ambient aura behind the circular Diya medallion
    val auraTransition = rememberInfiniteTransition(label = "sanctum_aura")
    val auraPulse by auraTransition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        SandhyaSurface,
                        SandhyaBackground,
                        SandhyaBackground
                    )
                )
            )
            .drawBehind {
                val glowCenter = Offset(size.width * 0.5f, size.height * 0.36f)
                val glowRadius = size.minDimension * if (isPlaying) 0.85f else 0.65f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            LuminousSaffron.copy(alpha = if (isPlaying) auraPulse else 0.14f),
                            DarkSaffronContainer.copy(alpha = if (isPlaying) 0.28f else 0.12f),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = glowRadius
                    ),
                    center = glowCenter,
                    radius = glowRadius
                )
            }
            .statusBarsPadding()
            .then(if (embeddedInScaffold) Modifier else Modifier.navigationBarsPadding())
            .testTag("shloka_detail_player")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center)
        ) {
            // 1. Minimal Glassmorphic Top Header
            SanctumPlayerHeader(
                chapter = shloka.chapter,
                verse = shloka.verse,
                voicePersonaLabel = preferences.voicePersona.labelMarathi,
                ambientEnabled = preferences.ambientMusicEnabled,
                onBack = {
                    if (activeTab != PlayerModeTab.PLAYER) {
                        activeTab = PlayerModeTab.PLAYER
                    } else {
                        onBack()
                    }
                },
                onOpenSoundSettings = onOpenSoundSettings
            )

            // 2. Top Segmented Mode Pill (ऐका • शब्द • कथा • मनन) — Zero double bottom bar!
            PlayerModeSegmentedPill(
                activeTab = activeTab,
                onSelectTab = { clicked ->
                    if (clicked == PlayerModeTab.LYRICS) {
                        lyricsStage = displayStage
                    }
                    activeTab = clicked
                },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )

            // 3. Fluid Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { if (forward) it / 8 else -it / 8 }) togetherWith
                            (fadeOut(tween(170)) + slideOutHorizontally(tween(190)) { if (forward) -it / 10 else it / 10 })
                    },
                    label = "sanctum_player_mode"
                ) { tab ->
                    when (tab) {
                        PlayerModeTab.PLAYER -> {
                            SanctumPlayerMainDeck(
                                shloka = shloka,
                                bookmark = bookmark,
                                isCompleted = isCompleted,
                                activeStage = activeStage,
                                displayStage = displayStage,
                                isPlaying = isPlaying,
                                isPreparing = isPreparing,
                                playbackProgress = playbackProgress,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                errorMessage = errorMessage,
                                currentlySpokenLine = currentlySpokenLine,
                                isScrubbingRing = isScrubbingRing,
                                scrubPreviewFraction = scrubPreviewFraction,
                                onScrubStateChange = { dragging, fraction ->
                                    isScrubbingRing = dragging
                                    scrubPreviewFraction = fraction
                                },
                                onOpenLyrics = {
                                    lyricsStage = displayStage
                                    activeTab = PlayerModeTab.LYRICS
                                },
                                onPlayStage = onPlayStage,
                                onPlayPauseMain = { onPlayStage(displayStage) },
                                onSeekVoice = onSeekVoice,
                                onRewind5Sec = {
                                    if (durationMs > 0) {
                                        val nextFrac = ((positionMs - 5_000).coerceAtLeast(0).toFloat() / durationMs.toFloat())
                                        onSeekVoice(nextFrac)
                                    } else {
                                        onPlayStage(displayStage)
                                    }
                                },
                                onPrevStage = { onPlayStage(previousStageOf(displayStage)) },
                                onNextStage = { onPlayStage(nextStageOrWrap(displayStage)) },
                                onStopVoice = onStopVoice,
                                onToggleBookmark = onToggleBookmark,
                                onMarkCompleted = onMarkCompleted,
                                onShareShloka = onShareShloka
                            )
                        }

                        PlayerModeTab.LYRICS -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                CompactMiniPlayerBar(
                                    shloka = shloka,
                                    stageLabel = stageLabelMarathi(displayStage),
                                    isPlaying = isPlaying,
                                    isPreparing = isPreparing,
                                    playbackProgress = playbackProgress,
                                    onTapBar = { activeTab = PlayerModeTab.PLAYER },
                                    onPlayPause = { onPlayStage(displayStage) }
                                )
                                SyncedLyricsPanel(
                                    shloka = shloka,
                                    selectedLyricsStage = lyricsStage,
                                    activePlaybackStage = activeStage,
                                    playbackStatus = activeStatus,
                                    playbackProgress = playbackProgress,
                                    onSelectLyricsStage = { lyricsStage = it },
                                    onPlayStage = onPlayStage,
                                    onSeekToFraction = onSeekVoice,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        PlayerModeTab.STORY -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                CompactMiniPlayerBar(
                                    shloka = shloka,
                                    stageLabel = stageLabelMarathi(displayStage),
                                    isPlaying = isPlaying,
                                    isPreparing = isPreparing,
                                    playbackProgress = playbackProgress,
                                    onTapBar = { activeTab = PlayerModeTab.PLAYER },
                                    onPlayPause = { onPlayStage(displayStage) }
                                )
                                StoryAndExamplesSheetContent(
                                    shloka = shloka,
                                    selectedExampleIndex = selectedExampleIndex,
                                    onSelectExample = { selectedExampleIndex = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        PlayerModeTab.REFLECTION -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                CompactMiniPlayerBar(
                                    shloka = shloka,
                                    stageLabel = stageLabelMarathi(displayStage),
                                    isPlaying = isPlaying,
                                    isPreparing = isPreparing,
                                    playbackProgress = playbackProgress,
                                    onTapBar = { activeTab = PlayerModeTab.PLAYER },
                                    onPlayPause = { onPlayStage(displayStage) }
                                )
                                ReflectionAndPatronSheetContent(
                                    noteText = noteText,
                                    onNoteChange = { noteText = it.take(500) },
                                    onSaveNote = { onSaveNote(noteText) },
                                    patronSponsor = patronSponsor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SanctumPlayerHeader(
    chapter: Int,
    verse: Int,
    voicePersonaLabel: String,
    ambientEnabled: Boolean,
    onBack: () -> Unit,
    onOpenSoundSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = SandhyaElevated.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, SandhyaOutline.copy(alpha = 0.5f)),
            modifier = Modifier
                .size(48.dp)
                .testTag("detail_back_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = WarmParchmentText,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        ) {
            Text(
                text = "अध्याय $chapter • श्लोक $verse",
                style = MaterialTheme.typography.titleSmall,
                color = WarmParchmentText,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = voicePersonaLabel,
                style = MaterialTheme.typography.labelSmall,
                color = WarmGoldAccent.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            onClick = onOpenSoundSettings,
            shape = CircleShape,
            color = if (ambientEnabled) {
                DarkSaffronContainer.copy(alpha = 0.85f)
            } else {
                SandhyaElevated.copy(alpha = 0.72f)
            },
            border = BorderStroke(
                1.dp,
                if (ambientEnabled) WarmGoldAccent.copy(alpha = 0.55f) else SandhyaOutline.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag("player_sound_settings_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (ambientEnabled) Icons.Filled.MusicNote else Icons.Filled.Tune,
                    contentDescription = stringResource(R.string.cd_ambient_music),
                    tint = if (ambientEnabled) WarmGoldAccent else WarmParchmentText,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayerModeSegmentedPill(
    activeTab: PlayerModeTab,
    onSelectTab: (PlayerModeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SandhyaElevated.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, SandhyaOutline.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PlayerModeTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = RoundedCornerShape(20.dp),
                    color = if (selected) LuminousSaffron else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .testTag(tab.tag)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = tab.labelMarathi,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) SandhyaBackground else WarmStoneMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SanctumPlayerMainDeck(
    shloka: ShlokaContent,
    bookmark: UserBookmark?,
    isCompleted: Boolean,
    activeStage: NarrationStage,
    displayStage: NarrationStage,
    isPlaying: Boolean,
    isPreparing: Boolean,
    playbackProgress: Float,
    positionMs: Int,
    durationMs: Int,
    errorMessage: String?,
    currentlySpokenLine: SyncedLyricLine?,
    isScrubbingRing: Boolean,
    scrubPreviewFraction: Float,
    onScrubStateChange: (isDragging: Boolean, fraction: Float) -> Unit,
    onOpenLyrics: () -> Unit,
    onPlayStage: (NarrationStage) -> Unit,
    onPlayPauseMain: () -> Unit,
    onSeekVoice: (Float) -> Unit,
    onRewind5Sec: () -> Unit,
    onPrevStage: () -> Unit,
    onNextStage: () -> Unit,
    onStopVoice: () -> Unit,
    onToggleBookmark: () -> Unit,
    onMarkCompleted: () -> Unit,
    onShareShloka: () -> Unit
) {
    val shownProgress = (if (isScrubbingRing) scrubPreviewFraction else playbackProgress).coerceIn(0f, 1f)
    val displayedPositionMs = if (isScrubbingRing) {
        (scrubPreviewFraction * durationMs).toInt().coerceIn(0, durationMs)
    } else {
        positionMs
    }

    val medallionScale by animateFloatAsState(
        targetValue = when {
            isScrubbingRing -> 1.03f
            isPlaying -> 1.01f
            else -> 0.97f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "medallion_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Primary Interactive 360° Circular Scrubber Ring + Sacred Diya Medallion
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            InteractiveCircularDiyaScrubber(
                progress = shownProgress,
                isPlaying = isPlaying,
                isPreparing = isPreparing,
                isDragging = isScrubbingRing,
                canSeek = durationMs > 0,
                displayedPositionMs = displayedPositionMs,
                durationMs = durationMs,
                onScrubStart = { frac -> onScrubStateChange(true, frac) },
                onScrubMove = { frac -> onScrubStateChange(true, frac) },
                onScrubEnd = { frac ->
                    onScrubStateChange(false, frac)
                    onSeekVoice(frac)
                },
                onScrubCancel = {
                    onScrubStateChange(false, playbackProgress)
                },
                onCenterTap = onPlayPauseMain,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .widthIn(max = 296.dp)
                    .aspectRatio(1f)
                    .scale(medallionScale)
            )

            Spacer(Modifier.height(10.dp))

            // Clean integrated Stage + Live Timestamp Pill right beneath the unobstructed 360° ring
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isScrubbingRing) DarkSaffronContainer.copy(alpha = 0.92f) else SandhyaElevated.copy(alpha = 0.85f),
                border = BorderStroke(
                    1.dp,
                    if (isScrubbingRing || isPlaying) WarmGoldAccent.copy(alpha = 0.65f) else SandhyaOutline.copy(alpha = 0.6f)
                ),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = formatTimeMs(displayedPositionMs),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isScrubbingRing || isPlaying) WarmGoldAccent else WarmParchmentText
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmStoneMuted
                    )
                    Text(
                        text = if (isPreparing) "मृदू आवाज तयार होत आहे…" else stageLabelMarathi(displayStage),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPlaying || isPreparing) WarmGoldAccent else WarmParchmentText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmStoneMuted
                    )
                    Text(
                        text = formatTimeMs(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = WarmStoneMuted
                    )
                }
            }
        }

        // 2. Live Single-Line Spoken Caption — visible while reading or live-scrubbing the circular ring!
        LiveReadingLineBanner(
            visible = (isPlaying || isScrubbingRing) && currentlySpokenLine != null,
            activeLine = currentlySpokenLine,
            onOpenFullLyrics = onOpenLyrics,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // 3. Clean Editorial Title + Circular Quick Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shloka.themeTagMarathi.ifBlank { "अध्याय ${shloka.chapter} • श्लोक ${shloka.verse}" },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = WarmParchmentText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = shloka.chapterNameMarathi,
                    style = MaterialTheme.typography.bodySmall,
                    color = WarmStoneMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onMarkCompleted,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mark_shloka_completed_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "पूर्ण नोंदवा",
                        tint = if (isCompleted) SoftJade else WarmStoneMuted
                    )
                }
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_bookmark_button")
                ) {
                    Icon(
                        imageVector = if (bookmark != null) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = stringResource(R.string.cd_bookmark_toggle),
                        tint = if (bookmark != null) LuminousSaffron else WarmStoneMuted
                    )
                }
                IconButton(
                    onClick = onShareShloka,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("detail_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.cd_share_shloka),
                        tint = WarmParchmentText
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            )
        }

        // 5. Sculpted Hero Transport Control Deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onRewind5Sec,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_rewind_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay5,
                    contentDescription = "५ सेकंद मागे",
                    tint = WarmParchmentText,
                    modifier = Modifier.size(26.dp)
                )
            }

            IconButton(
                onClick = onPrevStage,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("player_prev_stage_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "मागील भाग",
                    tint = WarmParchmentText,
                    modifier = Modifier.size(34.dp)
                )
            }

            // Luminous Golden-Saffron Hero Play/Pause Orb
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .shadow(
                        elevation = if (isPlaying) 16.dp else 10.dp,
                        shape = CircleShape,
                        ambientColor = LuminousSaffron,
                        spotColor = WarmGoldAccent
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(WarmGoldAccent, LuminousSaffron)
                        )
                    )
                    .clickable(onClick = onPlayPauseMain)
                    .testTag("voice_dock_main_play"),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isPreparing -> CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                        color = SandhyaBackground
                    )
                    isPlaying -> Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = "थांबवा",
                        tint = SandhyaBackground,
                        modifier = Modifier.size(36.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "ऐका",
                        tint = SandhyaBackground,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            IconButton(
                onClick = onNextStage,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("player_next_stage_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "पुढील भाग",
                    tint = WarmParchmentText,
                    modifier = Modifier.size(34.dp)
                )
            }

            IconButton(
                onClick = onStopVoice,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("voice_dock_stop")
            ) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "बंद करा",
                    tint = if (activeStage != NarrationStage.IDLE) LuminousSaffron else WarmStoneMuted,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // 6. Clean 3-Stage Stepper Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val stages = listOf(
                NarrationStage.SANSKRIT to "१. संस्कृत",
                NarrationStage.MARATHI_MEANING to "२. अर्थ",
                NarrationStage.SEEKH_AND_EXAMPLES to "३. बोधकथा"
            )
            stages.forEach { (stage, label) ->
                val selected = activeStage == stage || (activeStage == NarrationStage.IDLE && stage == NarrationStage.SANSKRIT)
                Surface(
                    onClick = { onPlayStage(stage) },
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) DarkSaffronContainer.copy(alpha = 0.85f) else SandhyaElevated.copy(alpha = 0.55f),
                    border = BorderStroke(
                        1.dp,
                        if (selected) WarmGoldAccent.copy(alpha = 0.7f) else SandhyaOutline.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("voice_dock_stage_${stage.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) WarmGoldAccent else WarmStoneMuted,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Primary 360° Interactive Circular Audio Scrubber surrounding the Sacred Diya Medallion.
 *
 * Supports:
 * - Tapping anywhere along the circular ring to jump forward or backward immediately.
 * - Dragging smoothly clockwise (forward) or counter-clockwise (backward) with 12 o'clock
 *   wrap-around clamping so progress never snaps from 99% to 1% or vice versa.
 * - Tapping the inner Diya disc to toggle play/pause.
 * - Glowing golden thumb orb, subtle 12-point dial ticks, live scrubbing timestamp pill,
 *   tactile haptics, and accessibility `setProgress` semantics.
 */
@Composable
private fun InteractiveCircularDiyaScrubber(
    progress: Float,
    isPlaying: Boolean,
    isPreparing: Boolean,
    isDragging: Boolean,
    canSeek: Boolean,
    displayedPositionMs: Int,
    durationMs: Int,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onScrubCancel: () -> Unit,
    onCenterTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val currentCanSeek by rememberUpdatedState(canSeek)
    val currentOnScrubStart by rememberUpdatedState(onScrubStart)
    val currentOnScrubMove by rememberUpdatedState(onScrubMove)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val currentOnScrubCancel by rememberUpdatedState(onScrubCancel)
    val currentOnCenterTap by rememberUpdatedState(onCenterTap)

    val animatedTrackWidth by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 6.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ring_track_width"
    )
    val animatedThumbRadius by animateDpAsState(
        targetValue = if (isDragging) 11.5.dp else 8.5.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ring_thumb_radius"
    )

    val clampedProgress = progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clampedProgress, 0f..1f)
                setProgress { targetValue ->
                    if (currentCanSeek) {
                        currentOnScrubEnd(targetValue.coerceIn(0f, 1f))
                        true
                    } else {
                        false
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val ringInsetPx = 14.dp.toPx()
                    val ringRadiusPx = (size.width.coerceAtMost(size.height) / 2f) - ringInsetPx
                    // Generous 48dp+ annular touch band around the ring so grabbing/dragging feels effortless
                    val innerRingBandRadius = (ringRadiusPx - 28.dp.toPx()).coerceAtLeast(ringRadiusPx * 0.56f)

                    val downDist = hypot(down.position.x - cx, down.position.y - cy)
                    val isRingTouch = currentCanSeek && downDist >= innerRingBandRadius

                    if (!isRingTouch) {
                        // Track tap inside the Diya core (or anywhere when audio hasn't started yet)
                        var movedTooFar = false
                        var completedTap = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                completedTap = !movedTooFar
                                break
                            }
                            if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > 20.dp.toPx()) {
                                movedTooFar = true
                            }
                        }
                        if (completedTap) {
                            currentOnCenterTap()
                        }
                        return@awaitEachGesture
                    }

                    // Ring touch: immediately seek-preview to touched angle and allow continuous back-and-forth dragging
                    down.consume()
                    var lastRawFraction = offsetToRingFraction(down.position, cx, cy)
                    var accumulatedFraction = lastRawFraction
                    var hitBoundary = false

                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnScrubStart(accumulatedFraction)

                    var releasedCleanly = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            releasedCleanly = true
                            break
                        }
                        change.consume()

                        val raw = offsetToRingFraction(change.position, cx, cy)
                        var delta = raw - lastRawFraction
                        // Unwrap smoothly across 12 o'clock boundary so scrubbing back & forth never snaps
                        if (delta > 0.5f) delta -= 1f
                        if (delta < -0.5f) delta += 1f

                        val nextFraction = (accumulatedFraction + delta).coerceIn(0f, 1f)
                        val atEdge = nextFraction <= 0.001f || nextFraction >= 0.999f
                        if (atEdge && !hitBoundary) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            hitBoundary = true
                        } else if (!atEdge) {
                            hitBoundary = false
                        }

                        accumulatedFraction = nextFraction
                        lastRawFraction = raw
                        currentOnScrubMove(accumulatedFraction)
                    }

                    if (releasedCleanly) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnScrubEnd(accumulatedFraction)
                    } else {
                        currentOnScrubCancel()
                    }
                }
            }
            .testTag("player_progress_slider"),
        contentAlignment = Alignment.Center
    ) {
        // 1. Inner Circular Diya Glow Disc (spaced cleanly inside the interactive scrubber ring)
        Surface(
            shape = CircleShape,
            color = SandhyaBackground,
            shadowElevation = if (isPlaying || isDragging) 20.dp else 10.dp,
            border = BorderStroke(
                1.5.dp,
                when {
                    isDragging -> WarmGoldAccent.copy(alpha = 0.85f)
                    isPlaying -> WarmGoldAccent.copy(alpha = 0.55f)
                    else -> SandhyaOutline.copy(alpha = 0.5f)
                }
            ),
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .clip(CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                DiyaGlowAudioVisualizer(
                    isPlaying = isPlaying,
                    isPreparing = isPreparing,
                    playbackProgress = clampedProgress,
                    modifier = Modifier.fillMaxSize()
                )

                // Live floating scrub time overlay inside the Diya while actively dragging the circular ring
                AnimatedVisibility(
                    visible = isDragging && durationMs > 0,
                    enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.88f, animationSpec = tween(140)),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.9f, animationSpec = tween(150))
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = SandhyaBackground.copy(alpha = 0.88f),
                        border = BorderStroke(1.2.dp, WarmGoldAccent.copy(alpha = 0.8f)),
                        shadowElevation = 10.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = formatTimeMs(displayedPositionMs),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = WarmGoldAccent
                            )
                            Text(
                                text = "/ ${formatTimeMs(durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmStoneMuted
                            )
                        }
                    }
                }
            }
        }

        // 2. Outer Interactive 360° Scrubber Track, Active Gradient Arc & Draggable Golden Thumb Orb
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val strokePx = animatedTrackWidth.toPx()
            val ringInset = 14.dp.toPx()
            val radius = (size.minDimension / 2f) - ringInset
            val topLeft = Offset(cx - radius, cy - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Subtle 12-point sacred dial ticks along the perimeter for precision scrubbing feedback
            val tickInner = radius - strokePx * 0.85f
            val tickOuter = radius + strokePx * 0.85f
            for (i in 0 until 12) {
                val angleRad = Math.toRadians((i * 30.0) - 90.0)
                val cosA = cos(angleRad).toFloat()
                val sinA = sin(angleRad).toFloat()
                val isCardinal = i % 3 == 0
                drawLine(
                    color = if (isCardinal) WarmGoldAccent.copy(alpha = 0.35f) else SandhyaOutline.copy(alpha = 0.32f),
                    start = Offset(cx + tickInner * cosA, cy + tickInner * sinA),
                    end = Offset(cx + tickOuter * cosA, cy + tickOuter * sinA),
                    strokeWidth = if (isCardinal) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Full circular recessed track
            drawArc(
                color = if (isDragging) SandhyaOutline.copy(alpha = 0.82f) else SandhyaOutline.copy(alpha = 0.52f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Luminous active progress arc
            if (clampedProgress > 0.002f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(WarmGoldAccent, LuminousSaffron, WarmGoldAccent),
                        center = Offset(cx, cy)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * clampedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Glowing draggable thumb orb riding the circular progress tip
            if (canSeek || clampedProgress > 0.002f) {
                val thumbAngleRad = Math.toRadians((clampedProgress * 360.0) - 90.0)
                val thumbCenter = Offset(
                    x = cx + radius * cos(thumbAngleRad).toFloat(),
                    y = cy + radius * sin(thumbAngleRad).toFloat()
                )
                val thumbR = animatedThumbRadius.toPx()
                val haloR = thumbR * if (isDragging) 2.25f else 1.75f

                // Soft luminous golden halo around thumb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            WarmGoldAccent.copy(alpha = if (isDragging) 0.58f else 0.38f),
                            LuminousSaffron.copy(alpha = if (isDragging) 0.25f else 0.12f),
                            Color.Transparent
                        ),
                        center = thumbCenter,
                        radius = haloR
                    ),
                    radius = haloR,
                    center = thumbCenter
                )

                // Dark contrast bezel
                drawCircle(
                    color = SandhyaBackground,
                    radius = thumbR + 1.8.dp.toPx(),
                    center = thumbCenter
                )

                // Bright golden-saffron jewel orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(WarmParchmentText, WarmGoldAccent, LuminousSaffron),
                        center = Offset(thumbCenter.x - thumbR * 0.25f, thumbCenter.y - thumbR * 0.25f),
                        radius = thumbR * 1.35f
                    ),
                    radius = thumbR,
                    center = thumbCenter
                )
            }
        }
    }
}

private fun offsetToRingFraction(point: Offset, cx: Float, cy: Float): Float {
    val angleRad = atan2((point.y - cy).toDouble(), (point.x - cx).toDouble())
    val degFromTop = ((Math.toDegrees(angleRad) + 90.0) % 360.0 + 360.0) % 360.0
    return (degFromTop / 360.0).toFloat().coerceIn(0f, 1f)
}

private fun stageLabelMarathi(stage: NarrationStage): String = when (stage) {
    NarrationStage.SANSKRIT -> "१. संस्कृत श्लोक पठण"
    NarrationStage.MARATHI_MEANING -> "२. सोपा मराठी अर्थ"
    NarrationStage.SEEKH_AND_EXAMPLES -> "३. बोधकथा व उदाहरणे"
    NarrationStage.IDLE -> "१. संस्कृत श्लोक पठण"
}

private fun previousStageOf(stage: NarrationStage): NarrationStage = when (stage) {
    NarrationStage.SEEKH_AND_EXAMPLES -> NarrationStage.MARATHI_MEANING
    NarrationStage.MARATHI_MEANING -> NarrationStage.SANSKRIT
    NarrationStage.SANSKRIT, NarrationStage.IDLE -> NarrationStage.SEEKH_AND_EXAMPLES
}

private fun nextStageOrWrap(stage: NarrationStage): NarrationStage = when (stage) {
    NarrationStage.SANSKRIT, NarrationStage.IDLE -> NarrationStage.MARATHI_MEANING
    NarrationStage.MARATHI_MEANING -> NarrationStage.SEEKH_AND_EXAMPLES
    NarrationStage.SEEKH_AND_EXAMPLES -> NarrationStage.SANSKRIT
}

private fun formatTimeMs(ms: Int): String {
    val totalSeconds = (ms.coerceAtLeast(0)) / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
