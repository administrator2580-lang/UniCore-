package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.AuditLog
import com.example.data.model.Course
import com.example.data.model.RoleInvite
import com.example.data.model.StudentRosterEntry
import com.example.data.model.SupportMessage
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppThemeMode
import com.example.notifications.UniCoreNotificationManager
import com.example.security.ZeroCostQuotaManager
import com.example.ui.components.UniCoreCreditsBanner
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.UiState

@Composable
fun SecurityConsoleScreen(
    currentUserId: String,
    userRole: UserRole,
    userProfile: UserProfile?,
    systemSettings: SystemSettings,
    quotaSnapshot: ZeroCostQuotaManager.QuotaSnapshot,
    currentLanguage: AppLanguage,
    currentThemeMode: AppThemeMode,
    systemNotificationsEnabled: Boolean,
    notificationSoundEnabled: Boolean,
    auditLogsState: UiState<List<AuditLog>>,
    usersDirectoryState: UiState<List<UserProfile>>,
    roleInvitesState: UiState<List<RoleInvite>>,
    supportMessagesState: UiState<List<SupportMessage>>,
    departmentsState: UiState<List<AcademicDepartment>> = UiState.Success(emptyList()),
    coursesState: UiState<List<Course>> = UiState.Success(emptyList()),
    studentRosterState: UiState<List<StudentRosterEntry>> = UiState.Success(emptyList()),
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetSystemNotifications: (Boolean) -> Unit,
    onSetNotificationSound: (Boolean) -> Unit,
    onTestSound: () -> Unit,
    onOpenPlacementEditor: () -> Unit,
    onInviteAccount: (String, String, UserRole, List<String>, List<String>, List<String>) -> Unit,
    onRevokeInvite: (String) -> Unit,
    onPromoteUser: (UserProfile) -> Unit,
    onPromoteSuperAdmin: (UserProfile) -> Unit,
    onDemoteAdmin: (String) -> Unit,
    onDemoteSuperAdmin: (String) -> Unit,
    onPromoteDoctor: (UserProfile, List<String>, List<String>, List<String>) -> Unit = { _, _, _, _ -> },
    onUpdateDoctorScope: (UserProfile, List<String>, List<String>, List<String>) -> Unit = { _, _, _, _ -> },
    onDemoteDoctor: (String) -> Unit = {},
    onToggleAccountDisabled: (UserProfile, Boolean) -> Unit,
    onTimedBanUser: (UserProfile, Long, String) -> Unit,
    onDeleteUser: (UserProfile) -> Unit = {},
    onUpdateStudentPlacement: (UserProfile, String?, String, String, String, String?) -> Unit = { _, _, _, _, _, _ -> },
    onUpsertRosterEntry: (String, String, String?, String?, String?, String?) -> Unit = { _, _, _, _, _, _ -> },
    onImportRosterUri: (Uri) -> Unit = {},
    onDownloadRosterTemplate: () -> Unit = {},
    onUnlinkRosterClaim: (String) -> Unit = {},
    onDeleteRosterEntry: (String) -> Unit = {},
    onSendSupportMessage: (String, String, Uri?) -> Unit,
    onReplySupportMessage: (SupportMessage, String, Uri?) -> Unit,
    onDeleteSupportMessage: (SupportMessage) -> Unit = {},
    onUpdateSettings: (Long, Long, Boolean, Boolean, String?, String?, String?, Long, Long, Boolean, Long, String?, String?, String?, Boolean, List<String>) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val isAr = strings.language == AppLanguage.ARABIC
    var showAuditLogs by remember { mutableStateOf(false) }
    val departments = (departmentsState as? UiState.Success)?.data.orEmpty()
    val courses = (coursesState as? UiState.Success)?.data.orEmpty()

    var hasSystemPermission by remember {
        mutableStateOf(UniCoreNotificationManager.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSystemPermission = granted
        onSetSystemNotifications(granted)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile & Session Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = strings.navAccount,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(22.dp)
                                )
                            }
                            Text(
                                text = userProfile?.displayName ?: strings.appName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = when (userRole) {
                                    UserRole.SUPER_ADMIN -> strings.roleSuperAdmin
                                    UserRole.ADMIN -> strings.roleAdmin
                                    UserRole.DOCTOR -> if (isAr) "دكتور" else "Doctor"
                                    UserRole.STUDENT -> strings.roleStudent
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    val placementText = if (userRole == UserRole.DOCTOR) {
                        val depts = userProfile?.assignedDepartmentIds.orEmpty()
                            .mapNotNull { id -> departments.firstOrNull { it.id == id }?.name ?: id }
                        val yrs = userProfile?.assignedYears.orEmpty()
                        val crs = userProfile?.assignedCourseIds.orEmpty()
                            .mapNotNull { id -> courses.firstOrNull { it.id == id }?.title ?: id }
                        listOfNotNull(
                            depts.takeIf { it.isNotEmpty() }?.joinToString(", "),
                            yrs.takeIf { it.isNotEmpty() }?.joinToString(", "),
                            crs.takeIf { it.isNotEmpty() }?.joinToString(", ")
                        ).joinToString(" • ")
                    } else {
                        listOfNotNull(
                            userProfile?.departmentName?.takeIf { it.isNotBlank() },
                            userProfile?.academicYear?.takeIf { it.isNotBlank() },
                            userProfile?.sectionName?.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.School,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = strings.myAcademicInfoLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = placementText.ifBlank { strings.placementSubtitle },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            val isStudentLocked = userRole == UserRole.STUDENT && userProfile?.placementCompleted == true
                            if (!isStudentLocked) {
                                OutlinedButton(
                                    onClick = onOpenPlacementEditor,
                                    modifier = Modifier.testTag("edit_placement_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(strings.editPlacementAction)
                                }
                            } else {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.testTag("locked_placement_badge")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = strings.myAcademicInfoLabel,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(8.dp).size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "${strings.dailyWritesLabel}: ${quotaSnapshot.writesUsedToday} / ${quotaSnapshot.writesDailyCap}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { quotaSnapshot.writesRatio },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (userRole != UserRole.STUDENT) {
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = strings.signOutAction,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(strings.signOutAction)
                        }
                    }
                }
            }
        }

        // Language, Theme & Notifications Card (Visible to ALL roles)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.appearanceCardTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Language Switcher
                    Text(
                        text = strings.languageLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = currentLanguage == AppLanguage.ARABIC,
                            onClick = { onSetLanguage(AppLanguage.ARABIC) },
                            leadingIcon = {
                                Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("العربية") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lang_chip_ar")
                        )
                        FilterChip(
                            selected = currentLanguage == AppLanguage.ENGLISH,
                            onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                            leadingIcon = {
                                Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("English") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lang_chip_en")
                        )
                    }

                    // Theme Mode Selector
                    Text(
                        text = strings.themeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = currentThemeMode == AppThemeMode.SYSTEM,
                            onClick = { onSetThemeMode(AppThemeMode.SYSTEM) },
                            leadingIcon = {
                                Icon(Icons.Default.BrightnessAuto, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(strings.themeSystem) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_chip_system")
                        )
                        FilterChip(
                            selected = currentThemeMode == AppThemeMode.DARK,
                            onClick = { onSetThemeMode(AppThemeMode.DARK) },
                            leadingIcon = {
                                Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(strings.themeDark) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_chip_dark")
                        )
                        FilterChip(
                            selected = currentThemeMode == AppThemeMode.LIGHT,
                            onClick = { onSetThemeMode(AppThemeMode.LIGHT) },
                            leadingIcon = {
                                Icon(Icons.Default.LightMode, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(strings.themeLight) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_chip_light")
                        )
                    }

                    // Phone Notifications Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = strings.notificationsEnabledLabel,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Switch(
                            checked = systemNotificationsEnabled && hasSystemPermission,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled && !hasSystemPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSetSystemNotifications(wantEnabled)
                                }
                            },
                            modifier = Modifier.testTag("system_notifications_switch")
                        )
                    }

                    // Custom UniCore Notification Sound Toggle & Preview
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = strings.soundNotificationsLabel,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Switch(
                            checked = notificationSoundEnabled,
                            onCheckedChange = onSetNotificationSound,
                            modifier = Modifier.testTag("sound_notifications_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = onTestSound,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_sound_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(strings.testSoundAction)
                    }
                }
            }
        }

        // Tiered Support & Escalation Messaging (Student <-> Admin, Admin <-> Super Admin)
        item {
            SupportMessagingCard(
                userRole = userRole,
                currentUserId = currentUserId,
                messagesState = supportMessagesState,
                onSendMessage = onSendSupportMessage,
                onReplyMessage = onReplySupportMessage,
                onDeleteMessage = onDeleteSupportMessage
            )
        }

        // Accounts & Role Management (ADMIN + SUPER_ADMIN only; hidden from STUDENT and DOCTOR)
        if (userRole == UserRole.ADMIN || userRole == UserRole.SUPER_ADMIN) {
            item {
                AccountsManagementCard(
                    currentRole = userRole,
                    currentUserId = currentUserId,
                    usersState = usersDirectoryState,
                    invitesState = roleInvitesState,
                    departments = departments,
                    courses = courses,
                    onInviteAccount = onInviteAccount,
                    onRevokeInvite = onRevokeInvite,
                    onPromoteUser = onPromoteUser,
                    onPromoteSuperAdmin = onPromoteSuperAdmin,
                    onDemoteAdmin = onDemoteAdmin,
                    onDemoteSuperAdmin = onDemoteSuperAdmin,
                    onPromoteDoctor = onPromoteDoctor,
                    onUpdateDoctorScope = onUpdateDoctorScope,
                    onDemoteDoctor = onDemoteDoctor,
                    onToggleAccountDisabled = onToggleAccountDisabled,
                    onTimedBanUser = onTimedBanUser,
                    onDeleteUser = onDeleteUser,
                    onUpdateStudentPlacement = onUpdateStudentPlacement
                )
            }
        }

        // Student Code Roster Management (SUPER_ADMIN only)
        if (userRole == UserRole.SUPER_ADMIN) {
            item {
                StudentRosterManagementCard(
                    rosterState = studentRosterState,
                    departments = departments,
                    onUpsertRosterEntry = onUpsertRosterEntry,
                    onImportRosterUri = onImportRosterUri,
                    onDownloadRosterTemplate = onDownloadRosterTemplate,
                    onUnlinkRosterClaim = onUnlinkRosterClaim,
                    onDeleteRosterEntry = onDeleteRosterEntry
                )
            }
        }

        // Super Admin Policy Controls (SUPER_ADMIN only)
        if (userRole == UserRole.SUPER_ADMIN) {
            item {
                SuperAdminControlsCard(
                    settings = systemSettings,
                    onUpdateSettings = onUpdateSettings
                )
            }
        }

        // Collapsible Immutable Audit Logs (Strictly SUPER_ADMIN ONLY — hidden from Students & Regular Admins)
        if (userRole == UserRole.SUPER_ADMIN) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAuditLogs = !showAuditLogs }
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = strings.auditLogsTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = strings.auditLogsSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showAuditLogs) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = strings.auditLogsTitle
                        )
                    }
                }
            }

            if (showAuditLogs) {
                when (auditLogsState) {
                    is UiState.Loading -> item { Text(strings.loadingText) }
                    is UiState.Error -> item { ErrorBannerCard(auditLogsState.message) }
                    is UiState.Success -> {
                        items(auditLogsState.data, key = { it.id }) { log ->
                            AnimatedVisibility(visible = true) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = log.action,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = log.severity,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = when (log.severity) {
                                                    "CRITICAL", "HIGH" -> MaterialTheme.colorScheme.error
                                                    "WARN" -> MaterialTheme.colorScheme.tertiary
                                                    else -> MaterialTheme.colorScheme.secondary
                                                }
                                            )
                                        }
                                        Text(text = log.details, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "${log.actorLabel} • ${log.targetPath}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (systemSettings.showsCreditsAt("PROFILE")) {
            item(key = "profile_credits") {
                UniCoreCreditsBanner(
                    settings = systemSettings,
                    placement = "PROFILE",
                    animateTypewriterOnce = false
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuperAdminControlsCard(
    settings: SystemSettings,
    onUpdateSettings: (Long, Long, Boolean, Boolean, String?, String?, String?, Long, Long, Boolean, Long, String?, String?, String?, Boolean, List<String>) -> Unit
) {
    val strings = LocalAppStrings.current
    var aiEnabled by remember(settings.aiEnabled) { mutableStateOf(settings.aiEnabled) }
    var zeroCostLock by remember(settings.zeroCostLockActive) { mutableStateOf(settings.zeroCostLockActive) }
    var aiLimitText by remember(settings.dailyAiLimitPerUser) { mutableStateOf(settings.dailyAiLimitPerUser.toString()) }
    var writeLimitText by remember(settings.dailyWriteLimitPerUser) { mutableStateOf(settings.dailyWriteLimitPerUser.toString()) }
    var tutorialTitle by remember(settings.tutorialVideoTitle) { mutableStateOf(settings.tutorialVideoTitle.orEmpty()) }
    var tutorialUrl by remember(settings.tutorialVideoUrl) { mutableStateOf(settings.tutorialVideoUrl.orEmpty()) }
    var scheduleImportUrl by remember(settings.scheduleImportUrl) { mutableStateOf(settings.scheduleImportUrl.orEmpty()) }
    var pomodoroFocusText by remember(settings.pomodoroFocusMinutes) {
        mutableStateOf(settings.pomodoroFocusMinutes.coerceIn(1L, 180L).toString())
    }
    var pomodoroBreakText by remember(settings.pomodoroBreakMinutes) {
        mutableStateOf(settings.pomodoroBreakMinutes.coerceIn(1L, 60L).toString())
    }
    var showAttendanceInProgress by remember(settings.showAttendanceInProgress) {
        mutableStateOf(settings.showAttendanceInProgress)
    }
    var attendanceWeightText by remember(settings.progressAttendanceWeight) {
        mutableStateOf(settings.progressAttendanceWeight.coerceIn(0L, 60L).toString())
    }
    var footerDevelopedBy by remember(settings.footerDevelopedBy) { mutableStateOf(settings.footerDevelopedBy.orEmpty()) }
    var footerPoweredBy by remember(settings.footerPoweredBy) { mutableStateOf(settings.footerPoweredBy.orEmpty()) }
    var footerDirectedBy by remember(settings.footerDirectedBy) { mutableStateOf(settings.footerDirectedBy.orEmpty()) }
    var creditsTypewriterEnabled by remember(settings.creditsTypewriterEnabled) {
        mutableStateOf(settings.creditsTypewriterEnabled)
    }
    var creditsPlacements by remember(settings.creditsPlacements) {
        mutableStateOf(
            settings.creditsPlacements
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf("ALL") }
        )
    }

    val placementChoices = remember(strings) {
        listOf(
            "ALL" to strings.placementAllLabel,
            "LOGIN" to strings.placementLoginLabel,
            "HOME" to strings.placementHomeLabel,
            "COURSES" to strings.placementCoursesLabel,
            "CHALLENGES" to strings.placementChallengesLabel,
            "PROFILE" to strings.placementProfileLabel,
            "NONE" to strings.placementNoneLabel
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Text(strings.governanceTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.enableAiTutorSwitch, style = MaterialTheme.typography.bodyLarge)
                Switch(checked = aiEnabled, onCheckedChange = { aiEnabled = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.emergencyZeroCostLock, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = zeroCostLock, onCheckedChange = { zeroCostLock = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = aiLimitText,
                    onValueChange = { aiLimitText = it.filter(Char::isDigit) },
                    label = { Text(strings.aiCapPerDay) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = writeLimitText,
                    onValueChange = { writeLimitText = it.filter(Char::isDigit) },
                    label = { Text(strings.writesCapPerDay) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pomodoroFocusText,
                    onValueChange = { pomodoroFocusText = it.filter(Char::isDigit).take(3) },
                    label = { Text(strings.pomodoroFocusMinutesLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pomodoro_focus_minutes_input")
                )
                OutlinedTextField(
                    value = pomodoroBreakText,
                    onValueChange = { pomodoroBreakText = it.filter(Char::isDigit).take(2) },
                    label = { Text(strings.pomodoroBreakMinutesLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pomodoro_break_minutes_input")
                )
            }

            OutlinedTextField(
                value = tutorialTitle,
                onValueChange = { tutorialTitle = it },
                label = { Text(strings.editTutorialVideoTitle) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tutorial_video_title_input")
            )

            OutlinedTextField(
                value = tutorialUrl,
                onValueChange = { tutorialUrl = it },
                label = { Text(strings.editTutorialVideoUrl) },
                placeholder = { Text("https://youtu.be/...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tutorial_video_url_input")
            )

            OutlinedTextField(
                value = scheduleImportUrl,
                onValueChange = { scheduleImportUrl = it },
                label = { Text(strings.scheduleImportUrlLabel) },
                placeholder = { Text("https://docs.google.com/spreadsheets/...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_import_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.showAttendanceInProgressLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = showAttendanceInProgress,
                    onCheckedChange = { showAttendanceInProgress = it },
                    modifier = Modifier.testTag("show_attendance_progress_switch")
                )
            }

            if (showAttendanceInProgress) {
                OutlinedTextField(
                    value = attendanceWeightText,
                    onValueChange = { attendanceWeightText = it.filter(Char::isDigit).take(2) },
                    label = { Text(strings.progressAttendanceWeightLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("progress_attendance_weight_input")
                )
            }

            OutlinedTextField(
                value = footerDevelopedBy,
                onValueChange = { footerDevelopedBy = it },
                label = { Text(strings.footerDevelopedByLabel) },
                placeholder = { Text("Developed by ...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("footer_developed_by_input")
            )

            OutlinedTextField(
                value = footerPoweredBy,
                onValueChange = { footerPoweredBy = it },
                label = { Text(strings.footerPoweredByLabel) },
                placeholder = { Text("UniCore Academic Platform") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("footer_powered_by_input")
            )

            OutlinedTextField(
                value = footerDirectedBy,
                onValueChange = { footerDirectedBy = it },
                label = { Text(strings.footerDirectedByLabel) },
                placeholder = { Text("Faculty & UniCore Engineering") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("footer_directed_by_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.creditsTypewriterLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = creditsTypewriterEnabled,
                    onCheckedChange = { creditsTypewriterEnabled = it },
                    modifier = Modifier.testTag("credits_typewriter_switch")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.creditsPlacementsLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    placementChoices.forEach { (key, label) ->
                        val isSelected = key in creditsPlacements
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                creditsPlacements = when (key) {
                                    "ALL" -> listOf("ALL")
                                    "NONE" -> listOf("NONE")
                                    else -> {
                                        val cleaned = creditsPlacements.filterNot { it == "ALL" || it == "NONE" }.toMutableList()
                                        if (key in cleaned) cleaned.remove(key) else cleaned.add(key)
                                        if (cleaned.isEmpty()) listOf("NONE") else cleaned
                                    }
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("credits_placement_$key")
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onUpdateSettings(
                        aiLimitText.toLongOrNull() ?: 20L,
                        writeLimitText.toLongOrNull() ?: 100L,
                        aiEnabled,
                        zeroCostLock,
                        tutorialUrl.trim().ifBlank { null },
                        tutorialTitle.trim().ifBlank { null },
                        scheduleImportUrl.trim().ifBlank { null },
                        (pomodoroFocusText.toLongOrNull() ?: 25L).coerceIn(1L, 180L),
                        (pomodoroBreakText.toLongOrNull() ?: 5L).coerceIn(1L, 60L),
                        showAttendanceInProgress,
                        (attendanceWeightText.toLongOrNull() ?: 25L).coerceIn(0L, 60L),
                        footerDevelopedBy.trim().ifBlank { null },
                        footerPoweredBy.trim().ifBlank { null },
                        footerDirectedBy.trim().ifBlank { null },
                        creditsTypewriterEnabled,
                        creditsPlacements
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_super_admin_settings")
            ) {
                Text(strings.savePolicyButton)
            }
        }
    }
}
