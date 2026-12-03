package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.Course
import com.example.data.model.FunTriviaEngine
import com.example.data.model.Lecture
import com.example.data.model.LectureStatus
import com.example.data.model.Quiz
import com.example.data.model.QuizAttempt
import com.example.data.model.ScheduleItem
import com.example.data.model.StudentProgressCalculator
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferences
import com.example.ui.components.CircularProgressWithTrendCard
import com.example.ui.components.CounterGlowCard
import com.example.ui.components.GlowingBorderCard
import com.example.ui.components.GoldStopwatchIcon
import com.example.ui.components.LivePulsePill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.DeepVioletCard
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.OrangeFlame
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

private data class HomeLectureRow(
    val id: String,
    val title: String,
    val subtitle: String,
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
    coursesState: UiState<List<Course>>,
    assignmentsState: UiState<List<AssignmentItem>>,
    quizzesState: UiState<List<Quiz>>,
    attemptsState: UiState<List<QuizAttempt>>,
    scheduleItemsState: UiState<List<ScheduleItem>>,
    lecturesState: UiState<List<Lecture>>,
    onJoinLiveLecture: (Lecture) -> Unit = {},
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
    val lectures = (lecturesState as? UiState.Success)?.data.orEmpty()

    val summary = remember(userProfile, courses, assignments, quizzes, attempts) {
        val profile = userProfile
        if (profile != null) {
            StudentProgressCalculator.compute(
                studentProfile = profile,
                allCourses = courses,
                allAssignments = assignments,
                allQuizzes = quizzes,
                allAttempts = attempts
            )
        } else {
            null
        }
    }

    val trendPoints = remember(summary, attempts) {
        val graded = attempts.filter { it.graded }.takeLast(5).map { (it.score / 100f).coerceIn(0.12f, 1f) }
        if (graded.size >= 2) {
            graded
        } else {
            val base = ((summary?.overallPct ?: 25) / 100f).coerceIn(0.2f, 0.95f)
            listOf(base * 0.45f, base * 0.72f, base * 0.62f, base)
        }
    }

    val lectureRows = remember(lectures, scheduleItems, courses, userProfile, userRole) {
        val rows = mutableListOf<HomeLectureRow>()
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
                rows += HomeLectureRow(
                    id = "lec_${lec.id}",
                    title = lec.title,
                    subtitle = listOfNotNull(
                        lec.courseName.takeIf { it.isNotBlank() },
                        lec.doctorName.takeIf { it.isNotBlank() }
                    ).joinToString(" • ").ifBlank { strings.liveLecturesTitle },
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
                val speakerMeta = listOfNotNull(
                    s.instructorName?.takeIf { it.isNotBlank() },
                    s.startTimeText.takeIf { it.isNotBlank() },
                    s.locationOrMode.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                rows += HomeLectureRow(
                    id = "sched_${s.id}",
                    title = s.title,
                    subtitle = speakerMeta.ifBlank { strings.scheduleTitle },
                    isLive = false,
                    sortPriority = 2,
                    onOpen = onOpenCampus
                )
            }

        if (rows.size < 4) {
            courses
                .filter { c ->
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile, userRole, c.departmentId, c.departmentName, c.academicYear, c.sectionName
                    )
                }
                .take(4)
                .forEach { c ->
                    rows += HomeLectureRow(
                        id = "course_${c.id}",
                        title = c.title,
                        subtitle = c.instructorName.ifBlank { c.departmentName ?: strings.navCourses },
                        isLive = false,
                        sortPriority = 3,
                        onOpen = onOpenCourses
                    )
                }
        }
        rows.sortedBy { it.sortPriority }.take(4)
    }

    val roundId = FunTriviaEngine.currentRoundId(nowMillis)
    val countdownText = FunTriviaEngine.formatCountdown(FunTriviaEngine.nextRefreshMillis(roundId) - nowMillis)
    val roundQuestionCount = FunTriviaEngine.targetQuestionCount(funPrefs.funRoundsCompleted)

    val quickDestinations = remember(userRole, strings) {
        buildList {
            add(QuickHubDestination("DUE", strings.navDue, Icons.Default.Assignment, "home_quick_due"))
            add(QuickHubDestination("AI_TUTOR", strings.navTutor, Icons.Default.AutoAwesome, "home_quick_tutor"))
            add(QuickHubDestination("CHAT", strings.navChat, Icons.Default.Forum, "home_quick_chat"))
            add(QuickHubDestination("CAMPUS", strings.navCampus, Icons.Default.CalendarMonth, "home_quick_campus"))
            add(QuickHubDestination("COURSES", strings.navFiles, Icons.Default.Folder, "home_quick_files"))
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Split Progress Dashboard (57955.jpg)
        item(key = "hero_progress") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressWithTrendCard(
                    title = strings.progressCardTitle,
                    percent = summary?.overallPct ?: 0,
                    trendPoints = trendPoints,
                    subtitle = summary?.let { "${it.followedLectures}/${it.totalLectures}" },
                    modifier = Modifier
                        .weight(1.32f)
                        .fillMaxHeight()
                        .testTag("home_progress_ring_card")
                )

                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CounterGlowCard(
                        label = strings.completedQuizzesLabel,
                        countText = "(${summary?.solvedQuizzes ?: 0})",
                        onClick = onOpenChallenges,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("home_quizzes_counter")
                    )
                    CounterGlowCard(
                        label = strings.assignmentsLabel,
                        countText = "(${summary?.completedAssignments ?: 0})",
                        onClick = onOpenDue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("home_assignments_counter")
                    )
                }
            }
        }

        // 2. Lecture Schedule Card with LIVE Badge (57955.jpg)
        item(key = "lecture_schedule") {
            GlowingBorderCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_lecture_schedule_card"),
                borderColors = listOf(GoldGlow.copy(alpha = 0.85f), OrangeFlame.copy(alpha = 0.72f))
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
                            color = OrangeFlame,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = OrangeFlame,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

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
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        lectureRows.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { row.onOpen() }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val initials = row.subtitle
                                        .trim()
                                        .split(Regex("\\s+"))
                                        .take(2)
                                        .joinToString("") { it.take(1).uppercase() }
                                        .ifBlank { "U" }

                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(listOf(DeepVioletCard, DeepVioletGlow))
                                            )
                                            .border(1.dp, GoldGlow.copy(alpha = 0.55f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initials,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = AmberSpark
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = row.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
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

        // 3. Challenge Mode (12h Cycle) Card with Gold Stopwatch (57955.jpg)
        item(key = "challenge_mode_card") {
            GlowingBorderCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_challenge_mode_card"),
                useVioletBackdrop = true,
                onClick = onOpenChallenges,
                borderColors = listOf(GoldGlow, OrangeFlame)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = strings.challengeModeTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = countdownText,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 32.sp,
                                letterSpacing = 1.sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = if (isAr) {
                                "دورة 12 ساعة • $roundQuestionCount أسئلة • ${funPrefs.funXp} XP"
                            } else {
                                "12h Cycle • $roundQuestionCount Questions • ${funPrefs.funXp} XP"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = AmberSpark
                        )
                    }

                    GoldStopwatchIcon(size = 64.dp)
                }
            }
        }

        // 4. Quick-Hub Row for All Secondary Features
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
                                "DUE" -> onOpenDue()
                                "AI_TUTOR" -> onOpenTutor()
                                "CHAT" -> onOpenChat()
                                "CAMPUS" -> onOpenCampus()
                                "COURSES" -> onOpenCourses()
                                "STUDENTS" -> onOpenStudents()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
    }
}
