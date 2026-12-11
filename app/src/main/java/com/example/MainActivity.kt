package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.cache.UniCoreCacheManager
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.NotificationScopeFilter
import com.example.data.model.UserRole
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
import com.example.security.configureAppCheck
import com.example.ui.components.HostAttendanceQrDialog
import com.example.ui.components.StudentQrScannerDialog
import com.example.ui.components.SuperAdminDiagnosticsDialog
import com.example.ui.components.SuperAdminTestModeHud
import com.example.ui.components.TopBarCircularIconButton
import com.example.ui.components.UniCoreBrandEmblem
import com.example.ui.components.initializeMobileAdsOnce
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.UniCoreStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AiTutorScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CampusHubScreen
import com.example.ui.screens.CampusSubTab
import com.example.ui.screens.ChallengesScreen
import com.example.ui.screens.CoursesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.InAppFilePreviewDialog
import com.example.ui.screens.LiveLectureWebViewScreen
import com.example.ui.screens.MyDueAssignmentsScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.screens.OnboardingPlacementDialog
import com.example.ui.screens.SecurityConsoleScreen
import com.example.ui.screens.StudentsDirectoryScreen
import com.example.ui.screens.StudyChatScreen
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.DeepVioletCard
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.OrangeFlame
import com.example.ui.theme.SleekDarkCard
import com.example.ui.theme.UniCoreTheme
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.UniCoreViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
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

        val startInFullRecovery = StartupCrashGuard.isFullRecoveryMode(applicationContext)
        val startInSafeBoot = StartupCrashGuard.isSafeBootActive(applicationContext)
        if (!startInFullRecovery) {
            safeInitializeFirebase(skipAppCheck = startInSafeBoot)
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
                                    safeInitializeFirebase(skipAppCheck = true)
                                    safeBootMode = true
                                    inFullRecovery = false
                                },
                                onRetryFullBoot = {
                                    StartupCrashGuard.clearCrashStateAndResumeAds(applicationContext)
                                    StartupCrashGuard.recordLaunchStart(applicationContext)
                                    safeInitializeFirebase(skipAppCheck = false)
                                    safeBootMode = false
                                    inFullRecovery = false
                                },
                                onResetCacheAndRetry = {
                                    StartupCrashGuard.resetLocalRecoveryCaches(applicationContext)
                                    StartupCrashGuard.recordLaunchStart(applicationContext)
                                    safeInitializeFirebase(skipAppCheck = false)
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

    private fun safeInitializeFirebase(skipAppCheck: Boolean) {
        try {
            StartupCrashGuard.recordStage(applicationContext, "firebase_init")
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
            if (!skipAppCheck) {
                StartupCrashGuard.recordStage(applicationContext, "app_check")
                configureAppCheck(this, intent)
            }
            StartupCrashGuard.recordStage(applicationContext, "compose_root")
        } catch (err: Throwable) {
            if (BuildConfig.DEBUG) {
                android.util.Log.e("MainActivity", "Safe Firebase/AppCheck setup failed", err)
            }
        }
    }
}

private enum class UniCoreTab(
    val icon: ImageVector,
    val testTag: String
) {
    HOME(Icons.Default.Home, "tab_home"),
    COURSES(Icons.Default.School, "tab_courses"),
    CHALLENGES(Icons.Default.EmojiEvents, "tab_challenges"),
    DUE(Icons.Default.Assignment, "tab_due"),
    CAMPUS(Icons.Default.CalendarMonth, "tab_campus"),
    CHAT(Icons.Default.Forum, "tab_chat"),
    AI_TUTOR(Icons.Default.AutoAwesome, "tab_ai_tutor"),
    STUDENTS(Icons.Default.Groups, "tab_students"),
    ACCOUNT(Icons.Default.Person, "tab_security");

    fun label(strings: UniCoreStrings): String = when (this) {
        HOME -> strings.navHome
        COURSES -> strings.navCourses
        CHALLENGES -> strings.navChallenges
        DUE -> strings.navDue
        CAMPUS -> strings.navCampus
        CHAT -> strings.navChat
        AI_TUTOR -> strings.navTutor
        STUDENTS -> if (strings.language == AppLanguage.ARABIC) "الطلاب" else "Students"
        ACCOUNT -> strings.navProfile
    }
}

private val CompactBottomTabs = listOf(
    UniCoreTab.HOME,
    UniCoreTab.COURSES,
    UniCoreTab.CHALLENGES,
    UniCoreTab.ACCOUNT
)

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
            // Defer MobileAds init cleanly until after the first UI frame has painted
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
                val uid = user.uid
                key(uid, safeBootMode) {
                    UniCoreAuthenticatedShell(
                        currentUserId = uid,
                        prefs = prefs,
                        prefsRepository = prefsRepository,
                        adsEnabled = adsEnabled,
                        safeBootMode = safeBootMode,
                        deepLinkFlow = deepLinkFlow,
                        onConsumeDeepLink = onConsumeDeepLink,
                        onSetLanguage = setLanguage,
                        onCycleTheme = cycleTheme
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UniCoreAuthenticatedShell(
    currentUserId: String,
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    adsEnabled: Boolean,
    safeBootMode: Boolean = false,
    deepLinkFlow: StateFlow<Pair<String, String>?>,
    onConsumeDeepLink: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onCycleTheme: () -> Unit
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

    var selectedTab by remember { mutableStateOf(UniCoreTab.HOME) }
    var campusInitialSubTab by remember { mutableStateOf(CampusSubTab.SCHEDULE) }
    var challengesInitialSubTab by remember { mutableIntStateOf(0) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showPlacementEditor by remember { mutableStateOf(false) }
    var isTakingQuiz by remember { mutableStateOf(false) }

    val userRole by viewModel.userRole.collectAsStateWithLifecycle()

    fun navigateByRoute(route: String?, entityId: String? = null) {
        when (route?.trim()?.uppercase()) {
            "COURSES" -> selectedTab = UniCoreTab.COURSES
            "DUE" -> selectedTab = UniCoreTab.DUE
            "LECTURES" -> {
                campusInitialSubTab = CampusSubTab.LECTURES
                selectedTab = UniCoreTab.CAMPUS
            }
            "CAMPUS" -> {
                campusInitialSubTab = CampusSubTab.SCHEDULE
                selectedTab = UniCoreTab.CAMPUS
            }
            "QUIZ" -> {
                challengesInitialSubTab = 1
                selectedTab = UniCoreTab.CHALLENGES
            }
            "CHALLENGES" -> {
                challengesInitialSubTab = 0
                selectedTab = UniCoreTab.CHALLENGES
            }
            "CHAT" -> selectedTab = UniCoreTab.CHAT
            "ACCOUNT" -> selectedTab = UniCoreTab.ACCOUNT
            else -> Unit
        }
    }

    val pendingDeepLink by deepLinkFlow.collectAsStateWithLifecycle()
    LaunchedEffect(pendingDeepLink) {
        val target = pendingDeepLink
        if (target != null) {
            navigateByRoute(target.first, target.second)
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(selectedTab, userRole) {
        viewModel.updateActiveTab(selectedTab.name)
        if (selectedTab != UniCoreTab.CHALLENGES) {
            isTakingQuiz = false
        }
        if (selectedTab == UniCoreTab.STUDENTS && userRole == UserRole.STUDENT) {
            selectedTab = UniCoreTab.HOME
        }
    }

    if (selectedTab != UniCoreTab.HOME) {
        BackHandler { selectedTab = UniCoreTab.HOME }
    }
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val systemSettings by viewModel.systemSettings.collectAsStateWithLifecycle()
    val quotaSnapshot by viewModel.quotaSnapshot.collectAsStateWithLifecycle()
    val coursesState by viewModel.coursesState.collectAsStateWithLifecycle()
    val departmentsState by viewModel.departmentsState.collectAsStateWithLifecycle()
    val academicSectionsState by viewModel.academicSectionsState.collectAsStateWithLifecycle()
    val isRefreshingCache by viewModel.isRefreshingCache.collectAsStateWithLifecycle()
    val driveFoldersState by viewModel.driveFoldersState.collectAsStateWithLifecycle()
    val driveFilesState by viewModel.driveFilesState.collectAsStateWithLifecycle()
    val isDriveRefreshing by viewModel.isDriveRefreshing.collectAsStateWithLifecycle()
    val downloadedDriveFileIds by viewModel.downloadedDriveFileIds.collectAsStateWithLifecycle()
    val downloadingOfflineIds by viewModel.downloadingOfflineIds.collectAsStateWithLifecycle()
    val isBatchDownloadingOffline by viewModel.isBatchDownloadingOffline.collectAsStateWithLifecycle()
    val openingCourseId by viewModel.openingCourseId.collectAsStateWithLifecycle()
    val openingDriveFileId by viewModel.openingDriveFileId.collectAsStateWithLifecycle()
    val quizzesState by viewModel.quizzesState.collectAsStateWithLifecycle()
    val attemptsState by viewModel.attemptsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val supportMessagesState by viewModel.supportMessagesState.collectAsStateWithLifecycle()
    val usersDirectoryState by viewModel.usersDirectoryState.collectAsStateWithLifecycle()
    val studentRosterState by viewModel.studentRosterState.collectAsStateWithLifecycle()
    val roleInvitesState by viewModel.roleInvitesState.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val aiUiState by viewModel.aiUiState.collectAsStateWithLifecycle()
    val availableAiSources by viewModel.availableAiSources.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val placementSaving by viewModel.placementSaving.collectAsStateWithLifecycle()
    val placementError by viewModel.placementError.collectAsStateWithLifecycle()
    val inAppPreviewFile by viewModel.inAppPreviewFile.collectAsStateWithLifecycle()
    val selectedChatRoomId by viewModel.selectedChatRoomId.collectAsStateWithLifecycle()
    val chatMessagesState by viewModel.chatMessagesState.collectAsStateWithLifecycle()
    val assignmentsState by viewModel.assignmentsState.collectAsStateWithLifecycle()
    val assignmentSubmissionsState by viewModel.assignmentSubmissionsState.collectAsStateWithLifecycle()
    val scheduleItemsState by viewModel.scheduleItemsState.collectAsStateWithLifecycle()
    val scheduleTimetableState by viewModel.scheduleTimetableState.collectAsStateWithLifecycle()
    val lecturesState by viewModel.lecturesState.collectAsStateWithLifecycle()
    val lectureAttendancesState by viewModel.lectureAttendancesState.collectAsStateWithLifecycle()
    val attendanceSessionsState by viewModel.attendanceSessionsState.collectAsStateWithLifecycle()
    val allAttendanceRecordsState by viewModel.allAttendanceRecordsState.collectAsStateWithLifecycle()
    val activeHostAttendanceSession by viewModel.activeHostAttendanceSession.collectAsStateWithLifecycle()
    val activeHostSessionRecords by viewModel.activeHostSessionRecords.collectAsStateWithLifecycle()
    val activeLiveLecture by viewModel.activeLiveLecture.collectAsStateWithLifecycle()
    val pomodoroState by viewModel.pomodoroState.collectAsStateWithLifecycle()
    val instructionsState by viewModel.instructionsState.collectAsStateWithLifecycle()
    val sectionMessagesState by viewModel.sectionMessagesState.collectAsStateWithLifecycle()
    val challengeQuestionsState by viewModel.challengeQuestionsState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val aiChallengeGenState by viewModel.aiChallengeGenState.collectAsStateWithLifecycle()
    val quotaTelemetry by viewModel.quotaTelemetryState.collectAsStateWithLifecycle()
    val securityProbes by viewModel.securityProbes.collectAsStateWithLifecycle()
    val isProbingSecurity by viewModel.isProbingSecurity.collectAsStateWithLifecycle()
    val jitsiQrReport by viewModel.jitsiQrReport.collectAsStateWithLifecycle()
    val isProbingJitsi by viewModel.isProbingJitsi.collectAsStateWithLifecycle()
    var showStudentQrScanner by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    LaunchedEffect(showStudentQrScanner) {
        viewModel.setQrScannerOpen(showStudentQrScanner)
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(userProfile?.banUntilMillis) {
        val until = userProfile?.banUntilMillis ?: 0L
        nowMillis = System.currentTimeMillis()
        while (until > System.currentTimeMillis()) {
            delay(10_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    if (userProfile?.accountDisabled == true && userRole != UserRole.SUPER_ADMIN) {
        AccountSuspendedGate(
            title = strings.accountSuspendedTitle,
            body = strings.accountSuspendedBody,
            signOutLabel = strings.signOutAction,
            onSignOut = { signOut(credentialManager, scope) }
        )
        return
    }

    val banUntil = userProfile?.banUntilMillis ?: 0L
    if (banUntil > nowMillis && userRole != UserRole.SUPER_ADMIN) {
        val unlockTimeStr = remember(banUntil) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(banUntil))
        }
        val reasonLine = userProfile?.banReason?.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
        AccountSuspendedGate(
            title = strings.bannedUntilTitle,
            body = "${strings.bannedUntilBody} $unlockTimeStr$reasonLine",
            signOutLabel = strings.signOutAction,
            onSignOut = { signOut(credentialManager, scope) }
        )
        return
    }

    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val scopedNotifications = remember(notifications, currentUserId, userProfile, userRole) {
        notifications.filter { item ->
            NotificationScopeFilter.matches(item, currentUserId, userProfile, userRole)
        }
    }
    val unreadCount = remember(scopedNotifications, prefs.readNotificationIds) {
        scopedNotifications.count { it.id !in prefs.readNotificationIds }
    }

    // Dispatch local tray notifications only for newly incoming unread alerts after initial snapshot seed
    val seenNotificationIds = remember(currentUserId) { mutableSetOf<String>() }
    var initializedNotifications by remember(currentUserId) { mutableStateOf(false) }
    LaunchedEffect(scopedNotifications, prefs.systemNotificationsEnabled, prefs.notificationSoundEnabled) {
        if (notificationsState !is UiState.Success) return@LaunchedEffect
        if (!initializedNotifications) {
            seenNotificationIds.addAll(scopedNotifications.map { it.id })
            initializedNotifications = true
            return@LaunchedEffect
        }
        val newAlerts = scopedNotifications.filter { it.id !in seenNotificationIds }
        seenNotificationIds.addAll(newAlerts.map { it.id })
        val actionable = newAlerts.filter { it.id !in prefs.readNotificationIds && it.senderUid != currentUserId }
        if (actionable.isNotEmpty() && prefs.notificationSoundEnabled) {
            UniCoreNotificationManager.playChimePreview(context)
        }
        if (prefs.systemNotificationsEnabled) {
            actionable
                .take(3)
                .forEach { alert ->
                    UniCoreNotificationManager.showSystemNotification(
                        context = context,
                        notificationIdKey = alert.id,
                        title = alert.title,
                        body = alert.body,
                        soundEnabled = prefs.notificationSoundEnabled,
                        targetRoute = alert.targetRoute.orEmpty(),
                        targetEntityId = alert.targetEntityId.orEmpty()
                    )
                }
        }
    }

    // Schedule 24-hour-before-deadline local reminders for upcoming incomplete assignments
    LaunchedEffect(
        assignmentsState,
        userProfile?.completedAssignmentIds,
        userProfile?.departmentId,
        userProfile?.academicYear,
        userProfile?.sectionName,
        prefs.systemNotificationsEnabled,
        prefs.scheduledReminderIds
    ) {
        val list = (assignmentsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val completedIds = userProfile?.completedAssignmentIds?.toSet() ?: emptySet()
        val now = System.currentTimeMillis()
        list.forEach { assignment ->
            if (assignment.id in completedIds) {
                UniCoreNotificationManager.cancelAssignmentReminder24h(context, assignment.id)
                return@forEach
            }
            val inScope = AcademicScopeFilter.matchesStudentScope(
                userProfile = userProfile,
                userRole = userRole,
                itemDeptId = assignment.departmentId,
                itemDeptName = assignment.departmentName,
                itemYear = assignment.academicYear,
                itemSection = assignment.sectionName
            )
            if (prefs.systemNotificationsEnabled &&
                inScope &&
                assignment.dueAtMillis > now &&
                assignment.id !in prefs.scheduledReminderIds
            ) {
                val reminderBody = listOfNotNull(
                    assignment.courseTitle?.takeIf { it.isNotBlank() },
                    assignment.description.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank { strings.dueSoonBadge }
                UniCoreNotificationManager.scheduleAssignmentReminder24h(
                    context = context,
                    assignmentId = assignment.id,
                    title = "⏰ ${strings.dueSoonBadge}: ${assignment.title}",
                    body = reminderBody,
                    dueAtMillis = assignment.dueAtMillis,
                    nowMillis = now
                )
                prefsRepository.markReminderScheduled(assignment.id)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val localizedRole = when (userRole) {
        UserRole.SUPER_ADMIN -> strings.roleSuperAdmin
        UserRole.ADMIN -> strings.roleAdmin
        UserRole.DOCTOR -> if (prefs.language == AppLanguage.ARABIC) "دكتور" else "Doctor"
        UserRole.STUDENT -> strings.roleStudent
    }

    val placementLine = remember(userProfile) {
        listOfNotNull(
            userProfile?.departmentName?.takeIf { it.isNotBlank() },
            userProfile?.academicYear?.takeIf { it.isNotBlank() },
            userProfile?.sectionName?.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
    }

    val needsFirstTimePlacement = remember(userProfile, userRole) {
        val p = userProfile
        p != null && userRole == UserRole.STUDENT &&
            (!p.placementCompleted || p.academicYear.isNullOrBlank() || p.sectionName.isNullOrBlank())
    }

    Box(modifier = Modifier.fillMaxSize()) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                val avatarInitials = remember(userProfile?.displayName) {
                    val words = (userProfile?.displayName ?: "U").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                    when {
                        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
                        words.isNotEmpty() -> words[0].take(2).uppercase()
                        else -> "U"
                    }
                }
                val firstName = remember(userProfile?.displayName, strings.appName) {
                    (userProfile?.displayName ?: strings.appName)
                        .trim()
                        .split(Regex("\\s+"))
                        .firstOrNull()
                        .orEmpty()
                        .ifBlank { strings.appName }
                }
                val canEditPlacement = userRole != UserRole.STUDENT ||
                    userProfile?.placementCompleted != true ||
                    userProfile?.academicYear.isNullOrBlank() ||
                    userProfile?.sectionName.isNullOrBlank()
                val fullPlacementLine = remember(placementLine, userProfile?.studentCode) {
                    listOfNotNull(
                        placementLine.takeIf { it.isNotBlank() },
                        userProfile?.studentCode?.takeIf { it.isNotBlank() }?.let { "#$it" }
                    ).joinToString(" • ")
                }
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(listOf(DeepVioletCard, MaterialTheme.colorScheme.surfaceVariant))
                                    )
                                    .border(1.2.dp, GoldGlow.copy(alpha = 0.72f), CircleShape)
                                    .clickable { selectedTab = UniCoreTab.ACCOUNT },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = avatarInitials,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = AmberSpark
                                )
                            }
                            UniCoreBrandEmblem(size = 26.dp, showOuterHalo = false)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (canEditPlacement) {
                                            Modifier.clickable { showPlacementEditor = true }
                                        } else {
                                            Modifier
                                        }
                                    ),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${strings.welcomeGreetingPrefix}, $firstName",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        color = GoldGlow.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f)),
                                        modifier = Modifier.testTag("topbar_role_badge")
                                    ) {
                                        Text(
                                            text = localizedRole,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = AmberSpark,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TopBarCircularIconButton(
                                    onClick = { showNotificationsSheet = true },
                                    badgeCount = unreadCount,
                                    modifier = Modifier.testTag("topbar_notifications_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = strings.notificationsTitle,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                Box {
                                    TopBarCircularIconButton(
                                        onClick = { showTopMenu = true },
                                        modifier = Modifier.testTag("topbar_menu_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = strings.menuSettingsLabel,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showTopMenu,
                                        onDismissRequest = { showTopMenu = false }
                                    ) {
                                        val menuTabs = buildList {
                                            add(UniCoreTab.ACCOUNT)
                                            add(UniCoreTab.DUE)
                                            add(UniCoreTab.CAMPUS)
                                            add(UniCoreTab.CHAT)
                                            add(UniCoreTab.AI_TUTOR)
                                            if (userRole != UserRole.STUDENT) {
                                                add(UniCoreTab.STUDENTS)
                                            }
                                        }
                                        menuTabs.forEach { tab ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = tab.label(strings),
                                                        fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = tab.icon,
                                                        contentDescription = null,
                                                        tint = if (selectedTab == tab) AmberSpark else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    selectedTab = tab
                                                }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = strings.forceRefreshAction,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Refresh,
                                                    contentDescription = null,
                                                    tint = AmberSpark
                                                )
                                            },
                                            enabled = !isRefreshingCache,
                                            onClick = {
                                                showTopMenu = false
                                                viewModel.forceRefreshAllData(context)
                                            },
                                            modifier = Modifier.testTag("force_refresh_menu_item")
                                        )
                                        if (userRole == UserRole.SUPER_ADMIN) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = strings.openDiagnosticsAction,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.BugReport,
                                                        contentDescription = null,
                                                        tint = GoldGlow
                                                    )
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    showDiagnosticsDialog = true
                                                },
                                                modifier = Modifier.testTag("menu_diagnostics_button")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (fullPlacementLine.isNotBlank()) {
                            Text(
                                text = fullPlacementLine,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                softWrap = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (canEditPlacement) {
                                            Modifier.clickable { showPlacementEditor = true }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 4.dp)
                            )
                        }

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = GoldGlow.copy(alpha = 0.14f)
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail && !isTakingQuiz) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = GoldGlow.copy(alpha = 0.16f)
                        )
                        NavigationBar(
                            containerColor = if (MaterialTheme.colorScheme.background == MidnightVoid) {
                                SleekDarkCard
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 0.dp
                        ) {
                            CompactBottomTabs.forEach { tab ->
                                val label = tab.label(strings)
                                val isSelected = selectedTab == tab
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { selectedTab = tab },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = OrangeFlame,
                                        selectedTextColor = OrangeFlame,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = GoldGlow.copy(alpha = 0.16f)
                                    ),
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            softWrap = false,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag(tab.testTag)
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
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail {
                        UniCoreTab.entries
                            .filter { it != UniCoreTab.STUDENTS || userRole != UserRole.STUDENT }
                            .forEach { tab ->
                                val label = tab.label(strings)
                                NavigationRailItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 760.dp)) {
                        when (selectedTab) {
                            UniCoreTab.HOME -> HomeDashboardScreen(
                                userRole = userRole,
                                userProfile = userProfile,
                                funPrefs = prefs,
                                systemSettings = systemSettings,
                                coursesState = coursesState,
                                assignmentsState = assignmentsState,
                                quizzesState = quizzesState,
                                attemptsState = attemptsState,
                                scheduleItemsState = scheduleItemsState,
                                scheduleTimetableState = scheduleTimetableState,
                                lecturesState = lecturesState,
                                attendanceSessionsState = attendanceSessionsState,
                                allAttendanceRecordsState = allAttendanceRecordsState,
                                onJoinLiveLecture = viewModel::joinLiveLecture,
                                onOpenQrScanner = {
                                    if (userRole == UserRole.STUDENT) {
                                        showStudentQrScanner = true
                                    } else {
                                        campusInitialSubTab = CampusSubTab.LECTURES
                                        selectedTab = UniCoreTab.CAMPUS
                                    }
                                },
                                onOpenCourses = { selectedTab = UniCoreTab.COURSES },
                                onOpenChallenges = {
                                    challengesInitialSubTab = 0
                                    selectedTab = UniCoreTab.CHALLENGES
                                },
                                onOpenDue = { selectedTab = UniCoreTab.DUE },
                                onOpenCampus = {
                                    campusInitialSubTab = CampusSubTab.SCHEDULE
                                    selectedTab = UniCoreTab.CAMPUS
                                },
                                onOpenChat = { selectedTab = UniCoreTab.CHAT },
                                onOpenTutor = { selectedTab = UniCoreTab.AI_TUTOR },
                                onOpenStudents = { selectedTab = UniCoreTab.STUDENTS }
                            )
                            UniCoreTab.COURSES -> CoursesScreen(
                                coursesState = coursesState,
                                departmentsState = departmentsState,
                                driveFoldersState = driveFoldersState,
                                driveFilesState = driveFilesState,
                                systemSettings = systemSettings,
                                isDriveRefreshing = isDriveRefreshing,
                                downloadedDriveFileIds = downloadedDriveFileIds,
                                downloadingOfflineIds = downloadingOfflineIds,
                                isBatchDownloadingOffline = isBatchDownloadingOffline,
                                openingCourseId = openingCourseId,
                                openingDriveFileId = openingDriveFileId,
                                userRole = userRole,
                                userProfile = userProfile,
                                onCreateCourseWithFile = { title, desc, link, type, uri, deptId, deptName, year, section, videoUrl, videoTitle ->
                                    viewModel.createCourseWithOptionalFile(
                                        context = context,
                                        title = title,
                                        description = desc,
                                        materialLink = link,
                                        materialType = type,
                                        selectedFileUri = uri,
                                        departmentId = deptId,
                                        departmentName = deptName,
                                        academicYear = year,
                                        sectionName = section,
                                        videoUrl = videoUrl,
                                        videoTitle = videoTitle
                                    )
                                },
                                onUpdateCourseDetails = viewModel::updateCourseDetails,
                                onDeleteCourse = viewModel::deleteCourse,
                                onOpenCourseAttachment = { course ->
                                    viewModel.openCourseAttachment(context, course)
                                },
                                onToggleFavoriteCourse = viewModel::toggleFavoriteCourse,
                                onSaveDepartment = viewModel::saveDepartment,
                                onDeleteDepartment = viewModel::deleteDepartment,
                                onLinkDriveFolder = viewModel::linkDriveFolder,
                                onUpdateDriveFolder = viewModel::updateDriveFolder,
                                onUnlinkDriveFolder = viewModel::unlinkDriveFolder,
                                onRefreshDrive = viewModel::refreshDriveFilesNow,
                                onOpenDriveFile = { item ->
                                    viewModel.openDriveSyncedFile(context, item)
                                },
                                onSaveDriveFileOffline = { item ->
                                    viewModel.saveDriveFileOffline(context, item)
                                },
                                onRemoveDriveFileOffline = { item ->
                                    viewModel.removeDriveFileOffline(context, item)
                                },
                                onDownloadAllOffline = { items ->
                                    viewModel.downloadAllDriveFilesOffline(context, items)
                                },
                                assignmentsState = assignmentsState,
                                quizzesState = quizzesState,
                                attemptsState = attemptsState,
                                attendanceSessionsState = attendanceSessionsState,
                                allAttendanceRecordsState = allAttendanceRecordsState,
                                onToggleWatchedLecture = viewModel::toggleWatchedLecture,
                                onMarkLectureWatched = viewModel::markLectureWatched
                            )
                            UniCoreTab.DUE -> MyDueAssignmentsScreen(
                                currentUserId = currentUserId,
                                userRole = userRole,
                                userProfile = userProfile,
                                assignmentsState = assignmentsState,
                                submissionsState = assignmentSubmissionsState,
                                coursesState = coursesState,
                                departmentsState = departmentsState,
                                onToggleCompleted = viewModel::toggleAssignmentCompleted,
                                onCreateAssignment = { title, desc, dueMs, maxPts, courseId, courseTitle, deptId, deptName, year, section, attachmentUri, videoUrl ->
                                    viewModel.createAssignment(
                                        title = title,
                                        description = desc,
                                        dueAtMillis = dueMs,
                                        maxPoints = maxPts,
                                        courseId = courseId,
                                        courseTitle = courseTitle,
                                        departmentId = deptId,
                                        departmentName = deptName,
                                        academicYear = year,
                                        sectionName = section,
                                        attachmentUri = attachmentUri,
                                        videoUrl = videoUrl
                                    )
                                },
                                onSubmitAssignmentWork = viewModel::submitAssignmentWork,
                                onGradeSubmission = viewModel::gradeAssignmentSubmission,
                                onDeleteAssignment = viewModel::deleteAssignment
                            )
                            UniCoreTab.CAMPUS -> CampusHubScreen(
                                currentUserId = currentUserId,
                                userRole = userRole,
                                userProfile = userProfile,
                                systemSettings = systemSettings,
                                departmentsState = departmentsState,
                                academicSectionsState = academicSectionsState,
                                coursesState = coursesState,
                                scheduleItemsState = scheduleItemsState,
                                assignmentsState = assignmentsState,
                                lecturesState = lecturesState,
                                instructionsState = instructionsState,
                                attendanceSessionsState = attendanceSessionsState,
                                allAttendanceRecordsState = allAttendanceRecordsState,
                                challengeQuestionsState = challengeQuestionsState,
                                onToggleAssignmentCompleted = viewModel::toggleAssignmentCompleted,
                                onCreateScheduleItem = { title, type, day, startTxt, endTxt, location, instructor, deptId, deptName, year, section, courseId, videoUrl ->
                                    viewModel.createScheduleItem(
                                        title = title,
                                        itemType = type,
                                        dayOfWeek = day,
                                        startTimeText = startTxt,
                                        endTimeText = endTxt,
                                        locationOrMode = location,
                                        instructorName = instructor,
                                        departmentId = deptId,
                                        departmentName = deptName,
                                        academicYear = year,
                                        sectionName = section,
                                        courseId = courseId,
                                        videoUrl = videoUrl
                                    )
                                },
                                onDeleteScheduleItem = viewModel::deleteScheduleItem,
                                onImportScheduleUri = { uri -> viewModel.importScheduleFromUri(context, uri) },
                                onSyncScheduleUrl = viewModel::syncScheduleFromUrl,
                                onDownloadScheduleTemplate = { viewModel.downloadScheduleTemplate(context) },
                                onCreateLecture = viewModel::createLecture,
                                onUpdateLectureStatus = viewModel::updateLectureStatus,
                                onRegenerateLectureRoom = viewModel::regenerateLectureRoom,
                                onJoinLecture = viewModel::joinLiveLecture,
                                onDeleteLecture = viewModel::deleteLecture,
                                onStartAttendanceSession = viewModel::startAttendanceSession,
                                onOpenAttendanceSession = viewModel::openAttendanceSessionDialog,
                                onDeleteAttendanceSession = viewModel::deleteAttendanceSession,
                                onOpenStudentQrScanner = { showStudentQrScanner = true },
                                onCreateInstruction = viewModel::createInstruction,
                                onDeleteInstruction = viewModel::deleteInstruction,
                                funPrefs = prefs,
                                pomodoroState = pomodoroState,
                                onTogglePomodoroRun = viewModel::togglePomodoroRun,
                                onResetPomodoro = viewModel::resetPomodoro,
                                onSwitchPomodoroPhase = viewModel::switchPomodoroPhase,
                                onStartOrSyncFunRound = viewModel::startOrSyncFunRound,
                                onRecordFunAnswer = viewModel::recordFunAnswerAndSync,
                                scheduleTimetableState = scheduleTimetableState,
                                onRefreshTimetable = viewModel::refreshScheduleTimetable,
                                onPublishOfficialTimetable = viewModel::publishOfficialRenewable2026Timetable,
                                onPublishTimetableRaw = viewModel::publishScheduleTimetableFromRawInput,
                                onPublishTimetableUri = { uri, id, title, subtitle, dept, yr, season, scope ->
                                    viewModel.publishScheduleTimetableFromUri(
                                        context = context,
                                        uri = uri,
                                        timetableId = id,
                                        titleOverride = title,
                                        subtitleOverride = subtitle,
                                        departmentName = dept,
                                        academicYear = yr,
                                        academicSeason = season,
                                        sectionScope = scope
                                    )
                                },
                                onPublishTimetableUrl = viewModel::publishScheduleTimetableFromUrl,
                                onDeleteTimetable = viewModel::deleteScheduleTimetable,
                                initialSubTab = campusInitialSubTab
                            )
                            UniCoreTab.CHAT -> StudyChatScreen(
                                currentUserId = currentUserId,
                                userRole = userRole,
                                userProfile = userProfile,
                                departmentsState = departmentsState,
                                selectedRoomId = selectedChatRoomId,
                                messagesState = chatMessagesState,
                                sectionMessagesState = sectionMessagesState,
                                onSelectRoom = viewModel::selectChatRoom,
                                onSendMessage = { roomId, deptName, yearLabel, sectionName, text, imageUri ->
                                    viewModel.sendChatMessage(
                                        context = context,
                                        roomId = roomId,
                                        departmentName = deptName,
                                        academicYear = yearLabel,
                                        sectionName = sectionName,
                                        rawText = text,
                                        imageUri = imageUri
                                    )
                                },
                                onDeleteMessage = viewModel::deleteChatMessage,
                                onSendSectionMessage = viewModel::sendSectionMessage,
                                onDeleteSectionMessage = viewModel::deleteSectionMessage
                            )
                            UniCoreTab.CHALLENGES -> ChallengesScreen(
                                currentUserId = currentUserId,
                                userRole = userRole,
                                userProfile = userProfile,
                                funPrefs = prefs,
                                systemSettings = systemSettings,
                                pomodoroState = pomodoroState,
                                onTogglePomodoroRun = viewModel::togglePomodoroRun,
                                onResetPomodoro = viewModel::resetPomodoro,
                                onSwitchPomodoroPhase = viewModel::switchPomodoroPhase,
                                quizzesState = quizzesState,
                                attemptsState = attemptsState,
                                coursesState = coursesState,
                                departmentsState = departmentsState,
                                challengeQuestionsState = challengeQuestionsState,
                                leaderboardState = leaderboardState,
                                aiChallengeGenState = aiChallengeGenState,
                                onStartOrSyncFunRound = viewModel::startOrSyncFunRound,
                                onRecordFunAnswer = viewModel::recordFunAnswerAndSync,
                                onCreateChallengeQuestion = viewModel::createChallengeQuestion,
                                onDeleteChallengeQuestion = viewModel::deleteChallengeQuestion,
                                onGenerateAiQuestions = { course, count ->
                                    viewModel.generateAiQuestionsForCourse(context, course, count, prefs.language)
                                },
                                onSaveGeneratedQuestions = viewModel::saveGeneratedChallengeQuestions,
                                onClearAiQuestionDrafts = viewModel::clearAiChallengeDrafts,
                                onCreateQuiz = { courseId, title, duration, startMs, endMs, imageUri, prompts, blocks, corrects, deptId, deptName, year, section ->
                                    viewModel.createQuiz(
                                        context = context,
                                        courseId = courseId,
                                        title = title,
                                        durationMinutes = duration,
                                        startAtMillis = startMs,
                                        endAtMillis = endMs,
                                        quizImageUri = imageUri,
                                        questionPrompts = prompts,
                                        optionBlocks = blocks,
                                        correctIndices = corrects,
                                        departmentId = deptId,
                                        departmentName = deptName,
                                        academicYear = year,
                                        sectionName = section
                                    )
                                },
                                onDeleteQuiz = viewModel::deleteQuiz,
                                onSubmitAttempt = viewModel::submitQuizAttempt,
                                onCancelForViolation = viewModel::cancelQuizForViolation,
                                onResetCancelledAttempt = viewModel::resetCancelledAttempt,
                                onGradeAttempt = viewModel::gradeAttemptAsAdmin,
                                onLoadQuizImage = viewModel::fetchQuizImageBytes,
                                onFetchAnswerKey = viewModel::fetchQuizAnswerKeyForReview,
                                onQuizActiveChanged = { active -> isTakingQuiz = active },
                                initialSubTab = challengesInitialSubTab
                            )
                            UniCoreTab.AI_TUTOR -> AiTutorScreen(
                                aiState = aiUiState,
                                quotaSnapshot = quotaSnapshot,
                                availableSources = availableAiSources,
                                onAskTutor = { prompt, sourceId ->
                                    viewModel.askAiTutor(context, prompt, prefs.language, sourceId)
                                },
                                onCancelTutor = viewModel::cancelAiTutor,
                                onClearTutor = viewModel::clearAiState
                            )
                            UniCoreTab.STUDENTS -> StudentsDirectoryScreen(
                                userRole = userRole,
                                currentUserProfile = userProfile,
                                systemSettings = systemSettings,
                                usersState = usersDirectoryState,
                                departmentsState = departmentsState,
                                coursesState = coursesState,
                                assignmentsState = assignmentsState,
                                quizzesState = quizzesState,
                                attemptsState = attemptsState,
                                lecturesState = lecturesState,
                                lectureAttendancesState = lectureAttendancesState,
                                assignmentSubmissionsState = assignmentSubmissionsState,
                                attendanceSessionsState = attendanceSessionsState,
                                allAttendanceRecordsState = allAttendanceRecordsState
                            )
                            UniCoreTab.ACCOUNT -> SecurityConsoleScreen(
                                currentUserId = currentUserId,
                                userRole = userRole,
                                userProfile = userProfile,
                                systemSettings = systemSettings,
                                quotaSnapshot = quotaSnapshot,
                                currentLanguage = prefs.language,
                                currentThemeMode = prefs.themeMode,
                                systemNotificationsEnabled = prefs.systemNotificationsEnabled,
                                notificationSoundEnabled = prefs.notificationSoundEnabled,
                                auditLogsState = auditLogsState,
                                usersDirectoryState = usersDirectoryState,
                                roleInvitesState = roleInvitesState,
                                supportMessagesState = supportMessagesState,
                                departmentsState = departmentsState,
                                academicSectionsState = academicSectionsState,
                                coursesState = coursesState,
                                studentRosterState = studentRosterState,
                                isRefreshingCache = isRefreshingCache,
                                onSetLanguage = onSetLanguage,
                                onSetThemeMode = { mode ->
                                    scope.launch { prefsRepository.setThemeMode(mode) }
                                },
                                onSetSystemNotifications = { enabled ->
                                    scope.launch { prefsRepository.setSystemNotificationsEnabled(enabled) }
                                },
                                onSetNotificationSound = { enabled ->
                                    scope.launch { prefsRepository.setNotificationSoundEnabled(enabled) }
                                },
                                onTestSound = {
                                    UniCoreNotificationManager.playChimePreview(context)
                                },
                                onForceRefresh = { viewModel.forceRefreshAllData(context) },
                                onOpenPlacementEditor = { showPlacementEditor = true },
                                onInviteAccount = { email, nameHint, role, deptIds, years, courseIds ->
                                    viewModel.inviteAccountByEmail(
                                        email = email,
                                        nameHint = nameHint,
                                        assignedRole = role,
                                        assignedDepartmentIds = deptIds,
                                        assignedYears = years,
                                        assignedCourseIds = courseIds
                                    )
                                },
                                onRevokeInvite = viewModel::revokeInvite,
                                onPromoteUser = viewModel::promoteUserToAdmin,
                                onPromoteSuperAdmin = viewModel::promoteUserToSuperAdmin,
                                onDemoteAdmin = viewModel::demoteAdminToStudent,
                                onDemoteSuperAdmin = viewModel::demoteSuperAdminToAdmin,
                                onPromoteDoctor = viewModel::promoteUserToDoctor,
                                onUpdateDoctorScope = viewModel::updateDoctorScope,
                                onDemoteDoctor = viewModel::demoteDoctorToStudent,
                                onToggleAccountDisabled = viewModel::setUserAccountDisabled,
                                onTimedBanUser = viewModel::setUserTimedBan,
                                onDeleteUser = viewModel::deleteUserAccount,
                                onUpdateStudentPlacement = viewModel::updateStudentPlacementAsSuperAdmin,
                                onUpsertAcademicSection = viewModel::upsertAcademicSection,
                                onDeleteAcademicSection = viewModel::deleteAcademicSection,
                                onUpsertRosterEntry = viewModel::upsertRosterEntry,
                                onImportRosterUri = { uri -> viewModel.importRosterFromUri(context, uri) },
                                onDownloadRosterTemplate = { viewModel.downloadRosterTemplate(context) },
                                onUnlinkRosterClaim = viewModel::unlinkRosterClaim,
                                onDeleteRosterEntry = viewModel::deleteRosterEntry,
                                onDeleteAllRosterEntries = viewModel::deleteAllRosterEntries,
                                onSendSupportMessage = { subject, body, imageUri ->
                                    viewModel.sendSupportMessage(context, subject, body, imageUri)
                                },
                                onReplySupportMessage = { msg, reply, imageUri ->
                                    viewModel.replyToSupportMessage(context, msg, reply, imageUri)
                                },
                                onDeleteSupportMessage = { msg ->
                                    viewModel.deleteSupportMessage(msg.id)
                                },
                                onUpdateSettings = viewModel::updateSystemSettings,
                                onOpenDiagnostics = { showDiagnosticsDialog = true },
                                onSignOut = { signOut(credentialManager, scope) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (userRole == UserRole.SUPER_ADMIN &&
        quotaTelemetry.testModeEnabled &&
        activeLiveLecture == null &&
        !isTakingQuiz
    ) {
        SuperAdminTestModeHud(
            telemetry = quotaTelemetry,
            onOpenDiagnostics = { showDiagnosticsDialog = true },
            onReset = viewModel::resetSessionQuotaStats,
            onDisableHud = { viewModel.toggleTestMode(false) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 86.dp)
        )
    }
    }

    val canOpenPlacement = userRole != UserRole.STUDENT ||
        userProfile?.placementCompleted != true ||
        userProfile?.academicYear.isNullOrBlank() ||
        userProfile?.sectionName.isNullOrBlank()
    if ((needsFirstTimePlacement || showPlacementEditor) && canOpenPlacement) {
        val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
        val academicSections = (academicSectionsState as? UiState.Success)?.data.orEmpty()
        OnboardingPlacementDialog(
            userProfile = userProfile,
            departments = departments,
            academicSections = academicSections,
            isBlockingFirstTime = needsFirstTimePlacement && !showPlacementEditor,
            isSaving = placementSaving,
            errorMessage = placementError,
            onClearError = viewModel::clearPlacementError,
            onLookupRoster = viewModel::lookupStudentRoster,
            onDismiss = {
                viewModel.clearPlacementError()
                showPlacementEditor = false
            },
            onSavePlacement = { studentCode, fullName, deptId, deptName, year, section ->
                viewModel.saveAcademicPlacement(
                    studentCode = studentCode,
                    enteredFullName = fullName,
                    departmentId = deptId,
                    departmentName = deptName,
                    academicYear = year,
                    sectionName = section,
                    onSuccess = {
                        showPlacementEditor = false
                        selectedTab = UniCoreTab.HOME
                    }
                )
            }
        )
    }

    val activePreview = inAppPreviewFile
    if (activePreview != null) {
        InAppFilePreviewDialog(
            preview = activePreview,
            onDismiss = viewModel::dismissInAppPreview,
            onOpenExternal = { viewModel.openPreviewWithExternalApp(context, activePreview) }
        )
    }

    if (showNotificationsSheet) {
        val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
        NotificationsSheet(
            notificationsState = notificationsState,
            readIds = prefs.readNotificationIds,
            currentUserId = currentUserId,
            userRole = userRole,
            userProfile = userProfile,
            departments = departments,
            onDismiss = { showNotificationsSheet = false },
            onMarkRead = { notifId ->
                scope.launch { prefsRepository.markNotificationRead(notifId) }
            },
            onMarkAllRead = { ids ->
                scope.launch { prefsRepository.markAllNotificationsRead(ids) }
            },
            onSendAnnouncement = { title, body, category, deptId, deptName, year, section ->
                viewModel.sendBroadcastNotification(
                    title = title,
                    body = body,
                    category = category,
                    targetDepartmentId = deptId,
                    targetDepartmentName = deptName,
                    targetYear = year,
                    targetSection = section
                )
            },
            onDeleteNotification = viewModel::deleteNotification,
            onSelectNotification = { notif ->
                showNotificationsSheet = false
                navigateByRoute(notif.targetRoute, notif.targetEntityId)
            },
            onPermissionResult = { granted ->
                scope.launch { prefsRepository.setSystemNotificationsEnabled(granted) }
            }
        )
    }

    activeLiveLecture?.let { liveLecture ->
        LiveLectureWebViewScreen(
            lecture = liveLecture,
            userName = userProfile?.displayName ?: "UniCore User",
            userRole = userRole,
            jitsiDomain = systemSettings.jitsiDomain,
            jitsiFallbackDomain = systemSettings.jitsiFallbackDomain,
            canRestartRoom = userRole != UserRole.STUDENT,
            onRestartRoom = viewModel::regenerateLectureRoom,
            onLeave = viewModel::leaveLiveLecture
        )
    }

    activeHostAttendanceSession?.let { activeSession ->
        HostAttendanceQrDialog(
            session = activeSession,
            records = activeHostSessionRecords,
            onRotateToken = viewModel::rotateActiveAttendanceToken,
            onManualAdd = { code, name, status ->
                viewModel.upsertManualAttendance(activeSession, code, name, status)
            },
            onEndAndExport = {
                viewModel.endAttendanceSessionAndExport(
                    context = context,
                    session = activeSession,
                    records = activeHostSessionRecords,
                    isArabic = prefs.language == AppLanguage.ARABIC
                )
            },
            onDismiss = viewModel::closeAttendanceSessionDialog
        )
    }

    if (showStudentQrScanner) {
        StudentQrScannerDialog(
            onQrScanned = { rawPayload ->
                showStudentQrScanner = false
                viewModel.submitQrAttendanceScan(context, rawPayload)
            },
            onDismiss = { showStudentQrScanner = false }
        )
    }

    if (userRole == UserRole.SUPER_ADMIN && showDiagnosticsDialog) {
        SuperAdminDiagnosticsDialog(
            securityProbes = securityProbes,
            isProbingSecurity = isProbingSecurity,
            quotaTelemetry = quotaTelemetry,
            jitsiQrReport = jitsiQrReport,
            isProbingJitsi = isProbingJitsi,
            onRunSecurityCheck = { viewModel.runSecurityDiagnostics(context) },
            onToggleTestMode = viewModel::toggleTestMode,
            onResetCounters = viewModel::resetSessionQuotaStats,
            onRunJitsiQrProbe = viewModel::runJitsiAndQrDiagnostics,
            onApplyBestJitsiServer = { primary, fallback ->
                viewModel.applyBestJitsiServer(primary, fallback)
            },
            onDismiss = { showDiagnosticsDialog = false }
        )
    }
}

@Composable
private fun AccountSuspendedGate(
    title: String,
    body: String,
    signOutLabel: String,
    onSignOut: () -> Unit
) {
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 460.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Button(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("suspended_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(signOutLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupCrashDiagnosticBanner(
    isArabic: Boolean,
    summary: String,
    safeBootActive: Boolean,
    adsIsolated: Boolean,
    onDismiss: () -> Unit,
    onResumeFullMode: () -> Unit
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (safeBootActive) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
        ),
        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = when {
                    safeBootActive && isArabic -> "الوضع الآمن نشط — تم تعطيل المهام الخلفية مؤقتاً"
                    safeBootActive -> "Safe Mode Active — Optional background tasks paused"
                    adsIsolated && isArabic -> "تم عزل المكونات غير الأساسية بعد مقاطعة سابقة"
                    adsIsolated -> "Non-Essential Components Isolated"
                    isArabic -> "تشخيص بدء التشغيل السابق"
                    else -> "Previous Startup Diagnostic"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (BuildConfig.DEBUG) 5 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (BuildConfig.DEBUG && summary.isNotBlank()) {
                    TextButton(
                        onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(summary))
                        }
                    ) {
                        Text(if (isArabic) "نسخ" else "Copy")
                    }
                }
                if (safeBootActive || adsIsolated) {
                    TextButton(onClick = onResumeFullMode) {
                        Text(if (isArabic) "الوضع الكامل" else "Full Mode")
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!safeBootActive) {
                    TextButton(onClick = onDismiss) {
                        Text(if (isArabic) "إخفاء" else "Dismiss")
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupServiceUnavailableGate(
    title: String,
    message: String
) {
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 460.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SafeRecoveryScreen(
    isArabic: Boolean,
    diagnosticCode: String?,
    crashSummary: String,
    onBootSafeMode: () -> Unit,
    onRetryFullBoot: () -> Unit,
    onResetCacheAndRetry: () -> Unit
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Scaffold(
        containerColor = MidnightVoid,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 520.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SleekDarkCard),
                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(GoldGlow.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = if (isArabic) "وضع الاسترداد الآمن" else "Safe Recovery Mode",
                                tint = GoldGlow,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = if (isArabic) "الاسترداد الآمن — UniCore" else "UniCore Safe Recovery",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = GoldGlow
                        )
                    }
                    Text(
                        text = if (BuildConfig.DEBUG) {
                            crashSummary
                        } else if (isArabic) {
                            "تم إيقاف التشغيل الكامل مؤقتاً بعد تعثر متكرر أثناء بدء التطبيق. يمكنك الدخول فوراً عبر التشغيل الآمن (مع تعطيل المهام الخلفية) أو إعادة المحاولة."
                        } else {
                            "UniCore paused full startup after repeated launch interruptions. Use Safe Boot to open directly without background startup tasks, or retry full boot."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!BuildConfig.DEBUG && !diagnosticCode.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MidnightVoid.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = diagnosticCode,
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberSpark,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onRetryFullBoot,
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("safe_recovery_retry_button")
                        ) {
                            Text(
                                text = if (isArabic) "تشغيل كامل" else "Retry Full",
                                color = GoldGlow,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onBootSafeMode,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("safe_recovery_safe_boot_button")
                        ) {
                            Text(
                                text = if (isArabic) "التشغيل الآمن" else "Safe Boot",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onResetCacheAndRetry,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("safe_recovery_clear_cache_button")
                        ) {
                            Text(
                                text = if (isArabic) "مسح الكاش وإعادة المحاولة" else "Clear Cache & Retry",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (BuildConfig.DEBUG) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(crashSummary))
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(if (isArabic) "نسخ الخطأ" else "Copy")
                            }
                        }
                    }
                }
            }
        }
    }
}
