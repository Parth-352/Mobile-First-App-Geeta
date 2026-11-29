package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.NarrationStage
import com.example.data.PartnerRequest
import com.example.data.RealLifeExample
import com.example.data.ShlokaContent
import com.example.ui.theme.DarkGoldContainer
import com.example.ui.theme.DarkPeacockContainer
import com.example.ui.theme.LuminousSaffron
import com.example.ui.theme.SandhyaBackground
import com.example.ui.theme.SandhyaElevated
import com.example.ui.theme.SandhyaOutline
import com.example.ui.theme.SoftJade
import com.example.ui.theme.WarmGoldAccent
import com.example.ui.theme.WarmParchmentText
import com.example.ui.theme.WarmStoneMuted

@Composable
fun CompactMiniPlayerBar(
    shloka: ShlokaContent,
    stageLabel: String,
    isPlaying: Boolean,
    isPreparing: Boolean,
    playbackProgress: Float,
    onTapBar: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SandhyaElevated.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, SandhyaOutline.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onTapBar)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            ) {
                DiyaGlowAudioVisualizer(
                    isPlaying = isPlaying,
                    isPreparing = isPreparing,
                    playbackProgress = playbackProgress,
                    compact = true,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shloka.themeTagMarathi.ifBlank { "अध्याय ${shloka.chapter} • श्लोक ${shloka.verse}" },
                    style = MaterialTheme.typography.titleSmall,
                    color = WarmParchmentText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stageLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmGoldAccent,
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mini_player_play_pause")
            ) {
                when {
                    isPreparing -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = WarmGoldAccent
                    )
                    isPlaying -> Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = "थांबवा",
                        tint = WarmParchmentText
                    )
                    else -> Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "ऐका",
                        tint = WarmParchmentText
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryAndExamplesSheetContent(
    shloka: ShlokaContent,
    selectedExampleIndex: Int,
    onSelectExample: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        if (shloka.wordMeanings.isNotEmpty()) {
            item(key = "word_meanings") {
                Text(
                    text = "श्लोकातील शब्दार्थ",
                    style = MaterialTheme.typography.titleSmall,
                    color = WarmGoldAccent,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shloka.wordMeanings.forEach { wm ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SandhyaElevated.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, SandhyaOutline.copy(alpha = 0.65f))
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = wm.sanskritWord,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LuminousSaffron
                                )
                                Text(
                                    text = wm.marathiGloss,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarmStoneMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "bodhkatha") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SandhyaElevated.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, SandhyaOutline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "बोधकथा: ${shloka.seekhStory.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = LuminousSaffron,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = shloka.seekhStory.setup,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmParchmentText
                    )
                    Text(
                        text = shloka.seekhStory.turningPoint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarmParchmentText
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkGoldContainer.copy(alpha = 0.75f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lightbulb,
                                contentDescription = null,
                                tint = WarmGoldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = shloka.seekhStory.moralLesson,
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarmParchmentText,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        if (shloka.realLifeExamples.isNotEmpty()) {
            item(key = "examples") {
                Text(
                    text = "जीवनातील उदाहरणे (${shloka.realLifeExamples.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = SoftJade,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    shloka.realLifeExamples.forEachIndexed { idx, ex ->
                        val selected = idx == selectedExampleIndex
                        Surface(
                            onClick = { onSelectExample(idx) },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) SoftJade else SandhyaElevated,
                            modifier = Modifier.testTag("example_domain_chip_$idx")
                        ) {
                            Text(
                                text = ex.domainLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) SandhyaBackground else WarmParchmentText,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val activeEx = shloka.realLifeExamples.getOrElse(selectedExampleIndex) {
                    shloka.realLifeExamples.first()
                }
                ExampleDarkCard(activeEx)
            }
        }
    }
}

@Composable
private fun ExampleDarkCard(example: RealLifeExample) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkPeacockContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, SoftJade.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = example.domainLabel,
                style = MaterialTheme.typography.labelLarge,
                color = SoftJade,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = example.title,
                style = MaterialTheme.typography.titleSmall,
                color = WarmParchmentText,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = example.situation,
                style = MaterialTheme.typography.bodyMedium,
                color = WarmParchmentText
            )
            Text(
                text = "गीता उपयोजन: ${example.gitaApplication}",
                style = MaterialTheme.typography.bodySmall,
                color = WarmGoldAccent
            )
            if (example.outcome.isNotBlank()) {
                Text(
                    text = "परिणाम: ${example.outcome}",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarmStoneMuted
                )
            }
        }
    }
}

@Composable
fun ReflectionAndPatronSheetContent(
    noteText: String,
    onNoteChange: (String) -> Unit,
    onSaveNote: () -> Unit,
    patronSponsor: PartnerRequest?,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "reflection_editor") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SandhyaElevated.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, SandhyaOutline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "माझे मनन (Personal Reflection)",
                        style = MaterialTheme.typography.titleSmall,
                        color = WarmGoldAccent,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = onNoteChange,
                        placeholder = {
                            Text(
                                "या श्लोकातून आज तुम्ही काय शिकलात ते येथे लिहा…",
                                color = WarmStoneMuted
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = WarmParchmentText,
                            unfocusedTextColor = WarmParchmentText,
                            focusedBorderColor = LuminousSaffron,
                            unfocusedBorderColor = SandhyaOutline,
                            cursorColor = WarmGoldAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reflection_note_input")
                    )
                    FilledTonalButton(
                        onClick = onSaveNote,
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("save_reflection_note_button")
                    ) {
                        Text("नोंद जतन करा")
                    }
                }
            }
        }

        if (patronSponsor != null) {
            item(key = "patron_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SandhyaElevated.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, SandhyaOutline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolunteerActivism,
                                contentDescription = null,
                                tint = WarmGoldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.partner_sponsored_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmGoldAccent
                            )
                        }
                        Text(
                            text = "${patronSponsor.organizationName} — ${patronSponsor.headlineMarathi}",
                            style = MaterialTheme.typography.titleSmall,
                            color = WarmParchmentText
                        )
                        Text(
                            text = patronSponsor.descriptionMarathi,
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmStoneMuted
                        )
                    }
                }
            }
        }
    }
}
