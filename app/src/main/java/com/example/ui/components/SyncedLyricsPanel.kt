package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NarrationStage
import com.example.data.ShlokaContent
import com.example.data.VoicePlaybackStatus
import com.example.ui.theme.DarkSaffronContainer
import com.example.ui.theme.LuminousSaffron
import com.example.ui.theme.SandhyaElevated
import com.example.ui.theme.SandhyaOutline
import com.example.ui.theme.SandhyaSurface
import com.example.ui.theme.WarmGoldAccent
import com.example.ui.theme.WarmParchmentText
import com.example.ui.theme.WarmStoneMuted

data class SyncedLyricLine(
    val text: String,
    val tag: String? = null,
    val subtitle: String? = null
)

/**
 * Splits a shloka's active narration stage into natural, readable synced lyric lines
 * aligned proportionally with the spoken Gemini TTS recitation.
 */
fun buildStageLyricLines(shloka: ShlokaContent, stage: NarrationStage): List<SyncedLyricLine> {
    val resolvedStage = if (stage == NarrationStage.IDLE) NarrationStage.SANSKRIT else stage
    return when (resolvedStage) {
        NarrationStage.SANSKRIT -> {
            val sanskritLines = shloka.sanskritDevanagari
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val translitLines = shloka.transliteration
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            sanskritLines.mapIndexed { idx, line ->
                SyncedLyricLine(
                    text = line,
                    subtitle = translitLines.getOrNull(idx)
                )
            }
        }

        NarrationStage.MARATHI_MEANING -> buildList {
            splitMarathiSentences(shloka.marathiMeaning).forEachIndexed { idx, sentence ->
                add(
                    SyncedLyricLine(
                        text = sentence,
                        tag = if (idx == 0) "मराठी भावार्थ" else null
                    )
                )
            }
            shloka.keyTeachings.forEachIndexed { idx, point ->
                add(
                    SyncedLyricLine(
                        text = point,
                        tag = "शिकवण ${idx + 1}"
                    )
                )
            }
        }

        NarrationStage.SEEKH_AND_EXAMPLES -> buildList {
            add(SyncedLyricLine(text = shloka.seekhStory.title, tag = "बोधकथा"))
            splitMarathiSentences(shloka.seekhStory.setup).forEach { sentence ->
                add(SyncedLyricLine(text = sentence))
            }
            splitMarathiSentences(shloka.seekhStory.turningPoint).forEachIndexed { idx, sentence ->
                add(
                    SyncedLyricLine(
                        text = sentence,
                        tag = if (idx == 0) "महत्त्वाचे वळण" else null
                    )
                )
            }
            add(
                SyncedLyricLine(
                    text = shloka.seekhStory.moralLesson,
                    tag = "मुख्य शिकवण (Seekh)"
                )
            )
            shloka.realLifeExamples.forEach { ex ->
                add(
                    SyncedLyricLine(
                        text = "${ex.situation} ${ex.gitaApplication}",
                        tag = ex.domainLabel,
                        subtitle = ex.outcome
                    )
                )
            }
        }

        NarrationStage.IDLE -> emptyList()
    }
}

private fun splitMarathiSentences(paragraph: String): List<String> {
    val clean = paragraph.trim()
    if (clean.isEmpty()) return emptyList()
    val parts = clean
        .split(Regex("(?<=[।.?!])\\s+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    return if (parts.isEmpty()) listOf(clean) else parts
}

fun findActiveLyricIndex(lines: List<SyncedLyricLine>, progress: Float): Int {
    if (lines.isEmpty()) return -1
    val weights = lines.map { it.text.length.coerceAtLeast(14).toFloat() }
    val total = weights.sum().coerceAtLeast(1f)
    val target = progress.coerceIn(0f, 0.999f) * total
    var acc = 0f
    lines.indices.forEach { i ->
        acc += weights[i]
        if (target <= acc) return i
    }
    return lines.lastIndex
}

fun startFractionForLyricIndex(lines: List<SyncedLyricLine>, index: Int): Float {
    if (lines.isEmpty() || index <= 0) return 0f
    val weights = lines.map { it.text.length.coerceAtLeast(14).toFloat() }
    val total = weights.sum().coerceAtLeast(1f)
    val before = weights.take(index.coerceAtMost(lines.lastIndex)).sum()
    return (before / total).coerceIn(0f, 0.96f)
}

/**
 * Compact YouTube Music-style live caption pill that appears ONLY when a recitation line
 * is actively being spoken. Tapping it opens the full synced Lyrics sheet.
 */
@Composable
fun LiveReadingLineBanner(
    visible: Boolean,
    activeLine: SyncedLyricLine?,
    onOpenFullLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && activeLine != null,
        enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 3 },
        exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 3 },
        modifier = modifier
    ) {
        Surface(
            onClick = onOpenFullLyrics,
            shape = RoundedCornerShape(18.dp),
            color = SandhyaSurface.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, LuminousSaffron.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_reading_line_banner")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = WarmGoldAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = activeLine?.tag ?: "आता सुरू असलेली ओळ • पूर्ण शब्द पहा",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmGoldAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedContent(
                    targetState = activeLine?.text.orEmpty(),
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 4 }) togetherWith
                            (fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 4 })
                    },
                    label = "live_caption_text"
                ) { currentText ->
                    Text(
                        text = currentText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 24.sp
                        ),
                        color = WarmParchmentText,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/**
 * Full YouTube Music-style synced karaoke lyrics view that opens on user tap.
 * Auto-scrolls to the active spoken line, dims past/upcoming lines for focus,
 * and allows tapping any line to seek straight to that point in the audio.
 */
@Composable
fun SyncedLyricsPanel(
    shloka: ShlokaContent,
    selectedLyricsStage: NarrationStage,
    activePlaybackStage: NarrationStage,
    playbackStatus: VoicePlaybackStatus,
    playbackProgress: Float,
    onSelectLyricsStage: (NarrationStage) -> Unit,
    onPlayStage: (NarrationStage) -> Unit,
    onSeekToFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = remember(shloka.id, selectedLyricsStage) {
        buildStageLyricLines(shloka, selectedLyricsStage)
    }

    val isThisStageActive = activePlaybackStage == selectedLyricsStage &&
        (playbackStatus == VoicePlaybackStatus.PLAYING || playbackStatus == VoicePlaybackStatus.PAUSED)
    val isThisStagePlaying = activePlaybackStage == selectedLyricsStage &&
        playbackStatus == VoicePlaybackStatus.PLAYING

    val activeIndex = if (isThisStageActive) {
        findActiveLyricIndex(lines, playbackProgress)
    } else {
        -1
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex, selectedLyricsStage) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem(
                index = (activeIndex - 1).coerceAtLeast(0)
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("synced_lyrics_panel")
    ) {
        // Stage selector chips at the top of the Lyrics sheet
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val stages = listOf(
                NarrationStage.SANSKRIT to "१. संस्कृत",
                NarrationStage.MARATHI_MEANING to "२. अर्थ",
                NarrationStage.SEEKH_AND_EXAMPLES to "३. बोधकथा"
            )
            stages.forEach { (stage, label) ->
                val isSelected = selectedLyricsStage == stage
                Surface(
                    onClick = { onSelectLyricsStage(stage) },
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) LuminousSaffron else SandhyaElevated,
                    border = if (isSelected) null else BorderStroke(1.dp, SandhyaOutline),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .testTag("lyrics_stage_tab_${stage.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) Color(0xFF2B0E00) else WarmParchmentText,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // If this stage is not playing yet, show a subtle 1-tap play prompt inside Lyrics
        if (!isThisStageActive) {
            Surface(
                onClick = { onPlayStage(selectedLyricsStage) },
                shape = RoundedCornerShape(14.dp),
                color = DarkSaffronContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, LuminousSaffron.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("lyrics_start_stage_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(LuminousSaffron),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF2B0E00),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "या भागाचे पठण सुरू करा — वाचताना ओळ आपोआप उजळेल",
                        style = MaterialTheme.typography.labelMedium,
                        color = WarmParchmentText,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(lines, key = { idx, _ -> "${selectedLyricsStage.name}_$idx" }) { idx, line ->
                val isCurrent = idx == activeIndex
                val isPast = activeIndex >= 0 && idx < activeIndex

                val textColor by animateColorAsState(
                    targetValue = when {
                        isCurrent -> WarmParchmentText
                        isThisStagePlaying && isPast -> WarmStoneMuted.copy(alpha = 0.48f)
                        isThisStagePlaying -> WarmStoneMuted.copy(alpha = 0.36f)
                        else -> WarmParchmentText.copy(alpha = 0.84f)
                    },
                    animationSpec = tween(260),
                    label = "lyric_color_$idx"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isCurrent) 1.03f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "lyric_scale_$idx"
                )
                val rowBg by animateColorAsState(
                    targetValue = if (isCurrent) {
                        DarkSaffronContainer.copy(alpha = 0.45f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(260),
                    label = "lyric_bg_$idx"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .clickable {
                            if (isThisStageActive) {
                                onSeekToFraction(startFractionForLyricIndex(lines, idx))
                            } else {
                                onPlayStage(selectedLyricsStage)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("lyric_line_$idx"),
                    verticalAlignment = Alignment.Top
                ) {
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp, end = 10.dp)
                                .width(4.dp)
                                .height(26.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(WarmGoldAccent)
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (!line.tag.isNullOrBlank()) {
                            Text(
                                text = line.tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) WarmGoldAccent else LuminousSaffron.copy(alpha = 0.72f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = line.text,
                            style = if (selectedLyricsStage == NarrationStage.SANSKRIT) {
                                MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    lineHeight = 32.sp
                                )
                            } else {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    lineHeight = 27.sp
                                )
                            },
                            color = textColor
                        )
                        if (!line.subtitle.isNullOrBlank()) {
                            Text(
                                text = line.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) WarmGoldAccent.copy(alpha = 0.85f) else WarmStoneMuted.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = null,
                        tint = WarmStoneMuted.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "कोणत्याही ओळीवर टॅप करून थेट तेथून ऐका",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmStoneMuted.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}
