package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.Course
import com.example.data.model.Quiz
import com.example.data.model.QuizAnswerKey
import com.example.data.model.QuizAttempt
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.UserPreferences
import com.example.ui.components.GlowingBorderCard
import com.example.ui.components.UniCoreCreditsBanner
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.SleekDarkBorder
import com.example.ui.viewmodel.PomodoroUiState
import com.example.ui.viewmodel.UiState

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
    onStartOrSyncFunRound: (Long, List<String>, Boolean) -> Unit,
    onRecordFunAnswer: (Long, String, Boolean, Int, Int, Int) -> Unit,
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
    var subTab by rememberSaveable { mutableIntStateOf(initialSubTab) } // 0 = 12h Challenge, 1 = Quizzes
    var isTakingQuizLocal by remember { mutableStateOf(false) }
    LaunchedEffect(initialSubTab) {
        subTab = initialSubTab
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("challenges_screen")
    ) {
        GlowingBorderCard(
            useVioletBackdrop = true,
            borderColors = listOf(GoldGlow.copy(alpha = 0.24f), SleekDarkBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = strings.navChallenges,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            Text(
                text = "${strings.forFunTitle} • ${strings.quizzesTitle}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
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
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (subTab == 0) {
                ForFunSectionView(
                    funPrefs = funPrefs,
                    pomodoroState = pomodoroState,
                    onTogglePomodoroRun = onTogglePomodoroRun,
                    onResetPomodoro = onResetPomodoro,
                    onSwitchPomodoroPhase = onSwitchPomodoroPhase,
                    onStartOrSyncFunRound = onStartOrSyncFunRound,
                    onRecordFunAnswer = onRecordFunAnswer
                )
            } else {
                QuizzesScreen(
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
            }
        }

        if (!isTakingQuizLocal && systemSettings.showsCreditsAt("CHALLENGES")) {
            UniCoreCreditsBanner(
                settings = systemSettings,
                placement = "CHALLENGES",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
            )
        }
    }
}
