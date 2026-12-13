package com.example.adminapp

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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import com.example.studentapp.StudentAppShell
import com.example.ui.components.SuperAdminDiagnosticsDialog
import com.example.ui.components.SuperAdminTestModeHud
import com.example.ui.components.TopBarCircularIconButton
import com.example.ui.components.UniCoreBrandEmblem
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.CampusHubScreen
import com.example.ui.screens.CampusSubTab
import com.example.ui.screens.ChallengesScreen
import com.example.ui.screens.CoursesScreen
import com.example.ui.screens.MyDueAssignmentsScreen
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
import com.unicore.core.rbac.UniCoreRbac
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Dedicated **Admin & Super Admin App** shell.
 * Governs Student Roster, Academic Sections, Roles & Invites, Schedule Timetables,
 * Academic Content, Student-App Firestore Display/Timer Settings, Support Desk, and Audit Logs.
 * Admins/SuperAdmins can optionally open a bounded Student App preview and return seamlessly.
 */
@Composable
fun AdminAppShell(
    viewModel: UniCoreViewModel,
    currentUserId: String,
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    deepLinkFlow: StateFlow<Pair<String, String>?>,
    onConsumeDeepLink: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit
) {
    var previewStudentMode by remember { mutableStateOf(false) }
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()

    if (previewStudentMode) {
        StudentAppShell(
            viewModel = viewModel,
            currentUserId = currentUserId,
            prefs = prefs,
            prefsRepository = prefsRepository,
            deepLinkFlow = deepLinkFlow,
            onConsumeDeepLink = onConsumeDeepLink,
            onSetLanguage = onSetLanguage,
            onReturnToAdminApp = { previewStudentMode = false }
        )
        return
    }

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val caps = UniCoreRbac.capabilitiesFor(userRole)
    val isAr = prefs.language == AppLanguage.ARABIC

    var selectedRoute by remember { mutableStateOf(AdminAppRoute.GOVERNANCE) }
    var contentSection by remember { mutableStateOf(AdminContentSection.COURSES) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }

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
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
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

    fun navigateByRoute(route: String?) {
        when (route?.trim()?.uppercase()) {
            "COURSES" -> {
                contentSection = AdminContentSection.COURSES
                selectedRoute = AdminAppRoute.CONTENT
            }
            "DUE" -> {
                contentSection = AdminContentSection.ASSIGNMENTS
                selectedRoute = AdminAppRoute.CONTENT
            }
            "QUIZ", "CHALLENGES" -> {
                contentSection = AdminContentSection.QUIZZES_AND_CHALLENGES
                selectedRoute = AdminAppRoute.CONTENT
            }
            "CAMPUS", "LECTURES" -> selectedRoute = AdminAppRoute.SCHEDULES
            "CHAT" -> selectedRoute = AdminAppRoute.CHAT_MODERATOR
            "STUDENTS" -> selectedRoute = AdminAppRoute.DIRECTORY
            "ACCOUNT" -> selectedRoute = AdminAppRoute.GOVERNANCE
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

    LaunchedEffect(selectedRoute, contentSection) {
        viewModel.updateActiveTab(selectedRoute.coreTabKey(contentSection))
    }

    if (selectedRoute != AdminAppRoute.GOVERNANCE) {
        BackHandler { selectedRoute = AdminAppRoute.GOVERNANCE }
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
        else -> strings.roleAdmin
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    val avatarInitials = remember(userProfile?.displayName) {
                        val words = (userProfile?.displayName ?: "A").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                        when {
                            words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
                            words.isNotEmpty() -> words[0].take(2).uppercase()
                            else -> "AD"
                        }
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
                                        .clickable { selectedRoute = AdminAppRoute.GOVERNANCE },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = avatarInitials,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = AmberSpark
                                    )
                                }
                                UniCoreBrandEmblem(size = 26.dp, showOuterHalo = false)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isAr) "إدارة UniCore" else "UniCore Admin",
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
                                    remember(currentUserId) {
                                        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
                                    }?.takeIf { it.isNotBlank() }?.let { email ->
                                        Text(
                                            text = email,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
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
                                            AdminAppRoute.entries.forEach { route ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = route.label(prefs.language),
                                                            fontWeight = if (selectedRoute == route) FontWeight.Bold else FontWeight.Medium
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = route.icon,
                                                            contentDescription = null,
                                                            tint = if (selectedRoute == route) AmberSpark else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    },
                                                    onClick = {
                                                        showTopMenu = false
                                                        selectedRoute = route
                                                    }
                                                )
                                            }
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = if (isAr) "معاينة تطبيق الطلاب" else "Preview Student App",
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.PhoneAndroid,
                                                        contentDescription = null,
                                                        tint = AmberSpark
                                                    )
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    previewStudentMode = true
                                                },
                                                modifier = Modifier.testTag("admin_switch_to_student_preview")
                                            )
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
                                            if (caps.canRunSecurityDiagnostics) {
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

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = GoldGlow.copy(alpha = 0.14f)
                            )
                        }
                    }
                },
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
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
                                AdminAppRoute.compactBottomTabs.forEach { route ->
                                    val label = route.label(prefs.language)
                                    val isSelected = selectedRoute == route
                                    NavigationBarItem(
                                        selected = isSelected,
                                        onClick = { selectedRoute = route },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = OrangeFlame,
                                            selectedTextColor = OrangeFlame,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            indicatorColor = GoldGlow.copy(alpha = 0.16f)
                                        ),
                                        icon = {
                                            Icon(
                                                imageVector = route.icon,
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
                                        modifier = Modifier.testTag(route.testTag)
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
                            AdminAppRoute.entries.forEach { route ->
                                val label = route.label(prefs.language)
                                NavigationRailItem(
                                    selected = selectedRoute == route,
                                    onClick = { selectedRoute = route },
                                    icon = {
                                        Icon(
                                            imageVector = route.icon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag(route.testTag)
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
                            when (selectedRoute) {
                                AdminAppRoute.GOVERNANCE -> SecurityConsoleScreen(
                                    currentUserId = currentUserId,
                                    userRole = userRole,
                                    userProfile = userProfile,
                                    systemSettings = systemSettings,
                                    quotaSnapshot = quotaSnapshot,
                                    currentLanguage = prefs.language,
                                    currentThemeMode = prefs.themeMode,
                                    systemNotificationsEnabled = prefs.systemNotificationsEnabled,
                                    notificationSoundEnabled = prefs.notificationSoundEnabled,
                                    lectureRemindersEnabled = prefs.lectureRemindersEnabled,
                                    liveAlertsEnabled = prefs.liveAlertsEnabled,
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
                                    onOpenPlacementEditor = {},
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

                                AdminAppRoute.SCHEDULES -> CampusHubScreen(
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
                                    onOpenStudentQrScanner = {},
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
                                    initialSubTab = CampusSubTab.SCHEDULE
                                )

                                AdminAppRoute.CONTENT -> Column(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = contentSection == AdminContentSection.COURSES,
                                            onClick = { contentSection = AdminContentSection.COURSES },
                                            label = { Text(strings.navCourses, maxLines = 1) },
                                            modifier = Modifier.testTag("admin_content_courses_chip")
                                        )
                                        FilterChip(
                                            selected = contentSection == AdminContentSection.ASSIGNMENTS,
                                            onClick = { contentSection = AdminContentSection.ASSIGNMENTS },
                                            label = { Text(strings.navDue, maxLines = 1) },
                                            modifier = Modifier.testTag("admin_content_assignments_chip")
                                        )
                                        FilterChip(
                                            selected = contentSection == AdminContentSection.QUIZZES_AND_CHALLENGES,
                                            onClick = { contentSection = AdminContentSection.QUIZZES_AND_CHALLENGES },
                                            label = { Text(strings.navChallenges, maxLines = 1) },
                                            modifier = Modifier.testTag("admin_content_quizzes_chip")
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        when (contentSection) {
                                            AdminContentSection.COURSES -> CoursesScreen(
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

                                            AdminContentSection.ASSIGNMENTS -> MyDueAssignmentsScreen(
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

                                            AdminContentSection.QUIZZES_AND_CHALLENGES -> ChallengesScreen(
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
                                                onFetchAnswerKey = viewModel::fetchQuizAnswerKeyForReview
                                            )
                                        }
                                    }
                                }

                                AdminAppRoute.DIRECTORY -> StudentsDirectoryScreen(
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

                                AdminAppRoute.CHAT_MODERATOR -> StudyChatScreen(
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
                            }
                        }
                    }
                }
            }
        }

        if (caps.canRunSecurityDiagnostics &&
            quotaTelemetry.testModeEnabled &&
            activeLiveLecture == null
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

    if (caps.canRunSecurityDiagnostics && showDiagnosticsDialog) {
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
