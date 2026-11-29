package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChapterInfo
import com.example.data.CuratedShlokaCatalog
import com.example.data.ShlokaContent
import com.example.data.ShlokaPreview
import com.example.data.UserBookmark

private enum class ChecklistFilter {
    ALL,
    REMAINING,
    COMPLETED
}

/**
 * Instant, full-chapter shloka checklist screen (`1..totalVerses`) with:
 * - Visible in-chapter completion progress bar, percentage, completed/remaining counts, and 1-tap Resume CTA
 * - Instant All / Remaining / Completed filter chips
 * - Immediate bundled + disk-cached Sanskrit previews & background batch preview hydration on scroll
 * - Manual checkbox toggle on every row alongside automatic completion after recitation
 */
@Composable
fun ChapterChecklistScreen(
    chapter: ChapterInfo,
    generatedShlokas: Map<String, ShlokaContent>,
    chapterPreviews: Map<Int, ShlokaPreview>,
    isLoadingPreviews: Boolean,
    bookmarks: List<UserBookmark>,
    completedShlokaIds: Set<String>,
    loadingShlokaId: String?,
    shlokaGenError: String?,
    onBack: () -> Unit,
    onOpenVerse: (chapter: Int, verse: Int, autoPlaySanskrit: Boolean) -> Unit,
    onToggleShlokaCompleted: (chapter: Int, verse: Int) -> Unit,
    onLoadMorePreviews: (chapter: Int, upToVerse: Int) -> Unit,
    onDismissGenError: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var activeFilter by rememberSaveable(chapter.number) { mutableStateOf(ChecklistFilter.ALL) }
    val listState = rememberLazyListState()

    val bookmarkIds = remember(bookmarks) { bookmarks.map { it.id }.toSet() }
    val allVerseNumbers = remember(chapter.number, chapter.totalVerses) {
        (1..chapter.totalVerses).toList()
    }

    val completedVersesInChapter = remember(chapter.number, chapter.totalVerses, completedShlokaIds) {
        allVerseNumbers.filter { v -> completedShlokaIds.contains("ch${chapter.number}_v$v") }.toSet()
    }
    val completedCount = completedVersesInChapter.size
    val remainingCount = (chapter.totalVerses - completedCount).coerceAtLeast(0)
    val progressFraction = if (chapter.totalVerses > 0) {
        (completedCount.toFloat() / chapter.totalVerses.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val progressPercent = (progressFraction * 100f).toInt()

    // Prefer the first ready (bundled/cached) uncompleted verse if nothing is done yet, else first uncompleted verse
    val nextRemainingVerse = remember(chapter.number, completedVersesInChapter, generatedShlokas) {
        val readyStarter = CuratedShlokaCatalog.curatedShlokas
            .firstOrNull { it.chapter == chapter.number && !completedVersesInChapter.contains(it.verse) }
            ?.verse
        val firstSequential = allVerseNumbers.firstOrNull { !completedVersesInChapter.contains(it) }
        if (completedCount == 0 && readyStarter != null) readyStarter else (firstSequential ?: 1)
    }

    val filteredVerses = remember(allVerseNumbers, activeFilter, completedVersesInChapter) {
        when (activeFilter) {
            ChecklistFilter.ALL -> allVerseNumbers
            ChecklistFilter.REMAINING -> allVerseNumbers.filter { !completedVersesInChapter.contains(it) }
            ChecklistFilter.COMPLETED -> allVerseNumbers.filter { completedVersesInChapter.contains(it) }
        }
    }

    // Smoothly request next preview batch as user scrolls deeper into a large chapter
    val maxVisibleVerse by remember(filteredVerses) {
        derivedStateOf {
            val lastIdx = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            // Offset by ~3 header items
            val verseIdx = (lastIdx - 2).coerceIn(0, (filteredVerses.size - 1).coerceAtLeast(0))
            filteredVerses.getOrElse(verseIdx) { 1 }
        }
    }
    LaunchedEffect(chapter.number, maxVisibleVerse) {
        if (maxVisibleVerse > 10) {
            onLoadMorePreviews(chapter.number, (maxVisibleVerse + 10).coerceAtMost(chapter.totalVerses))
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("chapter_verses_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Clean Top Navigation Row
        item(key = "chapter_nav_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chapter_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "अध्याय यादीकडे परत जा"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "अध्याय ${chapter.number} • ${chapter.nameMarathi}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = chapter.nameEnglish,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2. Prominent In-Chapter Progress Summary + 1-Tap Continue Button
        item(key = "chapter_progress_summary") {
            ChapterProgressSummaryCard(
                chapter = chapter,
                completedCount = completedCount,
                remainingCount = remainingCount,
                progressFraction = progressFraction,
                progressPercent = progressPercent,
                nextRemainingVerse = nextRemainingVerse,
                isOpeningNext = loadingShlokaId == "ch${chapter.number}_v$nextRemainingVerse",
                onContinueNext = {
                    onOpenVerse(chapter.number, nextRemainingVerse, true)
                }
            )
        }

        // 3. Checklist Filter Bar (All / Remaining / Completed)
        item(key = "checklist_filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = activeFilter == ChecklistFilter.ALL,
                    onClick = { activeFilter = ChecklistFilter.ALL },
                    label = { Text("सर्व (${chapter.totalVerses})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("filter_all_shlokas")
                )
                FilterChip(
                    selected = activeFilter == ChecklistFilter.REMAINING,
                    onClick = { activeFilter = ChecklistFilter.REMAINING },
                    label = { Text("बाकी ($remainingCount)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("filter_remaining_shlokas")
                )
                FilterChip(
                    selected = activeFilter == ChecklistFilter.COMPLETED,
                    onClick = { activeFilter = ChecklistFilter.COMPLETED },
                    label = { Text("पूर्ण ($completedCount)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.testTag("filter_completed_shlokas")
                )
            }
        }

        if (!shlokaGenError.isNullOrBlank()) {
            item(key = "gen_error") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = shlokaGenError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissGenError) { Text("बंद") }
                    }
                }
            }
        }

        // Empty filter state (e.g. All Completed celebration or No Completed Yet)
        if (filteredVerses.isEmpty()) {
            item(key = "empty_filter_state") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (activeFilter == ChecklistFilter.REMAINING) {
                                Icons.Filled.EmojiEvents
                            } else {
                                Icons.Outlined.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (activeFilter == ChecklistFilter.REMAINING) {
                                "अभिनंदन! अध्याय ${chapter.number} मधील सर्व श्लोक पूर्ण झाले!"
                            } else {
                                "अद्याप कोणताही श्लोक पूर्ण चिन्हांकित केलेला नाही."
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        } else {
            // 4. Full Instant Shloka Checklist Rows
            items(filteredVerses, key = { v -> "ch${chapter.number}_v$v" }) { verseNum ->
                val shlokaId = "ch${chapter.number}_v$verseNum"
                val readyContent = CuratedShlokaCatalog.findById(shlokaId) ?: generatedShlokas[shlokaId]
                val preview = chapterPreviews[verseNum]
                val isCompleted = completedVersesInChapter.contains(verseNum)
                val isBookmarked = bookmarkIds.contains(shlokaId)
                val isRowLoading = loadingShlokaId == shlokaId

                ShlokaChecklistRow(
                    chapterNumber = chapter.number,
                    verseNumber = verseNum,
                    sanskritPreviewLine = readyContent?.sanskritDevanagari?.lineSequence()?.firstOrNull()
                        ?: preview?.sanskritFirstLine,
                    themeTag = readyContent?.themeTagMarathi
                        ?: preview?.themeTagMarathi,
                    isOfflineReady = readyContent != null,
                    isPreviewLoading = readyContent == null && preview == null && isLoadingPreviews && verseNum <= 16,
                    isCompleted = isCompleted,
                    isBookmarked = isBookmarked,
                    isOpening = isRowLoading,
                    onToggleCompleted = { onToggleShlokaCompleted(chapter.number, verseNum) },
                    onOpenShloka = { onOpenVerse(chapter.number, verseNum, false) }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun ChapterProgressSummaryCard(
    chapter: ChapterInfo,
    completedCount: Int,
    remainingCount: Int,
    progressFraction: Float,
    progressPercent: Int,
    nextRemainingVerse: Int,
    isOpeningNext: Boolean,
    onContinueNext: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "in_chapter_progress"
    )
    val isChapterComplete = completedCount >= chapter.totalVerses

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isChapterComplete) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isChapterComplete) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chapter_progress_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isChapterComplete) "अध्याय पूर्ण झाला ✓" else "अध्याय प्रगती",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isChapterComplete) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$completedCount पूर्ण • $remainingCount बाकी (${chapter.totalVerses} श्लोक)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = "$progressPercent%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isChapterComplete) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = if (isChapterComplete) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp))
            )

            Button(
                onClick = onContinueNext,
                enabled = !isOpeningNext,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("chapter_continue_next_button")
            ) {
                if (isOpeningNext) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("श्लोक तयार होत आहे…")
                } else {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isChapterComplete) {
                            "पुन्हा ऐका • श्लोक ${chapter.number}.1"
                        } else {
                            "पुढील बाकी श्लोक ऐका • ${chapter.number}.$nextRemainingVerse"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShlokaChecklistRow(
    chapterNumber: Int,
    verseNumber: Int,
    sanskritPreviewLine: String?,
    themeTag: String?,
    isOfflineReady: Boolean,
    isPreviewLoading: Boolean,
    isCompleted: Boolean,
    isBookmarked: Boolean,
    isOpening: Boolean,
    onToggleCompleted: () -> Unit,
    onOpenShloka: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (isCompleted) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.34f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(220),
        label = "row_bg_${chapterNumber}_$verseNumber"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isCompleted) {
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(220),
        label = "row_border_${chapterNumber}_$verseNumber"
    )

    Card(
        onClick = onOpenShloka,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shloka_card_ch${chapterNumber}_v$verseNumber")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Left: Accessible 48.dp manual checklist checkbox toggle
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleCompleted)
                    .testTag("shloka_checkbox_ch${chapterNumber}_v$verseNumber")
            ) {
                Icon(
                    imageVector = if (isCompleted) {
                        Icons.Filled.CheckCircle
                    } else {
                        Icons.Outlined.RadioButtonUnchecked
                    },
                    contentDescription = if (isCompleted) {
                        "श्लोक $chapterNumber.$verseNumber पूर्ण — काढण्यासाठी टॅप करा"
                    } else {
                        "श्लोक $chapterNumber.$verseNumber पूर्ण म्हणून नोंदवा"
                    },
                    tint = if (isCompleted) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                    modifier = Modifier.size(24.dp)
                )
            }

            // Center: Verse Number + Offline Badge + Instant Sanskrit Preview
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "श्लोक $chapterNumber.$verseNumber",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isCompleted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    if (!themeTag.isNullOrBlank()) {
                        Text(
                            text = "• $themeTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (isOfflineReady) {
                        Icon(
                            imageVector = Icons.Filled.OfflinePin,
                            contentDescription = "त्वरित उपलब्ध",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (isBookmarked) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = "जतन केलेले",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                when {
                    !sanskritPreviewLine.isNullOrBlank() -> {
                        Text(
                            text = sanskritPreviewLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCompleted) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    isPreviewLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                    else -> {
                        Text(
                            text = "अध्याय $chapterNumber, श्लोक $verseNumber • ऐकण्यासाठी टॅप करा",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Right: Play indicator or row-specific loading spinner
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (isCompleted) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isOpening) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "श्लोक $chapterNumber.$verseNumber ऐका",
                        tint = if (isCompleted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
