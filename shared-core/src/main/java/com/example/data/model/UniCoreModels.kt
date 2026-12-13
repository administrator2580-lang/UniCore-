package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
    STUDENT,
    DOCTOR,
    ADMIN,
    SUPER_ADMIN;

    val canonicalKey: String
        get() = com.unicore.core.rbac.UniCoreRbac.canonicalKey(this)

    companion object {
        fun fromRaw(raw: String?): UserRole =
            com.unicore.core.rbac.UniCoreRbac.parseRole(raw)
    }
}

enum class MaterialType {
    FILE,
    NOTES,
    PDF_LINK,
    ONEDRIVE_LINK;

    companion object {
        fun fromRaw(raw: String?): MaterialType {
            return entries.firstOrNull { it.name == raw } ?: NOTES
        }
    }
}

enum class AuditSeverity {
    INFO,
    WARN,
    HIGH,
    CRITICAL;

    companion object {
        fun fromRaw(raw: String?): AuditSeverity {
            return entries.firstOrNull { it.name == raw } ?: INFO
        }
    }
}

enum class ScheduleItemType {
    LECTURE,
    SECTION,
    ASSIGNMENT,
    EXAM;

    companion object {
        fun fromRaw(raw: String?): ScheduleItemType {
            return entries.firstOrNull { it.name == raw } ?: LECTURE
        }
    }
}

enum class InstructionPriority {
    NORMAL,
    IMPORTANT,
    PINNED;

    companion object {
        fun fromRaw(raw: String?): InstructionPriority {
            return entries.firstOrNull { it.name == raw } ?: NORMAL
        }
    }
}

enum class SectionMessageType {
    NOTICE,
    MESSAGE;

    companion object {
        fun fromRaw(raw: String?): SectionMessageType {
            return entries.firstOrNull { it.name == raw } ?: MESSAGE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = UserRole.STUDENT.name,
    val aiCallsToday: Long = 0L,
    val writesToday: Long = 0L,
    val quotaDayKey: String = "",
    val accountDisabled: Boolean = false,
    val banUntilMillis: Long = 0L,
    val banReason: String = "",
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val sectionKey: String? = null,
    val studentCode: String? = null,
    val placementCompleted: Boolean = false,
    val favoriteCourseIds: List<String> = emptyList(),
    val completedAssignmentIds: List<String> = emptyList(),
    val watchedLectureIds: List<String> = emptyList(),
    val lastActiveAtMillis: Long = 0L,
    val assignedDepartmentIds: List<String> = emptyList(),
    val assignedYears: List<String> = emptyList(),
    val assignedCourseIds: List<String> = emptyList(),
    val classroomConnected: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemSettings(
    @DocumentId val id: String = "",
    val dailyAiLimitPerUser: Long = 20L,
    val dailyWriteLimitPerUser: Long = 100L,
    val maxFileUploadBytes: Long = 5_242_880L,
    val aiEnabled: Boolean = true,
    val zeroCostLockActive: Boolean = false,
    val tutorialVideoUrl: String? = null,
    val tutorialVideoTitle: String? = null,
    val pomodoroFocusMinutes: Long = 25L,
    val pomodoroBreakMinutes: Long = 5L,
    val footerDevelopedBy: String? = null,
    val footerPoweredBy: String? = null,
    val footerDirectedBy: String? = null,
    val creditsTypewriterEnabled: Boolean = true,
    val creditsPlacements: List<String> = listOf("ALL"),
    val scheduleImportUrl: String? = null,
    val showAttendanceInProgress: Boolean = true,
    val progressAttendanceWeight: Long = 25L,
    val jitsiDomain: String = "meet.jit.si",
    val jitsiFallbackDomain: String = "meet.ffmuc.net",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun showsCreditsAt(placement: String): Boolean {
        val target = placement.trim().uppercase()
        if (target.isBlank()) return false
        val normalized = creditsPlacements.map { it.trim().uppercase() }.filter { it.isNotBlank() }
        if (normalized.isEmpty()) return false
        if ("NONE" in normalized) return false
        return "ALL" in normalized || target in normalized
    }
}

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DoctorRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val grantedBy: String = "",
    val assignedDepartmentIds: List<String> = emptyList(),
    val assignedYears: List<String> = emptyList(),
    val assignedCourseIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Course(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val instructorId: String = "",
    val instructorName: String = "",
    val materialLink: String? = null,
    val materialType: String = MaterialType.NOTES.name,
    val hasAttachment: Boolean = false,
    val attachmentName: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentSizeBytes: Long = 0L,
    val chunkCount: Long = 0L,
    val attachmentSha256: String? = null,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val videoUrl: String? = null,
    val videoTitle: String? = null,
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DriveFolderLink(
    @DocumentId val id: String = "",
    val folderId: String = "",
    val title: String = "",
    val folderUrl: String = "",
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val addedBy: String = "",
    val addedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AcademicDepartment(
    @DocumentId val id: String = "",
    val name: String = "",
    val years: List<String> = emptyList(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AcademicSection(
    @DocumentId val id: String = "",
    val name: String = "",
    val sectionKey: String = "",
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val orderIndex: Long = 0L,
    val createdBy: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DriveSyncedFile(
    val fileId: String,
    val folderId: String,
    val folderTitle: String,
    val name: String,
    val isSubFolder: Boolean = false,
    val mimeHint: String = "application/octet-stream",
    val viewUrl: String,
    val downloadUrl: String,
    val subFolderPath: String = "",
    val rootFolderTitle: String = folderTitle
)

@Keep
@IgnoreExtraProperties
data class AssignmentItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val courseId: String? = null,
    val courseTitle: String? = null,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val dueAtMillis: Long = 0L,
    val maxPoints: Long = 100L,
    val attachmentName: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentBase64: String? = null,
    val classroomLink: String? = null,
    val videoUrl: String? = null,
    val sourceType: String = "APP",
    val ownerUid: String = "ALL",
    val published: Boolean = true,
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isOverdue(nowMillis: Long = System.currentTimeMillis()): Boolean =
        dueAtMillis > 0L && nowMillis > dueAtMillis

    fun isDueSoon(nowMillis: Long = System.currentTimeMillis()): Boolean =
        dueAtMillis > 0L && dueAtMillis >= nowMillis && (dueAtMillis - nowMillis) <= 24L * 60L * 60L * 1000L
}

@Keep
@IgnoreExtraProperties
data class AssignmentSubmission(
    @DocumentId val id: String = "",
    val assignmentId: String = "",
    val assignmentTitle: String = "",
    val userId: String = "",
    val studentName: String = "",
    val courseId: String? = null,
    val courseTitle: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val answerText: String = "",
    val attachmentBase64: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentName: String? = null,
    val maxPoints: Long = 100L,
    val score: Long? = null,
    val feedback: String? = null,
    val gradedBy: String? = null,
    val status: String = "SUBMITTED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduleItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val itemType: String = ScheduleItemType.LECTURE.name,
    val dayOfWeek: Long = 0L,
    val startTimeText: String = "",
    val endTimeText: String = "",
    val locationOrMode: String = "",
    val instructorName: String? = null,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val sectionKey: String? = null,
    val courseId: String? = null,
    val videoUrl: String? = null,
    val dueAtMillis: Long = 0L,
    val published: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class LectureStatus(val raw: String) {
    SCHEDULED("scheduled"),
    LIVE("live"),
    ENDED("ended");

    companion object {
        fun fromRaw(raw: String?): LectureStatus = when (raw?.trim()?.lowercase()) {
            "live" -> LIVE
            "ended" -> ENDED
            else -> SCHEDULED
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Lecture(
    @DocumentId val id: String = "",
    val title: String = "",
    val courseName: String = "",
    val courseId: String? = null,
    val doctorId: String = "",
    val doctorName: String = "",
    val year: String = "ALL",
    val academicYear: String? = null,
    val section: String = "ALL",
    val sectionName: String? = null,
    val sectionKey: String? = null,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val scheduledAt: Long = 0L,
    val durationMinutes: Long = 60L,
    val status: String = LectureStatus.SCHEDULED.raw,
    val roomName: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectiveYear: String
        get() = academicYear?.takeIf { it.isNotBlank() } ?: year
    val effectiveSection: String
        get() = sectionName?.takeIf { it.isNotBlank() } ?: section
    val lectureStatus: LectureStatus
        get() = LectureStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class LectureAttendance(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lectureId: String = "",
    val studentName: String = "",
    val courseId: String? = null,
    val courseName: String? = null,
    val doctorId: String? = null,
    val year: String? = null,
    val section: String? = null,
    val joinedAtMillis: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class StudentRosterEntry(
    @DocumentId val id: String = "",
    val studentCode: String = "",
    val studentName: String = "",
    val normalizedName: String = "",
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val claimedByUid: String? = null,
    val claimedAtMillis: Long = 0L,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceSession(
    @DocumentId val id: String = "",
    val courseId: String = "",
    val courseName: String = "",
    val lectureId: String? = null,
    val scheduleItemId: String? = null,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String = "ALL",
    val sectionName: String = "ALL",
    val sectionKey: String? = null,
    val sessionDateKey: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostEmail: String? = null,
    val status: String = "active",
    val activeToken: String = "",
    val previousToken: String? = null,
    val tokenSeq: Long = 1L,
    val tokenExpiresAtMillis: Long = 0L,
    val startedAtMillis: Long = 0L,
    val endedAtMillis: Long? = null,
    val attendanceCount: Long = 0L,
    val archiveReportName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val courseId: String = "",
    val courseName: String = "",
    val userId: String = "",
    val studentName: String = "",
    val studentCode: String = "",
    val departmentName: String? = null,
    val academicYear: String = "ALL",
    val sectionName: String = "ALL",
    val sectionKey: String? = null,
    val checkInMillis: Long = 0L,
    val status: String = "PRESENT",
    val scannedToken: String? = null,
    val deviceId: String? = null,
    val recordedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InstructionNotice(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val priority: String = InstructionPriority.NORMAL.name,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val published: Boolean = true,
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SectionMessage(
    @DocumentId val id: String = "",
    val departmentId: String? = null,
    val departmentName: String = "",
    val academicYear: String = "",
    val sectionName: String = "",
    val sectionKey: String? = null,
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = UserRole.STUDENT.name,
    val messageType: String = SectionMessageType.MESSAGE.name,
    @get:PropertyName("isPinned")
    @field:PropertyName("isPinned")
    val pinned: Boolean = false,
    val text: String = "",
    val videoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Quiz(
    @DocumentId val id: String = "",
    val courseId: String = "",
    val courseTitle: String? = null,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val archiveMonthKey: String? = null,
    val archiveMonthLabel: String? = null,
    val title: String = "",
    val durationMinutes: Long = 15L,
    val startAtMillis: Long = 0L,
    val endAtMillis: Long = 0L,
    val hasImage: Boolean = false,
    val imageName: String = "",
    val imageMimeType: String = "",
    val chunkCount: Long = 0L,
    val questionPrompts: List<String> = emptyList(),
    val optionBlocks: List<String> = emptyList(),
    val published: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizAnswerKey(
    @DocumentId val id: String = "",
    val quizId: String = "",
    val correctIndices: List<Long> = emptyList(),
    val passingScore: Long = 70L,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentName: String = "",
    val quizId: String = "",
    val quizTitle: String = "",
    val archiveMonthKey: String? = null,
    val archiveMonthLabel: String? = null,
    val selectedIndices: List<Long> = emptyList(),
    val status: String = "SUBMITTED",
    val score: Long = 0L,
    val graded: Boolean = false,
    val gradedBy: String? = null,
    val cancellationReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerifiedFileRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val originalName: String = "",
    val storedName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val sha256Hex: String = "",
    val status: String = "VERIFIED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorLabel: String = "",
    val action: String = "",
    val severity: String = AuditSeverity.INFO.name,
    val targetPath: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class InviteStatus {
    PENDING,
    CLAIMED;

    companion object {
        fun fromRaw(raw: String?): InviteStatus {
            return entries.firstOrNull { it.name == raw } ?: PENDING
        }
    }
}

enum class NotificationCategory {
    COURSE,
    QUIZ,
    GRADE,
    ROLE,
    SECURITY,
    ANNOUNCEMENT,
    ASSIGNMENT,
    LECTURE,
    CHALLENGE;

    companion object {
        fun fromRaw(raw: String?): NotificationCategory = when (raw?.trim()?.uppercase()) {
            "ZOOM", "LECTURE" -> LECTURE
            "CHALLENGE" -> CHALLENGE
            else -> entries.firstOrNull { it.name == raw?.trim()?.uppercase() } ?: ANNOUNCEMENT
        }
    }
}

@Keep
@IgnoreExtraProperties
data class RoleInvite(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayNameHint: String = "",
    val assignedRole: String = UserRole.STUDENT.name,
    val assignedDepartmentIds: List<String> = emptyList(),
    val assignedYears: List<String> = emptyList(),
    val assignedCourseIds: List<String> = emptyList(),
    val invitedBy: String = "",
    val invitedByLabel: String = "",
    val status: String = InviteStatus.PENDING.name,
    val claimedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UniNotification(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = NotificationCategory.ANNOUNCEMENT.name,
    val targetUid: String = "ALL",
    val targetDepartmentId: String? = null,
    val targetDepartmentName: String? = null,
    val targetYear: String? = null,
    val targetSection: String? = null,
    val targetSectionKey: String? = null,
    val courseId: String? = null,
    val targetRoute: String? = null,
    val targetEntityId: String? = null,
    val isUrgent: Boolean = false,
    val urgentType: String? = null,
    val senderUid: String = "",
    val senderName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class SupportChannel {
    STUDENT_TO_ADMIN,
    ADMIN_TO_SUPER;

    companion object {
        fun fromRaw(raw: String?): SupportChannel {
            return entries.firstOrNull { it.name == raw } ?: STUDENT_TO_ADMIN
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SupportMessage(
    @DocumentId val id: String = "",
    val channel: String = SupportChannel.STUDENT_TO_ADMIN.name,
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = UserRole.STUDENT.name,
    val subject: String = "",
    val body: String = "",
    val attachmentBase64: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentName: String? = null,
    val status: String = "OPEN",
    val replyText: String? = null,
    val replyAttachmentBase64: String? = null,
    val replyAttachmentMimeType: String? = null,
    val replyAttachmentName: String? = null,
    val repliedByUid: String? = null,
    val repliedByName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyChatMessage(
    @DocumentId val id: String = "",
    val roomId: String = "general",
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = UserRole.STUDENT.name,
    val text: String = "",
    val attachmentBase64: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

object AcademicScopeFilter {
    fun hasDoctorScope(userProfile: UserProfile?): Boolean {
        val profile = userProfile ?: return false
        return profile.assignedCourseIds.isNotEmpty() ||
            profile.assignedYears.isNotEmpty() ||
            profile.assignedDepartmentIds.isNotEmpty()
    }

    fun matchesDoctorScope(
        userProfile: UserProfile?,
        itemCourseId: String? = null,
        itemDeptId: String? = null,
        itemYear: String? = null
    ): Boolean {
        val profile = userProfile ?: return false
        if (!hasDoctorScope(profile)) return false
        val courseMatch = !itemCourseId.isNullOrBlank() && itemCourseId in profile.assignedCourseIds
        val yearMatch = !itemYear.isNullOrBlank() &&
            profile.assignedYears.any { it.equals(itemYear, ignoreCase = true) }
        val deptMatch = !itemDeptId.isNullOrBlank() && itemDeptId in profile.assignedDepartmentIds
        return courseMatch || yearMatch || deptMatch
    }

    fun canManageAcademicItem(
        userProfile: UserProfile?,
        userRole: UserRole,
        itemCourseId: String? = null,
        itemDeptId: String? = null,
        itemYear: String? = null
    ): Boolean = when (userRole) {
        UserRole.ADMIN, UserRole.SUPER_ADMIN -> true
        UserRole.DOCTOR -> matchesDoctorScope(
            userProfile = userProfile,
            itemCourseId = itemCourseId,
            itemDeptId = itemDeptId,
            itemYear = itemYear
        )
        UserRole.STUDENT -> false
    }

    fun matchesStudentScope(
        userProfile: UserProfile?,
        userRole: UserRole,
        itemDeptId: String?,
        itemDeptName: String?,
        itemYear: String?,
        itemSection: String?,
        itemCourseId: String? = null
    ): Boolean {
        if (userRole == UserRole.ADMIN || userRole == UserRole.SUPER_ADMIN) return true
        if (userRole == UserRole.DOCTOR) {
            if (!hasDoctorScope(userProfile)) return false
            if (itemYear.equals("ALL", ignoreCase = true) && itemDeptId.isNullOrBlank() && itemCourseId.isNullOrBlank()) {
                return true
            }
            return matchesDoctorScope(
                userProfile = userProfile,
                itemCourseId = itemCourseId,
                itemDeptId = itemDeptId,
                itemYear = itemYear
            )
        }
        val profile = userProfile ?: return true
        if (!profile.placementCompleted) return true

        val deptMatches = when {
            itemDeptId.isNullOrBlank() && itemDeptName.isNullOrBlank() -> true
            itemDeptId.equals("ALL", ignoreCase = true) || itemDeptName.equals("ALL", ignoreCase = true) -> true
            profile.departmentId.isNullOrBlank() && profile.departmentName.isNullOrBlank() -> true
            else -> (!profile.departmentId.isNullOrBlank() && profile.departmentId == itemDeptId) ||
                (!profile.departmentName.isNullOrBlank() &&
                    com.example.util.ArabicNormalizer.departmentsMatch(profile.departmentName, itemDeptName))
        }
        val yearMatches = when {
            itemYear.isNullOrBlank() -> true
            itemYear.equals("ALL", ignoreCase = true) -> true
            profile.academicYear.isNullOrBlank() -> true
            else -> com.example.util.ArabicNormalizer.yearsMatch(profile.academicYear, itemYear)
        }
        val sectionMatches = when {
            itemSection.isNullOrBlank() -> true
            com.example.util.ArabicNormalizer.normalizeSectionKey(itemSection) == "ALL" -> true
            profile.sectionName.isNullOrBlank() -> false
            else -> com.example.util.ArabicNormalizer.sectionsMatch(profile.sectionName, itemSection)
        }
        return deptMatches && yearMatches && sectionMatches
    }
}

object NotificationScopeFilter {
    fun matches(
        notification: UniNotification,
        currentUserId: String,
        userProfile: UserProfile?,
        userRole: UserRole
    ): Boolean {
        if (userRole != UserRole.STUDENT) return true
        if (notification.targetUid == currentUserId) return true
        if (notification.targetUid != "ALL") return false
        val effectiveSection = notification.targetSection?.takeIf { it.isNotBlank() }
            ?: notification.targetSectionKey?.takeIf { it.isNotBlank() }
        return AcademicScopeFilter.matchesStudentScope(
            userProfile = userProfile,
            userRole = userRole,
            itemDeptId = notification.targetDepartmentId,
            itemDeptName = notification.targetDepartmentName,
            itemYear = notification.targetYear,
            itemSection = effectiveSection,
            itemCourseId = notification.courseId
        )
    }
}

fun formatAssignmentCountdown(
    dueAtMillis: Long,
    nowMillis: Long,
    isArabic: Boolean
): String {
    if (dueAtMillis <= 0L) return if (isArabic) "بدون موعد محدد" else "No fixed deadline"
    val diff = dueAtMillis - nowMillis
    val absSec = kotlin.math.abs(diff) / 1000L
    val days = absSec / 86400L
    val hours = (absSec % 86400L) / 3600L
    val minutes = (absSec % 3600L) / 60L

    val durationText = when {
        days > 0L -> if (isArabic) "${days} ي • ${hours} س • ${minutes} د" else "${days}d ${hours}h ${minutes}m"
        hours > 0L -> if (isArabic) "${hours} س • ${minutes} د" else "${hours}h ${minutes}m"
        minutes > 0L -> if (isArabic) "${minutes} د" else "${minutes}m"
        else -> if (isArabic) "أقل من دقيقة" else "< 1m"
    }
    return if (diff >= 0L) {
        if (isArabic) "متبقي $durationText" else "$durationText left"
    } else {
        if (isArabic) "متأخر منذ $durationText" else "Overdue by $durationText"
    }
}

fun archiveMonthPair(epochMillis: Long = System.currentTimeMillis(), isArabic: Boolean = false): Pair<String, String> {
    val safeMs = if (epochMillis > 0L) epochMillis else System.currentTimeMillis()
    val key = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date(safeMs))
    val locale = if (isArabic) java.util.Locale("ar") else java.util.Locale.ENGLISH
    val label = java.text.SimpleDateFormat("LLLL yyyy", locale).format(java.util.Date(safeMs))
    return key to label
}

@Keep
@IgnoreExtraProperties
data class ChallengeQuestion(
    @DocumentId val id: String = "",
    val courseId: String = "",
    val courseTitle: String = "",
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String = "ALL",
    val sectionName: String? = null,
    val sectionKey: String? = null,
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctIdx: Int = 0,
    val explanation: String = "",
    val sourceType: String = "MANUAL",
    val published: Boolean = true,
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = UserRole.STUDENT.name,
    val departmentId: String? = null,
    val departmentName: String? = null,
    val academicYear: String? = null,
    val sectionName: String? = null,
    val sectionKey: String? = null,
    val totalXp: Int = 0,
    val streakCount: Int = 0,
    val roundsCompleted: Int = 0,
    val lastRoundId: Long = -1L,
    val updatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TimetableSlot(
    val academicYear: String = "الفرقة الأولى",
    val departmentName: String = "طاقة متجددة",
    val sectionScope: String = "ALL",
    val sectionKey: String = "ALL",
    val dayOfWeek: Int = 0,
    val dayName: String = "Saturday",
    val slotType: String = ScheduleItemType.LECTURE.name,
    val subject: String = "",
    val instructorName: String = "",
    val roomOrLab: String = "",
    val startTimeText: String = "",
    val endTimeText: String = "",
    val orderIndex: Int = 0
)

@Keep
@IgnoreExtraProperties
data class ScheduleTimetable(
    @DocumentId val id: String = "",
    val title: String = "",
    val universitySubtitle: String = "",
    val departmentId: String? = null,
    val departmentName: String = "",
    val academicYear: String = "",
    val academicSeason: String = "",
    val sectionScope: String = "ALL",
    val sectionKey: String = "ALL",
    val allowedScopeKeys: List<String> = emptyList(),
    val entries: List<TimetableSlot> = emptyList(),
    val totalPeriods: Int = 0,
    val version: Long = 1L,
    val published: Boolean = true,
    val createdBy: String = "",
    val updatedBy: String = "",
    val updatedByName: String = "",
    val isBundledFallback: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object RenewableEnergyTimetablePreset {
    const val DEFAULT_TIMETABLE_ID = "re_year1_2026_2027"
    const val DEPARTMENT_NAME = "طاقة متجددة"
    const val ACADEMIC_YEAR = "الفرقة الأولى"
    const val ACADEMIC_SEASON = "2026–2027"
    const val SECTION_SCOPE = "Sec 1 – Sec 8"
    const val TITLE = "الجدول الدراسي للفرقة الأولى (1st Year) — قسم الطاقة المتجددة (2026–2027)"
    const val UNIVERSITY_SUBTITLE = "جامعة القاهرة الجديدة التكنولوجية — كلية تكنولوجيا الصناعة والطاقة (Sec 1 – Sec 8)"

    val OFFICIAL_ENTRIES: List<TimetableSlot> = listOf(
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 0,
            dayName = "Saturday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "Renewable Energy",
            instructorName = "Eng. Asmaa Hamada / Eng. Sara Naiem",
            roomOrLab = "RE Lab / Lab A208",
            orderIndex = 0
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 0,
            dayName = "Saturday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "PUM",
            instructorName = "Eng. Marwa A. Ali / Eng. Asmaa",
            roomOrLab = "A 305 / Lab A 304 / Lab A 301",
            orderIndex = 1
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 0,
            dayName = "Saturday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "CAD",
            instructorName = "Eng. Sara Hellal",
            roomOrLab = "Lab A 208",
            orderIndex = 2
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "محاضرة عامة / السكاشن",
            sectionKey = "ALL",
            dayOfWeek = 1,
            dayName = "Sunday",
            slotType = ScheduleItemType.LECTURE.name,
            subject = "Mathematics",
            instructorName = "Prof. Dr. Khaled Sharkawy / Eng. Doaa",
            roomOrLab = "C 208 / B 201 / B 403",
            orderIndex = 3
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "محاضرة عامة / السكاشن",
            sectionKey = "ALL",
            dayOfWeek = 1,
            dayName = "Sunday",
            slotType = ScheduleItemType.LECTURE.name,
            subject = "Electrical and Electronic Principles",
            instructorName = "Dr. Hazem",
            roomOrLab = "C 204",
            orderIndex = 4
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 1,
            dayName = "Sunday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "PUM / English / Renewable Energy",
            instructorName = "Eng. Asmaa / Ms. Rahma / Eng. Sara Naiem",
            roomOrLab = "Lab A 305 / C 208 / A 103",
            orderIndex = 5
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "محاضرة عامة / السكاشن",
            sectionKey = "ALL",
            dayOfWeek = 2,
            dayName = "Monday",
            slotType = ScheduleItemType.LECTURE.name,
            subject = "English",
            instructorName = "Dr. Eman Magdy / Ms. Donia",
            roomOrLab = "A 103 / A 101",
            orderIndex = 6
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 2,
            dayName = "Monday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "CAD / Mathematics",
            instructorName = "Eng. Mohamed Reda / Eng. Maha / Eng. Doaa",
            roomOrLab = "Lab A 208 / Lab A 305 / B 303",
            orderIndex = 7
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "محاضرة عامة / السكاشن",
            sectionKey = "ALL",
            dayOfWeek = 3,
            dayName = "Tuesday",
            slotType = ScheduleItemType.LECTURE.name,
            subject = "Renewable Energy",
            instructorName = "Dr. Shady",
            roomOrLab = "C 208",
            orderIndex = 8
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 3,
            dayName = "Tuesday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "EEP-T Lab / English",
            instructorName = "Eng. Ahmed / Ms. Donia",
            roomOrLab = "A 205 / B 404",
            orderIndex = 9
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "محاضرة عامة / السكاشن",
            sectionKey = "ALL",
            dayOfWeek = 4,
            dayName = "Wednesday",
            slotType = ScheduleItemType.LECTURE.name,
            subject = "PUM",
            instructorName = "Prof. Dr. Tamer Abouelnaga",
            roomOrLab = "C 204",
            orderIndex = 10
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 4,
            dayName = "Wednesday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "EEP-T Lab / English / Mathematics",
            instructorName = "Eng. Aliaa / Ms. Rahma / Eng. Morsy",
            roomOrLab = "B 302 / B 303 / B 302",
            orderIndex = 11
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "محاضرة عامة / السكاشن",
            sectionKey = "ALL",
            dayOfWeek = 5,
            dayName = "Thursday",
            slotType = ScheduleItemType.LECTURE.name,
            subject = "CAD for Engineering",
            instructorName = "Dr. Shady",
            roomOrLab = "A 104",
            orderIndex = 12
        ),
        TimetableSlot(
            academicYear = ACADEMIC_YEAR,
            departmentName = DEPARTMENT_NAME,
            sectionScope = "Sec 1 – Sec 8",
            sectionKey = "sec_1_8",
            dayOfWeek = 5,
            dayName = "Thursday",
            slotType = ScheduleItemType.SECTION.name,
            subject = "EEP-T Lab / Renewable Energy / Mathematics",
            instructorName = "Eng. Sara Naiem / Eng. Seif / Eng. Morsy",
            roomOrLab = "A 205 / A 102 / A 309",
            orderIndex = 13
        )
    )

    fun buildDefaultTimetable(): ScheduleTimetable = ScheduleTimetable(
        id = DEFAULT_TIMETABLE_ID,
        title = TITLE,
        universitySubtitle = UNIVERSITY_SUBTITLE,
        departmentName = DEPARTMENT_NAME,
        academicYear = ACADEMIC_YEAR,
        academicSeason = ACADEMIC_SEASON,
        sectionScope = SECTION_SCOPE,
        sectionKey = com.example.util.ArabicNormalizer.normalizeSectionKey(SECTION_SCOPE),
        allowedScopeKeys = com.example.util.ArabicNormalizer.expandSectionScopeKeys(ACADEMIC_YEAR, SECTION_SCOPE),
        entries = OFFICIAL_ENTRIES,
        totalPeriods = OFFICIAL_ENTRIES.size,
        version = 1L,
        published = true,
        updatedByName = "Official 2026-2027 Timetable",
        isBundledFallback = true
    )
}
