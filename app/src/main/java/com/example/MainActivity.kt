package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.MovableBottomAdBanner
import com.example.ads.findActivity
import com.example.call.CallNotificationTapEvent
import com.example.call.CallPhase
import com.example.call.CallRingtoneConfig
import com.example.call.CallRingtonePlayer
import com.example.call.CallViewModel
import com.example.call.IncomingCallAlertService
import com.example.call.IncomingCallNotificationHelper
import com.example.call.LiveCallOverlay
import com.example.call.OngoingCallService
import com.example.data.dating.NotificationDeepLinkTarget
import com.example.data.dating.NotificationRouter
import com.example.data.model.FriendStatus
import com.example.data.model.UserProfile
import com.example.data.preferences.AppPreferencesStore
import com.example.data.repository.SogoRepository
import com.example.ui.admin.OwnerAdminScreen
import com.example.ui.auth.AppSessionDestination
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.AuthSessionSnapshot
import com.example.ui.auth.FirebaseAuthListener
import com.example.ui.auth.UnsupportedSessionRecoveryScreen
import com.example.ui.auth.resolveAppSessionDestination
import com.example.ui.auth.signOut
import com.example.ui.chat.ChatViewModel
import com.example.ui.chat.MessageAppearanceConfig
import com.example.ui.chat.ProfileAndChatScreen
import com.example.ui.dashboard.MainDashboardScreen
import com.example.ui.dashboard.MainDashboardViewModel
import com.example.ui.dashboard.SogoBottomTab
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.localization.resolveSogoStrings
import com.example.ui.profile.MemberProfileSetupScreen
import com.example.ui.theme.PhilippineGold
import com.example.ui.theme.SogoChatTheme
import com.example.ui.theme.ThemeMode
import com.example.update.AppUpdateCheckState
import com.example.update.AppUpdateManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    private val pendingCallNotificationEvent = MutableStateFlow<CallNotificationTapEvent?>(null)
    private val pendingAppNotificationEvent =
        MutableStateFlow<IncomingCallNotificationHelper.AppNotificationTapEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        IncomingCallNotificationHelper.ensureNotificationChannel(this)
        handleIncomingCallIntent(intent)
        handleAppNotificationIntent(intent)
        setContent {
            val pendingCallEvent by pendingCallNotificationEvent.collectAsState()
            val pendingAppNotifEvent by pendingAppNotificationEvent.collectAsState()
            val prefsStore = remember(applicationContext) { AppPreferencesStore(applicationContext) }
            val themeMode by prefsStore.themeMode.collectAsState(initial = ThemeMode.DARK)
            val uiLanguageCode by prefsStore.uiLanguageCode.collectAsState(initial = "en")
            val messageAppearance by prefsStore.messageAppearance.collectAsState(initial = MessageAppearanceConfig())
            val callRingtoneConfig by prefsStore.callRingtoneConfig.collectAsState(initial = CallRingtoneConfig())
            val coroutineScope = rememberCoroutineScope()
            LaunchedEffect(callRingtoneConfig) {
                CallRingtonePlayer.shared(applicationContext).updateCachedConfig(callRingtoneConfig)
            }

            SogoChatTheme(themeMode = themeMode) {
                CompositionLocalProvider(LocalSogoStrings provides resolveSogoStrings(uiLanguageCode)) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AppContent(
                            pendingCallEvent = pendingCallEvent,
                            onConsumeCallEvent = { pendingCallNotificationEvent.value = null },
                            pendingAppNotificationEvent = pendingAppNotifEvent,
                            onConsumeAppNotificationEvent = { pendingAppNotificationEvent.value = null },
                            themeMode = themeMode,
                            uiLanguageCode = uiLanguageCode,
                            messageAppearance = messageAppearance,
                            callRingtoneConfig = callRingtoneConfig,
                            onChangeThemeMode = { mode ->
                                coroutineScope.launch { prefsStore.setThemeMode(mode) }
                            },
                            onChangeUiLanguage = { code ->
                                coroutineScope.launch { prefsStore.setUiLanguageCode(code) }
                            },
                            onSaveMessageAppearance = { config ->
                                coroutineScope.launch { prefsStore.saveMessageAppearance(config) }
                            },
                            onResetMessageAppearance = {
                                coroutineScope.launch { prefsStore.resetMessageAppearance() }
                            },
                            onSaveCallRingtoneConfig = { config ->
                                CallRingtonePlayer.shared(applicationContext).updateCachedConfig(config)
                                coroutineScope.launch { prefsStore.saveCallRingtoneConfig(config) }
                            },
                            onResetCallRingtoneConfig = {
                                CallRingtonePlayer.shared(applicationContext).updateCachedConfig(CallRingtoneConfig())
                                coroutineScope.launch { prefsStore.resetCallRingtoneConfig() }
                            }
                        )
                    }
                }
            }
        }
        window.decorView.post {
            if (!isFinishing && !isDestroyed) {
                (application as? SogoApplication)?.adMobManager?.gatherConsentAndInitialize(this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingCallIntent(intent)
        handleAppNotificationIntent(intent)
    }

    private fun handleIncomingCallIntent(intent: Intent?) {
        val parsed = IncomingCallNotificationHelper.parseNotificationTapIntent(intent) ?: return
        IncomingCallNotificationHelper.clearCallExtras(intent)
        pendingCallNotificationEvent.value = parsed
    }

    private fun handleAppNotificationIntent(intent: Intent?) {
        val parsed = IncomingCallNotificationHelper.parseAppNotificationTapIntent(intent) ?: return
        IncomingCallNotificationHelper.clearAppNotificationExtras(intent)
        pendingAppNotificationEvent.value = parsed
    }
}

@Composable
fun AppContent(
    pendingCallEvent: CallNotificationTapEvent? = null,
    onConsumeCallEvent: () -> Unit = {},
    pendingAppNotificationEvent: IncomingCallNotificationHelper.AppNotificationTapEvent? = null,
    onConsumeAppNotificationEvent: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    uiLanguageCode: String = "en",
    messageAppearance: MessageAppearanceConfig = MessageAppearanceConfig(),
    callRingtoneConfig: CallRingtoneConfig = CallRingtoneConfig(),
    onChangeThemeMode: (ThemeMode) -> Unit = {},
    onChangeUiLanguage: (String) -> Unit = {},
    onSaveMessageAppearance: (MessageAppearanceConfig) -> Unit = {},
    onResetMessageAppearance: () -> Unit = {},
    onSaveCallRingtoneConfig: (CallRingtoneConfig) -> Unit = {},
    onResetCallRingtoneConfig: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val authListener = remember { FirebaseAuthListener(Firebase.auth) }
    val authSession by authListener.state.collectAsState()

    DisposableEffect(authListener) {
        authListener.start()
        onDispose {
            authListener.stop()
        }
    }

    LaunchedEffect(
        authSession.userId,
        authSession.isGoogleSignIn,
        authSession.sessionNonce,
        authSession.lastTransitionSource
    ) {
        Log.d(
            "MainActivityAuth",
            "Auth session state: authenticated=${authSession.isAuthenticated}, " +
                "google=${authSession.isGoogleSignIn}, sessionNonce=${authSession.sessionNonce}, " +
                "source=${authSession.lastTransitionSource}"
        )
    }

    SessionGateContent(
        authSession = authSession,
        onAuthSuccess = {
            authListener.syncNow("google_sign_in_callback")
        },
        onNonGoogleSessionSignOut = { onDone ->
            signOut(
                credentialManager = credentialManager,
                scope = coroutineScope,
                onSignOutComplete = {
                    authListener.markSignedOut("unsupported_non_google_sign_out")
                    onDone()
                }
            )
        },
        onPostLoginSignOut = {
            authListener.markSignedOut("user_sign_out")
        },
        pendingCallEvent = pendingCallEvent,
        onConsumeCallEvent = onConsumeCallEvent,
        memberFlowContent = { uid, nonce, name, photo, signOutCallback ->
            PostLoginFlow(
                currentUserId = uid,
                sessionNonce = nonce,
                googleDisplayName = name,
                googlePhotoUrl = photo,
                onSignOut = signOutCallback,
                pendingCallEvent = pendingCallEvent,
                onConsumeCallEvent = onConsumeCallEvent,
                pendingAppNotificationEvent = pendingAppNotificationEvent,
                onConsumeAppNotificationEvent = onConsumeAppNotificationEvent,
                themeMode = themeMode,
                uiLanguageCode = uiLanguageCode,
                messageAppearance = messageAppearance,
                callRingtoneConfig = callRingtoneConfig,
                onChangeThemeMode = onChangeThemeMode,
                onChangeUiLanguage = onChangeUiLanguage,
                onSaveMessageAppearance = onSaveMessageAppearance,
                onResetMessageAppearance = onResetMessageAppearance,
                onSaveCallRingtoneConfig = onSaveCallRingtoneConfig,
                onResetCallRingtoneConfig = onResetCallRingtoneConfig
            )
        }
    )
}

@Composable
fun SessionGateContent(
    authSession: AuthSessionSnapshot,
    onAuthSuccess: () -> Unit,
    onNonGoogleSessionSignOut: (onComplete: () -> Unit) -> Unit,
    onPostLoginSignOut: () -> Unit,
    authScreenContent: @Composable (onAuthSuccess: () -> Unit) -> Unit = { successCallback ->
        AuthScreen(onAuthSuccess = successCallback)
    },
    pendingCallEvent: CallNotificationTapEvent? = null,
    onConsumeCallEvent: () -> Unit = {},
    memberFlowContent: @Composable (
        currentUserId: String,
        sessionNonce: Int,
        googleDisplayName: String,
        googlePhotoUrl: String?,
        onSignOut: () -> Unit
    ) -> Unit = { uid, nonce, name, photo, signOutCallback ->
        PostLoginFlow(
            currentUserId = uid,
            sessionNonce = nonce,
            googleDisplayName = name,
            googlePhotoUrl = photo,
            onSignOut = signOutCallback,
            pendingCallEvent = pendingCallEvent,
            onConsumeCallEvent = onConsumeCallEvent
        )
    }
) {
    val destination = resolveAppSessionDestination(authSession)
    var isSigningOutUnsupported by remember(authSession.userId, authSession.sessionNonce) {
        mutableStateOf(false)
    }

    when (destination) {
        AppSessionDestination.AUTH_SIGN_IN -> {
            authScreenContent(onAuthSuccess)
        }
        AppSessionDestination.UNSUPPORTED_NON_GOOGLE_SESSION -> {
            UnsupportedSessionRecoveryScreen(
                isSigningOut = isSigningOutUnsupported,
                onSignOutClick = {
                    if (!isSigningOutUnsupported) {
                        isSigningOutUnsupported = true
                        onNonGoogleSessionSignOut {
                            isSigningOutUnsupported = false
                        }
                    }
                }
            )
        }
        AppSessionDestination.MEMBER_APP_FLOW -> {
            val activeUid = authSession.userId ?: return
            // Key by uid + session nonce so signing out or re-signing-in starts fresh observers
            key(activeUid, authSession.sessionNonce) {
                memberFlowContent(
                    activeUid,
                    authSession.sessionNonce,
                    authSession.displayName.orEmpty(),
                    authSession.photoUrl,
                    onPostLoginSignOut
                )
            }
        }
    }
}

@Composable
fun PostLoginFlow(
    currentUserId: String,
    sessionNonce: Int,
    googleDisplayName: String = "",
    googlePhotoUrl: String? = null,
    onSignOut: () -> Unit,
    pendingCallEvent: CallNotificationTapEvent? = null,
    onConsumeCallEvent: () -> Unit = {},
    pendingAppNotificationEvent: IncomingCallNotificationHelper.AppNotificationTapEvent? = null,
    onConsumeAppNotificationEvent: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    uiLanguageCode: String = "en",
    messageAppearance: MessageAppearanceConfig = MessageAppearanceConfig(),
    callRingtoneConfig: CallRingtoneConfig = CallRingtoneConfig(),
    onChangeThemeMode: (ThemeMode) -> Unit = {},
    onChangeUiLanguage: (String) -> Unit = {},
    onSaveMessageAppearance: (MessageAppearanceConfig) -> Unit = {},
    onResetMessageAppearance: () -> Unit = {},
    onSaveCallRingtoneConfig: (CallRingtoneConfig) -> Unit = {},
    onResetCallRingtoneConfig: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val dashboardViewModel: MainDashboardViewModel = viewModel(
        key = "dashboard_${currentUserId}_$sessionNonce"
    )
    LaunchedEffect(currentUserId, sessionNonce) {
        dashboardViewModel.ensureSessionStarted(currentUserId)
    }
    val uiState by dashboardViewModel.uiState.collectAsState()

    val postLoginDestination = when {
        (!uiState.hasResolvedProfile && uiState.profileLoadError == null) ||
            (uiState.isLoading && uiState.currentUserProfile == null && uiState.profileLoadError == null) -> "loading_profile"
        uiState.profileLoadError != null && uiState.currentUserProfile == null -> "profile_load_error"
        uiState.currentUserProfile == null -> "member_profile_setup"
        else -> "main_dashboard"
    }

    LaunchedEffect(postLoginDestination, sessionNonce) {
        Log.d(
            "MainActivityAuth",
            "PostLoginFlow destination=$postLoginDestination (sessionNonce=$sessionNonce, " +
                "hasResolvedProfile=${uiState.hasResolvedProfile}, hasProfileError=${uiState.profileLoadError != null})"
        )
    }

    when (postLoginDestination) {
        // 1. Loading state while checking Firestore profile for this signed-in session
        "loading_profile" -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = PhilippineGold,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("dashboard_loading_progress")
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "SOGO CHAT AND MEET",
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Validating account & opening dashboard...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 2. Profile lookup failed (e.g., transient network/permission hiccup) -> Let user retry without losing existing profile
        "profile_load_error" -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Unable to Open Member Dashboard",
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = uiState.profileLoadError ?: "Could not verify your SOGO profile right now.",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                signOut(credentialManager, coroutineScope, onSignOut)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sign Out", color = MaterialTheme.colorScheme.onBackground)
                        }
                        Button(
                            onClick = { dashboardViewModel.retrySession(currentUserId) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PhilippineGold,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 3. Verified user has no profile in Firestore -> Display Member Profile Setup
        "member_profile_setup" -> {
            MemberProfileSetupScreen(
                initialProfile = null,
                defaultDisplayName = googleDisplayName,
                defaultPhotoUrl = googlePhotoUrl,
                isSaving = uiState.isSavingProfile,
                externalErrorMessage = uiState.errorMessage,
                onDismissError = { dashboardViewModel.clearError() },
                onSaveFullProfile = { name, bday, age, gen, country, city, photo, about, personality, interests, relationshipStatus, lookingFor ->
                    dashboardViewModel.createOrUpdateProfile(
                        displayName = name,
                        birthday = bday,
                        age = age,
                        gender = gen,
                        country = country,
                        city = city,
                        photoUrl = photo,
                        aboutMe = about,
                        personality = personality,
                        interests = interests,
                        lookingFor = lookingFor,
                        relationshipStatus = relationshipStatus
                    )
                },
                onSaveGlobalLanguages = { langs, prefLang ->
                    dashboardViewModel.updateLanguageAndPrivacySettings(
                        languages = langs,
                        preferredLanguage = prefLang,
                        activityStatus = null,
                        profilePrivacy = "PUBLIC",
                        storyPrivacy = "PUBLIC",
                        messageRequestMode = "EVERYONE"
                    )
                    onChangeUiLanguage(prefLang)
                },
                onSignOut = {
                    signOut(credentialManager, coroutineScope, onSignOut)
                }
            )
        }

        // 4. User profile exists -> Maintain exactly TWO main navigation destinations
        else -> {
            TwoDestinationNavigator(
                currentUserId = currentUserId,
                sessionNonce = sessionNonce,
                dashboardViewModel = dashboardViewModel,
                pendingCallEvent = pendingCallEvent,
                onConsumeCallEvent = onConsumeCallEvent,
                pendingAppNotificationEvent = pendingAppNotificationEvent,
                onConsumeAppNotificationEvent = onConsumeAppNotificationEvent,
                themeMode = themeMode,
                uiLanguageCode = uiLanguageCode,
                messageAppearance = messageAppearance,
                callRingtoneConfig = callRingtoneConfig,
                onChangeThemeMode = onChangeThemeMode,
                onChangeUiLanguage = onChangeUiLanguage,
                onSaveMessageAppearance = onSaveMessageAppearance,
                onResetMessageAppearance = onResetMessageAppearance,
                onSaveCallRingtoneConfig = onSaveCallRingtoneConfig,
                onResetCallRingtoneConfig = onResetCallRingtoneConfig,
                onSignOut = {
                    CallRingtonePlayer.shared(context).stopAll()
                    IncomingCallAlertService.stop(context)
                    OngoingCallService.stop(context)
                    dashboardViewModel.setPresence(false, force = true)
                    signOut(credentialManager, coroutineScope, onSignOut)
                }
            )
        }
    }
}

@Composable
fun TwoDestinationNavigator(
    currentUserId: String,
    sessionNonce: Int,
    dashboardViewModel: MainDashboardViewModel,
    pendingCallEvent: CallNotificationTapEvent? = null,
    onConsumeCallEvent: () -> Unit = {},
    pendingAppNotificationEvent: IncomingCallNotificationHelper.AppNotificationTapEvent? = null,
    onConsumeAppNotificationEvent: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    uiLanguageCode: String = "en",
    messageAppearance: MessageAppearanceConfig = MessageAppearanceConfig(),
    callRingtoneConfig: CallRingtoneConfig = CallRingtoneConfig(),
    onChangeThemeMode: (ThemeMode) -> Unit = {},
    onChangeUiLanguage: (String) -> Unit = {},
    onSaveMessageAppearance: (MessageAppearanceConfig) -> Unit = {},
    onResetMessageAppearance: () -> Unit = {},
    onSaveCallRingtoneConfig: (CallRingtoneConfig) -> Unit = {},
    onResetCallRingtoneConfig: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val adMobManager = remember(context) {
        (context.applicationContext as? SogoApplication)?.adMobManager
    }
    val isAdSdkInitialized by (adMobManager?.isSdkInitialized?.collectAsState()
        ?: remember { mutableStateOf(false) })
    val canRequestAds by (adMobManager?.canRequestAds?.collectAsState()
        ?: remember { mutableStateOf(false) })
    val adStatusMessage by (adMobManager?.adStatusMessage?.collectAsState()
        ?: remember { mutableStateOf(null) })
    val rewardCredits by (adMobManager?.rewardCredits?.collectAsState()
        ?: remember { mutableStateOf(0) })
    val adNetworkSnapshot by (adMobManager?.networkState?.collectAsState()
        ?: remember { mutableStateOf(com.example.call.DeviceNetworkSnapshot()) })
    val adNetworkReconnectEpoch by (adMobManager?.networkReconnectEpoch?.collectAsState()
        ?: remember { mutableStateOf(0L) })
    val appUpdateManager = remember(context) { AppUpdateManager(context) }
    val appUpdateState by appUpdateManager.state.collectAsState()
    val isAppUpdateBannerDismissed by appUpdateManager.isBannerDismissed.collectAsState()

    LaunchedEffect(currentUserId) {
        adMobManager?.refreshNetworkState()
        adMobManager?.ensureAdsLoaded(activity)
    }

    LaunchedEffect(
        adNetworkReconnectEpoch,
        adNetworkSnapshot.isNetworkAvailable,
        adNetworkSnapshot.isOnlineWithInternet,
        canRequestAds,
        isAdSdkInitialized
    ) {
        if (adNetworkSnapshot.isNetworkAvailable) {
            if (!canRequestAds && activity != null && com.example.ads.AdMobConfig.canPresentInActivity(activity)) {
                adMobManager?.gatherConsentAndInitialize(activity)
            } else {
                adMobManager?.ensureAdsLoaded(activity)
            }
        }
    }

    // Lifecycle-based Real-time Online Status + Ad preload on resume
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUserId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    dashboardViewModel.setPresence(true)
                }
                Lifecycle.Event.ON_RESUME -> {
                    adMobManager?.refreshNetworkState()
                    adMobManager?.ensureAdsLoaded(activity)
                }
                Lifecycle.Event.ON_STOP -> {
                    dashboardViewModel.setPresence(false)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            dashboardViewModel.setPresence(false)
        }
    }

    LaunchedEffect(lifecycleOwner, currentUserId) {
        while (true) {
            kotlinx.coroutines.delay(45_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                dashboardViewModel.setPresence(true, force = true)
            }
        }
    }

    val dashboardState by dashboardViewModel.uiState.collectAsState()
    val callViewModel: CallViewModel = viewModel(key = "call_${currentUserId}_$sessionNonce")
    val callUiState by callViewModel.uiState.collectAsState()

    var pendingOutgoingCall by remember { mutableStateOf<Pair<UserProfile, String>?>(null) }
    var pendingIncomingAccept by remember { mutableStateOf(false) }
    var pendingAutoAcceptCallId by remember { mutableStateOf<String?>(null) }
    var previousCallPhase by remember { mutableStateOf(CallPhase.IDLE) }

    val postNotificationsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(currentUserId, sessionNonce) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            val repo = SogoRepository(SogoRepository.getFirestoreInstance(context), Firebase.auth)
            repo.saveFcmToken(token)
        }
        appUpdateManager.checkForUpdate(manual = false)
    }

    LaunchedEffect(callUiState.phase) {
        val prev = previousCallPhase
        val curr = callUiState.phase
        previousCallPhase = curr
        val completedCallPhase = prev == CallPhase.CONNECTED ||
            prev == CallPhase.CONNECTING ||
            prev == CallPhase.RINGING_OUTGOING ||
            prev == CallPhase.CALLING ||
            prev == CallPhase.ENDED
        if (completedCallPhase && curr == CallPhase.IDLE) {
            adMobManager?.showInterstitialIfEligible(activity) {}
        }
    }

    LaunchedEffect(callUiState.errorMessage) {
        val msg = callUiState.errorMessage
        if (!msg.isNullOrBlank()) {
            dashboardViewModel.reportError(msg)
            callViewModel.clearError()
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasMic = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val outgoing = pendingOutgoingCall
        val accepting = pendingIncomingAccept
        pendingOutgoingCall = null
        pendingIncomingAccept = false

        if (accepting) {
            val needCamera = callUiState.callType == "VIDEO"
            val hasCamera = !needCamera || grants[Manifest.permission.CAMERA] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (hasMic && hasCamera) {
                callViewModel.acceptIncomingCall()
            } else {
                val msg = if (needCamera) {
                    "Camera and microphone permissions are needed to answer a video call."
                } else {
                    "Microphone permission is needed to answer a voice call."
                }
                callViewModel.declineIncomingCall(errorNotice = msg)
                dashboardViewModel.reportError(msg)
            }
        } else if (outgoing != null) {
            val (callee, callType) = outgoing
            val needCamera = callType == "VIDEO"
            val hasCamera = !needCamera || grants[Manifest.permission.CAMERA] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (hasMic && hasCamera) {
                val isMatched = dashboardState.datingMatches.any { callee.userId in it.participantUids }
                callViewModel.startOutgoingCall(
                    callee = callee,
                    callerProfile = dashboardState.currentUserProfile,
                    callType = callType,
                    callerFriendStatus = dashboardState.friendStatusByUserId[callee.userId] ?: FriendStatus.NONE,
                    isMatched = isMatched
                )
            } else {
                val msg = if (needCamera) {
                    "Please grant Microphone & Camera permissions for free video calling."
                } else {
                    "Please grant Microphone permission for free voice calling."
                }
                dashboardViewModel.reportError(msg)
            }
        }
    }

    val launchOutgoingCallWithPermission: (UserProfile, String) -> Unit = { callee, callType ->
        val needed = if (callType == "VIDEO") {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            val isMatched = dashboardState.datingMatches.any { callee.userId in it.participantUids }
            callViewModel.startOutgoingCall(
                callee = callee,
                callerProfile = dashboardState.currentUserProfile,
                callType = callType,
                callerFriendStatus = dashboardState.friendStatusByUserId[callee.userId] ?: FriendStatus.NONE,
                isMatched = isMatched
            )
        } else {
            pendingIncomingAccept = false
            pendingOutgoingCall = callee to callType
            callPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    val acceptIncomingCallWithPermission: () -> Unit = {
        val needed = if (callUiState.callType == "VIDEO") {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            callViewModel.acceptIncomingCall()
        } else {
            pendingOutgoingCall = null
            pendingIncomingAccept = true
            callPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(pendingCallEvent, currentUserId) {
        val event = pendingCallEvent ?: return@LaunchedEffect
        if (event.recipientId == currentUserId) {
            if (event.action == IncomingCallNotificationHelper.ACTION_ACCEPT) {
                pendingAutoAcceptCallId = event.callId
            }
            callViewModel.focusIncomingCallFromNotification(
                callId = event.callId,
                callerId = event.callerId,
                autoAction = event.action
            )
        }
        onConsumeCallEvent()
    }

    LaunchedEffect(callUiState.phase, callUiState.callSession?.callId, pendingAutoAcceptCallId) {
        val targetCallId = pendingAutoAcceptCallId ?: return@LaunchedEffect
        if (callUiState.phase == CallPhase.RINGING_INCOMING &&
            callUiState.callSession?.callId == targetCallId
        ) {
            pendingAutoAcceptCallId = null
            acceptIncomingCallWithPermission()
        }
    }

    // Navigation state between the exactly TWO main navigation destinations:
    // null -> SCREEN 1: Main Dashboard
    // non-null -> SCREEN 2: Personal Profile and Private Chat
    var selectedPartner by remember { mutableStateOf<UserProfile?>(null) }
    var selectedPartnerInitialTab by remember { mutableIntStateOf(0) }
    var showOwnerAdminDashboard by remember { mutableStateOf(false) }
    var externalDashboardTabRequest by remember { mutableStateOf<SogoBottomTab?>(null) }
    var externalDashboardChatSubTab by remember { mutableStateOf<Int?>(null) }

    val seededInitialNotificationIds = remember(currentUserId, sessionNonce) { mutableStateOf(false) }
    val seenSystemNotificationIds = remember(currentUserId, sessionNonce) { mutableSetOf<String>() }

    LaunchedEffect(dashboardState.notifications, dashboardState.notificationPreferences, selectedPartner?.userId) {
        val list = dashboardState.notifications
        if (!seededInitialNotificationIds.value) {
            seenSystemNotificationIds.addAll(list.map { it.notificationId })
            seededInitialNotificationIds.value = true
            return@LaunchedEffect
        }
        val nowMs = System.currentTimeMillis()
        for (notif in list) {
            if (!seenSystemNotificationIds.add(notif.notificationId)) continue
            if (notif.isRead) continue
            val createdMs = notif.createdAt?.toDate()?.time ?: nowMs
            if (nowMs - createdMs > 120_000L) continue
            if (!NotificationRouter.isTypeEnabled(notif.type, dashboardState.notificationPreferences)) continue
            if (notif.type in setOf("INCOMING_CALL", "CALL_INCOMING")) continue

            val target = NotificationRouter.resolveTarget(notif)
            val openChat = NotificationRouter.shouldOpenChatTab(notif.type) ||
                (target is NotificationDeepLinkTarget.OpenChatPartner && target.openChatTab)
            val openCalls = target is NotificationDeepLinkTarget.OpenCall
            val activePartnerId = selectedPartner?.userId
            if (openChat && !notif.senderId.isNullOrBlank() && notif.senderId == activePartnerId) {
                continue
            }
            IncomingCallNotificationHelper.showAppNotification(
                context = context,
                notificationId = notif.notificationId,
                type = notif.type,
                title = notif.title,
                body = notif.body,
                senderId = notif.senderId,
                openChatTab = openChat,
                openCallsHistory = openCalls
            )
        }
    }

    LaunchedEffect(pendingAppNotificationEvent, currentUserId) {
        val event = pendingAppNotificationEvent ?: return@LaunchedEffect
        event.notificationId?.let { dashboardViewModel.markNotificationRead(it) }
        showOwnerAdminDashboard = false
        if (event.openCallsHistory) {
            selectedPartner = null
            externalDashboardChatSubTab = 2
            externalDashboardTabRequest = SogoBottomTab.MESSAGES
        } else if (!event.partnerUid.isNullOrBlank()) {
            dashboardViewModel.resolvePartnerById(event.partnerUid) { resolved ->
                selectedPartnerInitialTab = if (event.openChatTab) 1 else 0
                selectedPartner = resolved
            }
        }
        onConsumeAppNotificationEvent()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (selectedPartner == null && showOwnerAdminDashboard) {
            OwnerAdminScreen(
                onBack = { showOwnerAdminDashboard = false }
            )
        } else if (selectedPartner == null) {
            // SCREEN 1 — MAIN DASHBOARD
            MainDashboardScreen(
                viewModel = dashboardViewModel,
                onSelectMember = { member ->
                    showOwnerAdminDashboard = false
                    selectedPartnerInitialTab = 0
                    selectedPartner = member
                },
                onOpenChatMember = { member ->
                    showOwnerAdminDashboard = false
                    selectedPartnerInitialTab = 1
                    selectedPartner = member
                },
                externalTabRequest = externalDashboardTabRequest,
                externalChatSubTab = externalDashboardChatSubTab,
                onConsumeExternalTabRequest = {
                    externalDashboardTabRequest = null
                    externalDashboardChatSubTab = null
                },
                onVideoCallMember = { member ->
                    launchOutgoingCallWithPermission(member, "VIDEO")
                },
                onAudioCallMember = { member ->
                    launchOutgoingCallWithPermission(member, "AUDIO")
                },
                coroutineScope = coroutineScope,
                onSignOut = {
                    showOwnerAdminDashboard = false
                    coroutineScope.launch {
                        withTimeoutOrNull(1_200L) {
                            runCatching {
                                val token = FirebaseMessaging.getInstance().token.await()
                                val repo = SogoRepository(
                                    SogoRepository.getFirestoreInstance(context),
                                    Firebase.auth
                                )
                                repo.removeFcmToken(token)
                            }
                        }
                        onSignOut()
                    }
                },
                adStatusMessage = adStatusMessage,
                rewardCredits = rewardCredits,
                onDismissAdStatus = { adMobManager?.clearStatusMessage() },
                onWatchRewardedAd = {
                    adMobManager?.showRewardedAd(activity)
                },
                onBoostProfile = {
                    val manager = adMobManager
                    when {
                        manager == null -> dashboardViewModel.boostProfile()
                        manager.rewardCredits.value > 0 -> dashboardViewModel.boostProfile(
                            onSuccess = { manager.spendRewardCredit(1) }
                        )
                        else -> manager.showRewardedAd(activity)
                    }
                },
                onDirectoryClosed = {
                    adMobManager?.showInterstitialIfEligible(activity) {}
                },
                onOpenOwnerAdmin = {
                    if (dashboardState.isOwnerCandidate) {
                        showOwnerAdminDashboard = true
                    }
                },
                appUpdateState = appUpdateState,
                isAppUpdateBannerDismissed = isAppUpdateBannerDismissed,
                onCheckForUpdate = {
                    coroutineScope.launch {
                        appUpdateManager.checkForUpdate(manual = true)
                    }
                },
                onDownloadAppUpdate = { apkUrl ->
                    appUpdateManager.openDownloadInBrowser(context, apkUrl)
                },
                onDismissAppUpdate = {
                    appUpdateManager.dismissBanner()
                },
                themeMode = themeMode,
                uiLanguageCode = uiLanguageCode,
                messageAppearance = messageAppearance,
                callRingtoneConfig = callRingtoneConfig,
                onChangeThemeMode = onChangeThemeMode,
                onChangeUiLanguage = onChangeUiLanguage,
                onSaveMessageAppearance = onSaveMessageAppearance,
                onResetMessageAppearance = onResetMessageAppearance,
                onSaveCallRingtoneConfig = onSaveCallRingtoneConfig,
                onResetCallRingtoneConfig = onResetCallRingtoneConfig
            )
        } else {
            // SCREEN 2 — PERSONAL PROFILE AND PRIVATE CHAT
            val partner = selectedPartner!!
            val partnerFriendStatus = dashboardState.friendStatusByUserId[partner.userId] ?: FriendStatus.NONE
            key(partner.userId) {
                val chatViewModel: ChatViewModel = viewModel(
                    key = "chat_${currentUserId}_${partner.userId}"
                )
                DisposableEffect(partner.userId) {
                    onDispose {
                        chatViewModel.clearActiveChat()
                    }
                }
                ProfileAndChatScreen(
                    partner = partner,
                    viewModel = chatViewModel,
                    myProfile = dashboardState.currentUserProfile,
                    friendStatus = partnerFriendStatus,
                    isFollowing = dashboardState.followingIds.contains(partner.userId),
                    isFavorited = dashboardState.favoriteIds.contains(partner.userId),
                    isLiked = dashboardState.profileLikesGivenIds.contains(partner.userId),
                    targetLanguageCode = uiLanguageCode,
                    messageAppearance = messageAppearance,
                    onSaveMessageAppearance = onSaveMessageAppearance,
                    onResetMessageAppearance = onResetMessageAppearance,
                    onFriendActionClick = {
                        when (partnerFriendStatus) {
                            FriendStatus.NONE -> dashboardViewModel.sendFriendRequest(partner.userId)
                            FriendStatus.REQUEST_RECEIVED -> dashboardViewModel.acceptFriendRequest(partner.userId)
                            FriendStatus.REQUEST_SENT,
                            FriendStatus.FRIENDS -> dashboardViewModel.removeFriendOrCancel(partner.userId)
                        }
                    },
                    onDeclineFriendRequest = {
                        dashboardViewModel.removeFriendOrCancel(partner.userId)
                    },
                    onToggleFollow = { dashboardViewModel.toggleFollow(partner.userId) },
                    onToggleFavorite = { dashboardViewModel.toggleFavorite(partner.userId) },
                    onToggleLike = { dashboardViewModel.toggleProfileLike(partner) },
                    onSayHi = { dashboardViewModel.sendSayHi(partner) },
                    onStartAudioCall = { launchOutgoingCallWithPermission(partner, "AUDIO") },
                    onStartVideoCall = { launchOutgoingCallWithPermission(partner, "VIDEO") },
                    onBlockMember = { dashboardViewModel.blockUser(partner.userId) },
                    initialTab = selectedPartnerInitialTab,
                    onBack = {
                        chatViewModel.clearActiveChat()
                        if (adMobManager != null) {
                            adMobManager.showInterstitialIfEligible(activity) {
                                selectedPartner = null
                            }
                        } else {
                            selectedPartner = null
                        }
                    }
                )
            }
        }

        if (adMobManager != null) {
            MovableBottomAdBanner(
                bannerUnitId = adMobManager.bannerUnitId,
                isSdkReady = isAdSdkInitialized,
                canRequestAds = canRequestAds,
                isHidden = callUiState.phase != CallPhase.IDLE || showOwnerAdminDashboard,
                isNetworkOnline = adNetworkSnapshot.isNetworkAvailable,
                networkReconnectToken = adNetworkReconnectEpoch,
                defaultBottomPadding = if (selectedPartner == null && !showOwnerAdminDashboard) 82.dp else 0.dp
            )
        }

        if (callUiState.phase != CallPhase.IDLE) {
            LiveCallOverlay(
                callState = callUiState,
                onAccept = acceptIncomingCallWithPermission,
                onDecline = { callViewModel.declineIncomingCall() },
                onEndCall = { callViewModel.endCurrentCall() },
                onToggleMute = { callViewModel.toggleMute() },
                onToggleSpeaker = { callViewModel.toggleSpeaker() },
                onToggleVideo = { callViewModel.toggleVideo() },
                onSwitchCamera = { callViewModel.switchCamera() },
                onDismissEnded = { callViewModel.dismissEndedCall() }
            )
        }
    }
}
