package com.unicore.core.notifications

import com.example.data.model.AcademicScopeFilter
import com.example.data.model.Lecture
import com.example.data.model.LectureStatus
import com.example.data.model.ScheduleItem
import com.example.data.model.ScheduleItemType
import com.example.data.model.ScheduleTimetable
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure Kotlin reminder planner shared across UniCore targets.
 * Computes upcoming 30-minute pre-session local alerts from already-cached schedule data
 * and scheduled live broadcasts without incurring any extra Firestore reads.
 */
object ScheduleReminderPlanner {

    const val PRE_REMINDER_LEAD_MILLIS = 30L * 60L * 1000L
    private const val ONE_DAY_MILLIS = 24L * 60L * 60L * 1000L
    private const val ROLLING_WINDOW_MILLIS = 7L * ONE_DAY_MILLIS
    private const val SHORT_NOTICE_LEAD_MILLIS = 2_000L
    private const val MAX_ACTIVE_ALARMS = 32

    enum class ReminderKind {
        CLASS_SESSION,
        LIVE_LECTURE
    }

    data class TimeOfDay(
        val hour24: Int,
        val minute: Int
    )

    data class PlannedLocalReminder(
        val reminderKey: String,
        val kind: ReminderKind,
        val sessionId: String,
        val title: String,
        val subtitle: String,
        val location: String,
        val startAtMillis: Long,
        val triggerAtMillis: Long,
        val targetRoute: String,
        val targetEntityId: String,
        val isArabicTitleHint: Boolean = false
    )

    data class ReminderPlanOutput(
        val plannedReminders: List<PlannedLocalReminder>,
        val liveSessionsNowActive: List<Lecture>
    )

    fun planForUser(
        userProfile: UserProfile?,
        userRole: UserRole,
        scheduleItems: List<ScheduleItem>,
        timetableBundles: List<ScheduleTimetable>,
        lectures: List<Lecture>,
        nowMillis: Long,
        lectureRemindersEnabled: Boolean,
        liveAlertsEnabled: Boolean,
        systemNotificationsEnabled: Boolean,
        isArabic: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ReminderPlanOutput {
        if (!systemNotificationsEnabled) {
            return ReminderPlanOutput(emptyList(), emptyList())
        }

        val planned = mutableListOf<PlannedLocalReminder>()

        if (lectureRemindersEnabled) {
            val activeScheduleSlots = scheduleItems.filter { item ->
                item.published &&
                    AcademicScopeFilter.matchesStudentScope(
                        userProfile = userProfile,
                        userRole = userRole,
                        itemDeptId = item.departmentId,
                        itemDeptName = item.departmentName,
                        itemYear = item.academicYear,
                        itemSection = item.sectionName,
                        itemCourseId = item.courseId
                    )
            }

            activeScheduleSlots.forEach { item ->
                val type = ScheduleItemType.fromRaw(item.itemType)
                if (type != ScheduleItemType.LECTURE && type != ScheduleItemType.SECTION) {
                    return@forEach
                }
                val startAtMillis = computeNextOccurrenceMillis(
                    dayOfWeekIndex = item.dayOfWeek.toInt(),
                    startTimeText = item.startTimeText,
                    explicitFutureMillis = item.dueAtMillis,
                    nowMillis = nowMillis,
                    timeZone = timeZone
                ) ?: return@forEach

                if (startAtMillis - nowMillis > ROLLING_WINDOW_MILLIS) return@forEach
                val triggerAtMillis = computePreReminderTrigger(startAtMillis, nowMillis) ?: return@forEach

                val typeLabel = when {
                    type == ScheduleItemType.SECTION && isArabic -> "سكشن"
                    type == ScheduleItemType.SECTION -> "Section"
                    isArabic -> "محاضرة"
                    else -> "Lecture"
                }
                val title = if (isArabic) {
                    "⏰ بعد 30 دقيقة: $typeLabel ${item.title}"
                } else {
                    "⏰ In 30m: $typeLabel ${item.title}"
                }
                val subtitle = listOfNotNull(
                    item.startTimeText.takeIf { it.isNotBlank() }?.let { st ->
                        if (item.endTimeText.isNotBlank()) "$st - ${item.endTimeText}" else st
                    },
                    item.locationOrMode.takeIf { it.isNotBlank() && it != "-" },
                    item.instructorName?.takeIf { it.isNotBlank() && it != "-" }
                ).joinToString(" • ")

                val sig = "${item.title}_${item.dayOfWeek}_${item.startTimeText}_${item.locationOrMode}_${item.sectionName.orEmpty()}".hashCode()
                val key = "si_${item.id}_${startAtMillis}_$sig"
                planned += PlannedLocalReminder(
                    reminderKey = key,
                    kind = ReminderKind.CLASS_SESSION,
                    sessionId = item.id,
                    title = title,
                    subtitle = subtitle.ifBlank { item.title },
                    location = item.locationOrMode,
                    startAtMillis = startAtMillis,
                    triggerAtMillis = triggerAtMillis,
                    targetRoute = "SCHEDULE",
                    targetEntityId = item.id
                )
            }

            timetableBundles
                .filter { it.published }
                .forEach { bundle ->
                    bundle.entries.forEach { slot ->
                        val effectiveDeptName = slot.departmentName.ifBlank { bundle.departmentName }
                        val effectiveYear = slot.academicYear.ifBlank { bundle.academicYear }
                        val inScope = AcademicScopeFilter.matchesStudentScope(
                            userProfile = userProfile,
                            userRole = userRole,
                            itemDeptId = bundle.departmentId,
                            itemDeptName = effectiveDeptName,
                            itemYear = effectiveYear,
                            itemSection = slot.sectionScope
                        )
                        if (!inScope) return@forEach

                        val startAtMillis = computeNextOccurrenceMillis(
                            dayOfWeekIndex = slot.dayOfWeek,
                            startTimeText = slot.startTimeText,
                            explicitFutureMillis = 0L,
                            nowMillis = nowMillis,
                            timeZone = timeZone
                        ) ?: return@forEach

                        if (startAtMillis - nowMillis > ROLLING_WINDOW_MILLIS) return@forEach
                        val triggerAtMillis = computePreReminderTrigger(startAtMillis, nowMillis) ?: return@forEach

                        val type = ScheduleItemType.fromRaw(slot.slotType)
                        val typeLabel = when {
                            type == ScheduleItemType.SECTION && isArabic -> "سكشن"
                            type == ScheduleItemType.SECTION -> "Section"
                            isArabic -> "محاضرة"
                            else -> "Lecture"
                        }
                        val title = if (isArabic) {
                            "⏰ بعد 30 دقيقة: $typeLabel ${slot.subject}"
                        } else {
                            "⏰ In 30m: $typeLabel ${slot.subject}"
                        }
                        val subtitle = listOfNotNull(
                            slot.startTimeText.takeIf { it.isNotBlank() }?.let { st ->
                                if (slot.endTimeText.isNotBlank()) "$st - ${slot.endTimeText}" else st
                            },
                            slot.roomOrLab.takeIf { it.isNotBlank() && it != "-" },
                            slot.instructorName.takeIf { it.isNotBlank() && it != "-" }
                        ).joinToString(" • ")

                        val slotKey = timetableSlotKey(bundle.id, slot, startAtMillis)
                        planned += PlannedLocalReminder(
                            reminderKey = slotKey,
                            kind = ReminderKind.CLASS_SESSION,
                            sessionId = slotKey,
                            title = title,
                            subtitle = subtitle.ifBlank { slot.subject },
                            location = slot.roomOrLab,
                            startAtMillis = startAtMillis,
                            triggerAtMillis = triggerAtMillis,
                            targetRoute = "LIVE_LECTURES",
                            targetEntityId = bundle.id
                        )
                    }
                }
        }

        val liveNow = mutableListOf<Lecture>()
        if (liveAlertsEnabled) {
            lectures.forEach { lecture ->
                if (!lecture.published) return@forEach
                val inScope = AcademicScopeFilter.matchesStudentScope(
                    userProfile = userProfile,
                    userRole = userRole,
                    itemDeptId = lecture.departmentId,
                    itemDeptName = lecture.departmentName,
                    itemYear = lecture.effectiveYear,
                    itemSection = lecture.effectiveSection,
                    itemCourseId = lecture.courseId
                )
                if (!inScope) return@forEach

                when (lecture.lectureStatus) {
                    LectureStatus.LIVE -> {
                        liveNow += lecture
                    }
                    LectureStatus.SCHEDULED -> {
                        if (lecture.scheduledAt > nowMillis &&
                            lecture.scheduledAt - nowMillis <= ROLLING_WINDOW_MILLIS
                        ) {
                            val triggerAtMillis = computePreReminderTrigger(lecture.scheduledAt, nowMillis)
                                ?: return@forEach
                            val title = if (isArabic) {
                                "📡 بث مباشر بعد 30 دقيقة: ${lecture.title}"
                            } else {
                                "📡 Live in 30m: ${lecture.title}"
                            }
                            val subtitle = listOfNotNull(
                                lecture.courseName.takeIf { it.isNotBlank() },
                                lecture.doctorName.takeIf { it.isNotBlank() },
                                lecture.effectiveSection.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                            ).joinToString(" • ")
                            planned += PlannedLocalReminder(
                                reminderKey = "live_pre_${lecture.id}_${lecture.scheduledAt}",
                                kind = ReminderKind.LIVE_LECTURE,
                                sessionId = lecture.id,
                                title = title,
                                subtitle = subtitle.ifBlank { lecture.title },
                                location = lecture.courseName,
                                startAtMillis = lecture.scheduledAt,
                                triggerAtMillis = triggerAtMillis,
                                targetRoute = "LIVE_LECTURES",
                                targetEntityId = lecture.id
                            )
                        }
                    }
                    LectureStatus.ENDED -> Unit
                }
            }
        }

        val deduplicatedSorted = planned
            .distinctBy { it.reminderKey }
            .sortedBy { it.triggerAtMillis }
            .take(MAX_ACTIVE_ALARMS)

        return ReminderPlanOutput(
            plannedReminders = deduplicatedSorted,
            liveSessionsNowActive = liveNow
        )
    }

    fun liveSessionDedupKey(lecture: Lecture): String {
        val roomToken = lecture.roomName.trim().ifBlank { "live" }
        return "${lecture.id}_$roomToken"
    }

    private fun timetableSlotKey(bundleId: String, slot: TimetableSlot, startAtMillis: Long): String {
        val sig = "${slot.subject}_${slot.dayOfWeek}_${slot.startTimeText}_${slot.roomOrLab}_${slot.sectionKey}".hashCode()
        return "tt_${bundleId}_${startAtMillis}_$sig"
    }

    fun computePreReminderTrigger(startAtMillis: Long, nowMillis: Long): Long? {
        if (startAtMillis <= nowMillis) return null
        val ideal = startAtMillis - PRE_REMINDER_LEAD_MILLIS
        return if (ideal >= nowMillis) ideal else nowMillis + SHORT_NOTICE_LEAD_MILLIS
    }

    /**
     * Converts `(dayOfWeekIndex: 0=Saturday .. 6=Friday, startTimeText)` into the next upcoming epoch millis
     * whose start time is strictly after [nowMillis]. If an explicit future timestamp exists, uses it directly.
     */
    fun computeNextOccurrenceMillis(
        dayOfWeekIndex: Int,
        startTimeText: String,
        explicitFutureMillis: Long = 0L,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (explicitFutureMillis > nowMillis) {
            return explicitFutureMillis
        }
        val parsedTime = parseStartTimeText(startTimeText) ?: return null
        val targetCalendarDay = when (dayOfWeekIndex.coerceIn(0, 6)) {
            0 -> Calendar.SATURDAY
            1 -> Calendar.SUNDAY
            2 -> Calendar.MONDAY
            3 -> Calendar.TUESDAY
            4 -> Calendar.WEDNESDAY
            5 -> Calendar.THURSDAY
            else -> Calendar.FRIDAY
        }

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, parsedTime.hour24)
            set(Calendar.MINUTE, parsedTime.minute)
        }
        val currentDay = cal.get(Calendar.DAY_OF_WEEK)
        var deltaDays = (targetCalendarDay - currentDay + 7) % 7
        if (deltaDays > 0) {
            cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        }
        if (cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 7)
        }
        return cal.timeInMillis
    }

    /**
     * Parses start times across common Arabic/English formats:
     * `"09:00"`, `"09:30 AM"`, `"1:15 PM"`, `"٠٩:٠٠ ص"`, `"02:00 م"`, `"09:00 - 11:00"`.
     */
    fun parseStartTimeText(raw: String?): TimeOfDay? {
        val normalized = normalizeDigitsAndSpaces(raw.orEmpty()).trim()
        if (normalized.isBlank()) return null

        // If range like "09:00 AM - 11:00 AM" or "09:00 – 10:30", extract start portion
        val startSegment = normalized
            .split(Regex("\\s*(?:-|–|—|to|إلى|حتى)\\s*", RegexOption.IGNORE_CASE))
            .firstOrNull()
            ?.trim()
            ?: normalized

        val timeRegex = Regex("""(\d{1,2})\s*[:.]\s*(\d{2})\s*([AaPp][Mm]?|ص|صباحا|صباحاً|م|مساء|مساءً)?""")
        val match = timeRegex.find(startSegment) ?: timeRegex.find(normalized) ?: return null
        val rawHour = match.groupValues[1].toIntOrNull() ?: return null
        val rawMin = match.groupValues[2].toIntOrNull() ?: return null
        val meridian = match.groupValues[3].trim().lowercase()

        if (rawMin !in 0..59) return null

        val isAm = meridian == "am" || meridian == "a" || meridian.startsWith("ص")
        val isPm = meridian == "pm" || meridian == "p" || meridian.startsWith("م")

        val hour24 = when {
            isPm -> {
                if (rawHour !in 1..12) {
                    if (rawHour in 13..23) rawHour else return null
                } else {
                    if (rawHour == 12) 12 else rawHour + 12
                }
            }
            isAm -> {
                if (rawHour !in 1..12) {
                    if (rawHour in 0..23) rawHour else return null
                } else {
                    if (rawHour == 12) 0 else rawHour
                }
            }
            else -> {
                if (rawHour !in 0..23) return null else rawHour
            }
        }
        return TimeOfDay(hour24 = hour24, minute = rawMin)
    }

    private fun normalizeDigitsAndSpaces(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                '：' -> sb.append(':')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
