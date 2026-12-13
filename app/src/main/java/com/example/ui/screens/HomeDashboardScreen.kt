package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.Course
import com.example.data.model.FunTriviaEngine
import com.example.data.model.Lecture
import com.example.data.model.LectureStatus
import com.example.data.model.Quiz
import com.example.data.model.QuizAttempt
import com.example.data.model.ScheduleItem
import com.example.data.model.StudentProgressCalculator
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferences
import com.example.ui.components.CounterGlowCard
import com.example.ui.components.GlowingBorderCard
import com.example.ui.components.GoldStopwatchIcon
import com.example.ui.components.LivePulsePill
import com.example.ui.components.OverallProgressHeroCard
import com.example.ui.components.UniCoreCreditsBanner
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.DeepVioletCard
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.OrangeFlame
import com.example.ui.theme.SleekDarkBorder
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.UniCoreViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private data class HomeLectureRow(
    val id: String,
    val title: String,
    val courseName: String,
    val doctorName: String,
    val timeText: String,
    val isLive: Boolean,
    val sortPriority: Int,
    val onOpen: () -> Unit
)

private data class QuickHubDestination(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun HomeDashboardScreen(
    userRole: UserRole,
    userProfile: UserProfile?,
    funPrefs: UserPreferences,
    systemSettings: SystemSettings = SystemSettings(),
    coursesState: UiState<List<Course>>,
    assignmentsState: UiState<List<AssignmentItem>>,
    quizzesState: UiState<List<Quiz>>,
    attemptsState: UiState<List<QuizAttempt>>,
    scheduleItemsState: UiState<List<ScheduleItem>>,
    scheduleTimetableState: UniCoreViewModel.ScheduleTimetableUiState = UniCoreViewModel.ScheduleTimetableUiState(),
    lecturesState: UiState<List<Lecture>>,
    attendanceSessionsState: UiState<List<AttendanceSession>> = UiState.Success(emptyList()),
    allAttendanceRecordsState: UiState<List<AttendanceRecord>> = UiState.Success(emptyList()),
    onJoinLiveLecture: (Lecture) -> Unit = {},
    onOpenQrScanner: () -> Unit = {},
    onOpenCourses: () -> Unit,
    onOpenChallenges: () -> Unit,
    onOpenDue: () -> Unit,
    onOpenCampus: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenTutor: () -> Unit,
    onOpenStudents: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    val isDarkBg = MaterialTheme.colorScheme.background == MidnightVoid

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val courses = (coursesState as? UiState.Success)?.data.orEmpty()
    val assignments = (assignmentsState as? UiState.Success)?.data.orEmpty()
    val quizzes = (quizzesState as? UiState.Success)?.data.orEmpty()
    val attempts = (attemptsState as? UiState.Success)?.data.orEmpty()
    val scheduleItems = (scheduleItemsState as? UiState.Success)?.data.orEmpty()
    val timetableBundles = scheduleTimetableState.bundles
    val lectures = (lecturesState as? UiState.Success)?.data.orEmpty()
    val attendanceSessions = (attendanceSessionsState as? UiState.Success)?.data.orEmpty()
    val attendanceRecords = (allAttendanceRecordsState as? UiState.Success)?.data.orEmpty()

    val summary = remember(
        userProfile, courses, assignments, quizzes, attempts,
        attendanceSessions, attendanceRecords, systemSettings
    ) {
        val profile = userProfile
        if (profile != null) {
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
        } else {
            null
        }
    }

    val lectureRows = remember(lectures, scheduleItems, timetableBundles, courses, userProfile, userRole, isAr) {
        val rows = mutableListOf<HomeLectureRow>()
        val timeFmt = SimpleDateFormat("MMM d • hh:mm a", Locale.getDefault())
        val todayDow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) % 7
        val dayLabelsAr = listOf("السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
        val dayLabelsEn = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")

        lectures
            .filter { lec ->
                lec.lectureStatus != LectureStatus.ENDED && AcademicScopeFilter.matchesStudentScope(
                    userProfile = userProfile,
                    userRole = userRole,
                    itemDeptId = lec.departmentId,
                    itemDeptName = lec.departmentName,
                    itemYear = lec.effectiveYear,
                    itemSection = lec.effectiveSection,
                    itemCourseId = lec.courseId
                )
            }
            .forEach { lec ->
                val isLive = lec.lectureStatus == LectureStatus.LIVE
                val formattedDate = if (lec.scheduledAt > 0L) timeFmt.format(Date(lec.scheduledAt)) else ""
                rows += HomeLectureRow(
                    id = "lec_${lec.id}",
                    title = lec.title,
                    courseName = lec.courseName.ifBlank { strings.liveLecturesTitle },
                    doctorName = lec.doctorName,
                    timeText = formattedDate,
                    isLive = isLive,
                    sortPriority = if (isLive) 0 else 1,
                    onOpen = {
                        if (isLive || userRole != UserRole.STUDENT) {
                            onJoinLiveLecture(lec)
                        } else {
                            onOpenCampus()
                        }
                    }
                )
            }

        scheduleItems
            .filter { s ->
                AcademicScopeFilter.matchesStudentScope(
                    userProfile, userRole, s.departmentId, s.departmentName, s.academicYear, s.sectionName
                )
            }
            .forEach { s ->
                rows += HomeLectureRow(
                    id = "sched_${s.id}",
                    title = s.title,
                    courseName = s.locationOrMode.ifBlank { strings.scheduleTitle },
                    doctorName = s.instructorName.orEmpty(),
                    timeText = s.startTimeText,
                    isLive = false,
                    sortPriority = 2,
                    onOpen = onOpenCampus
                )
            }

        if (rows.size < 4) {
            timetableBundles
                .filter { tt ->
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile = userProfile,
                        userRole = userRole,
                        itemDeptId = tt.departmentId,
                        itemDeptName = tt.departmentName,
                        itemYear = tt.academicYear,
                        itemSection = tt.sectionScope
                    )
                }
                .flatMap { tt ->
                    tt.entries
                        .filter { slot ->
                            AcademicScopeFilter.matchesStudentScope(
                                userProfile = userProfile,
                                userRole = userRole,
                                itemDeptId = tt.departmentId,
                                itemDeptName = slot.departmentName.ifBlank { tt.departmentName },
                                itemYear = slot.academicYear.ifBlank { tt.academicYear },
                                itemSection = slot.sectionScope
                            )
                        }
                        .sortedBy { slot ->
                            ((slot.dayOfWeek - todayDow + 7) % 7) * 1000 + slot.orderIndex
                        }
                }
                .take(4 - rows.size)
                .forEachIndexed { idx, slot ->
                    val dLabel = if (isAr) dayLabelsAr.getOrElse(slot.dayOfWeek) { slot.dayName } else dayLabelsEn.getOrElse(slot.dayOfWeek) { slot.dayName }
                    rows += HomeLectureRow(
                        id = "tt_${slot.dayOfWeek}_${slot.orderIndex}_$idx",
                        title = slot.subject,
                        courseName = listOf(slot.roomOrLab, slot.sectionScope).filter { it.isNotBlank() && it != "-" }.joinToString(" • "),
                        doctorName = slot.instructorName.takeUnless { it == "-" }.orEmpty(),
                        timeText = listOfNotNull(dLabel, slot.startTimeText.takeIf { it.isNotBlank() }).joinToString(" • "),
                        isLive = false,
                        sortPriority = 3,
                        onOpen = onOpenCampus
                    )
                }
        }

        if (rows.size < 4) {
            courses
                .filter { c ->
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile, userRole, c.departmentId, c.departmentName, c.academicYear, c.sectionName
                    )
                }
                .take(4 - rows.size)
                .forEach { c ->
                    rows += HomeLectureRow(
                        id = "course_${c.id}",
                        title = c.title,
                        courseName = c.departmentName ?: strings.navCourses,
                        doctorName = c.instructorName,
                        timeText = c.academicYear.orEmpty(),
                        isLive = false,
                        sortPriority = 4,
                        onOpen = onOpenCourses
                    )
                }
        }
        rows.sortedBy { it.sortPriority }.take(4)
    }

    val roundId = FunTriviaEngine.currentRoundId(nowMillis)
    val countdownText = FunTriviaEngine.formatCountdown(FunTriviaEngine.nextRefreshMillis(roundId) - nowMillis)
    val roundQuestionCount = FunTriviaEngine.targetQuestionCount(funPrefs.funRoundsCompleted)

    val quickDestinations = remember(userRole, strings, isAr) {
        buildList {
            if (userRole == UserRole.STUDENT) {
                add(QuickHubDestination("QR_SCAN", strings.scanQrAttendanceAction, Icons.Default.QrCodeScanner, "home_quick_qr_scan"))
            } else {
                add(QuickHubDestination("CAMPUS", strings.startQrAttendanceAction, Icons.Default.QrCode2, "home_quick_qr_host"))
            }
            add(QuickHubDestination("DUE", strings.navDue, Icons.Default.Assignment, "home_quick_due"))
            add(QuickHubDestination("AI_TUTOR", strings.navTutor, Icons.Default.AutoAwesome, "home_quick_tutor"))
            add(
                QuickHubDestination(
                    "CHAT",
                    if (userRole == UserRole.STUDENT) strings.sectionChatLabel else strings.navChat,
                    Icons.Default.Forum,
                    "home_quick_chat"
                )
            )
            add(QuickHubDestination("CAMPUS", strings.navCampus, Icons.Default.CalendarMonth, "home_quick_campus"))
            add(QuickHubDestination("COURSES", strings.navCourses, Icons.Default.MenuBook, "home_quick_courses"))
            if (userRole != UserRole.STUDENT) {
                add(
                    QuickHubDestination(
                        "STUDENTS",
                        if (isAr) "الطلاب" else "Students",
                        Icons.Default.Groups,
                        "home_quick_students"
                    )
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_dashboard_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Full-Width Progress Hero Card (Circular Ring + Summary Metrics including QR attendance when enabled)
        item(key = "hero_progress") {
            val metrics = buildList {
                add(strings.lecturesStatLabel to "${summary?.followedLectures ?: 0}/${summary?.totalLectures ?: 0}")
                add(strings.completedQuizzesLabel to "${summary?.solvedQuizzes ?: 0}/${summary?.totalQuizzes ?: 0}")
                add(strings.assignmentsLabel to "${summary?.completedAssignments ?: 0}/${summary?.totalAssignments ?: 0}")
                if (systemSettings.showAttendanceInProgress) {
                    add(strings.attendanceStatLabel to "${summary?.qrAttendancePct ?: 0}%")
                }
            }
            OverallProgressHeroCard(
                title = strings.progressCardTitle,
                percent = summary?.overallPct ?: 0,
                subtitle = if (isAr) {
                    if (systemSettings.showAttendanceInProgress) {
                        "تقدّمك الشامل في المحاضرات والحضور والاختبارات والواجبات"
                    } else {
                        "تقدّمك الشامل في المحاضرات والاختبارات والواجبات"
                    }
                } else {
                    if (systemSettings.showAttendanceInProgress) {
                        "Overall progress across lectures, attendance, quizzes & assignments"
                    } else {
                        "Overall progress across lectures, quizzes & assignments"
                    }
                },
                summaryMetrics = metrics,
                modifier = Modifier.testTag("home_progress_ring_card")
            )
        }

        // 2. Balanced Stat Row: Completed Quizzes, Assignments, Lectures (+ QR Attendance if active)
        item(key = "stats_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CounterGlowCard(
                    label = strings.completedQuizzesLabel,
                    countText = "${summary?.solvedQuizzes ?: 0}/${summary?.totalQuizzes ?: 0}",
                    icon = Icons.Default.Quiz,
                    accentColor = OrangeFlame,
                    onClick = onOpenChallenges,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("home_quizzes_counter")
                )
                CounterGlowCard(
                    label = strings.assignmentsLabel,
                    countText = "${summary?.completedAssignments ?: 0}/${summary?.totalAssignments ?: 0}",
                    icon = Icons.Default.AssignmentTurnedIn,
                    accentColor = GoldGlow,
                    onClick = onOpenDue,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("home_assignments_counter")
                )
                CounterGlowCard(
                    label = if (systemSettings.showAttendanceInProgress) {
                        strings.attendanceStatLabel
                    } else {
                        strings.lecturesStatLabel
                    },
                    countText = if (systemSettings.showAttendanceInProgress) {
                        "${summary?.attendedQrSessions ?: 0}/${summary?.totalQrSessions ?: 0}"
                    } else {
                        "${summary?.followedLectures ?: 0}/${summary?.totalLectures ?: 0}"
                    },
                    icon = if (systemSettings.showAttendanceInProgress) Icons.Default.QrCode2 else Icons.Default.LiveTv,
                    accentColor = AmberSpark,
                    onClick = onOpenCampus,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("home_lectures_counter")
                )
            }
        }

        // 3. Clean Lecture Schedule Cards (Date/Time, Doctor, Course, LIVE/Scheduled pill)
        item(key = "lecture_schedule") {
            GlowingBorderCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_lecture_schedule_card"),
                borderColors = listOf(SleekDarkBorder, SleekDarkBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.lectureScheduleTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(onClick = onOpenCampus) {
                        Text(
                            text = strings.viewAllLabel,
                            color = AmberSpark,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = AmberSpark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (lectureRows.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = GoldGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.noScheduleTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        lectureRows.forEach { row ->
                            Surface(
                                color = if (isDarkBg) Color(0xFF191E36) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (row.isLive) OrangeFlame.copy(alpha = 0.45f) else GoldGlow.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { row.onOpen() }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val initials = (row.doctorName.ifBlank { row.courseName })
                                            .trim()
                                            .split(Regex("\\s+"))
                                            .take(2)
                                            .joinToString("") { it.take(1).uppercase() }
                                            .ifBlank { "U" }

                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(listOf(DeepVioletCard, DeepVioletGlow))
                                                )
                                                .border(1.dp, GoldGlow.copy(alpha = 0.42f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = AmberSpark
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = row.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val doctorCourseLine = listOfNotNull(
                                                row.courseName.takeIf { it.isNotBlank() },
                                                row.doctorName.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (doctorCourseLine.isNotBlank()) {
                                                Text(
                                                    text = doctorCourseLine,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (row.timeText.isNotBlank()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Schedule,
                                                        contentDescription = null,
                                                        tint = GoldGlow,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = row.timeText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = AmberSpark,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    if (row.isLive) {
                                        LivePulsePill(label = strings.livePillLabel, isLive = true)
                                    } else {
                                        LivePulsePill(label = strings.upcomingBadge, isLive = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Compact & Sleek 12h Challenge Mode Card
        item(key = "challenge_mode_card") {
            GlowingBorderCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_challenge_mode_card"),
                useVioletBackdrop = true,
                onClick = onOpenChallenges,
                cornerRadius = 18.dp,
                borderColors = listOf(GoldGlow.copy(alpha = 0.24f), GoldGlow.copy(alpha = 0.20f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.challengeModeTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = AmberSpark
                        )
                        Text(
                            text = countdownText,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                letterSpacing = 1.sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = if (isAr) {
                                "دورة 12 ساعة • $roundQuestionCount أسئلة • ${funPrefs.funXp} XP • سلسلة ${funPrefs.funStreak} 🔥"
                            } else {
                                "12h Cycle • $roundQuestionCount Questions • ${funPrefs.funXp} XP • ${funPrefs.funStreak} 🔥"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }

                    GoldStopwatchIcon(size = 48.dp)
                }
            }
        }

        // 5. Quick-Hub Row
        item(key = "quick_hub_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                quickDestinations.forEach { dest ->
                    Surface(
                        onClick = {
                            when (dest.id) {
                                "QR_SCAN" -> onOpenQrScanner()
                                "DUE" -> onOpenDue()
                                "AI_TUTOR" -> onOpenTutor()
                                "CHAT" -> onOpenChat()
                                "CAMPUS" -> onOpenCampus()
                                "COURSES" -> onOpenCourses()
                                "STUDENTS" -> onOpenStudents()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isDarkBg) Color(0xFF13172A) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.20f)),
                        modifier = Modifier.testTag(dest.testTag)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                tint = GoldGlow,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 6. Static Super-Admin Controlled Credits (HOME placement)
        if (systemSettings.showsCreditsAt("HOME")) {
            item(key = "home_credits") {
                UniCoreCreditsBanner(
                    settings = systemSettings,
                    placement = "HOME",
                    animateTypewriterOnce = false
                )
            }
        }
    }
}
