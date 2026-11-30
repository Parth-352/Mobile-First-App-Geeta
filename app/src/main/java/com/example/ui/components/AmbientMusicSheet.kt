package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppAnalytics
import com.example.core.AppErrorTracker
import com.example.data.AmbientMusicStyle
import com.example.data.GitaVoicePersona
import com.example.data.UserAudioPreferences
import com.example.notifications.DailySadhanaReminderScheduler
import kotlin.math.roundToInt

@Composable
fun AmbientMusicPill(
    isPlaying: Boolean,
    style: AmbientMusicStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ambient_wave")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_pulse"
    )

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("ambient_music_pill"),
        shape = RoundedCornerShape(24.dp),
        color = if (isPlaying) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isPlaying) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val heights = listOf(8.dp * pulse, 14.dp * (1.35f - pulse * 0.4f), 10.dp * pulse)
                    heights.forEach { barHeight ->
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(barHeight.coerceIn(5.dp, 14.dp))
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicOff,
                    contentDescription = stringResource(R.string.cd_ambient_music),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (isPlaying) style.labelMarathi else "संगीत बंद",
                style = MaterialTheme.typography.labelMedium,
                color = if (isPlaying) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SoundAndSettingsSheet(
    preferences: UserAudioPreferences,
    userEmail: String?,
    onToggleAmbient: (Boolean) -> Unit,
    onSelectAmbientStyle: (AmbientMusicStyle) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSelectVoicePersona: (GitaVoicePersona) -> Unit,
    onToggleAutoAdvance: (Boolean) -> Unit,
    onToggleDarkSandhya: (Boolean) -> Unit,
    onUpdateDailyReminder: (Boolean, Int, Int) -> Unit,
    onTestReminder: () -> Unit,
    onClearLocalData: () -> Unit,
    onOpenCreatorAudioStudio: () -> Unit,
    onExportDataBackup: () -> Unit,
    onDeleteCloudData: () -> Unit,
    onDeleteAccountPermanently: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val recentErrors by AppErrorTracker.recentErrors.collectAsStateWithLifecycle()
    val analyticsSummary by AppAnalytics.summary.collectAsStateWithLifecycle()
    var notificationDeniedNotice by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocType?>(null) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showDeleteCloudConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            notificationDeniedNotice = false
            onUpdateDailyReminder(true, preferences.reminderHour, preferences.reminderMinute)
        } else {
            notificationDeniedNotice = true
            onUpdateDailyReminder(false, preferences.reminderHour, preferences.reminderMinute)
        }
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Soft Indian Classical Background Music
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.ambient_music_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.ambient_music_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.ambientMusicEnabled,
                    onCheckedChange = onToggleAmbient,
                    modifier = Modifier.testTag("ambient_music_switch")
                )
            }

            if (preferences.ambientMusicEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AmbientMusicStyle.entries.forEach { style ->
                        FilterChip(
                            selected = preferences.ambientMusicStyle == style,
                            onClick = { onSelectAmbientStyle(style) },
                            label = {
                                Text(
                                    text = style.labelMarathi,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ambient_style_${style.name.lowercase()}")
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "पार्श्वसंगीताची सौम्य पातळी (Soft Volume)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(preferences.ambientVolume / 0.45f * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = preferences.ambientVolume,
                        onValueChange = onVolumeChange,
                        valueRange = 0.05f..0.45f,
                        modifier = Modifier.testTag("ambient_volume_slider")
                    )
                    Text(
                        text = "श्लोक व कथा ऐकताना पार्श्वसंगीत आपोआप अधिक मंद होते.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Section 2: Gentle Expressive Female Narrator Voice
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.RecordVoiceOver,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "मृदू स्त्री कथाकथन आवाज (Gentle Female Voice)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "नैसर्गिक व भावपूर्ण संस्कृत आणि मराठी उच्चारण",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GitaVoicePersona.entries.forEach { persona ->
                    val selected = preferences.voicePersona == persona
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectVoicePersona(persona) }
                            .testTag("voice_persona_${persona.name.lowercase()}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = persona.labelMarathi,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = persona.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "स्वयंचलित पुढील टप्पा (Auto-Advance)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "संस्कृत → मराठी अर्थ → बोधकथा सलग ऐका",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.autoAdvanceStages,
                    onCheckedChange = onToggleAutoAdvance,
                    modifier = Modifier.testTag("auto_advance_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Section 3: Daily Morning/Evening Sadhana Reminder
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = stringResource(R.string.cd_daily_reminder),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.reminder_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.reminder_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.reminderEnabled,
                    onCheckedChange = { enable ->
                        if (enable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !DailySadhanaReminderScheduler.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                notificationDeniedNotice = false
                                onUpdateDailyReminder(true, preferences.reminderHour, preferences.reminderMinute)
                            }
                        } else {
                            onUpdateDailyReminder(false, preferences.reminderHour, preferences.reminderMinute)
                        }
                    },
                    modifier = Modifier.testTag("daily_reminder_switch")
                )
            }

            if (notificationDeniedNotice) {
                Text(
                    text = "सूचना परवानगी नाकारली आहे. कृपया डिव्हाइस सेटिंग्जमधून Notifications चालू करा.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (preferences.reminderEnabled) {
                val presets = remember {
                    listOf(
                        Triple("सकाळी ७:००", 7, 0),
                        Triple("सकाळी ८:३०", 8, 30),
                        Triple("संध्याकाळी ७:००", 19, 0),
                        Triple("रात्री ९:००", 21, 0)
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (label, hr, min) ->
                        val selected = preferences.reminderHour == hr && preferences.reminderMinute == min
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateDailyReminder(true, hr, min) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("reminder_preset_${hr}_$min")
                        )
                    }
                }
                OutlinedButton(
                    onClick = onTestReminder,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("send_test_reminder_button")
                ) {
                    Text("स्मरणपत्र पूर्वावलोकन पहा (Preview Reminder)")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Section 4: Sandhya Evening Theme & Account
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (preferences.darkSandhyaTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                        contentDescription = stringResource(R.string.cd_theme_toggle),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Column {
                        Text(
                            text = "संध्या वाचन थीम (Evening Dark Mode)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "रात्री शांत वाचनासाठी सौम्य गडद रंगसंगती",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.darkSandhyaTheme,
                    onCheckedChange = onToggleDarkSandhya,
                    modifier = Modifier.testTag("sandhya_theme_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (!userEmail.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "खाते (Signed In)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.auth_sign_out))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "पाहुणा मोड (Guest Mode)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "क्लाउड सिंक व बुकमार्क बॅकअपसाठी साइन इन करा",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onSignIn,
                        modifier = Modifier.testTag("settings_sign_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Login,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("साइन इन")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Section 5: Google Play Privacy & Data Controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PrivacyTip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "गोपनीयता व डेटा नियंत्रण (Privacy & Data)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "तुमच्या डेटावर पूर्ण नियंत्रण — पारदर्शक व सुरक्षित अनुभव",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { activeLegalDoc = LegalDocType.PRIVACY_POLICY },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("privacy_policy_button")
                ) {
                    Icon(Icons.Outlined.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("गोपनीयता धोरण", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { activeLegalDoc = LegalDocType.TERMS_OF_SERVICE },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terms_of_service_button")
                ) {
                    Icon(Icons.Outlined.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("वापर अटी", maxLines = 1)
                }
            }

            FilledTonalButton(
                onClick = onOpenCreatorAudioStudio,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_creator_audio_studio_button")
            ) {
                Icon(Icons.Filled.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (preferences.hostedAudioBaseUrl.isNotBlank()) {
                        "ऑडिओ लायब्ररी व बल्क स्टुडिओ (जोडलेले ✓)"
                    } else {
                        "ऑडिओ लायब्ररी व बल्क स्टुडिओ (MP3 / ZIP)"
                    }
                )
            }

            OutlinedButton(
                onClick = onExportDataBackup,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_data_backup_button")
            ) {
                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("डेटा बॅकअप एक्सपोर्ट करा (JSON Backup)")
            }

            OutlinedButton(
                onClick = { showDiagnosticsSheet = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diagnostics_log_button")
            ) {
                Icon(Icons.Outlined.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (recentErrors.isNotEmpty()) {
                        "त्रुटी नोंदी व आकडेवारी (${recentErrors.size})"
                    } else {
                        "त्रुटी नोंदी व वापर आकडेवारी (Diagnostics)"
                    }
                )
            }

            OutlinedButton(
                onClick = { showClearCacheConfirm = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_local_cache_button")
            ) {
                Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("स्थानिक कॅश व तात्पुरता डेटा स्वच्छ करा")
            }

            if (!userEmail.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { showDeleteCloudConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_cloud_data_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "फक्त क्लाउड डेटा हटवा (Keep Account)",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = { showDeleteAccountConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_account_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("माझे खाते कायमचे हटवा (Delete Account)")
                }
            }
        }
    }

    activeLegalDoc?.let { doc ->
        LegalDocumentSheet(
            docType = doc,
            onDismiss = { activeLegalDoc = null }
        )
    }

    if (showDiagnosticsSheet) {
        ErrorDiagnosticsSheet(
            errors = recentErrors,
            analyticsSummary = analyticsSummary,
            onClearErrors = { AppErrorTracker.clearAll() },
            onDismiss = { showDiagnosticsSheet = false }
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = { Text("स्थानिक कॅश स्वच्छ करायचा का?") },
            text = {
                Text(
                    text = "डिव्हाइसवर जतन केलेले तात्पुरते श्लोक कॅश, ऑडिओ फाइल्स आणि साइन-इन न केलेले प्रश्नोत्तरे काढली जातील.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCacheConfirm = false
                        onClearLocalData()
                    }
                ) {
                    Text("स्वच्छ करा")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text("रद्द करा")
                }
            }
        )
    }

    if (showDeleteCloudConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteCloudConfirm = false },
            title = { Text("क्लाउड डेटा कायमचा हटवायचा का?") },
            text = {
                Text(
                    text = "तुमच्या खात्यातील सर्व जतन केलेले श्लोक, मनन नोंदी आणि गीता प्रश्नोत्तरे क्लाउडवरून कायमची हटवली जातील. तुमचे खाते सुरू राहील.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteCloudConfirm = false
                        onDeleteCloudData()
                    }
                ) {
                    Text("डेटा हटवा")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCloudConfirm = false }) {
                    Text("रद्द करा")
                }
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            title = { Text("खाते कायमचे हटवायचे का? (Delete Account)") },
            text = {
                Text(
                    text = "तुमचे गीता बोध खाते, सर्व जतन श्लोक, मनन नोंदी, गीता प्रश्नोत्तरे आणि प्रायोजक विनंत्या क्लाउड व डिव्हाइसवरून कायमच्या हटवल्या जातील. ही कृती परत आणता येणार नाही.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDeleteAccountPermanently()
                    },
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("खाते कायमचे हटवा")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) {
                    Text("रद्द करा")
                }
            }
        )
    }
}
