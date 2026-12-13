package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.NotificationCategory
import com.example.data.model.NotificationScopeFilter
import com.example.data.model.UniNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.notifications.UniCoreNotificationManager
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationsSheet(
    notificationsState: UiState<List<UniNotification>>,
    readIds: Set<String>,
    currentUserId: String,
    userRole: UserRole,
    userProfile: UserProfile?,
    departments: List<AcademicDepartment>,
    onDismiss: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: (List<String>) -> Unit,
    onSendAnnouncement: (
        title: String,
        body: String,
        category: NotificationCategory,
        targetDeptId: String?,
        targetDeptName: String?,
        targetYear: String?,
        targetSection: String?,
        isUrgent: Boolean,
        urgentType: String?
    ) -> Unit,
    onDeleteNotification: (String) -> Unit = {},
    onSelectNotification: (UniNotification) -> Unit = { onMarkRead(it.id) },
    onPermissionResult: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var hasSystemPermission by remember {
        mutableStateOf(UniCoreNotificationManager.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSystemPermission = granted
        onPermissionResult(granted)
    }

    val composerDepartments = remember(departments, userRole, userProfile) {
        if (userRole != UserRole.DOCTOR) departments
        else {
            val assignedDepts = userProfile?.assignedDepartmentIds.orEmpty().toSet()
            val assignedYears = userProfile?.assignedYears.orEmpty()
            departments
                .filter { assignedDepts.isEmpty() || it.id in assignedDepts }
                .map { dept ->
                    if (assignedYears.isEmpty()) dept
                    else dept.copy(years = dept.years.filter { yr -> assignedYears.any { it.equals(yr, ignoreCase = true) } })
                }
        }
    }

    var showComposer by remember { mutableStateOf(false) }
    var notifTitle by remember { mutableStateOf("") }
    var notifBody by remember { mutableStateOf("") }
    var isUrgentAlert by remember { mutableStateOf(false) }
    var selectedUrgentReason by remember { mutableStateOf("TIME_CHANGE") }
    var targetDeptId by remember(userRole, composerDepartments) {
        mutableStateOf(
            if (userRole == UserRole.DOCTOR) {
                userProfile?.assignedDepartmentIds?.firstOrNull() ?: composerDepartments.firstOrNull()?.id
            } else null
        )
    }
    var targetYear by remember(userRole, userProfile) {
        mutableStateOf(
            if (userRole == UserRole.DOCTOR) userProfile?.assignedYears?.firstOrNull() else null
        )
    }
    var targetSection by remember { mutableStateOf("") }
    val selectedDept = composerDepartments.firstOrNull { it.id == targetDeptId }

    val scopedNotifications = remember(notificationsState, currentUserId, userProfile, userRole) {
        (notificationsState as? UiState.Success)?.data.orEmpty().filter { item ->
            NotificationScopeFilter.matches(item, currentUserId, userProfile, userRole)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.notificationsTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                val currentIds = scopedNotifications.map { it.id }
                if (currentIds.any { it !in readIds }) {
                    TextButton(
                        onClick = { onMarkAllRead(currentIds) },
                        modifier = Modifier.testTag("mark_all_notifications_read")
                    ) {
                        Text(strings.markAllRead)
                    }
                }
            }

            if (!hasSystemPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                OutlinedButton(
                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enable_system_notifications_button")
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(strings.enableSystemNotifications)
                }
            }

            if (userRole != UserRole.STUDENT) {
                OutlinedButton(
                    onClick = { showComposer = !showComposer },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_send_notification_composer")
                ) {
                    Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(strings.sendNotificationTitle)
                }

                if (showComposer) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (isUrgentAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.urgentAlertToggleLabel,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Switch(
                                    checked = isUrgentAlert,
                                    onCheckedChange = { isUrgentAlert = it },
                                    modifier = Modifier.testTag("urgent_alert_switch")
                                )
                            }
                            if (isUrgentAlert) {
                                val reasonOptions = listOf(
                                    "TIME_CHANGE" to strings.urgentReasonTimeChange,
                                    "ROOM_CHANGE" to strings.urgentReasonRoomChange,
                                    "CANCELLED" to strings.urgentReasonCancelled,
                                    "LIVE_STARTED" to strings.urgentReasonLiveStarted,
                                    "CUSTOM" to strings.urgentReasonCustom
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    reasonOptions.forEach { (code, label) ->
                                        FilterChip(
                                            selected = selectedUrgentReason == code,
                                            onClick = {
                                                selectedUrgentReason = code
                                                if (notifTitle.isBlank()) {
                                                    notifTitle = label
                                                }
                                            },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = notifTitle,
                                onValueChange = { notifTitle = it },
                                label = { Text(strings.notificationTitleLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = notifBody,
                                onValueChange = { notifBody = it },
                                label = { Text(strings.notificationBodyLabel) },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = strings.targetAudienceLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            DepartmentYearPickerBlock(
                                departments = composerDepartments,
                                selectedDeptId = targetDeptId,
                                selectedYear = targetYear,
                                onSelectDept = { targetDeptId = it?.id; targetYear = null },
                                onSelectYear = { targetYear = it }
                            )
                            OutlinedTextField(
                                value = targetSection,
                                onValueChange = { targetSection = it },
                                label = { Text("${strings.sectionLabel} (${strings.allSectionsOption})") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            val targetSummary = listOfNotNull(
                                selectedDept?.name,
                                targetYear,
                                targetSection.trim().ifBlank { null }
                            ).joinToString(" • ").ifBlank { strings.sendToAllLabel }
                            Button(
                                onClick = {
                                    if (notifTitle.isNotBlank() && notifBody.isNotBlank()) {
                                        val category = when {
                                            isUrgentAlert && selectedUrgentReason == "LIVE_STARTED" -> NotificationCategory.LECTURE
                                            else -> NotificationCategory.ANNOUNCEMENT
                                        }
                                        onSendAnnouncement(
                                            notifTitle,
                                            notifBody,
                                            category,
                                            selectedDept?.id,
                                            selectedDept?.name,
                                            targetYear ?: "ALL",
                                            targetSection.trim().ifBlank { null },
                                            isUrgentAlert,
                                            if (isUrgentAlert) selectedUrgentReason else null
                                        )
                                        notifTitle = ""
                                        notifBody = ""
                                        if (userRole != UserRole.DOCTOR) {
                                            targetDeptId = null
                                            targetYear = null
                                        }
                                        targetSection = ""
                                        isUrgentAlert = false
                                        showComposer = false
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("send_notification_submit")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("${strings.sendAction} ($targetSummary)")
                            }
                        }
                    }
                }
            }

            when (notificationsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> ErrorBannerCard(notificationsState.message)
                is UiState.Success -> {
                    if (scopedNotifications.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Default.Notifications,
                            title = strings.noNotificationsTitle,
                            subtitle = strings.noNotificationsSub
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.height(340.dp)
                        ) {
                            items(scopedNotifications, key = { it.id }) { item ->
                                val isUnread = item.id !in readIds
                                val cat = NotificationCategory.fromRaw(item.category)
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onMarkRead(item.id)
                                            onSelectNotification(item)
                                        },
                                    colors = CardDefaults.cardColors(
                                        containerColor = when {
                                            item.isUrgent -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                                            isUnread -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                        }
                                    ),
                                    border = BorderStroke(
                                        width = if (item.isUrgent) 1.5.dp else 1.dp,
                                        color = when {
                                            item.isUrgent -> MaterialTheme.colorScheme.error
                                            isUnread -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Icon(
                                                imageVector = when (cat) {
                                                    NotificationCategory.COURSE -> Icons.Default.School
                                                    NotificationCategory.QUIZ -> Icons.Default.Quiz
                                                    NotificationCategory.GRADE -> Icons.Default.CheckCircle
                                                    NotificationCategory.ROLE -> Icons.Default.AdminPanelSettings
                                                    NotificationCategory.SECURITY -> Icons.Default.Security
                                                    NotificationCategory.ANNOUNCEMENT -> Icons.Default.Campaign
                                                    NotificationCategory.ASSIGNMENT -> Icons.Default.Assignment
                                                    NotificationCategory.LECTURE -> Icons.Default.Videocam
                                                    NotificationCategory.CHALLENGE -> Icons.Default.EmojiEvents
                                                },
                                                contentDescription = cat.name,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier
                                                    .padding(8.dp)
                                                    .size(20.dp)
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    if (isUnread) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(MaterialTheme.colorScheme.primary)
                                                        )
                                                    }
                                                    if (userRole == UserRole.SUPER_ADMIN) {
                                                        IconButton(
                                                            onClick = { onDeleteNotification(item.id) },
                                                            modifier = Modifier
                                                                .size(36.dp)
                                                                .testTag("delete_notification_${item.id}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Delete,
                                                                contentDescription = strings.deleteLabel,
                                                                tint = MaterialTheme.colorScheme.error,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                text = item.body,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val scopeTargetLabel = listOfNotNull(
                                                item.targetDepartmentName?.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) },
                                                item.targetYear?.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) },
                                                item.targetSection?.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                                            ).joinToString(" • ")
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (item.isUrgent) {
                                                    val reasonText = when (item.urgentType) {
                                                        "TIME_CHANGE" -> strings.urgentReasonTimeChange
                                                        "ROOM_CHANGE" -> strings.urgentReasonRoomChange
                                                        "CANCELLED" -> strings.urgentReasonCancelled
                                                        "LIVE_STARTED" -> strings.urgentReasonLiveStarted
                                                        else -> strings.urgentAlertBadge
                                                    }
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                        shape = MaterialTheme.shapes.small
                                                    ) {
                                                        Text(
                                                            text = "⚠️ $reasonText",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = item.senderName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (scopeTargetLabel.isNotBlank()) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                                        shape = MaterialTheme.shapes.small
                                                    ) {
                                                        Text(
                                                            text = scopeTargetLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
