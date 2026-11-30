package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppErrorTracker
import com.example.core.TrackedError

enum class LegalDocType {
    PRIVACY_POLICY,
    TERMS_OF_SERVICE
}

/**
 * Full-screen scrollable ModalBottomSheet for Privacy Policy and Terms of Service,
 * accessible from both AuthScreen and Settings for complete Play Store compliance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocumentSheet(
    docType: LegalDocType,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isPrivacy = docType == LegalDocType.PRIVACY_POLICY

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
                .padding(bottom = 28.dp)
                .testTag(if (isPrivacy) "privacy_policy_sheet" else "terms_of_service_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isPrivacy) Icons.Filled.PrivacyTip else Icons.Filled.Gavel,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = if (isPrivacy) "गोपनीयता धोरण • Privacy Policy" else "वापर अटी • Terms of Service",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Gita Bodh (गीता बोध) • प्रभावी: २०२६",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isPrivacy) {
                LegalSectionCard(
                    heading = "१. आम्ही कोणती माहिती संकलित करतो (Data We Collect)",
                    body = "• साइन-इन माहिती: Google किंवा मोबाईल नंबर (OTP) द्वारे साइन इन केल्यास तुमचा युनिक खाते आयडी (UID), ईमेल किंवा मोबाईल नंबर सुरक्षितपणे Firebase Authentication मध्ये साठवला जातो.\n" +
                        "• साधना डेटा: तुमचे जतन केलेले श्लोक, वैयक्तिक मनन नोंदी, 'गीता प्रश्न' इतिहास आणि प्रायोजकत्व विनंत्या Firebase Firestore मध्ये केवळ तुमच्या खात्यासाठी संरक्षित (Row-Level Security) असतात.\n" +
                        "• शून्य अनावश्यक परवानग्या: आम्ही तुमचे संपर्क, फोटो गॅलरी, कॅमेरा किंवा GPS लोकेशन कधीही मागत नाही."
                )
                LegalSectionCard(
                    heading = "२. डेटाचा वापर व सुरक्षा (How We Use & Protect Data)",
                    body = "• तुमचा डेटा केवळ डिव्हाइसवर व क्लाउडवर तुमची गीता साधना सिंक ठेवण्यासाठी, आवाज व प्रश्नोत्तरे तयार करण्यासाठी आणि दैनिक स्मरणपत्र पाठवण्यासाठी वापरला जातो.\n" +
                        "• सर्व डेटा ट्रान्झिटमध्ये HTTPS/TLS द्वारे एन्क्रिप्टेड असतो आणि तुमच्या खात्यातील नोंदी फक्त तुम्हीच पाहू व बदलू शकता."
                )
                LegalSectionCard(
                    heading = "३. जाहिराती व संमती (Ads & Consent)",
                    body = "• अ‍ॅप मोफत ठेवण्यासाठी मर्यादित जाहिराती दाखवल्या जातात. जाहिरात संमती (UMP) आणि गोपनीयता प्राधान्ये Android मानकांनुसार व्यवस्थापित केली जातात."
                )
                LegalSectionCard(
                    heading = "४. डेटा बॅकअप व खाते कायमचे हटवणे (Your Rights)",
                    body = "• तुम्ही सेटिंग्जमधील 'डेटा बॅकअप (JSON)' पर्यायावरून तुमचा सर्व डेटा कधीही एक्सपोर्ट करू शकता.\n" +
                        "• तुम्ही सेटिंग्जमधील 'खाते कायमचे हटवा (Delete Account)' बटण दाबून तुमचे खाते, सर्व क्लाउड बुकमार्क्स, मनन नोंदी, प्रश्नोत्तरे व विनंत्या तात्काळ आणि कायमच्या हटवू शकता."
                )
            } else {
                LegalSectionCard(
                    heading = "१. आध्यात्मिक व शैक्षणिक उद्देश (Spiritual & Educational Purpose)",
                    body = "• गीता बोध (Gita Bodh) हे श्रीमद्भगवद्गीतेचे श्लोक, मराठी अर्थ, बोधकथा आणि धर्मचिंतन यांसाठी तयार केलेले शैक्षणिक व आध्यात्मिक अ‍ॅप आहे.\n" +
                        "• अ‍ॅपमधील कोणतेही उत्तर किंवा श्लोक स्पष्टीकरण वैद्यकीय, मानसिक उपचार, कायदेशीर किंवा आर्थिक सल्ल्याचा पर्याय नाही."
                )
                LegalSectionCard(
                    heading = "२. योग्य वापर व मर्यादा (Acceptable Use & Fair Limits)",
                    body = "• 'गीता प्रश्न' विभाग केवळ श्रीमद्भगवद्गीता, धर्म, कर्म, भक्ती व मनःशांती या विषयांसाठी आहे.\n" +
                        "• सर्व्हरची गुणवत्ता व वेग टिकवण्यासाठी स्वयंचलित विनंती मर्यादा (Rate Limiting) लागू आहे. अयोग्य, अपमानास्पद किंवा स्पॅम मजकूर पाठवण्यास मनाई आहे."
                )
                LegalSectionCard(
                    heading = "३. सेवा व प्रायोजक पोर्टल (Partner Submissions)",
                    body = "• सेवा पोर्टलवरील प्रत्येक प्रायोजकत्व विनंती आध्यात्मिक सुसंगतता तपासणी व अ‍ॅप मालकाच्या मंजुरीनंतरच प्रसिद्ध केली जाते. नियमांचे उल्लंघन करणाऱ्या विनंत्या नाकारण्याचा अधिकार राखून ठेवला आहे."
                )
                LegalSectionCard(
                    heading = "४. खाते व सेवा उपलब्धता (Account & Availability)",
                    body = "• अ‍ॅपच्या मुख्य क्लाउड व ऑडिओ सेवांसाठी सक्रिय इंटरनेट कनेक्शन आवश्यक आहे.\n" +
                        "• तुम्ही तुमचे खाते कधीही सेटिंग्जमधून कायमचे बंद व हटवू शकता."
                )
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("legal_sheet_close_button")
            ) {
                Text("समजले • Close")
            }
        }
    }
}

@Composable
private fun LegalSectionCard(heading: String, body: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * In-app Error Diagnostics & Usage Analytics Inspector so any failure code/reason is transparent
 * and shareable for rapid debugging.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErrorDiagnosticsSheet(
    errors: List<TrackedError>,
    analyticsSummary: Map<String, Int>,
    onClearErrors: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .padding(bottom = 28.dp)
                .testTag("error_diagnostics_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.BugReport,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "त्रुटी नोंदी व वापर आकडेवारी",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Error Tracking & Usage Analytics",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (analyticsSummary.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "वापर नोंदी (App Analytics)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        analyticsSummary.entries.sortedByDescending { it.value }.take(8).forEach { (event, count) ->
                            Text(
                                text = "• $event: $count",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (errors.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "सध्या कोणतीही त्रुटी नोंदवलेली नाही — सर्व सेवा सुरळीत चालू आहेत!",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Gita Bodh Diagnostics Log")
                                putExtra(Intent.EXTRA_TEXT, AppErrorTracker.exportAsPlainText())
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "त्रुटी अहवाल शेअर करा"))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("शेअर करा")
                    }
                    OutlinedButton(
                        onClick = onClearErrors,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("नोंदी पुसा")
                    }
                }

                errors.forEach { err ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${err.area} [${err.code}]",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = err.formattedTime(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = err.userMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Details: ${err.technicalDetail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
