package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.AssignmentSubmission
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.Course
import com.example.data.model.Lecture
import com.example.data.model.LectureAttendance
import com.example.data.model.Quiz
import com.example.data.model.QuizAttempt
import com.example.data.model.StudentProgressCalculator
import com.example.data.model.StudentProgressSummary
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.ui.components.SmallCircularProgressRing
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudentProgressDashboardCard(
    userProfile: UserProfile?,
    systemSettings: SystemSettings = SystemSettings(),
    courses: List<Course>,
    assignments: List<AssignmentItem>,
    quizzes: List<Quiz>,
    attempts: List<QuizAttempt>,
    attendanceSessions: List<AttendanceSession> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    modifier: Modifier = Modifier
) {
    val profile = userProfile ?: return
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    val summary = remember(profile, courses, assignments, quizzes, attempts, attendanceSessions, attendanceRecords, systemSettings) {
        StudentProgressCalculator.compute(
            studentProfile = profile,
            allCourses = courses,
            allAssignments = assignments,
            allQuizzes = quizzes,
            allAttempts = attempts,
            allAttendanceSessions = attendanceSessions,
            allAttendanceRecords = attendanceRecords,
            showAttendanceInProgress = systemSettings.showAttendanceInProgress,
            progressAttendanceWeight = systemSettings.progressAttendanceWeight.toInt()
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("student_progress_dashboard_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(6.dp).size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isAr) "ملخص التقدم الدراسي" else "My Study Progress",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isAr) "محسوب تلقائياً من واجباتك واختباراتك ومحاضراتك"
                            else "Calculated live from your quizzes, tasks & lectures",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = "${summary.overallPct}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (summary.overallPct / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProgressMetricTile(
                    icon = Icons.Default.Quiz,
                    value = "${summary.solvedQuizzes}/${summary.totalQuizzes}",
                    label = if (isAr) "الكويزات المحلولة" else "Solved Quizzes",
                    modifier = Modifier.weight(1f)
                )
                ProgressMetricTile(
                    icon = Icons.Default.AssignmentTurnedIn,
                    value = "${summary.completedAssignments}/${summary.totalAssignments}",
                    label = if (isAr) "الواجبات المنجزة" else "Done Tasks",
                    modifier = Modifier.weight(1f)
                )
                ProgressMetricTile(
                    icon = Icons.Default.MenuBook,
                    value = "${summary.followedLectures}/${summary.totalLectures}",
                    label = if (isAr) "محاضرات متابعة" else "Lectures",
                    modifier = Modifier.weight(1f)
                )
                if (systemSettings.showAttendanceInProgress) {
                    ProgressMetricTile(
                        icon = Icons.Default.QrCode2,
                        value = "${summary.qrAttendancePct}%",
                        label = strings.attendanceStatLabel,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (summary.overdueAssignments > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isAr) {
                                "لديك ${summary.overdueAssignments} واجب متأخر عن الموعد"
                            } else {
                                "You have ${summary.overdueAssignments} overdue assignment(s)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class StudentDirectoryRow(
    val profile: UserProfile,
    val summary: StudentProgressSummary
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentsDirectoryScreen(
    userRole: UserRole,
    currentUserProfile: UserProfile?,
    systemSettings: SystemSettings = SystemSettings(),
    usersState: UiState<List<UserProfile>>,
    departmentsState: UiState<List<AcademicDepartment>>,
    coursesState: UiState<List<Course>>,
    assignmentsState: UiState<List<AssignmentItem>>,
    quizzesState: UiState<List<Quiz>>,
    attemptsState: UiState<List<QuizAttempt>>,
    lecturesState: UiState<List<Lecture>> = UiState.Success(emptyList()),
    lectureAttendancesState: UiState<List<LectureAttendance>> = UiState.Success(emptyList()),
    assignmentSubmissionsState: UiState<List<AssignmentSubmission>> = UiState.Success(emptyList()),
    attendanceSessionsState: UiState<List<AttendanceSession>> = UiState.Success(emptyList()),
    allAttendanceRecordsState: UiState<List<AttendanceRecord>> = UiState.Success(emptyList())
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    if (userRole == UserRole.STUDENT) {
        EmptyStateCard(
            icon = Icons.Default.Groups,
            title = if (isAr) "غير مصرح" else "Access Restricted",
            subtitle = if (isAr) "دليل الطلاب متاح للدكاترة والإدارة فقط." else "Students directory is restricted to Doctors and Admins."
        )
        return
    }

    val courses = (coursesState as? UiState.Success)?.data.orEmpty()
    val assignments = (assignmentsState as? UiState.Success)?.data.orEmpty()
    val quizzes = (quizzesState as? UiState.Success)?.data.orEmpty()
    val attempts = (attemptsState as? UiState.Success)?.data.orEmpty()
    val lectures = (lecturesState as? UiState.Success)?.data.orEmpty()
    val lectureAttendances = (lectureAttendancesState as? UiState.Success)?.data.orEmpty()
    val assignmentSubmissions = (assignmentSubmissionsState as? UiState.Success)?.data.orEmpty()
    val attendanceSessions = (attendanceSessionsState as? UiState.Success)?.data.orEmpty()
    val attendanceRecords = (allAttendanceRecordsState as? UiState.Success)?.data.orEmpty()
    val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
    val allUsers = (usersState as? UiState.Success)?.data.orEmpty()

    var selectedStudentId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedYear by remember { mutableStateOf<String?>(null) }
    var selectedSection by remember { mutableStateOf<String?>(null) }
    var atRiskOnly by remember { mutableStateOf(false) }

    val selectedStudent = remember(selectedStudentId, allUsers) {
        allUsers.firstOrNull { it.userId == selectedStudentId }
    }

    if (selectedStudent != null) {
        StudentProfileDetailScreen(
            student = selectedStudent,
            userRole = userRole,
            doctorProfile = currentUserProfile,
            systemSettings = systemSettings,
            courses = courses,
            assignments = assignments,
            quizzes = quizzes,
            attempts = attempts,
            lectures = lectures,
            lectureAttendances = lectureAttendances,
            assignmentSubmissions = assignmentSubmissions,
            attendanceSessions = attendanceSessions,
            attendanceRecords = attendanceRecords,
            isAr = isAr,
            onBack = { selectedStudentId = null }
        )
        return
    }

    val visibleStudents = remember(allUsers, userRole, currentUserProfile, courses) {
        allUsers.filter { user ->
            UserRole.fromRaw(user.role) == UserRole.STUDENT &&
                (userRole != UserRole.DOCTOR || StudentProgressCalculator.matchesDoctorStudent(currentUserProfile, user, courses))
        }
    }

    val availableYears = remember(visibleStudents, departments) {
        (visibleStudents.mapNotNull { it.academicYear?.takeIf { y -> y.isNotBlank() } } +
            departments.flatMap { it.years })
            .distinct()
    }
    val availableSections = remember(visibleStudents) {
        visibleStudents.mapNotNull { it.sectionName?.takeIf { s -> s.isNotBlank() } }.distinct().sorted()
    }

    val rows = remember(
        visibleStudents, courses, assignments, quizzes, attempts,
        attendanceSessions, attendanceRecords, systemSettings,
        searchQuery, selectedYear, selectedSection, atRiskOnly
    ) {
        val q = searchQuery.trim()
        visibleStudents
            .filter { stu ->
                (q.isBlank() || stu.displayName.contains(q, ignoreCase = true) ||
                    (stu.studentCode?.contains(q, ignoreCase = true) == true)) &&
                    (selectedYear == null || stu.academicYear.equals(selectedYear, ignoreCase = true)) &&
                    (selectedSection == null || stu.sectionName.equals(selectedSection, ignoreCase = true))
            }
            .map { stu ->
                StudentDirectoryRow(
                    profile = stu,
                    summary = StudentProgressCalculator.compute(
                        studentProfile = stu,
                        allCourses = courses,
                        allAssignments = assignments,
                        allQuizzes = quizzes,
                        allAttempts = attempts,
                        allAttendanceSessions = attendanceSessions,
                        allAttendanceRecords = attendanceRecords,
                        showAttendanceInProgress = systemSettings.showAttendanceInProgress,
                        progressAttendanceWeight = systemSettings.progressAttendanceWeight.toInt()
                    )
                )
            }
            .filter { !atRiskOnly || it.summary.isAtRisk }
            .sortedWith(
                compareByDescending<StudentDirectoryRow> { it.summary.isAtRisk }
                    .thenBy { it.summary.overallPct }
                    .thenBy { it.profile.displayName.lowercase() }
            )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("students_directory_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "students_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (isAr) "دليل ومتابعة الطلاب" else "Students Directory",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "${rows.size}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (userRole == UserRole.DOCTOR && !AcademicScopeFilter.hasDoctorScope(currentUserProfile)) {
                    ErrorBannerCard(
                        if (isAr) "لم يتم تعيين فرق أو مواد لحساب الدكتور بعد. تواصل مع الإدارة لتحديد نطاقك."
                        else "No academic years, departments, or courses are assigned to your Doctor account yet."
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text(if (isAr) "بحث باسم الطالب..." else "Search student by name...") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("students_search_input")
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = atRiskOnly,
                        onClick = { atRiskOnly = !atRiskOnly },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (atRiskOnly) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (isAr) "يحتاج متابعة فقط" else "At-Risk Only") },
                        modifier = Modifier.testTag("students_at_risk_chip")
                    )
                    FilterChip(
                        selected = selectedYear == null,
                        onClick = { selectedYear = null },
                        label = { Text(strings.allYears) }
                    )
                    availableYears.forEach { yr ->
                        FilterChip(
                            selected = selectedYear == yr,
                            onClick = { selectedYear = if (selectedYear == yr) null else yr },
                            label = { Text(yr) }
                        )
                    }
                }

                if (availableSections.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedSection == null,
                            onClick = { selectedSection = null },
                            label = { Text(strings.allSectionsOption) }
                        )
                        availableSections.forEach { sec ->
                            FilterChip(
                                selected = selectedSection == sec,
                                onClick = { selectedSection = if (selectedSection == sec) null else sec },
                                label = { Text(sec) }
                            )
                        }
                    }
                }
            }
        }

        when (usersState) {
            is UiState.Loading -> item {
                Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item { ErrorBannerCard(usersState.message) }
            is UiState.Success -> {
                if (rows.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Groups,
                            title = if (isAr) "لا يوجد طلاب مطابقون" else "No matching students",
                            subtitle = if (isAr) "جرّب تغيير الفلاتر أو البحث." else "Try adjusting filters or search query."
                        )
                    }
                } else {
                    items(rows, key = { it.profile.userId }) { row ->
                        val student = row.profile
                        val summary = row.summary
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedStudentId = student.userId }
                                .testTag("student_card_${student.userId}"),
                            colors = CardDefaults.cardColors(
                                containerColor = if (summary.isAtRisk) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (summary.isAtRisk) 1.5.dp else 1.dp,
                                color = if (summary.isAtRisk) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outlineVariant
                            )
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = student.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val placement = listOfNotNull(
                                            student.departmentName?.takeIf { it.isNotBlank() },
                                            student.academicYear?.takeIf { it.isNotBlank() },
                                            student.sectionName?.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        if (placement.isNotBlank()) {
                                            Text(
                                                text = placement,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (summary.isAtRisk) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.errorContainer,
                                                shape = MaterialTheme.shapes.small
                                            ) {
                                                Text(
                                                    text = if (isAr) "يحتاج متابعة" else "At-Risk",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        SmallCircularProgressRing(
                                            percent = summary.overallPct,
                                            size = 46.dp,
                                            isWarning = summary.isAtRisk
                                        )
                                    }
                                }

                                LinearProgressIndicator(
                                    progress = { (summary.overallPct / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (isAr) "كويزات: ${summary.solvedQuizzes}/${summary.totalQuizzes}" else "Quizzes: ${summary.solvedQuizzes}/${summary.totalQuizzes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isAr) "واجبات: ${summary.completedAssignments}/${summary.totalAssignments}" else "Tasks: ${summary.completedAssignments}/${summary.totalAssignments}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isAr) "محاضرات: ${summary.followedLectures}/${summary.totalLectures}" else "Lectures: ${summary.followedLectures}/${summary.totalLectures}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isAr) "حضور QR: ${summary.attendedQrSessions}/${summary.totalQrSessions} (${summary.qrAttendancePct}%)"
                                        else "QR Attendance: ${summary.attendedQrSessions}/${summary.totalQrSessions} (${summary.qrAttendancePct}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (summary.overdueAssignments > 0) {
                                        Text(
                                            text = if (isAr) "متأخر: ${summary.overdueAssignments}" else "Overdue: ${summary.overdueAssignments}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentProfileDetailScreen(
    student: UserProfile,
    userRole: UserRole,
    doctorProfile: UserProfile?,
    systemSettings: SystemSettings = SystemSettings(),
    courses: List<Course>,
    assignments: List<AssignmentItem>,
    quizzes: List<Quiz>,
    attempts: List<QuizAttempt>,
    lectures: List<Lecture>,
    lectureAttendances: List<LectureAttendance>,
    assignmentSubmissions: List<AssignmentSubmission>,
    attendanceSessions: List<AttendanceSession> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    isAr: Boolean,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val strings = LocalAppStrings.current

    var selectedCourseId by remember(student.userId) { mutableStateOf<String?>(null) }

    val doctorScopedCourses = remember(courses, userRole, doctorProfile) {
        if (userRole != UserRole.DOCTOR) courses
        else courses.filter { c ->
            AcademicScopeFilter.canManageAcademicItem(doctorProfile, userRole, c.id, c.departmentId, c.academicYear)
        }
    }
    val doctorScopedAssignments = remember(assignments, userRole, doctorProfile) {
        if (userRole != UserRole.DOCTOR) assignments
        else assignments.filter { a ->
            AcademicScopeFilter.canManageAcademicItem(doctorProfile, userRole, a.courseId, a.departmentId, a.academicYear)
        }
    }
    val doctorScopedQuizzes = remember(quizzes, userRole, doctorProfile) {
        if (userRole != UserRole.DOCTOR) quizzes
        else quizzes.filter { q ->
            AcademicScopeFilter.canManageAcademicItem(doctorProfile, userRole, q.courseId, q.departmentId, q.academicYear)
        }
    }
    val doctorScopedLectures = remember(lectures, userRole, doctorProfile) {
        if (userRole != UserRole.DOCTOR) lectures
        else lectures.filter { lec ->
            lec.doctorId == doctorProfile?.userId ||
                AcademicScopeFilter.canManageAcademicItem(
                    userProfile = doctorProfile,
                    userRole = userRole,
                    itemCourseId = lec.courseId,
                    itemDeptId = lec.departmentId,
                    itemYear = lec.effectiveYear
                )
        }
    }
    val doctorScopedAttendanceSessions = remember(attendanceSessions, userRole, doctorProfile) {
        if (userRole != UserRole.DOCTOR) attendanceSessions
        else attendanceSessions.filter { sess ->
            sess.hostUid == doctorProfile?.userId ||
                AcademicScopeFilter.canManageAcademicItem(
                    userProfile = doctorProfile,
                    userRole = userRole,
                    itemCourseId = sess.courseId,
                    itemDeptId = sess.departmentId,
                    itemYear = sess.academicYear
                )
        }
    }

    val studentCourses = remember(student, doctorScopedCourses) {
        doctorScopedCourses.filter { c ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = student,
                userRole = UserRole.STUDENT,
                itemDeptId = c.departmentId,
                itemDeptName = c.departmentName,
                itemYear = c.academicYear,
                itemSection = c.sectionName
            )
        }
    }

    val summary = remember(
        student, doctorScopedCourses, doctorScopedAssignments, doctorScopedQuizzes,
        attempts, doctorScopedAttendanceSessions, attendanceRecords, systemSettings, selectedCourseId
    ) {
        StudentProgressCalculator.compute(
            studentProfile = student,
            allCourses = doctorScopedCourses,
            allAssignments = doctorScopedAssignments,
            allQuizzes = doctorScopedQuizzes,
            allAttempts = attempts,
            allAttendanceSessions = doctorScopedAttendanceSessions,
            allAttendanceRecords = attendanceRecords,
            showAttendanceInProgress = systemSettings.showAttendanceInProgress,
            progressAttendanceWeight = systemSettings.progressAttendanceWeight.toInt(),
            filterCourseId = selectedCourseId
        )
    }

    val scopedQrSessions = remember(student, doctorScopedAttendanceSessions, selectedCourseId) {
        doctorScopedAttendanceSessions.filter { sess ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = student,
                userRole = UserRole.STUDENT,
                itemDeptId = sess.departmentId,
                itemDeptName = sess.departmentName,
                itemYear = sess.academicYear,
                itemSection = sess.sectionName,
                itemCourseId = sess.courseId
            ) && (selectedCourseId == null || sess.courseId == selectedCourseId)
        }
    }
    val studentQrRecordBySession = remember(attendanceRecords, student.userId) {
        attendanceRecords.filter { it.userId == student.userId }.associateBy { it.sessionId }
    }

    val scopedAssignments = remember(student, doctorScopedAssignments, selectedCourseId) {
        doctorScopedAssignments.filter { item ->
            (item.ownerUid == "ALL" || item.ownerUid == student.userId) &&
                AcademicScopeFilter.matchesStudentScope(
                    userProfile = student,
                    userRole = UserRole.STUDENT,
                    itemDeptId = item.departmentId,
                    itemDeptName = item.departmentName,
                    itemYear = item.academicYear,
                    itemSection = item.sectionName
                ) && (selectedCourseId == null || item.courseId == selectedCourseId)
        }
    }

    val scopedSubmissionsByAssignment = remember(assignmentSubmissions, student.userId, scopedAssignments) {
        val allowedAssignmentIds = scopedAssignments.map { it.id }.toSet()
        assignmentSubmissions
            .filter { it.userId == student.userId && it.assignmentId in allowedAssignmentIds }
            .associateBy { it.assignmentId }
    }

    val scopedQuizIds = remember(student, doctorScopedQuizzes, selectedCourseId) {
        doctorScopedQuizzes.filter { q ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = student,
                userRole = UserRole.STUDENT,
                itemDeptId = q.departmentId,
                itemDeptName = q.departmentName,
                itemYear = q.academicYear,
                itemSection = q.sectionName
            ) && (selectedCourseId == null || q.courseId == selectedCourseId)
        }.map { it.id }.toSet()
    }

    val studentAttempts = remember(attempts, student.userId, scopedQuizIds) {
        attempts.filter {
            it.userId == student.userId && it.quizId in scopedQuizIds
        }
    }

    val scopedLectures = remember(student, doctorScopedLectures, selectedCourseId) {
        doctorScopedLectures.filter { lec ->
            AcademicScopeFilter.matchesStudentScope(
                userProfile = student,
                userRole = UserRole.STUDENT,
                itemDeptId = lec.departmentId,
                itemDeptName = lec.departmentName,
                itemYear = lec.effectiveYear,
                itemSection = lec.effectiveSection
            ) && (selectedCourseId == null || lec.courseId == selectedCourseId)
        }
    }
    val attendedLectureIds = remember(lectureAttendances, student.userId) {
        lectureAttendances.filter { it.userId == student.userId }.map { it.lectureId }.toSet()
    }

    val displayedCourses = remember(studentCourses, selectedCourseId) {
        if (selectedCourseId == null) studentCourses else studentCourses.filter { it.id == selectedCourseId }
    }

    val lastActiveLabel = remember(student.lastActiveAtMillis, isAr) {
        if (student.lastActiveAtMillis > 0L) {
            SimpleDateFormat("MMM d, yyyy • hh:mm a", Locale.getDefault()).format(Date(student.lastActiveAtMillis))
        } else {
            if (isAr) "لا يوجد نشاط مسجل بعد" else "No activity logged yet"
        }
    }
    val completedSet = remember(student.completedAssignmentIds) { student.completedAssignmentIds.toSet() }
    val watchedSet = remember(student.watchedLectureIds) { student.watchedLectureIds.toSet() }
    val nowMs = System.currentTimeMillis()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("student_profile_detail"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("student_detail_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isAr) "رجوع" else "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = student.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    val meta = listOfNotNull(student.departmentName, student.academicYear, student.sectionName)
                        .filter { it.isNotBlank() }.joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(text = meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (isAr) "آخر نشاط: $lastActiveLabel" else "Last active: $lastActiveLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (summary.isAtRisk) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().testTag("student_at_risk_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Column {
                            Text(
                                text = if (isAr) "تنبيه متابعة أكاديمية" else "At-Risk Academic Alert",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = if (isAr) {
                                    "تقدم الطالب أقل من 50% أو لديه واجبات متأخرة (${summary.overdueAssignments})."
                                } else {
                                    "Student completion is below 50% or has ${summary.overdueAssignments} overdue task(s)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        if (studentCourses.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCourseId == null,
                        onClick = { selectedCourseId = null },
                        label = { Text(if (isAr) "كل المواد" else "All Courses") }
                    )
                    studentCourses.forEach { course ->
                        FilterChip(
                            selected = selectedCourseId == course.id,
                            onClick = { selectedCourseId = if (selectedCourseId == course.id) null else course.id },
                            label = { Text(course.title) }
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAr) "الإنجاز الكلي" else "Overall Completion",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${summary.overallPct}%" + (summary.avgQuizScore?.let { avg ->
                                if (isAr) " • متوسط الكويزات $avg%" else " • Quiz Avg $avg%"
                            } ?: ""),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (summary.overallPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProgressMetricTile(
                            icon = Icons.Default.Quiz,
                            value = "${summary.solvedQuizzes}/${summary.totalQuizzes}",
                            label = if (isAr) "الكويزات" else "Quizzes",
                            modifier = Modifier.weight(1f)
                        )
                        ProgressMetricTile(
                            icon = Icons.Default.AssignmentTurnedIn,
                            value = "${summary.completedAssignments}/${summary.totalAssignments}",
                            label = if (isAr) "الواجبات" else "Tasks",
                            modifier = Modifier.weight(1f)
                        )
                        ProgressMetricTile(
                            icon = Icons.Default.MenuBook,
                            value = "${summary.followedLectures}/${summary.totalLectures}",
                            label = if (isAr) "المحاضرات" else "Lectures",
                            modifier = Modifier.weight(1f)
                        )
                        ProgressMetricTile(
                            icon = Icons.Default.QrCode2,
                            value = "${summary.qrAttendancePct}%",
                            label = strings.attendanceStatLabel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = if (isAr) "سجل الكويزات (${studentAttempts.size})" else "Quiz History (${studentAttempts.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (studentAttempts.isEmpty()) {
            item {
                Text(
                    text = if (isAr) "لم يحل الطالب كويزات بعد." else "No quiz attempts yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(studentAttempts, key = { "attempt_${it.id}" }) { attempt ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(attempt.quizTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(attempt.status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            color = if (attempt.graded) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (attempt.graded) "${attempt.score}%" else (if (isAr) "قيد التصحيح" else "Pending"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = if (isAr) "حالة الواجبات (${scopedAssignments.size})" else "Assignments (${scopedAssignments.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(scopedAssignments, key = { "stu_assign_${it.id}" }) { item ->
            val sub = scopedSubmissionsByAssignment[item.id]
            val isDone = item.id in completedSet || sub != null
            val isOverdue = !isDone && item.dueAtMillis > 0L && item.dueAtMillis < nowMs
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        item.courseTitle?.takeIf { it.isNotBlank() }?.let { courseTitle ->
                            Text(courseTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (sub?.status == "GRADED" && sub.score != null) {
                            Text(
                                text = if (isAr) "الدرجة: ${sub.score}/${item.maxPoints}" else "Score: ${sub.score}/${item.maxPoints}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Surface(
                        color = when {
                            sub?.status == "GRADED" || isDone -> MaterialTheme.colorScheme.secondaryContainer
                            isOverdue -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = when {
                                sub?.status == "GRADED" -> if (isAr) "مصحح" else "Graded"
                                sub != null -> if (isAr) "تم التسليم" else "Submitted"
                                isDone -> if (isAr) "منجز" else "Done"
                                isOverdue -> if (isAr) "متأخر" else "Overdue"
                                else -> if (isAr) "قيد التنفيذ" else "Pending"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (scopedQrSessions.isNotEmpty()) {
            item {
                val qrPresentCount = scopedQrSessions.count { studentQrRecordBySession.containsKey(it.id) }
                Text(
                    text = if (isAr) "سجل حضور الباركود (QR) ($qrPresentCount/${scopedQrSessions.size})"
                    else "QR Attendance Log ($qrPresentCount/${scopedQrSessions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(scopedQrSessions, key = { "stu_qr_${it.id}" }) { sess ->
                val rec = studentQrRecordBySession[sess.id]
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sess.courseName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = listOfNotNull(
                                    sess.sessionDateKey.takeIf { it.isNotBlank() },
                                    sess.sectionName?.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = when (rec?.status) {
                                "PRESENT" -> MaterialTheme.colorScheme.secondaryContainer
                                "LATE", "EXCUSED" -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            val badgeLabel = when (rec?.status) {
                                "PRESENT" -> strings.attendancePresent
                                "LATE" -> strings.attendanceLate
                                "EXCUSED" -> strings.attendanceExcused
                                else -> if (isAr) "غائب" else "Absent"
                            }
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (scopedLectures.isNotEmpty()) {
            item {
                val attendedCount = scopedLectures.count { it.id in attendedLectureIds }
                Text(
                    text = if (isAr) "حضور المحاضرات المباشرة ($attendedCount/${scopedLectures.size})" else "Live Lecture Attendance ($attendedCount/${scopedLectures.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(scopedLectures, key = { "stu_live_${it.id}" }) { lec ->
                val attended = lec.id in attendedLectureIds
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(lec.courseName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            color = if (attended) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (attended) (if (isAr) "حضر" else "Attended") else (if (isAr) "لم يحضر" else "Absent"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = if (isAr) "متابعة المحاضرات (${displayedCourses.size})" else "Lectures Followed (${displayedCourses.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(displayedCourses, key = { "stu_course_${it.id}" }) { course ->
            val watched = course.id in watchedSet
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = course.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (watched) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (watched) (if (isAr) "تمت المتابعة" else "Followed") else (if (isAr) "لم يتابع" else "Not yet"),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (watched) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
