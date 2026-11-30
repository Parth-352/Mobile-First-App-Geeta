package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.GitaQuestionRecord
import com.example.data.VoicePlaybackStatus
import com.example.viewmodel.DataUiState
import com.example.viewmodel.VoiceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskGitaScreen(
    questionsState: DataUiState<List<GitaQuestionRecord>>,
    remainingCredits: Int,
    isAsking: Boolean,
    askError: String?,
    askDeclineNotice: String?,
    askAcceptedCount: Long,
    voiceState: VoiceUiState,
    parseShlokaRef: (String) -> Pair<Int, Int>?,
    onAskQuestion: (String) -> Unit,
    onClearNotices: () -> Unit,
    onUnlockCreditsWithAd: (Activity) -> Unit,
    onPlayAnswerVoice: (GitaQuestionRecord) -> Unit,
    onOpenReferencedShloka: (Int, Int) -> Unit,
    onReportQuestion: (String, String) -> Unit,
    onDeleteQuestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var questionInput by rememberSaveable { mutableStateOf("") }
    var reportingRecord by remember { mutableStateOf<GitaQuestionRecord?>(null) }

    // Clear input field ONLY when a Dharma question is accepted and answered
    LaunchedEffect(askAcceptedCount) {
        if (askAcceptedCount > 0L) {
            questionInput = ""
        }
    }

    val quickPrompts = remember {
        listOf(
            "मनातील चिंता आणि भीती कशी कमी करावी?",
            "निष्काम कर्मयोग म्हणजे काय आणि तो रोजच्या कामात कसा आणावा?",
            "रागावर नियंत्रण कसे ठेवावे?",
            "स्वधर्म आणि कर्तव्य यातील संतुलन कसे राखावे?",
            "भक्ती आणि मनःशांती वाढवण्यासाठी गीता काय सांगते?"
        )
    }

    fun submitCurrentQuestion() {
        val text = questionInput.trim()
        if (text.length >= 3 && !isAsking) {
            keyboardController?.hide()
            onAskQuestion(text)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("ask_gita_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Question Input Card
        item(key = "ask_input_card") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "गीता प्रश्न (Ask Gita)",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "भगवद्गीता, धर्म, कर्म, भक्ती व मनःशांती यांविषयी तुमचे प्रश्न विचारा",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "उरलेले: $remainingCredits",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Strict Dharma-only scope indicator pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "केवळ श्रीमद्भगवद्गीता व धर्मविषयक मार्गदर्शनासाठी समर्पित",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    val trimmedLen = questionInput.trim().length
                    val showMinLenWarning = questionInput.isNotEmpty() && trimmedLen < 3

                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = {
                            questionInput = it.take(490)
                            if (askError != null || askDeclineNotice != null) {
                                onClearNotices()
                            }
                        },
                        placeholder = { Text("गीता, धर्म, कर्तव्य किंवा मनःशांतीबद्दल प्रश्न लिहा…") },
                        isError = showMinLenWarning,
                        supportingText = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (showMinLenWarning) {
                                        "किमान ३ अक्षरांचा प्रश्न लिहा"
                                    } else {
                                        "स्पष्ट प्रश्न विचारल्यास अचूक श्लोक व मार्गदर्शन मिळते"
                                    }
                                )
                                Text("${questionInput.length}/490")
                            }
                        },
                        minLines = 2,
                        maxLines = 4,
                        trailingIcon = {
                            if (questionInput.isNotEmpty() && !isAsking) {
                                IconButton(
                                    onClick = {
                                        questionInput = ""
                                        onClearNotices()
                                    },
                                    modifier = Modifier.testTag("ask_gita_clear_input")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = "मजकूर पुसा"
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitCurrentQuestion() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ask_gita_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "नमुना धर्म व गीता प्रश्न:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickPrompts.forEachIndexed { idx, sample ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !isAsking) {
                                            questionInput = sample
                                            onClearNotices()
                                        }
                                        .testTag("quick_prompt_$idx")
                                ) {
                                    Text(
                                        text = sample,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Polite Dharma-only refusal banner (no credit deducted)
                    if (!askDeclineNotice.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ask_gita_dharma_decline_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "केवळ गीता व धर्मविषयक प्रश्न",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = askDeclineNotice,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "(तुमचा कोणताही प्रश्न-क्रेडिट वजा झालेला नाही.)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }

                    // Network / Validation Error Banner
                    if (!askError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ask_gita_error_banner")
                        ) {
                            Text(
                                text = askError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { submitCurrentQuestion() },
                        enabled = !isAsking && questionInput.trim().length >= 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("ask_gita_submit_button")
                    ) {
                        if (isAsking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("गीता मार्गदर्शन शोधत आहे…")
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("गीता मार्गदर्शन मिळवा")
                        }
                    }

                    // Rewarded Ad Unlock Bar
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "अधिक गीता प्रश्न विचारायचे आहेत?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "एक छोटी जाहिरात पाहून +२ प्रश्न अनलॉक करा",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    (context as? Activity)?.let { onUnlockCreditsWithAd(it) }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("rewarded_ad_unlock_button")
                            ) {
                                Icon(Icons.Filled.SlowMotionVideo, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("+२ मिळवा")
                            }
                        }
                    }
                }
            }
        }

        // Saved Questions History Header
        item(key = "qa_history_header") {
            Text(
                text = "तुमची गीता प्रश्नोत्तरे",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (questionsState) {
            is DataUiState.Loading -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is DataUiState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = questionsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is DataUiState.Success -> {
                if (questionsState.data.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "अद्याप कोणताही प्रश्न विचारलेला नाही. वरचा कोणताही धर्मविषयक प्रश्न निवडा किंवा तुमचा प्रश्न लिहा.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(questionsState.data, key = { it.id }) { record ->
                        val isActiveCard = voiceState.activeQaId == record.id
                        val isPlayingThis = isActiveCard && voiceState.status == VoicePlaybackStatus.PLAYING
                        val isPreparingThis = isActiveCard && voiceState.status == VoicePlaybackStatus.PREPARING
                        val voiceErrorThis = if (isActiveCard && voiceState.status == VoicePlaybackStatus.ERROR) {
                            voiceState.errorMessage
                        } else {
                            null
                        }
                        val parsedRef = remember(record.shlokaRef) { parseShlokaRef(record.shlokaRef) }

                        QaAnswerCard(
                            record = record,
                            isPlaying = isPlayingThis,
                            isPreparing = isPreparingThis,
                            voiceError = voiceErrorThis,
                            canOpenShloka = parsedRef != null,
                            onOpenShloka = {
                                parsedRef?.let { (ch, vs) -> onOpenReferencedShloka(ch, vs) }
                            },
                            onPlayVoice = { onPlayAnswerVoice(record) },
                            onShare = {
                                val shareText = buildString {
                                    appendLine("॥ श्रीमद्भगवद्गीता मार्गदर्शन — गीता बोध ॥")
                                    appendLine()
                                    appendLine("प्रश्न: ${record.questionText}")
                                    appendLine()
                                    appendLine("${record.shlokaRef}:")
                                    appendLine(record.sanskritVerse)
                                    appendLine()
                                    appendLine(record.marathiAnswer)
                                    if (record.seekhSummary.isNotBlank()) {
                                        appendLine()
                                        appendLine("बोध: ${record.seekhSummary}")
                                    }
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "गीता मार्गदर्शन शेअर करा"))
                                }
                            },
                            onReport = { reportingRecord = record },
                            onDelete = { onDeleteQuestion(record.id) }
                        )
                    }
                }
            }
        }

        // Play Store-compliant spiritual guidance disclaimer
        item(key = "spiritual_disclaimer") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "सूचना: येथे दिलेले मार्गदर्शन केवळ श्रीमद्भगवद्गीतेच्या तत्त्वज्ञानावर आधारित आध्यात्मिक चिंतनासाठी आहे; ते वैद्यकीय, कायदेशीर किंवा आर्थिक सल्ल्याचा पर्याय नाही. कोणत्याही उत्तरात सुधारणा आवश्यक वाटल्यास ध्वज (Report) बटणावरून कळवा.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }

    reportingRecord?.let { target ->
        ReportAnswerDialog(
            onDismiss = { reportingRecord = null },
            onConfirmReport = { reason ->
                onReportQuestion(target.id, reason)
                reportingRecord = null
            }
        )
    }
}

@Composable
private fun QaAnswerCard(
    record: GitaQuestionRecord,
    isPlaying: Boolean,
    isPreparing: Boolean,
    voiceError: String?,
    canOpenShloka: Boolean,
    onOpenShloka: () -> Unit,
    onPlayVoice: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("qa_answer_card_${record.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "प्रश्न: ${record.questionText}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp)
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("qa_delete_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "प्रश्नोत्तर काढा",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (canOpenShloka) {
                            Modifier
                                .clickable(onClick = onOpenShloka)
                                .testTag("qa_open_shloka_${record.id}")
                        } else {
                            Modifier
                        }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = record.shlokaRef,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (canOpenShloka) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "श्लोक पहा",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "संपूर्ण श्लोक उघडा",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = record.sanskritVerse,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = record.marathiAnswer,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (record.seekhSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "बोध (Seekh): ${record.seekhSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (record.actionSteps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "आज करण्यासारखी धर्मपावले:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    record.actionSteps.forEachIndexed { idx, step ->
                        Text(
                            text = "${idx + 1}. $step",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (!voiceError.isNullOrBlank()) {
                Text(
                    text = voiceError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onPlayVoice,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("qa_play_voice_${record.id}")
                ) {
                    when {
                        isPreparing -> {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("आवाज तयार होत आहे…", maxLines = 1)
                        }
                        isPlaying -> {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("थांबवा", maxLines = 1)
                        }
                        else -> {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("मृदू आवाजात ऐका", maxLines = 1)
                        }
                    }
                }

                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("qa_share_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "गीता मार्गदर्शन शेअर करा",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onReport,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("qa_report_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = "उत्तराबाबत तक्रार नोंदवा",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportAnswerDialog(
    onDismiss: () -> Unit,
    onConfirmReport: (String) -> Unit
) {
    val reasons = remember {
        listOf(
            "श्लोक किंवा संदर्भ अचूक वाटत नाही",
            "उत्तर भगवद्गीता / धर्म विषयाशी सुसंगत नाही",
            "अयोग्य किंवा अवांछित भाषा"
        )
    }
    var selectedReason by remember { mutableStateOf(reasons.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("उत्तराबाबत तक्रार नोंदवा") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "कृपया कारण निवडा. हे उत्तर तुमच्या यादीतून तात्काळ काढले जाईल.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                reasons.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedReason = reason }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReport(selectedReason) },
                modifier = Modifier.testTag("confirm_report_answer_button")
            ) {
                Text("नोंदवा व काढा")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("रद्द करा")
            }
        }
    )
}
