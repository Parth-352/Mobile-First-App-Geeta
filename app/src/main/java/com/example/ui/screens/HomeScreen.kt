package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChapterInfo
import com.example.data.CuratedShlokaCatalog
import com.example.data.ShlokaContent
import com.example.data.ShlokaPreview
import com.example.data.UserAudioPreferences
import com.example.data.UserBookmark

private const val TOTAL_GITA_VERSES = 700

@Composable
fun HomeScreen(
    selectedChapter: Int?,
    generatedShlokas: Map<String, ShlokaContent>,
    chapterPreviews: Map<Int, Map<Int, ShlokaPreview>>,
    isLoadingChapterPreviews: Boolean,
    bookmarks: List<UserBookmark>,
    preferences: UserAudioPreferences,
    completedShlokaIds: Set<String>,
    loadingShlokaId: String?,
    shlokaGenError: String?,
    onSelectChapter: (Int?) -> Unit,
    onOpenVerse: (chapter: Int, verse: Int, autoPlaySanskrit: Boolean) -> Unit,
    onToggleShlokaCompleted: (chapter: Int, verse: Int) -> Unit,
    onLoadMorePreviews: (chapter: Int, upToVerse: Int) -> Unit,
    onShareShloka: (ShlokaContent) -> Unit,
    onDismissGenError: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedChapter != null) {
        ChapterChecklistScreen(
            chapter = CuratedShlokaCatalog.findChapterInfo(selectedChapter),
            generatedShlokas = generatedShlokas,
            chapterPreviews = chapterPreviews[selectedChapter].orEmpty(),
            isLoadingPreviews = isLoadingChapterPreviews,
            bookmarks = bookmarks,
            completedShlokaIds = completedShlokaIds,
            loadingShlokaId = loadingShlokaId,
            shlokaGenError = shlokaGenError,
            onBack = { onSelectChapter(null) },
            onOpenVerse = onOpenVerse,
            onToggleShlokaCompleted = onToggleShlokaCompleted,
            onLoadMorePreviews = onLoadMorePreviews,
            onDismissGenError = onDismissGenError,
            modifier = modifier
        )
        return
    }

    val dailyShloka = CuratedShlokaCatalog.curatedShlokas.first()

    // Fast O(N) zero-regex chapter completion tally
    val completedCountByChapter = remember(completedShlokaIds) {
        val counts = HashMap<Int, Int>(18)
        for (id in completedShlokaIds) {
            if (id.startsWith("ch")) {
                val underscore = id.indexOf("_v")
                if (underscore > 2) {
                    val ch = id.substring(2, underscore).toIntOrNull()
                    if (ch != null) {
                        counts[ch] = (counts[ch] ?: 0) + 1
                    }
                }
            }
        }
        counts
    }

    val completedChaptersCount = remember(completedCountByChapter) {
        CuratedShlokaCatalog.chapters.count { ch ->
            (completedCountByChapter[ch.number] ?: 0) >= ch.totalVerses
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_chapter_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Daily Sadhana Streak + Overall Progress + Quick Play Strip
        item(key = "sadhana_daily_strip") {
            DailySadhanaAndShlokaCard(
                shloka = dailyShloka,
                streakDays = preferences.effectiveStreakDays,
                isTodayDone = preferences.isTodaySadhanaDone,
                totalCompletedVerses = completedShlokaIds.size,
                onOpen = { onOpenVerse(dailyShloka.chapter, dailyShloka.verse, false) },
                onListenNow = { onOpenVerse(dailyShloka.chapter, dailyShloka.verse, true) },
                onShare = { onShareShloka(dailyShloka) }
            )
        }

        // Section Heading with Overall Chapter Completion Counter
        item(key = "chapters_heading") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "अध्याय (१८)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (completedChaptersCount > 0) {
                        "$completedChaptersCount/१८ अध्याय पूर्ण"
                    } else {
                        "${completedShlokaIds.size}/$TOTAL_GITA_VERSES श्लोक पूर्ण"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Clean Material 3 Chapter Cards with Progress Ring, Progress Bar & Exact Completion Count BEFORE Clicking
        items(CuratedShlokaCatalog.chapters, key = { it.number }) { chapter ->
            val completedInChapter = completedCountByChapter[chapter.number] ?: 0
            ChapterListCard(
                chapter = chapter,
                completedCount = completedInChapter,
                onClick = { onSelectChapter(chapter.number) }
            )
        }
    }
}

@Composable
private fun DailySadhanaAndShlokaCard(
    shloka: ShlokaContent,
    streakDays: Int,
    isTodayDone: Boolean,
    totalCompletedVerses: Int,
    onOpen: () -> Unit,
    onListenNow: () -> Unit,
    onShare: () -> Unit
) {
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_shloka_hero_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isTodayDone) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                    },
                    modifier = Modifier.testTag("sadhana_streak_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (isTodayDone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (streakDays > 0) "$streakDays दिवस साधना" else "आजची साधना सुरू करा",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isTodayDone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "$totalCompletedVerses / $TOTAL_GITA_VERSES पूर्ण",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = shloka.sanskritDevanagari.lineSequence().firstOrNull().orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "आजचा श्लोक • अध्याय ${shloka.chapter}.${shloka.verse} • ${shloka.themeTagMarathi}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hero_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.cd_share_shloka),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                FilledIconButton(
                    onClick = onListenNow,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("hero_listen_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "आजचा श्लोक ऐका"
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterListCard(
    chapter: ChapterInfo,
    completedCount: Int,
    onClick: () -> Unit
) {
    val rawProgress = if (chapter.totalVerses > 0) {
        (completedCount.toFloat() / chapter.totalVerses.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val percent = (rawProgress * 100f).toInt()
    val isChapterDone = completedCount >= chapter.totalVerses
    val visualRingProgress = if (completedCount > 0) rawProgress.coerceAtLeast(0.09f) else 0f

    val animatedSweep by animateFloatAsState(
        targetValue = visualRingProgress * 360f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "chapter_ring_${chapter.number}"
    )
    val animatedBar by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "chapter_bar_${chapter.number}"
    )

    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val activeArcColor = if (isChapterDone) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isChapterDone -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                completedCount > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chapter_card_${chapter.number}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Symbolic Chapter Icon nested inside Circular Progress Ring
            Box(
                modifier = Modifier.size(50.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 3.2.dp.toPx()
                    drawCircle(
                        color = trackColor,
                        style = Stroke(width = strokePx)
                    )
                    if (animatedSweep > 0.5f) {
                        drawArc(
                            color = activeArcColor,
                            startAngle = -90f,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (isChapterDone) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isChapterDone) Icons.Filled.CheckCircle else chapterSymbolicIcon(chapter.number),
                        contentDescription = null,
                        tint = if (isChapterDone) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Chapter Title + Live Linear Progress Bar + Exact Completion Badge
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${chapter.number}. ${chapter.nameMarathi}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isChapterDone -> MaterialTheme.colorScheme.secondaryContainer
                            completedCount > 0 -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        }
                    ) {
                        Text(
                            text = if (isChapterDone) "पूर्ण ✓" else "$completedCount/${chapter.totalVerses}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isChapterDone -> MaterialTheme.colorScheme.onSecondaryContainer
                                completedCount > 0 -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Compact Linear Progress Strip visible right before clicking the chapter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { animatedBar },
                        color = activeArcColor,
                        trackColor = trackColor.copy(alpha = 0.55f),
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (completedCount > 0) activeArcColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "अध्याय ${chapter.number} उघडा",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun chapterSymbolicIcon(chapterNumber: Int): ImageVector = when (chapterNumber) {
    1 -> Icons.Filled.Shield
    2 -> Icons.Filled.Balance
    3 -> Icons.Filled.Handyman
    4 -> Icons.Filled.Lightbulb
    5 -> Icons.Filled.Spa
    6 -> Icons.Filled.SelfImprovement
    7 -> Icons.Filled.AutoAwesome
    8 -> Icons.Filled.AllInclusive
    9 -> Icons.Filled.Diamond
    10 -> Icons.Filled.Flare
    11 -> Icons.Filled.WbSunny
    12 -> Icons.Filled.Favorite
    13 -> Icons.Filled.Psychology
    14 -> Icons.Filled.Tune
    15 -> Icons.Filled.Park
    16 -> Icons.Filled.EmojiEvents
    17 -> Icons.Filled.VolunteerActivism
    else -> Icons.Filled.WorkspacePremium
}
