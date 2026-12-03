package com.example

import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.Course
import com.example.data.model.FunTriviaEngine
import com.example.data.model.InstructionPriority
import com.example.data.model.NotificationScopeFilter
import com.example.data.model.ScheduleItemType
import com.example.data.model.SectionMessageType
import com.example.data.model.StudentProgressCalculator
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.archiveMonthPair
import com.example.security.InputValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniCoreUpgradeLogicTest {

    @Test
    fun userRole_fromRaw_normalizesLowercaseAndHyphenatedSuperAdmin() {
        assertEquals(UserRole.SUPER_ADMIN, UserRole.fromRaw("super_admin"))
        assertEquals(UserRole.SUPER_ADMIN, UserRole.fromRaw("SUPER-ADMIN"))
        assertEquals(UserRole.SUPER_ADMIN, UserRole.fromRaw("superadmin"))
        assertEquals(UserRole.ADMIN, UserRole.fromRaw("admin"))
        assertEquals(UserRole.STUDENT, UserRole.fromRaw("student"))
        assertEquals(UserRole.STUDENT, UserRole.fromRaw(null))
    }

    @Test
    fun academicScopeFilter_isolatesDepartmentsYearsAndSectionsWhileAllowingGlobals() {
        val studentProfile = UserProfile(
            userId = "stu1",
            displayName = "Ahmed",
            role = "STUDENT",
            departmentId = "dept_cs",
            departmentName = "علوم الحاسب",
            academicYear = "الفرقة الثانية",
            sectionName = "سكشن 3",
            placementCompleted = true
        )

        // Exact match passes
        assertTrue(
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = "dept_cs",
                itemDeptName = "علوم الحاسب",
                itemYear = "الفرقة الثانية",
                itemSection = "سكشن 3"
            )
        )

        // Global / unscoped item passes
        assertTrue(
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = "ALL",
                itemDeptName = null,
                itemYear = "ALL",
                itemSection = "ALL"
            )
        )

        // Same year, different section blocked
        assertFalse(
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = "dept_cs",
                itemDeptName = "علوم الحاسب",
                itemYear = "الفرقة الثانية",
                itemSection = "سكشن 1"
            )
        )

        // Different year blocked
        assertFalse(
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = "dept_cs",
                itemDeptName = "علوم الحاسب",
                itemYear = "الفرقة الثالثة",
                itemSection = null
            )
        )

        // Different department blocked
        assertFalse(
            AcademicScopeFilter.matchesStudentScope(
                userProfile = studentProfile,
                userRole = UserRole.STUDENT,
                itemDeptId = "dept_ee",
                itemDeptName = "كهرباء",
                itemYear = "الفرقة الثانية",
                itemSection = null
            )
        )

        // Admins bypass student filtering so they can manage everything
        val adminProfile = studentProfile.copy(role = "ADMIN")
        assertTrue(
            AcademicScopeFilter.matchesStudentScope(
                userProfile = adminProfile,
                userRole = UserRole.ADMIN,
                itemDeptId = "dept_ee",
                itemDeptName = "كهرباء",
                itemYear = "الفرقة الرابعة",
                itemSection = "سكشن 9"
            )
        )
    }

    @Test
    fun assignmentStatus_identifiesDoneDueSoonOverdueAndUpcoming() {
        val now = 1_700_000_000_000L
        val sixHours = 6L * 60L * 60L * 1000L
        val threeDays = 3L * 24L * 60L * 60L * 1000L

        val upcoming = AssignmentItem(id = "a1", dueAtMillis = now + threeDays)
        assertFalse(upcoming.isOverdue(now))
        assertFalse(upcoming.isDueSoon(now))

        val dueSoon = AssignmentItem(id = "a2", dueAtMillis = now + sixHours)
        assertFalse(dueSoon.isOverdue(now))
        assertTrue(dueSoon.isDueSoon(now))

        val overdue = AssignmentItem(id = "a3", dueAtMillis = now - 60_000L)
        assertTrue(overdue.isOverdue(now))
        assertFalse(overdue.isDueSoon(now))
    }

    @Test
    fun enumHelpers_safelyDeserializeCampusEnums() {
        assertEquals(ScheduleItemType.LECTURE, ScheduleItemType.fromRaw("LECTURE"))
        assertEquals(ScheduleItemType.SECTION, ScheduleItemType.fromRaw("SECTION"))
        assertEquals(ScheduleItemType.EXAM, ScheduleItemType.fromRaw("EXAM"))
        assertEquals(InstructionPriority.PINNED, InstructionPriority.fromRaw("PINNED"))
        assertEquals(SectionMessageType.NOTICE, SectionMessageType.fromRaw("NOTICE"))
    }

    @Test
    fun httpsUrlValidation_acceptsYoutubeAndJitsiLinksWhileBlockingUnsafeUrls() {
        assertTrue(InputValidator.validateOptionalHttpsUrl("https://youtu.be/dQw4w9WgXcQ") is InputValidator.ValidationResult.Valid)
        assertTrue(InputValidator.validateOptionalHttpsUrl("https://meet.jit.si/unicore_test_room") is InputValidator.ValidationResult.Valid)
        assertTrue(InputValidator.validateOptionalHttpsUrl("http://meet.jit.si/unicore_test_room") is InputValidator.ValidationResult.Invalid)
        assertTrue(InputValidator.validateOptionalHttpsUrl("javascript:alert(1)") is InputValidator.ValidationResult.Invalid)
    }

    @Test
    fun funTriviaShuffleOptions_preservesCorrectAnswerAcrossSeeds() {
        val sample = FunTriviaEngine.BANK.first()
        val expectedEn = sample.optionsEn[sample.correctIdx]
        val expectedAr = sample.optionsAr[sample.correctIdx]

        val seenIndices = mutableSetOf<Int>()
        for (seed in 1L..25L) {
            val shuffled = FunTriviaEngine.shuffleOptions(sample, seed)
            assertEquals(expectedEn, shuffled.optionsEn[shuffled.correctIdx])
            assertEquals(expectedAr, shuffled.optionsAr[shuffled.correctIdx])
            assertEquals(sample.optionsEn.toSet(), shuffled.optionsEn.toSet())
            seenIndices.add(shuffled.correctIdx)
        }
        assertTrue(seenIndices.size > 1)
    }

    @Test
    fun archiveMonthPair_formatsDeterministicMonthKeyAndLabel() {
        val sampleEpoch = 1_735_689_600_000L // 2025-01-01T00:00:00Z
        val (keyEn, labelEn) = archiveMonthPair(sampleEpoch, isArabic = false)
        assertTrue(keyEn.matches(Regex("\\d{4}-\\d{2}")))
        assertTrue(labelEn.isNotBlank())
    }

    @Test
    fun matchesDoctorStudent_scopesByAssignedCourseYearAndDepartment() {
        val doctor = UserProfile(
            userId = "doc1",
            role = "DOCTOR",
            assignedDepartmentIds = listOf("dept_cs"),
            assignedYears = listOf("Year 2"),
            assignedCourseIds = listOf("course_algo")
        )
        val matchingYearStudent = UserProfile(
            userId = "stu_match",
            role = "STUDENT",
            departmentId = "dept_other",
            academicYear = "Year 2",
            placementCompleted = true
        )
        val nonMatchingStudent = UserProfile(
            userId = "stu_other",
            role = "STUDENT",
            departmentId = "dept_ee",
            academicYear = "Year 4",
            placementCompleted = true
        )
        val courses = listOf(
            Course(
                id = "course_algo",
                title = "Algorithms",
                departmentId = "dept_cs",
                academicYear = "Year 2"
            )
        )

        assertTrue(StudentProgressCalculator.matchesDoctorStudent(doctor, matchingYearStudent, courses))
        assertFalse(StudentProgressCalculator.matchesDoctorStudent(doctor, nonMatchingStudent, courses))
    }

    @Test
    fun notificationScopeFilter_enforcesTargetAudienceForStudents() {
        val student = UserProfile(
            userId = "stu1",
            role = "STUDENT",
            departmentId = "dept_cs",
            academicYear = "Year 2",
            sectionName = "A",
            placementCompleted = true
        )
        val matchingBroadcast = UniNotification(
            id = "n1",
            targetUid = "ALL",
            targetDepartmentId = "dept_cs",
            targetYear = "Year 2",
            targetSection = "A",
            targetRoute = "LIVE_LECTURES"
        )
        val wrongSectionBroadcast = matchingBroadcast.copy(id = "n2", targetSection = "B")
        val directToStudent = UniNotification(
            id = "n3",
            targetUid = "stu1",
            targetRoute = "ASSIGNMENTS"
        )

        assertTrue(NotificationScopeFilter.matches(matchingBroadcast, "stu1", student, UserRole.STUDENT))
        assertFalse(NotificationScopeFilter.matches(wrongSectionBroadcast, "stu1", student, UserRole.STUDENT))
        assertTrue(NotificationScopeFilter.matches(directToStudent, "stu1", student, UserRole.STUDENT))
    }
}
