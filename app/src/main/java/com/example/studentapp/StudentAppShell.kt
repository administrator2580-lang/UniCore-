package com.example.studentapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.signOut
import com.example.notifications.UniCoreNotificationManager
import com.example.ui.components.StudentQrScannerDialog
import com.example.ui.components.TopBarCircularIconButton
import com.example.ui.components.UniCoreBrandEmblem
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.AiTutorScreen
import com.example.ui.screens.CampusHubScreen
import com.example.ui.screens.CampusSubTab
import com.example.ui.screens.ChallengesScreen
import com.example.ui.screens.CoursesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MyDueAssignmentsScreen
import com.example.ui.screens.OnboardingPlacementDialog
import com.example.ui.screens.SecurityConsoleScreen
import com.example.ui.screens.StudentsDirectoryScreen
import com.example.ui.screens.StudyChatScreen
import com.example.ui.shared.UniCoreSharedOverlayModals
import com.example.ui.shared.rememberScopedUnreadNotificationsCount
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.DeepVioletCard
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.OrangeFlame
import com.example.ui.theme.SleekDarkCard
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.UniCoreViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Dedicated **Student & TA/Instructor App** shell.
 * Strictly contains Student + Instructor workflows (Dashboard, Courses, Lectures/Schedules,
 * QR Attendance, Due Assignments, Quizzes & XP Challenges, Chat, AI Tutor, TA Students view, Profile).
 * Admin governance controls are never exposed here; admins manage student-app state via Firestore.
 */
@Composable
fun StudentAppShell(
    viewModel: UniCoreViewModel,
    currentUserId: String,
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    deepLinkFlow: StateFlow<Pair<String, String>?>,
    onConsumeDeepLink: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onReturnToAdminApp: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    var selectedTab by remember { mutableStateOf(StudentAppRoute.HOME) }
    var campusInitialSubTab by remember { mutableStateOf(CampusSubTab.SCHEDULE) }
    var challengesInitialSubTab by remember { mutableIntStateOf(0) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showPlacementEditor by remember { mutableStateOf(false) }
    var isTakingQuiz by remember { mutableStateOf(false) }
    var showStudentQrScanner by remember { mutableStateOf(false) }

    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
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

    LaunchedEffect(showStudentQrScanner) {
        viewModel.setQrScannerOpen(showStudentQrScanner)
    }

    fun navigateByRoute(route: String?) {
        when (route?.trim()?.uppercase()) {
            "COURSES" -> selectedTab = StudentAppRoute.COURSES
            "DUE" -> selectedTab = StudentAppRoute.DUE
            "LECTURES" -> {
                campusInitialSubTab = CampusSubTab.LECTURES
                selectedTab = StudentAppRoute.CAMPUS
            }
            "CAMPUS" -> {
                campusInitialSubTab = CampusSubTab.SCHEDULE
                selectedTab = StudentAppRoute.CAMPUS
            }
            "QUIZ" -> {
                challengesInitialSubTab = 1
                selectedTab = StudentAppRoute.CHALLENGES
            }
            "CHALLENGES" -> {
                challengesInitialSubTab = 0
                selectedTab = StudentAppRoute.CHALLENGES
            }
            "CHAT" -> selectedTab = StudentAppRoute.CHAT
            "ACCOUNT" -> selectedTab = StudentAppRoute.ACCOUNT
            else -> Unit
        }
    }

    val pendingDeepLink by deepLinkFlow.collectAsStateWithLifecycle()
    LaunchedEffect(pendingDeepLink) {
        val target = pendingDeepLink
        if (target != null) {
            navigateByRoute(target.first)
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(selectedTab, userRole) {
        viewModel.updateActiveTab(selectedTab.coreTabKey)
        if (selectedTab != StudentAppRoute.CHALLENGES) {
            isTakingQuiz = false
        }
        if (selectedTab == StudentAppRoute.STUDENTS && userRole == UserRole.STUDENT) {
            selectedTab = StudentAppRoute.HOME
        }
    }

    if (selectedTab != StudentAppRoute.HOME) {
        BackHandler { selectedTab = StudentAppRoute.HOME }
    }

    val unreadCount = rememberScopedUnreadNotificationsCount(
        currentUserId = currentUserId,
        userProfile = userProfile,
        userRole = userRole,
        prefs = prefs,
        prefsRepository = prefsRepository,
        notificationsState = notificationsState,
        assignmentsState = assignmentsState,
        scheduleItemsState = scheduleItemsState,
        scheduleTimetableState = scheduleTimetableState,
        lecturesState = lecturesState
    )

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
        UserRole.DOCTOR -> if (prefs.language == AppLanguage.ARABIC) "معيد / دكتور" else "Instructor / TA"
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

    // Effective UI role inside StudentAppShell: when an Admin/SuperAdmin previews the student app,
    // SecurityConsoleScreen stays clean by rendering student-profile-only mode here.
    val profileConsoleRole = if (onReturnToAdminApp != null) UserRole.STUDENT else userRole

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
                            if (onReturnToAdminApp != null) {
                                Surface(
                                    onClick = onReturnToAdminApp,
                                    color = GoldGlow.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("return_to_admin_app_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AdminPanelSettings,
                                                contentDescription = null,
                                                tint = GoldGlow,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (prefs.language == AppLanguage.ARABIC) {
                                                    "معاينة تطبيق الطلاب — اضغط للعودة لتطبيق الإدارة"
                                                } else {
                                                    "Student App Preview — Tap to Return to Admin App"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = AmberSpark
                                            )
                                        }
                                    }
                                }
                            }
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
                                        .clickable { selectedTab = StudentAppRoute.ACCOUNT },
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
                                            StudentAppRoute.menuTabsFor(userRole).forEach { tab ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = tab.label(strings, userRole),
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
                                StudentAppRoute.compactBottomTabs.forEach { tab ->
                                    val label = tab.label(strings, userRole)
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
                            StudentAppRoute.visibleTabsFor(userRole).forEach { tab ->
                                val label = tab.label(strings, userRole)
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
                                StudentAppRoute.HOME -> HomeDashboardScreen(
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
                                            selectedTab = StudentAppRoute.CAMPUS
                                        }
                                    },
                                    onOpenCourses = { selectedTab = StudentAppRoute.COURSES },
                                    onOpenChallenges = {
                                        challengesInitialSubTab = 0
                                        selectedTab = StudentAppRoute.CHALLENGES
                                    },
                                    onOpenDue = { selectedTab = StudentAppRoute.DUE },
                                    onOpenCampus = {
                                        campusInitialSubTab = CampusSubTab.SCHEDULE
                                        selectedTab = StudentAppRoute.CAMPUS
                                    },
                                    onOpenChat = { selectedTab = StudentAppRoute.CHAT },
                                    onOpenTutor = { selectedTab = StudentAppRoute.AI_TUTOR },
                                    onOpenStudents = { selectedTab = StudentAppRoute.STUDENTS }
                                )

                                StudentAppRoute.COURSES -> CoursesScreen(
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

                                StudentAppRoute.DUE -> MyDueAssignmentsScreen(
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

                                StudentAppRoute.CAMPUS -> CampusHubScreen(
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
                                    onPublishTimetableUri = { uri, id, title, subtitle, dept, yr, season, scopeFilter ->
                                        viewModel.publishScheduleTimetableFromUri(
                                            context = context,
                                            uri = uri,
                                            timetableId = id,
                                            titleOverride = title,
                                            subtitleOverride = subtitle,
                                            departmentName = dept,
                                            academicYear = yr,
                                            academicSeason = season,
                                            sectionScope = scopeFilter
                                        )
                                    },
                                    onPublishTimetableUrl = viewModel::publishScheduleTimetableFromUrl,
                                    onDeleteTimetable = viewModel::deleteScheduleTimetable,
                                    onSendUrgentAlert = { title, body, deptId, deptName, year, section, urgentType ->
                                        viewModel.sendBroadcastNotification(
                                            title = title,
                                            body = body,
                                            category = if (urgentType == "LIVE_STARTED") {
                                                com.example.data.model.NotificationCategory.LECTURE
                                            } else {
                                                com.example.data.model.NotificationCategory.ANNOUNCEMENT
                                            },
                                            targetDepartmentId = deptId,
                                            targetDepartmentName = deptName,
                                            targetYear = year,
                                            targetSection = section,
                                            targetRoute = if (urgentType == "LIVE_STARTED") "LIVE_LECTURES" else "SCHEDULE",
                                            isUrgent = true,
                                            urgentType = urgentType
                                        )
                                    },
                                    initialSubTab = campusInitialSubTab
                                )

                                StudentAppRoute.CHAT -> StudyChatScreen(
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

                                StudentAppRoute.CHALLENGES -> ChallengesScreen(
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

                                StudentAppRoute.AI_TUTOR -> AiTutorScreen(
                                    aiState = aiUiState,
                                    quotaSnapshot = quotaSnapshot,
                                    availableSources = availableAiSources,
                                    onAskTutor = { prompt, sourceId ->
                                        viewModel.askAiTutor(context, prompt, prefs.language, sourceId)
                                    },
                                    onCancelTutor = viewModel::cancelAiTutor,
                                    onClearTutor = viewModel::clearAiState
                                )

                                StudentAppRoute.STUDENTS -> StudentsDirectoryScreen(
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

                                StudentAppRoute.ACCOUNT -> SecurityConsoleScreen(
                                    currentUserId = currentUserId,
                                    userRole = profileConsoleRole,
                                    userProfile = userProfile,
                                    systemSettings = systemSettings,
                                    quotaSnapshot = quotaSnapshot,
                                    currentLanguage = prefs.language,
                                    currentThemeMode = prefs.themeMode,
                                    systemNotificationsEnabled = prefs.systemNotificationsEnabled,
                                    notificationSoundEnabled = prefs.notificationSoundEnabled,
                                    lectureRemindersEnabled = prefs.lectureRemindersEnabled,
                                    liveAlertsEnabled = prefs.liveAlertsEnabled,
                                    auditLogsState = UiState.Success(emptyList()),
                                    usersDirectoryState = usersDirectoryState,
                                    roleInvitesState = UiState.Success(emptyList()),
                                    supportMessagesState = supportMessagesState,
                                    departmentsState = departmentsState,
                                    academicSectionsState = academicSectionsState,
                                    coursesState = coursesState,
                                    studentRosterState = UiState.Success(emptyList()),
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
                                    onSetLectureReminders = { enabled ->
                                        scope.launch { prefsRepository.setLectureRemindersEnabled(enabled) }
                                    },
                                    onSetLiveAlerts = { enabled ->
                                        scope.launch { prefsRepository.setLiveAlertsEnabled(enabled) }
                                    },
                                    onTestSound = {
                                        UniCoreNotificationManager.playChimePreview(context)
                                    },
                                    onForceRefresh = { viewModel.forceRefreshAllData(context) },
                                    onOpenPlacementEditor = { showPlacementEditor = true },
                                    onInviteAccount = { _, _, _, _, _, _ -> },
                                    onRevokeInvite = {},
                                    onPromoteUser = {},
                                    onPromoteSuperAdmin = {},
                                    onDemoteAdmin = {},
                                    onDemoteSuperAdmin = {},
                                    onToggleAccountDisabled = { _, _ -> },
                                    onTimedBanUser = { _, _, _ -> },
                                    onSendSupportMessage = { subject, body, imageUri ->
                                        viewModel.sendSupportMessage(context, subject, body, imageUri)
                                    },
                                    onReplySupportMessage = { msg, reply, imageUri ->
                                        viewModel.replyToSupportMessage(context, msg, reply, imageUri)
                                    },
                                    onDeleteSupportMessage = { msg ->
                                        viewModel.deleteSupportMessage(msg.id)
                                    },
                                    onUpdateSettings = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                                    onSignOut = { signOut(credentialManager, scope) }
                                )
                            }
                        }
                    }
                }
            }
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
                        selectedTab = StudentAppRoute.HOME
                    }
                )
            }
        )
    }

    val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
    UniCoreSharedOverlayModals(
        currentUserId = currentUserId,
        userRole = userRole,
        userProfile = userProfile,
        systemSettings = systemSettings,
        prefs = prefs,
        prefsRepository = prefsRepository,
        notificationsState = notificationsState,
        departments = departments,
        showNotificationsSheet = showNotificationsSheet,
        onDismissNotifications = { showNotificationsSheet = false },
        onSendAnnouncement = { title, body, category, deptId, deptName, year, section, isUrgent, urgentType ->
            viewModel.sendBroadcastNotification(
                title = title,
                body = body,
                category = category,
                targetDepartmentId = deptId,
                targetDepartmentName = deptName,
                targetYear = year,
                targetSection = section,
                targetRoute = if (urgentType == "LIVE_STARTED") "LIVE_LECTURES" else if (isUrgent) "SCHEDULE" else null,
                isUrgent = isUrgent,
                urgentType = urgentType
            )
        },
        onDeleteNotification = viewModel::deleteNotification,
        onSelectNotification = { notif -> navigateByRoute(notif.targetRoute) },
        inAppPreviewFile = inAppPreviewFile,
        onDismissPreview = viewModel::dismissInAppPreview,
        onOpenPreviewExternal = { preview -> viewModel.openPreviewWithExternalApp(context, preview) },
        activeLiveLecture = activeLiveLecture,
        onRestartLectureRoom = viewModel::regenerateLectureRoom,
        onLeaveLiveLecture = viewModel::leaveLiveLecture,
        activeHostAttendanceSession = activeHostAttendanceSession,
        activeHostSessionRecords = activeHostSessionRecords,
        onRotateAttendanceToken = { viewModel.rotateActiveAttendanceToken() },
        onManualAddAttendance = { session, code, name, status ->
            viewModel.upsertManualAttendance(session, code, name, status)
        },
        onEndAttendanceAndExport = { session, records ->
            viewModel.endAttendanceSessionAndExport(
                context = context,
                session = session,
                records = records,
                isArabic = prefs.language == AppLanguage.ARABIC
            )
        },
        onDismissAttendanceDialog = viewModel::closeAttendanceSessionDialog
    )

    if (showStudentQrScanner) {
        StudentQrScannerDialog(
            onQrScanned = { rawPayload ->
                showStudentQrScanner = false
                viewModel.submitQrAttendanceScan(context, rawPayload)
            },
            onDismiss = { showStudentQrScanner = false }
        )
    }
}
