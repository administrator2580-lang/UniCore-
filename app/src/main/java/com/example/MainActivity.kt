package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.adminapp.AdminAppShell
import com.example.data.cache.UniCoreCacheManager
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AiTutorRepository
import com.example.data.repository.GoogleDriveSyncRepository
import com.example.data.repository.UniCoreGovernanceRepository
import com.example.data.repository.UniCoreRepository
import com.example.data.repository.signOut
import com.example.notifications.UniCoreNotificationManager
import com.example.security.RateLimiter
import com.example.studentapp.StudentAppShell
import com.example.ui.components.initializeMobileAdsOnce
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.shared.SafeRecoveryScreen
import com.example.ui.shared.StartupCrashDiagnosticBanner
import com.example.ui.shared.StartupServiceUnavailableGate
import com.example.ui.shared.checkAccountDisabledOrBanned
import com.example.ui.shared.safeInitializeFirebaseServices
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.UniCoreTheme
import com.example.ui.viewmodel.UniCoreViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.unicore.core.CoreRuntimeConfig
import com.unicore.core.rbac.AppTarget
import com.unicore.core.rbac.UniCoreRbac
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val ENABLE_ADMOB_ON_STARTUP = false

class MainActivity : ComponentActivity() {
    private val _deepLinkTarget = MutableStateFlow<Pair<String, String>?>(null)

    private fun handleDeepLinkIntent(intent: Intent?) {
        val route = intent?.getStringExtra(UniCoreNotificationManager.EXTRA_TARGET_ROUTE)?.trim()
        if (!route.isNullOrBlank()) {
            val entityId = intent.getStringExtra(UniCoreNotificationManager.EXTRA_TARGET_ENTITY_ID).orEmpty()
            _deepLinkTarget.value = route to entityId
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StartupCrashGuard.installUncaughtHandlerEarly(applicationContext)
        StartupCrashGuard.recordStage(applicationContext, "activity_create")
        StartupCrashGuard.recordLaunchStart(applicationContext)
        runCatching { enableEdgeToEdge() }

        CoreRuntimeConfig.initialize(
            isDebugBuild = BuildConfig.DEBUG,
            firestoreDatabaseId = getString(R.string.firestore_database_id)
        )

        val startInFullRecovery = StartupCrashGuard.isFullRecoveryMode(applicationContext)
        val startInSafeBoot = StartupCrashGuard.isSafeBootActive(applicationContext)
        if (!startInFullRecovery) {
            safeInitializeFirebaseServices(this, intent, skipAppCheck = startInSafeBoot)
        }
        if (!startInSafeBoot && !startInFullRecovery) {
            runCatching { UniCoreNotificationManager.ensureChannel(applicationContext) }
        }
        handleDeepLinkIntent(intent)

        setContent {
            var inFullRecovery by remember { mutableStateOf(startInFullRecovery) }
            var safeBootMode by remember { mutableStateOf(startInSafeBoot) }
            if (inFullRecovery) {
                val isArabicDevice = remember {
                    Locale.getDefault().language.startsWith("ar", ignoreCase = true)
                }
                val recoveryLayoutDir = if (isArabicDevice) LayoutDirection.Rtl else LayoutDirection.Ltr
                UniCoreTheme(themeMode = AppThemeMode.DARK) {
                    CompositionLocalProvider(LocalLayoutDirection provides recoveryLayoutDir) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MidnightVoid
                        ) {
                            SafeRecoveryScreen(
                                isArabic = isArabicDevice,
                                diagnosticCode = StartupCrashGuard.getLastDiagnosticCode(applicationContext),
                                crashSummary = if (BuildConfig.DEBUG) {
                                    StartupCrashGuard.getLastCrashSummary(applicationContext)
                                        ?: "Startup interruption detected. Launch in Safe Boot or retry."
                                } else {
                                    StartupCrashGuard.getLastDiagnosticCode(applicationContext)
                                        ?: "Ref: StartupError@init"
                                },
                                onBootSafeMode = {
                                    StartupCrashGuard.activateSafeBoot(applicationContext)
                                    StartupCrashGuard.recordLaunchStart(applicationContext)
                                    safeInitializeFirebaseServices(this@MainActivity, intent, skipAppCheck = true)
                                    safeBootMode = true
                                    inFullRecovery = false
                                },
                                onRetryFullBoot = {
                                    StartupCrashGuard.clearCrashStateAndResumeAds(applicationContext)
                                    StartupCrashGuard.recordLaunchStart(applicationContext)
                                    safeInitializeFirebaseServices(this@MainActivity, intent, skipAppCheck = false)
                                    safeBootMode = false
                                    inFullRecovery = false
                                },
                                onResetCacheAndRetry = {
                                    StartupCrashGuard.resetLocalRecoveryCaches(applicationContext)
                                    StartupCrashGuard.recordLaunchStart(applicationContext)
                                    safeInitializeFirebaseServices(this@MainActivity, intent, skipAppCheck = false)
                                    safeBootMode = false
                                    inFullRecovery = false
                                }
                            )
                        }
                    }
                }
                return@setContent
            }

            val prefsRepository = remember { UserPreferencesRepository(applicationContext) }
            val prefs by prefsRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val appStrings = remember(prefs.language) { stringsFor(prefs.language) }
            val layoutDirection = if (prefs.language == AppLanguage.ARABIC) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }

            UniCoreTheme(themeMode = prefs.themeMode) {
                CompositionLocalProvider(
                    LocalAppStrings provides appStrings,
                    LocalLayoutDirection provides layoutDirection
                ) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        UniCoreApp(
                            prefs = prefs,
                            prefsRepository = prefsRepository,
                            safeBootMode = safeBootMode,
                            onSafeBootChanged = { active -> safeBootMode = active },
                            deepLinkFlow = _deepLinkTarget.asStateFlow(),
                            onConsumeDeepLink = { _deepLinkTarget.value = null }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UniCoreApp(
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    authOverride: FirebaseAuth? = null,
    safeBootMode: Boolean = false,
    onSafeBootChanged: (Boolean) -> Unit = {},
    deepLinkFlow: StateFlow<Pair<String, String>?> = MutableStateFlow(null),
    onConsumeDeepLink: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var adsSafeMode by remember(safeBootMode) {
        mutableStateOf(safeBootMode || StartupCrashGuard.isAdIsolationActive(context.applicationContext))
    }
    var lastCrashSummary by remember(safeBootMode) {
        val rawSummary = StartupCrashGuard.getLastCrashSummary(context.applicationContext)
        if (!BuildConfig.DEBUG && !safeBootMode && rawSummary != null) {
            StartupCrashGuard.dismissLastCrashOnly(context.applicationContext)
            mutableStateOf(null)
        } else {
            mutableStateOf(rawSummary)
        }
    }
    val adsEnabled = ENABLE_ADMOB_ON_STARTUP && !adsSafeMode && !safeBootMode

    LaunchedEffect(safeBootMode) {
        StartupCrashGuard.recordStage(
            context.applicationContext,
            if (safeBootMode) "compose_safe_boot" else "compose_root"
        )
        delay(5_000L)
        StartupCrashGuard.markHealthyLaunch(context.applicationContext)
    }

    LaunchedEffect(adsEnabled) {
        if (adsEnabled) {
            delay(1_200L)
            try {
                initializeMobileAdsOnce(context.applicationContext, enabled = true)
            } catch (err: Throwable) {
                if (BuildConfig.DEBUG) {
                    android.util.Log.w("MainActivity", "Safe MobileAds deferred init failed", err)
                }
            }
        }
    }

    val auth = remember(context, authOverride) {
        authOverride ?: runCatching {
            if (FirebaseApp.getApps(context.applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(context.applicationContext)
            }
            Firebase.auth
        }.getOrNull()
    }

    if (auth == null) {
        StartupServiceUnavailableGate(
            title = LocalAppStrings.current.appName,
            message = "Unable to initialize authentication services. Check network or Firebase configuration and reopen the app."
        )
        return
    }

    var currentUser by remember(auth) { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val cycleTheme: () -> Unit = {
        val next = when (prefs.themeMode) {
            AppThemeMode.SYSTEM -> AppThemeMode.DARK
            AppThemeMode.DARK -> AppThemeMode.LIGHT
            AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
        }
        scope.launch { prefsRepository.setThemeMode(next) }
    }

    val setLanguage: (AppLanguage) -> Unit = { lang ->
        scope.launch { prefsRepository.setLanguage(lang) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (
            StartupRecoveryPolicy.shouldShowInAppBanner(
                safeBootActive = safeBootMode,
                hasCrashSummary = lastCrashSummary != null,
                isDebugBuild = BuildConfig.DEBUG
            )
        ) {
            StartupCrashDiagnosticBanner(
                isArabic = prefs.language == AppLanguage.ARABIC,
                summary = lastCrashSummary.orEmpty(),
                safeBootActive = safeBootMode,
                adsIsolated = adsSafeMode,
                onDismiss = {
                    StartupCrashGuard.dismissLastCrashOnly(context.applicationContext)
                    lastCrashSummary = null
                },
                onResumeFullMode = {
                    StartupCrashGuard.clearCrashStateAndResumeAds(context.applicationContext)
                    adsSafeMode = false
                    lastCrashSummary = null
                    onSafeBootChanged(false)
                }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val user = currentUser
            if (user == null) {
                StartupCrashGuard.recordStage(context.applicationContext, "auth_screen")
                AuthScreen(
                    currentLanguage = prefs.language,
                    currentThemeMode = prefs.themeMode,
                    prefs = prefs,
                    onToggleLanguage = setLanguage,
                    onCycleTheme = cycleTheme,
                    onAuthSuccess = { currentUser = auth.currentUser }
                )
            } else {
                key(user.uid, safeBootMode) {
                    UniCoreAuthenticatedRouter(
                        currentUserId = user.uid,
                        prefs = prefs,
                        prefsRepository = prefsRepository,
                        safeBootMode = safeBootMode,
                        deepLinkFlow = deepLinkFlow,
                        onConsumeDeepLink = onConsumeDeepLink,
                        onSetLanguage = setLanguage
                    )
                }
            }
        }
    }
}

@Composable
private fun UniCoreAuthenticatedRouter(
    currentUserId: String,
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    safeBootMode: Boolean = false,
    deepLinkFlow: StateFlow<Pair<String, String>?>,
    onConsumeDeepLink: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    StartupCrashGuard.recordStage(context.applicationContext, "authenticated_shell")

    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val firestoreDb = remember(context) {
        runCatching {
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(databaseId).also { db ->
                UniCoreCacheManager.configureFirestore(db)
            }
        }.getOrNull()
    }

    if (firestoreDb == null) {
        StartupServiceUnavailableGate(
            title = strings.appName,
            message = "Unable to connect to academic database services. Please restart UniCore."
        )
        return
    }

    val viewModel: UniCoreViewModel = viewModel(
        key = "${currentUserId}_$safeBootMode",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                UniCoreViewModel(
                    appContext = app.applicationContext,
                    repository = UniCoreRepository(firestoreDb),
                    governance = UniCoreGovernanceRepository(firestoreDb, appContext = app.applicationContext),
                    aiRepository = AiTutorRepository(),
                    driveSyncRepository = GoogleDriveSyncRepository(),
                    rateLimiter = RateLimiter(app.applicationContext),
                    currentUserId = currentUserId,
                    prefsRepository = prefsRepository,
                    safeBootMode = safeBootMode
                )
            }
        }
    )

    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()

    if (checkAccountDisabledOrBanned(
            userProfile = userProfile,
            userRole = userRole,
            onSignOut = { signOut(credentialManager, scope) }
        )
    ) {
        return
    }

    when (UniCoreRbac.targetAppFor(userRole)) {
        AppTarget.ADMIN_GOVERNANCE_APP -> AdminAppShell(
            viewModel = viewModel,
            currentUserId = currentUserId,
            prefs = prefs,
            prefsRepository = prefsRepository,
            deepLinkFlow = deepLinkFlow,
            onConsumeDeepLink = onConsumeDeepLink,
            onSetLanguage = onSetLanguage
        )

        AppTarget.STUDENT_INSTRUCTOR_APP -> StudentAppShell(
            viewModel = viewModel,
            currentUserId = currentUserId,
            prefs = prefs,
            prefsRepository = prefsRepository,
            deepLinkFlow = deepLinkFlow,
            onConsumeDeepLink = onConsumeDeepLink,
            onSetLanguage = onSetLanguage
        )
    }
}
