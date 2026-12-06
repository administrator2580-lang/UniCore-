package com.example

import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.ChallengeQuestion
import com.example.data.model.Course
import com.example.data.model.FunTriviaEngine
import com.example.data.model.InstructionPriority
import com.example.data.model.LeaderboardCalculator
import com.example.data.model.LeaderboardEntry
import com.example.data.model.LeaderboardScope
import com.example.data.model.NotificationScopeFilter
import com.example.data.model.ScheduleItemType
import com.example.data.model.SectionMessageType
import com.example.data.model.StudentProgressCalculator
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.archiveMonthPair
import com.example.data.cache.UniCoreCacheManager
import com.example.security.InputValidator
import com.example.util.ArabicNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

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

    @Test
    fun arabicNormalizer_unifiesArabicLettersDigitsAndStudentCodes() {
        assertEquals(
            "احمد محمد علي سالمه",
            ArabicNormalizer.normalizeArabicName("  أَحْمَدُ   مُحمَّد  على  سالمة  ")
        )
        assertEquals("20250123", ArabicNormalizer.normalizeArabicDigits("٢٠٢٥٠١٢٣"))
        assertEquals("CS-202501", ArabicNormalizer.normalizeStudentCode(" cs-٢٠٢٥٠١ "))

        val parsed = ArabicNormalizer.parseQrAttendancePayload("UCQR1|sess_99|TOK-ABC123")
        assertNotNull(parsed)
        assertEquals("sess_99", parsed?.sessionId)
        assertEquals("TOK-ABC123", parsed?.token)
    }

    @Test
    fun studentProgressCalculator_appliesWeightedQrAttendanceWhenEnabled() {
        val student = UserProfile(
            userId = "stu1",
            role = "STUDENT",
            departmentId = "dept_cs",
            academicYear = "Year 2",
            sectionName = "A",
            placementCompleted = true,
            watchedLectureIds = listOf("c1")
        )
        val courses = listOf(
            Course(id = "c1", title = "Algorithms", departmentId = "dept_cs", academicYear = "Year 2", sectionName = "A"),
            Course(id = "c2", title = "Networks", departmentId = "dept_cs", academicYear = "Year 2", sectionName = "A")
        )
        val sessions = listOf(
            AttendanceSession(id = "s1", courseId = "c1", departmentId = "dept_cs", academicYear = "Year 2", sectionName = "A"),
            AttendanceSession(id = "s2", courseId = "c2", departmentId = "dept_cs", academicYear = "Year 2", sectionName = "A")
        )
        val records = listOf(
            AttendanceRecord(id = "r1", sessionId = "s1", courseId = "c1", userId = "stu1"),
            AttendanceRecord(id = "r2", sessionId = "s2", courseId = "c2", userId = "stu1")
        )

        // Base progress = 1/2 courses = 50%; attendance = 2/2 = 100%; weight = 40% => 0.6*50 + 0.4*100 = 70%
        val weighted = StudentProgressCalculator.compute(
            studentProfile = student,
            allCourses = courses,
            allAssignments = emptyList(),
            allQuizzes = emptyList(),
            allAttempts = emptyList(),
            allAttendanceSessions = sessions,
            allAttendanceRecords = records,
            showAttendanceInProgress = true,
            progressAttendanceWeight = 40
        )
        assertEquals(100, weighted.attendancePct)
        assertEquals(2, weighted.attendedSessions)
        assertEquals(70, weighted.overallPct)

        val disabled = StudentProgressCalculator.compute(
            studentProfile = student,
            allCourses = courses,
            allAssignments = emptyList(),
            allQuizzes = emptyList(),
            allAttempts = emptyList(),
            allAttendanceSessions = sessions,
            allAttendanceRecords = records,
            showAttendanceInProgress = false,
            progressAttendanceWeight = 40
        )
        assertEquals(50, disabled.overallPct)
    }

    @Test
    fun sectionNormalizationAndMatching_handlesArabicAndEnglishVariants() {
        assertEquals("sec_2", ArabicNormalizer.normalizeSectionKey("سكشن 2"))
        assertEquals("sec_2", ArabicNormalizer.normalizeSectionKey("  Section  ٢ "))
        assertEquals("sec_2", ArabicNormalizer.normalizeSectionKey("sec-2"))
        assertEquals("sec_2", ArabicNormalizer.normalizeSectionKey("2"))
        assertEquals("ALL", ArabicNormalizer.normalizeSectionKey("الكل"))

        assertTrue(ArabicNormalizer.sectionsMatch("سكشن 2", "Section ٢"))
        assertTrue(ArabicNormalizer.sectionsMatch("سكشن 2", "ALL"))
        assertFalse(ArabicNormalizer.sectionsMatch("سكشن 2", "سكشن 3"))
        assertFalse(ArabicNormalizer.sectionsMatch(null, "سكشن 1"))
    }

    @Test
    fun validateJitsiDomain_acceptsPublicHostsAndRejectsLocalAndInjectionInputs() {
        val validPrimary = InputValidator.validateJitsiDomain("https://Meet.Jit.Si/some-room")
        assertTrue(validPrimary is InputValidator.ValidationResult.Valid)
        assertEquals("meet.jit.si", (validPrimary as InputValidator.ValidationResult.Valid).value)

        val emptyAllowed = InputValidator.validateJitsiDomain("   ", allowEmpty = true)
        assertTrue(emptyAllowed is InputValidator.ValidationResult.Valid)
        assertEquals("", (emptyAllowed as InputValidator.ValidationResult.Valid).value)

        assertTrue(InputValidator.validateJitsiDomain("localhost") is InputValidator.ValidationResult.Invalid)
        assertTrue(InputValidator.validateJitsiDomain("192.168.1.5") is InputValidator.ValidationResult.Invalid)
        assertTrue(InputValidator.validateJitsiDomain("javascript:alert(1)") is InputValidator.ValidationResult.Invalid)
    }

    @Test
    fun cacheManager_pruneDirectoryLru_evictsOldestFilesWhilePreservingExcludedPrefix() {
        val tempDir = createTempDirectory("unicore_cache_test").toFile()
        try {
            val now = System.currentTimeMillis()
            val oldest = File(tempDir, "course_old.pdf").apply { writeBytes(ByteArray(60)); setLastModified(now - 30_000L) }
            val middle = File(tempDir, "course_mid.pdf").apply { writeBytes(ByteArray(60)); setLastModified(now - 20_000L) }
            val newest = File(tempDir, "course_new.pdf").apply { writeBytes(ByteArray(60)); setLastModified(now - 10_000L) }
            val pinned = File(tempDir, "gdrive_keep.pdf").apply { writeBytes(ByteArray(100)); setLastModified(now - 40_000L) }

            UniCoreCacheManager.pruneDirectoryLru(tempDir, maxBytes = 120L, excludePrefix = "gdrive_")

            assertFalse(oldest.exists())
            assertTrue(middle.exists())
            assertTrue(newest.exists())
            assertTrue(pinned.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun curriculumChallengeSelection_prioritizesStudentScopedQuestionsAndFallback() {
        val student = UserProfile(
            userId = "stu_cs",
            role = "STUDENT",
            departmentId = "dept_cs",
            departmentName = "CS",
            academicYear = "Year 2",
            sectionName = "Section 1",
            placementCompleted = true
        )
        val myCourse = Course(
            id = "course_ds",
            title = "Data Structures",
            description = "Stacks, queues, trees and graph traversal algorithms",
            departmentId = "dept_cs",
            academicYear = "Year 2"
        )
        val otherYearCourse = Course(
            id = "course_os",
            title = "Operating Systems",
            departmentId = "dept_cs",
            academicYear = "Year 4"
        )
        val bank = listOf(
            ChallengeQuestion(
                id = "q_ds_1",
                courseId = "course_ds",
                courseTitle = "Data Structures",
                departmentId = "dept_cs",
                academicYear = "Year 2",
                question = "Which traversal uses a queue in graphs?",
                options = listOf("BFS", "DFS", "Binary Search"),
                correctIdx = 0,
                explanation = "BFS explores level-by-level using a FIFO queue."
            ),
            ChallengeQuestion(
                id = "q_os_4",
                courseId = "course_os",
                courseTitle = "Operating Systems",
                departmentId = "dept_cs",
                academicYear = "Year 4",
                question = "Which algorithm schedules shortest job first?",
                options = listOf("SJF", "FIFO", "LRU"),
                correctIdx = 0,
                explanation = "SJF picks the shortest CPU burst."
            )
        )

        val (picked, _) = FunTriviaEngine.selectCurriculumRoundQuestions(
            roundId = 100L,
            count = 3,
            seenQuestionIds = emptySet(),
            challengeQuestions = bank,
            studentCourses = listOf(myCourse, otherYearCourse),
            userProfile = student,
            userRole = UserRole.STUDENT
        )
        assertEquals(1, picked.size)
        assertEquals("cq_q_ds_1", picked.first().id)
        assertEquals("Data Structures", picked.first().categoryEn)
        assertEquals("BFS explores level-by-level using a FIFO queue.", picked.first().explanationEn)

        // When DB bank is empty, uses course syllabus fallback instead of generic trivia
        val (fallbackPicked, _) = FunTriviaEngine.selectCurriculumRoundQuestions(
            roundId = 100L,
            count = 3,
            seenQuestionIds = emptySet(),
            challengeQuestions = emptyList(),
            studentCourses = listOf(myCourse, otherYearCourse),
            userProfile = student,
            userRole = UserRole.STUDENT
        )
        assertEquals(1, fallbackPicked.size)
        assertTrue(fallbackPicked.first().id.startsWith("course_desc_"))
    }

    @Test
    fun leaderboardCalculator_ranksByXpThenStreakAndIsolatesSectionVsYear() {
        val viewer = UserProfile(
            userId = "u1",
            role = "STUDENT",
            departmentId = "dept_cs",
            academicYear = "Year 2",
            sectionName = "سكشن 1",
            placementCompleted = true
        )
        val entries = listOf(
            LeaderboardEntry(
                userId = "u1",
                displayName = "Omar",
                role = "STUDENT",
                departmentId = "dept_cs",
                academicYear = "Year 2",
                sectionName = "سكشن 1",
                sectionKey = "sec_1",
                totalXp = 120,
                streakCount = 2,
                updatedAtMillis = 1000L
            ),
            LeaderboardEntry(
                userId = "u2",
                displayName = "Salma",
                role = "STUDENT",
                departmentId = "dept_cs",
                academicYear = "Year 2",
                sectionName = "Section 1",
                sectionKey = "sec_1",
                totalXp = 120,
                streakCount = 5,
                updatedAtMillis = 2000L
            ),
            LeaderboardEntry(
                userId = "u3",
                displayName = "Ziad",
                role = "STUDENT",
                departmentId = "dept_cs",
                academicYear = "Year 2",
                sectionName = "سكشن 2",
                sectionKey = "sec_2",
                totalXp = 250,
                streakCount = 6,
                updatedAtMillis = 1500L
            ),
            LeaderboardEntry(
                userId = "doc1",
                displayName = "Dr. Hany",
                role = "DOCTOR",
                departmentId = "dept_cs",
                academicYear = "Year 2",
                totalXp = 900
            )
        )

        val secRanked = LeaderboardCalculator.filterAndRank(
            entries = entries,
            userProfile = viewer,
            userRole = UserRole.STUDENT,
            scope = LeaderboardScope.SECTION
        )
        assertEquals(listOf("u2", "u1"), secRanked.map { it.entry.userId })
        assertEquals(1, secRanked.first().rank)

        val yearRanked = LeaderboardCalculator.filterAndRank(
            entries = entries,
            userProfile = viewer,
            userRole = UserRole.STUDENT,
            scope = LeaderboardScope.YEAR
        )
        assertEquals(listOf("u3", "u2", "u1"), yearRanked.map { it.entry.userId })
    }
}
