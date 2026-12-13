package com.example.ui.shared

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import com.example.StartupCrashGuard
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicScopeFilter
import com.example.data.model.AssignmentItem
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.Lecture
import com.example.data.model.NotificationCategory
import com.example.data.model.NotificationScopeFilter
import com.example.data.model.ScheduleItem
import com.example.data.model.SystemSettings
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.notifications.UniCoreNotificationManager
import com.example.security.configureAppCheck
import com.example.ui.components.HostAttendanceQrDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.InAppFilePreviewDialog
import com.example.ui.screens.LiveLectureWebViewScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.viewmodel.InAppFilePreview
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.UniCoreViewModel
import com.google.firebase.FirebaseApp
import com.unicore.core.notifications.ScheduleReminderPlanner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun safeInitializeFirebaseServices(
    activity: android.app.Activity,
    intent: Intent?,
    skipAppCheck: Boolean
) {
    val appCtx = activity.applicationContext
    try {
        StartupCrashGuard.recordStage(appCtx, "firebase_init")
        if (FirebaseApp.getApps(appCtx).isEmpty()) {
            FirebaseApp.initializeApp(appCtx)
        }
        if (!skipAppCheck) {
            StartupCrashGuard.recordStage(appCtx, "app_check")
            configureAppCheck(activity, intent)
        }
        StartupCrashGuard.recordStage(appCtx, "compose_root")
    } catch (err: Throwable) {
        if (BuildConfig.DEBUG) {
            android.util.Log.e("UniCoreFirebaseInit", "Safe Firebase/AppCheck setup failed", err)
        }
    }
}

/**
 * Checks account disability or active timed suspension.
 * Returns true if the gate screen was rendered and the caller should return early.
 */
@Composable
fun checkAccountDisabledOrBanned(
    userProfile: UserProfile?,
    userRole: UserRole,
    onSignOut: () -> Unit
): Boolean {
    val strings = LocalAppStrings.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(userProfile?.banUntilMillis) {
        val until = userProfile?.banUntilMillis ?: 0L
        nowMillis = System.currentTimeMillis()
        while (until > System.currentTimeMillis()) {
            delay(10_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    if (userProfile?.accountDisabled == true && userRole != UserRole.SUPER_ADMIN) {
        AccountSuspendedGate(
            title = strings.accountSuspendedTitle,
            body = strings.accountSuspendedBody,
            signOutLabel = strings.signOutAction,
            onSignOut = onSignOut
        )
        return true
    }

    val banUntil = userProfile?.banUntilMillis ?: 0L
    if (banUntil > nowMillis && userRole != UserRole.SUPER_ADMIN) {
        val unlockTimeStr = remember(banUntil) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(banUntil))
        }
        val reasonLine = userProfile?.banReason?.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
        AccountSuspendedGate(
            title = strings.bannedUntilTitle,
            body = "${strings.bannedUntilBody} $unlockTimeStr$reasonLine",
            signOutLabel = strings.signOutAction,
            onSignOut = onSignOut
        )
        return true
    }

    return false
}

/**
 * Shared notification + 24h deadline reminder side-effects used by both Student/Instructor and Admin shells.
 * Returns the filtered unread notification count for the top bar badge.
 */
@Composable
fun rememberScopedUnreadNotificationsCount(
    currentUserId: String,
    userProfile: UserProfile?,
    userRole: UserRole,
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    notificationsState: UiState<List<UniNotification>>,
    assignmentsState: UiState<List<AssignmentItem>>,
    scheduleItemsState: UiState<List<ScheduleItem>> = UiState.Success(emptyList()),
    scheduleTimetableState: UniCoreViewModel.ScheduleTimetableUiState = UniCoreViewModel.ScheduleTimetableUiState(),
    lecturesState: UiState<List<Lecture>> = UiState.Success(emptyList())
): Int {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val scopedNotifications = remember(notifications, currentUserId, userProfile, userRole) {
        notifications.filter { item ->
            NotificationScopeFilter.matches(item, currentUserId, userProfile, userRole)
        }
    }
    val unreadCount = remember(scopedNotifications, prefs.readNotificationIds) {
        scopedNotifications.count { it.id !in prefs.readNotificationIds }
    }

    val seenNotificationIds = remember(currentUserId) { mutableSetOf<String>() }
    var initializedNotifications by remember(currentUserId) { mutableStateOf(false) }
    LaunchedEffect(
        scopedNotifications,
        prefs.systemNotificationsEnabled,
        prefs.notificationSoundEnabled,
        prefs.liveAlertsEnabled,
        prefs.notifiedLiveLectureIds
    ) {
        if (notificationsState !is UiState.Success) return@LaunchedEffect
        if (!initializedNotifications) {
            seenNotificationIds.addAll(scopedNotifications.map { it.id })
            initializedNotifications = true
            return@LaunchedEffect
        }
        val newAlerts = scopedNotifications.filter { it.id !in seenNotificationIds }
        seenNotificationIds.addAll(newAlerts.map { it.id })
        val actionable = newAlerts.filter { alert ->
            if (alert.id in prefs.readNotificationIds || alert.senderUid == currentUserId) return@filter false
            val cat = NotificationCategory.fromRaw(alert.category)
            if (cat == NotificationCategory.LECTURE) {
                if (!prefs.liveAlertsEnabled) return@filter false
                val entityId = alert.targetEntityId.orEmpty()
                if (entityId.isNotBlank() && prefs.notifiedLiveLectureIds.any { it.startsWith("${entityId}_") }) {
                    return@filter false
                }
            }
            true
        }
        if (actionable.isNotEmpty() && prefs.notificationSoundEnabled) {
            UniCoreNotificationManager.playChimePreview(context)
        }
        if (prefs.systemNotificationsEnabled) {
            actionable
                .take(3)
                .forEach { alert ->
                    val prefixTitle = if (alert.isUrgent && !alert.title.contains("⚠")) {
                        "⚠️ ${alert.title}"
                    } else {
                        alert.title
                    }
                    UniCoreNotificationManager.showSystemNotification(
                        context = context,
                        notificationIdKey = alert.id,
                        title = prefixTitle,
                        body = alert.body,
                        soundEnabled = prefs.notificationSoundEnabled,
                        targetRoute = alert.targetRoute.orEmpty(),
                        targetEntityId = alert.targetEntityId.orEmpty(),
                        isUrgent = alert.isUrgent
                    )
                }
        }
    }

    LaunchedEffect(
        assignmentsState,
        userProfile?.completedAssignmentIds,
        userProfile?.departmentId,
        userProfile?.academicYear,
        userProfile?.sectionName,
        prefs.systemNotificationsEnabled,
        prefs.scheduledReminderIds
    ) {
        val list = (assignmentsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val completedIds = userProfile?.completedAssignmentIds?.toSet() ?: emptySet()
        val now = System.currentTimeMillis()
        list.forEach { assignment ->
            if (assignment.id in completedIds) {
                UniCoreNotificationManager.cancelAssignmentReminder24h(context, assignment.id)
                return@forEach
            }
            val inScope = AcademicScopeFilter.matchesStudentScope(
                userProfile = userProfile,
                userRole = userRole,
                itemDeptId = assignment.departmentId,
                itemDeptName = assignment.departmentName,
                itemYear = assignment.academicYear,
                itemSection = assignment.sectionName
            )
            if (prefs.systemNotificationsEnabled &&
                inScope &&
                assignment.dueAtMillis > now &&
                assignment.id !in prefs.scheduledReminderIds
            ) {
                val reminderBody = listOfNotNull(
                    assignment.courseTitle?.takeIf { it.isNotBlank() },
                    assignment.description.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank { strings.dueSoonBadge }
                UniCoreNotificationManager.scheduleAssignmentReminder24h(
                    context = context,
                    assignmentId = assignment.id,
                    title = "⏰ ${strings.dueSoonBadge}: ${assignment.title}",
                    body = reminderBody,
                    dueAtMillis = assignment.dueAtMillis,
                    nowMillis = now
                )
                prefsRepository.markReminderScheduled(assignment.id)
            }
        }
    }

    LaunchedEffect(
        scheduleItemsState,
        scheduleTimetableState.bundles,
        scheduleTimetableState.cachedAtMillis,
        lecturesState,
        userProfile?.departmentId,
        userProfile?.departmentName,
        userProfile?.academicYear,
        userProfile?.sectionName,
        userProfile?.sectionKey,
        prefs.systemNotificationsEnabled,
        prefs.lectureRemindersEnabled,
        prefs.liveAlertsEnabled,
        prefs.notificationSoundEnabled,
        prefs.language
    ) {
        val scheduleItems = (scheduleItemsState as? UiState.Success)?.data.orEmpty()
        val lectures = (lecturesState as? UiState.Success)?.data.orEmpty()
        val now = System.currentTimeMillis()
        val isArabic = prefs.language == AppLanguage.ARABIC
        val plan = ScheduleReminderPlanner.planForUser(
            userProfile = userProfile,
            userRole = userRole,
            scheduleItems = scheduleItems,
            timetableBundles = scheduleTimetableState.bundles,
            lectures = lectures,
            nowMillis = now,
            lectureRemindersEnabled = prefs.lectureRemindersEnabled,
            liveAlertsEnabled = prefs.liveAlertsEnabled,
            systemNotificationsEnabled = prefs.systemNotificationsEnabled,
            isArabic = isArabic
        )

        val updatedKeys = UniCoreNotificationManager.syncClassAndLiveReminders(
            context = context,
            previousKeys = prefs.scheduledClassReminderKeys,
            planned = plan.plannedReminders,
            soundEnabled = prefs.notificationSoundEnabled
        )
        if (updatedKeys != prefs.scheduledClassReminderKeys) {
            prefsRepository.replaceScheduledClassReminderKeys(updatedKeys)
        }

        if (prefs.systemNotificationsEnabled && prefs.liveAlertsEnabled) {
            plan.liveSessionsNowActive.forEach { liveLec ->
                if (liveLec.doctorId == currentUserId) return@forEach
                val dedupKey = ScheduleReminderPlanner.liveSessionDedupKey(liveLec)
                if (dedupKey !in prefs.notifiedLiveLectureIds) {
                    prefsRepository.markLiveLectureNotified(dedupKey)
                    val title = if (isArabic) {
                        "🔴 البث المباشر بدأ الآن: ${liveLec.title}"
                    } else {
                        "🔴 Live Broadcast Started: ${liveLec.title}"
                    }
                    val body = listOfNotNull(
                        liveLec.courseName.takeIf { it.isNotBlank() },
                        liveLec.doctorName.takeIf { it.isNotBlank() },
                        if (isArabic) "اضغط للانضمام الآن" else "Tap to join now"
                    ).joinToString(" • ")
                    UniCoreNotificationManager.showSystemNotification(
                        context = context,
                        notificationIdKey = "live_now_$dedupKey",
                        title = title,
                        body = body,
                        soundEnabled = prefs.notificationSoundEnabled,
                        targetRoute = "LIVE_LECTURES",
                        targetEntityId = liveLec.id,
                        isUrgent = true
                    )
                }
            }
        }
    }

    return unreadCount
}

@Composable
fun UniCoreSharedOverlayModals(
    currentUserId: String,
    userRole: UserRole,
    userProfile: UserProfile?,
    systemSettings: SystemSettings,
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    notificationsState: UiState<List<UniNotification>>,
    departments: List<AcademicDepartment>,
    showNotificationsSheet: Boolean,
    onDismissNotifications: () -> Unit,
    onSendAnnouncement: (
        title: String,
        body: String,
        category: NotificationCategory,
        deptId: String?,
        deptName: String?,
        year: String?,
        section: String?,
        isUrgent: Boolean,
        urgentType: String?
    ) -> Unit,
    onDeleteNotification: (String) -> Unit,
    onSelectNotification: (UniNotification) -> Unit,
    inAppPreviewFile: InAppFilePreview?,
    onDismissPreview: () -> Unit,
    onOpenPreviewExternal: (InAppFilePreview) -> Unit,
    activeLiveLecture: Lecture?,
    onRestartLectureRoom: (Lecture) -> Unit,
    onLeaveLiveLecture: () -> Unit,
    activeHostAttendanceSession: AttendanceSession?,
    activeHostSessionRecords: List<AttendanceRecord>,
    onRotateAttendanceToken: () -> Unit,
    onManualAddAttendance: (AttendanceSession, String, String, String) -> Unit,
    onEndAttendanceAndExport: (AttendanceSession, List<AttendanceRecord>) -> Unit,
    onDismissAttendanceDialog: () -> Unit
) {
    val scope = rememberCoroutineScope()

    if (inAppPreviewFile != null) {
        InAppFilePreviewDialog(
            preview = inAppPreviewFile,
            onDismiss = onDismissPreview,
            onOpenExternal = { onOpenPreviewExternal(inAppPreviewFile) }
        )
    }

    if (showNotificationsSheet) {
        NotificationsSheet(
            notificationsState = notificationsState,
            readIds = prefs.readNotificationIds,
            currentUserId = currentUserId,
            userRole = userRole,
            userProfile = userProfile,
            departments = departments,
            onDismiss = onDismissNotifications,
            onMarkRead = { notifId ->
                scope.launch { prefsRepository.markNotificationRead(notifId) }
            },
            onMarkAllRead = { ids ->
                scope.launch { prefsRepository.markAllNotificationsRead(ids) }
            },
            onSendAnnouncement = onSendAnnouncement,
            onDeleteNotification = onDeleteNotification,
            onSelectNotification = { notif ->
                onDismissNotifications()
                onSelectNotification(notif)
            },
            onPermissionResult = { granted ->
                scope.launch { prefsRepository.setSystemNotificationsEnabled(granted) }
            }
        )
    }

    activeLiveLecture?.let { liveLecture ->
        LiveLectureWebViewScreen(
            lecture = liveLecture,
            userName = userProfile?.displayName ?: "UniCore User",
            userRole = userRole,
            jitsiDomain = systemSettings.jitsiDomain,
            jitsiFallbackDomain = systemSettings.jitsiFallbackDomain,
            canRestartRoom = userRole != UserRole.STUDENT,
            onRestartRoom = onRestartLectureRoom,
            onLeave = onLeaveLiveLecture
        )
    }

    activeHostAttendanceSession?.let { activeSession ->
        HostAttendanceQrDialog(
            session = activeSession,
            records = activeHostSessionRecords,
            onRotateToken = onRotateAttendanceToken,
            onManualAdd = { code, name, status ->
                onManualAddAttendance(activeSession, code, name, status)
            },
            onEndAndExport = {
                onEndAttendanceAndExport(activeSession, activeHostSessionRecords)
            },
            onDismiss = onDismissAttendanceDialog
        )
    }
}
