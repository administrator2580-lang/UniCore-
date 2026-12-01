package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AcademicDepartment
import com.example.data.model.AdminRecord
import com.example.data.model.AssignmentItem
import com.example.data.model.AuditLog
import com.example.data.model.AuditSeverity
import com.example.data.model.Course
import com.example.data.model.DriveFolderLink
import com.example.data.model.DriveSyncedFile
import com.example.data.model.InstructionNotice
import com.example.data.model.InstructionPriority
import com.example.data.model.MaterialType
import com.example.data.model.NotificationCategory
import com.example.data.model.Quiz
import com.example.data.model.QuizAttempt
import com.example.data.model.RoleInvite
import com.example.data.model.ScheduleItem
import com.example.data.model.ScheduleItemType
import com.example.data.model.SectionMessage
import com.example.data.model.SectionMessageType
import com.example.data.model.StudyChatMessage
import com.example.data.model.SupportChannel
import com.example.data.model.SupportMessage
import com.example.data.model.SystemSettings
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.VerifiedFileRecord
import com.example.data.model.ZoomSession
import com.example.data.preferences.AppLanguage
import com.example.data.repository.AiTutorRepository
import com.example.data.repository.GoogleDriveSyncRepository
import com.example.data.repository.StudyMaterialMatcher
import com.example.data.repository.UniCoreGovernanceRepository
import com.example.data.repository.UniCoreRepository
import com.example.security.ImageAttachmentHelper
import com.example.security.InputValidator
import com.example.security.ProfanityFilter
import com.example.security.RateLimiter
import com.example.security.SecureFileValidator
import com.example.security.ZeroCostQuotaManager
import java.io.File
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiUiState {
    data object Idle : AiUiState
    data class Loading(val statusDetail: String? = null) : AiUiState
    data class Streaming(val text: String, val usedSources: List<String> = emptyList()) : AiUiState
    data class Success(val text: String, val usedSources: List<String> = emptyList()) : AiUiState
    data class PausedQuota(val reason: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class InAppFilePreview(
    val file: File,
    val title: String,
    val mimeType: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class UniCoreViewModel(
    private val appContext: Context,
    private val repository: UniCoreRepository,
    private val governance: UniCoreGovernanceRepository,
    private val aiRepository: AiTutorRepository,
    private val driveSyncRepository: GoogleDriveSyncRepository,
    private val rateLimiter: RateLimiter,
    private val currentUserId: String
) : ViewModel() {

    private val cachedRoleInitial = UniCoreRepository.getCachedUserRole(appContext, currentUserId)
    private val _sessionReady = MutableStateFlow(cachedRoleInitial != null)
    private val _userRole = MutableStateFlow(cachedRoleInitial ?: UserRole.STUDENT)
    val userRole: StateFlow<UserRole> = _userRole.asStateFlow()

    private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _driveFilesState = MutableStateFlow<UiState<List<DriveSyncedFile>>>(UiState.Success(emptyList()))
    val driveFilesState: StateFlow<UiState<List<DriveSyncedFile>>> = _driveFilesState.asStateFlow()

    private val _isDriveRefreshing = MutableStateFlow(false)
    val isDriveRefreshing: StateFlow<Boolean> = _isDriveRefreshing.asStateFlow()

    private val _downloadedDriveFileIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedDriveFileIds: StateFlow<Set<String>> = _downloadedDriveFileIds.asStateFlow()

    private val _downloadingOfflineIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingOfflineIds: StateFlow<Set<String>> = _downloadingOfflineIds.asStateFlow()

    private val _isBatchDownloadingOffline = MutableStateFlow(false)
    val isBatchDownloadingOffline: StateFlow<Boolean> = _isBatchDownloadingOffline.asStateFlow()

    private val _openingCourseId = MutableStateFlow<String?>(null)
    val openingCourseId: StateFlow<String?> = _openingCourseId.asStateFlow()

    private val _openingDriveFileId = MutableStateFlow<String?>(null)
    val openingDriveFileId: StateFlow<String?> = _openingDriveFileId.asStateFlow()

    private val _inAppPreviewFile = MutableStateFlow<InAppFilePreview?>(null)
    val inAppPreviewFile: StateFlow<InAppFilePreview?> = _inAppPreviewFile.asStateFlow()

    private val _selectedChatRoomId = MutableStateFlow("general")
    val selectedChatRoomId: StateFlow<String> = _selectedChatRoomId.asStateFlow()

    private var activeAiJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val cachedIndex = driveSyncRepository.loadSyncedIndex(appContext)
            if (cachedIndex.isNotEmpty() && (_driveFilesState.value as? UiState.Success)?.data.isNullOrEmpty()) {
                _driveFilesState.value = UiState.Success(cachedIndex)
            }
            _downloadedDriveFileIds.value = driveSyncRepository.getDownloadedFileIds(appContext)
        }

        viewModelScope.launch {
            val res = repository.ensureUserSessionProfile(governance, appContext)
            res.onSuccess { resolvedRole ->
                _userRole.value = resolvedRole
                _sessionReady.value = true
            }.onFailure { err ->
                Log.e(TAG, "Session bootstrap failed", err)
                if (!_sessionReady.value) {
                    _statusBanner.value = InputValidator.safeUserErrorMessage(
                        err,
                        "Could not verify session profile."
                    )
                }
                _sessionReady.value = true
            }
        }
    }

    val userProfile: StateFlow<UserProfile?> = _sessionReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(null)
            else repository.observeUserProfile(currentUserId)
                .catch { error ->
                    unwrapFirestoreOrRethrow(error, "observeUserProfile")
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val systemSettings: StateFlow<SystemSettings> = _sessionReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(SystemSettings())
            else governance.observeSystemSettings()
                .catch { error ->
                    unwrapFirestoreOrRethrow(error, "observeSystemSettings")
                    emit(SystemSettings())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SystemSettings())

    val quotaSnapshot: StateFlow<ZeroCostQuotaManager.QuotaSnapshot> =
        combine(userProfile, systemSettings) { profile, settings ->
            ZeroCostQuotaManager.QuotaSnapshot(
                aiUsedToday = (profile?.aiCallsToday ?: 0L).toInt(),
                aiDailyCap = settings.dailyAiLimitPerUser.toInt().coerceAtLeast(1),
                writesUsedToday = (profile?.writesToday ?: 0L).toInt(),
                writesDailyCap = settings.dailyWriteLimitPerUser.toInt().coerceAtLeast(1),
                aiGloballyEnabled = settings.aiEnabled,
                zeroCostLockActive = settings.zeroCostLockActive
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            ZeroCostQuotaManager.QuotaSnapshot(0, 20, 0, 100, aiGloballyEnabled = true, zeroCostLockActive = false)
        )

    private val isActiveSessionFlow: Flow<Boolean> =
        combine(_sessionReady, userProfile, _userRole) { ready, profile, role ->
            val now = System.currentTimeMillis()
            val timedBanned = (profile?.banUntilMillis ?: 0L) > now
            ready && (role == UserRole.SUPER_ADMIN || (profile?.accountDisabled != true && !timedBanned))
        }

    private val studentAcademicYearFlow: Flow<String> =
        userProfile.map { it?.academicYear?.trim().orEmpty() }.distinctUntilChanged()

    val coursesState: StateFlow<UiState<List<Course>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeCourses(isAdmin, year).asUiState("courses")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val driveFoldersState: StateFlow<UiState<List<DriveFolderLink>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else governance.observeDriveFolders(isAdmin, year).asUiState("drive_folders")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val departmentsState: StateFlow<UiState<List<AcademicDepartment>>> =
        isActiveSessionFlow
            .flatMapLatest { active ->
                if (!active) flowOf(UiState.Success(emptyList()))
                else governance.observeDepartments().asUiState("departments")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    init {
        viewModelScope.launch {
            driveFoldersState.collect { state ->
                if (state is UiState.Success) {
                    refreshDriveFiles(state.data)
                }
            }
        }

        viewModelScope.launch {
            combine(userProfile, departmentsState, _userRole) { profile, deptsUi, role ->
                Triple(profile, (deptsUi as? UiState.Success)?.data.orEmpty(), role)
            }.collect { (profile, depts, role) ->
                if (role == UserRole.STUDENT && profile?.placementCompleted == true) {
                    _selectedChatRoomId.value = resolveStudentLockedChatRoomId(profile, depts)
                }
            }
        }
    }

    private fun resolveStudentLockedChatRoomId(
        profile: UserProfile,
        depts: List<AcademicDepartment>
    ): String {
        val matchedDept = depts.firstOrNull {
            (!profile.departmentId.isNullOrBlank() && it.id == profile.departmentId) ||
                (!profile.departmentName.isNullOrBlank() && it.name.equals(profile.departmentName, ignoreCase = true))
        }
        val deptId = matchedDept?.id
            ?: profile.departmentId?.takeIf {
                it.isNotBlank() && InputValidator.validateId(it) is InputValidator.ValidationResult.Valid
            }
            ?: "uni"
        val yearIdx = matchedDept?.years?.indexOfFirst {
            it.equals(profile.academicYear, ignoreCase = true)
        }?.takeIf { it >= 0 } ?: 0
        return governance.buildChatRoomId(deptId, yearIdx, profile.sectionName)
    }

    val quizzesState: StateFlow<UiState<List<Quiz>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeQuizzes(isAdmin, year).asUiState("quizzes")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val attemptsState: StateFlow<UiState<List<QuizAttempt>>> =
        combine(isActiveSessionFlow, _userRole) { active, role -> active to (role != UserRole.STUDENT) }
            .flatMapLatest { (active, isAdmin) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeQuizAttempts(isAdmin).asUiState("quiz_attempts")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val verifiedFilesState: StateFlow<UiState<List<VerifiedFileRecord>>> = isActiveSessionFlow
        .flatMapLatest { active ->
            if (!active) flowOf(UiState.Loading)
            else repository.observeVerifiedFiles(currentUserId).asUiState("verified_files")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val availableAiSources: StateFlow<List<StudyMaterialMatcher.Candidate>> =
        combine(coursesState, driveFilesState, verifiedFilesState) { coursesUi, driveUi, vaultUi ->
            val courses = (coursesUi as? UiState.Success)?.data.orEmpty()
            val driveFiles = (driveUi as? UiState.Success)?.data.orEmpty()
            val vaultFiles = (vaultUi as? UiState.Success)?.data.orEmpty()
            StudyMaterialMatcher.buildCandidateList(courses, driveFiles, vaultFiles)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val notificationsState: StateFlow<UiState<List<UniNotification>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else governance.observeNotifications(isAdmin, year).asUiState("notifications")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val supportMessagesState: StateFlow<UiState<List<SupportMessage>>> =
        combine(isActiveSessionFlow, _userRole) { active, role -> active to role }
            .flatMapLatest { (active, role) ->
                if (!active) flowOf(UiState.Success(emptyList()))
                else governance.observeSupportMessages(role).asUiState("support_messages")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val usersDirectoryState: StateFlow<UiState<List<UserProfile>>> =
        combine(isActiveSessionFlow, _userRole) { active, role -> active to (role != UserRole.STUDENT) }
            .flatMapLatest { (active, isAdmin) ->
                if (!active || !isAdmin) flowOf(UiState.Success(emptyList()))
                else governance.observeAllUsers().asUiState("users")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val roleInvitesState: StateFlow<UiState<List<RoleInvite>>> =
        combine(isActiveSessionFlow, _userRole) { active, role ->
            active to (role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN)
        }
            .flatMapLatest { (active, isAdmin) ->
                if (!active || !isAdmin) flowOf(UiState.Success(emptyList()))
                else governance.observeRoleInvites().asUiState("role_invites")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    // Strictly restricted to SUPER_ADMIN only (hidden from both Students & Regular Admins)
    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        combine(_sessionReady, _userRole) { ready, role -> ready to (role == UserRole.SUPER_ADMIN) }
            .flatMapLatest { (ready, isSuperAdmin) ->
                if (!ready || !isSuperAdmin) flowOf(UiState.Success(emptyList()))
                else governance.observeAuditLogs().asUiState("audit_logs")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val adminsState: StateFlow<UiState<List<AdminRecord>>> =
        combine(_sessionReady, _userRole) { ready, role -> ready to (role == UserRole.SUPER_ADMIN) }
            .flatMapLatest { (ready, isSuperAdmin) ->
                if (!ready || !isSuperAdmin) flowOf(UiState.Success(emptyList()))
                else governance.observeAdmins().asUiState("admins")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    private data class ChatQueryParams(
        val active: Boolean,
        val role: UserRole,
        val profile: UserProfile?,
        val roomId: String,
        val departments: List<AcademicDepartment>
    )

    val chatMessagesState: StateFlow<UiState<List<StudyChatMessage>>> =
        combine(
            isActiveSessionFlow,
            _userRole,
            userProfile,
            _selectedChatRoomId,
            departmentsState
        ) { active, role, profile, roomId, deptsUi ->
            ChatQueryParams(
                active = active,
                role = role,
                profile = profile,
                roomId = roomId,
                departments = (deptsUi as? UiState.Success)?.data.orEmpty()
            )
        }
            .flatMapLatest { params ->
                if (!params.active) {
                    flowOf(UiState.Success(emptyList()))
                } else if (params.role == UserRole.STUDENT) {
                    val p = params.profile
                    val year = p?.academicYear?.trim().orEmpty()
                    val section = p?.sectionName?.trim().orEmpty()
                    val lockedRoom = if (p?.placementCompleted == true && year.isNotBlank()) {
                        resolveStudentLockedChatRoomId(p, params.departments)
                    } else {
                        ""
                    }
                    if (p?.placementCompleted != true || year.isBlank() || section.isBlank() || lockedRoom.isBlank() || lockedRoom == "general") {
                        flowOf(UiState.Success(emptyList()))
                    } else {
                        governance.observeChatMessages(
                            roomId = lockedRoom,
                            isStaff = false,
                            studentYear = year,
                            studentSection = section
                        ).asUiState("chat_$lockedRoom")
                    }
                } else {
                    governance.observeChatMessages(
                        roomId = params.roomId,
                        isStaff = true,
                        studentYear = "",
                        studentSection = ""
                    ).asUiState("chat_${params.roomId}")
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val assignmentsState: StateFlow<UiState<List<AssignmentItem>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeAssignments(isAdmin, year).asUiState("assignments")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val scheduleItemsState: StateFlow<UiState<List<ScheduleItem>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeScheduleItems(isAdmin, year).asUiState("schedule_items")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val zoomSessionsState: StateFlow<UiState<List<ZoomSession>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeZoomSessions(isAdmin, year).asUiState("zoom_sessions")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val instructionsState: StateFlow<UiState<List<InstructionNotice>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeInstructions(isAdmin, year).asUiState("instructions")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val sectionMessagesState: StateFlow<UiState<List<SectionMessage>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isAdmin, year) ->
                if (!active) flowOf(UiState.Success(emptyList()))
                else repository.observeSectionMessages(isAdmin, year).asUiState("section_messages")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    fun selectChatRoom(
        departmentId: String?,
        yearIndex: Int?,
        sectionName: String? = null
    ) {
        val profile = userProfile.value
        if (_userRole.value == UserRole.STUDENT && profile?.placementCompleted == true) {
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            _selectedChatRoomId.value = resolveStudentLockedChatRoomId(profile, depts)
            return
        }
        _selectedChatRoomId.value = governance.buildChatRoomId(departmentId, yearIndex, sectionName)
    }

    fun dismissInAppPreview() {
        _inAppPreviewFile.value = null
    }

    fun openPreviewWithExternalApp(context: Context, preview: InAppFilePreview) {
        val openRes = driveSyncRepository.openLocalFileWithIntent(context, preview.file, preview.mimeType)
        if (openRes.isFailure) {
            _statusBanner.value = "Saved in Downloads/UniCore (${preview.file.name}). No external viewer found."
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearAiState() {
        activeAiJob?.cancel()
        _aiUiState.value = AiUiState.Idle
    }

    fun cancelAiTutor() {
        activeAiJob?.cancel()
        activeAiJob = null
        if (_aiUiState.value is AiUiState.Loading || _aiUiState.value is AiUiState.Streaming) {
            _aiUiState.value = AiUiState.Idle
        }
    }

    fun createCourseWithOptionalFile(
        context: Context,
        title: String,
        description: String,
        materialLink: String,
        materialType: MaterialType,
        selectedFileUri: Uri?,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null,
        videoUrl: String? = null,
        videoTitle: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "courses",
                    "Student role attempted privileged course creation."
                )
                _statusBanner.value = "Access denied: Admin privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            when (val rate = rateLimiter.checkAndConsume(RateLimiter.Bucket.ADMIN_ACTION)) {
                is RateLimiter.Decision.Blocked -> {
                    _statusBanner.value = rate.reason
                    return@launch
                }
                RateLimiter.Decision.Allowed -> Unit
            }

            val validatedFile = if (selectedFileUri != null) {
                val res = withContext(Dispatchers.IO) {
                    SecureFileValidator.validateAndStoreInSandbox(
                        context = context,
                        uri = selectedFileUri,
                        maxBytes = UniCoreRepository.MAX_INLINE_COURSE_FILE_BYTES.toInt()
                    )
                }
                when (res) {
                    is SecureFileValidator.FileValidationResult.Rejected -> {
                        governance.logAuditEvent(
                            "FILE_UPLOAD_REJECTED",
                            AuditSeverity.WARN,
                            "courses",
                            res.reason
                        )
                        _statusBanner.value = "Blocked: ${res.reason}"
                        return@launch
                    }
                    is SecureFileValidator.FileValidationResult.Success -> res.file
                }
            } else {
                null
            }

            val result = repository.createCourse(
                title = title,
                description = description,
                materialLink = materialLink.ifBlank { null },
                materialType = materialType,
                published = true,
                governance = governance,
                attachedFile = validatedFile,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                videoUrl = videoUrl,
                videoTitle = videoTitle
            )
            _statusBanner.value = result.fold(
                onSuccess = {
                    if (validatedFile != null) "Uploaded (${validatedFile.originalName}) & published."
                    else "Course published."
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to create course.") }
            )
        }
    }

    fun updateCourseDetails(
        courseId: String,
        title: String,
        description: String,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String? = null,
        videoUrl: String? = null,
        videoTitle: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "courses/$courseId",
                    "Student role attempted to edit course department."
                )
                _statusBanner.value = "Access denied: Admin privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val result = repository.updateCourseDetails(
                courseId = courseId,
                title = title,
                description = description,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                videoUrl = videoUrl,
                videoTitle = videoTitle
            )
            _statusBanner.value = result.fold(
                onSuccess = { "Course updated." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to update course.") }
            )
        }
    }

    fun saveDepartment(existingDeptId: String?, name: String, years: List<String>) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.ADMIN && _userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "departments",
                    "Non-admin role attempted to modify departments."
                )
                _statusBanner.value = "Access denied: Only Admins or Super Admins can edit departments."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = governance.saveDepartment(existingDeptId, name, years)
            _statusBanner.value = res.fold(
                onSuccess = { if (existingDeptId == null) "Department added." else "Department updated." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not save department.") }
            )
        }
    }

    fun deleteDepartment(deptId: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.ADMIN && _userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "Access denied: Only Admins or Super Admins can delete departments."
                return@launch
            }
            val res = governance.deleteDepartment(deptId)
            _statusBanner.value = res.fold(
                onSuccess = { "Department deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not delete department.") }
            )
        }
    }

    fun openCourseAttachment(context: Context, course: Course) {
        viewModelScope.launch {
            _openingCourseId.value = course.id
            try {
                val res = repository.downloadOrOpenCourseAttachment(context, course)
                res.onSuccess { localFile ->
                    if (_userRole.value == UserRole.STUDENT) {
                        markLectureWatched(course.id)
                    }
                    val mime = course.attachmentMimeType ?: "application/pdf"
                    withContext(Dispatchers.IO) {
                        driveSyncRepository.exportFileToDownloadsFolder(context, localFile, mime)
                    }
                    if (mime == "application/pdf" || mime.startsWith("image/")) {
                        _inAppPreviewFile.value = InAppFilePreview(localFile, localFile.name, mime)
                        _statusBanner.value = "Saved: ${localFile.name} (Downloads/UniCore)"
                    } else {
                        val openRes = driveSyncRepository.openLocalFileWithIntent(context, localFile, mime)
                        if (openRes.isFailure) {
                            _statusBanner.value = "Saved in Downloads/UniCore (${localFile.name})."
                        }
                    }
                }.onFailure { err ->
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, err.message ?: "Could not open file.")
                }
            } finally {
                _openingCourseId.value = null
            }
        }
    }

    fun deleteCourse(courseId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val result = repository.deleteCourse(courseId)
            _statusBanner.value = result.fold(
                onSuccess = { "Course deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete course.") }
            )
        }
    }

    fun linkDriveFolder(
        title: String,
        rawUrl: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "drive_folders",
                    "Non-SuperAdmin role attempted to connect storage folder."
                )
                _statusBanner.value = "Access denied: Only Super Admin can manage file storage links."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = governance.linkDriveFolder(
                rawTitle = title,
                rawUrl = rawUrl,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Storage source connected & files synced." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not connect storage folder.") }
            )
        }
    }

    fun updateDriveFolder(
        existingFolderId: String,
        title: String,
        rawUrl: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "drive_folders/$existingFolderId",
                    "Non-SuperAdmin role attempted to modify storage folder."
                )
                _statusBanner.value = "Access denied: Only Super Admin can edit file storage links."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = governance.updateDriveFolder(
                existingFolderId = existingFolderId,
                rawTitle = title,
                rawUrl = rawUrl,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Storage source updated." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not update storage folder.") }
            )
        }
    }

    fun unlinkDriveFolder(folderId: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "drive_folders/$folderId",
                    "Non-SuperAdmin role attempted to remove storage folder."
                )
                _statusBanner.value = "Access denied: Only Super Admin can remove file storage links."
                return@launch
            }
            val res = governance.unlinkDriveFolder(folderId)
            _statusBanner.value = res.fold(
                onSuccess = { "Storage source removed." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not remove storage source.") }
            )
        }
    }

    fun refreshDriveFilesNow() {
        val currentFolders = (driveFoldersState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch { refreshDriveFiles(currentFolders) }
    }

    private suspend fun refreshDriveFiles(folders: List<DriveFolderLink>) {
        if (folders.isEmpty()) {
            _driveFilesState.value = UiState.Success(emptyList())
            driveSyncRepository.saveSyncedIndex(appContext, emptyList())
            return
        }
        _isDriveRefreshing.value = true
        try {
            val res = driveSyncRepository.syncDriveFolders(folders)
            res.onSuccess { synced ->
                _driveFilesState.value = UiState.Success(synced)
                driveSyncRepository.saveSyncedIndex(appContext, synced)
                _downloadedDriveFileIds.value = driveSyncRepository.getDownloadedFileIds(appContext)
            }.onFailure { err ->
                val cached = (_driveFilesState.value as? UiState.Success)?.data.orEmpty()
                if (cached.isEmpty()) {
                    val diskCached = driveSyncRepository.loadSyncedIndex(appContext)
                    if (diskCached.isNotEmpty()) {
                        _driveFilesState.value = UiState.Success(diskCached)
                    } else {
                        _driveFilesState.value = UiState.Error(
                            InputValidator.safeUserErrorMessage(err, err.message ?: "Drive sync failed.")
                        )
                    }
                }
            }
        } finally {
            _isDriveRefreshing.value = false
        }
    }

    fun saveDriveFileOffline(context: Context, item: DriveSyncedFile) {
        viewModelScope.launch {
            _downloadingOfflineIds.value = _downloadingOfflineIds.value + item.fileId
            try {
                val res = driveSyncRepository.downloadDriveFile(context, item, exportToDownloads = false)
                res.onSuccess { outcome ->
                    when (outcome) {
                        is GoogleDriveSyncRepository.DriveOpenOutcome.LocalFileReady -> {
                            _downloadedDriveFileIds.value = _downloadedDriveFileIds.value + item.fileId
                            _statusBanner.value = "تم الحفظ للقراءة بدون نت: ${outcome.file.name}"
                        }
                        is GoogleDriveSyncRepository.DriveOpenOutcome.FallbackToBrowser -> {
                            _statusBanner.value = "تعذر حفظ الملف بدون نت: ${item.name}"
                        }
                    }
                }.onFailure { err ->
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, err.message ?: "Could not save offline file.")
                }
            } finally {
                _downloadingOfflineIds.value = _downloadingOfflineIds.value - item.fileId
            }
        }
    }

    fun removeDriveFileOffline(context: Context, item: DriveSyncedFile) {
        viewModelScope.launch {
            val removed = driveSyncRepository.deleteOfflineFile(context, item.fileId)
            if (removed) {
                _downloadedDriveFileIds.value = _downloadedDriveFileIds.value - item.fileId
                _statusBanner.value = "تم حذف النسخة المحفوظة: ${item.name}"
            }
        }
    }

    fun downloadAllDriveFilesOffline(context: Context, items: List<DriveSyncedFile>) {
        val pending = items.filter { !it.isSubFolder && it.fileId !in _downloadedDriveFileIds.value }
        if (pending.isEmpty()) {
            _statusBanner.value = "جميع الملفات المعروضة محفوظة بالفعل بدون نت."
            return
        }
        viewModelScope.launch {
            _isBatchDownloadingOffline.value = true
            try {
                val semaphore = Semaphore(3)
                var savedCount = 0
                coroutineScope {
                    pending.map { item ->
                        async {
                            semaphore.withPermit {
                                _downloadingOfflineIds.value = _downloadingOfflineIds.value + item.fileId
                                try {
                                    val res = driveSyncRepository.downloadDriveFile(
                                        context = context,
                                        item = item,
                                        exportToDownloads = false
                                    )
                                    val outcome = res.getOrNull()
                                    if (outcome is GoogleDriveSyncRepository.DriveOpenOutcome.LocalFileReady) {
                                        _downloadedDriveFileIds.value = _downloadedDriveFileIds.value + item.fileId
                                        synchronized(this@coroutineScope) { savedCount++ }
                                    }
                                } finally {
                                    _downloadingOfflineIds.value = _downloadingOfflineIds.value - item.fileId
                                }
                            }
                        }
                    }.awaitAll()
                }
                _downloadedDriveFileIds.value = driveSyncRepository.getDownloadedFileIds(context)
                _statusBanner.value = if (savedCount > 0) {
                    "تم تنزيل $savedCount ملف للمذاكرة بدون نت."
                } else {
                    "تعذر تنزيل الملفات بدون نت، تأكد من الاتصال."
                }
            } finally {
                _isBatchDownloadingOffline.value = false
            }
        }
    }

    fun openDriveSyncedFile(context: Context, item: DriveSyncedFile) {
        viewModelScope.launch {
            _openingDriveFileId.value = item.fileId
            try {
                val alreadyOffline = item.fileId in _downloadedDriveFileIds.value
                val res = driveSyncRepository.downloadDriveFile(
                    context = context,
                    item = item,
                    exportToDownloads = !alreadyOffline
                )
                res.onSuccess { outcome ->
                    when (outcome) {
                        is GoogleDriveSyncRepository.DriveOpenOutcome.LocalFileReady -> {
                            _downloadedDriveFileIds.value = _downloadedDriveFileIds.value + item.fileId
                            if (!alreadyOffline) {
                                _statusBanner.value = if (outcome.savedToDownloads) {
                                    "Saved offline & Downloads/UniCore: ${outcome.file.name}"
                                } else {
                                    "Saved offline: ${outcome.file.name}"
                                }
                            }
                            if (outcome.mimeType == "application/pdf" || outcome.mimeType.startsWith("image/")) {
                                _inAppPreviewFile.value = InAppFilePreview(
                                    file = outcome.file,
                                    title = outcome.file.name,
                                    mimeType = outcome.mimeType
                                )
                            } else {
                                val openRes = driveSyncRepository.openLocalFileWithIntent(
                                    context, outcome.file, outcome.mimeType
                                )
                                if (openRes.isFailure) {
                                    _statusBanner.value = "Saved '${outcome.file.name}' offline."
                                }
                            }
                        }
                        is GoogleDriveSyncRepository.DriveOpenOutcome.FallbackToBrowser -> {
                            openExternalHttpsUrl(context, outcome.url)
                        }
                    }
                }.onFailure { err ->
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, err.message ?: "Could not open Drive file.")
                }
            } finally {
                _openingDriveFileId.value = null
            }
        }
    }

    private fun openExternalHttpsUrl(context: Context, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            _statusBanner.value = "No viewer or browser app found to open link."
        }
    }

    fun createQuiz(
        context: Context,
        courseId: String,
        title: String,
        durationMinutes: Int,
        startAtMillis: Long,
        endAtMillis: Long,
        quizImageUri: Uri?,
        questionPrompts: List<String>,
        optionBlocks: List<String>,
        correctIndices: List<Int>,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "quizzes",
                    "Student attempted to create quiz and answer key."
                )
                _statusBanner.value = "Access denied: Admin privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch

            val compressedImage = if (quizImageUri != null) {
                val res = withContext(Dispatchers.IO) {
                    ImageAttachmentHelper.compressUriToBase64(
                        context = context,
                        uri = quizImageUri,
                        maxBase64Chars = 1_500_000,
                        maxDimensionPx = 1400
                    )
                }
                res.getOrElse { err ->
                    _statusBanner.value = err.message ?: "Could not prepare quiz image."
                    return@launch
                }
            } else {
                null
            }

            val selectedCourse = (coursesState.value as? UiState.Success)?.data
                ?.firstOrNull { it.id == courseId }
            val result = repository.createQuizWithAnswerKey(
                courseId = courseId,
                title = title,
                durationMinutes = durationMinutes,
                startAtMillis = startAtMillis,
                endAtMillis = endAtMillis,
                quizImage = compressedImage,
                questionPrompts = questionPrompts,
                optionBlocks = optionBlocks,
                correctOptionIndices = correctIndices,
                governance = governance,
                departmentId = departmentId ?: selectedCourse?.departmentId,
                departmentName = departmentName ?: selectedCourse?.departmentName,
                academicYear = academicYear ?: selectedCourse?.academicYear,
                sectionName = sectionName ?: selectedCourse?.sectionName
            )
            _statusBanner.value = result.fold(
                onSuccess = { "Quiz created." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to create quiz.") }
            )
        }
    }

    suspend fun fetchQuizImageBytes(quiz: Quiz): ByteArray? {
        return repository.loadQuizImageBytes(quiz).getOrNull()
    }

    fun deleteQuiz(quizId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val result = repository.deleteQuiz(quizId)
            _statusBanner.value = result.fold(
                onSuccess = { "Quiz deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete quiz.") }
            )
        }
    }

    fun submitQuizAttempt(quiz: Quiz, selectedIndices: List<Int>) {
        viewModelScope.launch {
            if (!checkWriteQuota()) return@launch
            when (val rate = rateLimiter.checkAndConsume(RateLimiter.Bucket.QUIZ_SUBMIT)) {
                is RateLimiter.Decision.Blocked -> {
                    governance.logAuditEvent(
                        "RATE_LIMIT_TRIGGERED",
                        AuditSeverity.WARN,
                        "quiz_attempts",
                        "Quiz submission rate limit triggered."
                    )
                    _statusBanner.value = rate.reason
                    return@launch
                }
                RateLimiter.Decision.Allowed -> Unit
            }

            val result = repository.submitQuizAttempt(
                quizId = quiz.id,
                quizTitle = quiz.title,
                selectedIndices = selectedIndices,
                governance = governance
            )
            _statusBanner.value = result.fold(
                onSuccess = { "Quiz submitted for grading." },
                onFailure = {
                    InputValidator.safeUserErrorMessage(
                        it,
                        "Duplicate submission or permission restriction blocked."
                    )
                }
            )
        }
    }

    fun cancelQuizForViolation(quiz: Quiz, selectedIndices: List<Int>, reason: String) {
        viewModelScope.launch {
            val result = repository.cancelQuizForViolation(
                quizId = quiz.id,
                quizTitle = quiz.title,
                selectedIndices = selectedIndices,
                reason = reason,
                governance = governance
            )
            result.onFailure { err ->
                Log.w(TAG, "Could not persist violation cancellation", err)
            }
        }
    }

    fun resetCancelledAttempt(attempt: QuizAttempt) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "Only Super Admin can unlock cancelled quiz attempts."
                return@launch
            }
            val result = repository.resetCancelledAttemptAsSuperAdmin(attempt, governance)
            _statusBanner.value = result.fold(
                onSuccess = { "Cancelled attempt unlocked." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not unlock attempt.") }
            )
        }
    }

    fun gradeAttemptAsAdmin(attempt: QuizAttempt) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "quiz_attempts/${attempt.id}",
                    "Student attempted to finalize grade."
                )
                _statusBanner.value = "Access denied."
                return@launch
            }
            val result = repository.gradeQuizAttemptAsAdmin(attempt, governance)
            _statusBanner.value = result.fold(
                onSuccess = { score -> "Attempt graded: $score%." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Unable to finalize grade.") }
            )
        }
    }

    fun validateAndStoreFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            if (!checkWriteQuota()) return@launch
            val maxBytes = systemSettings.value.maxFileUploadBytes.toInt()
                .coerceIn(102_400, SecureFileValidator.DEFAULT_MAX_BYTES)

            val validation = withContext(Dispatchers.IO) {
                SecureFileValidator.validateAndStoreInSandbox(context, uri, maxBytes)
            }
            when (validation) {
                is SecureFileValidator.FileValidationResult.Rejected -> {
                    governance.logAuditEvent(
                        "FILE_UPLOAD_REJECTED",
                        AuditSeverity.WARN,
                        "users/$currentUserId/files",
                        validation.reason
                    )
                    _statusBanner.value = "Blocked: ${validation.reason}"
                }
                is SecureFileValidator.FileValidationResult.Success -> {
                    val res = repository.recordVerifiedFile(validation.file, governance)
                    _statusBanner.value = res.fold(
                        onSuccess = { "Saved (${validation.file.originalName})" },
                        onFailure = { InputValidator.safeUserErrorMessage(it, "Could not save file metadata.") }
                    )
                }
            }
        }
    }

    fun deleteVerifiedFile(context: Context, record: VerifiedFileRecord) {
        viewModelScope.launch {
            val res = repository.deleteVerifiedFile(context, record)
            _statusBanner.value = res.fold(
                onSuccess = { "Deleted (${record.originalName})." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete file.") }
            )
        }
    }

    fun askAiTutor(
        context: Context,
        rawPrompt: String,
        preferredLanguage: AppLanguage,
        selectedSourceId: String = StudyMaterialMatcher.SOURCE_AUTO
    ) {
        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            val quota = quotaSnapshot.value
            if (quota.aiHealth == ZeroCostQuotaManager.QuotaHealth.PAUSED_LIMIT_REACHED) {
                val reason = if (!quota.aiGloballyEnabled || quota.zeroCostLockActive) {
                    "AI Tutor is paused by Super Admin Zero-Cost Lock."
                } else {
                    "Daily free-tier AI quota (${quota.aiDailyCap}/${quota.aiDailyCap}) reached."
                }
                governance.logAuditEvent("QUOTA_LOCKED", AuditSeverity.WARN, "ai_logic", reason)
                _aiUiState.value = AiUiState.PausedQuota(reason)
                return@launch
            }

            val cleanPrompt = when (val v = InputValidator.validateBoundedText(rawPrompt, "Prompt", 3, 600)) {
                is InputValidator.ValidationResult.Valid -> v.value
                is InputValidator.ValidationResult.Invalid -> {
                    _aiUiState.value = AiUiState.Error(v.reason)
                    return@launch
                }
            }

            when (val rate = rateLimiter.checkAndConsume(RateLimiter.Bucket.AI_TUTOR)) {
                is RateLimiter.Decision.Blocked -> {
                    governance.logAuditEvent("RATE_LIMIT_TRIGGERED", AuditSeverity.WARN, "ai_logic", "AI rate limit.")
                    _aiUiState.value = AiUiState.Error(rate.reason)
                    return@launch
                }
                RateLimiter.Decision.Allowed -> Unit
            }

            if (quota.aiHealth == ZeroCostQuotaManager.QuotaHealth.WARNING_80_PERCENT) {
                governance.logAuditEvent(
                    "QUOTA_WARNING",
                    AuditSeverity.WARN,
                    "ai_logic",
                    "User reached >=80% daily AI cap (${quota.aiUsedToday}/${quota.aiDailyCap})."
                )
                _statusBanner.value = "Free-Tier Alert: ${quota.aiUsedToday}/${quota.aiDailyCap} AI calls used."
            }

            val allCandidates = availableAiSources.value
            val matchedCandidates = StudyMaterialMatcher.findBestMatches(
                prompt = cleanPrompt,
                candidates = allCandidates,
                pinnedSourceId = selectedSourceId,
                maxResults = 2
            )

            val initialLoadingText = if (matchedCandidates.isNotEmpty()) {
                val names = matchedCandidates.joinToString(" • ") { it.fileName }
                if (preferredLanguage == AppLanguage.ARABIC) "جاري فتح وقراءة: $names..."
                else "Reading: $names..."
            } else {
                null
            }
            _aiUiState.value = AiUiState.Loading(initialLoadingText)

            val loadedParts = loadMatchedMaterialsForAi(context, matchedCandidates)
            val usedLabels = loadedParts.map { it.sourceLabel }.distinct()
            val catalogSummary = if (loadedParts.isEmpty() && allCandidates.isNotEmpty()) {
                allCandidates.take(25).joinToString("\n") { c ->
                    "- ${c.displayTitle} (${c.fileName})${if (c.contextSubtitle.isNotBlank()) ": ${c.contextSubtitle}" else ""}"
                }
            } else {
                ""
            }

            var finalResponse = ""
            try {
                aiRepository.streamStudyAnswer(
                    prompt = cleanPrompt,
                    preferredLanguage = preferredLanguage,
                    materials = loadedParts,
                    availableCatalogSummary = catalogSummary
                ).collect { partial ->
                    finalResponse = partial
                    _aiUiState.value = AiUiState.Streaming(partial, usedLabels)
                }
                if (finalResponse.isNotBlank()) {
                    _aiUiState.value = AiUiState.Success(finalResponse, usedLabels)
                    repository.incrementDailyCounter(currentUserId, isAi = true)
                } else {
                    _aiUiState.value = AiUiState.Error("Tutor returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Tutor timed out", e)
                _aiUiState.value = AiUiState.Error("AI request timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Tutor failed", e)
                _aiUiState.value = AiUiState.Error(
                    InputValidator.safeUserErrorMessage(e, "AI Tutor is temporarily unavailable.")
                )
            }
        }
    }

    private suspend fun loadMatchedMaterialsForAi(
        context: Context,
        candidates: List<StudyMaterialMatcher.Candidate>
    ): List<AiTutorRepository.AiMaterialPart> {
        if (candidates.isEmpty()) return emptyList()
        val parts = mutableListOf<AiTutorRepository.AiMaterialPart>()
        var cumulativeBytes = 0

        for (candidate in candidates) {
            when (candidate) {
                is StudyMaterialMatcher.Candidate.CourseMaterial -> {
                    val course = candidate.course
                    val summaryText = buildString {
                        append("Course Title: ${course.title}\n")
                        if (!course.departmentName.isNullOrBlank()) append("Department: ${course.departmentName}\n")
                        if (!course.academicYear.isNullOrBlank()) append("Year: ${course.academicYear}\n")
                        if (course.description.isNotBlank()) append("Description: ${course.description}\n")
                    }.trim()

                    var localFile: File? = null
                    var mime = course.attachmentMimeType ?: "application/pdf"
                    if (candidate.hasBinaryFile) {
                        localFile = repository.downloadOrOpenCourseAttachment(context, course).getOrNull()
                    }

                    val filePart = localFile?.let { file ->
                        readFileIntoAiPart(
                            sourceLabel = candidate.fileName,
                            file = file,
                            mimeType = mime,
                            summary = summaryText,
                            cumulativeBytes = cumulativeBytes
                        ) { added -> cumulativeBytes += added }
                    }
                    parts.add(
                        filePart ?: AiTutorRepository.AiMaterialPart(
                            sourceLabel = candidate.displayTitle,
                            mimeType = "text/plain",
                            courseSummary = summaryText
                        )
                    )
                }
                is StudyMaterialMatcher.Candidate.DriveMaterial -> {
                    val outcome = driveSyncRepository.downloadDriveFile(
                        context = context,
                        item = candidate.file,
                        exportToDownloads = false
                    ).getOrNull()
                    if (outcome is GoogleDriveSyncRepository.DriveOpenOutcome.LocalFileReady) {
                        val filePart = readFileIntoAiPart(
                            sourceLabel = outcome.file.name.ifBlank { candidate.fileName },
                            file = outcome.file,
                            mimeType = outcome.mimeType,
                            summary = candidate.contextSubtitle,
                            cumulativeBytes = cumulativeBytes
                        ) { added -> cumulativeBytes += added }
                        if (filePart != null) parts.add(filePart)
                    }
                }
                is StudyMaterialMatcher.Candidate.VaultMaterial -> {
                    val record = candidate.record
                    val sandboxFile = withContext(Dispatchers.IO) {
                        File(File(context.filesDir, "secure_uploads"), record.storedName)
                    }
                    if (sandboxFile.exists() && sandboxFile.length() > 0L) {
                        val filePart = readFileIntoAiPart(
                            sourceLabel = record.originalName,
                            file = sandboxFile,
                            mimeType = record.mimeType,
                            summary = candidate.contextSubtitle,
                            cumulativeBytes = cumulativeBytes
                        ) { added -> cumulativeBytes += added }
                        if (filePart != null) parts.add(filePart)
                    }
                }
            }
        }
        return parts
    }

    private suspend fun readFileIntoAiPart(
        sourceLabel: String,
        file: File,
        mimeType: String,
        summary: String,
        cumulativeBytes: Int,
        onBytesUsed: (Int) -> Unit
    ): AiTutorRepository.AiMaterialPart? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) return@withContext null
        val size = file.length()
        if (StudyMaterialMatcher.isSupportedInlineMediaMime(mimeType) &&
            size <= StudyMaterialMatcher.MAX_INLINE_FILE_BYTES &&
            cumulativeBytes + size <= StudyMaterialMatcher.MAX_TOTAL_INLINE_BYTES
        ) {
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withContext null
            onBytesUsed(bytes.size)
            AiTutorRepository.AiMaterialPart(
                sourceLabel = sourceLabel,
                mimeType = mimeType,
                inlineBytes = bytes,
                courseSummary = summary
            )
        } else {
            val extracted = StudyMaterialMatcher.extractReadableTextFromDocument(file, mimeType)
            if (!extracted.isNullOrBlank()) {
                AiTutorRepository.AiMaterialPart(
                    sourceLabel = sourceLabel,
                    mimeType = "text/plain",
                    extractedText = extracted,
                    courseSummary = summary
                )
            } else {
                AiTutorRepository.AiMaterialPart(
                    sourceLabel = sourceLabel,
                    mimeType = mimeType,
                    courseSummary = summary
                )
            }
        }
    }

    fun sendSupportMessage(context: Context, subject: String, body: String, imageUri: Uri?) {
        viewModelScope.launch {
            val role = _userRole.value
            val channel = when (role) {
                UserRole.STUDENT, UserRole.DOCTOR -> SupportChannel.STUDENT_TO_ADMIN
                UserRole.ADMIN -> SupportChannel.ADMIN_TO_SUPER
                UserRole.SUPER_ADMIN -> {
                    _statusBanner.value = "Super Admin handles incoming escalations."
                    return@launch
                }
            }
            if (!checkWriteQuota()) return@launch

            val compressed = if (imageUri != null) {
                withContext(Dispatchers.IO) {
                    ImageAttachmentHelper.compressUriToBase64(context, imageUri, maxBase64Chars = 640_000)
                }.getOrElse { err ->
                    _statusBanner.value = err.message ?: "Invalid image attachment."
                    return@launch
                }
            } else {
                null
            }

            val res = governance.sendSupportMessage(
                channel = channel,
                senderRole = role,
                rawSubject = subject,
                rawBody = body,
                attachment = compressed
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Message sent." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to send message.") }
            )
        }
    }

    fun replyToSupportMessage(context: Context, message: SupportMessage, replyText: String, imageUri: Uri?) {
        viewModelScope.launch {
            val role = _userRole.value
            val channel = SupportChannel.fromRaw(message.channel)
            val allowed = (channel == SupportChannel.STUDENT_TO_ADMIN && (role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN)) ||
                (channel == SupportChannel.ADMIN_TO_SUPER && role == UserRole.SUPER_ADMIN)
            if (!allowed) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "support_messages/${message.id}",
                    "Unauthorized reply attempt."
                )
                _statusBanner.value = "Access denied."
                return@launch
            }

            val compressed = if (imageUri != null) {
                withContext(Dispatchers.IO) {
                    ImageAttachmentHelper.compressUriToBase64(context, imageUri, maxBase64Chars = 640_000)
                }.getOrElse { err ->
                    _statusBanner.value = err.message ?: "Invalid image attachment."
                    return@launch
                }
            } else {
                null
            }

            val res = governance.replyToSupportMessage(message, replyText, compressed)
            _statusBanner.value = res.fold(
                onSuccess = { "Reply sent." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to send reply.") }
            )
        }
    }

    fun deleteSupportMessage(messageId: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "support_messages/$messageId",
                    "Non-SuperAdmin attempted to delete a support message."
                )
                _statusBanner.value = "Only Super Admin can delete support messages."
                return@launch
            }
            val res = governance.deleteSupportMessage(messageId)
            _statusBanner.value = res.fold(
                onSuccess = { "Message deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete support message.") }
            )
        }
    }

    fun sendChatMessage(
        context: Context,
        roomId: String,
        departmentName: String?,
        academicYear: String?,
        sectionName: String? = null,
        rawText: String,
        imageUri: Uri?
    ) {
        viewModelScope.launch {
            if (!checkWriteQuota()) return@launch
            if (ProfanityFilter.containsProfanity(rawText)) {
                governance.logAuditEvent(
                    "PROFANITY_BLOCKED",
                    AuditSeverity.WARN,
                    "chat_rooms/$roomId",
                    "Blocked abusive message in study chat."
                )
                _statusBanner.value = "تم حظر الإرسال لاحتواء النص على ألفاظ غير لائقة."
                return@launch
            }
            val compressed = if (imageUri != null) {
                withContext(Dispatchers.IO) {
                    ImageAttachmentHelper.compressUriToBase64(context, imageUri, maxBase64Chars = 640_000)
                }.getOrElse { err ->
                    _statusBanner.value = err.message ?: "Invalid image attachment."
                    return@launch
                }
            } else {
                null
            }
            val profile = userProfile.value
            val isLockedStudent = _userRole.value == UserRole.STUDENT && profile?.placementCompleted == true
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val targetRoomId = if (isLockedStudent && profile != null) {
                resolveStudentLockedChatRoomId(profile, depts)
            } else {
                roomId
            }
            val targetDeptName = if (isLockedStudent) profile?.departmentName ?: departmentName else departmentName
            val targetYear = if (isLockedStudent) profile?.academicYear ?: academicYear else academicYear
            val targetSection = if (isLockedStudent) profile?.sectionName ?: sectionName else sectionName

            val res = governance.sendChatMessage(
                roomId = targetRoomId,
                departmentName = targetDeptName,
                academicYear = targetYear,
                sectionName = targetSection,
                senderRole = _userRole.value,
                rawText = rawText,
                attachment = compressed
            )
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, err.message ?: "Could not send chat message.")
            }
        }
    }

    fun deleteChatMessage(roomId: String, messageId: String) {
        viewModelScope.launch {
            val profile = userProfile.value
            val isLockedStudent = _userRole.value == UserRole.STUDENT && profile?.placementCompleted == true
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val targetRoomId = if (isLockedStudent && profile != null) {
                resolveStudentLockedChatRoomId(profile, depts)
            } else {
                roomId
            }
            val res = governance.deleteChatMessage(targetRoomId, messageId)
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not delete chat message.")
            }
        }
    }

    fun inviteAccountByEmail(
        email: String,
        nameHint: String,
        assignedRole: UserRole,
        assignedDepartmentIds: List<String> = emptyList(),
        assignedYears: List<String> = emptyList(),
        assignedCourseIds: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.ADMIN && _userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "Access denied."
                return@launch
            }
            if ((assignedRole == UserRole.ADMIN || assignedRole == UserRole.SUPER_ADMIN) && _userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "role_invites",
                    "Regular Admin attempted to invite an Admin/SuperAdmin account."
                )
                _statusBanner.value = "Only Super Admin can add Admin or Super Admin accounts."
                return@launch
            }
            val res = governance.inviteAccountByEmail(
                rawEmail = email,
                rawNameHint = nameHint,
                assignedRole = assignedRole,
                assignedDepartmentIds = assignedDepartmentIds,
                assignedYears = assignedYears,
                assignedCourseIds = assignedCourseIds
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Account added (${assignedRole.name}). Activated on Google Sign-In." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to add account.") }
            )
        }
    }

    fun revokeInvite(emailKey: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.ADMIN && _userRole.value != UserRole.SUPER_ADMIN) return@launch
            val res = governance.revokeInvite(emailKey)
            _statusBanner.value = res.fold(
                onSuccess = { "Invite removed." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not remove invite.") }
            )
        }
    }

    fun setUserAccountDisabled(targetUser: UserProfile, disabled: Boolean) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "users/${targetUser.userId}",
                    "Non-SuperAdmin attempted to toggle account status."
                )
                _statusBanner.value = "Only Super Admin can enable or disable accounts."
                return@launch
            }
            val res = governance.setUserAccountDisabled(targetUser, disabled)
            _statusBanner.value = res.fold(
                onSuccess = {
                    if (disabled) "${targetUser.displayName} disabled." else "${targetUser.displayName} re-enabled."
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not update account status.") }
            )
        }
    }

    fun setUserTimedBan(targetUser: UserProfile, durationMinutes: Long, reason: String) {
        viewModelScope.launch {
            val actorRole = _userRole.value
            val targetRole = UserRole.fromRaw(targetUser.role)
            val allowed = (actorRole == UserRole.SUPER_ADMIN && targetUser.userId != currentUserId && targetRole != UserRole.SUPER_ADMIN) ||
                (actorRole == UserRole.ADMIN && targetRole == UserRole.STUDENT && targetUser.userId != currentUserId)
            if (!allowed) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "users/${targetUser.userId}",
                    "Unauthorized timed ban attempt."
                )
                _statusBanner.value = "Insufficient permission to ban this account."
                return@launch
            }
            val res = governance.setUserTimedBan(targetUser, durationMinutes, reason)
            _statusBanner.value = res.fold(
                onSuccess = {
                    if (durationMinutes > 0L) "${targetUser.displayName} temporarily banned."
                    else "Ban lifted for ${targetUser.displayName}."
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not update ban.") }
            )
        }
    }

    fun promoteUserToAdmin(targetUser: UserProfile) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "admins/${targetUser.userId}",
                    "Non-SuperAdmin attempted to promote user."
                )
                _statusBanner.value = "Only Super Admin can promote Admins."
                return@launch
            }
            val res = governance.promoteUserToAdmin(targetUser)
            _statusBanner.value = res.fold(
                onSuccess = { "${targetUser.displayName} promoted to Admin." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Promotion failed.") }
            )
        }
    }

    fun demoteAdminToStudent(targetUid: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) return@launch
            val res = governance.demoteAdminToStudent(targetUid)
            _statusBanner.value = res.fold(
                onSuccess = { "User set back to Student." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not update role.") }
            )
        }
    }

    fun promoteUserToDoctor(
        targetUser: UserProfile,
        assignedDepartmentIds: List<String>,
        assignedYears: List<String>,
        assignedCourseIds: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.ADMIN && _userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "Admin privileges required."
                return@launch
            }
            val res = governance.promoteUserToDoctor(
                targetUser = targetUser,
                assignedDepartmentIds = assignedDepartmentIds,
                assignedYears = assignedYears,
                assignedCourseIds = assignedCourseIds
            )
            _statusBanner.value = res.fold(
                onSuccess = { "${targetUser.displayName} assigned as Doctor." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Doctor assignment failed.") }
            )
        }
    }

    fun updateDoctorScope(
        targetUser: UserProfile,
        assignedDepartmentIds: List<String>,
        assignedYears: List<String>,
        assignedCourseIds: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.ADMIN && _userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "Admin privileges required."
                return@launch
            }
            val res = governance.updateDoctorScope(
                targetUser = targetUser,
                assignedDepartmentIds = assignedDepartmentIds,
                assignedYears = assignedYears,
                assignedCourseIds = assignedCourseIds
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Updated scope for ${targetUser.displayName}." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to update Doctor scope.") }
            )
        }
    }

    fun demoteDoctorToStudent(targetUid: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.ADMIN && _userRole.value != UserRole.SUPER_ADMIN) return@launch
            val res = governance.demoteDoctorToStudent(targetUid)
            _statusBanner.value = res.fold(
                onSuccess = { "Doctor set back to Student." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not update role.") }
            )
        }
    }

    fun promoteUserToSuperAdmin(targetUser: UserProfile) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "super_admins/${targetUser.userId}",
                    "Non-SuperAdmin attempted Super Admin promotion."
                )
                _statusBanner.value = "Only Super Admin can grant Super Admin privileges."
                return@launch
            }
            val res = governance.promoteUserToSuperAdmin(targetUser)
            _statusBanner.value = res.fold(
                onSuccess = { "${targetUser.displayName} promoted to Super Admin." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Promotion failed.") }
            )
        }
    }

    fun demoteSuperAdminToAdmin(targetUid: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) return@launch
            val res = governance.demoteSuperAdminToAdmin(targetUid)
            _statusBanner.value = res.fold(
                onSuccess = { "Super Admin demoted to Admin." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not update role.") }
            )
        }
    }

    // --- Placement, Favorites, Assignments, Schedule, Zoom, Instructions & Section Messages ---

    fun saveAcademicPlacement(
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT && userProfile.value?.placementCompleted == true) {
                _statusBanner.value = "البيانات الأكاديمية مقفلة بعد الاختيار الأول."
                return@launch
            }
            val res = repository.saveUserAcademicPlacement(
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "$departmentName • $academicYear • $sectionName" },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not save placement.") }
            )
        }
    }

    fun toggleFavoriteCourse(courseId: String) {
        viewModelScope.launch {
            val currentFavs = userProfile.value?.favoriteCourseIds.orEmpty()
            val res = repository.toggleFavoriteCourse(courseId, currentFavs)
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not update favorites.")
            }
        }
    }

    fun toggleAssignmentCompleted(assignmentId: String) {
        viewModelScope.launch {
            val currentCompleted = userProfile.value?.completedAssignmentIds.orEmpty()
            val res = repository.toggleAssignmentCompleted(assignmentId, currentCompleted)
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not update assignment status.")
            }
        }
    }

    fun toggleWatchedLecture(courseId: String) {
        viewModelScope.launch {
            val currentWatched = userProfile.value?.watchedLectureIds.orEmpty()
            val res = repository.toggleWatchedLecture(courseId, currentWatched)
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not update lecture tracking.")
            }
        }
    }

    fun markLectureWatched(courseId: String) {
        viewModelScope.launch {
            val currentWatched = userProfile.value?.watchedLectureIds.orEmpty()
            repository.markLectureWatchedIfNeeded(courseId, currentWatched)
        }
    }

    fun setClassroomConnected(connected: Boolean) {
        viewModelScope.launch {
            repository.setClassroomConnected(connected)
        }
    }

    fun createAssignment(
        title: String,
        description: String,
        dueAtMillis: Long,
        courseId: String? = null,
        courseTitle: String? = null,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null,
        classroomLink: String? = null,
        videoUrl: String? = null,
        sourceType: String = "APP"
    ) {
        viewModelScope.launch {
            val isPersonalClassroom = sourceType == "CLASSROOM"
            if (!isPersonalClassroom && _userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "Access denied: Admin privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.createAssignment(
                title = title,
                description = description,
                dueAtMillis = dueAtMillis,
                courseId = courseId,
                courseTitle = courseTitle,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                classroomLink = classroomLink,
                videoUrl = videoUrl,
                sourceType = sourceType,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { if (isPersonalClassroom) "Imported from Google Classroom." else "Assignment published." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not save assignment.") }
            )
        }
    }

    fun importClassroomAssignments(
        items: List<Triple<String, String, Long>>,
        classroomLinks: List<String?> = emptyList(),
        courseTitles: List<String?> = emptyList()
    ) {
        viewModelScope.launch {
            if (!checkWriteQuota()) return@launch
            val profile = userProfile.value
            var count = 0
            items.forEachIndexed { idx, (title, desc, dueMs) ->
                val res = repository.createAssignment(
                    title = title,
                    description = desc,
                    dueAtMillis = dueMs,
                    courseTitle = courseTitles.getOrNull(idx),
                    departmentId = profile?.departmentId,
                    departmentName = profile?.departmentName,
                    academicYear = profile?.academicYear,
                    sectionName = profile?.sectionName,
                    classroomLink = classroomLinks.getOrNull(idx),
                    sourceType = "CLASSROOM",
                    governance = governance
                )
                if (res.isSuccess) count++
            }
            if (count > 0) {
                repository.setClassroomConnected(true)
                _statusBanner.value = "Synced $count assignments from Google Classroom."
            } else {
                _statusBanner.value = "No assignments imported."
            }
        }
    }

    fun syncGoogleClassroomTasks(tasks: List<com.example.data.repository.GoogleClassroomTask>) {
        viewModelScope.launch {
            if (tasks.isEmpty()) {
                repository.setClassroomConnected(true)
                _statusBanner.value = "Google Classroom connected (no upcoming coursework)."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val profile = userProfile.value
            val res = repository.upsertClassroomAssignments(
                tasks = tasks,
                studentDepartmentId = profile?.departmentId,
                studentDepartmentName = profile?.departmentName,
                studentYear = profile?.academicYear,
                studentSection = profile?.sectionName
            )
            _statusBanner.value = res.fold(
                onSuccess = { count ->
                    viewModelScope.launch { repository.setClassroomConnected(true) }
                    "Synced $count tasks from Google Classroom."
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Google Classroom sync failed.") }
            )
        }
    }

    fun deleteAssignment(assignmentId: String) {
        viewModelScope.launch {
            val res = repository.deleteAssignment(assignmentId)
            _statusBanner.value = res.fold(
                onSuccess = { "Assignment removed." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete assignment.") }
            )
        }
    }

    fun createScheduleItem(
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
        videoUrl: String?,
        dueAtMillis: Long = 0L
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "Access denied: Admin privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.createScheduleItem(
                title = title,
                itemType = itemType,
                dayOfWeek = dayOfWeek,
                startTimeText = startTimeText,
                endTimeText = endTimeText,
                locationOrMode = locationOrMode,
                instructorName = instructorName,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                courseId = courseId,
                videoUrl = videoUrl,
                dueAtMillis = dueAtMillis,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Schedule updated." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to add schedule entry.") }
            )
        }
    }

    fun deleteScheduleItem(itemId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val res = repository.deleteScheduleItem(itemId)
            _statusBanner.value = res.fold(
                onSuccess = { "Schedule entry deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete entry.") }
            )
        }
    }

    fun createZoomSession(
        title: String,
        topic: String,
        zoomUrl: String,
        scheduledAtMillis: Long,
        durationMinutes: Int,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        courseId: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "Access denied: Admin privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.createZoomSession(
                title = title,
                topic = topic,
                zoomUrl = zoomUrl,
                scheduledAtMillis = scheduledAtMillis,
                durationMinutes = durationMinutes,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                courseId = courseId,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Live Zoom session published." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not publish Zoom session.") }
            )
        }
    }

    fun deleteZoomSession(sessionId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val res = repository.deleteZoomSession(sessionId)
            _statusBanner.value = res.fold(
                onSuccess = { "Zoom session deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete Zoom session.") }
            )
        }
    }

    fun createInstruction(
        title: String,
        body: String,
        priority: InstructionPriority,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "Access denied: Admin privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.createInstruction(
                title = title,
                body = body,
                priority = priority,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Instruction notice published." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not publish instruction.") }
            )
        }
    }

    fun deleteInstruction(instructionId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val res = repository.deleteInstruction(instructionId)
            _statusBanner.value = res.fold(
                onSuccess = { "Instruction deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete instruction.") }
            )
        }
    }

    fun sendSectionMessage(
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String,
        messageType: SectionMessageType,
        pinned: Boolean,
        rawText: String,
        videoUrl: String? = null
    ) {
        viewModelScope.launch {
            if (!checkWriteQuota()) return@launch
            if (ProfanityFilter.containsProfanity(rawText)) {
                governance.logAuditEvent(
                    "PROFANITY_BLOCKED",
                    AuditSeverity.WARN,
                    "section_messages",
                    "Blocked abusive section message."
                )
                _statusBanner.value = "تم حظر الإرسال لاحتواء النص على ألفاظ غير لائقة."
                return@launch
            }
            val res = repository.sendSectionMessage(
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                senderRole = _userRole.value,
                messageType = messageType,
                pinned = pinned,
                rawText = rawText,
                videoUrl = videoUrl,
                governance = governance
            )
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, err.message ?: "Could not post section message.")
            }
        }
    }

    fun deleteSectionMessage(messageId: String) {
        viewModelScope.launch {
            val res = repository.deleteSectionMessage(messageId, governance)
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not delete section message.")
            }
        }
    }

    fun deleteNotification(notificationId: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "notifications/$notificationId",
                    "Non-SuperAdmin attempted to delete notification."
                )
                _statusBanner.value = "Only Super Admin can delete notifications."
                return@launch
            }
            val res = governance.deleteNotification(notificationId)
            _statusBanner.value = res.fold(
                onSuccess = { "Notification deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete notification.") }
            )
        }
    }

    fun sendBroadcastNotification(
        title: String,
        body: String,
        category: NotificationCategory,
        targetDepartmentId: String? = null,
        targetDepartmentName: String? = null,
        targetYear: String? = null,
        targetSection: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val res = governance.sendNotification(
                title = title,
                body = body,
                category = category,
                targetUid = "ALL",
                targetDepartmentId = targetDepartmentId,
                targetDepartmentName = targetDepartmentName,
                targetYear = targetYear,
                targetSection = targetSection
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Notification sent." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Could not send notification.") }
            )
        }
    }

    fun updateSystemSettings(
        dailyAiLimit: Long,
        dailyWriteLimit: Long,
        aiEnabled: Boolean,
        zeroCostLockActive: Boolean,
        tutorialVideoUrl: String? = null,
        tutorialVideoTitle: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "system_settings/global",
                    "Non-SuperAdmin attempted to alter Super Admin settings."
                )
                _statusBanner.value = "Super Admin privilege required."
                return@launch
            }
            val result = governance.updateSystemSettingsAsSuperAdmin(
                dailyAiLimit = dailyAiLimit,
                dailyWriteLimit = dailyWriteLimit,
                aiEnabled = aiEnabled,
                zeroCostLockActive = zeroCostLockActive,
                tutorialVideoUrl = tutorialVideoUrl,
                tutorialVideoTitle = tutorialVideoTitle
            )
            _statusBanner.value = result.fold(
                onSuccess = { "Settings saved." },
                onFailure = { InputValidator.safeUserErrorMessage(it, it.message ?: "Failed to update settings.") }
            )
        }
    }

    private suspend fun checkWriteQuota(): Boolean {
        val quota = quotaSnapshot.value
        if (quota.writeHealth == ZeroCostQuotaManager.QuotaHealth.PAUSED_LIMIT_REACHED) {
            _statusBanner.value = "Zero-Cost Safe Pause: Daily free-tier write limit reached."
            return false
        }
        if (quota.writeHealth == ZeroCostQuotaManager.QuotaHealth.WARNING_80_PERCENT) {
            _statusBanner.value = "Notice: ${quota.writesUsedToday}/${quota.writesDailyCap} daily writes used."
        }
        return true
    }

    private fun <T> Flow<List<T>>.asUiState(label: String): Flow<UiState<List<T>>> =
        this.map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreOrRethrow(error, label)
                emit(
                    UiState.Error(
                        InputValidator.safeUserErrorMessage(
                            firestoreError ?: error,
                            "Failed to load $label."
                        )
                    )
                )
            }

    private fun unwrapFirestoreOrRethrow(error: Throwable, label: String): FirebaseFirestoreException? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Stream error on $label", firestoreError ?: error)
        return firestoreError
    }

    private companion object {
        const val TAG = "UniCoreVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
