package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.Intent
import com.example.ads.AdMobAdaptiveBanner
import com.example.ads.AdMobManager
import com.example.audio.IndianClassicalAmbientEngine
import com.example.auth.AuthSessionManager
import com.example.auth.AuthSessionState
import com.example.core.AppAnalytics
import com.example.core.AppErrorTracker
import com.example.data.NarrationStage
import com.example.data.NetworkMonitor
import com.example.data.PartnerPlacementType
import com.example.data.PreferencesRepository
import com.example.data.ShlokaContent
import com.example.data.configureAppCheck
import com.example.notifications.DailySadhanaReminderScheduler
import com.example.ui.components.AmbientMusicPill
import com.example.ui.components.CreatorAudioStudioSheet
import com.example.ui.components.OfflineBlockingOverlay
import com.example.ui.components.ShlokaQuoteShareSheet
import com.example.ui.components.SoundAndSettingsSheet
import com.example.ui.screens.AskGitaScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PartnerPortalScreen
import com.example.ui.screens.SavedBookmarksScreen
import com.example.ui.screens.ShlokaDetailScreen
import com.example.ui.screens.ShlokaNotFoundScreen
import com.example.data.VoicePlaybackStatus
import com.example.ui.theme.GitaBodhTheme
import com.example.viewmodel.DataUiState
import com.example.viewmodel.GitaViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTagName: String
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_home"),
    ASK_GITA(R.string.nav_ask_gita, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_tab_ask"),
    SAVED(R.string.nav_saved, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_tab_saved"),
    PARTNER(R.string.nav_partner, Icons.Filled.VolunteerActivism, Icons.Outlined.VolunteerActivism, "nav_tab_partner")
}

class MainActivity : ComponentActivity() {

    private lateinit var ambientEngine: IndianClassicalAmbientEngine
    private lateinit var adMobManager: AdMobManager
    private lateinit var authSessionManager: AuthSessionManager
    private var pendingDeepLinkShlokaId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent BEFORE UI/ViewModels
        configureAppCheck(this, intent)

        // Initialize crash/error diagnostics tracker & lightweight product analytics
        AppErrorTracker.init(applicationContext)
        AppAnalytics.init(applicationContext)
        AppAnalytics.track("app_opened")

        enableEdgeToEdge()

        pendingDeepLinkShlokaId = intent?.getStringExtra(DailySadhanaReminderScheduler.EXTRA_OPEN_DAILY_SHLOKA)
        runCatching { DailySadhanaReminderScheduler.ensureChannelCreated(this) }

        ambientEngine = IndianClassicalAmbientEngine()
        adMobManager = AdMobManager(applicationContext)
        authSessionManager = AuthSessionManager(applicationContext)

        setContent {
            GitaBodhRoot(
                activity = this,
                ambientEngine = ambientEngine,
                adMobManager = adMobManager,
                authSessionManager = authSessionManager,
                deepLinkShlokaId = pendingDeepLinkShlokaId,
                onConsumeDeepLink = { pendingDeepLinkShlokaId = null }
            )
        }

        // Defer AdMob UMP + SDK init off the first cold-start frame (after startup notification prompt)
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed && NetworkMonitor.getInstance(applicationContext).isCurrentlyOnline()) {
                runCatching { adMobManager.initializeWithConsent(this) }
            }
        }, 1_800L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val deepLinkId = intent.getStringExtra(DailySadhanaReminderScheduler.EXTRA_OPEN_DAILY_SHLOKA)
        if (!deepLinkId.isNullOrBlank()) {
            pendingDeepLinkShlokaId = deepLinkId
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::authSessionManager.isInitialized) {
            authSessionManager.release()
        }
        if (::ambientEngine.isInitialized) {
            ambientEngine.release()
        }
    }
}

@Composable
private fun GitaBodhRoot(
    activity: MainActivity,
    ambientEngine: IndianClassicalAmbientEngine,
    adMobManager: AdMobManager,
    authSessionManager: AuthSessionManager,
    deepLinkShlokaId: String?,
    onConsumeDeepLink: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(activity) { runCatching { CredentialManager.create(activity) }.getOrNull() }
    val networkMonitor = remember(activity) { NetworkMonitor.getInstance(activity.applicationContext) }
    val preferencesRepository = remember(activity) { PreferencesRepository(activity.applicationContext) }
    val rootPreferences by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle()
    val sessionState by authSessionManager.sessionState.collectAsStateWithLifecycle()
    var skippedAuthForSession by rememberSaveable { mutableStateOf(false) }
    var startupPermissionPromptDispatched by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            preferencesRepository.markInitialPermissionsPrompted()
            if (granted) {
                val hour = rootPreferences?.reminderHour ?: 7
                val minute = rootPreferences?.reminderMinute ?: 0
                preferencesRepository.setDailyReminder(enabled = true, hour = hour, minute = minute)
                DailySadhanaReminderScheduler.scheduleDailyReminder(activity.applicationContext, hour, minute)
            }
        }
    }

    // Automatically request Notifications permission on first install launch so daily reminders work out of the box
    LaunchedEffect(rootPreferences, isOnline) {
        val prefs = rootPreferences ?: return@LaunchedEffect
        if (!prefs.initialPermissionsPrompted && !startupPermissionPromptDispatched && isOnline) {
            startupPermissionPromptDispatched = true
            delay(350L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !DailySadhanaReminderScheduler.hasNotificationPermission(activity)
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                preferencesRepository.markInitialPermissionsPrompted()
                if (!prefs.reminderEnabled) {
                    preferencesRepository.setDailyReminder(enabled = true, hour = prefs.reminderHour, minute = prefs.reminderMinute)
                }
                DailySadhanaReminderScheduler.scheduleDailyReminder(
                    activity.applicationContext,
                    prefs.reminderHour,
                    prefs.reminderMinute
                )
            }
        }
    }

    // Pause/resume ambient audio and re-initialize online services when connectivity changes
    LaunchedEffect(isOnline) {
        if (isOnline) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                ambientEngine.onAppForeground()
            }
            runCatching { adMobManager.initializeWithConsent(activity) }
            authSessionManager.restoreOrValidateSession(
                activityContext = activity,
                credentialManager = credentialManager,
                forceCheck = false
            )
        } else {
            ambientEngine.onAppBackground()
        }
    }

    // Cold-start persistent session validation / silent Credential Manager restore
    LaunchedEffect(authSessionManager, credentialManager) {
        authSessionManager.restoreOrValidateSession(
            activityContext = activity,
            credentialManager = credentialManager,
            forceCheck = true
        )
    }

    DisposableEffect(lifecycleOwner, ambientEngine, authSessionManager, credentialManager, networkMonitor) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    val onlineNow = networkMonitor.refresh()
                    if (onlineNow) {
                        ambientEngine.onAppForeground()
                    } else {
                        ambientEngine.onAppBackground()
                    }
                    scope.launch {
                        authSessionManager.restoreOrValidateSession(
                            activityContext = activity,
                            credentialManager = credentialManager,
                            forceCheck = false
                        )
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    networkMonitor.refresh()
                }
                Lifecycle.Event.ON_STOP -> ambientEngine.onAppBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(sessionState) {
        if (sessionState is AuthSessionState.Authenticated) {
            skippedAuthForSession = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val currentRootPrefs = rootPreferences
        if (currentRootPrefs != null && !currentRootPrefs.onboardingCompleted) {
            GitaBodhTheme(darkTheme = currentRootPrefs.darkSandhyaTheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    OnboardingScreen(
                        initialAmbientEnabled = currentRootPrefs.ambientMusicEnabled,
                        initialReminderEnabled = true,
                        onComplete = { ambientOn, reminderOn ->
                            scope.launch {
                                preferencesRepository.setAmbientMusicEnabled(ambientOn)
                                preferencesRepository.setOnboardingCompleted(true)
                                if (reminderOn && DailySadhanaReminderScheduler.hasNotificationPermission(activity)) {
                                    preferencesRepository.setDailyReminder(
                                        enabled = true,
                                        hour = currentRootPrefs.reminderHour,
                                        minute = currentRootPrefs.reminderMinute
                                    )
                                    DailySadhanaReminderScheduler.scheduleDailyReminder(
                                        activity.applicationContext,
                                        currentRootPrefs.reminderHour,
                                        currentRootPrefs.reminderMinute
                                    )
                                } else if (!reminderOn) {
                                    preferencesRepository.setDailyReminder(
                                        enabled = false,
                                        hour = currentRootPrefs.reminderHour,
                                        minute = currentRootPrefs.reminderMinute
                                    )
                                    DailySadhanaReminderScheduler.cancelDailyReminder(activity.applicationContext)
                                }
                                AppAnalytics.track("onboarding_completed")
                            }
                        }
                    )
                }
            }
        } else when (val state = sessionState) {
        is AuthSessionState.Restoring -> {
            GitaBodhTheme(darkTheme = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "॥ गीता बोध ॥",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp
                            )
                        }
                    }
                }
            }
        }

        is AuthSessionState.Unauthenticated -> {
            if (!skippedAuthForSession) {
                GitaBodhTheme(darkTheme = false) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        AuthScreen(
                            onAuthSuccess = {
                                authSessionManager.onInteractiveSignInSucceeded()
                                skippedAuthForSession = false
                            },
                            onDismiss = { skippedAuthForSession = true },
                            sessionNotice = state.noticeMessage,
                            runAutoSignInOnLaunch = false
                        )
                    }
                }
            } else {
                val sessionKey = "guest_preview"
                key(sessionKey) {
                    val viewModel: GitaViewModel = viewModel(
                        key = sessionKey,
                        factory = GitaViewModel.Factory(
                            context = activity.applicationContext,
                            isAuthenticated = false,
                            ambientEngine = ambientEngine,
                            adMobManager = adMobManager
                        )
                    )
                    GitaBodhApp(
                        activity = activity,
                        isSignedIn = false,
                        userEmail = null,
                        viewModel = viewModel,
                        deepLinkShlokaId = deepLinkShlokaId,
                        onConsumeDeepLink = onConsumeDeepLink,
                        onRequestSignIn = { skippedAuthForSession = false },
                        onSignOut = {
                            scope.launch {
                                authSessionManager.signOutExplicitly(credentialManager)
                                skippedAuthForSession = false
                            }
                        },
                        onDeleteAccountPermanently = {
                            viewModel.clearLocalAppData()
                        }
                    )
                }
            }
        }

        is AuthSessionState.Authenticated -> {
            val uid = state.user.uid
            val accountLabel = state.user.email?.takeIf { it.isNotBlank() }
                ?: state.user.phoneNumber?.takeIf { it.isNotBlank() }
                ?: state.user.displayName?.takeIf { it.isNotBlank() }
                ?: "गीता साधक"
            key(uid) {
                val viewModel: GitaViewModel = viewModel(
                    key = uid,
                    factory = GitaViewModel.Factory(
                        context = activity.applicationContext,
                        isAuthenticated = true,
                        ambientEngine = ambientEngine,
                        adMobManager = adMobManager
                    )
                )
                GitaBodhApp(
                    activity = activity,
                    isSignedIn = true,
                    userEmail = accountLabel,
                    viewModel = viewModel,
                    deepLinkShlokaId = deepLinkShlokaId,
                    onConsumeDeepLink = onConsumeDeepLink,
                    onRequestSignIn = { skippedAuthForSession = false },
                    onSignOut = {
                        scope.launch {
                            authSessionManager.signOutExplicitly(credentialManager)
                            skippedAuthForSession = false
                        }
                    },
                    onDeleteAccountPermanently = {
                        scope.launch {
                            viewModel.stopVoiceNarration()
                            val result = authSessionManager.deleteAccountPermanently(
                                credentialManager = credentialManager,
                                deleteCloudDataFirst = { viewModel.purgeAllCloudDataForAccountDeletion() }
                            )
                            result.onSuccess {
                                skippedAuthForSession = false
                            }.onFailure { err ->
                                viewModel.showUserMessage(
                                    err.message ?: "खाते हटवताना त्रुटी आली. कृपया पुन्हा साइन इन करून प्रयत्न करा."
                                )
                            }
                        }
                    }
                )
            }
        }
        }

        // Full-screen blocking overlay when device is offline (covers Splash, Auth, and App screens)
        GitaBodhTheme(darkTheme = rootPreferences?.darkSandhyaTheme ?: false) {
            OfflineBlockingOverlay(
                visible = !isOnline,
                onRetryCheck = { networkMonitor.refresh() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GitaBodhApp(
    activity: MainActivity,
    isSignedIn: Boolean,
    userEmail: String?,
    viewModel: GitaViewModel,
    deepLinkShlokaId: String?,
    onConsumeDeepLink: () -> Unit,
    onRequestSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccountPermanently: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val bookmarksState by viewModel.bookmarksState.collectAsStateWithLifecycle()
    val questionsState by viewModel.questionsState.collectAsStateWithLifecycle()
    val approvedPartnersState by viewModel.approvedPartnersState.collectAsStateWithLifecycle()
    val myPartnerRequestsState by viewModel.myPartnerRequestsState.collectAsStateWithLifecycle()
    val pendingAdminRequestsState by viewModel.pendingAdminRequestsState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var openedShlokaId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSoundSettings by remember { mutableStateOf(false) }
    var showAudioStudio by remember { mutableStateOf(false) }
    var sharingShloka by remember { mutableStateOf<ShlokaContent?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(deepLinkShlokaId) {
        if (!deepLinkShlokaId.isNullOrBlank()) {
            openedShlokaId = deepLinkShlokaId
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(uiState.shouldPromptInterstitial) {
        if (uiState.shouldPromptInterstitial) {
            viewModel.consumeInterstitialIfPending(activity)
        }
    }

    // Immediately halt voice playback whenever the device disconnects from the internet
    LaunchedEffect(isOnline) {
        if (!isOnline) {
            viewModel.stopVoiceNarration()
        }
    }

    GitaBodhTheme(darkTheme = preferences.darkSandhyaTheme) {
        val activeShloka = openedShlokaId?.let { viewModel.getShlokaById(it) }
        val isNotFoundOpen = openedShlokaId != null && activeShloka == null
        val isPlayerOpen = activeShloka != null || isNotFoundOpen
        val bookmarksList = (bookmarksState as? DataUiState.Success)?.data.orEmpty()
        val approvedPartners = (approvedPartnersState as? DataUiState.Success)?.data.orEmpty()
        val mergedCompletedIds = remember(preferences.completedShlokaIds, bookmarksList) {
            preferences.completedShlokaIds + bookmarksList.filter { it.completed }.map { it.id }
        }
        val layoutDirection = LocalLayoutDirection.current

        fun navigateToTab(tab: MainTab) {
            if (isPlayerOpen) {
                viewModel.stopVoiceNarration()
                viewModel.clearPreListenAdSession()
                openedShlokaId = null
            }
            currentTab = tab
            AppAnalytics.track("tab_viewed", tab.name)
        }

        fun onCenterAudioPlayerClick() {
            if (activeShloka != null) {
                val activeStage = if (uiState.voiceState.activeShlokaId == activeShloka.id &&
                    uiState.voiceState.stage != NarrationStage.IDLE
                ) {
                    uiState.voiceState.stage
                } else {
                    preferences.lastPlayedStage
                }
                viewModel.playShlokaStageWithAd(activity, activeShloka, activeStage)
            } else {
                viewModel.resumeFromCenterPlayer(activity) { id ->
                    openedShlokaId = id
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp
            val leftTabs = listOf(MainTab.HOME, MainTab.ASK_GITA)
            val rightTabs = listOf(MainTab.SAVED, MainTab.PARTNER)
            val isVoiceActive = uiState.voiceState.status == VoicePlaybackStatus.PLAYING ||
                uiState.voiceState.status == VoicePlaybackStatus.PREPARING
            val resumeProgress = if (isVoiceActive) {
                uiState.voiceState.playbackProgress
            } else {
                preferences.lastPlayedProgressFraction
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (!isPlayerOpen) {
                        TopAppBar(
                            title = {
                                Text(
                                    text = when (currentTab) {
                                        MainTab.HOME -> "गीता बोध"
                                        MainTab.ASK_GITA -> "गीता प्रश्न"
                                        MainTab.SAVED -> "जतन श्लोक"
                                        MainTab.PARTNER -> "सेवा पोर्टल"
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            actions = {
                                AmbientMusicPill(
                                    isPlaying = preferences.ambientMusicEnabled,
                                    style = preferences.ambientMusicStyle,
                                    onClick = { showSoundSettings = true },
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                IconButton(
                                    onClick = {
                                        if (isSignedIn) {
                                            showSoundSettings = true
                                        } else {
                                            onRequestSignIn()
                                        }
                                    },
                                    modifier = Modifier.testTag("top_bar_account_button")
                                ) {
                                    Icon(
                                        imageVector = if (isSignedIn) {
                                            Icons.Filled.AccountCircle
                                        } else {
                                            Icons.Outlined.AccountCircle
                                        },
                                        contentDescription = stringResource(R.string.cd_account_profile),
                                        tint = if (isSignedIn) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!useNavRail) {
                        Column {
                            if (!isPlayerOpen && isOnline) {
                                AdMobAdaptiveBanner()
                            }
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                leftTabs.forEach { tab ->
                                    val selected = !isPlayerOpen && currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                        modifier = Modifier.testTag(tab.testTagName)
                                    )
                                }

                                // Center Elevated Audio Player Resume Button
                                Box(
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CenterAudioPlayerNavButton(
                                        isSelected = isPlayerOpen,
                                        isPlaying = isVoiceActive,
                                        hasHistory = preferences.hasListeningHistory || isPlayerOpen,
                                        shlokaRefLabel = activeShloka?.let { "${it.chapter}.${it.verse}" }
                                            ?: preferences.lastPlayedShortRef,
                                        progressFraction = resumeProgress,
                                        onClick = ::onCenterAudioPlayerClick
                                    )
                                }

                                rightTabs.forEach { tab ->
                                    val selected = !isPlayerOpen && currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                        modifier = Modifier.testTag(tab.testTagName)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                            top = if (isPlayerOpen) 0.dp else innerPadding.calculateTopPadding(),
                            bottom = innerPadding.calculateBottomPadding()
                        )
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            leftTabs.forEach { tab ->
                                val selected = !isPlayerOpen && currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTagName)
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            CenterAudioPlayerNavButton(
                                isSelected = isPlayerOpen,
                                isPlaying = isVoiceActive,
                                hasHistory = preferences.hasListeningHistory || isPlayerOpen,
                                shlokaRefLabel = activeShloka?.let { "${it.chapter}.${it.verse}" }
                                    ?: preferences.lastPlayedShortRef,
                                progressFraction = resumeProgress,
                                onClick = ::onCenterAudioPlayerClick
                            )
                            Spacer(Modifier.height(8.dp))

                            rightTabs.forEach { tab ->
                                val selected = !isPlayerOpen && currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTagName)
                                )
                            }
                        }
                    }

                    if (activeShloka != null) {
                        val patron = approvedPartners.firstOrNull {
                            it.placementType == PartnerPlacementType.CHAPTER_PATRON.name
                        } ?: approvedPartners.firstOrNull()

                        Box(modifier = Modifier.fillMaxSize()) {
                            ShlokaDetailScreen(
                                shloka = activeShloka,
                                bookmark = bookmarksList.firstOrNull { it.id == activeShloka.id },
                                isCompleted = mergedCompletedIds.contains(activeShloka.id),
                                voiceState = uiState.voiceState,
                                preferences = preferences,
                                patronSponsor = patron,
                                onBack = {
                                    viewModel.stopVoiceNarration()
                                    viewModel.clearPreListenAdSession()
                                    openedShlokaId = null
                                },
                                onPlayStage = { stage -> viewModel.playShlokaStageWithAd(activity, activeShloka, stage) },
                                onSeekVoice = { fraction -> viewModel.seekVoiceTo(fraction) },
                                onStopVoice = { viewModel.stopVoiceNarration() },
                                onToggleBookmark = { viewModel.toggleBookmark(activeShloka) },
                                onMarkCompleted = { viewModel.markShlokaCompleted(activeShloka) },
                                onShareShloka = { sharingShloka = activeShloka },
                                onSaveNote = { note -> viewModel.saveReflectionNote(activeShloka, note) },
                                onOpenSoundSettings = { showSoundSettings = true },
                                embeddedInScaffold = true
                            )
                        }
                    } else if (isNotFoundOpen) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            ShlokaNotFoundScreen(
                                requestedId = openedShlokaId.orEmpty(),
                                onGoHome = { openedShlokaId = null },
                                onOpenDailyShloka = { openedShlokaId = "ch2_v47" }
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .widthIn(max = 760.dp)
                                    .fillMaxSize()
                            ) {
                                when (currentTab) {
                                    MainTab.HOME -> HomeScreen(
                                        selectedChapter = uiState.selectedChapterFilter,
                                        generatedShlokas = uiState.generatedShlokas,
                                        chapterPreviews = uiState.chapterPreviews,
                                        isLoadingChapterPreviews = uiState.isLoadingChapterPreviews,
                                        bookmarks = bookmarksList,
                                        preferences = preferences,
                                        completedShlokaIds = mergedCompletedIds,
                                        loadingShlokaId = uiState.loadingShlokaId,
                                        shlokaGenError = uiState.shlokaGenError,
                                        onSelectChapter = viewModel::selectChapterFilter,
                                        onOpenVerse = { ch, vs, autoPlay ->
                                            viewModel.openShlokaWithParallelAd(
                                                activity = activity,
                                                chapter = ch,
                                                verse = vs,
                                                autoPlaySanskrit = autoPlay
                                            ) { id ->
                                                openedShlokaId = id
                                            }
                                        },
                                        onToggleShlokaCompleted = viewModel::toggleShlokaCompleted,
                                        onLoadMorePreviews = viewModel::loadMoreChapterPreviews,
                                        onShareShloka = { shloka -> sharingShloka = shloka },
                                        onDismissGenError = viewModel::clearShlokaGenError
                                    )

                                    MainTab.ASK_GITA -> AskGitaScreen(
                                        questionsState = questionsState,
                                        remainingCredits = preferences.bonusQaCredits,
                                        isAsking = uiState.isAskingGita,
                                        askError = uiState.askGitaError,
                                        askDeclineNotice = uiState.askGitaDeclineNotice,
                                        askAcceptedCount = uiState.askGitaAcceptedCount,
                                        voiceState = uiState.voiceState,
                                        parseShlokaRef = viewModel::parseShlokaReference,
                                        onAskQuestion = viewModel::submitGitaQuestion,
                                        onClearNotices = viewModel::clearAskGitaNotices,
                                        onUnlockCreditsWithAd = viewModel::unlockBonusQaCreditsWithRewardedAd,
                                        onPlayAnswerVoice = viewModel::playQaAnswerInGentleVoice,
                                        onOpenReferencedShloka = { ch, vs ->
                                            viewModel.openShlokaWithParallelAd(
                                                activity = activity,
                                                chapter = ch,
                                                verse = vs,
                                                autoPlaySanskrit = false
                                            ) { id ->
                                                openedShlokaId = id
                                            }
                                        },
                                        onReportQuestion = viewModel::reportQaAnswer,
                                        onDeleteQuestion = viewModel::deleteQuestion
                                    )

                                    MainTab.SAVED -> SavedBookmarksScreen(
                                        isSignedIn = isSignedIn,
                                        bookmarksState = bookmarksState,
                                        onOpenBookmarkedVerse = { ch, vs ->
                                            viewModel.openShlokaWithParallelAd(
                                                activity = activity,
                                                chapter = ch,
                                                verse = vs,
                                                autoPlaySanskrit = false
                                            ) { id ->
                                                openedShlokaId = id
                                            }
                                        },
                                        onRemoveBookmark = { id ->
                                            viewModel.removeBookmarkById(id)
                                        },
                                        onRequestSignIn = onRequestSignIn
                                    )

                                    MainTab.PARTNER -> PartnerPortalScreen(
                                        isSignedIn = isSignedIn,
                                        isOwnerAdmin = viewModel.isOwnerAdmin,
                                        approvedPartnersState = approvedPartnersState,
                                        myRequestsState = myPartnerRequestsState,
                                        pendingAdminState = pendingAdminRequestsState,
                                        isCheckingPartner = uiState.isCheckingPartner,
                                        partnerAiCheck = uiState.partnerAiCheck,
                                        isSubmittingPartner = uiState.isSubmittingPartner,
                                        onRunAiCheck = viewModel::runPartnerAlignmentCheck,
                                        onClearAiCheck = viewModel::clearPartnerCheck,
                                        onSubmitPartnerRequest = viewModel::submitPartnerRequest,
                                        onModerateRequest = viewModel::moderatePartnerRequest,
                                        onDeleteMyRequest = viewModel::deletePartnerRequest,
                                        onRequestSignIn = onRequestSignIn
                                    )
                                }
                            }
                            if (useNavRail && isOnline) {
                                AdMobAdaptiveBanner()
                            }
                        }
                    }
                }
            }
        }

        if (showSoundSettings) {
            SoundAndSettingsSheet(
                preferences = preferences,
                userEmail = userEmail,
                onToggleAmbient = viewModel::setAmbientMusicEnabled,
                onSelectAmbientStyle = viewModel::setAmbientMusicStyle,
                onVolumeChange = viewModel::setAmbientVolume,
                onSelectVoicePersona = viewModel::setVoicePersona,
                onToggleAutoAdvance = viewModel::setAutoAdvance,
                onToggleDarkSandhya = viewModel::setDarkSandhyaTheme,
                onUpdateDailyReminder = viewModel::updateDailyReminder,
                onTestReminder = viewModel::sendTestReminderNotification,
                onClearLocalData = viewModel::clearLocalAppData,
                onOpenCreatorAudioStudio = {
                    showSoundSettings = false
                    showAudioStudio = true
                },
                onExportDataBackup = {
                    val backupJson = viewModel.buildUserBackupJson()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_SUBJECT, "Gita Bodh Backup (JSON)")
                        putExtra(Intent.EXTRA_TEXT, backupJson)
                    }
                    runCatching {
                        activity.startActivity(
                            Intent.createChooser(shareIntent, "गीता बोध डेटा बॅकअप सेव्ह / शेअर करा")
                        )
                    }.onFailure { err ->
                        viewModel.showUserMessage(
                            AppErrorTracker.explainAndTrack("डेटा बॅकअप शेअर", err)
                        )
                    }
                },
                onDeleteCloudData = viewModel::deleteMyCloudData,
                onDeleteAccountPermanently = {
                    showSoundSettings = false
                    onDeleteAccountPermanently()
                },
                onSignIn = {
                    showSoundSettings = false
                    onRequestSignIn()
                },
                onSignOut = {
                    showSoundSettings = false
                    viewModel.stopVoiceNarration()
                    onSignOut()
                },
                onDismiss = { showSoundSettings = false }
            )
        }

        if (showAudioStudio) {
            val loadedShlokaCount = remember(uiState.generatedShlokas) {
                viewModel.getAllLoadedShlokas().size
            }
            CreatorAudioStudioSheet(
                preferences = preferences,
                loadedShlokaCount = loadedShlokaCount,
                savedAudioClipsCount = uiState.savedAudioClipsCount,
                savedAudioTotalBytes = uiState.savedAudioTotalBytes,
                bulkState = uiState.bulkAudioState,
                onRefreshSummary = viewModel::refreshSavedAudioSummary,
                onSaveHostedAudioUrl = viewModel::setHostedAudioBaseUrl,
                onToggleFreeVoiceOnly = viewModel::setFreeVoiceOnlyMode,
                onStartBulkGeneration = viewModel::startInAppBulkAudioGeneration,
                onCancelBulkGeneration = viewModel::cancelInAppBulkAudioGeneration,
                onExportShlokaCatalogToUri = viewModel::exportShlokaCatalogToUri,
                onExportAudioZipToUri = viewModel::exportAudioPackZipToUri,
                onDismiss = { showAudioStudio = false }
            )
        }

        sharingShloka?.let { targetShloka ->
            ShlokaQuoteShareSheet(
                shloka = targetShloka,
                onDismiss = { sharingShloka = null }
            )
        }
    }
}

@Composable
private fun CenterAudioPlayerNavButton(
    isSelected: Boolean,
    isPlaying: Boolean,
    hasHistory: Boolean,
    shlokaRefLabel: String,
    progressFraction: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentDesc = stringResource(R.string.cd_resume_audio_player)
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)

    val pulseTransition = rememberInfiniteTransition(label = "center_player_glow")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.26f,
        targetValue = 0.58f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "center_glow_alpha"
    )

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = contentDesc }
            .testTag("nav_center_audio_player"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(52.dp),
            contentAlignment = Alignment.Center
        ) {
            // Progress & active glow ring around the circular audio player orb
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = if (isSelected) 3.5.dp.toPx() else 3.dp.toPx()
                if (isSelected || isPlaying || hasHistory) {
                    drawCircle(
                        color = tertiaryColor.copy(
                            alpha = when {
                                isPlaying -> glowAlpha
                                isSelected -> 0.34f
                                else -> 0.16f
                            }
                        ),
                        radius = size.minDimension / 2f
                    )
                }
                if (progressFraction > 0.01f || isSelected) {
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    val sweep = if (progressFraction > 0.01f) {
                        360f * progressFraction.coerceIn(0f, 1f)
                    } else {
                        360f
                    }
                    drawArc(
                        color = if (isSelected) primaryColor else tertiaryColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(elevation = if (isSelected) 10.dp else 6.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(primaryColor, tertiaryColor)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isPlaying -> Icons.Filled.GraphicEq
                        hasHistory -> Icons.Filled.PlayArrow
                        else -> Icons.Filled.Headphones
                    },
                    contentDescription = null,
                    tint = onPrimaryColor,
                    modifier = Modifier.size(if (hasHistory && !isPlaying) 26.dp else 22.dp)
                )
            }
        }

        Text(
            text = if (hasHistory) shlokaRefLabel else stringResource(R.string.nav_player),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}
