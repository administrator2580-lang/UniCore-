package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.ChallengeQuestion
import com.example.data.model.Course
import com.example.data.model.LeaderboardEntry
import com.example.data.model.Quiz
import com.example.data.model.QuizAnswerKey
import com.example.data.model.QuizAttempt
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AiTutorRepository
import com.example.ui.components.GlowingBorderCard
import com.example.ui.components.UniCoreCreditsBanner
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.SleekDarkBorder
import com.example.ui.viewmodel.AiChallengeGenState
import com.example.ui.viewmodel.PomodoroUiState
import com.example.ui.viewmodel.UiState
import java.util.Locale

@Composable
fun ChallengesScreen(
    currentUserId: String,
    userRole: UserRole,
    userProfile: UserProfile?,
    funPrefs: UserPreferences,
    systemSettings: SystemSettings = SystemSettings(),
    pomodoroState: PomodoroUiState = PomodoroUiState(),
    onTogglePomodoroRun: () -> Unit = {},
    onResetPomodoro: () -> Unit = {},
    onSwitchPomodoroPhase: (Boolean) -> Unit = {},
    quizzesState: UiState<List<Quiz>>,
    attemptsState: UiState<List<QuizAttempt>>,
    coursesState: UiState<List<Course>>,
    departmentsState: UiState<List<AcademicDepartment>>,
    challengeQuestionsState: UiState<List<ChallengeQuestion>> = UiState.Success(emptyList()),
    leaderboardState: UiState<List<LeaderboardEntry>> = UiState.Success(emptyList()),
    aiChallengeGenState: AiChallengeGenState = AiChallengeGenState.Idle,
    onStartOrSyncFunRound: (Long, List<String>, Boolean) -> Unit,
    onRecordFunAnswer: (Long, String, Boolean, Int, Int, Int) -> Unit,
    onCreateChallengeQuestion: (Course, String, List<String>, Int, String) -> Unit = { _, _, _, _, _ -> },
    onDeleteChallengeQuestion: (ChallengeQuestion) -> Unit = {},
    onGenerateAiQuestions: (Course, Int) -> Unit = { _, _ -> },
    onSaveGeneratedQuestions: (Course, List<AiTutorRepository.GeneratedChallengeDraft>) -> Unit = { _, _ -> },
    onClearAiQuestionDrafts: () -> Unit = {},
    onCreateQuiz: (
        courseId: String,
        title: String,
        durationMinutes: Int,
        startAtMillis: Long,
        endAtMillis: Long,
        quizImageUri: Uri?,
        questionPrompts: List<String>,
        optionBlocks: List<String>,
        correctIndices: List<Int>,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?
    ) -> Unit,
    onDeleteQuiz: (String) -> Unit,
    onSubmitAttempt: (Quiz, List<Int>) -> Unit,
    onCancelForViolation: (Quiz, List<Int>, String) -> Unit,
    onResetCancelledAttempt: (QuizAttempt) -> Unit,
    onGradeAttempt: (QuizAttempt) -> Unit,
    onLoadQuizImage: suspend (Quiz) -> ByteArray?,
    onFetchAnswerKey: suspend (String) -> Result<QuizAnswerKey> = { Result.failure(IllegalStateException()) },
    onQuizActiveChanged: (Boolean) -> Unit = {},
    initialSubTab: Int = 0
) {
    val strings = LocalAppStrings.current
    var subTab by rememberSaveable { mutableIntStateOf(initialSubTab) } // 0 = Challenge, 1 = Quizzes, 2 = Leaderboard
    var isTakingQuizLocal by remember { mutableStateOf(false) }
    var showQuestionBankDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialSubTab) {
        subTab = initialSubTab
    }

    val canManageQuestionBank = userRole == UserRole.SUPER_ADMIN || userRole == UserRole.DOCTOR
    val coursesList = (coursesState as? UiState.Success)?.data.orEmpty()
    val departmentsList = (departmentsState as? UiState.Success)?.data.orEmpty()
    val challengeQuestions = (challengeQuestionsState as? UiState.Success)?.data.orEmpty()

    val mins = pomodoroState.remainingSeconds.coerceAtLeast(0) / 60
    val secs = pomodoroState.remainingSeconds.coerceAtLeast(0) % 60
    val formattedClock = String.format(Locale.US, "%02d:%02d", mins, secs)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("challenges_screen")
    ) {
        if (!isTakingQuizLocal) {
            GlowingBorderCard(
                useVioletBackdrop = true,
                borderColors = listOf(GoldGlow.copy(alpha = 0.24f), SleekDarkBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.navChallenges,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Compact Inline Pomodoro Strip
                        Surface(
                            color = Color(0xFF0D1120).copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.26f)),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = strings.pomodoroTitle,
                                    tint = AmberSpark,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (pomodoroState.isFocusPhase) strings.pomodoroFocusPhase else strings.pomodoroBreakPhase,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberSpark,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { onSwitchPomodoroPhase(!pomodoroState.isFocusPhase) }
                                        .padding(horizontal = 2.dp, vertical = 4.dp)
                                )
                                Text(
                                    text = formattedClock,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                IconButton(
                                    onClick = onTogglePomodoroRun,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("pomodoro_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (pomodoroState.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (pomodoroState.isRunning) strings.pomodoroPause else strings.pomodoroStart,
                                        tint = AmberSpark,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onResetPomodoro,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = strings.pomodoroReset,
                                        tint = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        if (canManageQuestionBank) {
                            Surface(
                                onClick = { showQuestionBankDialog = true },
                                color = GoldGlow.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("open_question_bank_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LibraryAdd,
                                        contentDescription = strings.manageQuestionBankAction,
                                        tint = AmberSpark,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.manageQuestionBankAction,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AmberSpark
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = subTab == 0,
                        onClick = {
                            subTab = 0
                            isTakingQuizLocal = false
                            onQuizActiveChanged(false)
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.LocalFireDepartment,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(strings.challengeModeTitle) },
                        modifier = Modifier.testTag("challenges_subtab_12h")
                    )
                    FilterChip(
                        selected = subTab == 1,
                        onClick = { subTab = 1 },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Quiz,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(strings.navQuizzes) },
                        modifier = Modifier.testTag("challenges_subtab_quizzes")
                    )
                    FilterChip(
                        selected = subTab == 2,
                        onClick = {
                            subTab = 2
                            isTakingQuizLocal = false
                            onQuizActiveChanged(false)
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.EmojiEvents,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(strings.leaderboardTabTitle) },
                        modifier = Modifier.testTag("challenges_subtab_leaderboard")
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (subTab) {
                0 -> ForFunSectionView(
                    funPrefs = funPrefs,
                    pomodoroState = pomodoroState,
                    onTogglePomodoroRun = onTogglePomodoroRun,
                    onResetPomodoro = onResetPomodoro,
                    onSwitchPomodoroPhase = onSwitchPomodoroPhase,
                    onStartOrSyncFunRound = onStartOrSyncFunRound,
                    onRecordFunAnswer = onRecordFunAnswer,
                    courses = coursesList,
                    challengeQuestions = challengeQuestions,
                    userProfile = userProfile,
                    userRole = userRole,
                    showInlinePomodoro = false,
                    onNavigateToLeaderboard = { subTab = 2 }
                )
                1 -> QuizzesScreen(
                    currentUserId = currentUserId,
                    quizzesState = quizzesState,
                    attemptsState = attemptsState,
                    coursesState = coursesState,
                    departmentsState = departmentsState,
                    userRole = userRole,
                    userProfile = userProfile,
                    onCreateQuiz = onCreateQuiz,
                    onDeleteQuiz = onDeleteQuiz,
                    onSubmitAttempt = onSubmitAttempt,
                    onCancelForViolation = onCancelForViolation,
                    onResetCancelledAttempt = onResetCancelledAttempt,
                    onGradeAttempt = onGradeAttempt,
                    onLoadQuizImage = onLoadQuizImage,
                    onFetchAnswerKey = onFetchAnswerKey,
                    onQuizActiveChanged = { active ->
                        isTakingQuizLocal = active
                        onQuizActiveChanged(active)
                    }
                )
                else -> ChallengeLeaderboardView(
                    currentUserId = currentUserId,
                    userRole = userRole,
                    userProfile = userProfile,
                    funPrefs = funPrefs,
                    leaderboardState = leaderboardState,
                    departments = departmentsList
                )
            }
        }

        if (!isTakingQuizLocal && systemSettings.showsCreditsAt("CHALLENGES")) {
            UniCoreCreditsBanner(
                settings = systemSettings,
                placement = "CHALLENGES",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)
            )
        }
    }

    if (showQuestionBankDialog && canManageQuestionBank) {
        ChallengeQuestionBankDialog(
            userRole = userRole,
            userProfile = userProfile,
            courses = coursesList,
            challengeQuestions = challengeQuestions,
            aiChallengeGenState = aiChallengeGenState,
            onCreateQuestion = onCreateChallengeQuestion,
            onDeleteQuestion = onDeleteChallengeQuestion,
            onGenerateAiQuestions = onGenerateAiQuestions,
            onSaveGeneratedQuestions = onSaveGeneratedQuestions,
            onClearAiDrafts = onClearAiQuestionDrafts,
            onDismiss = { showQuestionBankDialog = false }
        )
    }
}
