package com.unicore.core.gateway

import android.content.Context
import com.example.data.cache.UniCoreCacheManager
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicSection
import com.example.data.model.AssignmentItem
import com.example.data.model.AttendanceSession
import com.example.data.model.AuditLog
import com.example.data.model.AuditSeverity
import com.example.data.model.ChallengeQuestion
import com.example.data.model.Course
import com.example.data.model.InstructionNotice
import com.example.data.model.LeaderboardEntry
import com.example.data.model.Lecture
import com.example.data.model.RoleInvite
import com.example.data.model.ScheduleItem
import com.example.data.model.ScheduleTimetable
import com.example.data.model.SectionMessage
import com.example.data.model.StudentRosterEntry
import com.example.data.model.SystemSettings
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.UniCoreGovernanceRepository
import com.example.data.repository.UniCoreRepository
import com.example.security.UserValidationException
import com.example.util.ImportedRosterRow
import com.unicore.core.rbac.RbacCapabilities
import com.unicore.core.rbac.UniCoreRbac
import kotlinx.coroutines.flow.Flow

/**
 * Role-scoped gateway for the **Student & TA/Instructor App** (`student`, `ta`, `instructor`, `doctor`).
 * Deliberately exposes only learning, TTL-cached schedule/content reads, QR attendance, challenges/XP,
 * and TA-scoped academic actions — zero Admin/SuperAdmin governance capabilities.
 */
class StudentAppGateway(
    private val repository: UniCoreRepository,
    private val governance: UniCoreGovernanceRepository
) {
    fun capabilities(role: UserRole): RbacCapabilities = UniCoreRbac.capabilitiesFor(role)

    fun observeSystemSettings(): Flow<SystemSettings> =
        governance.observeSystemSettings()

    fun observeDepartments(): Flow<List<AcademicDepartment>> =
        governance.observeDepartments()

    fun observeAcademicSections(): Flow<List<AcademicSection>> =
        governance.observeAcademicSections()

    suspend fun loadScheduleTimetables(
        context: Context,
        userRole: UserRole,
        userProfile: UserProfile?,
        forceServer: Boolean = false
    ): Result<UniCoreRepository.TimetableLoadResult> =
        repository.fetchScheduleTimetables(
            context = context,
            isStaff = userRole != UserRole.STUDENT,
            studentProfile = userProfile,
            forceServer = forceServer
        )

    fun observeCourses(isStaff: Boolean, studentYear: String): Flow<List<Course>> =
        repository.observeCourses(isStaff, studentYear)

    fun observeScheduleItems(isStaff: Boolean, studentYear: String): Flow<List<ScheduleItem>> =
        repository.observeScheduleItems(isStaff, studentYear)

    fun observeLectures(isStaff: Boolean, studentYear: String): Flow<List<Lecture>> =
        repository.observeLectures(isStaff, studentYear)

    fun observeAttendanceSessions(isStaff: Boolean, studentYear: String): Flow<List<AttendanceSession>> =
        repository.observeAttendanceSessions(isStaff, studentYear)

    fun observeAssignments(isStaff: Boolean, studentYear: String): Flow<List<AssignmentItem>> =
        repository.observeAssignments(isStaff, studentYear)

    fun observeInstructions(isStaff: Boolean, studentYear: String): Flow<List<InstructionNotice>> =
        repository.observeInstructions(isStaff, studentYear)

    fun observeChallengeQuestions(isStaff: Boolean, studentYear: String): Flow<List<ChallengeQuestion>> =
        repository.observeChallengeQuestions(isStaff, studentYear)

    fun observeLeaderboard(isStaff: Boolean = false, studentYear: String = ""): Flow<List<LeaderboardEntry>> =
        repository.observeLeaderboardEntries(isStaff, studentYear)

    fun observeSectionMessages(
        isStaff: Boolean,
        studentYear: String,
        studentSection: String = "",
        studentSectionKey: String = ""
    ): Flow<List<SectionMessage>> =
        repository.observeSectionMessages(isStaff, studentYear, studentSection, studentSectionKey)

    fun invalidateTimetableCache(context: Context) {
        UniCoreCacheManager.invalidateTimetableSnapshots(context)
    }
}

/**
 * Role-scoped gateway for the **Admin & Super Admin App** (`admin`, `super_admin`).
 * Runs atop the exact same Shared Core repositories & Firestore contract, enforcing RBAC capability
 * boundaries before invoking governance mutations. Can be extracted as-is into a standalone `:admin-app` module.
 */
class AdminAppGateway(
    private val repository: UniCoreRepository,
    private val governance: UniCoreGovernanceRepository
) {
    fun capabilities(role: UserRole): RbacCapabilities = UniCoreRbac.capabilitiesFor(role)

    private fun requireCap(role: UserRole, allowed: (RbacCapabilities) -> Boolean, message: String) {
        if (!allowed(UniCoreRbac.capabilitiesFor(role))) {
            throw UserValidationException(message)
        }
    }

    fun observeUsers(role: UserRole): Flow<List<UserProfile>> = governance.observeAllUsers()

    fun observeStudentRoster(): Flow<List<StudentRosterEntry>> = governance.observeStudentRoster()

    fun observeRoleInvites(): Flow<List<RoleInvite>> = governance.observeRoleInvites()

    fun observeAuditLogs(): Flow<List<AuditLog>> = governance.observeAuditLogs()

    suspend fun publishTimetable(
        context: Context,
        actorRole: UserRole,
        timetableId: String,
        title: String,
        universitySubtitle: String,
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        academicSeason: String,
        sectionScope: String,
        entries: List<TimetableSlot>,
        updatedByName: String,
        published: Boolean = true
    ): Result<ScheduleTimetable> {
        if (!UniCoreRbac.capabilitiesFor(actorRole).canManageTimetable) {
            governance.logAuditEvent(
                "UNAUTHORIZED_ADMIN_ATTEMPT",
                AuditSeverity.HIGH,
                "schedule_timetables/$timetableId",
                "Role ${UniCoreRbac.canonicalKey(actorRole)} attempted timetable publish."
            )
            return Result.failure(UserValidationException("Admin or Super Admin privilege required to publish timetables."))
        }
        return repository.publishScheduleTimetableAsSuperAdmin(
            context = context,
            timetableId = timetableId,
            title = title,
            universitySubtitle = universitySubtitle,
            departmentId = departmentId,
            departmentName = departmentName,
            academicYear = academicYear,
            academicSeason = academicSeason,
            sectionScope = sectionScope,
            entries = entries,
            updatedByName = updatedByName,
            published = published,
            governance = governance
        )
    }

    suspend fun deleteTimetable(
        context: Context,
        actorRole: UserRole,
        timetableId: String
    ): Result<Unit> {
        if (!UniCoreRbac.capabilitiesFor(actorRole).canDeleteTimetable) {
            return Result.failure(UserValidationException("Super Admin privilege required to delete saved timetables."))
        }
        return repository.deleteScheduleTimetableAsSuperAdmin(context, timetableId, governance)
    }

    suspend fun upsertRosterEntry(
        actorRole: UserRole,
        studentCode: String,
        studentName: String,
        departmentId: String?,
        departmentName: String?,
        academicYear: String?,
        sectionName: String?
    ): Result<Unit> {
        if (!UniCoreRbac.capabilitiesFor(actorRole).canManageRoster) {
            return Result.failure(UserValidationException("Admin or Super Admin privilege required to manage roster."))
        }
        return governance.upsertRosterEntry(
            rawStudentCode = studentCode,
            rawStudentName = studentName,
            departmentId = departmentId,
            departmentName = departmentName,
            academicYear = academicYear,
            sectionName = sectionName
        )
    }

    suspend fun importRosterRows(
        actorRole: UserRole,
        rows: List<ImportedRosterRow>,
        departments: List<AcademicDepartment>
    ): Result<Int> {
        if (!UniCoreRbac.capabilitiesFor(actorRole).canManageRoster) {
            return Result.failure(UserValidationException("Admin or Super Admin privilege required to import roster."))
        }
        return governance.bulkImportRoster(rows, departments)
    }

    suspend fun clearAllRoster(actorRole: UserRole): Result<Int> {
        if (!UniCoreRbac.capabilitiesFor(actorRole).canClearAllRoster) {
            return Result.failure(UserValidationException("Super Admin privilege required to clear entire roster."))
        }
        return governance.deleteAllRosterEntries()
    }

    suspend fun updateStudentAppSettings(
        actorRole: UserRole,
        tutorialVideoUrl: String?,
        tutorialVideoTitle: String?,
        scheduleImportUrl: String?,
        pomodoroFocusMinutes: Long,
        pomodoroBreakMinutes: Long,
        showAttendanceInProgress: Boolean,
        progressAttendanceWeight: Long,
        footerDevelopedBy: String?,
        footerPoweredBy: String?,
        footerDirectedBy: String?,
        creditsTypewriterEnabled: Boolean,
        creditsPlacements: List<String>
    ): Result<Unit> {
        if (actorRole != UserRole.SUPER_ADMIN || !UniCoreRbac.capabilitiesFor(actorRole).canEditStudentAppSettings) {
            governance.logAuditEvent(
                "UNAUTHORIZED_ADMIN_ATTEMPT",
                AuditSeverity.CRITICAL,
                "system_settings/global",
                "Role ${UniCoreRbac.canonicalKey(actorRole)} attempted to edit SuperAdmin-only system settings."
            )
            return Result.failure(UserValidationException("Super Admin privilege required to edit system and student app settings."))
        }
        return governance.updateStudentAppSettingsAsAdmin(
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
    }
}
