package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.cache.UniCoreCacheManager
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicSection
import com.example.data.model.AdminRecord
import com.example.data.model.AssignmentItem
import com.example.data.model.AssignmentSubmission
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AuditLog
import com.example.data.model.AuditSeverity
import com.example.data.model.ChallengeQuestion
import com.example.data.model.Course
import com.example.data.model.DriveFolderLink
import com.example.data.model.DriveSyncedFile
import com.example.data.model.FunTriviaEngine
import com.example.data.model.InstructionNotice
import com.example.data.model.InstructionPriority
import com.example.data.model.LeaderboardEntry
import com.example.data.model.Lecture
import com.example.data.model.LectureAttendance
import com.example.data.model.LectureStatus
import com.example.data.model.MaterialType
import com.example.data.model.NotificationCategory
import com.example.data.model.Quiz
import com.example.data.model.QuizAnswerKey
import com.example.data.model.QuizAttempt
import com.example.data.model.RoleInvite
import com.example.data.model.RenewableEnergyTimetablePreset
import com.example.data.model.ScheduleItem
import com.example.data.model.ScheduleItemType
import com.example.data.model.ScheduleTimetable
import com.example.data.model.SectionMessage
import com.example.data.model.SectionMessageType
import com.example.data.model.StudentRosterEntry
import com.example.data.model.StudyChatMessage
import com.example.data.model.SupportChannel
import com.example.data.model.SupportMessage
import com.example.data.model.SystemSettings
import com.example.data.model.TimetableSlot
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.VerifiedFileRecord
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AiTutorRepository
import com.example.data.repository.GoogleDriveSyncRepository
import com.example.data.repository.StudyMaterialMatcher
import com.example.data.repository.UniCoreGovernanceRepository
import com.example.data.repository.UniCoreRepository
import com.example.notifications.UniCoreNotificationManager
import com.example.security.FirestoreQuotaTracker
import com.example.security.ImageAttachmentHelper
import com.example.security.InputValidator
import com.example.security.JitsiQrDiagnosticReport
import com.example.security.ProfanityFilter
import com.example.security.RateLimiter
import com.example.security.SecureFileValidator
import com.example.security.SecurityProbeItem
import com.example.security.ZeroCostQuotaManager
import com.example.util.ArabicNormalizer
import com.example.util.XlsxHelper
import java.io.File
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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

sealed interface AiChallengeGenState {
    data object Idle : AiChallengeGenState
    data object Loading : AiChallengeGenState
    data class Ready(
        val courseId: String,
        val drafts: List<AiTutorRepository.GeneratedChallengeDraft>
    ) : AiChallengeGenState
    data class Error(val message: String) : AiChallengeGenState
}

data class InAppFilePreview(
    val file: File,
    val title: String,
    val mimeType: String
)

data class PomodoroUiState(
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val isFocusPhase: Boolean = true,
    val endAtMillis: Long = 0L,
    val sessionsCompleted: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class UniCoreViewModel(
    private val appContext: Context,
    private val repository: UniCoreRepository,
    private val governance: UniCoreGovernanceRepository,
    private val aiRepository: AiTutorRepository,
    private val driveSyncRepository: GoogleDriveSyncRepository,
    private val rateLimiter: RateLimiter,
    private val currentUserId: String,
    private val prefsRepository: UserPreferencesRepository = UserPreferencesRepository(appContext),
    private val safeBootMode: Boolean = false
) : ViewModel() {

    val studentGateway = com.unicore.core.gateway.StudentAppGateway(repository, governance)
    val adminGateway = com.unicore.core.gateway.AdminAppGateway(repository, governance)

    private val cachedRoleInitial = UniCoreRepository.getCachedUserRole(appContext, currentUserId)
    private val _sessionReady = MutableStateFlow(cachedRoleInitial != null)
    private val _userRole = MutableStateFlow(cachedRoleInitial ?: UserRole.STUDENT)
    val userRole: StateFlow<UserRole> = _userRole.asStateFlow()

    private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _placementSaving = MutableStateFlow(false)
    val placementSaving: StateFlow<Boolean> = _placementSaving.asStateFlow()

    private val _placementError = MutableStateFlow<String?>(null)
    val placementError: StateFlow<String?> = _placementError.asStateFlow()

    private val _localPlacementOverride = MutableStateFlow<UserProfile?>(null)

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

    private val _activeLiveLecture = MutableStateFlow<Lecture?>(null)
    val activeLiveLecture: StateFlow<Lecture?> = _activeLiveLecture.asStateFlow()

    private val _activeHostAttendanceSessionId = MutableStateFlow<String?>(null)
    val activeHostAttendanceSessionId: StateFlow<String?> = _activeHostAttendanceSessionId.asStateFlow()

    private val _pomodoroState = MutableStateFlow(PomodoroUiState())
    val pomodoroState: StateFlow<PomodoroUiState> = _pomodoroState.asStateFlow()

    private val _isRefreshingCache = MutableStateFlow(false)
    val isRefreshingCache: StateFlow<Boolean> = _isRefreshingCache.asStateFlow()

    private val _activeTab = MutableStateFlow("HOME")
    private val _qrScannerOpen = MutableStateFlow(false)
    private val _homeSummaryRefreshTick = MutableStateFlow(0L)

    fun updateActiveTab(tabName: String) {
        val clean = tabName.trim().uppercase()
        if (clean.isNotBlank() && _activeTab.value != clean) {
            _activeTab.value = clean
        }
    }

    fun setQrScannerOpen(open: Boolean) {
        if (_qrScannerOpen.value != open) {
            _qrScannerOpen.value = open
        }
    }

    private val _aiChallengeGenState = MutableStateFlow<AiChallengeGenState>(AiChallengeGenState.Idle)
    val aiChallengeGenState: StateFlow<AiChallengeGenState> = _aiChallengeGenState.asStateFlow()

    val quotaTelemetryState: StateFlow<FirestoreQuotaTracker.SessionQuotaSnapshot> = FirestoreQuotaTracker.snapshot

    private val _securityProbes = MutableStateFlow<List<SecurityProbeItem>>(emptyList())
    val securityProbes: StateFlow<List<SecurityProbeItem>> = _securityProbes.asStateFlow()

    private val _isProbingSecurity = MutableStateFlow(false)
    val isProbingSecurity: StateFlow<Boolean> = _isProbingSecurity.asStateFlow()

    private val _jitsiQrReport = MutableStateFlow<JitsiQrDiagnosticReport?>(null)
    val jitsiQrReport: StateFlow<JitsiQrDiagnosticReport?> = _jitsiQrReport.asStateFlow()

    private val _isProbingJitsi = MutableStateFlow(false)
    val isProbingJitsi: StateFlow<Boolean> = _isProbingJitsi.asStateFlow()

    private var activeAiChallengeJob: Job? = null
    private var didAttemptLeaderboardBackfill = false

    private var lastSyncedFoldersSignature: String? = null

    private var activeAiJob: Job? = null
    private var pomodoroTickerJob: Job? = null

    private val initExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        if (BuildConfig.DEBUG) Log.w(TAG, "Guarded init coroutine failure", throwable)
    }

    init {
        if (!safeBootMode) {
            viewModelScope.launch(Dispatchers.IO + initExceptionHandler) {
                runCatching {
                    val cachedIndex = driveSyncRepository.loadSyncedIndex(appContext)
                    if (cachedIndex.isNotEmpty() && (_driveFilesState.value as? UiState.Success)?.data.isNullOrEmpty()) {
                        _driveFilesState.value = UiState.Success(cachedIndex)
                    }
                    _downloadedDriveFileIds.value = driveSyncRepository.getDownloadedFileIds(appContext)
                }
                runCatching {
                    repository.probeServerClockOffset()
                }
            }
        }

        viewModelScope.launch(initExceptionHandler) {
            val res = runCatching {
                repository.ensureUserSessionProfile(governance, appContext)
            }.getOrElse { Result.failure(it) }
            res.onSuccess { resolvedRole ->
                _userRole.value = resolvedRole
                _sessionReady.value = true
            }.onFailure { err ->
                if (BuildConfig.DEBUG) Log.e(TAG, "Session bootstrap failed", err)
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

    val userProfile: StateFlow<UserProfile?> = combine(
        _sessionReady.flatMapLatest { ready ->
            if (!ready) flowOf(null)
            else repository.observeUserProfile(currentUserId)
                .catch { error ->
                    unwrapFirestoreOrRethrow(error, "observeUserProfile")
                    emit(null)
                }
        },
        _localPlacementOverride
    ) { remote, localOverride ->
        when {
            remote == null -> localOverride
            localOverride != null &&
                remote.userId == localOverride.userId &&
                (!remote.placementCompleted ||
                    remote.academicYear.isNullOrBlank() ||
                    remote.sectionName.isNullOrBlank()) -> remote.copy(
                displayName = localOverride.displayName.ifBlank { remote.displayName },
                departmentId = localOverride.departmentId,
                departmentName = localOverride.departmentName,
                academicYear = localOverride.academicYear,
                sectionName = localOverride.sectionName,
                studentCode = localOverride.studentCode ?: remote.studentCode,
                placementCompleted = true,
                lastActiveAtMillis = maxOf(remote.lastActiveAtMillis, localOverride.lastActiveAtMillis)
            )
            else -> remote
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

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
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow, _activeTab) { active, role, year, tab ->
            listOf(active, role != UserRole.STUDENT, year, tab)
        }
            .flatMapLatest { values ->
                val active = values[0] as Boolean
                val isAdmin = values[1] as Boolean
                val year = values[2] as String
                val tab = values[3] as String
                if (!active || tab !in setOf("COURSES", "AI_TUTOR", "CHALLENGES")) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    governance.observeDriveFolders(isAdmin, year).asUiState("drive_folders")
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val departmentsState: StateFlow<UiState<List<AcademicDepartment>>> =
        isActiveSessionFlow
            .flatMapLatest { active ->
                if (!active) flowOf(UiState.Success(emptyList()))
                else governance.observeDepartments().asUiState("departments")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val academicSectionsState: StateFlow<UiState<List<AcademicSection>>> =
        isActiveSessionFlow
            .flatMapLatest { active ->
                if (!active) flowOf(UiState.Success(emptyList()))
                else governance.observeAcademicSections().asUiState("academic_sections")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    init {
        if (!safeBootMode) {
            viewModelScope.launch(initExceptionHandler) {
                driveFoldersState.collect { state ->
                    if (state is UiState.Success) {
                        val signature = state.data
                            .sortedBy { it.folderId }
                            .joinToString("|") { "${it.folderId}:${it.folderUrl}:${it.updatedAt?.seconds ?: 0L}" }
                        if (signature != lastSyncedFoldersSignature) {
                            lastSyncedFoldersSignature = signature
                            runCatching { refreshDriveFiles(state.data) }
                        }
                    }
                }
            }
        }

        viewModelScope.launch(initExceptionHandler) {
            systemSettings.collect { settings ->
                runCatching {
                    prefsRepository.saveCachedCredits(
                        developedBy = settings.footerDevelopedBy.orEmpty(),
                        poweredBy = settings.footerPoweredBy.orEmpty(),
                        directedBy = settings.footerDirectedBy.orEmpty(),
                        typewriterEnabled = settings.creditsTypewriterEnabled,
                        placements = settings.creditsPlacements
                    )
                }
            }
        }

        viewModelScope.launch(initExceptionHandler) {
            combine(userProfile, departmentsState, _userRole) { profile, deptsUi, role ->
                Triple(profile, (deptsUi as? UiState.Success)?.data.orEmpty(), role)
            }.collect { (profile, depts, role) ->
                if (role == UserRole.STUDENT && profile?.placementCompleted == true) {
                    runCatching {
                        _selectedChatRoomId.value = resolveStudentLockedChatRoomId(profile, depts)
                    }
                }
            }
        }

        // Restore persistent background Pomodoro timer + sync Super Admin duration updates
        viewModelScope.launch(initExceptionHandler) {
            val savedPrefs = runCatching { prefsRepository.preferencesFlow.first() }.getOrNull()
            if (savedPrefs != null) {
                val now = System.currentTimeMillis()
                val focusMin = savedPrefs.pomodoroFocusMinutes.coerceIn(1, 180)
                val breakMin = savedPrefs.pomodoroBreakMinutes.coerceIn(1, 60)
                if (savedPrefs.pomodoroIsRunning && savedPrefs.pomodoroEndAtMillis > 0L) {
                    if (now >= savedPrefs.pomodoroEndAtMillis) {
                        val completedSessions = savedPrefs.pomodoroSessionsCompleted + if (savedPrefs.pomodoroIsFocusPhase) 1 else 0
                        val nextFocus = !savedPrefs.pomodoroIsFocusPhase
                        val nextRem = (if (nextFocus) focusMin else breakMin) * 60
                        _pomodoroState.value = PomodoroUiState(
                            focusMinutes = focusMin,
                            breakMinutes = breakMin,
                            remainingSeconds = nextRem,
                            isRunning = false,
                            isFocusPhase = nextFocus,
                            endAtMillis = 0L,
                            sessionsCompleted = completedSessions
                        )
                        runCatching {
                            prefsRepository.savePomodoroState(
                                focusMinutes = focusMin,
                                breakMinutes = breakMin,
                                remainingSeconds = nextRem,
                                isRunning = false,
                                isFocusPhase = nextFocus,
                                endAtMillis = 0L,
                                sessionsCompleted = completedSessions
                            )
                        }
                        if (!safeBootMode) {
                            runCatching {
                                notifyPomodoroFinished(wasFocusPhase = savedPrefs.pomodoroIsFocusPhase, prefs = savedPrefs)
                            }
                        }
                    } else {
                        val remSec = ((savedPrefs.pomodoroEndAtMillis - now + 999L) / 1000L).toInt().coerceAtLeast(1)
                        _pomodoroState.value = PomodoroUiState(
                            focusMinutes = focusMin,
                            breakMinutes = breakMin,
                            remainingSeconds = remSec,
                            isRunning = true,
                            isFocusPhase = savedPrefs.pomodoroIsFocusPhase,
                            endAtMillis = savedPrefs.pomodoroEndAtMillis,
                            sessionsCompleted = savedPrefs.pomodoroSessionsCompleted
                        )
                        startPomodoroTicker()
                    }
                } else {
                    _pomodoroState.value = PomodoroUiState(
                        focusMinutes = focusMin,
                        breakMinutes = breakMin,
                        remainingSeconds = savedPrefs.pomodoroRemainingSeconds.coerceAtLeast(1),
                        isRunning = false,
                        isFocusPhase = savedPrefs.pomodoroIsFocusPhase,
                        endAtMillis = 0L,
                        sessionsCompleted = savedPrefs.pomodoroSessionsCompleted
                    )
                }
            }

            systemSettings.collect { settings ->
                val newFocus = settings.pomodoroFocusMinutes.toInt().coerceIn(1, 180)
                val newBreak = settings.pomodoroBreakMinutes.toInt().coerceIn(1, 60)
                val cur = _pomodoroState.value
                if (newFocus != cur.focusMinutes || newBreak != cur.breakMinutes) {
                    val wasAtFullPhaseDuration = !cur.isRunning && (
                        (cur.isFocusPhase && cur.remainingSeconds == cur.focusMinutes * 60) ||
                            (!cur.isFocusPhase && cur.remainingSeconds == cur.breakMinutes * 60)
                        )
                    val updatedRem = if (wasAtFullPhaseDuration) {
                        (if (cur.isFocusPhase) newFocus else newBreak) * 60
                    } else {
                        cur.remainingSeconds
                    }
                    _pomodoroState.value = cur.copy(
                        focusMinutes = newFocus,
                        breakMinutes = newBreak,
                        remainingSeconds = updatedRem
                    )
                    runCatching {
                        prefsRepository.savePomodoroState(
                            focusMinutes = newFocus,
                            breakMinutes = newBreak,
                            remainingSeconds = updatedRem,
                            isRunning = cur.isRunning,
                            isFocusPhase = cur.isFocusPhase,
                            endAtMillis = cur.endAtMillis,
                            sessionsCompleted = cur.sessionsCompleted
                        )
                    }
                }
            }
        }

        // 12-hour Challenge Cycle rollover watcher + scheduled background alarm (bypassed in Safe Boot)
        if (!safeBootMode) {
            viewModelScope.launch(initExceptionHandler) {
                var knownRoundId = FunTriviaEngine.currentRoundId(System.currentTimeMillis())
                while (true) {
                    runCatching {
                        val now = System.currentTimeMillis()
                        val roundId = FunTriviaEngine.currentRoundId(now)
                        val nextAt = FunTriviaEngine.nextRefreshMillis(roundId)
                        val prefs = prefsRepository.preferencesFlow.first()
                        val isAr = prefs.language == AppLanguage.ARABIC
                        val title = if (isAr) "جولة تحدي جديدة جاهزة! 🔥" else "New 12h Challenge Round Ready!"
                        val body = if (isAr) "أسئلة جديدة متاحة الآن في قسم التحديات. ادخل وجرب مستواك!" else "Fresh 12-hour challenge questions are now unlocked in UniCore!"
                        if (prefs.systemNotificationsEnabled) {
                            UniCoreNotificationManager.scheduleChallengeCycleAlarm(
                                context = appContext,
                                nextCycleAtMillis = nextAt,
                                nextRoundId = roundId + 1L,
                                title = title,
                                body = body
                            )
                        }
                        if (prefs.lastNotifiedFunRoundId != -1L && roundId > prefs.lastNotifiedFunRoundId && roundId >= knownRoundId) {
                            if (prefs.systemNotificationsEnabled) {
                                if (prefs.notificationSoundEnabled) {
                                    UniCoreNotificationManager.playChimePreview(appContext)
                                }
                                UniCoreNotificationManager.showSystemNotification(
                                    context = appContext,
                                    notificationIdKey = "fun_round_$roundId",
                                    title = title,
                                    body = body,
                                    soundEnabled = prefs.notificationSoundEnabled,
                                    targetRoute = "CHALLENGES",
                                    targetEntityId = roundId.toString()
                                )
                            }
                            prefsRepository.markFunRoundNotified(roundId)
                        } else if (prefs.lastNotifiedFunRoundId == -1L) {
                            prefsRepository.markFunRoundNotified(roundId)
                        }
                        knownRoundId = roundId
                    }
                    delay(30_000L)
                }
            }
        }

        // Consolidated cohort timetable loader (1 read / 60-min TTL persistent cache, 0 live listeners)
        viewModelScope.launch(initExceptionHandler) {
            combine(isActiveSessionFlow, _userRole, userProfile, _activeTab) { active, role, profile, tab ->
                val triggerTab = if (safeBootMode) tab == "CAMPUS" else (tab == "CAMPUS" || tab == "HOME")
                Triple(active && triggerTab, role != UserRole.STUDENT, profile)
            }
                .distinctUntilChanged { a, b ->
                    a.first == b.first &&
                        a.second == b.second &&
                        a.third?.academicYear == b.third?.academicYear &&
                        a.third?.departmentName == b.third?.departmentName &&
                        a.third?.sectionKey == b.third?.sectionKey &&
                        a.third?.sectionName == b.third?.sectionName &&
                        a.third?.placementCompleted == b.third?.placementCompleted
                }
                .collect { (shouldLoad, isStaff, profile) ->
                    if (shouldLoad) {
                        runCatching {
                            loadScheduleTimetablesInternal(isStaff = isStaff, profile = profile, forceServer = false)
                        }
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

    private data class TabSessionParams(
        val active: Boolean,
        val isStaff: Boolean,
        val year: String,
        val tab: String
    )

    val quizzesState: StateFlow<UiState<List<Quiz>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow, _activeTab) { active, role, year, tab ->
            TabSessionParams(active, role != UserRole.STUDENT, year, tab)
        }
            .flatMapLatest { p ->
                when {
                    !p.active -> flowOf(UiState.Loading)
                    p.tab in setOf("COURSES", "CHALLENGES", "STUDENTS") ->
                        repository.observeQuizzes(p.isStaff, p.year).asUiState("quizzes")
                    p.tab == "HOME" ->
                        _homeSummaryRefreshTick.flatMapLatest {
                            repository.fetchQuizzesCached(p.isStaff, p.year)
                        }.asUiState("quizzes")
                    else -> flowOf(UiState.Success(emptyList()))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val attemptsState: StateFlow<UiState<List<QuizAttempt>>> =
        combine(isActiveSessionFlow, _userRole, _activeTab) { active, role, tab ->
            Triple(active, role != UserRole.STUDENT, tab)
        }
            .flatMapLatest { (active, isStaff, tab) ->
                when {
                    !active -> flowOf(UiState.Loading)
                    tab in setOf("COURSES", "CHALLENGES", "STUDENTS") ->
                        repository.observeQuizAttempts(isStaff).asUiState("quiz_attempts")
                    tab == "HOME" ->
                        _homeSummaryRefreshTick.flatMapLatest {
                            repository.fetchQuizAttemptsCached(isStaff)
                        }.asUiState("quiz_attempts")
                    else -> flowOf(UiState.Success(emptyList()))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val verifiedFilesState: StateFlow<UiState<List<VerifiedFileRecord>>> =
        combine(isActiveSessionFlow, _activeTab) { active, tab -> active to tab }
            .flatMapLatest { (active, tab) ->
                if (!active || tab !in setOf("COURSES", "AI_TUTOR", "CHALLENGES")) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    repository.observeVerifiedFiles(currentUserId).asUiState("verified_files")
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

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
        combine(isActiveSessionFlow, _userRole, _activeTab) { active, role, tab ->
            Triple(active, role, tab)
        }
            .flatMapLatest { (active, role, tab) ->
                if (!active || tab != "ACCOUNT") flowOf(UiState.Success(emptyList()))
                else governance.observeSupportMessages(role).asUiState("support_messages")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val usersDirectoryState: StateFlow<UiState<List<UserProfile>>> =
        combine(isActiveSessionFlow, _userRole, _activeTab) { active, role, tab ->
            Triple(active, role != UserRole.STUDENT, tab)
        }
            .flatMapLatest { (active, isStaff, tab) ->
                if (!active || !isStaff || (tab != "ACCOUNT" && tab != "STUDENTS")) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    governance.observeAllUsers().asUiState("users")
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val roleInvitesState: StateFlow<UiState<List<RoleInvite>>> =
        combine(isActiveSessionFlow, _userRole, _activeTab) { active, role, tab ->
            Triple(active, role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN, tab)
        }
            .flatMapLatest { (active, isAdmin, tab) ->
                if (!active || !isAdmin || tab != "ACCOUNT") flowOf(UiState.Success(emptyList()))
                else governance.observeRoleInvites().asUiState("role_invites")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    // Strictly restricted to SUPER_ADMIN only (hidden from both Students & Regular Admins)
    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        combine(_sessionReady, _userRole, _activeTab) { ready, role, tab ->
            Triple(ready, role == UserRole.SUPER_ADMIN, tab)
        }
            .flatMapLatest { (ready, isSuperAdmin, tab) ->
                if (!ready || !isSuperAdmin || tab != "ACCOUNT") flowOf(UiState.Success(emptyList()))
                else governance.observeAuditLogs().asUiState("audit_logs")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val adminsState: StateFlow<UiState<List<AdminRecord>>> =
        combine(_sessionReady, _userRole, _activeTab) { ready, role, tab ->
            Triple(ready, role == UserRole.SUPER_ADMIN, tab)
        }
            .flatMapLatest { (ready, isSuperAdmin, tab) ->
                if (!ready || !isSuperAdmin || tab != "ACCOUNT") flowOf(UiState.Success(emptyList()))
                else governance.observeAdmins().asUiState("admins")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    private data class ChatQueryParams(
        val active: Boolean,
        val role: UserRole,
        val profile: UserProfile?,
        val roomId: String,
        val departments: List<AcademicDepartment>,
        val tab: String
    )

    val chatMessagesState: StateFlow<UiState<List<StudyChatMessage>>> =
        combine(
            combine(isActiveSessionFlow, _userRole, userProfile) { active, role, profile ->
                Triple(active, role, profile)
            },
            combine(_selectedChatRoomId, departmentsState, _activeTab) { roomId, deptsUi, tab ->
                Triple(roomId, (deptsUi as? UiState.Success)?.data.orEmpty(), tab)
            }
        ) { left, right ->
            ChatQueryParams(
                active = left.first,
                role = left.second,
                profile = left.third,
                roomId = right.first,
                departments = right.second,
                tab = right.third
            )
        }
            .flatMapLatest { params ->
                if (!params.active || params.tab != "CHAT" || params.role == UserRole.STUDENT) {
                    flowOf(UiState.Success(emptyList()))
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

    val assignmentSubmissionsState: StateFlow<UiState<List<AssignmentSubmission>>> =
        combine(isActiveSessionFlow, _userRole, _activeTab) { active, role, tab ->
            Triple(active, role != UserRole.STUDENT, tab)
        }
            .flatMapLatest { (active, isStaff, tab) ->
                if (!active || (tab != "DUE" && tab != "STUDENTS")) flowOf(UiState.Success(emptyList()))
                else repository.observeAssignmentSubmissions(isStaff).asUiState("assignment_submissions")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val scheduleItemsState: StateFlow<UiState<List<ScheduleItem>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow, _activeTab) { active, role, year, tab ->
            TabSessionParams(active, role != UserRole.STUDENT, year, tab)
        }
            .flatMapLatest { p ->
                when {
                    !p.active -> flowOf(UiState.Loading)
                    p.tab == "CAMPUS" -> repository.observeScheduleItems(p.isStaff, p.year).asUiState("schedule_items")
                    p.tab == "HOME" -> _homeSummaryRefreshTick.flatMapLatest {
                        repository.fetchScheduleItemsCached(p.isStaff, p.year)
                    }.asUiState("schedule_items")
                    else -> flowOf(
                        UiState.Success(repository.getPeekScheduleItemsCached(p.isStaff, p.year).orEmpty())
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    data class ScheduleTimetableUiState(
        val bundles: List<ScheduleTimetable> = emptyList(),
        val isLoading: Boolean = false,
        val isRefreshing: Boolean = false,
        val isFromCache: Boolean = false,
        val isBundledFallback: Boolean = false,
        val cachedAtMillis: Long = 0L,
        val error: String? = null
    )

    private val _scheduleTimetableState = MutableStateFlow(ScheduleTimetableUiState(isLoading = true))
    val scheduleTimetableState: StateFlow<ScheduleTimetableUiState> = _scheduleTimetableState.asStateFlow()

    val lecturesState: StateFlow<UiState<List<Lecture>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
            Triple(active, role != UserRole.STUDENT, year)
        }
            .flatMapLatest { (active, isStaff, year) ->
                if (!active) flowOf(UiState.Loading)
                else repository.observeLectures(isStaff, year).asUiState("lectures")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val lectureAttendancesState: StateFlow<UiState<List<LectureAttendance>>> =
        combine(isActiveSessionFlow, _userRole, _activeTab) { active, role, tab ->
            Triple(active, role != UserRole.STUDENT, tab)
        }
            .flatMapLatest { (active, isStaff, tab) ->
                if (!active || tab != "STUDENTS") flowOf(UiState.Success(emptyList()))
                else repository.observeLectureAttendances(isStaff).asUiState("lecture_attendances")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val instructionsState: StateFlow<UiState<List<InstructionNotice>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow, _activeTab) { active, role, year, tab ->
            TabSessionParams(active, role != UserRole.STUDENT, year, tab)
        }
            .flatMapLatest { p ->
                if (!p.active || p.tab != "CAMPUS") flowOf(UiState.Success(emptyList()))
                else repository.observeInstructions(p.isStaff, p.year).asUiState("instructions")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    private data class SectionChatQueryParams(
        val active: Boolean,
        val isStaff: Boolean,
        val profile: UserProfile?,
        val tab: String
    )

    val sectionMessagesState: StateFlow<UiState<List<SectionMessage>>> =
        combine(isActiveSessionFlow, _userRole, userProfile, _activeTab) { active, role, profile, tab ->
            SectionChatQueryParams(active, role != UserRole.STUDENT, profile, tab)
        }
            .flatMapLatest { p ->
                when {
                    !p.active || p.tab != "CHAT" -> flowOf(UiState.Success(emptyList()))
                    p.isStaff -> repository.observeSectionMessages(isAdmin = true).asUiState("section_messages")
                    else -> {
                        val yr = p.profile?.academicYear?.trim().orEmpty()
                        val sec = p.profile?.sectionName?.trim().orEmpty()
                        val secKey = p.profile?.sectionKey?.trim().orEmpty()
                        if (yr.isBlank() || (sec.isBlank() && secKey.isBlank())) {
                            flowOf(UiState.Success(emptyList()))
                        } else {
                            repository.observeSectionMessages(
                                isAdmin = false,
                                studentYear = yr,
                                studentSection = sec,
                                studentSectionKey = secKey
                            ).asUiState("section_messages")
                        }
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val studentRosterState: StateFlow<UiState<List<StudentRosterEntry>>> =
        combine(_sessionReady, _userRole, _activeTab) { ready, role, tab ->
            Triple(ready, com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(role).canManageRoster, tab)
        }
            .flatMapLatest { (ready, canManageRoster, tab) ->
                if (!ready || !canManageRoster || tab != "ACCOUNT") flowOf(UiState.Success(emptyList()))
                else adminGateway.observeStudentRoster().asUiState("student_roster")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    private data class AttendanceFlowParams(
        val active: Boolean,
        val isStaff: Boolean,
        val year: String,
        val tab: String,
        val liveModalOpen: Boolean
    )

    private val attendanceLiveModalOpenFlow: Flow<Boolean> =
        combine(_qrScannerOpen, _activeHostAttendanceSessionId) { qrOpen, hostId ->
            qrOpen || !hostId.isNullOrBlank()
        }.distinctUntilChanged()

    val attendanceSessionsState: StateFlow<UiState<List<AttendanceSession>>> =
        combine(
            combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow) { active, role, year ->
                Triple(active, role != UserRole.STUDENT, year)
            },
            combine(_activeTab, attendanceLiveModalOpenFlow) { tab, modalOpen -> tab to modalOpen }
        ) { left, right ->
            AttendanceFlowParams(left.first, left.second, left.third, right.first, right.second)
        }
            .flatMapLatest { p ->
                val isLive = p.tab in setOf("CAMPUS", "COURSES", "STUDENTS") || p.liveModalOpen
                when {
                    !p.active -> flowOf(UiState.Success(emptyList()))
                    isLive -> repository.observeAttendanceSessions(p.isStaff, p.year).asUiState("attendance_sessions")
                    p.tab == "HOME" -> _homeSummaryRefreshTick.flatMapLatest {
                        repository.fetchAttendanceSessionsCached(p.isStaff, p.year)
                    }.asUiState("attendance_sessions")
                    else -> flowOf(UiState.Success(emptyList()))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val allAttendanceRecordsState: StateFlow<UiState<List<AttendanceRecord>>> =
        combine(isActiveSessionFlow, _userRole, _activeTab, attendanceLiveModalOpenFlow) { active, role, tab, modalOpen ->
            AttendanceFlowParams(active, role != UserRole.STUDENT, "", tab, modalOpen)
        }
            .flatMapLatest { p ->
                val isLive = p.tab in setOf("CAMPUS", "COURSES", "STUDENTS") || p.liveModalOpen
                when {
                    !p.active -> flowOf(UiState.Success(emptyList()))
                    isLive -> repository.observeAllAttendanceRecords(p.isStaff).asUiState("attendance_records")
                    p.tab == "HOME" -> _homeSummaryRefreshTick.flatMapLatest {
                        repository.fetchAllAttendanceRecordsCached(p.isStaff)
                    }.asUiState("attendance_records")
                    else -> flowOf(UiState.Success(emptyList()))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val activeHostAttendanceSession: StateFlow<AttendanceSession?> =
        combine(_activeHostAttendanceSessionId, attendanceSessionsState) { id, sessionsUi ->
            if (id.isNullOrBlank()) null
            else (sessionsUi as? UiState.Success)?.data?.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val activeHostSessionRecords: StateFlow<List<AttendanceRecord>> =
        _activeHostAttendanceSessionId
            .flatMapLatest { sid ->
                if (sid.isNullOrBlank()) flowOf(emptyList())
                else repository.observeAttendanceRecordsForSession(sid).catch { emit(emptyList()) }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val challengeQuestionsState: StateFlow<UiState<List<ChallengeQuestion>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow, _activeTab) { active, role, year, tab ->
            TabSessionParams(active, role != UserRole.STUDENT, year, tab)
        }
            .flatMapLatest { p ->
                if (!p.active || (p.tab != "CHALLENGES" && p.tab != "CAMPUS")) flowOf(UiState.Success(emptyList()))
                else repository.observeChallengeQuestions(p.isStaff, p.year).asUiState("challenge_questions")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        combine(isActiveSessionFlow, _userRole, studentAcademicYearFlow, _activeTab) { active, role, year, tab ->
            TabSessionParams(active, role != UserRole.STUDENT, year, tab)
        }
            .flatMapLatest { p ->
                if (!p.active || p.tab != "CHALLENGES") flowOf(UiState.Success(emptyList()))
                else repository.observeLeaderboardEntries(p.isStaff, p.year).asUiState("leaderboard_entries")
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Success(emptyList()))

    init {
        // One-time backfill of local challenge XP/streak into public leaderboard for active students
        if (!safeBootMode) {
            viewModelScope.launch(initExceptionHandler) {
                combine(isActiveSessionFlow, userProfile, _userRole) { active, profile, role ->
                    Triple(active, profile, role)
                }.collect { (active, profile, role) ->
                    if (!didAttemptLeaderboardBackfill &&
                        active &&
                        role == UserRole.STUDENT &&
                        profile != null &&
                        profile.placementCompleted
                    ) {
                        val prefs = runCatching { prefsRepository.preferencesFlow.first() }.getOrNull()
                        if (prefs != null && prefs.funXp > 0) {
                            didAttemptLeaderboardBackfill = true
                            runCatching {
                                repository.syncMyLeaderboardEntry(
                                    userProfile = profile,
                                    totalXp = prefs.funXp,
                                    streakCount = prefs.funStreak,
                                    roundsCompleted = prefs.funRoundsCompleted,
                                    lastRoundId = prefs.funLastCompletedRoundId
                                )
                            }
                        } else if (prefs != null) {
                            didAttemptLeaderboardBackfill = true
                        }
                    }
                }
            }
        }

        // Auto-exit active Jitsi room if doctor/admin/super_admin ends or removes the lecture
        viewModelScope.launch(initExceptionHandler) {
            lecturesState.collect { state ->
                val active = _activeLiveLecture.value ?: return@collect
                if (state is UiState.Success) {
                    val fresh = state.data.firstOrNull { it.id == active.id }
                    if (fresh == null || fresh.lectureStatus == LectureStatus.ENDED) {
                        _activeLiveLecture.value = null
                        val isAr = runCatching { prefsRepository.preferencesFlow.first().language == AppLanguage.ARABIC }.getOrDefault(false)
                        _statusBanner.value = if (isAr) "تم إنهاء المحاضرة المباشرة." else "Live lecture has ended."
                    } else {
                        _activeLiveLecture.value = fresh
                    }
                }
            }
        }
    }

    fun startOrSyncFunRound(roundId: Long, questionIds: List<String>, resetSeen: Boolean) {
        viewModelScope.launch {
            prefsRepository.startOrSyncFunRound(roundId, questionIds, resetSeen)
        }
    }

    fun recordFunAnswerAndSync(
        roundId: Long,
        questionId: String,
        isCorrect: Boolean,
        totalQuestionsInRound: Int,
        newAnsweredCount: Int,
        newCorrectCount: Int
    ) {
        viewModelScope.launch {
            prefsRepository.recordFunAnswer(
                roundId = roundId,
                questionId = questionId,
                isCorrect = isCorrect,
                totalQuestionsInRound = totalQuestionsInRound,
                newAnsweredCount = newAnsweredCount,
                newCorrectCount = newCorrectCount
            )
            if (_userRole.value == UserRole.STUDENT) {
                val profile = userProfile.value
                val prefs = runCatching { prefsRepository.preferencesFlow.first() }.getOrNull()
                if (profile != null && prefs != null) {
                    repository.syncMyLeaderboardEntry(
                        userProfile = profile,
                        totalXp = prefs.funXp,
                        streakCount = prefs.funStreak,
                        roundsCompleted = prefs.funRoundsCompleted,
                        lastRoundId = prefs.funLastCompletedRoundId
                    )
                }
            }
        }
    }

    fun clearAiChallengeDrafts() {
        activeAiChallengeJob?.cancel()
        _aiChallengeGenState.value = AiChallengeGenState.Idle
    }

    fun createChallengeQuestion(
        course: Course,
        questionText: String,
        options: List<String>,
        correctIdx: Int,
        explanation: String
    ) {
        viewModelScope.launch {
            val role = _userRole.value
            val canManage = role == UserRole.SUPER_ADMIN ||
                (role == UserRole.DOCTOR && AcademicScopeFilter.matchesDoctorScope(
                    userProfile = userProfile.value,
                    itemCourseId = course.id,
                    itemDeptId = course.departmentId,
                    itemYear = course.academicYear
                ))
            if (!canManage) {
                _statusBanner.value = "Only Super Admin or assigned course Doctor can add challenge questions."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.saveChallengeQuestion(
                course = course,
                questionText = questionText,
                options = options,
                correctIdx = correctIdx,
                explanation = explanation,
                sourceType = "MANUAL",
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Question added to challenge bank." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not save question.") }
            )
        }
    }

    fun deleteChallengeQuestion(question: ChallengeQuestion) {
        viewModelScope.launch {
            val role = _userRole.value
            val canManage = role == UserRole.SUPER_ADMIN ||
                (role == UserRole.DOCTOR && (question.createdBy == currentUserId || AcademicScopeFilter.matchesDoctorScope(
                    userProfile = userProfile.value,
                    itemCourseId = question.courseId,
                    itemDeptId = question.departmentId,
                    itemYear = question.academicYear
                )))
            if (!canManage) {
                _statusBanner.value = "Only Super Admin or assigned Doctor can delete this question."
                return@launch
            }
            val res = repository.deleteChallengeQuestion(question.id, governance)
            _statusBanner.value = res.fold(
                onSuccess = { "Question removed from challenge bank." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to delete question.") }
            )
        }
    }

    fun generateAiQuestionsForCourse(
        context: Context,
        course: Course,
        count: Int = 4,
        preferredLanguage: AppLanguage = AppLanguage.ARABIC
    ) {
        activeAiChallengeJob?.cancel()
        activeAiChallengeJob = viewModelScope.launch {
            val role = _userRole.value
            val canManage = role == UserRole.SUPER_ADMIN ||
                (role == UserRole.DOCTOR && AcademicScopeFilter.matchesDoctorScope(
                    userProfile = userProfile.value,
                    itemCourseId = course.id,
                    itemDeptId = course.departmentId,
                    itemYear = course.academicYear
                ))
            if (!canManage) {
                _aiChallengeGenState.value = AiChallengeGenState.Error("Only Super Admin or assigned Doctor can generate curriculum questions.")
                return@launch
            }
            val quota = quotaSnapshot.value
            if (!quota.aiGloballyEnabled || quota.zeroCostLockActive || quota.aiHealth == ZeroCostQuotaManager.QuotaHealth.PAUSED_LIMIT_REACHED) {
                _aiChallengeGenState.value = AiChallengeGenState.Error("AI quota reached or disabled by system settings.")
                return@launch
            }
            when (val rate = rateLimiter.checkAndConsume(RateLimiter.Bucket.AI_TUTOR)) {
                is RateLimiter.Decision.Blocked -> {
                    _aiChallengeGenState.value = AiChallengeGenState.Error(rate.reason)
                    return@launch
                }
                RateLimiter.Decision.Allowed -> Unit
            }

            _aiChallengeGenState.value = AiChallengeGenState.Loading
            try {
                val allCandidates = availableAiSources.value
                val courseCandidate = listOf(StudyMaterialMatcher.Candidate.CourseMaterial(course))
                val relatedDrive = StudyMaterialMatcher.findBestMatches(
                    prompt = course.title,
                    candidates = allCandidates.filterIsInstance<StudyMaterialMatcher.Candidate.DriveMaterial>(),
                    pinnedSourceId = StudyMaterialMatcher.SOURCE_AUTO,
                    maxResults = 1
                )
                val loadedParts = loadMatchedMaterialsForAi(context, (courseCandidate + relatedDrive).take(2))
                val res = aiRepository.generateCurriculumChallengeQuestions(
                    courseTitle = course.title,
                    courseDescription = course.description,
                    materials = loadedParts,
                    count = count.coerceIn(2, 6),
                    preferredLanguage = preferredLanguage
                )
                res.onSuccess { drafts ->
                    repository.incrementDailyCounter(currentUserId, isAi = true)
                    _aiChallengeGenState.value = AiChallengeGenState.Ready(course.id, drafts)
                }.onFailure { err ->
                    _aiChallengeGenState.value = AiChallengeGenState.Error(
                        InputValidator.safeUserErrorMessage(err, "Could not generate questions from course materials.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiChallengeGenState.value = AiChallengeGenState.Error(
                    InputValidator.safeUserErrorMessage(e, "Failed to generate challenge questions.")
                )
            }
        }
    }

    fun saveGeneratedChallengeQuestions(
        course: Course,
        drafts: List<AiTutorRepository.GeneratedChallengeDraft>
    ) {
        viewModelScope.launch {
            val role = _userRole.value
            val canManage = role == UserRole.SUPER_ADMIN ||
                (role == UserRole.DOCTOR && AcademicScopeFilter.matchesDoctorScope(
                    userProfile = userProfile.value,
                    itemCourseId = course.id,
                    itemDeptId = course.departmentId,
                    itemYear = course.academicYear
                ))
            if (!canManage) {
                _statusBanner.value = "Only Super Admin or assigned Doctor can save questions."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.saveBulkChallengeQuestions(course, drafts, governance)
            res.onSuccess { count ->
                _aiChallengeGenState.value = AiChallengeGenState.Idle
                _statusBanner.value = "Saved $count curriculum questions for ${course.title}."
            }.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not save generated questions.")
            }
        }
    }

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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to create course.") }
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
            if (result.isSuccess) {
                UniCoreCacheManager.invalidateCourseCache(appContext, courseId)
            }
            _statusBanner.value = result.fold(
                onSuccess = { "Course updated." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to update course.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not save department.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete department.") }
            )
        }
    }

    fun upsertAcademicSection(
        existingSectionId: String?,
        name: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        orderIndex: Long = 0L
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.HIGH,
                    "academic_sections",
                    "Non-SuperAdmin attempted to modify academic sections."
                )
                _statusBanner.value = "إدارة السكاشن متاحة للسوبر أدمن فقط."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = governance.upsertAcademicSection(
                existingSectionId = existingSectionId,
                rawName = name,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                orderIndex = orderIndex
            )
            _statusBanner.value = res.fold(
                onSuccess = { "تم حفظ السكشن بنجاح." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر حفظ السكشن.") }
            )
        }
    }

    fun deleteAcademicSection(sectionId: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "إدارة السكاشن متاحة للسوبر أدمن فقط."
                return@launch
            }
            val res = governance.deleteAcademicSection(sectionId)
            _statusBanner.value = res.fold(
                onSuccess = { "تم حذف السكشن بنجاح." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر حذف السكشن.") }
            )
        }
    }

    fun forceRefreshAllData(context: Context = appContext) {
        if (_isRefreshingCache.value) return
        viewModelScope.launch {
            _isRefreshingCache.value = true
            try {
                UniCoreCacheManager.clearTransientCaches(context)
                lastSyncedFoldersSignature = null
                repository.probeServerClockOffset()
                val res = repository.forceRefreshServerCache(
                    isStaff = _userRole.value != UserRole.STUDENT,
                    studentYear = userProfile.value?.academicYear.orEmpty()
                )
                governance.refreshReferenceCaches()
                _homeSummaryRefreshTick.value += 1L
                loadScheduleTimetablesInternal(
                    isStaff = _userRole.value != UserRole.STUDENT,
                    profile = userProfile.value,
                    forceServer = true
                )
                val folders = (driveFoldersState.value as? UiState.Success)?.data.orEmpty()
                if (folders.isNotEmpty()) {
                    refreshDriveFiles(folders)
                }
                _statusBanner.value = res.fold(
                    onSuccess = { "تم تحديث البيانات والملفات من السيرفر بنجاح." },
                    onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر التحديث من السيرفر. تأكد من الاتصال.") }
                )
            } finally {
                _isRefreshingCache.value = false
            }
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
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not open file.")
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
            if (result.isSuccess) {
                UniCoreCacheManager.invalidateCourseCache(appContext, courseId)
            }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not connect storage folder.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not update storage folder.") }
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
                            InputValidator.safeUserErrorMessage(err, "Drive sync failed.")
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
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not save offline file.")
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
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not open Drive file.")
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
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not prepare quiz image.")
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to create quiz.") }
            )
        }
    }

    suspend fun fetchQuizImageBytes(quiz: Quiz): ByteArray? {
        return repository.loadQuizImageBytes(quiz, appContext).getOrNull()
    }

    fun deleteQuiz(quizId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val result = repository.deleteQuiz(quizId)
            if (result.isSuccess) {
                UniCoreCacheManager.invalidateQuizImage(appContext, quizId)
            }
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
                governance = governance,
                archiveMonthKey = quiz.archiveMonthKey,
                archiveMonthLabel = quiz.archiveMonthLabel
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
                if (BuildConfig.DEBUG) Log.w(TAG, "Could not persist violation cancellation", err)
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

    suspend fun fetchQuizAnswerKeyForReview(quizId: String): Result<QuizAnswerKey> {
        if (_userRole.value == UserRole.STUDENT) {
            return Result.failure(IllegalAccessException("Staff privileges required."))
        }
        return repository.fetchQuizAnswerKeyForReview(quizId)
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
                if (BuildConfig.DEBUG) Log.e(TAG, "AI Tutor timed out", e)
                _aiUiState.value = AiUiState.Error("AI request timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "AI Tutor failed", e)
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
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Invalid image attachment.")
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to send message.") }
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
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Invalid image attachment.")
                    return@launch
                }
            } else {
                null
            }

            val res = governance.replyToSupportMessage(message, replyText, compressed)
            _statusBanner.value = res.fold(
                onSuccess = { "Reply sent." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to send reply.") }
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
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "شات التخصصات غير متاح للطلاب، استخدم شات السكشن الخاص بك."
                return@launch
            }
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
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Invalid image attachment.")
                    return@launch
                }
            } else {
                null
            }
            val res = governance.sendChatMessage(
                roomId = roomId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                senderRole = _userRole.value,
                rawText = rawText,
                attachment = compressed
            )
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not send chat message.")
            }
        }
    }

    fun deleteChatMessage(roomId: String, messageId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val res = governance.deleteChatMessage(roomId, messageId)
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to add account.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not update account status.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not update ban.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Promotion failed.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Doctor assignment failed.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to update Doctor scope.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Promotion failed.") }
            )
        }
    }

    fun demoteSuperAdminToAdmin(targetUid: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) return@launch
            val res = governance.demoteSuperAdminToAdmin(targetUid)
            _statusBanner.value = res.fold(
                onSuccess = { "Super Admin demoted to Admin." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not update role.") }
            )
        }
    }

    // --- Placement, Favorites, Assignments, Schedule, Zoom, Instructions & Section Messages ---

    suspend fun lookupStudentRoster(rawStudentCode: String): Result<StudentRosterEntry?> {
        return repository.fetchStudentRosterPreview(rawStudentCode)
    }

    fun clearPlacementError() {
        _placementError.value = null
    }

    fun saveAcademicPlacement(
        studentCode: String,
        enteredFullName: String? = null,
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String,
        onSuccess: () -> Unit = {}
    ) {
        if (_placementSaving.value) return
        viewModelScope.launch {
            val profile = userProfile.value
            val isPlacementComplete = profile != null &&
                profile.placementCompleted &&
                !profile.academicYear.isNullOrBlank() &&
                !profile.sectionName.isNullOrBlank()
            if (_userRole.value == UserRole.STUDENT && isPlacementComplete) {
                val lockedMsg = "البيانات الأكاديمية مقفلة بعد الاختيار الأول. تواصل مع السوبر أدمن للتعديل."
                _placementError.value = lockedMsg
                _statusBanner.value = lockedMsg
                return@launch
            }
            _placementSaving.value = true
            _placementError.value = null
            try {
                val res = repository.saveUserAcademicPlacement(
                    studentCode = studentCode,
                    enteredFullName = enteredFullName,
                    departmentId = departmentId,
                    departmentName = departmentName,
                    academicYear = academicYear,
                    sectionName = sectionName,
                    governance = governance
                )
                res.onSuccess { savedProfile ->
                    _localPlacementOverride.value = savedProfile
                    _placementError.value = null
                    _statusBanner.value = "$departmentName • $academicYear • $sectionName (${savedProfile.studentCode ?: studentCode})"
                    onSuccess()
                }.onFailure { err ->
                    val safeMsg = InputValidator.safeUserErrorMessage(
                        err,
                        "تعذر التحقق من الكود وحفظ البيانات. تأكد من الاتصال وصلاحيات الحساب."
                    )
                    _placementError.value = safeMsg
                    _statusBanner.value = safeMsg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeMsg = InputValidator.safeUserErrorMessage(
                    e,
                    "تعذر التحقق من الكود وحفظ البيانات. حاول مرة أخرى."
                )
                _placementError.value = safeMsg
                _statusBanner.value = safeMsg
            } finally {
                _placementSaving.value = false
            }
        }
    }

    fun updateStudentPlacementAsSuperAdmin(
        targetUser: UserProfile,
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String,
        studentCode: String?
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "صلاحية السوبر أدمن مطلوبة لتعديل بيانات الطالب."
                return@launch
            }
            val res = governance.updateStudentPlacementAsSuperAdmin(
                targetUser = targetUser,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                studentCode = studentCode
            )
            _statusBanner.value = res.fold(
                onSuccess = { "تم تحديث بيانات الطالب ${targetUser.displayName}." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر تحديث البيانات الأكاديمية.") }
            )
        }
    }

    fun upsertRosterEntry(
        studentCode: String,
        studentName: String,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null
    ) {
        viewModelScope.launch {
            val res = adminGateway.upsertRosterEntry(
                actorRole = _userRole.value,
                studentCode = studentCode,
                studentName = studentName,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName
            )
            _statusBanner.value = res.fold(
                onSuccess = { "تم حفظ سجل الطالب ($studentCode)." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر حفظ سجل الكشف.") }
            )
        }
    }

    fun importRosterFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            if (!com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(_userRole.value).canManageRoster) {
                _statusBanner.value = "صلاحية الأدمن أو السوبر أدمن مطلوبة لاستيراد كشف الطلاب."
                return@launch
            }
            val parsedResult = try {
                withContext(Dispatchers.IO) {
                    val raw = XlsxHelper.readSpreadsheetRows(context, uri)
                    XlsxHelper.parseRosterRowsDetailed(raw)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = InputValidator.safeUserErrorMessage(
                    e,
                    "تعذر قراءة ملف الكشف. تأكد أن الملف بصيغة Excel (.xlsx) أو CSV UTF-8."
                )
                return@launch
            }

            if (parsedResult.rows.isEmpty()) {
                _statusBanner.value = if (parsedResult.rejectedCorruptedRows > 0) {
                    "يحتوي الملف على بيانات تالفة أو رموز غير صالحة (${parsedResult.rejectedCorruptedRows} صف) أو ترميز غير مدعوم. احفظه بصيغة Excel (.xlsx) أو CSV UTF-8 ثم أعد المحاولة."
                } else {
                    "لم يتم العثور على صفوف صالحة بأعمدة (كود الطالب، اسم الطالب، السكشن). استخدم قالب الكشف أو تأكد من تنسيق الأعمدة."
                }
                return@launch
            }

            if (parsedResult.rejectedCorruptedRows > parsedResult.rows.size) {
                _statusBanner.value =
                    "تم رفض الاستيراد لأن معظم صفوف الملف تالفة أو مشوهة (${parsedResult.rejectedCorruptedRows} صف تالف). أعد تصدير الملف بصيغة Excel (.xlsx) أو CSV UTF-8."
                return@launch
            }

            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val res = adminGateway.importRosterRows(_userRole.value, parsedResult.rows, depts)
            _statusBanner.value = res.fold(
                onSuccess = { count ->
                    if (parsedResult.rejectedCorruptedRows > 0) {
                        "تم استيراد $count طالب في الكشف (وتجاهل ${parsedResult.rejectedCorruptedRows} صف تالف أو غير مكتمل)."
                    } else {
                        "تم استيراد/تحديث $count طالب في الكشف."
                    }
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر قراءة ملف الكشف.") }
            )
        }
    }

    fun unlinkRosterClaim(studentCode: String) {
        viewModelScope.launch {
            if (!com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(_userRole.value).canManageRoster) return@launch
            val res = governance.unlinkRosterClaim(studentCode)
            _statusBanner.value = res.fold(
                onSuccess = { "تم فك ارتباط الكود $studentCode." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر فك الارتباط.") }
            )
        }
    }

    fun deleteRosterEntry(studentCode: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) return@launch
            val res = governance.deleteRosterEntry(studentCode)
            _statusBanner.value = res.fold(
                onSuccess = { "تم حذف الطالب من الكشف." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر الحذف.") }
            )
        }
    }

    fun deleteAllRosterEntries() {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "صلاحية السوبر أدمن مطلوبة لمسح كشف الطلاب بالكامل."
                return@launch
            }
            val res = governance.deleteAllRosterEntries()
            _statusBanner.value = res.fold(
                onSuccess = { deleted ->
                    if (deleted == 0) {
                        "كشف الطلاب فارغ بالفعل."
                    } else {
                        "تم مسح جميع الأسماء والأكواد من الكشف ($deleted سجل)."
                    }
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر مسح كشف الطلاب بالكامل.") }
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

    fun deleteUserAccount(targetUser: UserProfile) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "users/${targetUser.userId}",
                    "Non-SuperAdmin attempted to delete user account."
                )
                _statusBanner.value = "Only Super Admin can delete user accounts."
                return@launch
            }
            if (targetUser.userId == currentUserId) {
                _statusBanner.value = "You cannot delete your own Super Admin account."
                return@launch
            }
            val res = governance.deleteUserAccountAsSuperAdmin(targetUser)
            _statusBanner.value = res.fold(
                onSuccess = { "Deleted user ${targetUser.displayName}." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete user.") }
            )
        }
    }

    fun createAssignment(
        title: String,
        description: String,
        dueAtMillis: Long,
        maxPoints: Int = 100,
        courseId: String? = null,
        courseTitle: String? = null,
        departmentId: String? = null,
        departmentName: String? = null,
        academicYear: String? = null,
        sectionName: String? = null,
        attachmentUri: Uri? = null,
        videoUrl: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "Access denied: Staff privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val encodedAttachment = if (attachmentUri != null) {
                encodeAttachmentUri(attachmentUri).getOrElse { err ->
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Invalid assignment attachment.")
                    return@launch
                }
            } else {
                null
            }
            val res = repository.createAssignment(
                title = title,
                description = description,
                dueAtMillis = dueAtMillis,
                maxPoints = maxPoints,
                courseId = courseId,
                courseTitle = courseTitle,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                attachmentName = encodedAttachment?.first,
                attachmentMimeType = encodedAttachment?.second,
                attachmentBase64 = encodedAttachment?.third,
                videoUrl = videoUrl,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Assignment published." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not save assignment.") }
            )
        }
    }

    fun submitAssignmentWork(
        assignment: AssignmentItem,
        answerText: String,
        attachmentUri: Uri?
    ) {
        viewModelScope.launch {
            if (!checkWriteQuota()) return@launch
            val encodedAttachment = if (attachmentUri != null) {
                encodeAttachmentUri(attachmentUri).getOrElse { err ->
                    _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Invalid submission file.")
                    return@launch
                }
            } else {
                null
            }
            val res = repository.submitAssignmentWork(
                assignment = assignment,
                rawAnswerText = answerText,
                attachmentName = encodedAttachment?.first,
                attachmentMimeType = encodedAttachment?.second,
                attachmentBase64 = encodedAttachment?.third,
                currentCompleted = userProfile.value?.completedAssignmentIds.orEmpty(),
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Assignment submitted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not submit assignment.") }
            )
        }
    }

    fun gradeAssignmentSubmission(
        submission: AssignmentSubmission,
        score: Int,
        feedback: String
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "Access denied: Staff privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.gradeAssignmentSubmission(
                submission = submission,
                score = score,
                feedback = feedback,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { "Assignment graded." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not save grade.") }
            )
        }
    }

    private suspend fun encodeAttachmentUri(uri: Uri): Result<Triple<String, String, String>> = withContext(Dispatchers.IO) {
        val validation = SecureFileValidator.validateAndStoreInSandbox(appContext, uri, maxBytes = 500_000)
        when (validation) {
            is SecureFileValidator.FileValidationResult.Rejected -> {
                Result.failure(IllegalArgumentException(validation.reason))
            }
            is SecureFileValidator.FileValidationResult.Success -> {
                val file = File(validation.file.sandboxPath)
                val bytes = runCatching { file.readBytes() }.also { runCatching { file.delete() } }.getOrElse {
                    return@withContext Result.failure(it)
                }
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (b64.length > 700_000) {
                    return@withContext Result.failure(IllegalArgumentException("Attachment exceeds 500 KB limit."))
                }
                Result.success(Triple(validation.file.originalName, validation.file.mimeType, b64))
            }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to add schedule entry.") }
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

    fun importScheduleFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val role = _userRole.value
            if (role != UserRole.SUPER_ADMIN && role != UserRole.ADMIN) {
                _statusBanner.value = "صلاحية الأدمن أو السوبر أدمن مطلوبة لاستيراد الجدول."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val rows = try {
                withContext(Dispatchers.IO) {
                    val raw = XlsxHelper.readSpreadsheetRows(context, uri)
                    XlsxHelper.parseScheduleRows(raw)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = InputValidator.safeUserErrorMessage(
                    e,
                    "تعذر قراءة ملف الجدول. تأكد أنه بصيغة Excel (.xlsx) أو CSV UTF-8."
                )
                return@launch
            }
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val courses = (coursesState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.bulkImportScheduleItems(rows, depts, courses, governance)
            _statusBanner.value = res.fold(
                onSuccess = { count -> "تم استيراد $count حصة إلى الجدول الدراسي." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر قراءة ملف الجدول.") }
            )
        }
    }

    fun syncScheduleFromUrl(customUrl: String? = null) {
        viewModelScope.launch {
            val role = _userRole.value
            if (role != UserRole.SUPER_ADMIN && role != UserRole.ADMIN) {
                _statusBanner.value = "صلاحية الأدمن أو السوبر أدمن مطلوبة لمزامنة الجدول."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val urlToUse = customUrl?.trim()?.takeIf { it.isNotBlank() }
                ?: systemSettings.value.scheduleImportUrl.orEmpty()
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val courses = (coursesState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.syncScheduleFromUrl(urlToUse, depts, courses, governance)
            _statusBanner.value = res.fold(
                onSuccess = { count -> "تمت مزامنة $count حصة من رابط الجدول." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر مزامنة الجدول من الرابط.") }
            )
        }
    }

    fun downloadScheduleTemplate(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { XlsxHelper.generateScheduleTemplateXlsx(context) }
                .onSuccess { _statusBanner.value = "تم حفظ قالب الجدول في Downloads/UniCore (${it.name})." }
                .onFailure { _statusBanner.value = "تعذر إنشاء قالب الجدول." }
        }
    }

    private suspend fun loadScheduleTimetablesInternal(
        isStaff: Boolean = _userRole.value != UserRole.STUDENT,
        profile: UserProfile? = userProfile.value,
        forceServer: Boolean = false
    ) {
        _scheduleTimetableState.value = _scheduleTimetableState.value.copy(
            isLoading = _scheduleTimetableState.value.bundles.isEmpty(),
            isRefreshing = forceServer,
            error = null
        )
        val res = repository.fetchScheduleTimetables(
            context = appContext,
            isStaff = isStaff,
            studentProfile = profile,
            forceServer = forceServer
        )
        _scheduleTimetableState.value = res.fold(
            onSuccess = { loaded ->
                ScheduleTimetableUiState(
                    bundles = loaded.bundles,
                    isLoading = false,
                    isRefreshing = false,
                    isFromCache = loaded.isFromCache,
                    isBundledFallback = loaded.isBundledFallback,
                    cachedAtMillis = loaded.cachedAtMillis,
                    error = null
                )
            },
            onFailure = { err ->
                _scheduleTimetableState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = InputValidator.safeUserErrorMessage(err, "تعذر تحميل الجدول الدراسي.")
                )
            }
        )
    }

    fun refreshScheduleTimetable() {
        viewModelScope.launch {
            loadScheduleTimetablesInternal(
                isStaff = _userRole.value != UserRole.STUDENT,
                profile = userProfile.value,
                forceServer = true
            )
            _statusBanner.value = "تم تحديث جدول المحاضرات من السيرفر."
        }
    }

    fun publishOfficialRenewable2026Timetable() {
        viewModelScope.launch {
            if (!com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(_userRole.value).canManageTimetable) {
                _statusBanner.value = "نشر وتحديث جدول الفرقة متاح للأدمن والسوبر أدمن فقط."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val preset = RenewableEnergyTimetablePreset.buildDefaultTimetable()
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val matchedDeptId = depts.firstOrNull {
                ArabicNormalizer.departmentsMatch(it.name, preset.departmentName)
            }?.id
            val updaterName = userProfile.value?.displayName?.takeIf { it.isNotBlank() } ?: "Admin"
            val res = adminGateway.publishTimetable(
                context = appContext,
                actorRole = _userRole.value,
                timetableId = preset.id,
                title = preset.title,
                universitySubtitle = preset.universitySubtitle,
                departmentId = matchedDeptId,
                departmentName = preset.departmentName,
                academicYear = preset.academicYear,
                academicSeason = preset.academicSeason,
                sectionScope = preset.sectionScope,
                entries = preset.entries,
                updatedByName = updaterName,
                published = true
            )
            res.onSuccess {
                loadScheduleTimetablesInternal(forceServer = true)
                _statusBanner.value = "تم حفظ ونشر جدول الفرقة الأولى — قسم الطاقة المتجددة (2026-2027) بنجاح (${it.totalPeriods} فترة)."
            }.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر نشر الجدول الدراسي.")
            }
        }
    }

    fun publishScheduleTimetableFromRawInput(
        rawText: String,
        timetableId: String = RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID,
        titleOverride: String? = null,
        subtitleOverride: String? = null,
        departmentName: String = RenewableEnergyTimetablePreset.DEPARTMENT_NAME,
        academicYear: String = RenewableEnergyTimetablePreset.ACADEMIC_YEAR,
        academicSeason: String = RenewableEnergyTimetablePreset.ACADEMIC_SEASON,
        sectionScope: String = RenewableEnergyTimetablePreset.SECTION_SCOPE
    ) {
        viewModelScope.launch {
            if (!com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(_userRole.value).canManageTimetable) {
                _statusBanner.value = "استيراد وتحديث جدول الفرقة متاح للأدمن والسوبر أدمن فقط."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val parsed = runCatching {
                XlsxHelper.parseTimetableInput(
                    rawText = rawText,
                    defaultDepartment = departmentName,
                    defaultYear = academicYear,
                    defaultSeason = academicSeason,
                    defaultSectionScope = sectionScope
                )
            }.getOrElse {
                _statusBanner.value = "تعذر قراءة صيغة CSV أو JSON. تأكد من صحة الأعمدة أو الصيغة."
                return@launch
            }
            if (parsed.entries.isEmpty()) {
                _statusBanner.value = "لم يتم العثور على أي حصص أو محاضرات صالحة في النص المُدخل."
                return@launch
            }
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val finalDept = departmentName.trim().ifBlank { parsed.departmentName }
            val finalYear = academicYear.trim().ifBlank { parsed.academicYear }
            val finalSeason = academicSeason.trim().ifBlank { parsed.academicSeason }
            val finalScope = sectionScope.trim().ifBlank { parsed.sectionScope }
            val matchedDeptId = depts.firstOrNull {
                ArabicNormalizer.departmentsMatch(it.name, finalDept)
            }?.id
            val updaterName = userProfile.value?.displayName?.takeIf { it.isNotBlank() } ?: "Admin"
            val res = adminGateway.publishTimetable(
                context = appContext,
                actorRole = _userRole.value,
                timetableId = timetableId,
                title = titleOverride?.trim()?.takeIf { it.length >= 2 } ?: parsed.title,
                universitySubtitle = subtitleOverride?.trim()?.takeIf { it.isNotBlank() } ?: parsed.universitySubtitle,
                departmentId = matchedDeptId,
                departmentName = finalDept,
                academicYear = finalYear,
                academicSeason = finalSeason,
                sectionScope = finalScope,
                entries = parsed.entries,
                updatedByName = updaterName,
                published = true
            )
            res.onSuccess {
                loadScheduleTimetablesInternal(forceServer = true)
                _statusBanner.value = "تم تحديث جدول «${it.academicYear} — ${it.departmentName}» (${it.totalPeriods} فترة • v${it.version})."
            }.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر حفظ الجدول.")
            }
        }
    }

    fun publishScheduleTimetableFromUri(
        context: Context,
        uri: Uri,
        timetableId: String = RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID,
        titleOverride: String? = null,
        subtitleOverride: String? = null,
        departmentName: String = RenewableEnergyTimetablePreset.DEPARTMENT_NAME,
        academicYear: String = RenewableEnergyTimetablePreset.ACADEMIC_YEAR,
        academicSeason: String = RenewableEnergyTimetablePreset.ACADEMIC_SEASON,
        sectionScope: String = RenewableEnergyTimetablePreset.SECTION_SCOPE
    ) {
        viewModelScope.launch {
            if (!com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(_userRole.value).canManageTimetable) {
                _statusBanner.value = "استيراد وتحديث جدول الفرقة متاح للأدمن والسوبر أدمن فقط."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val pathHint = uri.lastPathSegment.orEmpty().lowercase(java.util.Locale.ROOT)
                    val mime = context.contentResolver.getType(uri).orEmpty().lowercase(java.util.Locale.ROOT)
                    if (pathHint.endsWith(".json") || mime.contains("json")) {
                        val txt = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                        XlsxHelper.parseTimetableJsonText(txt, departmentName, academicYear, academicSeason, sectionScope)
                    } else {
                        val rows = XlsxHelper.readSpreadsheetRows(context, uri)
                        XlsxHelper.parseTimetableFromRows(rows, departmentName, academicYear, academicSeason, sectionScope)
                    }
                }.getOrNull()
            }
            if (parsed == null || parsed.entries.isEmpty()) {
                _statusBanner.value = "لم يتم العثور على جدول صالح داخل الملف المختار (CSV / JSON / XLSX)."
                return@launch
            }
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val finalDept = departmentName.trim().ifBlank { parsed.departmentName }
            val finalYear = academicYear.trim().ifBlank { parsed.academicYear }
            val finalSeason = academicSeason.trim().ifBlank { parsed.academicSeason }
            val finalScope = sectionScope.trim().ifBlank { parsed.sectionScope }
            val matchedDeptId = depts.firstOrNull {
                ArabicNormalizer.departmentsMatch(it.name, finalDept)
            }?.id
            val updaterName = userProfile.value?.displayName?.takeIf { it.isNotBlank() } ?: "Admin"
            val res = adminGateway.publishTimetable(
                context = appContext,
                actorRole = _userRole.value,
                timetableId = timetableId,
                title = titleOverride?.trim()?.takeIf { it.length >= 2 } ?: parsed.title,
                universitySubtitle = subtitleOverride?.trim()?.takeIf { it.isNotBlank() } ?: parsed.universitySubtitle,
                departmentId = matchedDeptId,
                departmentName = finalDept,
                academicYear = finalYear,
                academicSeason = finalSeason,
                sectionScope = finalScope,
                entries = parsed.entries,
                updatedByName = updaterName,
                published = true
            )
            res.onSuccess {
                loadScheduleTimetablesInternal(forceServer = true)
                _statusBanner.value = "تم استيراد ونشر الجدول من الملف (${it.totalPeriods} فترة • v${it.version})."
            }.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر نشر الجدول من الملف.")
            }
        }
    }

    fun publishScheduleTimetableFromUrl(
        rawUrl: String,
        timetableId: String = RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID,
        departmentName: String = RenewableEnergyTimetablePreset.DEPARTMENT_NAME,
        academicYear: String = RenewableEnergyTimetablePreset.ACADEMIC_YEAR,
        academicSeason: String = RenewableEnergyTimetablePreset.ACADEMIC_SEASON,
        sectionScope: String = RenewableEnergyTimetablePreset.SECTION_SCOPE
    ) {
        viewModelScope.launch {
            if (!com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(_userRole.value).canManageTimetable) {
                _statusBanner.value = "مزامنة جدول الفرقة متاح للأدمن والسوبر أدمن فقط."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val fetched = repository.fetchTimetablePayloadFromUrl(
                rawUrl = rawUrl,
                defaultDepartment = departmentName,
                defaultYear = academicYear,
                defaultSeason = academicSeason,
                defaultSectionScope = sectionScope
            )
            val parsed = fetched.getOrElse { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر جلب الجدول من الرابط.")
                return@launch
            }
            val depts = (departmentsState.value as? UiState.Success)?.data.orEmpty()
            val finalDept = departmentName.trim().ifBlank { parsed.departmentName }
            val finalYear = academicYear.trim().ifBlank { parsed.academicYear }
            val matchedDeptId = depts.firstOrNull {
                ArabicNormalizer.departmentsMatch(it.name, finalDept)
            }?.id
            val updaterName = userProfile.value?.displayName?.takeIf { it.isNotBlank() } ?: "Admin"
            val res = adminGateway.publishTimetable(
                context = appContext,
                actorRole = _userRole.value,
                timetableId = timetableId,
                title = parsed.title,
                universitySubtitle = parsed.universitySubtitle,
                departmentId = matchedDeptId,
                departmentName = finalDept,
                academicYear = finalYear,
                academicSeason = academicSeason.trim().ifBlank { parsed.academicSeason },
                sectionScope = sectionScope.trim().ifBlank { parsed.sectionScope },
                entries = parsed.entries,
                updatedByName = updaterName,
                published = true
            )
            res.onSuccess {
                loadScheduleTimetablesInternal(forceServer = true)
                _statusBanner.value = "تمت مزامنة ونشر الجدول من الرابط (${it.totalPeriods} فترة • v${it.version})."
            }.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر نشر الجدول من الرابط.")
            }
        }
    }

    fun deleteScheduleTimetable(timetableId: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                _statusBanner.value = "حذف جدول الفرقة متاح للسوبر أدمن فقط."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val res = repository.deleteScheduleTimetableAsSuperAdmin(appContext, timetableId, governance)
            res.onSuccess {
                loadScheduleTimetablesInternal(forceServer = true)
                _statusBanner.value = "تم حذف الجدول المحفوظ والرجوع للوضع الافتراضي."
            }.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر حذف الجدول.")
            }
        }
    }

    fun downloadRosterTemplate(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { XlsxHelper.generateRosterTemplateXlsx(context) }
                .onSuccess { _statusBanner.value = "تم حفظ قالب الكشف في Downloads/UniCore (${it.name})." }
                .onFailure { _statusBanner.value = "تعذر إنشاء قالب الكشف." }
        }
    }

    // --- Smart Dynamic 15s QR Attendance ---

    fun startAttendanceSession(
        courseId: String?,
        courseName: String,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?,
        lectureId: String? = null,
        scheduleItemId: String? = null
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "تسجيل الحضور بالباركود متاح للدكتور والإدارة فقط."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val hostEmail = governance.fetchUserEmailForReport(currentUserId)
            val res = repository.startAttendanceSession(
                courseId = courseId,
                courseName = courseName,
                departmentId = departmentId,
                departmentName = departmentName,
                academicYear = academicYear,
                sectionName = sectionName,
                hostEmail = hostEmail,
                lectureId = lectureId,
                scheduleItemId = scheduleItemId,
                governance = governance
            )
            res.onSuccess { session ->
                _activeHostAttendanceSessionId.value = session.id
            }.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر بدء جلسة الحضور.")
            }
        }
    }

    fun openAttendanceSessionDialog(sessionId: String) {
        _activeHostAttendanceSessionId.value = sessionId
    }

    fun closeAttendanceSessionDialog() {
        _activeHostAttendanceSessionId.value = null
    }

    fun deleteAttendanceSession(sessionId: String) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_SUPER_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "attendance_sessions/$sessionId",
                    "Non-SuperAdmin attempted to delete QR attendance session."
                )
                _statusBanner.value = "حذف جلسات الحضور متاح للسوبر أدمن فقط."
                return@launch
            }
            val res = repository.deleteAttendanceSessionAsSuperAdmin(sessionId, governance)
            if (res.isSuccess && _activeHostAttendanceSessionId.value == sessionId) {
                _activeHostAttendanceSessionId.value = null
            }
            _statusBanner.value = res.fold(
                onSuccess = { "تم حذف جلسة الحضور وسجلاتها بنجاح." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر حذف جلسة الحضور.") }
            )
        }
    }

    fun rotateActiveAttendanceToken() {
        val session = activeHostAttendanceSession.value ?: return
        if (session.status != "active") return
        viewModelScope.launch {
            repository.rotateAttendanceToken(session)
        }
    }

    fun upsertManualAttendance(
        session: AttendanceSession,
        studentCode: String,
        studentName: String,
        statusRaw: String
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val normCode = ArabicNormalizer.normalizeStudentCode(studentCode)
            val users = (usersDirectoryState.value as? UiState.Success)?.data.orEmpty()
            val matchedStudent = users.firstOrNull {
                ArabicNormalizer.normalizeStudentCode(it.studentCode.orEmpty()) == normCode
            } ?: repository.findStudentProfileByCode(normCode)
            val res = repository.upsertManualAttendanceRecord(
                session = session,
                targetStudent = matchedStudent,
                rawStudentCode = studentCode,
                rawStudentName = studentName,
                status = statusRaw
            )
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "تعذر تسجيل الطالب يدوياً.")
            }
        }
    }

    fun endAttendanceSessionAndExport(
        context: Context,
        session: AttendanceSession,
        records: List<AttendanceRecord>,
        isArabic: Boolean
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val file = withContext(Dispatchers.IO) {
                XlsxHelper.generateAttendanceReportXlsx(context, session, records, isArabic)
            }
            if (session.status == "active") {
                repository.endAttendanceSession(
                    session = session,
                    archiveReportName = file.name,
                    attendanceCount = records.size.toLong(),
                    governance = governance
                )
            }
            val doctorEmail = session.hostEmail?.takeIf { it.contains("@") && !it.endsWith("@unicore.edu") }
                ?: governance.fetchUserEmailForReport(session.hostUid)
            val subject = if (isArabic) {
                "تقرير حضور: ${session.courseName} (${session.sessionDateKey})"
            } else {
                "Attendance Report: ${session.courseName} (${session.sessionDateKey})"
            }
            val body = if (isArabic) {
                "مرفق ملف الحضور (Excel) لمادة ${session.courseName} بتاريخ ${session.sessionDateKey}.\nإجمالي الحضور: ${records.size} طالب."
            } else {
                "Attached attendance Excel report for ${session.courseName} on ${session.sessionDateKey}.\nTotal attendees: ${records.size}."
            }
            XlsxHelper.launchEmailWithAttachment(
                context = context,
                recipientEmail = doctorEmail,
                subject = subject,
                body = body,
                attachmentFile = file
            )
            _statusBanner.value = "تم حفظ ملف الحضور (${file.name}) وتجهيز الإرسال."
        }
    }

    fun submitQrAttendanceScan(context: Context, rawQrPayload: String) {
        viewModelScope.launch {
            val profile = userProfile.value ?: UserProfile(userId = currentUserId)
            val res = repository.submitQrAttendanceCheckIn(
                context = context,
                rawQrPayload = rawQrPayload,
                studentProfile = profile,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { rec -> "تم تسجيل حضورك بنجاح في ${rec.courseName} ✅" },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر تسجيل الحضور عبر الكود.") }
            )
        }
    }

    fun createLecture(
        title: String,
        courseName: String,
        courseId: String?,
        departmentId: String?,
        departmentName: String?,
        year: String?,
        section: String?,
        scheduledAtMillis: Long,
        durationMinutes: Int,
        goLiveNow: Boolean = false
    ) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) {
                _statusBanner.value = "Access denied: Staff privileges required."
                return@launch
            }
            if (!checkWriteQuota()) return@launch
            val profile = userProfile.value
            val res = repository.createLecture(
                title = title,
                courseName = courseName,
                courseId = courseId,
                doctorId = currentUserId,
                doctorName = profile?.displayName,
                departmentId = departmentId,
                departmentName = departmentName,
                year = year,
                section = section,
                scheduledAtMillis = scheduledAtMillis,
                durationMinutes = durationMinutes,
                goLiveNow = goLiveNow,
                governance = governance
            )
            _statusBanner.value = res.fold(
                onSuccess = { if (goLiveNow) "Live lecture is now LIVE!" else "Live lecture scheduled." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not create lecture.") }
            )
        }
    }

    fun updateLectureStatus(lecture: Lecture, newStatus: LectureStatus) {
        viewModelScope.launch {
            val role = _userRole.value
            val allowed = role == UserRole.SUPER_ADMIN ||
                role == UserRole.ADMIN ||
                (role == UserRole.DOCTOR && (lecture.doctorId == currentUserId ||
                    com.example.data.model.AcademicScopeFilter.canManageAcademicItem(
                        userProfile = userProfile.value,
                        userRole = role,
                        itemCourseId = lecture.courseId,
                        itemDeptId = lecture.departmentId,
                        itemYear = lecture.effectiveYear
                    )))
            if (!allowed) {
                _statusBanner.value = "Access denied: Cannot control this lecture."
                return@launch
            }
            val res = repository.updateLectureStatus(lecture, newStatus, governance)
            if (res.isSuccess && newStatus == LectureStatus.ENDED && _activeLiveLecture.value?.id == lecture.id) {
                _activeLiveLecture.value = null
            }
            _statusBanner.value = res.fold(
                onSuccess = {
                    when (newStatus) {
                        LectureStatus.LIVE -> "Lecture is now LIVE!"
                        LectureStatus.ENDED -> "Lecture ended."
                        LectureStatus.SCHEDULED -> "Lecture scheduled."
                    }
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not update lecture status.") }
            )
        }
    }

    fun joinLiveLecture(lecture: Lecture) {
        val role = _userRole.value
        if (role == UserRole.STUDENT && lecture.lectureStatus != LectureStatus.LIVE) {
            _statusBanner.value = "This lecture is not live yet."
            return
        }
        if (role == UserRole.STUDENT && !ArabicNormalizer.sectionsMatch(userProfile.value?.sectionName, lecture.effectiveSection)) {
            _statusBanner.value = "هذه الجلسة مخصصة لسكشن (${lecture.effectiveSection}) فقط ولا يمكنك دخول سكشن غير سكشنك."
            return
        }
        if (lecture.roomName.isBlank()) {
            _statusBanner.value = "Lecture room is unavailable."
            return
        }
        _activeLiveLecture.value = lecture
        viewModelScope.launch {
            repository.recordLectureAttendance(
                lecture = lecture,
                currentWatched = userProfile.value?.watchedLectureIds.orEmpty()
            )
        }
    }

    fun regenerateLectureRoom(lecture: Lecture) {
        viewModelScope.launch {
            val role = _userRole.value
            val allowed = role == UserRole.SUPER_ADMIN ||
                role == UserRole.ADMIN ||
                (role == UserRole.DOCTOR && (lecture.doctorId == currentUserId ||
                    com.example.data.model.AcademicScopeFilter.canManageAcademicItem(
                        userProfile = userProfile.value,
                        userRole = role,
                        itemCourseId = lecture.courseId,
                        itemDeptId = lecture.departmentId,
                        itemYear = lecture.effectiveYear
                    )))
            if (!allowed) {
                _statusBanner.value = "Access denied: Cannot restart this room."
                return@launch
            }
            val res = repository.regenerateLectureRoom(lecture, governance)
            _statusBanner.value = res.fold(
                onSuccess = { "Live room restarted cleanly." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not restart room.") }
            )
        }
    }

    fun leaveLiveLecture() {
        _activeLiveLecture.value = null
    }

    fun deleteLecture(lectureId: String) {
        viewModelScope.launch {
            if (_userRole.value == UserRole.STUDENT) return@launch
            val res = repository.deleteLecture(lectureId)
            if (res.isSuccess && _activeLiveLecture.value?.id == lectureId) {
                _activeLiveLecture.value = null
            }
            _statusBanner.value = res.fold(
                onSuccess = { "Lecture deleted." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not delete lecture.") }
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
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not publish instruction.") }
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
            val role = _userRole.value
            val profile = userProfile.value
            val targetDeptId: String?
            val targetDeptName: String
            val targetYear: String
            val targetSection: String
            val targetType: SectionMessageType
            val targetPinned: Boolean
            if (role == UserRole.STUDENT) {
                val studentYear = profile?.academicYear?.trim().orEmpty()
                val studentSection = profile?.sectionName?.trim().orEmpty()
                if (studentYear.isBlank() || studentSection.isBlank() || ArabicNormalizer.normalizeSectionKey(studentSection) == "ALL") {
                    _statusBanner.value = "يرجى استكمال تحديد الفرقة والسكشن أولاً لفتح شات السكشن."
                    return@launch
                }
                targetDeptId = profile?.departmentId
                targetDeptName = profile?.departmentName?.trim()?.ifBlank { "عام" } ?: "عام"
                targetYear = studentYear
                targetSection = studentSection
                targetType = SectionMessageType.MESSAGE
                targetPinned = false
            } else {
                targetDeptId = departmentId
                targetDeptName = departmentName
                targetYear = academicYear
                targetSection = sectionName
                targetType = messageType
                targetPinned = pinned
            }
            val res = repository.sendSectionMessage(
                departmentId = targetDeptId,
                departmentName = targetDeptName,
                academicYear = targetYear,
                sectionName = targetSection,
                senderRole = role,
                messageType = targetType,
                pinned = targetPinned,
                rawText = rawText,
                videoUrl = if (role == UserRole.STUDENT) null else videoUrl,
                governance = governance
            )
            res.onFailure { err ->
                _statusBanner.value = InputValidator.safeUserErrorMessage(err, "Could not post section message.")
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
        targetSection: String? = null,
        targetRoute: String? = null,
        targetEntityId: String? = null,
        courseId: String? = null,
        isUrgent: Boolean = false,
        urgentType: String? = null
    ) {
        viewModelScope.launch {
            val role = _userRole.value
            if (role == UserRole.STUDENT) return@launch
            if (role == UserRole.DOCTOR) {
                val allowed = AcademicScopeFilter.matchesDoctorScope(
                    userProfile = userProfile.value,
                    itemCourseId = courseId,
                    itemDeptId = targetDepartmentId,
                    itemYear = targetYear
                )
                if (!allowed) {
                    _statusBanner.value = "لا يمكنك إرسال تنبيه خارج نطاق القسم أو الفرقة أو المادة المسندة لك."
                    return@launch
                }
            }
            if (!checkWriteQuota()) return@launch
            val res = governance.sendNotification(
                title = title,
                body = body,
                category = category,
                targetUid = "ALL",
                targetDepartmentId = targetDepartmentId,
                targetDepartmentName = targetDepartmentName,
                targetYear = targetYear,
                targetSection = targetSection,
                targetRoute = targetRoute,
                targetEntityId = targetEntityId,
                courseId = courseId,
                isUrgent = isUrgent,
                urgentType = urgentType
            )
            _statusBanner.value = res.fold(
                onSuccess = {
                    if (isUrgent) "تم إرسال التنبيه العاجل للطلاب المستهدفين." else "Notification sent."
                },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Could not send notification.") }
            )
        }
    }

    fun togglePomodoroRun() {
        viewModelScope.launch {
            val cur = _pomodoroState.value
            val settings = systemSettings.value
            val focusMin = settings.pomodoroFocusMinutes.toInt().coerceIn(1, 180)
            val breakMin = settings.pomodoroBreakMinutes.toInt().coerceIn(1, 60)
            val prefs = runCatching { prefsRepository.preferencesFlow.first() }.getOrNull()
            val isAr = prefs?.language == AppLanguage.ARABIC

            if (cur.isRunning) {
                pomodoroTickerJob?.cancel()
                UniCoreNotificationManager.cancelPomodoroEndAlarm(appContext)
                val now = System.currentTimeMillis()
                val rem = if (cur.endAtMillis > now) {
                    ((cur.endAtMillis - now + 999L) / 1000L).toInt().coerceAtLeast(1)
                } else {
                    cur.remainingSeconds.coerceAtLeast(1)
                }
                val paused = cur.copy(
                    focusMinutes = focusMin,
                    breakMinutes = breakMin,
                    remainingSeconds = rem,
                    isRunning = false,
                    endAtMillis = 0L
                )
                _pomodoroState.value = paused
                prefsRepository.savePomodoroState(
                    focusMinutes = focusMin,
                    breakMinutes = breakMin,
                    remainingSeconds = rem,
                    isRunning = false,
                    isFocusPhase = paused.isFocusPhase,
                    endAtMillis = 0L,
                    sessionsCompleted = paused.sessionsCompleted
                )
            } else {
                val defaultRem = (if (cur.isFocusPhase) focusMin else breakMin) * 60
                val rem = cur.remainingSeconds.takeIf { it > 0 } ?: defaultRem
                val endAtMs = System.currentTimeMillis() + rem * 1000L
                val started = cur.copy(
                    focusMinutes = focusMin,
                    breakMinutes = breakMin,
                    remainingSeconds = rem,
                    isRunning = true,
                    endAtMillis = endAtMs
                )
                _pomodoroState.value = started
                prefsRepository.savePomodoroState(
                    focusMinutes = focusMin,
                    breakMinutes = breakMin,
                    remainingSeconds = rem,
                    isRunning = true,
                    isFocusPhase = started.isFocusPhase,
                    endAtMillis = endAtMs,
                    sessionsCompleted = started.sessionsCompleted
                )
                if (prefs?.systemNotificationsEnabled != false) {
                    val title = if (isAr) {
                        if (started.isFocusPhase) "انتهى وقت التركيز! 🎯" else "انتهت الاستراحة! ⚡"
                    } else {
                        if (started.isFocusPhase) "Focus Session Complete!" else "Break Complete!"
                    }
                    val body = if (isAr) {
                        if (started.isFocusPhase) "أحسنت! حان وقت الاستراحة القصيرة." else "عد إلى المذاكرة والتركيز الآن."
                    } else {
                        if (started.isFocusPhase) "Great focus! Time for a short break." else "Break finished — ready for the next focus session!"
                    }
                    UniCoreNotificationManager.schedulePomodoroEndAlarm(
                        context = appContext,
                        endAtMillis = endAtMs,
                        isFocusPhase = started.isFocusPhase,
                        title = title,
                        body = body
                    )
                }
                startPomodoroTicker()
            }
        }
    }

    fun resetPomodoro() {
        viewModelScope.launch {
            pomodoroTickerJob?.cancel()
            UniCoreNotificationManager.cancelPomodoroEndAlarm(appContext)
            val settings = systemSettings.value
            val focusMin = settings.pomodoroFocusMinutes.toInt().coerceIn(1, 180)
            val breakMin = settings.pomodoroBreakMinutes.toInt().coerceIn(1, 60)
            val cur = _pomodoroState.value
            val resetRem = (if (cur.isFocusPhase) focusMin else breakMin) * 60
            val next = cur.copy(
                focusMinutes = focusMin,
                breakMinutes = breakMin,
                remainingSeconds = resetRem,
                isRunning = false,
                endAtMillis = 0L
            )
            _pomodoroState.value = next
            prefsRepository.savePomodoroState(
                focusMinutes = focusMin,
                breakMinutes = breakMin,
                remainingSeconds = resetRem,
                isRunning = false,
                isFocusPhase = next.isFocusPhase,
                endAtMillis = 0L,
                sessionsCompleted = next.sessionsCompleted
            )
        }
    }

    fun switchPomodoroPhase(focusPhase: Boolean) {
        viewModelScope.launch {
            pomodoroTickerJob?.cancel()
            UniCoreNotificationManager.cancelPomodoroEndAlarm(appContext)
            val settings = systemSettings.value
            val focusMin = settings.pomodoroFocusMinutes.toInt().coerceIn(1, 180)
            val breakMin = settings.pomodoroBreakMinutes.toInt().coerceIn(1, 60)
            val resetRem = (if (focusPhase) focusMin else breakMin) * 60
            val cur = _pomodoroState.value
            val next = cur.copy(
                focusMinutes = focusMin,
                breakMinutes = breakMin,
                remainingSeconds = resetRem,
                isRunning = false,
                isFocusPhase = focusPhase,
                endAtMillis = 0L
            )
            _pomodoroState.value = next
            prefsRepository.savePomodoroState(
                focusMinutes = focusMin,
                breakMinutes = breakMin,
                remainingSeconds = resetRem,
                isRunning = false,
                isFocusPhase = focusPhase,
                endAtMillis = 0L,
                sessionsCompleted = next.sessionsCompleted
            )
        }
    }

    private fun startPomodoroTicker() {
        pomodoroTickerJob?.cancel()
        pomodoroTickerJob = viewModelScope.launch {
            while (true) {
                delay(500L)
                val cur = _pomodoroState.value
                if (!cur.isRunning || cur.endAtMillis <= 0L) break
                val now = System.currentTimeMillis()
                val remSec = ((cur.endAtMillis - now + 999L) / 1000L).toInt()
                if (remSec <= 0) {
                    val settings = systemSettings.value
                    val focusMin = settings.pomodoroFocusMinutes.toInt().coerceIn(1, 180)
                    val breakMin = settings.pomodoroBreakMinutes.toInt().coerceIn(1, 60)
                    val completedSessions = cur.sessionsCompleted + if (cur.isFocusPhase) 1 else 0
                    val nextIsFocus = !cur.isFocusPhase
                    val nextRem = (if (nextIsFocus) focusMin else breakMin) * 60
                    _pomodoroState.value = cur.copy(
                        focusMinutes = focusMin,
                        breakMinutes = breakMin,
                        remainingSeconds = nextRem,
                        isRunning = false,
                        isFocusPhase = nextIsFocus,
                        endAtMillis = 0L,
                        sessionsCompleted = completedSessions
                    )
                    UniCoreNotificationManager.cancelPomodoroEndAlarm(appContext)
                    prefsRepository.savePomodoroState(
                        focusMinutes = focusMin,
                        breakMinutes = breakMin,
                        remainingSeconds = nextRem,
                        isRunning = false,
                        isFocusPhase = nextIsFocus,
                        endAtMillis = 0L,
                        sessionsCompleted = completedSessions
                    )
                    val prefs = runCatching { prefsRepository.preferencesFlow.first() }.getOrNull()
                    notifyPomodoroFinished(wasFocusPhase = cur.isFocusPhase, prefs = prefs)
                    break
                } else if (remSec != cur.remainingSeconds) {
                    _pomodoroState.value = cur.copy(remainingSeconds = remSec)
                }
            }
        }
    }

    private fun notifyPomodoroFinished(
        wasFocusPhase: Boolean,
        prefs: com.example.data.preferences.UserPreferences?
    ) {
        val isAr = prefs?.language == AppLanguage.ARABIC
        val title = if (isAr) {
            if (wasFocusPhase) "انتهى وقت التركيز! 🎯" else "انتهت الاستراحة! ⚡"
        } else {
            if (wasFocusPhase) "Focus Session Complete!" else "Break Complete!"
        }
        val body = if (isAr) {
            if (wasFocusPhase) "أحسنت! حان وقت الاستراحة القصيرة." else "عد إلى المذاكرة والتركيز الآن."
        } else {
            if (wasFocusPhase) "Great focus! Time for a short break." else "Break finished — ready for the next focus session!"
        }
        _statusBanner.value = "$title $body"
        if (prefs?.notificationSoundEnabled != false) {
            UniCoreNotificationManager.playChimePreview(appContext)
        }
        if (prefs?.systemNotificationsEnabled != false) {
            UniCoreNotificationManager.showSystemNotification(
                context = appContext,
                notificationIdKey = "pomodoro_${System.currentTimeMillis() / 1000L}",
                title = title,
                body = body,
                soundEnabled = prefs?.notificationSoundEnabled != false,
                targetRoute = "CHALLENGES",
                targetEntityId = if (wasFocusPhase) "focus" else "break"
            )
        }
    }

    fun updateSystemSettings(
        dailyAiLimit: Long,
        dailyWriteLimit: Long,
        aiEnabled: Boolean,
        zeroCostLockActive: Boolean,
        tutorialVideoUrl: String? = null,
        tutorialVideoTitle: String? = null,
        scheduleImportUrl: String? = null,
        pomodoroFocusMinutes: Long = 25L,
        pomodoroBreakMinutes: Long = 5L,
        showAttendanceInProgress: Boolean = true,
        progressAttendanceWeight: Long = 25L,
        footerDevelopedBy: String? = null,
        footerPoweredBy: String? = null,
        footerDirectedBy: String? = null,
        creditsTypewriterEnabled: Boolean = true,
        creditsPlacements: List<String> = listOf("ALL"),
        jitsiDomain: String? = null,
        jitsiFallbackDomain: String? = null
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
                tutorialVideoTitle = tutorialVideoTitle,
                scheduleImportUrl = scheduleImportUrl,
                pomodoroFocusMinutes = pomodoroFocusMinutes,
                pomodoroBreakMinutes = pomodoroBreakMinutes,
                showAttendanceInProgress = showAttendanceInProgress,
                progressAttendanceWeight = progressAttendanceWeight,
                footerDevelopedBy = footerDevelopedBy,
                footerPoweredBy = footerPoweredBy,
                footerDirectedBy = footerDirectedBy,
                creditsTypewriterEnabled = creditsTypewriterEnabled,
                creditsPlacements = creditsPlacements,
                jitsiDomain = jitsiDomain,
                jitsiFallbackDomain = jitsiFallbackDomain
            )
            _statusBanner.value = result.fold(
                onSuccess = { "Settings saved." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "Failed to update settings.") }
            )
        }
    }

    fun updateStudentAppSettings(
        tutorialVideoUrl: String? = null,
        tutorialVideoTitle: String? = null,
        scheduleImportUrl: String? = null,
        pomodoroFocusMinutes: Long = 25L,
        pomodoroBreakMinutes: Long = 5L,
        showAttendanceInProgress: Boolean = true,
        progressAttendanceWeight: Long = 25L,
        footerDevelopedBy: String? = null,
        footerPoweredBy: String? = null,
        footerDirectedBy: String? = null,
        creditsTypewriterEnabled: Boolean = true,
        creditsPlacements: List<String> = listOf("ALL")
    ) {
        viewModelScope.launch {
            if (_userRole.value != UserRole.SUPER_ADMIN) {
                governance.logAuditEvent(
                    "UNAUTHORIZED_ADMIN_ATTEMPT",
                    AuditSeverity.CRITICAL,
                    "system_settings/global",
                    "Non-SuperAdmin attempted to update Student App settings."
                )
                _statusBanner.value = "صلاحية السوبر أدمن فقط لتعديل إعدادات النظام وتطبيق الطلاب."
                return@launch
            }
            val result = adminGateway.updateStudentAppSettings(
                actorRole = _userRole.value,
                tutorialVideoUrl = tutorialVideoUrl,
                tutorialVideoTitle = tutorialVideoTitle,
                scheduleImportUrl = scheduleImportUrl,
                pomodoroFocusMinutes = pomodoroFocusMinutes,
                pomodoroBreakMinutes = pomodoroBreakMinutes,
                showAttendanceInProgress = showAttendanceInProgress,
                progressAttendanceWeight = progressAttendanceWeight,
                footerDevelopedBy = footerDevelopedBy,
                footerPoweredBy = footerPoweredBy,
                footerDirectedBy = footerDirectedBy,
                creditsTypewriterEnabled = creditsTypewriterEnabled,
                creditsPlacements = creditsPlacements
            )
            _statusBanner.value = result.fold(
                onSuccess = { "تم حفظ ونشر إعدادات تطبيق الطلاب." },
                onFailure = { InputValidator.safeUserErrorMessage(it, "تعذر حفظ إعدادات تطبيق الطلاب.") }
            )
        }
    }

    fun toggleTestMode(enabled: Boolean) {
        if (_userRole.value != UserRole.SUPER_ADMIN) return
        FirestoreQuotaTracker.setTestModeEnabled(enabled)
    }

    fun resetSessionQuotaStats() {
        if (_userRole.value != UserRole.SUPER_ADMIN) return
        FirestoreQuotaTracker.resetCounters()
    }

    fun runSecurityDiagnostics(context: Context = appContext) {
        if (_userRole.value != UserRole.SUPER_ADMIN || _isProbingSecurity.value) return
        viewModelScope.launch {
            _isProbingSecurity.value = true
            try {
                _securityProbes.value = repository.runSuperAdminSecurityDiagnostics(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = InputValidator.safeUserErrorMessage(e, "Security diagnostics failed.")
            } finally {
                _isProbingSecurity.value = false
            }
        }
    }

    fun runJitsiAndQrDiagnostics() {
        if (_userRole.value != UserRole.SUPER_ADMIN || _isProbingJitsi.value) return
        viewModelScope.launch {
            _isProbingJitsi.value = true
            try {
                val cur = systemSettings.value
                _jitsiQrReport.value = repository.runJitsiAndQrDiagnostics(
                    configuredPrimary = cur.jitsiDomain,
                    configuredFallback = cur.jitsiFallbackDomain
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = InputValidator.safeUserErrorMessage(e, "Jitsi & QR diagnostics failed.")
            } finally {
                _isProbingJitsi.value = false
            }
        }
    }

    fun applyBestJitsiServer(primary: String, fallback: String) {
        if (_userRole.value != UserRole.SUPER_ADMIN) return
        val cur = systemSettings.value
        updateSystemSettings(
            dailyAiLimit = cur.dailyAiLimitPerUser,
            dailyWriteLimit = cur.dailyWriteLimitPerUser,
            aiEnabled = cur.aiEnabled,
            zeroCostLockActive = cur.zeroCostLockActive,
            tutorialVideoUrl = cur.tutorialVideoUrl,
            tutorialVideoTitle = cur.tutorialVideoTitle,
            scheduleImportUrl = cur.scheduleImportUrl,
            pomodoroFocusMinutes = cur.pomodoroFocusMinutes,
            pomodoroBreakMinutes = cur.pomodoroBreakMinutes,
            showAttendanceInProgress = cur.showAttendanceInProgress,
            progressAttendanceWeight = cur.progressAttendanceWeight,
            footerDevelopedBy = cur.footerDevelopedBy,
            footerPoweredBy = cur.footerPoweredBy,
            footerDirectedBy = cur.footerDirectedBy,
            creditsTypewriterEnabled = cur.creditsTypewriterEnabled,
            creditsPlacements = cur.creditsPlacements,
            jitsiDomain = primary,
            jitsiFallbackDomain = fallback
        )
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
        if (BuildConfig.DEBUG) Log.w(TAG, "Stream error on $label", firestoreError ?: error)
        return firestoreError
    }

    private companion object {
        const val TAG = "UniCoreVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
