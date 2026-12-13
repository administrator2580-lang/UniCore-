package com.unicore.core

import com.example.data.model.Lecture
import com.example.data.model.LectureStatus
import com.example.data.model.NotificationScopeFilter
import com.example.data.model.ScheduleItem
import com.example.data.model.ScheduleItemType
import com.example.data.model.ScheduleTimetable
import com.example.data.model.TimetableSlot
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.unicore.core.notifications.ScheduleReminderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ScheduleReminderPlannerTest {

    private val cairoTz = TimeZone.getTimeZone("UTC")

    private fun makeStudent(
        year: String = "الفرقة الأولى",
        section: String = "سكشن 1",
        deptName: String = "طاقة متجددة"
    ) = UserProfile(
        userId = "stu_1",
        displayName = "Ali",
        role = "STUDENT",
        departmentId = "dept_re",
        departmentName = deptName,
        academicYear = year,
        sectionName = section,
        sectionKey = "sec_1",
        placementCompleted = true
    )

    @Test
    fun parseStartTimeText_supportsArabicEnglish12hAnd24hRanges() {
        assertEquals(ScheduleReminderPlanner.TimeOfDay(9, 0), ScheduleReminderPlanner.parseStartTimeText("09:00"))
        assertEquals(ScheduleReminderPlanner.TimeOfDay(9, 30), ScheduleReminderPlanner.parseStartTimeText("09:30 AM"))
        assertEquals(ScheduleReminderPlanner.TimeOfDay(13, 15), ScheduleReminderPlanner.parseStartTimeText("1:15 PM"))
        assertEquals(ScheduleReminderPlanner.TimeOfDay(14, 0), ScheduleReminderPlanner.parseStartTimeText("٠٢:٠٠ م - ٠٤:٠٠ م"))
        assertEquals(ScheduleReminderPlanner.TimeOfDay(8, 45), ScheduleReminderPlanner.parseStartTimeText("٠٨:٤٥ ص"))
        assertEquals(ScheduleReminderPlanner.TimeOfDay(12, 0), ScheduleReminderPlanner.parseStartTimeText("12:00 PM"))
        assertEquals(ScheduleReminderPlanner.TimeOfDay(0, 30), ScheduleReminderPlanner.parseStartTimeText("12:30 AM"))
        assertNull(ScheduleReminderPlanner.parseStartTimeText(""))
        assertNull(ScheduleReminderPlanner.parseStartTimeText("TBD"))
    }

    @Test
    fun planForUser_schedules30MinBeforeClassAndIsolatesBySection() {
        val cal = Calendar.getInstance(cairoTz).apply {
            set(2026, Calendar.DECEMBER, 14, 8, 0, 0) // Monday 08:00 UTC -> dayOfWeek index 2
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis

        val sec1Slot = ScheduleItem(
            id = "sched_sec1",
            title = "Thermodynamics",
            itemType = ScheduleItemType.SECTION.name,
            dayOfWeek = 2L, // Monday
            startTimeText = "10:00 AM",
            endTimeText = "11:30 AM",
            locationOrMode = "Lab A208",
            departmentId = "dept_re",
            departmentName = "طاقة متجددة",
            academicYear = "الفرقة الأولى",
            sectionName = "سكشن 1",
            published = true
        )
        val sec2Slot = sec1Slot.copy(
            id = "sched_sec2",
            title = "Other Section Lab",
            sectionName = "سكشن 2"
        )
        val ttBundle = ScheduleTimetable(
            id = "tt_re_1",
            departmentId = "dept_re",
            departmentName = "طاقة متجددة",
            academicYear = "الفرقة الأولى",
            published = true,
            entries = listOf(
                TimetableSlot(
                    academicYear = "الفرقة الأولى",
                    departmentName = "طاقة متجددة",
                    sectionScope = "ALL",
                    sectionKey = "ALL",
                    dayOfWeek = 2, // Monday
                    subject = "Physics Lecture",
                    instructorName = "Dr. Hazem",
                    roomOrLab = "Hall C204",
                    startTimeText = "13:00",
                    endTimeText = "15:00"
                )
            )
        )

        val plan = ScheduleReminderPlanner.planForUser(
            userProfile = makeStudent(section = "سكشن 1"),
            userRole = UserRole.STUDENT,
            scheduleItems = listOf(sec1Slot, sec2Slot),
            timetableBundles = listOf(ttBundle),
            lectures = emptyList(),
            nowMillis = nowMs,
            lectureRemindersEnabled = true,
            liveAlertsEnabled = true,
            systemNotificationsEnabled = true,
            isArabic = true,
            timeZone = cairoTz
        )

        // Sec 2 must NOT be scheduled for Sec 1 student!
        assertEquals(2, plan.plannedReminders.size)
        assertTrue(plan.plannedReminders.none { it.sessionId == "sched_sec2" })

        val sec1Reminder = plan.plannedReminders.first { it.sessionId == "sched_sec1" }
        assertEquals(nowMs + 2 * 60 * 60_000L, sec1Reminder.startAtMillis) // 10:00
        assertEquals(nowMs + 90 * 60_000L, sec1Reminder.triggerAtMillis) // 09:30 (30m before)

        val lectureReminder = plan.plannedReminders.first { it.reminderKey.startsWith("tt_tt_re_1_") }
        assertEquals(nowMs + 5 * 60 * 60_000L, lectureReminder.startAtMillis) // 13:00
        assertEquals(nowMs + (4 * 60 + 30) * 60_000L, lectureReminder.triggerAtMillis) // 12:30
    }

    @Test
    fun planForUser_liveBroadcast_schedulesPreAlertAndReportsLiveOnceWithSectionIsolation() {
        val nowMs = 1_790_000_000_000L
        val scheduledLec = Lecture(
            id = "lec_sched_1",
            title = "Solar Cells Live",
            courseName = "Renewable Energy",
            departmentId = "dept_re",
            departmentName = "طاقة متجددة",
            year = "الفرقة الأولى",
            section = "سيكشن 1",
            scheduledAt = nowMs + 60 * 60_000L,
            status = LectureStatus.SCHEDULED.raw,
            roomName = "room-a",
            published = true
        )
        val liveLecSec1 = Lecture(
            id = "lec_live_1",
            title = "Wind Energy Live",
            courseName = "Wind Systems",
            departmentId = "dept_re",
            departmentName = "طاقة متجددة",
            year = "الفرقة الأولى",
            section = "سيكشن 1",
            scheduledAt = nowMs - 5 * 60_000L,
            status = LectureStatus.LIVE.raw,
            roomName = "room-live-1",
            published = true
        )
        val liveLecSec2 = liveLecSec1.copy(
            id = "lec_live_2",
            section = "سيكشن 2",
            roomName = "room-live-2"
        )

        val plan = ScheduleReminderPlanner.planForUser(
            userProfile = makeStudent(section = "سكشن 1"),
            userRole = UserRole.STUDENT,
            scheduleItems = emptyList(),
            timetableBundles = emptyList(),
            lectures = listOf(scheduledLec, liveLecSec1, liveLecSec2),
            nowMillis = nowMs,
            lectureRemindersEnabled = false,
            liveAlertsEnabled = true,
            systemNotificationsEnabled = true,
            isArabic = false,
            timeZone = cairoTz
        )

        assertEquals(1, plan.plannedReminders.size)
        val preReminder = plan.plannedReminders.first()
        assertEquals(ScheduleReminderPlanner.ReminderKind.LIVE_LECTURE, preReminder.kind)
        assertEquals(nowMs + 30 * 60_000L, preReminder.triggerAtMillis)

        assertEquals(1, plan.liveSessionsNowActive.size)
        assertEquals("lec_live_1", plan.liveSessionsNowActive.first().id)
        assertNotNull(ScheduleReminderPlanner.liveSessionDedupKey(liveLecSec1))
    }

    @Test
    fun notificationScopeFilter_blocksWrongSectionEvenWithTargetSectionKey() {
        val student = makeStudent(section = "سكشن 1")
        val sec2Urgent = UniNotification(
            id = "n_sec2",
            title = "تغيير قاعة",
            body = "تم نقل السكشن إلى معمل B201",
            targetUid = "ALL",
            targetDepartmentId = "dept_re",
            targetDepartmentName = "طاقة متجددة",
            targetYear = "الفرقة الأولى",
            targetSection = null,
            targetSectionKey = "sec_2",
            isUrgent = true,
            urgentType = "ROOM_CHANGE"
        )
        assertFalse(NotificationScopeFilter.matches(sec2Urgent, "stu_1", student, UserRole.STUDENT))

        val sec1Urgent = sec2Urgent.copy(id = "n_sec1", targetSectionKey = "sec_1")
        assertTrue(NotificationScopeFilter.matches(sec1Urgent, "stu_1", student, UserRole.STUDENT))
    }
}
