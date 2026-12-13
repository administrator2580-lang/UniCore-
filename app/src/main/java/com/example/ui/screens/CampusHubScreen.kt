package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicSection
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.ChallengeQuestion
import com.example.data.model.Course
import com.example.data.model.FunTriviaEngine
import com.example.data.model.InstructionNotice
import com.example.data.model.InstructionPriority
import com.example.data.model.Lecture
import com.example.data.model.LectureStatus
import com.example.data.model.ScheduleItem
import com.example.data.model.ScheduleItemType
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.formatAssignmentCountdown
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferences
import com.example.security.InputValidator
import com.example.ui.components.LivePulsePill
import com.example.ui.components.SuperAdminQuickTimetableDialog
import com.example.ui.components.cohortWeeklyTimetableItems
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.SleekDarkCard
import com.example.ui.viewmodel.PomodoroUiState
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.UniCoreViewModel
import com.example.util.XlsxHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

enum class CampusSubTab { SCHEDULE, LECTURES, INSTRUCTIONS, TUTORIAL, FUN }

@Composable
fun CampusHubScreen(
    currentUserId: String,
    userRole: UserRole,
    userProfile: UserProfile?,
    systemSettings: SystemSettings,
    departmentsState: UiState<List<AcademicDepartment>>,
    academicSectionsState: UiState<List<AcademicSection>> = UiState.Success(emptyList()),
    coursesState: UiState<List<Course>>,
    scheduleItemsState: UiState<List<ScheduleItem>>,
    assignmentsState: UiState<List<AssignmentItem>>,
    lecturesState: UiState<List<Lecture>>,
    instructionsState: UiState<List<InstructionNotice>>,
    attendanceSessionsState: UiState<List<AttendanceSession>> = UiState.Success(emptyList()),
    allAttendanceRecordsState: UiState<List<AttendanceRecord>> = UiState.Success(emptyList()),
    challengeQuestionsState: UiState<List<ChallengeQuestion>> = UiState.Success(emptyList()),
    onToggleAssignmentCompleted: (String) -> Unit,
    onCreateScheduleItem: (
        title: String,
        itemType: ScheduleItemType,
        dayOfWeek: Int,
        startTimeText: String,
        endTimeText: String,
        locationOrMode: String,
        instructorName: String?,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        courseId: String?,
        videoUrl: String?
    ) -> Unit,
    onDeleteScheduleItem: (String) -> Unit,
    onImportScheduleUri: (Uri) -> Unit = {},
    onSyncScheduleUrl: (String?) -> Unit = {},
    onDownloadScheduleTemplate: () -> Unit = {},
    onCreateLecture: (
        title: String,
        courseName: String,
        courseId: String?,
        departmentId: String?,
        departmentName: String?,
        year: String?,
        section: String?,
        scheduledAtMillis: Long,
        durationMinutes: Int,
        goLiveNow: Boolean
    ) -> Unit,
    onUpdateLectureStatus: (Lecture, LectureStatus) -> Unit,
    onRegenerateLectureRoom: (Lecture) -> Unit = {},
    onJoinLecture: (Lecture) -> Unit,
    onDeleteLecture: (String) -> Unit,
    onStartAttendanceSession: (
        courseId: String?,
        courseName: String,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        lectureId: String?,
        scheduleItemId: String?
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onOpenAttendanceSession: (String) -> Unit = {},
    onDeleteAttendanceSession: (String) -> Unit = {},
    onOpenStudentQrScanner: () -> Unit = {},
    onCreateInstruction: (
        title: String,
        body: String,
        priority: InstructionPriority,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?
    ) -> Unit,
    onDeleteInstruction: (String) -> Unit,
    funPrefs: UserPreferences = UserPreferences(),
    pomodoroState: PomodoroUiState = PomodoroUiState(),
    onTogglePomodoroRun: () -> Unit = {},
    onResetPomodoro: () -> Unit = {},
    onSwitchPomodoroPhase: (Boolean) -> Unit = {},
    onStartOrSyncFunRound: (Long, List<String>, Boolean) -> Unit = { _, _, _ -> },
    onRecordFunAnswer: (Long, String, Boolean, Int, Int, Int) -> Unit = { _, _, _, _, _, _ -> },
    scheduleTimetableState: UniCoreViewModel.ScheduleTimetableUiState = UniCoreViewModel.ScheduleTimetableUiState(),
    onRefreshTimetable: () -> Unit = {},
    onPublishOfficialTimetable: () -> Unit = {},
    onPublishTimetableRaw: (String, String, String?, String?, String, String, String, String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onPublishTimetableUri: (Uri, String, String?, String?, String, String, String, String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onPublishTimetableUrl: (String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteTimetable: (String) -> Unit = {},
    onSendUrgentAlert: (
        title: String,
        body: String,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        urgentType: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    initialSubTab: CampusSubTab = CampusSubTab.SCHEDULE
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
    val academicSections = (academicSectionsState as? UiState.Success)?.data.orEmpty()
    val rawCourses = (coursesState as? UiState.Success)?.data.orEmpty()
    val scopedCourses = remember(rawCourses, userRole, userProfile) {
        if (userRole == UserRole.DOCTOR) {
            rawCourses.filter { c ->
                AcademicScopeFilter.canManageAcademicItem(userProfile, userRole, c.id, c.departmentId, c.academicYear)
            }
        } else {
            rawCourses
        }
    }
    val scopedDepartments = remember(departments, userRole, userProfile) {
        if (userRole != UserRole.DOCTOR) departments
        else {
            val assignedDepts = userProfile?.assignedDepartmentIds.orEmpty().toSet()
            val assignedYears = userProfile?.assignedYears.orEmpty()
            departments
                .filter { assignedDepts.isEmpty() || it.id in assignedDepts }
                .map { dept ->
                    if (assignedYears.isEmpty()) dept
                    else dept.copy(years = dept.years.filter { yr -> assignedYears.any { it.equals(yr, ignoreCase = true) } })
                }
        }
    }
    val canManage = userRole != UserRole.STUDENT

    var selectedSubTab by remember { mutableStateOf(initialSubTab) }
    LaunchedEffect(initialSubTab) {
        selectedSubTab = initialSubTab
    }
    var showCreateSchedule by remember { mutableStateOf(false) }
    var showImportSchedule by remember { mutableStateOf(false) }
    var showCreateLecture by remember { mutableStateOf(false) }
    var showCreateInstruction by remember { mutableStateOf(false) }
    var showStartQrDialog by remember { mutableStateOf(false) }
    var showQuickTimetableDialog by remember { mutableStateOf(false) }
    var showUrgentAlertDialog by remember { mutableStateOf(false) }
    var urgentAlertDefaultReason by remember { mutableStateOf("TIME_CHANGE") }
    var selectedTimetableBundleId by remember { mutableStateOf<String?>(null) }

    val openHttps: (String) -> Unit = { rawUrl ->
        val valid = InputValidator.validateOptionalHttpsUrl(rawUrl)
        if (valid is InputValidator.ValidationResult.Valid && valid.value != null) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(valid.value)))
            }.onFailure {
                Toast.makeText(context, "No viewer app found.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Sub-Tab Pill Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedSubTab == CampusSubTab.SCHEDULE,
                onClick = { selectedSubTab = CampusSubTab.SCHEDULE },
                leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(strings.campusScheduleTab) },
                modifier = Modifier.testTag("campus_tab_schedule")
            )
            FilterChip(
                selected = selectedSubTab == CampusSubTab.LECTURES,
                onClick = { selectedSubTab = CampusSubTab.LECTURES },
                leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(strings.campusLecturesTab) },
                modifier = Modifier.testTag("campus_tab_lectures")
            )
            FilterChip(
                selected = selectedSubTab == CampusSubTab.INSTRUCTIONS,
                onClick = { selectedSubTab = CampusSubTab.INSTRUCTIONS },
                leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(strings.campusInstructionsTab) },
                modifier = Modifier.testTag("campus_tab_instructions")
            )
            FilterChip(
                selected = selectedSubTab == CampusSubTab.TUTORIAL,
                onClick = { selectedSubTab = CampusSubTab.TUTORIAL },
                leadingIcon = { Icon(Icons.Default.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(strings.campusTutorialTab) },
                modifier = Modifier.testTag("campus_tab_tutorial")
            )
            FilterChip(
                selected = selectedSubTab == CampusSubTab.FUN,
                onClick = { selectedSubTab = CampusSubTab.FUN },
                leadingIcon = { Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(strings.campusFunTab) },
                modifier = Modifier.testTag("campus_tab_fun")
            )
        }

        when (selectedSubTab) {
            CampusSubTab.SCHEDULE -> ScheduleSectionView(
                canManage = canManage,
                userRole = userRole,
                userProfile = userProfile,
                systemSettings = systemSettings,
                scheduleState = scheduleItemsState,
                assignmentsState = assignmentsState,
                onToggleAssignmentCompleted = onToggleAssignmentCompleted,
                onAddSlot = { showCreateSchedule = true },
                onOpenImport = { showImportSchedule = true },
                onSyncFromUrl = {
                    val savedUrl = systemSettings.scheduleImportUrl?.trim().orEmpty()
                    if (savedUrl.isNotBlank()) {
                        onSyncScheduleUrl(savedUrl)
                    } else {
                        showImportSchedule = true
                    }
                },
                onDeleteSlot = onDeleteScheduleItem,
                onStartSlotAttendance = { slot ->
                    onStartAttendanceSession(
                        slot.courseId,
                        slot.title,
                        slot.departmentId,
                        slot.departmentName,
                        slot.academicYear,
                        slot.sectionName,
                        null,
                        slot.id
                    )
                },
                onOpenVideo = openHttps,
                onOpenUrgentAlert = {
                    urgentAlertDefaultReason = "TIME_CHANGE"
                    showUrgentAlertDialog = true
                }
            )
            CampusSubTab.LECTURES -> LiveLecturesSectionView(
                currentUserId = currentUserId,
                canManage = canManage,
                userRole = userRole,
                userProfile = userProfile,
                lecturesState = lecturesState,
                attendanceSessionsState = attendanceSessionsState,
                allAttendanceRecordsState = allAttendanceRecordsState,
                onAddLecture = { showCreateLecture = true },
                onStartQuickAttendance = { showStartQrDialog = true },
                onStartLectureAttendance = { lec ->
                    onStartAttendanceSession(
                        lec.courseId,
                        lec.courseName.ifBlank { lec.title },
                        lec.departmentId,
                        lec.departmentName,
                        lec.effectiveYear,
                        lec.effectiveSection,
                        lec.id,
                        null
                    )
                },
                onOpenAttendanceSession = onOpenAttendanceSession,
                onDeleteAttendanceSession = onDeleteAttendanceSession,
                onOpenStudentQrScanner = onOpenStudentQrScanner,
                onUpdateStatus = onUpdateLectureStatus,
                onRestartRoom = onRegenerateLectureRoom,
                onJoinLecture = onJoinLecture,
                onDeleteLecture = onDeleteLecture,
                scheduleTimetableState = scheduleTimetableState,
                selectedTimetableBundleId = selectedTimetableBundleId,
                onSelectTimetableBundleId = { selectedTimetableBundleId = it },
                onRefreshTimetable = onRefreshTimetable,
                onOpenQuickTimetableImport = { showQuickTimetableDialog = true },
                onStartTimetableSlotQr = { slot, bundle ->
                    onStartAttendanceSession(
                        null,
                        slot.subject,
                        bundle.departmentId,
                        slot.departmentName.ifBlank { bundle.departmentName },
                        slot.academicYear.ifBlank { bundle.academicYear },
                        slot.sectionScope,
                        null,
                        null
                    )
                },
                onOpenUrgentAlert = {
                    urgentAlertDefaultReason = "LIVE_STARTED"
                    showUrgentAlertDialog = true
                }
            )
            CampusSubTab.INSTRUCTIONS -> InstructionsSectionView(
                canManage = canManage,
                userRole = userRole,
                userProfile = userProfile,
                instructionsState = instructionsState,
                onAddNotice = { showCreateInstruction = true },
                onDeleteNotice = onDeleteInstruction
            )
            CampusSubTab.TUTORIAL -> TutorialSectionView(
                settings = systemSettings,
                onWatchVideo = openHttps
            )
            CampusSubTab.FUN -> ForFunSectionView(
                funPrefs = funPrefs,
                pomodoroState = pomodoroState,
                onTogglePomodoroRun = onTogglePomodoroRun,
                onResetPomodoro = onResetPomodoro,
                onSwitchPomodoroPhase = onSwitchPomodoroPhase,
                onStartOrSyncFunRound = onStartOrSyncFunRound,
                onRecordFunAnswer = onRecordFunAnswer,
                courses = rawCourses,
                challengeQuestions = (challengeQuestionsState as? UiState.Success)?.data.orEmpty(),
                userProfile = userProfile,
                userRole = userRole,
                showInlinePomodoro = true
            )
        }
    }

    if (showCreateSchedule) {
        CreateScheduleDialog(
            departments = scopedDepartments,
            academicSections = academicSections,
            onDismiss = { showCreateSchedule = false },
            onConfirm = { title, type, day, start, end, loc, inst, dept, year, sec, video ->
                onCreateScheduleItem(
                    title, type, day, start, end, loc, inst,
                    dept?.id, dept?.name, year, sec, null, video
                )
                showCreateSchedule = false
            }
        )
    }

    if (showCreateLecture) {
        CreateLectureDialog(
            courses = scopedCourses,
            departments = scopedDepartments,
            academicSections = academicSections,
            onDismiss = { showCreateLecture = false },
            onConfirm = { title, courseName, courseId, scheduledMs, durMins, dept, year, sectionsList, goLiveNow ->
                if (sectionsList.size > 1) {
                    sectionsList.forEach { sec ->
                        onCreateLecture(
                            "$title — $sec",
                            courseName,
                            courseId,
                            dept?.id,
                            dept?.name,
                            year,
                            sec,
                            scheduledMs,
                            durMins,
                            goLiveNow
                        )
                    }
                } else {
                    onCreateLecture(
                        title,
                        courseName,
                        courseId,
                        dept?.id,
                        dept?.name,
                        year,
                        sectionsList.firstOrNull(),
                        scheduledMs,
                        durMins,
                        goLiveNow
                    )
                }
                showCreateLecture = false
            }
        )
    }

    if (showImportSchedule) {
        ImportScheduleDialog(
            initialUrl = systemSettings.scheduleImportUrl.orEmpty(),
            onDismiss = { showImportSchedule = false },
            onPickFile = { uri ->
                onImportScheduleUri(uri)
                showImportSchedule = false
            },
            onSyncUrl = { url ->
                onSyncScheduleUrl(url)
                showImportSchedule = false
            },
            onDownloadTemplate = onDownloadScheduleTemplate
        )
    }

    if (showStartQrDialog) {
        StartAttendanceSessionDialog(
            courses = scopedCourses,
            departments = scopedDepartments,
            academicSections = academicSections,
            onDismiss = { showStartQrDialog = false },
            onConfirm = { courseId, courseName, dept, year, section ->
                onStartAttendanceSession(
                    courseId,
                    courseName,
                    dept?.id,
                    dept?.name,
                    year,
                    section,
                    null,
                    null
                )
                showStartQrDialog = false
            }
        )
    }

    if (showCreateInstruction) {
        CreateInstructionDialog(
            departments = scopedDepartments,
            onDismiss = { showCreateInstruction = false },
            onConfirm = { title, body, priority, dept, year, sec ->
                onCreateInstruction(
                    title, body, priority, dept?.id, dept?.name, year, sec
                )
                showCreateInstruction = false
            }
        )
    }

    val timetableCaps = com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(userRole)
    if (showQuickTimetableDialog && timetableCaps.canManageTimetable) {
        val activeBundle = scheduleTimetableState.bundles.firstOrNull { it.id == selectedTimetableBundleId }
            ?: scheduleTimetableState.bundles.firstOrNull()
        SuperAdminQuickTimetableDialog(
            activeBundle = activeBundle,
            initialSheetUrl = systemSettings.scheduleImportUrl.orEmpty(),
            onDismiss = { showQuickTimetableDialog = false },
            onPublishOfficial2026 = onPublishOfficialTimetable,
            onPublishRaw = onPublishTimetableRaw,
            onImportFileUri = onPublishTimetableUri,
            onSyncUrl = onPublishTimetableUrl,
            onDeleteTimetable = onDeleteTimetable,
            canDeleteTimetable = timetableCaps.canDeleteTimetable
        )
    }

    if (showUrgentAlertDialog && canManage) {
        SendUrgentAlertDialog(
            userRole = userRole,
            userProfile = userProfile,
            departments = scopedDepartments,
            academicSections = academicSections,
            initialUrgentType = urgentAlertDefaultReason,
            onDismiss = { showUrgentAlertDialog = false },
            onConfirm = { title, body, dept, year, section, urgentType ->
                onSendUrgentAlert(
                    title,
                    body,
                    dept?.id,
                    dept?.name,
                    year ?: "ALL",
                    section,
                    urgentType
                )
                showUrgentAlertDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleSectionView(
    canManage: Boolean,
    userRole: UserRole,
    userProfile: UserProfile?,
    systemSettings: SystemSettings,
    scheduleState: UiState<List<ScheduleItem>>,
    assignmentsState: UiState<List<AssignmentItem>>,
    onToggleAssignmentCompleted: (String) -> Unit,
    onAddSlot: () -> Unit,
    onOpenImport: () -> Unit,
    onSyncFromUrl: () -> Unit,
    onDeleteSlot: (String) -> Unit,
    onStartSlotAttendance: (ScheduleItem) -> Unit,
    onOpenVideo: (String) -> Unit,
    onOpenUrgentAlert: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val isGovernanceAdmin = userRole == UserRole.ADMIN || userRole == UserRole.SUPER_ADMIN
    val dayNames = if (isArabic) {
        listOf("السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
    } else {
        listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
    }
    var selectedDay by remember { mutableStateOf<Int?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val completedIds = remember(userProfile?.completedAssignmentIds) {
        userProfile?.completedAssignmentIds?.toSet() ?: emptySet()
    }
    val scopedAssignments = remember(assignmentsState, userProfile, userRole) {
        (assignmentsState as? UiState.Success)?.data.orEmpty().filter { item ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = userProfile,
                userRole = userRole,
                itemDeptId = item.departmentId,
                itemDeptName = item.departmentName,
                itemYear = item.academicYear,
                itemSection = item.sectionName
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.scheduleTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (canManage) {
                        Button(
                            onClick = onAddSlot,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_schedule_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(strings.addScheduleAction, maxLines = 1)
                        }
                    }
                }
                if (canManage) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isGovernanceAdmin) {
                            FilledTonalButton(
                                onClick = onOpenImport,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("import_schedule_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(strings.importScheduleAction, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onSyncFromUrl,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("sync_schedule_button")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(strings.syncScheduleAction, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenUrgentAlert,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("open_urgent_alert_dialog_button")
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(strings.sendUrgentAlertAction, maxLines = 1, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedDay == null,
                    onClick = { selectedDay = null },
                    label = { Text(strings.allTypes) }
                )
                dayNames.forEachIndexed { idx, name ->
                    FilterChip(
                        selected = selectedDay == idx,
                        onClick = { selectedDay = if (selectedDay == idx) null else idx },
                        label = { Text(name) }
                    )
                }
            }
        }

        when (scheduleState) {
            is UiState.Loading -> item {
                Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item { ErrorBannerCard(scheduleState.message) }
            is UiState.Success -> {
                val filtered = scheduleState.data.filter { item ->
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile, userRole, item.departmentId, item.departmentName, item.academicYear, item.sectionName
                    ) && (selectedDay == null || item.dayOfWeek.toInt() == selectedDay)
                }
                if (filtered.isEmpty() && scopedAssignments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.CalendarToday,
                            title = strings.noScheduleTitle,
                            subtitle = strings.noScheduleSub
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { slot ->
                        val dayLabel = dayNames.getOrElse(slot.dayOfWeek.toInt()) { dayNames.first() }
                        val itemTypeEnum = ScheduleItemType.fromRaw(slot.itemType)
                        val isSection = itemTypeEnum == ScheduleItemType.SECTION
                        val typeLabel = when (itemTypeEnum) {
                            ScheduleItemType.LECTURE -> strings.scheduleTypeLecture
                            ScheduleItemType.SECTION -> strings.scheduleTypeSection
                            ScheduleItemType.ASSIGNMENT -> strings.scheduleTypeAssignment
                            ScheduleItemType.EXAM -> strings.scheduleTypeExam
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSection) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                                            Text(dayLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                        Surface(
                                            color = if (isSection) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isSection) Icons.Default.Groups else Icons.Default.School,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(typeLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        val meta = listOfNotNull(slot.departmentName, slot.academicYear, slot.sectionName)
                                            .filter { it.isNotBlank() }.joinToString(" • ")
                                        if (meta.isNotBlank()) {
                                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                                                Text(meta, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                            }
                                        }
                                    }
                                    val canDeleteSlot = AcademicScopeFilter.canManageAcademicItem(
                                        userProfile = userProfile,
                                        userRole = userRole,
                                        itemCourseId = slot.courseId,
                                        itemDeptId = slot.departmentId,
                                        itemYear = slot.academicYear
                                    )
                                    if (canDeleteSlot) {
                                        IconButton(onClick = { onDeleteSlot(slot.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = strings.deleteLabel, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Text(slot.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${slot.startTimeText} — ${slot.endTimeText} • ${slot.locationOrMode}" +
                                        if (!slot.instructorName.isNullOrBlank()) " • ${slot.instructorName}" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    slot.videoUrl?.takeIf { it.isNotBlank() }?.let { videoUrl ->
                                        FilledTonalButton(onClick = { onOpenVideo(videoUrl) }) {
                                            Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(strings.watchVideoAction)
                                        }
                                    }
                                    if (canManage) {
                                        OutlinedButton(
                                            onClick = { onStartSlotAttendance(slot) },
                                            modifier = Modifier.testTag("start_qr_schedule_${slot.id}")
                                        ) {
                                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(strings.startQrAttendanceAction)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (scopedAssignments.isNotEmpty()) {
            item(key = "schedule_assignments_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Assignment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.scheduleAssignmentsSection,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            items(scopedAssignments, key = { "sched_assign_${it.id}" }) { item ->
                val isDone = item.id in completedIds
                val isOverdue = !isDone && item.dueAtMillis > 0L && item.dueAtMillis < nowMillis
                val isDueSoon = !isDone && !isOverdue && item.dueAtMillis > nowMillis &&
                    (item.dueAtMillis - nowMillis) <= 24L * 60L * 60L * 1000L
                val dueText = remember(item.dueAtMillis) {
                    if (item.dueAtMillis > 0L) {
                        SimpleDateFormat("MMM d • hh:mm a", Locale.getDefault()).format(Date(item.dueAtMillis))
                    } else {
                        ""
                    }
                }
                val countdown = remember(item.dueAtMillis, nowMillis, isArabic, isDone) {
                    if (item.dueAtMillis > 0L && !isDone) {
                        formatAssignmentCountdown(item.dueAtMillis, nowMillis, isArabic)
                    } else {
                        ""
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_assignment_card_${item.id}"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDone) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(
                        width = if (isDueSoon || isOverdue) 1.5.dp else 1.dp,
                        color = when {
                            isOverdue -> MaterialTheme.colorScheme.error
                            isDueSoon -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                                Text(
                                    text = strings.scheduleTypeAssignment,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            item.courseTitle?.takeIf { it.isNotBlank() }?.let { courseTitle ->
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                                    Text(
                                        text = courseTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            val statusColor = when {
                                isDone -> MaterialTheme.colorScheme.secondaryContainer
                                isOverdue -> MaterialTheme.colorScheme.errorContainer
                                isDueSoon -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            val statusLabel = when {
                                isDone -> strings.completedBadge
                                isOverdue -> strings.overdueBadge
                                isDueSoon -> strings.dueSoonBadge
                                else -> strings.pendingAssignmentsFilter
                            }
                            Surface(color = statusColor, shape = MaterialTheme.shapes.small) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                        )

                        if (dueText.isNotBlank() || countdown.isNotBlank()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (dueText.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "${strings.dueInPrefix}: $dueText",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (countdown.isNotBlank()) {
                                    Surface(
                                        color = when {
                                            isOverdue -> MaterialTheme.colorScheme.errorContainer
                                            isDueSoon -> MaterialTheme.colorScheme.tertiaryContainer
                                            else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                        },
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "⏳ $countdown",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = { onToggleAssignmentCompleted(item.id) },
                            modifier = Modifier.testTag("schedule_toggle_assignment_${item.id}")
                        ) {
                            Icon(
                                imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(if (isDone) strings.markPendingAction else strings.markDoneAction)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveLecturesSectionView(
    currentUserId: String,
    canManage: Boolean,
    userRole: UserRole,
    userProfile: UserProfile?,
    lecturesState: UiState<List<Lecture>>,
    attendanceSessionsState: UiState<List<AttendanceSession>>,
    allAttendanceRecordsState: UiState<List<AttendanceRecord>>,
    onAddLecture: () -> Unit,
    onStartQuickAttendance: () -> Unit,
    onStartLectureAttendance: (Lecture) -> Unit,
    onOpenAttendanceSession: (String) -> Unit,
    onDeleteAttendanceSession: (String) -> Unit,
    onOpenStudentQrScanner: () -> Unit,
    onUpdateStatus: (Lecture, LectureStatus) -> Unit,
    onRestartRoom: (Lecture) -> Unit,
    onJoinLecture: (Lecture) -> Unit,
    onDeleteLecture: (String) -> Unit,
    scheduleTimetableState: UniCoreViewModel.ScheduleTimetableUiState = UniCoreViewModel.ScheduleTimetableUiState(),
    selectedTimetableBundleId: String? = null,
    onSelectTimetableBundleId: (String) -> Unit = {},
    onRefreshTimetable: () -> Unit = {},
    onOpenQuickTimetableImport: () -> Unit = {},
    onStartTimetableSlotQr: (com.example.data.model.TimetableSlot, com.example.data.model.ScheduleTimetable) -> Unit = { _, _ -> },
    onOpenUrgentAlert: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var timetableDayFilter by remember { mutableStateOf<Int?>(null) }
    var timetableSectionFilter by remember(userRole) {
        mutableStateOf(if (userRole == UserRole.STUDENT) "MY_ALL" else "STAFF_ALL")
    }
    val sessions = (attendanceSessionsState as? UiState.Success)?.data.orEmpty()
    val allRecords = (allAttendanceRecordsState as? UiState.Success)?.data.orEmpty()
    var deleteSessionTarget by remember { mutableStateOf<AttendanceSession?>(null) }
    val scopedSessions = remember(sessions, userProfile, userRole, currentUserId) {
        sessions.filter { sess ->
            if (userRole == UserRole.DOCTOR && sess.hostUid == currentUserId) true
            else AcademicScopeFilter.matchesStudentScope(
                userProfile = userProfile,
                userRole = userRole,
                itemDeptId = sess.departmentId,
                itemDeptName = sess.departmentName,
                itemYear = sess.academicYear,
                itemSection = sess.sectionName,
                itemCourseId = sess.courseId
            )
        }
    }

    deleteSessionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteSessionTarget = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(strings.deleteSessionConfirmTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = listOfNotNull(target.courseName, target.sectionName, target.sessionDateKey)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        fontWeight = FontWeight.Bold
                    )
                    Text(strings.deleteSessionConfirmBody)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAttendanceSession(target.id)
                        deleteSessionTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_qr_session")
                ) {
                    Text(strings.deleteSessionAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteSessionTarget = null }) {
                    Text(strings.cancelAction)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.liveLecturesTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (canManage) {
                        Button(onClick = onAddLecture, modifier = Modifier.testTag("add_lecture_button")) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(strings.createLectureAction)
                        }
                    } else {
                        Button(
                            onClick = onOpenStudentQrScanner,
                            modifier = Modifier.testTag("student_scan_qr_button")
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.scanQrAttendanceAction)
                        }
                    }
                }
                if (canManage) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onStartQuickAttendance,
                            modifier = Modifier.weight(1f).testTag("start_qr_attendance_button")
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.startQrAttendanceAction, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenUrgentAlert,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("open_urgent_live_alert_button")
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(strings.sendUrgentAlertAction, maxLines = 1, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        cohortWeeklyTimetableItems(
            userRole = userRole,
            userProfile = userProfile,
            canManage = canManage,
            timetableState = scheduleTimetableState,
            selectedBundleId = selectedTimetableBundleId,
            onSelectBundleId = onSelectTimetableBundleId,
            selectedDayFilter = timetableDayFilter,
            onSelectDayFilter = { timetableDayFilter = it },
            selectedSectionFilter = timetableSectionFilter,
            onSelectSectionFilter = { timetableSectionFilter = it },
            onRefreshTimetable = onRefreshTimetable,
            onOpenQuickImport = onOpenQuickTimetableImport,
            onStartSlotQr = onStartTimetableSlotQr
        )

        if (scopedSessions.isNotEmpty()) {
            item(key = "qr_sessions_header") {
                Text(
                    text = if (isAr) "جلسات الحضور بالباركود (${scopedSessions.size})" else "QR Attendance Sessions (${scopedSessions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(scopedSessions.take(12), key = { "qr_sess_${it.id}" }) { sess ->
                val isSessionActive = sess.status == "active"
                val liveCount = allRecords.count { it.sessionId == sess.id }.coerceAtLeast(sess.attendanceCount.toInt())
                val studentCheckedIn = allRecords.any { it.sessionId == sess.id && it.userId == currentUserId }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = if (isSessionActive) 1.5.dp else 1.dp,
                        color = if (isSessionActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(sess.courseName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = listOfNotNull(
                                    sess.sessionDateKey,
                                    sess.hostName,
                                    sess.sectionName,
                                    if (isAr) "الحضور: $liveCount" else "Count: $liveCount"
                                ).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canManage) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenAttendanceSession(sess.id) },
                                    modifier = Modifier.testTag("open_qr_session_${sess.id}")
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(if (isSessionActive) (if (isAr) "عرض QR" else "Show QR") else (if (isAr) "التقرير" else "Report"))
                                }
                                if (userRole == UserRole.SUPER_ADMIN) {
                                    IconButton(
                                        onClick = { deleteSessionTarget = sess },
                                        modifier = Modifier.testTag("delete_qr_session_${sess.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = strings.deleteSessionAction,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                color = when {
                                    studentCheckedIn -> MaterialTheme.colorScheme.secondaryContainer
                                    isSessionActive -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = when {
                                        studentCheckedIn -> strings.attendancePresent
                                        isSessionActive -> strings.attendanceActiveBadge
                                        else -> strings.attendanceEndedBadge
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        when (lecturesState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item { ErrorBannerCard(lecturesState.message) }
            is UiState.Success -> {
                val scoped = lecturesState.data
                    .filter { lec ->
                        AcademicScopeFilter.matchesStudentScope(
                            userProfile = userProfile,
                            userRole = userRole,
                            itemDeptId = lec.departmentId,
                            itemDeptName = lec.departmentName,
                            itemYear = lec.effectiveYear,
                            itemSection = lec.effectiveSection,
                            itemCourseId = lec.courseId
                        )
                    }
                    .sortedWith(
                        compareBy<Lecture> {
                            when (it.lectureStatus) {
                                LectureStatus.LIVE -> 0
                                LectureStatus.SCHEDULED -> 1
                                LectureStatus.ENDED -> 2
                            }
                        }.thenByDescending { it.scheduledAt }
                    )

                if (scoped.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Videocam,
                            title = strings.noLecturesTitle,
                            subtitle = strings.noLecturesSub
                        )
                    }
                } else {
                    items(scoped, key = { it.id }) { lecture ->
                        val status = lecture.lectureStatus
                        val isLive = status == LectureStatus.LIVE
                        val isEnded = status == LectureStatus.ENDED
                        val formattedTime = remember(lecture.scheduledAt) {
                            if (lecture.scheduledAt > 0L) {
                                SimpleDateFormat("MMM d • hh:mm a", Locale.getDefault()).format(Date(lecture.scheduledAt))
                            } else {
                                ""
                            }
                        }
                        val canControl = userRole == UserRole.SUPER_ADMIN ||
                            userRole == UserRole.ADMIN ||
                            (userRole == UserRole.DOCTOR && (lecture.doctorId == currentUserId ||
                                AcademicScopeFilter.canManageAcademicItem(
                                    userProfile = userProfile,
                                    userRole = userRole,
                                    itemCourseId = lecture.courseId,
                                    itemDeptId = lecture.departmentId,
                                    itemYear = lecture.effectiveYear
                                )))

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lecture_card_${lecture.id}"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                width = if (isLive) 1.5.dp else 1.dp,
                                color = if (isLive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isLive) {
                                        LivePulsePill(label = strings.liveNowBadge, isLive = true)
                                    } else {
                                        Surface(
                                            color = if (isEnded) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = if (isEnded) strings.endedBadge else strings.upcomingBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (canControl) {
                                        IconButton(
                                            onClick = { onDeleteLecture(lecture.id) },
                                            modifier = Modifier.testTag("delete_lecture_${lecture.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = strings.deleteLabel,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Text(lecture.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                val metaLine = listOfNotNull(
                                    lecture.courseName.takeIf { it.isNotBlank() },
                                    lecture.doctorName.takeIf { it.isNotBlank() },
                                    lecture.departmentName?.takeIf { it.isNotBlank() },
                                    lecture.effectiveYear.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) },
                                    lecture.effectiveSection.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                                ).joinToString(" • ")
                                if (metaLine.isNotBlank()) {
                                    Text(metaLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (formattedTime.isNotBlank()) {
                                    Text(
                                        text = "$formattedTime (${lecture.durationMinutes} ${strings.minutesShort})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (canControl) {
                                        if (!isLive) {
                                            FilledTonalButton(
                                                onClick = { onUpdateStatus(lecture, LectureStatus.LIVE) },
                                                modifier = Modifier.testTag("start_live_${lecture.id}")
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text(strings.startLiveAction)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { onRestartRoom(lecture) },
                                                modifier = Modifier.testTag("restart_lecture_room_${lecture.id}")
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text(strings.restartRoomAction)
                                            }
                                            OutlinedButton(
                                                onClick = { onUpdateStatus(lecture, LectureStatus.ENDED) },
                                                modifier = Modifier.testTag("end_live_${lecture.id}")
                                            ) {
                                                Text(strings.endLiveAction, color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }

                                    if (canControl) {
                                        OutlinedButton(
                                            onClick = { onStartLectureAttendance(lecture) },
                                            modifier = Modifier.testTag("start_qr_lecture_${lecture.id}")
                                        ) {
                                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(strings.startQrAttendanceAction)
                                        }
                                    }

                                    val studentCanJoin = userRole != UserRole.STUDENT || isLive
                                    Button(
                                        onClick = { onJoinLecture(lecture) },
                                        enabled = studentCanJoin,
                                        modifier = Modifier.testTag("join_lecture_${lecture.id}")
                                    ) {
                                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            when {
                                                studentCanJoin -> strings.joinLectureAction
                                                isEnded -> strings.endedBadge
                                                else -> strings.upcomingBadge
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstructionsSectionView(
    canManage: Boolean,
    userRole: UserRole,
    userProfile: UserProfile?,
    instructionsState: UiState<List<InstructionNotice>>,
    onAddNotice: () -> Unit,
    onDeleteNotice: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.instructionsTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (canManage) {
                    Button(onClick = onAddNotice, modifier = Modifier.testTag("add_instruction_button")) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(strings.addInstructionAction)
                    }
                }
            }
        }

        item(key = "pinned_student_guidelines") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pinned_student_guidelines_card"),
                colors = CardDefaults.cardColors(containerColor = SleekDarkCard),
                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = AmberSpark,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = strings.studentGuidelinesCardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AmberSpark
                        )
                    }
                    Text(
                        text = strings.studentGuidelinesBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.94f)
                    )
                }
            }
        }

        when (instructionsState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item { ErrorBannerCard(instructionsState.message) }
            is UiState.Success -> {
                val scoped = instructionsState.data.filter { notice ->
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile, userRole, notice.departmentId, notice.departmentName, notice.academicYear, notice.sectionName
                    )
                }
                if (scoped.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Campaign,
                            title = strings.noInstructionsTitle,
                            subtitle = strings.noInstructionsSub
                        )
                    }
                } else {
                    items(scoped, key = { it.id }) { notice ->
                        val priority = InstructionPriority.fromRaw(notice.priority)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = when (priority) {
                                    InstructionPriority.PINNED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    InstructionPriority.IMPORTANT -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                                    InstructionPriority.NORMAL -> MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (priority == InstructionPriority.PINNED) {
                                            Icon(Icons.Default.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        }
                                        Surface(
                                            color = when (priority) {
                                                InstructionPriority.PINNED -> MaterialTheme.colorScheme.primaryContainer
                                                InstructionPriority.IMPORTANT -> MaterialTheme.colorScheme.tertiaryContainer
                                                InstructionPriority.NORMAL -> MaterialTheme.colorScheme.secondaryContainer
                                            },
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = when (priority) {
                                                    InstructionPriority.PINNED -> strings.priorityPinned
                                                    InstructionPriority.IMPORTANT -> strings.priorityImportant
                                                    InstructionPriority.NORMAL -> strings.priorityNormal
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        val scopeMeta = listOfNotNull(notice.departmentName, notice.academicYear, notice.sectionName)
                                            .filter { it.isNotBlank() }.joinToString(" • ")
                                        if (scopeMeta.isNotBlank()) {
                                            Text(scopeMeta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    val canDeleteNotice = AcademicScopeFilter.canManageAcademicItem(
                                        userProfile = userProfile,
                                        userRole = userRole,
                                        itemDeptId = notice.departmentId,
                                        itemYear = notice.academicYear
                                    )
                                    if (canDeleteNotice) {
                                        IconButton(onClick = { onDeleteNotice(notice.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = strings.deleteLabel, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Text(notice.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(notice.body, style = MaterialTheme.typography.bodyMedium)
                                if (notice.createdByName.isNotBlank()) {
                                    Text("${strings.byInstructor} ${notice.createdByName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TutorialSectionView(
    settings: SystemSettings,
    onWatchVideo: (String) -> Unit
) {
    StudentGuidePlayer(
        settings = settings,
        onWatchVideo = onWatchVideo
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForFunSectionView(
    funPrefs: UserPreferences,
    pomodoroState: PomodoroUiState = PomodoroUiState(),
    onTogglePomodoroRun: () -> Unit = {},
    onResetPomodoro: () -> Unit = {},
    onSwitchPomodoroPhase: (Boolean) -> Unit = {},
    onStartOrSyncFunRound: (Long, List<String>, Boolean) -> Unit,
    onRecordFunAnswer: (Long, String, Boolean, Int, Int, Int) -> Unit,
    courses: List<Course> = emptyList(),
    challengeQuestions: List<ChallengeQuestion> = emptyList(),
    userProfile: UserProfile? = null,
    userRole: UserRole = UserRole.STUDENT,
    showInlinePomodoro: Boolean = true,
    onNavigateToLeaderboard: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val mins = pomodoroState.remainingSeconds.coerceAtLeast(0) / 60
    val secs = pomodoroState.remainingSeconds.coerceAtLeast(0) % 60
    val formattedClock = String.format(Locale.US, "%02d:%02d", mins, secs)

    val roundId = FunTriviaEngine.currentRoundId(nowMillis)
    val nextRefreshMillis = FunTriviaEngine.nextRefreshMillis(roundId)
    val countdownText = FunTriviaEngine.formatCountdown(nextRefreshMillis - nowMillis)
    val hasNewRoundBadge = roundId > funPrefs.funLastCompletedRoundId
    val targetCount = FunTriviaEngine.targetQuestionCount(funPrefs.funRoundsCompleted)

    val dbPoolCount = remember(challengeQuestions, courses, userProfile, userRole) {
        FunTriviaEngine.filterQuestionsForUser(challengeQuestions, courses, userProfile, userRole).size
    }
    val courseFallbackCount = remember(courses, userProfile, userRole) {
        FunTriviaEngine.buildCourseFallbackQuestions(courses, userProfile, userRole).size
    }

    val roundQuestions = remember(
        roundId,
        funPrefs.funActiveRoundId,
        funPrefs.funActiveQuestionIds,
        targetCount,
        challengeQuestions,
        courses,
        userProfile,
        userRole
    ) {
        if (funPrefs.funActiveRoundId == roundId && funPrefs.funActiveQuestionIds.isNotBlank()) {
            val resolved = funPrefs.funActiveQuestionIds
                .split(",")
                .mapNotNull {
                    FunTriviaEngine.findCurriculumQuestionById(
                        id = it.trim(),
                        roundId = roundId,
                        challengeQuestions = challengeQuestions,
                        studentCourses = courses,
                        userProfile = userProfile,
                        userRole = userRole
                    )
                }
            if (resolved.isNotEmpty()) resolved
            else FunTriviaEngine.selectCurriculumRoundQuestions(
                roundId = roundId,
                count = targetCount,
                seenQuestionIds = funPrefs.funSeenQuestionIds,
                challengeQuestions = challengeQuestions,
                studentCourses = courses,
                userProfile = userProfile,
                userRole = userRole
            ).first
        } else {
            FunTriviaEngine.selectCurriculumRoundQuestions(
                roundId = roundId,
                count = targetCount,
                seenQuestionIds = funPrefs.funSeenQuestionIds,
                challengeQuestions = challengeQuestions,
                studentCourses = courses,
                userProfile = userProfile,
                userRole = userRole
            ).first
        }
    }

    var viewingIdx by remember(roundId) {
        mutableIntStateOf(
            if (funPrefs.funActiveRoundId == roundId) {
                funPrefs.funActiveAnsweredCount.coerceIn(0, roundQuestions.size)
            } else {
                0
            }
        )
    }
    var selectedAnswer by remember(roundId) { mutableStateOf<Int?>(null) }

    LaunchedEffect(
        roundId,
        funPrefs.funActiveRoundId,
        funPrefs.funActiveAnsweredCount,
        funPrefs.funActiveQuestionIds,
        dbPoolCount,
        courseFallbackCount
    ) {
        val activeIds = funPrefs.funActiveQuestionIds.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val activeHasDb = activeIds.any { it.startsWith("cq_") }
        val activeHasCourseFallback = activeIds.any { it.startsWith("course_") }
        val needsUpgradeToCurriculum = funPrefs.funActiveRoundId == roundId &&
            funPrefs.funActiveAnsweredCount == 0 && (
                (dbPoolCount > 0 && !activeHasDb) ||
                    (dbPoolCount == 0 && courseFallbackCount > 0 && !activeHasCourseFallback)
                )

        if (funPrefs.funActiveRoundId != roundId || needsUpgradeToCurriculum) {
            val (picked, resetSeen) = FunTriviaEngine.selectCurriculumRoundQuestions(
                roundId = roundId,
                count = targetCount,
                seenQuestionIds = funPrefs.funSeenQuestionIds,
                challengeQuestions = challengeQuestions,
                studentCourses = courses,
                userProfile = userProfile,
                userRole = userRole
            )
            onStartOrSyncFunRound(roundId, picked.map { it.id }, resetSeen)
            viewingIdx = 0
            selectedAnswer = null
        }
    }

    val isRoundCompleted = viewingIdx >= roundQuestions.size &&
        (funPrefs.funActiveRoundId == roundId && funPrefs.funActiveAnsweredCount >= roundQuestions.size)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showInlinePomodoro) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(strings.pomodoroTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            if (pomodoroState.sessionsCompleted > 0) {
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                                    Text(
                                        text = if (isAr) "${pomodoroState.sessionsCompleted} جلسة" else "${pomodoroState.sessionsCompleted} done",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = pomodoroState.isFocusPhase,
                                onClick = { onSwitchPomodoroPhase(true) },
                                label = { Text("${strings.pomodoroFocusPhase} (${pomodoroState.focusMinutes} ${strings.minutesShort})") }
                            )
                            FilterChip(
                                selected = !pomodoroState.isFocusPhase,
                                onClick = { onSwitchPomodoroPhase(false) },
                                label = { Text("${strings.pomodoroBreakPhase} (${pomodoroState.breakMinutes} ${strings.minutesShort})") }
                            )
                        }

                        Text(
                            text = formattedClock,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onTogglePomodoroRun,
                                modifier = Modifier.testTag("pomodoro_toggle_button")
                            ) {
                                Icon(if (pomodoroState.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(if (pomodoroState.isRunning) strings.pomodoroPause else strings.pomodoroStart)
                            }
                            OutlinedButton(onClick = onResetPomodoro) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(strings.pomodoroReset)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fun_trivia_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.24f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.triviaTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (isAr) "أسئلة المنهج • تتجدد كل 12 ساعة ($countdownText)"
                                else "Curriculum Quiz • Refreshes every 12h ($countdownText)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hasNewRoundBadge) {
                            Surface(
                                color = GoldGlow.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.4f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.testTag("fun_new_round_badge")
                            ) {
                                Text(
                                    text = if (isAr) "جولة جديدة" else "New Round",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberSpark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Crisp 1-row stats strip (XP, Streak, Rounds)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = GoldGlow.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.3f)),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "${funPrefs.funXp} XP",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = AmberSpark,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (isAr) "سلسلة: ${funPrefs.funStreak} 🔥" else "Streak: ${funPrefs.funStreak} 🔥",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (isAr) "جولات: ${funPrefs.funRoundsCompleted}" else "Rounds: ${funPrefs.funRoundsCompleted}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (isRoundCompleted) {
                        Surface(
                            color = GoldGlow.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f)),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isAr) "أحسنت! اكتملت جولة الـ 12 ساعة الحالية" else "Round Complete!",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberSpark
                                )
                                Text(
                                    text = if (isAr) {
                                        "نتيجتك: ${funPrefs.funActiveCorrectCount} / ${roundQuestions.size} • التحديث القادم خلال $countdownText"
                                    } else {
                                        "Score: ${funPrefs.funActiveCorrectCount} / ${roundQuestions.size} • Next round in $countdownText"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (onNavigateToLeaderboard != null) {
                                    FilledTonalButton(
                                        onClick = onNavigateToLeaderboard,
                                        modifier = Modifier.testTag("fun_view_leaderboard_button")
                                    ) {
                                        Text(strings.viewLeaderboardAction)
                                    }
                                }
                            }
                        }
                    } else if (roundQuestions.isNotEmpty()) {
                        val safeIdx = viewingIdx.coerceIn(0, roundQuestions.lastIndex)
                        val currentQ = roundQuestions[safeIdx]
                        val correctInRound = if (funPrefs.funActiveRoundId == roundId) funPrefs.funActiveCorrectCount else 0
                        val courseDisplay = if (isAr) currentQ.categoryAr else currentQ.categoryEn

                        Text(
                            text = if (isAr) {
                                "سؤال ${safeIdx + 1} من ${roundQuestions.size} • $courseDisplay"
                            } else {
                                "Question ${safeIdx + 1} of ${roundQuestions.size} • $courseDisplay"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = AmberSpark,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("fun_question_header")
                        )

                        Text(
                            text = if (isAr) currentQ.qAr else currentQ.qEn,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )

                        val opts = if (isAr) currentQ.optionsAr else currentQ.optionsEn
                        opts.forEachIndexed { idx, optLabel ->
                            val picked = selectedAnswer == idx
                            val isCorrectOption = idx == currentQ.correctIdx
                            val optionBorderColor = when {
                                selectedAnswer != null && isCorrectOption -> MaterialTheme.colorScheme.secondary
                                picked && !isCorrectOption -> MaterialTheme.colorScheme.error
                                else -> GoldGlow.copy(alpha = 0.28f)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (selectedAnswer == null) {
                                        selectedAnswer = idx
                                        val right = idx == currentQ.correctIdx
                                        onRecordFunAnswer(
                                            roundId,
                                            currentQ.id,
                                            right,
                                            roundQuestions.size,
                                            safeIdx + 1,
                                            correctInRound + if (right) 1 else 0
                                        )
                                    }
                                },
                                border = BorderStroke(1.dp, optionBorderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("trivia_option_$idx")
                            ) {
                                Text(
                                    text = when {
                                        selectedAnswer != null && isCorrectOption -> "✓ $optLabel"
                                        picked && !isCorrectOption -> "✗ $optLabel"
                                        else -> optLabel
                                    },
                                    color = when {
                                        selectedAnswer != null && isCorrectOption -> MaterialTheme.colorScheme.secondary
                                        picked && !isCorrectOption -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (selectedAnswer != null) {
                            val explanationText = FunTriviaEngine.defaultExplanation(currentQ, isAr)
                            Surface(
                                color = GoldGlow.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f)),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("trivia_explanation_box")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = strings.questionExplanationLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = AmberSpark
                                    )
                                    Text(
                                        text = explanationText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    viewingIdx = safeIdx + 1
                                    selectedAnswer = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("trivia_next_question_button")
                            ) {
                                Text(
                                    if (safeIdx + 1 >= roundQuestions.size) {
                                        if (isAr) "إنهاء الجولة" else "Finish Round"
                                    } else {
                                        strings.triviaNextQuestion
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateScheduleDialog(
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        type: ScheduleItemType,
        dayOfWeek: Int,
        start: String,
        end: String,
        location: String,
        instructor: String?,
        dept: AcademicDepartment?,
        year: String?,
        section: String?,
        videoUrl: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val dayNames = if (strings.language == AppLanguage.ARABIC) {
        listOf("السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
    } else {
        listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
    }
    var title by remember { mutableStateOf("") }
    var itemType by remember { mutableStateOf(ScheduleItemType.LECTURE) }
    var dayOfWeek by remember { mutableIntStateOf(0) }
    var startTime by remember { mutableStateOf("09:00 AM") }
    var endTime by remember { mutableStateOf("11:00 AM") }
    var location by remember { mutableStateOf("") }
    var instructor by remember { mutableStateOf("") }
    var chosenDeptId by remember { mutableStateOf<String?>(null) }
    var chosenYear by remember { mutableStateOf<String?>(null) }
    var sectionName by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf("") }
    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }
    val quickSections = remember(academicSections, chosenDeptId, chosenYear) {
        academicSections
            .filter { sec ->
                val d = sec.departmentId.isNullOrBlank() || chosenDeptId.isNullOrBlank() || sec.departmentId == chosenDeptId
                val y = sec.academicYear.isNullOrBlank() || sec.academicYear.equals("ALL", true) || chosenYear.isNullOrBlank() || sec.academicYear.equals(chosenYear, true)
                d && y
            }
            .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4") }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addScheduleAction) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.courseTitleLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScheduleItemType.entries.forEach { t ->
                        val typeLbl = when (t) {
                            ScheduleItemType.LECTURE -> strings.scheduleTypeLecture
                            ScheduleItemType.SECTION -> strings.scheduleTypeSection
                            ScheduleItemType.ASSIGNMENT -> strings.scheduleTypeAssignment
                            ScheduleItemType.EXAM -> strings.scheduleTypeExam
                        }
                        FilterChip(selected = itemType == t, onClick = { itemType = t }, label = { Text(typeLbl) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayNames.forEachIndexed { idx, label ->
                        FilterChip(selected = dayOfWeek == idx, onClick = { dayOfWeek = idx }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startTime, onValueChange = { startTime = it }, label = { Text(strings.startTimeLabel) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endTime, onValueChange = { endTime = it }, label = { Text(strings.endTimeLabel) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text(strings.locationHallLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = instructor, onValueChange = { instructor = it }, label = { Text(strings.byInstructor) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { chosenDeptId = it?.id; chosenYear = null },
                    onSelectYear = { chosenYear = it }
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = sectionName.isBlank(),
                        onClick = { sectionName = "" },
                        label = { Text(strings.allSectionsOption) }
                    )
                    quickSections.forEach { sec ->
                        FilterChip(
                            selected = sectionName == sec,
                            onClick = { sectionName = sec },
                            label = { Text(sec) }
                        )
                    }
                }
                OutlinedTextField(value = sectionName, onValueChange = { sectionName = it }, label = { Text(strings.sectionLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text(strings.videoUrlLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title, itemType, dayOfWeek, startTime, endTime,
                        location.ifBlank { "Online" }, instructor.ifBlank { null },
                        chosenDept, chosenYear, sectionName.trim().ifBlank { null },
                        videoUrl.trim().ifBlank { null }
                    )
                },
                enabled = title.trim().length >= 2
            ) {
                Text(strings.publishAction)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancelAction) } }
    )
}

@Composable
private fun CreateLectureDialog(
    courses: List<Course>,
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        courseName: String,
        courseId: String?,
        scheduledMs: Long,
        durationMins: Int,
        dept: AcademicDepartment?,
        year: String?,
        sections: List<String>,
        goLiveNow: Boolean
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    val initialCourse = courses.firstOrNull()
    var title by remember { mutableStateOf("") }
    var courseName by remember { mutableStateOf(initialCourse?.title.orEmpty()) }
    var selectedCourseId by remember { mutableStateOf(initialCourse?.id) }
    var startOffsetHours by remember { mutableStateOf("0") }
    var durationMins by remember { mutableStateOf("60") }
    var goLiveNow by remember { mutableStateOf(true) }
    var chosenDeptId by remember { mutableStateOf(initialCourse?.departmentId) }
    var chosenYear by remember {
        mutableStateOf(initialCourse?.academicYear?.takeUnless { it.equals("ALL", ignoreCase = true) })
    }
    var sectionName by remember { mutableStateOf(initialCourse?.sectionName.orEmpty()) }
    var createSeparateRoomPerSection by remember { mutableStateOf(false) }
    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }
    val quickSections = remember(academicSections, chosenDeptId, chosenYear) {
        academicSections
            .filter { sec ->
                val d = sec.departmentId.isNullOrBlank() || chosenDeptId.isNullOrBlank() || sec.departmentId == chosenDeptId
                val y = sec.academicYear.isNullOrBlank() || sec.academicYear.equals("ALL", true) || chosenYear.isNullOrBlank() || sec.academicYear.equals(chosenYear, true)
                d && y
            }
            .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4") }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createLectureAction) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (courses.isNotEmpty()) {
                    Text(strings.selectCourseLabel, style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        courses.take(12).forEach { c ->
                            FilterChip(
                                selected = selectedCourseId == c.id,
                                onClick = {
                                    selectedCourseId = c.id
                                    courseName = c.title
                                    chosenDeptId = c.departmentId
                                    chosenYear = c.academicYear?.takeUnless { it.equals("ALL", ignoreCase = true) }
                                    sectionName = c.sectionName.orEmpty()
                                },
                                label = { Text(c.title) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    label = { Text(strings.lectureCourseNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("lecture_course_input")
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.courseTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("lecture_title_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.startLiveImmediatelyLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = goLiveNow, onCheckedChange = { goLiveNow = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!goLiveNow) {
                        OutlinedTextField(
                            value = startOffsetHours,
                            onValueChange = { startOffsetHours = it.filter(Char::isDigit).take(3) },
                            label = { Text(strings.dueHoursFromNowLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = durationMins,
                        onValueChange = { durationMins = it.filter(Char::isDigit).take(3) },
                        label = { Text(strings.durationLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { chosenDeptId = it?.id; chosenYear = null },
                    onSelectYear = { chosenYear = it }
                )
                if (quickSections.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAr) "إنشاء غرفة مستقلة لكل سكشن (${quickSections.size})" else "Separate room per section (${quickSections.size})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = createSeparateRoomPerSection,
                            onCheckedChange = { createSeparateRoomPerSection = it },
                            modifier = Modifier.testTag("lecture_per_section_rooms_switch")
                        )
                    }
                }
                if (!createSeparateRoomPerSection) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = sectionName.isBlank(),
                            onClick = { sectionName = "" },
                            label = { Text(strings.allSectionsOption) }
                        )
                        quickSections.forEach { sec ->
                            FilterChip(
                                selected = sectionName == sec,
                                onClick = { sectionName = sec },
                                label = { Text(sec) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = sectionName,
                        onValueChange = { sectionName = it },
                        label = { Text(strings.sectionLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hrs = if (goLiveNow) 0L else (startOffsetHours.toLongOrNull() ?: 1L).coerceIn(0L, 720L)
                    val dur = (durationMins.toIntOrNull() ?: 60).coerceIn(10, 360)
                    val targetSections = if (createSeparateRoomPerSection) {
                        quickSections
                    } else {
                        listOfNotNull(sectionName.trim().ifBlank { null })
                    }
                    onConfirm(
                        title,
                        courseName.ifBlank { title },
                        selectedCourseId,
                        System.currentTimeMillis() + hrs * 3_600_000L,
                        dur,
                        chosenDept,
                        chosenYear,
                        targetSections,
                        goLiveNow
                    )
                },
                enabled = title.trim().length >= 2 && courseName.trim().length >= 2,
                modifier = Modifier.testTag("confirm_create_lecture")
            ) {
                Text(strings.publishAction)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancelAction) } }
    )
}

@Composable
private fun CreateInstructionDialog(
    departments: List<AcademicDepartment>,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        body: String,
        priority: InstructionPriority,
        dept: AcademicDepartment?,
        year: String?,
        section: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(InstructionPriority.IMPORTANT) }
    var chosenDeptId by remember { mutableStateOf<String?>(null) }
    var chosenYear by remember { mutableStateOf<String?>(null) }
    var sectionName by remember { mutableStateOf("") }
    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addInstructionAction) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.supportSubjectLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text(strings.supportBodyLabel) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InstructionPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = {
                                Text(
                                    when (p) {
                                        InstructionPriority.NORMAL -> strings.priorityNormal
                                        InstructionPriority.IMPORTANT -> strings.priorityImportant
                                        InstructionPriority.PINNED -> strings.priorityPinned
                                    }
                                )
                            }
                        )
                    }
                }
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { chosenDeptId = it?.id; chosenYear = null },
                    onSelectYear = { chosenYear = it }
                )
                OutlinedTextField(value = sectionName, onValueChange = { sectionName = it }, label = { Text(strings.sectionLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, body, priority, chosenDept, chosenYear, sectionName.trim().ifBlank { null }) },
                enabled = title.trim().length >= 2 && body.trim().length >= 2
            ) {
                Text(strings.publishAction)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancelAction) } }
    )
}

@Composable
private fun ImportScheduleDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onPickFile: (Uri) -> Unit,
    onSyncUrl: (String) -> Unit,
    onDownloadTemplate: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var urlText by remember(initialUrl) { mutableStateOf(initialUrl) }
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickFile(uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.importScheduleAction) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.scheduleImportHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        filePicker.launch(
                            arrayOf(
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "text/csv",
                                "text/comma-separated-values",
                                "*/*"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("pick_schedule_excel_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.uploadExcelCsvAction)
                }
                OutlinedButton(
                    onClick = onDownloadTemplate,
                    modifier = Modifier.fillMaxWidth().testTag("download_schedule_template_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.downloadExcelTemplateAction)
                }
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text(strings.scheduleUrlLabel) },
                    placeholder = { Text("https://docs.google.com/spreadsheets/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("schedule_import_url_input")
                )
            }
        },
        confirmButton = {
            val cleanedUrl = XlsxHelper.sanitizeImportUrl(urlText)
            Button(
                onClick = { onSyncUrl(cleanedUrl) },
                enabled = cleanedUrl.startsWith("https://", ignoreCase = true),
                modifier = Modifier.testTag("confirm_sync_schedule_url")
            ) {
                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(if (isAr) "مزامنة الرابط" else "Sync Link")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@Composable
private fun StartAttendanceSessionDialog(
    courses: List<Course>,
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (
        courseId: String?,
        courseName: String,
        dept: AcademicDepartment?,
        year: String?,
        section: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val initialCourse = courses.firstOrNull()
    var selectedCourseId by remember { mutableStateOf(initialCourse?.id) }
    var courseName by remember { mutableStateOf(initialCourse?.title.orEmpty()) }
    var chosenDeptId by remember { mutableStateOf(initialCourse?.departmentId) }
    var chosenYear by remember { mutableStateOf(initialCourse?.academicYear?.takeUnless { it.equals("ALL", ignoreCase = true) }) }
    var sectionName by remember { mutableStateOf(initialCourse?.sectionName.orEmpty()) }
    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }
    val quickSections = remember(academicSections, chosenDeptId, chosenYear) {
        academicSections
            .filter { sec ->
                val d = sec.departmentId.isNullOrBlank() || chosenDeptId.isNullOrBlank() || sec.departmentId == chosenDeptId
                val y = sec.academicYear.isNullOrBlank() || sec.academicYear.equals("ALL", true) || chosenYear.isNullOrBlank() || sec.academicYear.equals(chosenYear, true)
                d && y
            }
            .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4") }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.startQrAttendanceAction) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (courses.isNotEmpty()) {
                    Text(strings.selectCourseLabel, style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        courses.take(15).forEach { c ->
                            FilterChip(
                                selected = selectedCourseId == c.id,
                                onClick = {
                                    selectedCourseId = c.id
                                    courseName = c.title
                                    chosenDeptId = c.departmentId
                                    chosenYear = c.academicYear?.takeUnless { it.equals("ALL", ignoreCase = true) }
                                    sectionName = c.sectionName.orEmpty()
                                },
                                label = { Text(c.title) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    label = { Text(strings.lectureCourseNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("qr_course_name_input")
                )
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { chosenDeptId = it?.id; chosenYear = null },
                    onSelectYear = { chosenYear = it }
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = sectionName.isBlank(),
                        onClick = { sectionName = "" },
                        label = { Text(strings.allSectionsOption) }
                    )
                    quickSections.forEach { sec ->
                        FilterChip(
                            selected = sectionName == sec,
                            onClick = { sectionName = sec },
                            label = { Text(sec) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    label = { Text(strings.sectionLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedCourseId,
                        courseName.trim(),
                        chosenDept,
                        chosenYear,
                        sectionName.trim().ifBlank { null }
                    )
                },
                enabled = courseName.trim().length >= 2,
                modifier = Modifier.testTag("confirm_start_qr_session")
            ) {
                Text(strings.startQrAttendanceAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SendUrgentAlertDialog(
    userRole: UserRole,
    userProfile: UserProfile?,
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection>,
    initialUrgentType: String,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        body: String,
        dept: AcademicDepartment?,
        year: String?,
        section: String?,
        urgentType: String
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var urgentType by remember(initialUrgentType) { mutableStateOf(initialUrgentType) }
    val reasonOptions = listOf(
        "TIME_CHANGE" to strings.urgentReasonTimeChange,
        "ROOM_CHANGE" to strings.urgentReasonRoomChange,
        "CANCELLED" to strings.urgentReasonCancelled,
        "LIVE_STARTED" to strings.urgentReasonLiveStarted,
        "CUSTOM" to strings.urgentReasonCustom
    )
    val initialLabel = reasonOptions.firstOrNull { it.first == initialUrgentType }?.second.orEmpty()
    var title by remember(initialUrgentType) { mutableStateOf(initialLabel) }
    var body by remember { mutableStateOf("") }
    var chosenDeptId by remember(userRole, departments) {
        mutableStateOf(
            if (userRole == UserRole.DOCTOR) {
                userProfile?.assignedDepartmentIds?.firstOrNull() ?: departments.firstOrNull()?.id
            } else null
        )
    }
    var chosenYear by remember(userRole, userProfile) {
        mutableStateOf(
            if (userRole == UserRole.DOCTOR) userProfile?.assignedYears?.firstOrNull() else null
        )
    }
    var sectionName by remember { mutableStateOf("") }
    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }
    val quickSections = remember(academicSections, chosenDeptId, chosenYear) {
        academicSections
            .filter { sec ->
                val d = sec.departmentId.isNullOrBlank() || chosenDeptId.isNullOrBlank() || sec.departmentId == chosenDeptId
                val y = sec.academicYear.isNullOrBlank() || sec.academicYear.equals("ALL", true) || chosenYear.isNullOrBlank() || sec.academicYear.equals(chosenYear, true)
                d && y
            }
            .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4") }
    }
    val targetSummary = listOfNotNull(
        chosenDept?.name,
        chosenYear,
        sectionName.trim().ifBlank { null }
    ).joinToString(" • ").ifBlank { strings.sendToAllLabel }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(strings.urgentAlertBadge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(strings.urgentReasonLabel, style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    reasonOptions.forEach { (code, label) ->
                        FilterChip(
                            selected = urgentType == code,
                            onClick = {
                                val prevDefault = reasonOptions.firstOrNull { it.first == urgentType }?.second
                                urgentType = code
                                if (title.isBlank() || title == prevDefault) {
                                    title = label
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.notificationTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("urgent_alert_title_input")
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text(strings.notificationBodyLabel) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("urgent_alert_body_input")
                )
                Text(
                    text = strings.targetAudienceLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { chosenDeptId = it?.id; chosenYear = null },
                    onSelectYear = { chosenYear = it }
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = sectionName.isBlank(),
                        onClick = { sectionName = "" },
                        label = { Text(strings.allSectionsOption) }
                    )
                    quickSections.forEach { sec ->
                        FilterChip(
                            selected = sectionName == sec,
                            onClick = { sectionName = sec },
                            label = { Text(sec) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    label = { Text("${strings.sectionLabel} (${strings.allSectionsOption})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("urgent_alert_section_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title.trim(),
                        body.trim(),
                        chosenDept,
                        chosenYear,
                        sectionName.trim().ifBlank { null },
                        urgentType
                    )
                },
                enabled = title.trim().length >= 2 && body.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_send_urgent_alert")
            ) {
                Text("${strings.sendAction} ($targetSummary)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

