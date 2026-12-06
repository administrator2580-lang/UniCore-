package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.ChallengeQuestion
import com.example.data.model.Course
import com.example.data.model.LeaderboardCalculator
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LeaderboardScope
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AiTutorRepository
import com.example.ui.components.GlowingBorderCard
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.OrangeFlame
import com.example.ui.theme.SleekDarkBorder
import com.example.ui.viewmodel.AiChallengeGenState
import com.example.ui.viewmodel.UiState

@Composable
fun ChallengeLeaderboardView(
    currentUserId: String,
    userRole: UserRole,
    userProfile: UserProfile?,
    funPrefs: UserPreferences,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    departments: List<AcademicDepartment>
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    val isStaff = userRole != UserRole.STUDENT

    var scope by remember(userRole) {
        mutableStateOf(if (isStaff) LeaderboardScope.ALL else LeaderboardScope.SECTION)
    }
    var expandedAll by remember { mutableStateOf(false) }
    var staffDeptId by remember { mutableStateOf<String?>(null) }
    var staffYear by remember { mutableStateOf<String?>(null) }

    val entries = (leaderboardState as? UiState.Success)?.data.orEmpty()
    val ranked = remember(entries, userProfile, userRole, scope, staffDeptId, staffYear) {
        LeaderboardCalculator.filterAndRank(
            entries = entries,
            userProfile = userProfile,
            userRole = userRole,
            scope = scope,
            staffDepartmentId = staffDeptId,
            staffAcademicYear = staffYear
        )
    }

    val myRow = remember(ranked, currentUserId) {
        ranked.firstOrNull { it.entry.userId == currentUserId }
    }
    val visibleRows = remember(ranked, expandedAll) {
        if (expandedAll || ranked.size <= 5) ranked else ranked.take(5)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("challenge_leaderboard_view"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isStaff) {
                        FilterChip(
                            selected = scope == LeaderboardScope.SECTION,
                            onClick = { scope = LeaderboardScope.SECTION },
                            label = { Text(strings.leaderboardSectionScope) },
                            modifier = Modifier.testTag("leaderboard_scope_section")
                        )
                        FilterChip(
                            selected = scope == LeaderboardScope.YEAR,
                            onClick = { scope = LeaderboardScope.YEAR },
                            label = { Text(strings.leaderboardYearScope) },
                            modifier = Modifier.testTag("leaderboard_scope_year")
                        )
                    } else {
                        FilterChip(
                            selected = scope == LeaderboardScope.ALL && staffDeptId == null && staffYear == null,
                            onClick = {
                                scope = LeaderboardScope.ALL
                                staffDeptId = null
                                staffYear = null
                            },
                            label = { Text(strings.leaderboardAllScope) }
                        )
                        departments.forEach { dept ->
                            FilterChip(
                                selected = staffDeptId == dept.id,
                                onClick = {
                                    scope = LeaderboardScope.YEAR
                                    staffDeptId = if (staffDeptId == dept.id) null else dept.id
                                    staffYear = null
                                },
                                label = { Text(dept.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                if (isStaff && staffDeptId != null) {
                    val selectedDept = departments.firstOrNull { it.id == staffDeptId }
                    val years = selectedDept?.years.orEmpty()
                    if (years.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = staffYear == null,
                                onClick = { staffYear = null },
                                label = { Text(if (isAr) "كل الفرق" else "All Years") }
                            )
                            years.forEach { yr ->
                                FilterChip(
                                    selected = staffYear == yr,
                                    onClick = { staffYear = if (staffYear == yr) null else yr },
                                    label = { Text(yr) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (userRole == UserRole.STUDENT) {
            item {
                GlowingBorderCard(
                    useVioletBackdrop = true,
                    borderColors = listOf(GoldGlow.copy(alpha = 0.45f), OrangeFlame.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("leaderboard_my_rank_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = strings.myRankTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberSpark,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = userProfile?.displayName?.ifBlank { strings.roleStudent } ?: strings.roleStudent,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOfNotNull(
                                userProfile?.academicYear,
                                userProfile?.sectionName
                            ).filter { it.isNotBlank() }.joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (myRow != null) "#${myRow.rank}" else "—",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFDE047)
                            )
                            val displayXp = maxOf(myRow?.entry?.totalXp ?: 0, funPrefs.funXp)
                            val displayStreak = maxOf(myRow?.entry?.streakCount ?: 0, funPrefs.funStreak)
                            Text(
                                text = "$displayXp XP • $displayStreak 🔥",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        when (leaderboardState) {
            is UiState.Loading -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = leaderboardState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (ranked.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, SleekDarkBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = AmberSpark,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = strings.leaderboardEmpty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(visibleRows, key = { it.entry.userId }) { row ->
                        val isMe = row.entry.userId == currentUserId
                        val medalColor = when (row.rank) {
                            1 -> Color(0xFFFDE047) // Gold
                            2 -> Color(0xFFCBD5E1) // Silver
                            3 -> Color(0xFFF59E0B) // Bronze
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val cardBorder = when {
                            isMe -> BorderStroke(1.5.dp, AmberSpark)
                            row.rank == 1 -> BorderStroke(1.2.dp, Color(0xFFFDE047).copy(alpha = 0.55f))
                            row.rank == 2 -> BorderStroke(1.dp, Color(0xFFCBD5E1).copy(alpha = 0.45f))
                            row.rank == 3 -> BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f))
                            else -> BorderStroke(1.dp, SleekDarkBorder)
                        }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (row.rank <= 3 || isMe) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (row.rank <= 3) medalColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, medalColor.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (row.rank <= 3) {
                                            Icon(
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = null,
                                                tint = medalColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = "#${row.rank}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = medalColor
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = row.entry.displayName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isMe || row.rank <= 3) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isMe) {
                                            Surface(
                                                color = GoldGlow.copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = if (isAr) "أنت" else "You",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AmberSpark,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    val subtitle = listOfNotNull(
                                        row.entry.academicYear,
                                        row.entry.sectionName
                                    ).filter { it.isNotBlank() }.joinToString(" • ")
                                    if (subtitle.isNotBlank()) {
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${row.entry.totalXp} XP",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AmberSpark
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = OrangeFlame,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "${row.entry.streakCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (ranked.size > 5) {
                        item {
                            OutlinedButton(
                                onClick = { expandedAll = !expandedAll },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("leaderboard_expand_toggle")
                            ) {
                                Icon(
                                    imageVector = if (expandedAll) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = if (expandedAll) {
                                        strings.showLessRankings
                                    } else {
                                        "${strings.showMoreRankings} (${ranked.size})"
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
fun ChallengeQuestionBankDialog(
    userRole: UserRole,
    userProfile: UserProfile?,
    courses: List<Course>,
    challengeQuestions: List<ChallengeQuestion>,
    aiChallengeGenState: AiChallengeGenState,
    onCreateQuestion: (Course, String, List<String>, Int, String) -> Unit,
    onDeleteQuestion: (ChallengeQuestion) -> Unit,
    onGenerateAiQuestions: (Course, Int) -> Unit,
    onSaveGeneratedQuestions: (Course, List<AiTutorRepository.GeneratedChallengeDraft>) -> Unit,
    onClearAiDrafts: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC

    val manageableCourses = remember(courses, userRole, userProfile) {
        when (userRole) {
            UserRole.SUPER_ADMIN -> courses
            UserRole.DOCTOR -> courses.filter { c ->
                AcademicScopeFilter.matchesDoctorScope(
                    userProfile = userProfile,
                    itemCourseId = c.id,
                    itemDeptId = c.departmentId,
                    itemYear = c.academicYear
                )
            }
            else -> emptyList()
        }
    }

    var selectedCourseId by remember(manageableCourses) {
        mutableStateOf(manageableCourses.firstOrNull()?.id.orEmpty())
    }
    val selectedCourse = manageableCourses.firstOrNull { it.id == selectedCourseId } ?: manageableCourses.firstOrNull()

    var modeTab by remember { mutableIntStateOf(0) } // 0 = Manual, 1 = AI Generate
    var questionPrompt by remember { mutableStateOf("") }
    var opt1 by remember { mutableStateOf("") }
    var opt2 by remember { mutableStateOf("") }
    var opt3 by remember { mutableStateOf("") }
    var opt4 by remember { mutableStateOf("") }
    var correctIdx by remember { mutableIntStateOf(0) }
    var explanationInput by remember { mutableStateOf("") }
    var aiCount by remember { mutableIntStateOf(4) }

    val editableDrafts = remember { mutableStateListOf<AiTutorRepository.GeneratedChallengeDraft>() }
    LaunchedEffect(aiChallengeGenState) {
        editableDrafts.clear()
        if (aiChallengeGenState is AiChallengeGenState.Ready) {
            editableDrafts.addAll(aiChallengeGenState.drafts)
        }
    }

    val savedForCourse = remember(challengeQuestions, selectedCourse, manageableCourses) {
        val allowedCourseIds = manageableCourses.map { it.id }.toSet()
        challengeQuestions.filter { q ->
            if (selectedCourse != null) q.courseId == selectedCourse.id
            else q.courseId in allowedCourseIds || userRole == UserRole.SUPER_ADMIN
        }
    }

    AlertDialog(
        onDismissRequest = {
            onClearAiDrafts()
            onDismiss()
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.questionBankTitle, fontWeight = FontWeight.Bold)
                IconButton(
                    onClick = {
                        onClearAiDrafts()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.Default.Close, contentDescription = if (isAr) "إغلاق" else "Close")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (manageableCourses.isEmpty()) {
                    Text(
                        text = if (isAr) "لا توجد مقررات مسندة لإدارة الأسئلة لها حالياً." else "No scoped courses available.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        manageableCourses.forEach { course ->
                            FilterChip(
                                selected = selectedCourse?.id == course.id,
                                onClick = { selectedCourseId = course.id },
                                label = { Text(course.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = modeTab == 0,
                            onClick = { modeTab = 0 },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(strings.addManualQuestionTab) },
                            modifier = Modifier.testTag("question_bank_manual_tab")
                        )
                        FilterChip(
                            selected = modeTab == 1,
                            onClick = { modeTab = 1 },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(strings.generateAiQuestionsTab) },
                            modifier = Modifier.testTag("question_bank_ai_tab")
                        )
                    }

                    if (modeTab == 0 && selectedCourse != null) {
                        OutlinedTextField(
                            value = questionPrompt,
                            onValueChange = { questionPrompt = it },
                            label = { Text(strings.questionPromptInputLabel) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            maxLines = 4
                        )
                        OutlinedTextField(
                            value = opt1,
                            onValueChange = { opt1 = it },
                            label = { Text(if (isAr) "الاختيار 1" else "Option 1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = opt2,
                            onValueChange = { opt2 = it },
                            label = { Text(if (isAr) "الاختيار 2" else "Option 2") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = opt3,
                            onValueChange = { opt3 = it },
                            label = { Text(if (isAr) "الاختيار 3 (اختياري)" else "Option 3 (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = opt4,
                            onValueChange = { opt4 = it },
                            label = { Text(if (isAr) "الاختيار 4 (اختياري)" else "Option 4 (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val builtOptions = listOf(opt1, opt2, opt3, opt4).map { it.trim() }.filter { it.isNotBlank() }
                        if (builtOptions.size >= 2) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isAr) "الصحيح:" else "Correct:",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                builtOptions.forEachIndexed { idx, _ ->
                                    FilterChip(
                                        selected = correctIdx == idx,
                                        onClick = { correctIdx = idx },
                                        label = { Text("${idx + 1}") }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = explanationInput,
                            onValueChange = { explanationInput = it },
                            label = { Text(strings.explanationInputLabel) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            maxLines = 3
                        )

                        Button(
                            onClick = {
                                val opts = listOf(opt1, opt2, opt3, opt4).map { it.trim() }.filter { it.isNotBlank() }
                                if (questionPrompt.trim().length >= 5 && opts.size >= 2) {
                                    onCreateQuestion(
                                        selectedCourse,
                                        questionPrompt.trim(),
                                        opts,
                                        correctIdx.coerceIn(0, opts.lastIndex),
                                        explanationInput.trim()
                                    )
                                    questionPrompt = ""
                                    opt1 = ""
                                    opt2 = ""
                                    opt3 = ""
                                    opt4 = ""
                                    correctIdx = 0
                                    explanationInput = ""
                                }
                            },
                            enabled = questionPrompt.trim().length >= 5 && builtOptions.size >= 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_manual_challenge_question_button")
                        ) {
                            Text(strings.saveQuestionAction)
                        }
                    } else if (modeTab == 1 && selectedCourse != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isAr) "العدد:" else "Count:",
                                style = MaterialTheme.typography.labelMedium
                            )
                            listOf(3, 4, 5).forEach { cnt ->
                                FilterChip(
                                    selected = aiCount == cnt,
                                    onClick = { aiCount = cnt },
                                    label = { Text("$cnt") }
                                )
                            }
                        }

                        Button(
                            onClick = { onGenerateAiQuestions(selectedCourse, aiCount) },
                            enabled = aiChallengeGenState !is AiChallengeGenState.Loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generate_ai_challenge_questions_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.generateFromCourseBtn)
                        }

                        when (aiChallengeGenState) {
                            is AiChallengeGenState.Loading -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                            is AiChallengeGenState.Error -> {
                                Text(
                                    text = aiChallengeGenState.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            is AiChallengeGenState.Ready -> {
                                if (editableDrafts.isNotEmpty()) {
                                    editableDrafts.forEachIndexed { idx, draft ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${idx + 1}. ${draft.question}",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(onClick = { editableDrafts.removeAt(idx) }) {
                                                        Icon(Icons.Default.Delete, contentDescription = strings.deleteLabel, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                                Text(
                                                    text = "✓ ${draft.options.getOrNull(draft.correctIdx).orEmpty()}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = AmberSpark
                                                )
                                                Text(
                                                    text = draft.explanation,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    FilledTonalButton(
                                        onClick = {
                                            onSaveGeneratedQuestions(selectedCourse, editableDrafts.toList())
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("save_generated_questions_button")
                                    ) {
                                        Text("${strings.saveGeneratedQuestionsAction} (${editableDrafts.size})")
                                    }
                                }
                            }
                            AiChallengeGenState.Idle -> Unit
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = if (isAr) "الأسئلة المحفوظة (${savedForCourse.size})" else "Saved Questions (${savedForCourse.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    if (savedForCourse.isEmpty()) {
                        Text(
                            text = strings.noCurriculumQuestionsBankYet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        savedForCourse.forEach { q ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, SleekDarkBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = GoldGlow.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (q.sourceType == "AI_GENERATED") "AI" else if (isAr) "يدوي" else "Manual",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberSpark,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        IconButton(onClick = { onDeleteQuestion(q) }) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = strings.deleteLabel,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = q.question,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "✓ ${q.options.getOrNull(q.correctIdx).orEmpty()}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    if (q.explanation.isNotBlank()) {
                                        Text(
                                            text = q.explanation,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onClearAiDrafts()
                    onDismiss()
                }
            ) {
                Text(if (isAr) "إغلاق" else "Close")
            }
        }
    )
}
