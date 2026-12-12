package com.example.adminapp

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.preferences.AppLanguage

/**
 * Sub-views under the Academic Content Publisher tab in the Admin App.
 */
enum class AdminContentSection {
    COURSES,
    ASSIGNMENTS,
    QUIZZES_AND_CHALLENGES;

    fun coreTabKey(): String = when (this) {
        COURSES -> "COURSES"
        ASSIGNMENTS -> "DUE"
        QUIZZES_AND_CHALLENGES -> "CHALLENGES"
    }
}

/**
 * Isolated destinations for the **Admin & Super Admin Governance App** (`admin`, `super_admin`).
 * Ready for zero-copy extraction into a standalone `:admin-app` Android module over `:shared-core`.
 */
enum class AdminAppRoute(
    val icon: ImageVector,
    val testTag: String
) {
    GOVERNANCE(Icons.Default.AdminPanelSettings, "admin_tab_governance"),
    SCHEDULES(Icons.Default.CalendarMonth, "admin_tab_schedules"),
    CONTENT(Icons.Default.School, "admin_tab_content"),
    DIRECTORY(Icons.Default.Groups, "admin_tab_directory"),
    CHAT_MODERATOR(Icons.Default.Forum, "admin_tab_chat");

    fun label(language: AppLanguage): String = when (this) {
        GOVERNANCE -> if (language == AppLanguage.ARABIC) "الإدارة" else "Admin"
        SCHEDULES -> if (language == AppLanguage.ARABIC) "الجداول" else "Schedules"
        CONTENT -> if (language == AppLanguage.ARABIC) "المحتوى" else "Content"
        DIRECTORY -> if (language == AppLanguage.ARABIC) "الطلاب" else "Students"
        CHAT_MODERATOR -> if (language == AppLanguage.ARABIC) "المحادثات" else "Chat"
    }

    fun coreTabKey(contentSection: AdminContentSection): String = when (this) {
        GOVERNANCE -> "ACCOUNT"
        SCHEDULES -> "CAMPUS"
        CONTENT -> contentSection.coreTabKey()
        DIRECTORY -> "STUDENTS"
        CHAT_MODERATOR -> "CHAT"
    }

    companion object {
        val compactBottomTabs = listOf(GOVERNANCE, SCHEDULES, CONTENT, DIRECTORY)
    }
}
