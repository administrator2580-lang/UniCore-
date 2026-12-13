package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.Course
import com.example.data.model.DriveFolderLink
import com.example.data.model.DriveSyncedFile
import com.example.data.model.MaterialType
import com.example.data.model.Quiz
import com.example.data.model.QuizAttempt
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.security.InputValidator
import com.example.ui.components.UniCoreCreditsBanner
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.InAppFilePreview
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
fun CoursesScreen(
    coursesState: UiState<List<Course>>,
    departmentsState: UiState<List<AcademicDepartment>>,
    driveFoldersState: UiState<List<DriveFolderLink>>,
    driveFilesState: UiState<List<DriveSyncedFile>>,
    systemSettings: SystemSettings = SystemSettings(),
    isDriveRefreshing: Boolean,
    downloadedDriveFileIds: Set<String> = emptySet(),
    downloadingOfflineIds: Set<String> = emptySet(),
    isBatchDownloadingOffline: Boolean = false,
    openingCourseId: String?,
    openingDriveFileId: String?,
    userRole: UserRole,
    userProfile: UserProfile? = null,
    onCreateCourseWithFile: (String, String, String, MaterialType, Uri?, String?, String?, String?, String?, String?, String?) -> Unit,
    onUpdateCourseDetails: (String, String, String, String?, String?, String?, String?, String?, String?) -> Unit,
    onDeleteCourse: (String) -> Unit,
    onOpenCourseAttachment: (Course) -> Unit,
    onToggleFavoriteCourse: (String) -> Unit = {},
    onSaveDepartment: (String?, String, List<String>) -> Unit,
    onDeleteDepartment: (String) -> Unit,
    onLinkDriveFolder: (String, String, String?, String?, String?, String?) -> Unit,
    onUpdateDriveFolder: (String, String, String, String?, String?, String?, String?) -> Unit,
    onUnlinkDriveFolder: (String) -> Unit,
    onRefreshDrive: () -> Unit,
    onOpenDriveFile: (DriveSyncedFile) -> Unit,
    onSaveDriveFileOffline: (DriveSyncedFile) -> Unit = {},
    onRemoveDriveFileOffline: (DriveSyncedFile) -> Unit = {},
    onDownloadAllOffline: (List<DriveSyncedFile>) -> Unit = {},
    assignmentsState: UiState<List<AssignmentItem>> = UiState.Success(emptyList()),
    quizzesState: UiState<List<Quiz>> = UiState.Success(emptyList()),
    attemptsState: UiState<List<QuizAttempt>> = UiState.Success(emptyList()),
    attendanceSessionsState: UiState<List<AttendanceSession>> = UiState.Success(emptyList()),
    allAttendanceRecordsState: UiState<List<AttendanceRecord>> = UiState.Success(emptyList()),
    onToggleWatchedLecture: (String) -> Unit = {},
    onMarkLectureWatched: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var showStorageManagerDialog by remember { mutableStateOf(false) }
    var showDriveDialog by remember { mutableStateOf(false) }
    var editingDriveFolder by remember { mutableStateOf<DriveFolderLink?>(null) }
    var showDepartmentDialog by remember { mutableStateOf(false) }
    var editingDepartment by remember { mutableStateOf<AcademicDepartment?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<MaterialType?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selectedDepartmentId by remember { mutableStateOf<String?>(null) }
    var selectedYear by remember { mutableStateOf<String?>(null) }

    val canManage = userRole != UserRole.STUDENT
    val isGovernanceAdmin = userRole == UserRole.ADMIN || userRole == UserRole.SUPER_ADMIN
    val isSuperAdmin = userRole == UserRole.SUPER_ADMIN
    val favoriteIds = remember(userProfile?.favoriteCourseIds) {
        userProfile?.favoriteCourseIds?.toSet() ?: emptySet()
    }
    val watchedIds = remember(userProfile?.watchedLectureIds) {
        userProfile?.watchedLectureIds?.toSet() ?: emptySet()
    }
    val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
    val doctorScopedDepartments = remember(departments, userRole, userProfile) {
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
    val selectedDept = remember(departments, selectedDepartmentId) {
        departments.firstOrNull { it.id == selectedDepartmentId }
    }
    val allDriveFolders = (driveFoldersState as? UiState.Success)?.data.orEmpty()
    val visibleDriveFolders = remember(allDriveFolders, selectedDept, selectedYear, userProfile, userRole) {
        allDriveFolders.filter { folder ->
            val inStudentScope = AcademicScopeFilter.matchesStudentScope(
                userProfile = userProfile,
                userRole = userRole,
                itemDeptId = folder.departmentId,
                itemDeptName = folder.departmentName,
                itemYear = folder.academicYear,
                itemSection = folder.sectionName
            )
            val matchesDept = selectedDept == null ||
                folder.departmentId == selectedDept.id ||
                folder.departmentName.equals(selectedDept.name, ignoreCase = true)
            val matchesYear = selectedYear == null || folder.academicYear == selectedYear
            inStudentScope && matchesDept && matchesYear
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search + Compact Management Bar + Unified Single-Row Filters
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text(strings.searchCoursesHint) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )

            if (canManage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { showCreateDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_course_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(strings.publishCourse, maxLines = 1)
                    }
                    if (isGovernanceAdmin) {
                        FilledTonalButton(
                            onClick = {
                                editingDepartment = null
                                showDepartmentDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_department_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(strings.addDepartmentAction, maxLines = 1)
                        }
                        if (selectedDept != null) {
                            OutlinedButton(
                                onClick = {
                                    editingDepartment = selectedDept
                                    showDepartmentDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("edit_department_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(strings.editCourseAction, maxLines = 1)
                            }
                        }
                        if (departments.isEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    onSaveDepartment(
                                        null,
                                        "طاقة متجددة",
                                        listOf("الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة")
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("quick_renewable_dept_preset")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(strings.quickRenewablePreset, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Single Clean Horizontally Scrollable Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canManage && departments.isNotEmpty()) {
                    FilterChip(
                        selected = selectedDepartmentId == null,
                        onClick = {
                            selectedDepartmentId = null
                            selectedYear = null
                        },
                        label = { Text(strings.allDepartments) },
                        modifier = Modifier.testTag("dept_chip_all")
                    )
                    departments.forEach { dept ->
                        FilterChip(
                            selected = selectedDepartmentId == dept.id,
                            onClick = {
                                if (selectedDepartmentId == dept.id) {
                                    selectedDepartmentId = null
                                    selectedYear = null
                                } else {
                                    selectedDepartmentId = dept.id
                                    selectedYear = null
                                }
                            },
                            label = { Text(dept.name) },
                            modifier = Modifier.testTag("dept_chip_${dept.id}")
                        )
                    }
                    selectedDept?.years.orEmpty().forEach { yearLabel ->
                        FilterChip(
                            selected = selectedYear == yearLabel,
                            onClick = {
                                selectedYear = if (selectedYear == yearLabel) null else yearLabel
                            },
                            label = { Text(yearLabel) }
                        )
                    }
                }

                FilterChip(
                    selected = selectedFilter == null && !favoritesOnly,
                    onClick = {
                        selectedFilter = null
                        favoritesOnly = false
                    },
                    label = { Text(strings.allTypes) }
                )
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    leadingIcon = {
                        Icon(
                            imageVector = if (favoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text("${strings.favoritesFilter} (${favoriteIds.size})") },
                    modifier = Modifier.testTag("courses_favorites_filter")
                )
                MaterialType.entries.forEach { type ->
                    val typeLabel = when (type) {
                        MaterialType.FILE -> if (strings.language == AppLanguage.ARABIC) "ملفات" else "Files"
                        MaterialType.NOTES -> if (strings.language == AppLanguage.ARABIC) "ملاحظات" else "Notes"
                        MaterialType.PDF_LINK -> if (strings.language == AppLanguage.ARABIC) "روابط PDF" else "PDF Links"
                        MaterialType.ONEDRIVE_LINK -> "OneDrive"
                    }
                    FilterChip(
                        selected = selectedFilter == type,
                        onClick = { selectedFilter = if (selectedFilter == type) null else type },
                        label = { Text(typeLabel) }
                    )
                }
            }
        }

        val filteredCourses = when (coursesState) {
            is UiState.Success -> remember(coursesState.data, searchQuery, selectedFilter, selectedDept, selectedYear, favoritesOnly, favoriteIds, userProfile, userRole) {
                coursesState.data.filter { course ->
                    val matchesScope = AcademicScopeFilter.matchesStudentScope(
                        userProfile = userProfile,
                        userRole = userRole,
                        itemDeptId = course.departmentId,
                        itemDeptName = course.departmentName,
                        itemYear = course.academicYear,
                        itemSection = course.sectionName
                    )
                    val matchesFav = !favoritesOnly || course.id in favoriteIds
                    val matchesFilter = selectedFilter == null || course.materialType == selectedFilter?.name
                    val matchesDept = selectedDept == null ||
                        course.departmentId == selectedDept.id ||
                        course.departmentName.equals(selectedDept.name, ignoreCase = true)
                    val matchesYear = selectedYear == null || course.academicYear == selectedYear
                    val matchesQuery = searchQuery.isBlank() ||
                        course.title.contains(searchQuery.trim(), ignoreCase = true) ||
                        course.description.contains(searchQuery.trim(), ignoreCase = true) ||
                        (course.attachmentName?.contains(searchQuery.trim(), ignoreCase = true) == true) ||
                        (course.departmentName?.contains(searchQuery.trim(), ignoreCase = true) == true) ||
                        (course.academicYear?.contains(searchQuery.trim(), ignoreCase = true) == true)
                    matchesScope && matchesFav && matchesFilter && matchesDept && matchesYear && matchesQuery
                }
            }
            else -> emptyList()
        }

        val allowedFolderIds = remember(visibleDriveFolders) {
            visibleDriveFolders.map { it.folderId }.toSet()
        }
        val scopedDriveFilesState = when (driveFilesState) {
            is UiState.Success -> {
                val actualFiles = driveFilesState.data.filterNot { it.isSubFolder }
                if (userRole != UserRole.STUDENT && selectedDept == null && selectedYear == null) {
                    UiState.Success(actualFiles)
                } else {
                    UiState.Success(actualFiles.filter { it.folderId in allowedFolderIds })
                }
            }
            else -> driveFilesState
        }
        val hasVisibleLibraryFiles = (scopedDriveFilesState as? UiState.Success)?.data?.isNotEmpty() == true
        val showLibraryCard = isSuperAdmin || isDriveRefreshing || hasVisibleLibraryFiles ||
            (isSuperAdmin && driveFilesState is UiState.Error)

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (userRole == UserRole.STUDENT && !favoritesOnly) {
                item(key = "student_progress_dashboard") {
                    StudentProgressDashboardCard(
                        userProfile = userProfile,
                        systemSettings = systemSettings,
                        courses = (coursesState as? UiState.Success)?.data.orEmpty(),
                        assignments = (assignmentsState as? UiState.Success)?.data.orEmpty(),
                        quizzes = (quizzesState as? UiState.Success)?.data.orEmpty(),
                        attempts = (attemptsState as? UiState.Success)?.data.orEmpty(),
                        attendanceSessions = (attendanceSessionsState as? UiState.Success)?.data.orEmpty(),
                        attendanceRecords = (allAttendanceRecordsState as? UiState.Success)?.data.orEmpty()
                    )
                }
            }

            if (showLibraryCard && !favoritesOnly) {
                item(key = "study_library_card") {
                    StudyLibrarySectionCard(
                        hasConfiguredFolders = allDriveFolders.isNotEmpty(),
                        driveFilesState = scopedDriveFilesState,
                        isRefreshing = isDriveRefreshing,
                        downloadedDriveFileIds = downloadedDriveFileIds,
                        downloadingOfflineIds = downloadingOfflineIds,
                        isBatchDownloadingOffline = isBatchDownloadingOffline,
                        openingDriveFileId = openingDriveFileId,
                        isSuperAdmin = isSuperAdmin,
                        searchQuery = searchQuery,
                        onOpenStorageManager = { showStorageManagerDialog = true },
                        onRefreshDrive = onRefreshDrive,
                        onOpenDriveFile = onOpenDriveFile,
                        onSaveDriveFileOffline = onSaveDriveFileOffline,
                        onRemoveDriveFileOffline = onRemoveDriveFileOffline,
                        onDownloadAllOffline = onDownloadAllOffline
                    )
                }
            }

            when (coursesState) {
                is UiState.Loading -> {
                    item(key = "courses_loading") {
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
                    item(key = "courses_error") { ErrorBannerCard(coursesState.message) }
                }
                is UiState.Success -> {
                    if (filteredCourses.isEmpty()) {
                        item(key = "courses_empty") {
                            EmptyStateCard(
                                icon = Icons.Default.School,
                                title = strings.noCoursesTitle,
                                subtitle = if (userRole == UserRole.STUDENT) {
                                    strings.noCoursesStudentSub
                                } else {
                                    strings.noCoursesAdminSub
                                }
                            )
                        }
                    } else {
                        items(filteredCourses, key = { it.id }) { course ->
                            val canManageItem = AcademicScopeFilter.canManageAcademicItem(
                                userProfile = userProfile,
                                userRole = userRole,
                                itemCourseId = course.id,
                                itemDeptId = course.departmentId,
                                itemYear = course.academicYear
                            )
                            CourseCard(
                                course = course,
                                isFavorite = course.id in favoriteIds,
                                isWatched = course.id in watchedIds,
                                showWatchToggle = userRole == UserRole.STUDENT,
                                canManage = canManageItem,
                                isDownloading = openingCourseId == course.id,
                                onToggleFavorite = { onToggleFavoriteCourse(course.id) },
                                onToggleWatched = { onToggleWatchedLecture(course.id) },
                                onEdit = { editingCourse = course },
                                onDelete = { onDeleteCourse(course.id) },
                                onOpenAttachment = { onOpenCourseAttachment(course) },
                                onOpenLink = { url ->
                                    if (userRole == UserRole.STUDENT) {
                                        onMarkLectureWatched(course.id)
                                    }
                                    val valid = InputValidator.validateOptionalHttpsUrl(url)
                                    if (valid is InputValidator.ValidationResult.Valid && valid.value != null) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(valid.value)))
                                        }.onFailure {
                                            Toast.makeText(context, "No browser app found to open link.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (systemSettings.showsCreditsAt("COURSES")) {
                item(key = "courses_credits") {
                    UniCoreCreditsBanner(
                        settings = systemSettings,
                        placement = "COURSES",
                        animateTypewriterOnce = false
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCourseDialog(
            departments = doctorScopedDepartments,
            initialDepartmentId = selectedDept?.id ?: doctorScopedDepartments.firstOrNull()?.id,
            initialYear = selectedYear ?: doctorScopedDepartments.firstOrNull()?.years?.firstOrNull(),
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, desc, link, type, fileUri, deptId, deptName, year, section, videoUrl, videoTitle ->
                onCreateCourseWithFile(title, desc, link, type, fileUri, deptId, deptName, year, section, videoUrl, videoTitle)
                showCreateDialog = false
            }
        )
    }

    val targetCourseEdit = editingCourse
    if (targetCourseEdit != null) {
        EditCourseDialog(
            course = targetCourseEdit,
            departments = doctorScopedDepartments,
            onDismiss = { editingCourse = null },
            onConfirm = { title, desc, deptId, deptName, year, section, videoUrl, videoTitle ->
                onUpdateCourseDetails(targetCourseEdit.id, title, desc, deptId, deptName, year, section, videoUrl, videoTitle)
                editingCourse = null
            }
        )
    }

    if (showStorageManagerDialog && isSuperAdmin) {
        StorageVaultManagerDialog(
            folders = allDriveFolders,
            onDismiss = { showStorageManagerDialog = false },
            onAddNew = {
                editingDriveFolder = null
                showDriveDialog = true
            },
            onEditFolder = { folder ->
                editingDriveFolder = folder
                showDriveDialog = true
            },
            onDeleteFolder = onUnlinkDriveFolder
        )
    }

    if (showDriveDialog && isSuperAdmin) {
        val currentEdit = editingDriveFolder
        LinkDriveFolderDialog(
            departments = departments,
            existing = currentEdit,
            initialDepartmentId = currentEdit?.departmentId ?: selectedDept?.id,
            initialYear = currentEdit?.academicYear ?: selectedYear,
            initialSection = currentEdit?.sectionName,
            onDismiss = {
                showDriveDialog = false
                editingDriveFolder = null
            },
            onConfirm = { title, url, deptId, deptName, year, section ->
                if (currentEdit == null) {
                    onLinkDriveFolder(title, url, deptId, deptName, year, section)
                } else {
                    onUpdateDriveFolder(currentEdit.folderId, title, url, deptId, deptName, year, section)
                }
                showDriveDialog = false
                editingDriveFolder = null
            }
        )
    }

    if (showDepartmentDialog) {
        DepartmentEditorDialog(
            existing = editingDepartment,
            onDismiss = {
                showDepartmentDialog = false
                editingDepartment = null
            },
            onSave = { name, years ->
                onSaveDepartment(editingDepartment?.id, name, years)
                showDepartmentDialog = false
                editingDepartment = null
            },
            onDelete = editingDepartment?.let { dept ->
                {
                    if (selectedDepartmentId == dept.id) {
                        selectedDepartmentId = null
                        selectedYear = null
                    }
                    onDeleteDepartment(dept.id)
                    showDepartmentDialog = false
                    editingDepartment = null
                }
            }
        )
    }
}

@Composable
private fun StudyLibrarySectionCard(
    hasConfiguredFolders: Boolean,
    driveFilesState: UiState<List<DriveSyncedFile>>,
    isRefreshing: Boolean,
    downloadedDriveFileIds: Set<String>,
    downloadingOfflineIds: Set<String>,
    isBatchDownloadingOffline: Boolean,
    openingDriveFileId: String?,
    isSuperAdmin: Boolean,
    searchQuery: String,
    onOpenStorageManager: () -> Unit,
    onRefreshDrive: () -> Unit,
    onOpenDriveFile: (DriveSyncedFile) -> Unit,
    onSaveDriveFileOffline: (DriveSyncedFile) -> Unit,
    onRemoveDriveFileOffline: (DriveSyncedFile) -> Unit,
    onDownloadAllOffline: (List<DriveSyncedFile>) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedSection by remember { mutableStateOf<String?>(null) }
    var offlineOnly by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                    Icon(
                        Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = strings.driveSyncTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.driveSyncSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    if (isSuperAdmin) {
                        FilledTonalButton(
                            onClick = onOpenStorageManager,
                            modifier = Modifier.testTag("manage_storage_vault_button")
                        ) {
                            Icon(Icons.Default.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(strings.linkDriveFolder, maxLines = 1)
                        }
                    }
                }
            }

            when (driveFilesState) {
                is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                is UiState.Error -> {
                    if (isSuperAdmin) {
                        Text(
                            text = driveFilesState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    val allFiles = driveFilesState.data
                    val offlineCount = remember(allFiles, downloadedDriveFileIds) {
                        allFiles.count { it.fileId in downloadedDriveFileIds }
                    }
                    val sections = remember(allFiles) {
                        allFiles
                            .map { it.subFolderPath.ifBlank { it.rootFolderTitle.ifBlank { it.folderTitle } } }
                            .filter { it.isNotBlank() }
                            .distinct()
                    }
                    LaunchedEffect(sections) {
                        if (selectedSection != null && selectedSection !in sections) {
                            selectedSection = null
                        }
                    }

                    if (allFiles.isNotEmpty()) {
                        val chipColors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allSelected = selectedSection == null && !offlineOnly
                            FilterChip(
                                selected = allSelected,
                                onClick = {
                                    selectedSection = null
                                    offlineOnly = false
                                },
                                colors = chipColors,
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = allSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                label = { Text(strings.allTypes, maxLines = 1) }
                            )
                            FilterChip(
                                selected = offlineOnly,
                                onClick = { offlineOnly = !offlineOnly },
                                colors = chipColors,
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = offlineOnly,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.OfflinePin,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("${strings.offlineOnlyFilter} ($offlineCount)", maxLines = 1) },
                                modifier = Modifier.testTag("drive_offline_filter_chip")
                            )
                            if (sections.size > 1) {
                                sections.forEach { section ->
                                    val isSecSelected = selectedSection == section
                                    FilterChip(
                                        selected = isSecSelected,
                                        onClick = {
                                            selectedSection = if (selectedSection == section) null else section
                                        },
                                        colors = chipColors,
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSecSelected,
                                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        label = { Text(formatDriveFileDisplayName(section), maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }

                    val filteredFiles = remember(allFiles, searchQuery, selectedSection, offlineOnly, downloadedDriveFileIds) {
                        allFiles.filter { fileItem ->
                            val itemSection = fileItem.subFolderPath.ifBlank {
                                fileItem.rootFolderTitle.ifBlank { fileItem.folderTitle }
                            }
                            val matchesSection = selectedSection == null || itemSection == selectedSection
                            val matchesOffline = !offlineOnly || fileItem.fileId in downloadedDriveFileIds
                            val q = searchQuery.trim()
                            val matchesQuery = q.isBlank() ||
                                fileItem.name.contains(q, ignoreCase = true) ||
                                formatDriveFileDisplayName(fileItem.name).contains(q, ignoreCase = true) ||
                                itemSection.contains(q, ignoreCase = true)
                            matchesSection && matchesOffline && matchesQuery
                        }
                    }

                    val pendingOfflineCount = remember(filteredFiles, downloadedDriveFileIds) {
                        filteredFiles.count { !it.isSubFolder && it.fileId !in downloadedDriveFileIds }
                    }
                    if (pendingOfflineCount > 0) {
                        FilledTonalButton(
                            onClick = { onDownloadAllOffline(filteredFiles) },
                            enabled = !isBatchDownloadingOffline,
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.6f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drive_download_all_offline_button")
                        ) {
                            if (isBatchDownloadingOffline) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(strings.downloadingLabel, fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(
                                    Icons.Default.DownloadForOffline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "${strings.saveAllOfflineAction} ($pendingOfflineCount)",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (filteredFiles.isEmpty() && !isRefreshing) {
                        Text(
                            text = strings.noDriveFilesYet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filteredFiles.forEach { fileItem ->
                                val itemSection = fileItem.subFolderPath.ifBlank {
                                    fileItem.rootFolderTitle.ifBlank { fileItem.folderTitle }
                                }
                                DriveFileCard(
                                    fileItem = fileItem,
                                    subjectLabel = itemSection,
                                    isOffline = fileItem.fileId in downloadedDriveFileIds,
                                    isSavingOffline = fileItem.fileId in downloadingOfflineIds,
                                    isOpening = openingDriveFileId == fileItem.fileId,
                                    onOpen = { onOpenDriveFile(fileItem) },
                                    onToggleOffline = {
                                        if (fileItem.fileId in downloadedDriveFileIds) {
                                            onRemoveDriveFileOffline(fileItem)
                                        } else {
                                            onSaveDriveFileOffline(fileItem)
                                        }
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
private fun DriveFileCard(
    fileItem: DriveSyncedFile,
    subjectLabel: String,
    isOffline: Boolean,
    isSavingOffline: Boolean,
    isOpening: Boolean,
    onOpen: () -> Unit,
    onToggleOffline: () -> Unit
) {
    val strings = LocalAppStrings.current
    val displayName = remember(fileItem.name) { formatDriveFileDisplayName(fileItem.name) }
    val displaySubject = remember(subjectLabel) { formatDriveFileDisplayName(subjectLabel) }
    val borderColor = if (isOffline || isOpening) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onOpen,
        enabled = !isOpening,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("drive_open_${fileItem.fileId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isOpening) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = if (fileItem.mimeHint.startsWith("image/")) {
                                    Icons.Default.Image
                                } else {
                                    Icons.Default.Description
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (displaySubject.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = displaySubject,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (isOffline) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.OfflinePin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = strings.offlineReadyBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onToggleOffline,
                    enabled = !isSavingOffline && !isOpening,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("drive_offline_${fileItem.fileId}")
                ) {
                    Surface(
                        color = if (isOffline) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isOffline) {
                                MaterialTheme.colorScheme.outlineVariant
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            }
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                isSavingOffline -> CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                isOffline -> Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = strings.removeOfflineAction,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                else -> Icon(
                                    Icons.Default.DownloadForOffline,
                                    contentDescription = strings.saveOfflineAction,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDriveFileDisplayName(rawName: String): String {
    val trimmed = rawName.trim()
    if (trimmed.isBlank()) return rawName
    val dotIdx = trimmed.lastIndexOf('.')
    val hasExtension = dotIdx in 1 until trimmed.length - 1 &&
        trimmed.substring(dotIdx + 1).all { it.isLetterOrDigit() } &&
        trimmed.length - dotIdx <= 6
    val base = if (hasExtension) trimmed.substring(0, dotIdx) else trimmed
    val ext = if (hasExtension) trimmed.substring(dotIdx) else ""
    val cleanedBase = base
        .replace('_', ' ')
        .replace(Regex("\\s*-\\s*"), " - ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { base }
    return "$cleanedBase$ext"
}

@Composable
private fun StorageVaultManagerDialog(
    folders: List<DriveFolderLink>,
    onDismiss: () -> Unit,
    onAddNew: () -> Unit,
    onEditFolder: (DriveFolderLink) -> Unit,
    onDeleteFolder: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.manageStorageVault) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.storageVaultSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onAddNew,
                    modifier = Modifier.fillMaxWidth().testTag("add_storage_source_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.addStorageSource)
                }

                if (folders.isEmpty()) {
                    Text(
                        text = strings.noStorageSourcesYet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    folders.forEach { folder ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val meta = listOfNotNull(folder.departmentName, folder.academicYear, folder.sectionName)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = folder.folderUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { onEditFolder(folder) },
                                        modifier = Modifier.testTag("edit_storage_${folder.folderId}")
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = strings.editStorageSource,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteFolder(folder.folderId) },
                                        modifier = Modifier.testTag("delete_storage_${folder.folderId}")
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

@Composable
private fun CourseCard(
    course: Course,
    isFavorite: Boolean,
    isWatched: Boolean,
    showWatchToggle: Boolean,
    canManage: Boolean,
    isDownloading: Boolean,
    onToggleFavorite: () -> Unit,
    onToggleWatched: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenAttachment: () -> Unit,
    onOpenLink: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("course_card_${course.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = course.materialType.replace("_", " "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (!course.departmentName.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            val deptTag = buildString {
                                append(course.departmentName)
                                if (!course.academicYear.isNullOrBlank()) {
                                    append(" • ")
                                    append(course.academicYear)
                                }
                                if (!course.sectionName.isNullOrBlank()) {
                                    append(" • ")
                                    append(course.sectionName)
                                }
                            }
                            Text(
                                text = deptTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("favorite_course_${course.id}")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = strings.favoritesFilter,
                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (canManage) {
                        IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_course_${course.id}")) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = strings.editCourseAction,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = strings.deleteLabel,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = course.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${strings.byInstructor} ${course.instructorName} — ${course.description}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (course.hasAttachment && !course.attachmentName.isNullOrBlank()) {
                val kb = (course.attachmentSizeBytes / 1024L).coerceAtLeast(1L)
                Button(
                    onClick = onOpenAttachment,
                    enabled = !isDownloading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_course_file_${course.id}")
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(strings.downloadingLabel)
                    } else {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = strings.downloadAndOpenFile,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "${strings.downloadAndOpenFile}: ${course.attachmentName} (${kb} KB)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            course.videoUrl?.takeIf { it.isNotBlank() }?.let { videoUrl ->
                FilledTonalButton(
                    onClick = { onOpenLink(videoUrl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watch_course_video_${course.id}")
                ) {
                    Icon(
                        Icons.Default.PlayCircle,
                        contentDescription = strings.watchVideoAction,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = course.videoTitle?.takeIf { it.isNotBlank() } ?: strings.watchVideoAction,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            course.materialLink?.takeIf { it.isNotBlank() }?.let { materialLink ->
                OutlinedButton(
                    onClick = { onOpenLink(materialLink) },
                    modifier = Modifier.testTag("open_course_link_${course.id}")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = strings.openResource,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(strings.openResource, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (showWatchToggle) {
                FilterChip(
                    selected = isWatched,
                    onClick = onToggleWatched,
                    leadingIcon = {
                        Icon(
                            imageVector = if (isWatched) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            if (isWatched) {
                                if (isAr) "تمت متابعة المحاضرة" else "Lecture Followed"
                            } else {
                                if (isAr) "تحديد كمحاضرة متابعة" else "Mark Lecture Followed"
                            }
                        )
                    },
                    modifier = Modifier.testTag("watch_course_${course.id}")
                )
            }
        }
    }
}

@Composable
internal fun DepartmentYearPickerBlock(
    departments: List<AcademicDepartment>,
    selectedDeptId: String?,
    selectedYear: String?,
    onSelectDept: (AcademicDepartment?) -> Unit,
    onSelectYear: (String?) -> Unit
) {
    val strings = LocalAppStrings.current
    if (departments.isEmpty()) return
    val currentDept = departments.firstOrNull { it.id == selectedDeptId }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(strings.selectDepartmentLabel, style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedDeptId == null,
                onClick = { onSelectDept(null) },
                label = { Text(strings.unassignedDept) }
            )
            departments.forEach { dept ->
                FilterChip(
                    selected = selectedDeptId == dept.id,
                    onClick = { onSelectDept(dept) },
                    label = { Text(dept.name) }
                )
            }
        }
        val years = currentDept?.years.orEmpty()
        if (years.isNotEmpty()) {
            Text(strings.selectYearLabel, style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedYear == null,
                    onClick = { onSelectYear(null) },
                    label = { Text(strings.allYears) }
                )
                years.forEach { yearLabel ->
                    FilterChip(
                        selected = selectedYear == yearLabel,
                        onClick = { onSelectYear(yearLabel) },
                        label = { Text(yearLabel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateCourseDialog(
    departments: List<AcademicDepartment>,
    initialDepartmentId: String?,
    initialYear: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, MaterialType, Uri?, String?, String?, String?, String?, String?, String?) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var sectionName by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf("") }
    var videoTitle by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(MaterialType.FILE) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var chosenDeptId by remember { mutableStateOf(initialDepartmentId) }
    var chosenYear by remember { mutableStateOf(initialYear) }

    fun handlePickedUri(uri: Uri?) {
        if (uri == null) return
        selectedUri = uri
        selectedType = MaterialType.FILE
        var resolvedName = uri.lastPathSegment ?: "document"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) resolvedName = cursor.getString(idx) ?: resolvedName
            }
        }
        selectedFileName = resolvedName
        if (title.isBlank()) {
            title = resolvedName.substringBeforeLast('.').take(60)
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> handlePickedUri(uri) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedUri(uri) }

    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.publishCourse) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.uploadFileHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.weight(1f).testTag("course_pick_pdf")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(strings.attachPdfButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("course_pick_image")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(strings.attachImageButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (selectedFileName != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    text = selectedFileName.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    selectedUri = null
                                    selectedFileName = null
                                    if (selectedType == MaterialType.FILE) selectedType = MaterialType.NOTES
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = strings.clearLabel, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.courseTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("course_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.courseDescLabel) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("course_desc_input")
                )
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { dept ->
                        chosenDeptId = dept?.id
                        chosenYear = if (dept != null && chosenYear in dept.years) chosenYear else null
                    },
                    onSelectYear = { chosenYear = it }
                )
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
                    modifier = Modifier.fillMaxWidth().testTag("course_video_url_input")
                )
                if (videoUrl.isNotBlank()) {
                    OutlinedTextField(
                        value = videoTitle,
                        onValueChange = { videoTitle = it },
                        label = { Text(strings.videoTitleLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text(strings.optionalLinkAndNotes) },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("course_link_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MaterialType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.name.replace("_", " "), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title,
                        description,
                        link,
                        selectedType,
                        selectedUri,
                        chosenDept?.id,
                        chosenDept?.name,
                        chosenYear,
                        sectionName.trim().ifBlank { null },
                        videoUrl.trim().ifBlank { null },
                        videoTitle.trim().ifBlank { null }
                    )
                },
                modifier = Modifier.testTag("confirm_create_course")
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
private fun EditCourseDialog(
    course: Course,
    departments: List<AcademicDepartment>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?, String?, String?, String?, String?, String?) -> Unit
) {
    val strings = LocalAppStrings.current
    var title by remember(course.id) { mutableStateOf(course.title) }
    var description by remember(course.id) { mutableStateOf(course.description) }
    var chosenDeptId by remember(course.id) { mutableStateOf(course.departmentId) }
    var chosenYear by remember(course.id) { mutableStateOf(course.academicYear) }
    var sectionName by remember(course.id) { mutableStateOf(course.sectionName.orEmpty()) }
    var videoUrl by remember(course.id) { mutableStateOf(course.videoUrl.orEmpty()) }
    var videoTitle by remember(course.id) { mutableStateOf(course.videoTitle.orEmpty()) }
    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editCourseAction) },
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
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.courseDescLabel) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { dept ->
                        chosenDeptId = dept?.id
                        chosenYear = if (dept != null && chosenYear in dept.years) chosenYear else null
                    },
                    onSelectYear = { chosenYear = it }
                )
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
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = videoTitle,
                    onValueChange = { videoTitle = it },
                    label = { Text(strings.videoTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title,
                        description,
                        chosenDept?.id,
                        chosenDept?.name,
                        chosenYear,
                        sectionName.trim().ifBlank { null },
                        videoUrl.trim().ifBlank { null },
                        videoTitle.trim().ifBlank { null }
                    )
                },
                enabled = title.isNotBlank() && description.isNotBlank()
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
private fun LinkDriveFolderDialog(
    departments: List<AcademicDepartment>,
    existing: DriveFolderLink? = null,
    initialDepartmentId: String?,
    initialYear: String?,
    initialSection: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?, String?, String?, String?) -> Unit
) {
    val strings = LocalAppStrings.current
    var folderTitle by remember(existing?.folderId) { mutableStateOf(existing?.title.orEmpty()) }
    var folderUrl by remember(existing?.folderId) { mutableStateOf(existing?.folderUrl.orEmpty()) }
    var chosenDeptId by remember(existing?.folderId) { mutableStateOf(initialDepartmentId) }
    var chosenYear by remember(existing?.folderId) { mutableStateOf(initialYear) }
    var chosenSection by remember(existing?.folderId) { mutableStateOf(initialSection.orEmpty()) }
    val chosenDept = departments.firstOrNull { it.id == chosenDeptId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) strings.addStorageSource else strings.editStorageSource) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.driveSharingNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = folderTitle,
                    onValueChange = { folderTitle = it },
                    label = { Text(strings.driveFolderTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("drive_folder_title_input")
                )
                OutlinedTextField(
                    value = folderUrl,
                    onValueChange = { folderUrl = it },
                    label = { Text(strings.driveFolderUrlLabel) },
                    placeholder = { Text("https://drive.google.com/drive/folders/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("drive_folder_url_input")
                )
                DepartmentYearPickerBlock(
                    departments = departments,
                    selectedDeptId = chosenDeptId,
                    selectedYear = chosenYear,
                    onSelectDept = { dept ->
                        chosenDeptId = dept?.id
                        chosenYear = if (dept != null && chosenYear in dept.years) chosenYear else null
                    },
                    onSelectYear = { chosenYear = it }
                )
                OutlinedTextField(
                    value = chosenSection,
                    onValueChange = { chosenSection = it },
                    label = { Text("${strings.sectionLabel} (${strings.allSectionsOption})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("drive_folder_section_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        folderTitle,
                        folderUrl,
                        chosenDept?.id,
                        chosenDept?.name,
                        chosenYear,
                        chosenSection.trim().ifBlank { null }
                    )
                },
                enabled = folderTitle.isNotBlank() && folderUrl.isNotBlank(),
                modifier = Modifier.testTag("confirm_link_drive_folder")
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
private fun DepartmentEditorDialog(
    existing: AcademicDepartment?,
    onDismiss: () -> Unit,
    onSave: (String, List<String>) -> Unit,
    onDelete: (() -> Unit)?
) {
    val strings = LocalAppStrings.current
    var deptName by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var yearsText by remember(existing?.id) {
        mutableStateOf(
            existing?.years?.joinToString("\n")
                ?: listOf("الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة").joinToString("\n")
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) strings.addDepartmentAction else strings.editDepartmentAction)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = deptName,
                    onValueChange = { deptName = it },
                    label = { Text(strings.departmentNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dept_name_input")
                )
                OutlinedTextField(
                    value = yearsText,
                    onValueChange = { yearsText = it },
                    label = { Text(strings.studyYearsLabel) },
                    placeholder = { Text(strings.studyYearsHint) },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("dept_years_input")
                )
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_department_button")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(4.dp))
                        Text(strings.deleteLabel, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            val parsedYears = yearsText
                .split(Regex("[,،\n]+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
            Button(
                onClick = { onSave(deptName, parsedYears) },
                enabled = deptName.isNotBlank() && parsedYears.isNotEmpty(),
                modifier = Modifier.testTag("confirm_save_department")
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
fun InAppFilePreviewDialog(
    preview: InAppFilePreview,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val strings = LocalAppStrings.current
    var imageBitmap by remember(preview.file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var pdfPageBitmap by remember(preview.file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var pageIndex by remember(preview.file.absolutePath) { mutableIntStateOf(0) }
    var pageCount by remember(preview.file.absolutePath) { mutableIntStateOf(0) }
    var previewError by remember(preview.file.absolutePath) { mutableStateOf<String?>(null) }

    val isPdf = preview.mimeType == "application/pdf"

    val pageCache = remember(preview.file.absolutePath) {
        object : LinkedHashMap<Int, Bitmap>(6, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?): Boolean = size > 5
        }
    }
    val renderMutex = remember(preview.file.absolutePath) { Mutex() }
    val pdfSession = remember(preview.file.absolutePath, isPdf) {
        if (!isPdf) null
        else runCatching {
            val pfd = ParcelFileDescriptor.open(preview.file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            pfd to renderer
        }.getOrNull()
    }

    LaunchedEffect(preview.file.absolutePath, pageIndex) {
        previewError = null
        if (isPdf) {
            val cached = pageCache[pageIndex]
            if (cached != null) {
                pdfPageBitmap = cached
            }
            withContext(Dispatchers.IO) {
                runCatching {
                    val session = pdfSession ?: error("Could not open PDF renderer.")
                    val renderer = session.second
                    val count = renderer.pageCount
                    pageCount = count
                    if (count > 0) {
                        val safeIndex = pageIndex.coerceIn(0, count - 1)
                        val rendered = renderMutex.withLock {
                            pageCache[safeIndex] ?: renderer.openPage(safeIndex).use { page ->
                                val targetWidth = (page.width * 2).coerceIn(360, 1280)
                                val targetHeight = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetWidth)
                                    .toInt()
                                    .coerceIn(400, 1920)
                                val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                pageCache[safeIndex] = bmp
                                bmp
                            }
                        }
                        pdfPageBitmap = rendered

                        // Preload next page smoothly for instant Next navigation
                        val nextIdx = safeIndex + 1
                        if (nextIdx < count && !pageCache.containsKey(nextIdx)) {
                            renderMutex.withLock {
                                if (!pageCache.containsKey(nextIdx)) {
                                    renderer.openPage(nextIdx).use { nextPage ->
                                        val w = (nextPage.width * 2).coerceIn(360, 1280)
                                        val h = ((nextPage.height.toFloat() / nextPage.width.coerceAtLeast(1)) * w)
                                            .toInt()
                                            .coerceIn(400, 1920)
                                        val nextBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                        nextBmp.eraseColor(android.graphics.Color.WHITE)
                                        nextPage.render(nextBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        pageCache[nextIdx] = nextBmp
                                    }
                                }
                            }
                        }
                    }
                }.onFailure { err ->
                    previewError = err.message ?: "Could not render PDF preview."
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = BitmapFactory.decodeFile(preview.file.absolutePath)
                    if (bmp == null) {
                        previewError = "Could not decode image."
                    } else {
                        imageBitmap = bmp
                    }
                }.onFailure { err ->
                    previewError = err.message ?: "Could not load image."
                }
            }
        }
    }

    DisposableEffect(preview.file.absolutePath) {
        onDispose {
            runCatching { pdfSession?.second?.close() }
            runCatching { pdfSession?.first?.close() }
            pageCache.clear()
            imageBitmap = null
            pdfPageBitmap = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(min = 320.dp, max = 720.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.inAppPreviewTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = preview.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancelAction)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 240.dp, max = 520.dp)
                        .background(Color.Black.copy(alpha = 0.06f), MaterialTheme.shapes.medium)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    val activeBmp = if (isPdf) pdfPageBitmap else imageBitmap
                    when {
                        previewError != null -> Text(
                            text = previewError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp)
                        )
                        activeBmp != null -> Image(
                            bitmap = activeBmp.asImageBitmap(),
                            contentDescription = preview.title,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp)
                        )
                        else -> CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                    }
                }

                if (isPdf && pageCount > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (pageIndex > 0) pageIndex-- },
                            enabled = pageIndex > 0
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = strings.prevQuestion)
                        }
                        Text(
                            text = "${pageIndex + 1} / $pageCount",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        IconButton(
                            onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                            enabled = pageIndex < pageCount - 1
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = strings.nextQuestion)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onOpenExternal) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(strings.openExternallyAction, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(onClick = onDismiss) {
                        Text(strings.cancelAction)
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorBannerCard(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
