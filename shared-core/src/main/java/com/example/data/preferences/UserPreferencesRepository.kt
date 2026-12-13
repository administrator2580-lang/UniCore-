package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.util.Locale

enum class AppLanguage(val code: String) {
    ARABIC("ar"),
    ENGLISH("en");

    companion object {
        fun fromCode(raw: String?): AppLanguage {
            return entries.firstOrNull { it.code == raw }
                ?: if (Locale.getDefault().language == "ar") ARABIC else ENGLISH
        }
    }
}

enum class AppThemeMode {
    SYSTEM,
    DARK,
    LIGHT;

    companion object {
        fun fromRaw(raw: String?): AppThemeMode {
            return entries.firstOrNull { it.name == raw } ?: DARK
        }
    }
}

data class UserPreferences(
    val language: AppLanguage = if (Locale.getDefault().language == "ar") AppLanguage.ARABIC else AppLanguage.ENGLISH,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val systemNotificationsEnabled: Boolean = true,
    val notificationSoundEnabled: Boolean = true,
    val lectureRemindersEnabled: Boolean = true,
    val liveAlertsEnabled: Boolean = true,
    val readNotificationIds: Set<String> = emptySet(),
    val scheduledReminderIds: Set<String> = emptySet(),
    val scheduledClassReminderKeys: Set<String> = emptySet(),
    val notifiedLiveLectureIds: Set<String> = emptySet(),
    val funXp: Int = 0,
    val funStreak: Int = 0,
    val funRoundsCompleted: Int = 0,
    val funLastCompletedRoundId: Long = -1L,
    val funSeenQuestionIds: Set<String> = emptySet(),
    val funActiveRoundId: Long = -1L,
    val funActiveQuestionIds: String = "",
    val funActiveAnsweredCount: Int = 0,
    val funActiveCorrectCount: Int = 0,
    val lastNotifiedFunRoundId: Long = -1L,
    val pomodoroFocusMinutes: Int = 25,
    val pomodoroBreakMinutes: Int = 5,
    val pomodoroRemainingSeconds: Int = 25 * 60,
    val pomodoroIsRunning: Boolean = false,
    val pomodoroIsFocusPhase: Boolean = true,
    val pomodoroEndAtMillis: Long = 0L,
    val pomodoroSessionsCompleted: Int = 0,
    val cachedFooterDevelopedBy: String = "",
    val cachedFooterPoweredBy: String = "",
    val cachedFooterDirectedBy: String = "",
    val cachedCreditsTypewriterEnabled: Boolean = true,
    val cachedCreditsPlacements: List<String> = listOf("ALL")
)

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "unicore_user_prefs"
)

class UserPreferencesRepository(private val context: Context) {

    val preferencesFlow: Flow<UserPreferences> = context.userPrefsDataStore.data
        .catch { exception ->
            if (exception is kotlinx.coroutines.CancellationException) {
                throw exception
            }
            emit(emptyPreferences())
        }
        .map { prefs ->
            UserPreferences(
                language = AppLanguage.fromCode(prefs[KEY_LANGUAGE]),
                themeMode = AppThemeMode.fromRaw(prefs[KEY_THEME_MODE]),
                systemNotificationsEnabled = prefs[KEY_SYSTEM_NOTIFICATIONS] ?: true,
                notificationSoundEnabled = prefs[KEY_SOUND_ENABLED] ?: true,
                lectureRemindersEnabled = prefs[KEY_LECTURE_REMINDERS] ?: true,
                liveAlertsEnabled = prefs[KEY_LIVE_ALERTS] ?: true,
                readNotificationIds = prefs[KEY_READ_NOTIFICATION_IDS] ?: emptySet(),
                scheduledReminderIds = prefs[KEY_SCHEDULED_REMINDERS] ?: emptySet(),
                scheduledClassReminderKeys = prefs[KEY_CLASS_REMINDER_KEYS] ?: emptySet(),
                notifiedLiveLectureIds = prefs[KEY_NOTIFIED_LIVE_IDS] ?: emptySet(),
                funXp = prefs[KEY_FUN_XP] ?: 0,
                funStreak = prefs[KEY_FUN_STREAK] ?: 0,
                funRoundsCompleted = prefs[KEY_FUN_ROUNDS_COMPLETED] ?: 0,
                funLastCompletedRoundId = prefs[KEY_FUN_LAST_COMPLETED_ROUND] ?: -1L,
                funSeenQuestionIds = prefs[KEY_FUN_SEEN_IDS] ?: emptySet(),
                funActiveRoundId = prefs[KEY_FUN_ACTIVE_ROUND] ?: -1L,
                funActiveQuestionIds = prefs[KEY_FUN_ACTIVE_QUESTION_IDS] ?: "",
                funActiveAnsweredCount = prefs[KEY_FUN_ACTIVE_ANSWERED] ?: 0,
                funActiveCorrectCount = prefs[KEY_FUN_ACTIVE_CORRECT] ?: 0,
                lastNotifiedFunRoundId = prefs[KEY_LAST_NOTIFIED_FUN_ROUND] ?: -1L,
                pomodoroFocusMinutes = (prefs[KEY_POMODORO_FOCUS_MINUTES] ?: 25).coerceIn(1, 180),
                pomodoroBreakMinutes = (prefs[KEY_POMODORO_BREAK_MINUTES] ?: 5).coerceIn(1, 60),
                pomodoroRemainingSeconds = prefs[KEY_POMODORO_REMAINING_SECONDS]
                    ?: ((prefs[KEY_POMODORO_FOCUS_MINUTES] ?: 25).coerceIn(1, 180) * 60),
                pomodoroIsRunning = prefs[KEY_POMODORO_IS_RUNNING] ?: false,
                pomodoroIsFocusPhase = prefs[KEY_POMODORO_IS_FOCUS_PHASE] ?: true,
                pomodoroEndAtMillis = prefs[KEY_POMODORO_END_AT_MILLIS] ?: 0L,
                pomodoroSessionsCompleted = prefs[KEY_POMODORO_SESSIONS_COMPLETED] ?: 0,
                cachedFooterDevelopedBy = prefs[KEY_CREDITS_DEV] ?: "",
                cachedFooterPoweredBy = prefs[KEY_CREDITS_PWR] ?: "",
                cachedFooterDirectedBy = prefs[KEY_CREDITS_DIR] ?: "",
                cachedCreditsTypewriterEnabled = prefs[KEY_CREDITS_TYPEWRITER] ?: true,
                cachedCreditsPlacements = (prefs[KEY_CREDITS_PLACEMENTS] ?: "ALL")
                    .split(",")
                    .map { it.trim().uppercase() }
                    .filter { it.isNotBlank() }
                    .ifEmpty { listOf("NONE") }
            )
        }

    suspend fun setLanguage(language: AppLanguage) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.code
        }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = themeMode.name
        }
    }

    suspend fun setSystemNotificationsEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_SYSTEM_NOTIFICATIONS] = enabled
        }
    }

    suspend fun setNotificationSoundEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_SOUND_ENABLED] = enabled
        }
    }

    suspend fun setLectureRemindersEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_LECTURE_REMINDERS] = enabled
        }
    }

    suspend fun setLiveAlertsEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_LIVE_ALERTS] = enabled
        }
    }

    suspend fun markNotificationRead(notificationId: String) {
        if (notificationId.isBlank()) return
        context.userPrefsDataStore.edit { prefs ->
            val current = prefs[KEY_READ_NOTIFICATION_IDS] ?: emptySet()
            val updated = (current + notificationId).toList().takeLast(200).toSet()
            prefs[KEY_READ_NOTIFICATION_IDS] = updated
        }
    }

    suspend fun markAllNotificationsRead(notificationIds: Collection<String>) {
        if (notificationIds.isEmpty()) return
        context.userPrefsDataStore.edit { prefs ->
            val current = prefs[KEY_READ_NOTIFICATION_IDS] ?: emptySet()
            val updated = (current + notificationIds).toList().takeLast(200).toSet()
            prefs[KEY_READ_NOTIFICATION_IDS] = updated
        }
    }

    suspend fun markReminderScheduled(reminderKey: String) {
        if (reminderKey.isBlank()) return
        context.userPrefsDataStore.edit { prefs ->
            val current = prefs[KEY_SCHEDULED_REMINDERS] ?: emptySet()
            val updated = (current + reminderKey).toList().takeLast(200).toSet()
            prefs[KEY_SCHEDULED_REMINDERS] = updated
        }
    }

    suspend fun replaceScheduledClassReminderKeys(keys: Set<String>) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_CLASS_REMINDER_KEYS] = keys.toList().take(60).toSet()
        }
    }

    suspend fun markLiveLectureNotified(sessionDedupKey: String) {
        if (sessionDedupKey.isBlank()) return
        context.userPrefsDataStore.edit { prefs ->
            val current = prefs[KEY_NOTIFIED_LIVE_IDS] ?: emptySet()
            val updated = (current + sessionDedupKey).toList().takeLast(200).toSet()
            prefs[KEY_NOTIFIED_LIVE_IDS] = updated
        }
    }

    suspend fun startOrSyncFunRound(
        roundId: Long,
        questionIds: List<String>,
        resetSeen: Boolean
    ) {
        context.userPrefsDataStore.edit { prefs ->
            if (resetSeen) {
                prefs[KEY_FUN_SEEN_IDS] = emptySet()
            }
            prefs[KEY_FUN_ACTIVE_ROUND] = roundId
            prefs[KEY_FUN_ACTIVE_QUESTION_IDS] = questionIds.joinToString(",")
            prefs[KEY_FUN_ACTIVE_ANSWERED] = 0
            prefs[KEY_FUN_ACTIVE_CORRECT] = 0
        }
    }

    suspend fun recordFunAnswer(
        roundId: Long,
        questionId: String,
        isCorrect: Boolean,
        totalQuestionsInRound: Int,
        newAnsweredCount: Int,
        newCorrectCount: Int
    ) {
        context.userPrefsDataStore.edit { prefs ->
            val currentXp = prefs[KEY_FUN_XP] ?: 0
            val currentStreak = prefs[KEY_FUN_STREAK] ?: 0
            val currentRounds = prefs[KEY_FUN_ROUNDS_COMPLETED] ?: 0
            val seen = (prefs[KEY_FUN_SEEN_IDS] ?: emptySet()) + questionId

            prefs[KEY_FUN_SEEN_IDS] = seen.toList().takeLast(200).toSet()
            prefs[KEY_FUN_ACTIVE_ROUND] = roundId
            prefs[KEY_FUN_ACTIVE_ANSWERED] = newAnsweredCount
            prefs[KEY_FUN_ACTIVE_CORRECT] = newCorrectCount
            prefs[KEY_FUN_XP] = currentXp + if (isCorrect) 15 else 5
            prefs[KEY_FUN_STREAK] = if (isCorrect) currentStreak + 1 else 0

            if (newAnsweredCount >= totalQuestionsInRound) {
                val lastDone = prefs[KEY_FUN_LAST_COMPLETED_ROUND] ?: -1L
                if (lastDone < roundId) {
                    prefs[KEY_FUN_ROUNDS_COMPLETED] = currentRounds + 1
                    prefs[KEY_FUN_LAST_COMPLETED_ROUND] = roundId
                    prefs[KEY_FUN_XP] = (prefs[KEY_FUN_XP] ?: 0) + 25
                }
            }
        }
    }

    suspend fun markFunRoundNotified(roundId: Long) {
        if (roundId < 0L) return
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_LAST_NOTIFIED_FUN_ROUND] = roundId
        }
    }

    suspend fun savePomodoroState(
        focusMinutes: Int,
        breakMinutes: Int,
        remainingSeconds: Int,
        isRunning: Boolean,
        isFocusPhase: Boolean,
        endAtMillis: Long,
        sessionsCompleted: Int
    ) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_POMODORO_FOCUS_MINUTES] = focusMinutes.coerceIn(1, 180)
            prefs[KEY_POMODORO_BREAK_MINUTES] = breakMinutes.coerceIn(1, 60)
            prefs[KEY_POMODORO_REMAINING_SECONDS] = remainingSeconds.coerceAtLeast(0)
            prefs[KEY_POMODORO_IS_RUNNING] = isRunning
            prefs[KEY_POMODORO_IS_FOCUS_PHASE] = isFocusPhase
            prefs[KEY_POMODORO_END_AT_MILLIS] = endAtMillis.coerceAtLeast(0L)
            prefs[KEY_POMODORO_SESSIONS_COMPLETED] = sessionsCompleted.coerceAtLeast(0)
        }
    }

    suspend fun saveCachedCredits(
        developedBy: String,
        poweredBy: String,
        directedBy: String,
        typewriterEnabled: Boolean,
        placements: List<String>
    ) {
        val cleanPlacements = placements
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("NONE") }
            .joinToString(",")
        context.userPrefsDataStore.edit { prefs ->
            prefs[KEY_CREDITS_DEV] = developedBy.trim().take(120)
            prefs[KEY_CREDITS_PWR] = poweredBy.trim().take(120)
            prefs[KEY_CREDITS_DIR] = directedBy.trim().take(120)
            prefs[KEY_CREDITS_TYPEWRITER] = typewriterEnabled
            prefs[KEY_CREDITS_PLACEMENTS] = cleanPlacements
        }
    }

    private companion object {
        val KEY_LANGUAGE = stringPreferencesKey("app_language")
        val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val KEY_SYSTEM_NOTIFICATIONS = booleanPreferencesKey("system_notifications_enabled")
        val KEY_SOUND_ENABLED = booleanPreferencesKey("notification_sound_enabled")
        val KEY_LECTURE_REMINDERS = booleanPreferencesKey("lecture_reminders_enabled")
        val KEY_LIVE_ALERTS = booleanPreferencesKey("live_alerts_enabled")
        val KEY_READ_NOTIFICATION_IDS = stringSetPreferencesKey("read_notification_ids")
        val KEY_SCHEDULED_REMINDERS = stringSetPreferencesKey("scheduled_assignment_reminders")
        val KEY_CLASS_REMINDER_KEYS = stringSetPreferencesKey("scheduled_class_reminder_keys")
        val KEY_NOTIFIED_LIVE_IDS = stringSetPreferencesKey("notified_live_lecture_ids")
        val KEY_FUN_XP = intPreferencesKey("fun_xp")
        val KEY_FUN_STREAK = intPreferencesKey("fun_streak")
        val KEY_FUN_ROUNDS_COMPLETED = intPreferencesKey("fun_rounds_completed")
        val KEY_FUN_LAST_COMPLETED_ROUND = longPreferencesKey("fun_last_completed_round")
        val KEY_FUN_SEEN_IDS = stringSetPreferencesKey("fun_seen_question_ids")
        val KEY_FUN_ACTIVE_ROUND = longPreferencesKey("fun_active_round_id")
        val KEY_FUN_ACTIVE_QUESTION_IDS = stringPreferencesKey("fun_active_question_ids")
        val KEY_FUN_ACTIVE_ANSWERED = intPreferencesKey("fun_active_answered")
        val KEY_FUN_ACTIVE_CORRECT = intPreferencesKey("fun_active_correct")
        val KEY_LAST_NOTIFIED_FUN_ROUND = longPreferencesKey("last_notified_fun_round_id")
        val KEY_POMODORO_FOCUS_MINUTES = intPreferencesKey("pomodoro_focus_minutes")
        val KEY_POMODORO_BREAK_MINUTES = intPreferencesKey("pomodoro_break_minutes")
        val KEY_POMODORO_REMAINING_SECONDS = intPreferencesKey("pomodoro_remaining_seconds")
        val KEY_POMODORO_IS_RUNNING = booleanPreferencesKey("pomodoro_is_running")
        val KEY_POMODORO_IS_FOCUS_PHASE = booleanPreferencesKey("pomodoro_is_focus_phase")
        val KEY_POMODORO_END_AT_MILLIS = longPreferencesKey("pomodoro_end_at_millis")
        val KEY_POMODORO_SESSIONS_COMPLETED = intPreferencesKey("pomodoro_sessions_completed")
        val KEY_CREDITS_DEV = stringPreferencesKey("cached_credits_dev")
        val KEY_CREDITS_PWR = stringPreferencesKey("cached_credits_pwr")
        val KEY_CREDITS_DIR = stringPreferencesKey("cached_credits_dir")
        val KEY_CREDITS_TYPEWRITER = booleanPreferencesKey("cached_credits_typewriter")
        val KEY_CREDITS_PLACEMENTS = stringPreferencesKey("cached_credits_placements")
    }
}
