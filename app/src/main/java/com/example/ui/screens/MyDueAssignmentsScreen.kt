package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.AssignmentSubmission
import com.example.data.model.Course
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.formatAssignmentCountdown
import com.example.data.preferences.AppLanguage
import com.example.security.InputValidator
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.UiState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private enum class AssignmentFilterTab { ALL, PENDING, DONE, GRADED }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyDueAssignmentsScreen(
    currentUserId: String,
    userRole: UserRole,
    userProfile: UserProfile?,
    assignmentsState: UiState<List<AssignmentItem>>,
    submissionsState: UiState<List<AssignmentSubmission>> = UiState.Success(emptyList()),
    coursesState: UiState<List<Course>>,
    departmentsState: UiState<List<AcademicDepartment>>,
    onToggleCompleted: (String) -> Unit,
    onCreateAssignment: (
        title: String,
        description: String,
        dueAtMillis: Long,
        maxPoints: Int,
        courseId: String?,
        courseTitle: String?,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        attachmentUri: Uri?,
        videoUrl: String?
    ) -> Unit,
    onSubmitAssignmentWork: (AssignmentItem, String, Uri?) -> Unit = { _, _, _ -> },
    onGradeSubmission: (AssignmentSubmission, Int, String) -> Unit = { _, _, _ -> },
    onDeleteAssignment: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val canManage = userRole != UserRole.STUDENT
    val completedIds = remember(userProfile?.completedAssignmentIds) {
        userProfile?.completedAssignmentIds?.toSet() ?: emptySet()
    }
    val allSubmissions = (submissionsState as? UiState.Success)?.data.orEmpty()
    val rawCourses = (coursesState as? UiState.Success)?.data.orEmpty()
    val courses = remember(rawCourses, userProfile, userRole) {
        if (userRole == UserRole.DOCTOR) {
            rawCourses.filter { c ->
                AcademicScopeFilter.canManageAcademicItem(userProfile, userRole, c.id, c.departmentId, c.academicYear)
            }
        } else {
            rawCourses
        }
    }
    val rawDepartments = (departmentsState as? UiState.Success)?.data.orEmpty()
    val departments = remember(rawDepartments, userProfile, userRole) {
        if (userRole == UserRole.DOCTOR && AcademicScopeFilter.hasDoctorScope(userProfile)) {
            val deptIds = userProfile?.assignedDepartmentIds.orEmpty().toSet()
            val years = userProfile?.assignedYears.orEmpty()
            rawDepartments
                .filter { deptIds.isEmpty() || it.id in deptIds }
                .map { dept ->
                    if (years.isEmpty()) dept
                    else dept.copy(years = dept.years.filter { yr -> years.any { it.equals(yr, ignoreCase = true) } })
                }
        } else {
            rawDepartments
        }
    }

    var filterTab by remember { mutableStateOf(AssignmentFilterTab.ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var assignmentToSubmit by remember { mutableStateOf<AssignmentItem?>(null) }
    var assignmentToGrade by remember { mutableStateOf<AssignmentItem?>(null) }
    var selectedDeptFilterId by remember { mutableStateOf<String?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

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

    val openBase64Attachment: (String?, String?, String?) -> Unit = { name, mime, b64 ->
        if (!b64.isNullOrBlank()) {
            runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val safeName = (name?.replace(Regex("[^A-Za-z0-9._-]"), "_") ?: "attachment.pdf")
                    .ifBlank { "attachment.pdf" }
                val cacheFolder = File(context.cacheDir, "shared_attachments").apply { mkdirs() }
                val targetFile = File(cacheFolder, safeName)
                targetFile.writeBytes(bytes)
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile
                )
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, mime ?: "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(viewIntent)
            }.onFailure {
                Toast.makeText(
                    context,
                    if (isArabic) "لا يوجد تطبيق لفتح هذا الملف" else "Unable to open attachment.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "assignments_header") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.assignmentsTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.assignmentsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canManage) {
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.testTag("add_assignment_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.addAssignmentAction)
                        }
                    }
                }
            }
        }

        item(key = "assignments_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterTab == AssignmentFilterTab.ALL,
                        onClick = { filterTab = AssignmentFilterTab.ALL },
                        label = { Text(strings.allAssignmentsFilter) },
                        modifier = Modifier.testTag("filter_assignments_all")
                    )
                    FilterChip(
                        selected = filterTab == AssignmentFilterTab.PENDING,
                        onClick = { filterTab = AssignmentFilterTab.PENDING },
                        label = { Text(strings.pendingAssignmentsFilter) },
                        modifier = Modifier.testTag("filter_assignments_pending")
                    )
                    FilterChip(
                        selected = filterTab == AssignmentFilterTab.DONE,
                        onClick = { filterTab = AssignmentFilterTab.DONE },
                        label = { Text(strings.doneAssignmentsFilter) },
                        modifier = Modifier.testTag("filter_assignments_done")
                    )
                    FilterChip(
                        selected = filterTab == AssignmentFilterTab.GRADED,
                        onClick = { filterTab = AssignmentFilterTab.GRADED },
                        label = { Text(strings.gradedAssignmentsFilter) },
                        modifier = Modifier.testTag("filter_assignments_graded")
                    )
                }

                if (canManage && departments.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedDeptFilterId == null,
                            onClick = { selectedDeptFilterId = null },
                            label = { Text(strings.allDepartments) }
                        )
                        departments.forEach { dept ->
                            FilterChip(
                                selected = selectedDeptFilterId == dept.id,
                                onClick = {
                                    selectedDeptFilterId = if (selectedDeptFilterId == dept.id) null else dept.id
                                },
                                label = { Text(dept.name) }
                            )
                        }
                    }
                }
            }
        }

        when (assignmentsState) {
            is UiState.Loading -> item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item { ErrorBannerCard(assignmentsState.message) }
            is UiState.Success -> {
                val scopedList = assignmentsState.data.filter { item ->
                    val inUserScope = AcademicScopeFilter.matchesStudentScope(
                        userProfile = userProfile,
                        userRole = userRole,
                        itemDeptId = item.departmentId,
                        itemDeptName = item.departmentName,
                        itemYear = item.academicYear,
                        itemSection = item.sectionName,
                        itemCourseId = item.courseId
                    )
                    val matchesAdminDept = selectedDeptFilterId == null || item.departmentId == selectedDeptFilterId
                    val itemSubs = allSubmissions.filter { it.assignmentId == item.id }
                    val mySubmission = itemSubs.firstOrNull { it.userId == currentUserId }
                    val isDone = item.id in completedIds || mySubmission != null
                    val hasGraded = if (userRole == UserRole.STUDENT) {
                        mySubmission?.status == "GRADED"
                    } else {
                        itemSubs.any { it.status == "GRADED" }
                    }
                    val matchesTab = when (filterTab) {
                        AssignmentFilterTab.ALL -> true
                        AssignmentFilterTab.PENDING -> !isDone
                        AssignmentFilterTab.DONE -> isDone
                        AssignmentFilterTab.GRADED -> hasGraded
                    }
                    inUserScope && matchesAdminDept && matchesTab
                }

                if (scopedList.isEmpty()) {
                    item(key = "assignments_empty") {
                        EmptyStateCard(
                            icon = Icons.Default.Assignment,
                            title = strings.noAssignmentsTitle,
                            subtitle = strings.noAssignmentsSub
                        )
                    }
                } else {
                    items(scopedList, key = { it.id }) { item ->
                        val itemSubs = allSubmissions.filter { it.assignmentId == item.id }
                        val mySubmission = itemSubs.firstOrNull { it.userId == currentUserId }
                        val isDone = item.id in completedIds || mySubmission != null
                        val isOverdue = !isDone && item.dueAtMillis > 0L && item.dueAtMillis < nowMillis
                        val isDueSoon = !isDone && !isOverdue && item.dueAtMillis > nowMillis &&
                            (item.dueAtMillis - nowMillis) <= 24 * 60 * 60 * 1000L
                        val canManageItem = AcademicScopeFilter.canManageAcademicItem(
                            userProfile = userProfile,
                            userRole = userRole,
                            itemCourseId = item.courseId,
                            itemDeptId = item.departmentId,
                            itemYear = item.academicYear
                        )

                        AssignmentCard(
                            item = item,
                            userRole = userRole,
                            mySubmission = mySubmission,
                            submissionsCount = itemSubs.size,
                            nowMillis = nowMillis,
                            isDone = isDone,
                            isOverdue = isOverdue,
                            isDueSoon = isDueSoon,
                            canManageItem = canManageItem,
                            onToggleDone = { onToggleCompleted(item.id) },
                            onOpenLink = openHttps,
                            onOpenAttachment = {
                                openBase64Attachment(item.attachmentName, item.attachmentMimeType, item.attachmentBase64)
                            },
                            onOpenSubmit = { assignmentToSubmit = item },
                            onOpenGradeList = { assignmentToGrade = item },
                            onDelete = { onDeleteAssignment(item.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateAssignmentDialog(
            courses = courses,
            departments = departments,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, desc, dueMs, maxPts, course, dept, year, section, uri, videoUrl ->
                onCreateAssignment(
                    title,
                    desc,
                    dueMs,
                    maxPts,
                    course?.id,
                    course?.title,
                    dept?.id,
                    dept?.name,
                    year,
                    section,
                    uri,
                    videoUrl
                )
                showCreateDialog = false
            }
        )
    }

    assignmentToSubmit?.let { targetAssignment ->
        val existing = allSubmissions.firstOrNull {
            it.assignmentId == targetAssignment.id && it.userId == currentUserId
        }
        SubmitAssignmentDialog(
            assignment = targetAssignment,
            existingSubmission = existing,
            onDismiss = { assignmentToSubmit = null },
            onSubmit = { answer, uri ->
                onSubmitAssignmentWork(targetAssignment, answer, uri)
                assignmentToSubmit = null
            }
        )
    }

    assignmentToGrade?.let { targetAssignment ->
        val subs = allSubmissions.filter { it.assignmentId == targetAssignment.id }
        GradeSubmissionsDialog(
            assignment = targetAssignment,
            submissions = subs,
            onOpenAttachment = { sub ->
                openBase64Attachment(sub.attachmentName, sub.attachmentMimeType, sub.attachmentBase64)
            },
            onGrade = onGradeSubmission,
            onDismiss = { assignmentToGrade = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignmentCard(
    item: AssignmentItem,
    userRole: UserRole,
    mySubmission: AssignmentSubmission?,
    submissionsCount: Int,
    nowMillis: Long,
    isDone: Boolean,
    isOverdue: Boolean,
    isDueSoon: Boolean,
    canManageItem: Boolean,
    onToggleDone: () -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenAttachment: () -> Unit,
    onOpenSubmit: () -> Unit,
    onOpenGradeList: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val dueText = remember(item.dueAtMillis) {
        if (item.dueAtMillis > 0L) {
            SimpleDateFormat("MMM d • hh:mm a", Locale.getDefault()).format(Date(item.dueAtMillis))
        } else {
            ""
        }
    }
    val countdownText = remember(item.dueAtMillis, nowMillis, isArabic, isDone) {
        if (item.dueAtMillis > 0L && !isDone) {
            formatAssignmentCountdown(item.dueAtMillis, nowMillis, isArabic)
        } else {
            ""
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("assignment_card_${item.id}"),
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = item.courseTitle?.takeIf { it.isNotBlank() } ?: "UniCore",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "${item.maxPoints} ${if (isArabic) "درجة" else "pts"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    val statusColor = when {
                        mySubmission?.status == "GRADED" -> MaterialTheme.colorScheme.secondaryContainer
                        isDone -> MaterialTheme.colorScheme.secondaryContainer
                        isOverdue -> MaterialTheme.colorScheme.errorContainer
                        isDueSoon -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val statusLabel = when {
                        mySubmission?.status == "GRADED" -> strings.gradedStatusLabel
                        mySubmission != null -> strings.submittedStatusLabel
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

                    val scopeMeta = listOfNotNull(item.departmentName, item.academicYear, item.sectionName)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    if (scopeMeta.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = scopeMeta,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (canManageItem) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_assignment_${item.id}")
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

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
            )

            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (dueText.isNotBlank() || countdownText.isNotBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (dueText.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    if (countdownText.isNotBlank()) {
                        Surface(
                            color = when {
                                isOverdue -> MaterialTheme.colorScheme.errorContainer
                                isDueSoon -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "⏳ $countdownText",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isOverdue -> MaterialTheme.colorScheme.onErrorContainer
                                    isDueSoon -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (mySubmission != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (mySubmission.status == "GRADED" && mySubmission.score != null) {
                                "${strings.scoreLabel}: ${mySubmission.score} / ${item.maxPoints}"
                            } else {
                                strings.submittedStatusLabel
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!mySubmission.feedback.isNullOrBlank()) {
                            Text(
                                text = "${strings.feedbackLabel}: ${mySubmission.feedback}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (userRole == UserRole.STUDENT) {
                    Button(
                        onClick = onOpenSubmit,
                        modifier = Modifier.testTag("submit_assignment_${item.id}")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            if (mySubmission != null) strings.resubmitAssignmentAction else strings.submitAssignmentAction
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onToggleDone,
                    modifier = Modifier.testTag("toggle_done_assignment_${item.id}")
                ) {
                    Icon(
                        imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(if (isDone) strings.markPendingAction else strings.markDoneAction)
                }

                if (!item.attachmentBase64.isNullOrBlank()) {
                    OutlinedButton(onClick = onOpenAttachment) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = item.attachmentName ?: strings.downloadAndOpenFile,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                item.videoUrl?.takeIf { it.isNotBlank() }?.let { videoUrl ->
                    OutlinedButton(onClick = { onOpenLink(videoUrl) }) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(strings.watchVideoAction, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (canManageItem) {
                    FilledTonalButton(
                        onClick = onOpenGradeList,
                        modifier = Modifier.testTag("grade_assignment_${item.id}")
                    ) {
                        Icon(Icons.Default.Grade, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("${strings.viewSubmissionsAction} ($submissionsCount)")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateAssignmentDialog(
    courses: List<Course>,
    departments: List<AcademicDepartment>,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String,
        dueAtMillis: Long,
        maxPoints: Int,
        course: Course?,
        dept: AcademicDepartment?,
        year: String?,
        section: String?,
        attachmentUri: Uri?,
        videoUrl: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var hoursAheadText by remember { mutableStateOf("48") }
    var maxPointsText by remember { mutableStateOf("100") }
    var selectedCourseId by remember { mutableStateOf<String?>(null) }
    var selectedDeptId by remember { mutableStateOf<String?>(null) }
    var selectedYear by remember { mutableStateOf<String?>(null) }
    var sectionName by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) attachmentUri = uri
    }

    val selectedCourse = courses.firstOrNull { it.id == selectedCourseId }
    val selectedDept = departments.firstOrNull { it.id == selectedDeptId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addAssignmentAction) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.courseTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("assignment_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.courseDescLabel) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("assignment_desc_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hoursAheadText,
                        onValueChange = { hoursAheadText = it.filter(Char::isDigit).take(4) },
                        label = { Text(strings.dueHoursFromNowLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("assignment_hours_input")
                    )
                    OutlinedTextField(
                        value = maxPointsText,
                        onValueChange = { maxPointsText = it.filter(Char::isDigit).take(4) },
                        label = { Text(strings.maxPointsLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("assignment_max_points_input")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = {
                            filePicker.launch(arrayOf("application/pdf", "image/png", "image/jpeg"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = attachmentUri?.lastPathSegment ?: strings.attachFileOptional,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (attachmentUri != null) {
                        IconButton(onClick = { attachmentUri = null }) {
                            Icon(Icons.Default.Close, contentDescription = strings.clearLabel)
                        }
                    }
                }
                if (courses.isNotEmpty()) {
                    Text(strings.selectCourseLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedCourseId == null,
                            onClick = { selectedCourseId = null },
                            label = { Text(strings.unassignedDept) }
                        )
                        courses.take(12).forEach { c ->
                            FilterChip(
                                selected = selectedCourseId == c.id,
                                onClick = {
                                    selectedCourseId = c.id
                                    selectedDeptId = c.departmentId
                                    selectedYear = c.academicYear?.takeUnless { it.equals("ALL", ignoreCase = true) }
                                },
                                label = { Text(c.title) }
                            )
                        }
                    }
                }
                if (departments.isNotEmpty()) {
                    Text(strings.selectDepartmentLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedDeptId == null,
                            onClick = {
                                selectedDeptId = null
                                selectedYear = null
                            },
                            label = { Text(strings.allDepartments) }
                        )
                        departments.forEach { dept ->
                            FilterChip(
                                selected = selectedDeptId == dept.id,
                                onClick = {
                                    selectedDeptId = dept.id
                                    selectedYear = null
                                },
                                label = { Text(dept.name) }
                            )
                        }
                    }
                    val years = selectedDept?.years.orEmpty()
                    if (years.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedYear == null,
                                onClick = { selectedYear = null },
                                label = { Text(strings.allYears) }
                            )
                            years.forEach { yr ->
                                FilterChip(
                                    selected = selectedYear == yr,
                                    onClick = { selectedYear = yr },
                                    label = { Text(yr) }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    label = { Text(strings.sectionLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = videoUrl,
                    onValueChange = { videoUrl = it },
                    label = { Text(strings.videoUrlLabel) },
                    placeholder = { Text("https://youtube.com/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hrs = (hoursAheadText.toLongOrNull() ?: 48L).coerceIn(1L, 720L)
                    val pts = (maxPointsText.toIntOrNull() ?: 100).coerceIn(1, 1000)
                    val dueMs = System.currentTimeMillis() + hrs * 3_600_000L
                    onConfirm(
                        title,
                        description,
                        dueMs,
                        pts,
                        selectedCourse,
                        selectedDept,
                        selectedYear,
                        sectionName.trim().ifBlank { null },
                        attachmentUri,
                        videoUrl.trim().ifBlank { null }
                    )
                },
                enabled = title.trim().length >= 2,
                modifier = Modifier.testTag("confirm_create_assignment")
            ) {
                Text(strings.publishAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@Composable
private fun SubmitAssignmentDialog(
    assignment: AssignmentItem,
    existingSubmission: AssignmentSubmission?,
    onDismiss: () -> Unit,
    onSubmit: (String, Uri?) -> Unit
) {
    val strings = LocalAppStrings.current
    var answerText by remember(assignment.id) { mutableStateOf(existingSubmission?.answerText.orEmpty()) }
    var attachmentUri by remember(assignment.id) { mutableStateOf<Uri?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) attachmentUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(strings.submitAssignmentAction, fontWeight = FontWeight.Bold)
                Text(
                    text = assignment.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = answerText,
                    onValueChange = { answerText = it },
                    label = { Text(strings.answerTextLabel) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("submit_assignment_answer_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = {
                            filePicker.launch(arrayOf("application/pdf", "image/png", "image/jpeg"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = attachmentUri?.lastPathSegment
                                ?: existingSubmission?.attachmentName
                                ?: strings.attachFileOptional,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (attachmentUri != null) {
                        IconButton(onClick = { attachmentUri = null }) {
                            Icon(Icons.Default.Close, contentDescription = strings.clearLabel)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(answerText, attachmentUri) },
                enabled = answerText.isNotBlank() || attachmentUri != null,
                modifier = Modifier.testTag("confirm_submit_assignment")
            ) {
                Text(strings.sendAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@Composable
private fun GradeSubmissionsDialog(
    assignment: AssignmentItem,
    submissions: List<AssignmentSubmission>,
    onOpenAttachment: (AssignmentSubmission) -> Unit,
    onGrade: (AssignmentSubmission, Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    var selectedSubmissionId by remember(submissions) {
        mutableStateOf(submissions.firstOrNull()?.id)
    }
    val selected = submissions.firstOrNull { it.id == selectedSubmissionId }
    var scoreText by remember(selected?.id) {
        mutableStateOf((selected?.score ?: assignment.maxPoints).toString())
    }
    var feedbackText by remember(selected?.id) {
        mutableStateOf(selected?.feedback.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(strings.viewSubmissionsAction, fontWeight = FontWeight.Bold)
                Text(
                    text = "${assignment.title} (${assignment.maxPoints} ${if (isArabic) "درجة" else "pts"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            if (submissions.isEmpty()) {
                Text(
                    text = if (isArabic) "لا توجد تسليمات من الطلاب حتى الآن." else "No student submissions yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    submissions.forEach { sub ->
                        val isSelected = sub.id == selected?.id
                        Surface(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSubmissionId = sub.id }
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
                                        text = sub.studentName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (sub.status == "GRADED" && sub.score != null) {
                                            "${sub.score}/${assignment.maxPoints}"
                                        } else {
                                            strings.submittedStatusLabel
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (sub.answerText.isNotBlank()) {
                                    Text(
                                        text = sub.answerText,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (!sub.attachmentBase64.isNullOrBlank()) {
                                    TextButton(onClick = { onOpenAttachment(sub) }) {
                                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(sub.attachmentName ?: strings.downloadAndOpenFile)
                                    }
                                }
                            }
                        }
                    }

                    if (selected != null) {
                        OutlinedTextField(
                            value = scoreText,
                            onValueChange = { scoreText = it.filter(Char::isDigit).take(4) },
                            label = { Text("${strings.scoreLabel} (0 - ${assignment.maxPoints})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("grade_score_input")
                        )
                        OutlinedTextField(
                            value = feedbackText,
                            onValueChange = { feedbackText = it },
                            label = { Text(strings.feedbackLabel) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("grade_feedback_input")
                        )
                        Button(
                            onClick = {
                                val safeScore = (scoreText.toIntOrNull() ?: 0)
                                    .coerceIn(0, assignment.maxPoints.toInt().coerceAtLeast(1))
                                onGrade(selected, safeScore, feedbackText)
                            },
                            modifier = Modifier.fillMaxWidth().testTag("confirm_save_grade")
                        ) {
                            Text(strings.saveGradeAction)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}
