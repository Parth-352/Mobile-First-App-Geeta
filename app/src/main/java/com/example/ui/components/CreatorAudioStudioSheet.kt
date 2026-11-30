package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.UserAudioPreferences
import com.example.viewmodel.BulkAudioGenState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorAudioStudioSheet(
    preferences: UserAudioPreferences,
    loadedShlokaCount: Int,
    savedAudioClipsCount: Int,
    savedAudioTotalBytes: Long,
    bulkState: BulkAudioGenState,
    onRefreshSummary: () -> Unit,
    onSaveHostedAudioUrl: (String) -> Unit,
    onToggleFreeVoiceOnly: (Boolean) -> Unit,
    onStartBulkGeneration: (chapterFilter: Int?) -> Unit,
    onCancelBulkGeneration: () -> Unit,
    onExportShlokaCatalogToUri: (Uri) -> Unit,
    onExportAudioZipToUri: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var urlInput by rememberSaveable(preferences.hostedAudioBaseUrl) {
        mutableStateOf(preferences.hostedAudioBaseUrl)
    }
    var selectedChapter by rememberSaveable { mutableStateOf<Int?>(null) }

    val urlTrimmed = urlInput.trim()
    val urlError = when {
        urlTrimmed.isNotEmpty() && !urlTrimmed.startsWith("https://", ignoreCase = true) ->
            "URL 'https://' ने सुरू होणारा असावा (उदा. https://pub-xxxx.r2.dev/gita_audio_library)"
        else -> null
    }

    val exportCatalogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportShlokaCatalogToUri(uri)
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onExportAudioZipToUri(uri)
    }

    LaunchedEffect(Unit) {
        onRefreshSummary()
    }

    val savedMb = remember(savedAudioTotalBytes) {
        String.format(Locale.US, "%.2f MB", savedAudioTotalBytes / (1024.0 * 1024.0))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "ऑडिओ लायब्ररी व बल्क स्टुडिओ",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "म्युझिक फाईल्सप्रमाणे MP3/WAV प्ले करा — ₹0 रिपीट AI खर्च",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Stats Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "लोड केलेले श्लोक: $loadedShlokaCount",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "फोनवर सेव्ह ऑडिओ क्लिप्स: $savedAudioClipsCount ($savedMb)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // SECTION 1: Google Cloud $300 Free Trial Export + Properly Named ZIP Download
            Text(
                text = "१. बल्क ऑडिओ तयार करा व डाउनलोड करा",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "सर्व फाईल्स योग्य फोल्डर व नावांनी तयार होतात: ch01/ch1_v1_sanskrit.mp3, ch01/ch1_v1_meaning.mp3, ch01/ch1_v1_story.mp3 + manifest.json",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Export JSON for Google Cloud $300 Free Trial Python/Colab script
            OutlinedButton(
                onClick = { exportCatalogLauncher.launch("gita_shlokas_catalog.json") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_export_catalog_json_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("श्लोक JSON डाउनलोड करा (Google Cloud $300 स्क्रिप्टसाठी)")
            }

            // Chapter Filter Chips for In-App Bulk Generator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedChapter == null,
                    onClick = { if (!bulkState.isRunning) selectedChapter = null },
                    label = { Text("सर्व लोड ($loadedShlokaCount)") }
                )
                (1..18).forEach { ch ->
                    FilterChip(
                        selected = selectedChapter == ch,
                        onClick = { if (!bulkState.isRunning) selectedChapter = ch },
                        label = { Text("अध्याय $ch") }
                    )
                }
            }

            // In-App Bulk Generate + Stop Button
            if (bulkState.isRunning) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val fraction = if (bulkState.totalClips > 0) {
                            (bulkState.processedClips.toFloat() / bulkState.totalClips.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Text(
                            text = "तयार होत आहे: ${bulkState.processedClips} / ${bulkState.totalClips} क्लिप्स",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (bulkState.currentLabel.isNotBlank()) {
                            Text(
                                text = bulkState.currentLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "नवीन: ${bulkState.generatedClips} • आधी सेव्ह: ${bulkState.skippedClips} • अपयशी: ${bulkState.failedClips}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = onCancelBulkGeneration,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_cancel_bulk_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("थांबवा (सेव्ह झालेल्या फाईल्स सुरक्षित राहतील)")
                        }
                    }
                }
            } else {
                Button(
                    onClick = { onStartBulkGeneration(selectedChapter) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_start_bulk_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (selectedChapter == null) {
                            "इन-अॅप बल्क ऑडिओ तयार करा (सर्व लोड)"
                        } else {
                            "अध्याय $selectedChapter साठी बल्क ऑडिओ तयार करा"
                        }
                    )
                }
            }

            bulkState.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Download Properly Named ZIP directly to Downloads
            Button(
                onClick = { exportZipLauncher.launch("gita_bodh_audio_pack.zip") },
                enabled = savedAudioClipsCount > 0 && !bulkState.isRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_download_zip_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("ऑडिओ ZIP डाउनलोड करा ($savedAudioClipsCount क्लिप्स • योग्य नावांसह)")
            }

            HorizontalDivider()

            // SECTION 2: Music-Style Hosted Audio Library (Cloudflare R2 / CDN)
            Text(
                text = "२. होस्टेड ऑडिओ लायब्ररी जोडा (Cloudflare R2 / CDN)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "तुमचा ऑडिओ फोल्डर Cloudflare R2 (10 GB मोफत + अमर्याद डाउनलोड) वर अपलोड करून त्याचा सार्वजनिक URL येथे पेस्ट करा. त्यानंतर प्रत्येक Play क्लिकवर MP3 थेट लोड होईल.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("Hosted Audio Base URL (HTTPS)") },
                placeholder = { Text("https://pub-xxxx.r2.dev/gita_audio_library") },
                singleLine = true,
                isError = urlError != null,
                supportingText = {
                    if (urlError != null) {
                        Text(urlError, color = MaterialTheme.colorScheme.error)
                    } else {
                        Text("उदा: https://pub-xxxx.r2.dev/gita_audio_library")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_hosted_url_input"),
                shape = RoundedCornerShape(14.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onSaveHostedAudioUrl(urlTrimmed) },
                    enabled = urlError == null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_save_url_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("URL सेव्ह करा")
                }
                if (preferences.hostedAudioBaseUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            urlInput = ""
                            onSaveHostedAudioUrl("")
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("काढा")
                    }
                }
            }

            // SECTION 3: Zero-Cost Voice Mode Toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "मोफत व्हॉइस मोड (Zero Cloud AI Cost)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "सुरू केल्यास: आधी होस्टेड MP3 प्ले होईल, नसेल तर १००% मोफत Android डिव्हाइस आवाज वापरला जाईल (₹0 API खर्च).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.freeVoiceOnlyMode,
                        onCheckedChange = onToggleFreeVoiceOnly,
                        modifier = Modifier.testTag("studio_free_voice_mode_switch")
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("बंद करा")
            }
        }
    }
}
