package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.PhoneAuthHelper
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.core.AppAnalytics
import com.example.core.AppErrorTracker
import com.example.core.ClientRateLimiter
import com.example.data.NetworkMonitor
import com.example.ui.components.LegalDocType
import com.example.ui.components.LegalDocumentSheet
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    sessionNotice: String? = null,
    runAutoSignInOnLaunch: Boolean = false
) {
    if (onDismiss != null) {
        BackHandler(onBack = onDismiss)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val networkMonitor = remember(context) { NetworkMonitor.getInstance(context) }
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle()

    var isGoogleLoading by remember { mutableStateOf(false) }
    var isPhoneLoading by remember { mutableStateOf(false) }
    var showPhoneLogin by rememberSaveable { mutableStateOf(false) }
    var countryCode by rememberSaveable { mutableStateOf("+91") }
    var phoneNumberInput by rememberSaveable { mutableStateOf("") }
    var otpCodeInput by rememberSaveable { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var sentPhoneDisplay by rememberSaveable { mutableStateOf("") }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var resendSecondsLeft by rememberSaveable { mutableIntStateOf(0) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember(sessionNotice) { mutableStateOf(sessionNotice) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocType?>(null) }
    var phoneTouched by rememberSaveable { mutableStateOf(false) }
    var otpTouched by rememberSaveable { mutableStateOf(false) }

    val isBusy = isGoogleLoading || isPhoneLoading
    val phoneDigitsValid = PhoneAuthHelper.normalizeE164(countryCode, phoneNumberInput) != null
    val otpDigitsValid = otpCodeInput.length == 6

    LaunchedEffect(resendSecondsLeft) {
        if (resendSecondsLeft > 0) {
            delay(1_000L)
            resendSecondsLeft -= 1
        }
    }

    LaunchedEffect(runAutoSignInOnLaunch, isOnline) {
        if (runAutoSignInOnLaunch && isOnline) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    fun requestOtp(useResendToken: Boolean) {
        phoneTouched = true
        if (!networkMonitor.isCurrentlyOnline()) {
            errorMessage = "मोबाईल OTP साइन इनसाठी कृपया इंटरनेट सुरू करा. [ERR-NET]"
            return
        }
        val e164 = PhoneAuthHelper.normalizeE164(countryCode, phoneNumberInput)
        if (e164 == null) {
            errorMessage = "कृपया वैध १० अंकी मोबाईल नंबर प्रविष्ट करा (उदा. +91 9876543210). [ERR-VALID]"
            return
        }
        val verdict = ClientRateLimiter.checkAndConsume(
            actionKey = "phone_otp",
            maxRequestsInWindow = 3,
            windowMs = 180_000L,
            minIntervalMs = 20_000L
        )
        if (!verdict.allowed) {
            errorMessage = "खूप वेगाने OTP मागवले गेले आहेत. कृपया ${verdict.retryAfterSeconds} सेकंदांनी पुन्हा प्रयत्न करा. [ERR-RATE]"
            return
        }
        keyboardController?.hide()
        isPhoneLoading = true
        errorMessage = null
        infoMessage = null
        PhoneAuthHelper.sendOtp(
            context = context,
            e164PhoneNumber = e164,
            resendToken = if (useResendToken) resendToken else null,
            scope = scope,
            onCodeSent = { verId, token ->
                isPhoneLoading = false
                verificationId = verId
                resendToken = token
                sentPhoneDisplay = e164
                resendSecondsLeft = 60
                otpTouched = false
                AppAnalytics.track("phone_otp_sent")
                infoMessage = "$e164 वर ६ अंकी OTP पाठवला आहे."
            },
            onAutoVerifiedSuccess = {
                isPhoneLoading = false
                AppAnalytics.track("phone_sign_in_auto")
                onAuthSuccess()
            },
            onError = { msg ->
                isPhoneLoading = false
                errorMessage = msg
                AppErrorTracker.recordSimple("मोबाईल OTP", "ERR-PHONE-OTP", msg)
            }
        )
    }

    fun verifyEnteredOtp() {
        otpTouched = true
        val verId = verificationId
        if (verId.isNullOrBlank()) {
            errorMessage = "कृपया प्रथम OTP मागवा. [ERR-VALID]"
            return
        }
        if (!otpDigitsValid) {
            errorMessage = "कृपया संपूर्ण ६ अंकी OTP प्रविष्ट करा. [ERR-VALID]"
            return
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            errorMessage = "OTP पडताळणीसाठी इंटरनेट आवश्यक आहे. [ERR-NET]"
            return
        }
        keyboardController?.hide()
        isPhoneLoading = true
        errorMessage = null
        PhoneAuthHelper.verifyOtpCode(
            verificationId = verId,
            otpCode = otpCodeInput,
            scope = scope,
            onSuccess = {
                isPhoneLoading = false
                AppAnalytics.track("phone_sign_in_verified")
                onAuthSuccess()
            },
            onError = { msg ->
                isPhoneLoading = false
                errorMessage = msg
                AppErrorTracker.recordSimple("OTP पडताळणी", "ERR-OTP-VERIFY", msg)
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_welcome_flute),
                        contentDescription = stringResource(R.string.cd_welcome_art),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = "॥ श्रीमद्भगवद्गीता ॥",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )

                Text(
                    text = stringResource(R.string.auth_welcome_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.auth_welcome_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!showPhoneLogin) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WelcomeFeatureRow(
                            icon = Icons.Filled.RecordVoiceOver,
                            title = "मृदू स्त्री आवाजात संस्कृत व मराठी पठण",
                            subtitle = "प्रथम संस्कृत श्लोक, नंतर मधुर मराठी अर्थ आणि कथाकथन"
                        )
                        WelcomeFeatureRow(
                            icon = Icons.Filled.AutoStories,
                            title = "मूलभूत गीता तत्त्वे, बोधकथा व उदाहरणे",
                            subtitle = "विद्यार्थी, नोकरी-व्यवसाय आणि कौटुंबिक जीवनातील मार्गदर्शन"
                        )
                        WelcomeFeatureRow(
                            icon = Icons.Filled.MusicNote,
                            title = "सौम्य बासरी व सितार पार्श्वसंगीत",
                            subtitle = "अ‍ॅप उघडताच शांत आध्यात्मिक वातावरण"
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!infoMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = infoMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Expandable Mobile Number (OTP) Login Card
                AnimatedVisibility(visible = showPhoneLogin) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_login_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "मोबाईल नंबरने साइन इन",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        showPhoneLogin = false
                                        verificationId = null
                                        otpCodeInput = ""
                                        infoMessage = null
                                        errorMessage = null
                                    },
                                    enabled = !isBusy
                                ) {
                                    Text("बंद")
                                }
                            }

                            if (verificationId == null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = countryCode,
                                        onValueChange = { input ->
                                            val cleaned = input.filter { it.isDigit() || it == '+' }.take(4)
                                            countryCode = if (cleaned.startsWith("+")) cleaned else "+$cleaned"
                                        },
                                        label = { Text("कोड") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Phone,
                                            imeAction = ImeAction.Next
                                        ),
                                        modifier = Modifier
                                            .width(86.dp)
                                            .testTag("phone_country_code_input")
                                    )
                                    OutlinedTextField(
                                        value = phoneNumberInput,
                                        onValueChange = { input ->
                                            phoneNumberInput = input.filter { it.isDigit() }.take(12)
                                            phoneTouched = true
                                            if (errorMessage != null) errorMessage = null
                                        },
                                        label = { Text("मोबाईल नंबर") },
                                        placeholder = { Text("9876543210") },
                                        isError = phoneTouched && phoneNumberInput.isNotEmpty() && !phoneDigitsValid,
                                        supportingText = {
                                            if (phoneTouched && phoneNumberInput.isNotEmpty() && !phoneDigitsValid) {
                                                Text("किमान १० अंकी मोबाईल नंबर टाका")
                                            }
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Phone,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { requestOtp(useResendToken = false) }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("phone_number_input")
                                    )
                                }

                                Button(
                                    onClick = { requestOtp(useResendToken = false) },
                                    enabled = !isBusy && phoneNumberInput.length >= 7,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("send_otp_button")
                                ) {
                                    if (isPhoneLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Sms,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.auth_send_otp))
                                    }
                                }
                            } else {
                                Text(
                                    text = "$sentPhoneDisplay वर आलेला ६ अंकी OTP प्रविष्ट करा:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = otpCodeInput,
                                    onValueChange = { input ->
                                        otpCodeInput = input.filter { it.isDigit() }.take(6)
                                        otpTouched = true
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("६ अंकी OTP") },
                                    placeholder = { Text("123456") },
                                    isError = otpTouched && otpCodeInput.isNotEmpty() && !otpDigitsValid,
                                    supportingText = {
                                        Text("${otpCodeInput.length}/6 अंक")
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.NumberPassword,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { verifyEnteredOtp() }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("otp_code_input")
                                )

                                Button(
                                    onClick = { verifyEnteredOtp() },
                                    enabled = !isBusy && otpCodeInput.length == 6,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("verify_otp_button")
                                ) {
                                    if (isPhoneLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(stringResource(R.string.auth_verify_otp))
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = {
                                            verificationId = null
                                            otpCodeInput = ""
                                            infoMessage = null
                                            errorMessage = null
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("change_phone_number_button")
                                    ) {
                                        Text("नंबर बदला")
                                    }
                                    TextButton(
                                        onClick = { requestOtp(useResendToken = true) },
                                        enabled = !isBusy && resendSecondsLeft == 0,
                                        modifier = Modifier.testTag("resend_otp_button")
                                    ) {
                                        Text(
                                            if (resendSecondsLeft > 0) {
                                                "पुन्हा पाठवा (${resendSecondsLeft}s)"
                                            } else {
                                                "पुन्हा OTP पाठवा"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Primary Google Sign-In Button
                Button(
                    onClick = {
                        if (!networkMonitor.isCurrentlyOnline()) {
                            errorMessage = "Google साइन इनसाठी कृपया इंटरनेट सुरू करा."
                            return@Button
                        }
                        isGoogleLoading = true
                        errorMessage = null
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isGoogleLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isGoogleLoading = false
                                errorMessage = msg
                                AppErrorTracker.recordSimple("Google साइन इन", "ERR-GOOGLE-AUTH", msg)
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isGoogleLoading = false
                                errorMessage = "साइन इन रद्द झाले. कृपया सुरू ठेवण्यासाठी Google खाते निवडा."
                            }
                        )
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isGoogleLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Login,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.auth_sign_in_google),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                // Secondary Mobile Number OTP Login Toggle
                if (!showPhoneLogin) {
                    FilledTonalButton(
                        onClick = {
                            showPhoneLogin = true
                            errorMessage = null
                            infoMessage = null
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("phone_sign_in_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhoneAndroid,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.auth_sign_in_phone),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (onDismiss != null) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("continue_guest_button")
                    ) {
                        Text(
                            text = "नंतर करा — थेट अ‍ॅपमध्ये जा",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Text(
                    text = "तुमचे जतन केलेले श्लोक, प्रश्न आणि सेवा पोर्टल सुरक्षितपणे सिंक होतात.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { activeLegalDoc = LegalDocType.PRIVACY_POLICY },
                        modifier = Modifier.testTag("auth_privacy_policy_button")
                    ) {
                        Text("गोपनीयता धोरण", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { activeLegalDoc = LegalDocType.TERMS_OF_SERVICE },
                        modifier = Modifier.testTag("auth_terms_button")
                    ) {
                        Text("वापर अटी (Terms)", style = MaterialTheme.typography.labelSmall)
                    }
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
}

@Composable
private fun WelcomeFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
