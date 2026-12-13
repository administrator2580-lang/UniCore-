package com.example.studentapp

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.ui.i18n.UniCoreStrings

/**
 * Isolated destinations for the **Student & TA/Instructor App** (`student`, `ta`, `instructor`, `doctor`).
 * Contains zero Admin/SuperAdmin governance routes.
 */
enum class StudentAppRoute(
    val icon: ImageVector,
    val testTag: String,
    val coreTabKey: String
) {
    HOME(Icons.Default.Home, "tab_home", "HOME"),
    COURSES(Icons.Default.School, "tab_courses", "COURSES"),
    CHALLENGES(Icons.Default.EmojiEvents, "tab_challenges", "CHALLENGES"),
    DUE(Icons.Default.Assignment, "tab_due", "DUE"),
    CAMPUS(Icons.Default.CalendarMonth, "tab_campus", "CAMPUS"),
    CHAT(Icons.Default.Forum, "tab_chat", "CHAT"),
    AI_TUTOR(Icons.Default.AutoAwesome, "tab_ai_tutor", "AI_TUTOR"),
    STUDENTS(Icons.Default.Groups, "tab_students", "STUDENTS"),
    ACCOUNT(Icons.Default.Person, "tab_security", "ACCOUNT");

    fun label(strings: UniCoreStrings, userRole: UserRole = UserRole.STUDENT): String = when (this) {
        HOME -> strings.navHome
        COURSES -> strings.navCourses
        CHALLENGES -> strings.navChallenges
        DUE -> strings.navDue
        CAMPUS -> strings.navCampus
        CHAT -> if (userRole == UserRole.STUDENT) strings.sectionChatLabel else strings.navChat
        AI_TUTOR -> strings.navTutor
        STUDENTS -> if (strings.language == AppLanguage.ARABIC) "الطلاب" else "Students"
        ACCOUNT -> strings.navProfile
    }

    companion object {
        val compactBottomTabs = listOf(HOME, COURSES, CHALLENGES, ACCOUNT)

        fun visibleTabsFor(role: UserRole): List<StudentAppRoute> =
            entries.filter { it != STUDENTS || role != UserRole.STUDENT }

        fun menuTabsFor(role: UserRole): List<StudentAppRoute> = buildList {
            add(ACCOUNT)
            add(DUE)
            add(CAMPUS)
            add(CHAT)
            add(AI_TUTOR)
            if (role != UserRole.STUDENT) {
                add(STUDENTS)
            }
        }
    }
}
