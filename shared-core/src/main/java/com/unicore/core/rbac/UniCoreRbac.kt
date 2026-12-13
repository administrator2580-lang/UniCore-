package com.unicore.core.rbac

import com.example.data.model.UserRole

/**
 * Target application surface resolved after authentication.
 * - [STUDENT_INSTRUCTOR_APP]: Student + TA/Instructor experience (Courses, Schedule, Attendance, Quizzes, Challenges/XP, Chat, AI Tutor).
 * - [ADMIN_GOVERNANCE_APP]: Admin + Super Admin management experience (Roster, Schedules Publisher, Academic Sections, Roles, Student App Settings, Audit Logs).
 */
enum class AppTarget {
    STUDENT_INSTRUCTOR_APP,
    ADMIN_GOVERNANCE_APP
}

/**
 * Authoritative capability flags derived from [UserRole] and enforced server-side in firestore.rules.
 */
data class RbacCapabilities(
    val role: UserRole,
    val canonicalRoleKey: String,
    val targetApp: AppTarget,
    val canAccessStudentApp: Boolean,
    val canAccessAdminApp: Boolean,
    val canManageAcademicContent: Boolean,
    val canHostLiveLecture: Boolean,
    val canHostQrAttendance: Boolean,
    val canManageTimetable: Boolean,
    val canDeleteTimetable: Boolean,
    val canManageRoster: Boolean,
    val canClearAllRoster: Boolean,
    val canManageSections: Boolean,
    val canManageRolesAndInvites: Boolean,
    val canBanStudents: Boolean,
    val canEditStudentAppSettings: Boolean,
    val canEditQuotaAndSecuritySettings: Boolean,
    val canViewAuditLogs: Boolean,
    val canRunSecurityDiagnostics: Boolean,
    val canModifyXpOrStreakDirectly: Boolean = false
)

/**
 * Shared RBAC + Firestore collection/field contract mirrored 1:1 by `firestore.rules`.
 */
object UniCoreRbac {
    const val ROLE_STUDENT = "student"
    const val ROLE_TA = "ta"
    const val ROLE_INSTRUCTOR = "instructor"
    const val ROLE_DOCTOR = "doctor"
    const val ROLE_ADMIN = "admin"
    const val ROLE_SUPER_ADMIN = "super_admin"

    object Collections {
        const val USERS = "users"
        const val ADMINS = "admins"
        const val SUPER_ADMINS = "super_admins"
        const val DOCTORS = "doctors"
        const val ROLE_INVITES = "role_invites"
        const val ACADEMIC_DEPARTMENTS = "academic_departments"
        const val ACADEMIC_SECTIONS = "academic_sections"
        const val STUDENT_ROSTER = "student_roster"
        const val COURSES = "courses"
        const val SCHEDULE_ITEMS = "schedule_items"
        const val SCHEDULE_TIMETABLES = "schedule_timetables"
        const val LECTURES = "lectures"
        const val ATTENDANCE_SESSIONS = "attendance_sessions"
        const val ATTENDANCE_RECORDS = "attendance_records"
        const val ASSIGNMENTS = "assignments"
        const val QUIZZES = "quizzes"
        const val QUIZ_ATTEMPTS = "quiz_attempts"
        const val CHALLENGE_QUESTIONS = "challenge_questions"
        const val LEADERBOARD_ENTRIES = "leaderboard_entries"
        const val INSTRUCTIONS = "instructions"
        const val NOTIFICATIONS = "notifications"
        const val SUPPORT_MESSAGES = "support_messages"
        const val SYSTEM_SETTINGS = "system_settings"
        const val AUDIT_LOGS = "audit_logs"
    }

    object Fields {
        const val ROLE = "role"
        const val SECTION = "section"
        const val SECTION_NAME = "sectionName"
        const val SECTION_KEY = "sectionKey"
        const val STUDENT_CODE = "studentCode"
        const val TOTAL_XP = "totalXp"
        const val STREAK_COUNT = "streakCount"
        const val XP_LEGACY = "xp"
        const val STREAK_LEGACY = "streak"
        const val ACADEMIC_YEAR = "academicYear"
    }

    val ALL_INSTRUCTOR_ALIASES = setOf(ROLE_TA, ROLE_INSTRUCTOR, ROLE_DOCTOR, "TA", "INSTRUCTOR", "DOCTOR")

    fun parseRole(raw: String?): UserRole {
        val normalized = raw?.trim()?.lowercase()?.replace('-', '_') ?: return UserRole.STUDENT
        return when (normalized) {
            ROLE_SUPER_ADMIN, "superadmin" -> UserRole.SUPER_ADMIN
            ROLE_ADMIN -> UserRole.ADMIN
            ROLE_TA, ROLE_INSTRUCTOR, ROLE_DOCTOR, "teaching_assistant" -> UserRole.DOCTOR
            else -> UserRole.STUDENT
        }
    }

    fun canonicalKey(role: UserRole): String = when (role) {
        UserRole.STUDENT -> ROLE_STUDENT
        UserRole.DOCTOR -> ROLE_TA
        UserRole.ADMIN -> ROLE_ADMIN
        UserRole.SUPER_ADMIN -> ROLE_SUPER_ADMIN
    }

    fun targetAppFor(role: UserRole): AppTarget = when (role) {
        UserRole.ADMIN, UserRole.SUPER_ADMIN -> AppTarget.ADMIN_GOVERNANCE_APP
        UserRole.STUDENT, UserRole.DOCTOR -> AppTarget.STUDENT_INSTRUCTOR_APP
    }

    fun capabilitiesFor(role: UserRole): RbacCapabilities = when (role) {
        UserRole.STUDENT -> RbacCapabilities(
            role = UserRole.STUDENT,
            canonicalRoleKey = ROLE_STUDENT,
            targetApp = AppTarget.STUDENT_INSTRUCTOR_APP,
            canAccessStudentApp = true,
            canAccessAdminApp = false,
            canManageAcademicContent = false,
            canHostLiveLecture = false,
            canHostQrAttendance = false,
            canManageTimetable = false,
            canDeleteTimetable = false,
            canManageRoster = false,
            canClearAllRoster = false,
            canManageSections = false,
            canManageRolesAndInvites = false,
            canBanStudents = false,
            canEditStudentAppSettings = false,
            canEditQuotaAndSecuritySettings = false,
            canViewAuditLogs = false,
            canRunSecurityDiagnostics = false,
            canModifyXpOrStreakDirectly = false
        )

        UserRole.DOCTOR -> RbacCapabilities(
            role = UserRole.DOCTOR,
            canonicalRoleKey = ROLE_TA,
            targetApp = AppTarget.STUDENT_INSTRUCTOR_APP,
            canAccessStudentApp = true,
            canAccessAdminApp = false,
            canManageAcademicContent = true,
            canHostLiveLecture = true,
            canHostQrAttendance = true,
            canManageTimetable = false,
            canDeleteTimetable = false,
            canManageRoster = false,
            canClearAllRoster = false,
            canManageSections = false,
            canManageRolesAndInvites = false,
            canBanStudents = false,
            canEditStudentAppSettings = false,
            canEditQuotaAndSecuritySettings = false,
            canViewAuditLogs = false,
            canRunSecurityDiagnostics = false,
            canModifyXpOrStreakDirectly = false
        )

        UserRole.ADMIN -> RbacCapabilities(
            role = UserRole.ADMIN,
            canonicalRoleKey = ROLE_ADMIN,
            targetApp = AppTarget.ADMIN_GOVERNANCE_APP,
            canAccessStudentApp = true,
            canAccessAdminApp = true,
            canManageAcademicContent = true,
            canHostLiveLecture = true,
            canHostQrAttendance = true,
            canManageTimetable = true,
            canDeleteTimetable = false,
            canManageRoster = true,
            canClearAllRoster = false,
            canManageSections = false,
            canManageRolesAndInvites = false,
            canBanStudents = true,
            canEditStudentAppSettings = false,
            canEditQuotaAndSecuritySettings = false,
            canViewAuditLogs = false,
            canRunSecurityDiagnostics = false,
            canModifyXpOrStreakDirectly = false
        )

        UserRole.SUPER_ADMIN -> RbacCapabilities(
            role = UserRole.SUPER_ADMIN,
            canonicalRoleKey = ROLE_SUPER_ADMIN,
            targetApp = AppTarget.ADMIN_GOVERNANCE_APP,
            canAccessStudentApp = true,
            canAccessAdminApp = true,
            canManageAcademicContent = true,
            canHostLiveLecture = true,
            canHostQrAttendance = true,
            canManageTimetable = true,
            canDeleteTimetable = true,
            canManageRoster = true,
            canClearAllRoster = true,
            canManageSections = true,
            canManageRolesAndInvites = true,
            canBanStudents = true,
            canEditStudentAppSettings = true,
            canEditQuotaAndSecuritySettings = true,
            canViewAuditLogs = true,
            canRunSecurityDiagnostics = true,
            canModifyXpOrStreakDirectly = false
        )
    }
}
