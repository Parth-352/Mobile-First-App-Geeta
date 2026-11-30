package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PartnerAiCheckResult
import com.example.data.PartnerCategory
import com.example.data.PartnerPlacementType
import com.example.data.PartnerRequest
import com.example.data.PartnerStatus
import com.example.viewmodel.DataUiState

@Composable
fun PartnerPortalScreen(
    isSignedIn: Boolean,
    isOwnerAdmin: Boolean,
    approvedPartnersState: DataUiState<List<PartnerRequest>>,
    myRequestsState: DataUiState<List<PartnerRequest>>,
    pendingAdminState: DataUiState<List<PartnerRequest>>,
    isCheckingPartner: Boolean,
    partnerAiCheck: PartnerAiCheckResult?,
    isSubmittingPartner: Boolean,
    onRunAiCheck: (String, PartnerCategory, String, String) -> Unit,
    onClearAiCheck: () -> Unit,
    onSubmitPartnerRequest: (String, PartnerCategory, String, String, PartnerPlacementType, String, () -> Unit) -> Unit,
    onModerateRequest: (String, Boolean, String) -> Unit,
    onDeleteMyRequest: (String) -> Unit,
    onRequestSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSubmitSheet by remember { mutableStateOf(false) }

    val tabs = remember(isOwnerAdmin) {
        if (isOwnerAdmin) listOf("प्रायोजित सेवा", "माझ्या विनंत्या", "मालक तपासणी")
        else listOf("प्रायोजित सेवा", "माझ्या विनंत्या")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("partner_portal_screen")
    ) {
        TabRow(selectedTabIndex = selectedTab.coerceAtMost(tabs.lastIndex)) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("partner_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero CTA to submit a spiritually aligned Partner Request
            item(key = "partner_cta_header") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolunteerActivism,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "सेवा व प्रायोजक पोर्टल (Partner Portal)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = "ग्रंथालय, योग-ध्यान केंद्र, सत्संग कार्यक्रम, आयुर्वेद किंवा समाजसेवेची माहिती आध्यात्मिक वातावरणात पोहोचवण्यासाठी प्रायोजकत्व विनंती पाठवा.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                        )
                        Button(
                            onClick = {
                                onClearAiCheck()
                                showSubmitSheet = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_partner_submit_sheet_button")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.partner_submit_cta))
                        }
                        if (!isSignedIn) {
                            OutlinedButton(
                                onClick = onRequestSignIn,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("partner_sign_in_button")
                            ) {
                                Text("प्रायोजक विनंती जतन व मालक तपासणीसाठी Google ने साइन इन करा")
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // Approved Live Showcase
                    when (approvedPartnersState) {
                        is DataUiState.Loading -> item { LoadingRow() }
                        is DataUiState.Error -> item { ErrorBox(approvedPartnersState.message) }
                        is DataUiState.Success -> {
                            if (approvedPartnersState.data.isEmpty()) {
                                item {
                                    EmptyPortalBox(
                                        title = "अद्याप कोणतीही मंजूर प्रायोजित सेवा नाही",
                                        subtitle = "वरच्या बटणावरून पहिली सात्त्विक प्रायोजकत्व विनंती पाठवा. आध्यात्मिक तपासणी व अ‍ॅप मालकाच्या मंजुरीनंतर ती येथे 'प्रायोजित • Sponsored' बॅजसह दिसेल."
                                    )
                                }
                            } else {
                                items(approvedPartnersState.data, key = { it.id }) { req ->
                                    ApprovedPartnerCard(request = req)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // User's Own Submissions
                    when (myRequestsState) {
                        is DataUiState.Loading -> item { LoadingRow() }
                        is DataUiState.Error -> item { ErrorBox(myRequestsState.message) }
                        is DataUiState.Success -> {
                            if (myRequestsState.data.isEmpty()) {
                                item {
                                    EmptyPortalBox(
                                        title = "तुमची कोणतीही विनंती नाही",
                                        subtitle = "तुम्ही पाठवलेल्या सर्व जाहिरात/प्रायोजकत्व विनंत्यांची थेट स्थिती (तपासणी सुरू / मंजूर) येथे दिसेल."
                                    )
                                }
                            } else {
                                items(myRequestsState.data, key = { it.id }) { req ->
                                    MySubmissionStatusCard(
                                        request = req,
                                        onDelete = { onDeleteMyRequest(req.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Owner Admin Review Queue
                    when (pendingAdminState) {
                        is DataUiState.Loading -> item { LoadingRow() }
                        is DataUiState.Error -> item { ErrorBox(pendingAdminState.message) }
                        is DataUiState.Success -> {
                            if (pendingAdminState.data.isEmpty()) {
                                item {
                                    EmptyPortalBox(
                                        title = "तपासणीसाठी प्रलंबित विनंत्या नाहीत",
                                        subtitle = "नवीन प्रायोजकत्व विनंती आल्यावर तुम्ही येथून थेट मंजूर किंवा सुधारणा सूचित करू शकता."
                                    )
                                }
                            } else {
                                items(pendingAdminState.data, key = { it.id }) { req ->
                                    AdminModerationCard(
                                        request = req,
                                        onApprove = { note -> onModerateRequest(req.id, true, note) },
                                        onReject = { note -> onModerateRequest(req.id, false, note) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSubmitSheet) {
        PartnerSubmissionSheet(
            isChecking = isCheckingPartner,
            aiCheck = partnerAiCheck,
            isSubmitting = isSubmittingPartner,
            onRunAiCheck = onRunAiCheck,
            onSubmit = { org, cat, headline, desc, placement, url ->
                onSubmitPartnerRequest(org, cat, headline, desc, placement, url) {
                    showSubmitSheet = false
                    selectedTab = 1
                }
            },
            onDismiss = { showSubmitSheet = false }
        )
    }
}

@Composable
private fun ApprovedPartnerCard(request: PartnerRequest) {
    val context = LocalContext.current
    val category = PartnerCategory.fromNameSafe(request.category)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("approved_partner_card_${request.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.partner_sponsored_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = category.labelMarathi,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Text(
                text = request.headlineMarathi,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = request.organizationName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = request.descriptionMarathi,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (request.destinationUrl.startsWith("https://")) {
                OutlinedButton(
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(request.destinationUrl))
                            context.startActivity(intent)
                        } catch (_: Exception) {
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("अधिक माहिती पहा")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun MySubmissionStatusCard(
    request: PartnerRequest,
    onDelete: () -> Unit
) {
    val status = PartnerStatus.fromNameSafe(request.status)
    val badgeColor = when (status) {
        PartnerStatus.APPROVED -> MaterialTheme.colorScheme.secondaryContainer
        PartnerStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
        PartnerStatus.PENDING_REVIEW -> MaterialTheme.colorScheme.tertiaryContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = badgeColor) {
                    Text(
                        text = status.labelMarathi,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "सात्त्विकता गुण: ${request.aiAlignmentScore}/100",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Text(
                text = "${request.organizationName} — ${request.headlineMarathi}",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = request.descriptionMarathi,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (request.reviewerNote.isNotBlank()) {
                Text(
                    text = "तपासणी नोंद: ${request.reviewerNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("विनंती काढा")
            }
        }
    }
}

@Composable
private fun AdminModerationCard(
    request: PartnerRequest,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit
) {
    var reviewNote by remember { mutableStateOf("") }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AdminPanelSettings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "मालक तपासणी • सात्त्विकता: ${request.aiAlignmentScore}/100",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(text = request.organizationName, style = MaterialTheme.typography.titleMedium)
            Text(text = request.headlineMarathi, style = MaterialTheme.typography.titleSmall)
            Text(
                text = request.descriptionMarathi,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "तपासणी टिप्पणी: ${request.aiReviewSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
            OutlinedTextField(
                value = reviewNote,
                onValueChange = { reviewNote = it.take(280) },
                label = { Text("ऐच्छिक टिप्पणी (Reviewer Note)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onReject(reviewNote.ifBlank { "कृपया मजकूर सुधारा." }) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_reject_${request.id}")
                ) {
                    Text("नाकारा")
                }
                Button(
                    onClick = { onApprove(reviewNote.ifBlank { "मंजूर व प्रकाशित." }) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_approve_${request.id}")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("मंजूर करा")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PartnerSubmissionSheet(
    isChecking: Boolean,
    aiCheck: PartnerAiCheckResult?,
    isSubmitting: Boolean,
    onRunAiCheck: (String, PartnerCategory, String, String) -> Unit,
    onSubmit: (String, PartnerCategory, String, String, PartnerPlacementType, String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var orgName by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(PartnerCategory.GRANTH_BOOKS) }
    var selectedPlacement by remember { mutableStateOf(PartnerPlacementType.COMMUNITY_FEED) }
    var headline by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var destinationUrl by remember { mutableStateOf("") }

    val orgTrimmed = orgName.trim()
    val headlineTrimmed = headline.trim()
    val descTrimmed = description.trim()
    val urlTrimmed = destinationUrl.trim()

    val orgError = orgName.isNotEmpty() && orgTrimmed.length < 2
    val headlineError = headline.isNotEmpty() && headlineTrimmed.length < 5
    val descError = description.isNotEmpty() && descTrimmed.length < 10
    val urlError = urlTrimmed.isNotEmpty() && !urlTrimmed.startsWith("https://")
    val formValid = orgTrimmed.length >= 2 && headlineTrimmed.length >= 5 && descTrimmed.length >= 10 && !urlError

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "प्रायोजकत्व / जाहिरात विनंती",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "केवळ सात्त्विक, आध्यात्मिक, शैक्षणिक किंवा समाजोपयोगी जाहिराती स्वीकारल्या जातात.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = orgName,
                onValueChange = { orgName = it.take(100) },
                label = { Text("संस्था / ग्रंथालय / ब्रँडचे नाव *") },
                isError = orgError,
                supportingText = {
                    Text(if (orgError) "किमान २ अक्षरे आवश्यक आहेत" else "${orgName.length}/100")
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("partner_org_input")
            )

            Text(text = "प्रकार निवडा (Category)", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PartnerCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.labelMarathi, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Text(text = "जागा निवडा (Placement)", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PartnerPlacementType.entries.forEach { place ->
                    FilterChip(
                        selected = selectedPlacement == place,
                        onClick = { selectedPlacement = place },
                        label = { Text(place.labelMarathi, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            OutlinedTextField(
                value = headline,
                onValueChange = { headline = it.take(140) },
                label = { Text("थोडक्यात शीर्षक (मराठी/English) *") },
                isError = headlineError,
                supportingText = {
                    Text(if (headlineError) "किमान ५ अक्षरांचे शीर्षक लिहा" else "${headline.length}/140")
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("partner_headline_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(600) },
                label = { Text("सविस्तर सात्त्विक माहिती *") },
                isError = descError,
                supportingText = {
                    Text(if (descError) "किमान १० अक्षरांची माहिती लिहा" else "${description.length}/600")
                },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("partner_desc_input")
            )

            OutlinedTextField(
                value = destinationUrl,
                onValueChange = { destinationUrl = it.take(250) },
                label = { Text("वेबसाइट लिंक (ऐच्छिक, https://...)") },
                isError = urlError,
                supportingText = {
                    if (urlError) {
                        Text("लिंक https:// ने सुरू होणे आवश्यक आहे")
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("partner_url_input")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Step 1: Spiritual Tone Alignment Check
            OutlinedButton(
                onClick = { onRunAiCheck(orgName, selectedCategory, headline, description) },
                enabled = !isChecking && !isSubmitting && formValid,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("partner_ai_check_button")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("सात्त्विकता तपासणी सुरू आहे…")
                } else {
                    Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("टप्पा १: आध्यात्मिक तपासणी करा")
                }
            }

            if (aiCheck != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (aiCheck.aligned && aiCheck.score >= 60) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "आध्यात्मिक सुसंगतता गुण: ${aiCheck.score}/100",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(text = aiCheck.summaryMarathi, style = MaterialTheme.typography.bodySmall)
                        if (aiCheck.suggestionMarathi.isNotBlank()) {
                            Text(
                                text = "सूचना: ${aiCheck.suggestionMarathi}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Step 2: Submit to Firestore Moderation Queue
            Button(
                onClick = {
                    onSubmit(
                        orgName,
                        selectedCategory,
                        headline,
                        description,
                        selectedPlacement,
                        destinationUrl
                    )
                },
                enabled = !isSubmitting && aiCheck != null && aiCheck.aligned && aiCheck.score >= 60,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("partner_submit_final_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("टप्पा २: तपासणीसाठी विनंती पाठवा")
                }
            }
        }
    }
}

@Composable
private fun LoadingRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ErrorBox(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun EmptyPortalBox(title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
