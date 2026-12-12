package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicSection
import com.example.data.model.Course
import com.example.data.model.InviteStatus
import com.example.data.model.RoleInvite
import com.example.data.model.StudentRosterEntry
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsManagementCard(
    currentRole: UserRole,
    currentUserId: String,
    usersState: UiState<List<UserProfile>>,
    invitesState: UiState<List<RoleInvite>>,
    departments: List<AcademicDepartment> = emptyList(),
    academicSections: List<AcademicSection> = emptyList(),
    courses: List<Course> = emptyList(),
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
    onUpdateStudentPlacement: (UserProfile, String?, String, String, String, String?) -> Unit = { _, _, _, _, _, _ -> }
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var showInviteDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var banTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var deleteTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var doctorScopeTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var studentPlacementTargetUser by remember { mutableStateOf<UserProfile?>(null) }

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val filteredUsers = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users
        else {
            val q = searchQuery.trim()
            users.filter {
                it.displayName.contains(q, ignoreCase = true) ||
                    (it.studentCode?.contains(q, ignoreCase = true) == true)
            }
        }
    }
    val invites = (invitesState as? UiState.Success)?.data.orEmpty()
    val nowMillis = remember(users) { System.currentTimeMillis() }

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
                        Icons.Default.ManageAccounts,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.accountsSectionTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (currentRole == UserRole.SUPER_ADMIN) {
                    Button(
                        onClick = { showInviteDialog = true },
                        modifier = Modifier.testTag("add_account_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(strings.addAccountAction)
                    }
                }
            }

            Text(
                text = if (currentRole == UserRole.SUPER_ADMIN) {
                    strings.accountsSectionSub
                } else {
                    strings.roleSuperAdminOnlyNote
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Invites List
            if (invites.isNotEmpty()) {
                Text(
                    text = "${strings.pendingInvitesTitle} (${invites.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                invites.forEach { invite ->
                    val status = InviteStatus.fromRaw(invite.status)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${invite.displayNameHint} • ${invite.assignedRole}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${invite.email} • ${if (status == InviteStatus.PENDING) strings.pendingStatus else strings.claimedStatus}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val inviteScopeText = formatScopeSummary(
                                    deptIds = invite.assignedDepartmentIds,
                                    years = invite.assignedYears,
                                    courseIds = invite.assignedCourseIds,
                                    departments = departments,
                                    courses = courses,
                                    isAr = isAr
                                )
                                if (invite.assignedRole.equals("DOCTOR", ignoreCase = true) && inviteScopeText.isNotBlank()) {
                                    Text(
                                        text = inviteScopeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (currentRole == UserRole.SUPER_ADMIN) {
                                IconButton(onClick = { onRevokeInvite(invite.email) }) {
                                    Icon(Icons.Default.Delete, contentDescription = strings.revokeInvite)
                                }
                            }
                        }
                    }
                }
            }

            // Registered Users List
            Text(
                text = "${strings.registeredUsersTitle} (${users.size})",
                style = MaterialTheme.typography.titleMedium
            )

            if (users.size > 3) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text(strings.searchUsersHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            filteredUsers.forEach { user ->
                val roleEnum = UserRole.fromRaw(user.role)
                val isTimedBanned = user.banUntilMillis > nowMillis
                val canTimedBan = (currentRole == UserRole.SUPER_ADMIN && user.userId != currentUserId && roleEnum != UserRole.SUPER_ADMIN) ||
                    (currentRole == UserRole.ADMIN && roleEnum == UserRole.STUDENT && user.userId != currentUserId)
                val canManageDoctorRole = currentRole == UserRole.SUPER_ADMIN &&
                    user.userId != currentUserId &&
                    roleEnum in listOf(UserRole.STUDENT, UserRole.DOCTOR)

                Surface(
                    color = if (user.accountDisabled || isTimedBanned) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when (roleEnum) {
                                        UserRole.SUPER_ADMIN -> strings.roleSuperAdmin
                                        UserRole.ADMIN -> strings.roleAdmin
                                        UserRole.DOCTOR -> if (isAr) "دكتور" else "Doctor"
                                        UserRole.STUDENT -> strings.roleStudent
                                    } + " • AI ${user.aiCallsToday} • Sync ${user.writesToday}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val placementSummary = listOfNotNull(
                                    user.studentCode?.takeIf { it.isNotBlank() }?.let { "#$it" },
                                    user.departmentName?.takeIf { it.isNotBlank() },
                                    user.academicYear?.takeIf { it.isNotBlank() },
                                    user.sectionName?.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (placementSummary.isNotBlank()) {
                                    Text(
                                        text = placementSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (roleEnum == UserRole.DOCTOR) {
                                    val doctorScopeText = formatScopeSummary(
                                        deptIds = user.assignedDepartmentIds,
                                        years = user.assignedYears,
                                        courseIds = user.assignedCourseIds,
                                        departments = departments,
                                        courses = courses,
                                        isAr = isAr
                                    )
                                    Text(
                                        text = doctorScopeText.ifBlank {
                                            if (isAr) "نطاق التدريس: غير محدد" else "Teaching scope: Unassigned"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                if (isTimedBanned) {
                                    val formatted = remember(user.banUntilMillis) {
                                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                            .format(Date(user.banUntilMillis))
                                    }
                                    Text(
                                        text = "${strings.bannedUntilBody} $formatted" +
                                            if (user.banReason.isNotBlank()) " (${user.banReason})" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Surface(
                                color = if (user.accountDisabled || isTimedBanned) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                shape = MaterialTheme.shapes.extraSmall
                            ) {
                                Text(
                                    text = when {
                                        user.accountDisabled -> strings.accountStatusDisabled
                                        isTimedBanned -> strings.banUserAction
                                        else -> strings.accountStatusActive
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (user.accountDisabled || isTimedBanned) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if ((currentRole == UserRole.SUPER_ADMIN && user.userId != currentUserId) || canTimedBan || canManageDoctorRole) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (canManageDoctorRole) {
                                    if (roleEnum == UserRole.STUDENT) {
                                        OutlinedButton(
                                            onClick = { doctorScopeTargetUser = user },
                                            modifier = Modifier.testTag("promote_doctor_${user.userId}")
                                        ) {
                                            Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(if (isAr) "تعيين كدكتور" else "Assign Doctor")
                                        }
                                    } else if (roleEnum == UserRole.DOCTOR) {
                                        OutlinedButton(
                                            onClick = { doctorScopeTargetUser = user },
                                            modifier = Modifier.testTag("edit_doctor_scope_${user.userId}")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(if (isAr) "تعديل نطاق الدكتور" else "Edit Doctor Scope")
                                        }
                                        OutlinedButton(
                                            onClick = { onDemoteDoctor(user.userId) },
                                            modifier = Modifier.testTag("demote_doctor_${user.userId}")
                                        ) {
                                            Text(strings.demoteToStudent)
                                        }
                                    }
                                }

                                if (currentRole == UserRole.SUPER_ADMIN && user.userId != currentUserId) {
                                    when (roleEnum) {
                                        UserRole.STUDENT -> {
                                            OutlinedButton(
                                                onClick = { studentPlacementTargetUser = user },
                                                modifier = Modifier.testTag("edit_student_placement_${user.userId}")
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text(strings.editStudentPlacementAction)
                                            }
                                            OutlinedButton(
                                                onClick = { onPromoteUser(user) },
                                                modifier = Modifier.testTag("promote_admin_${user.userId}")
                                            ) {
                                                Text(strings.promoteToAdmin)
                                            }
                                            OutlinedButton(
                                                onClick = { onPromoteSuperAdmin(user) },
                                                modifier = Modifier.testTag("promote_super_${user.userId}")
                                            ) {
                                                Text(strings.promoteToSuperAdmin)
                                            }
                                        }
                                        UserRole.DOCTOR -> {
                                            OutlinedButton(
                                                onClick = { onPromoteUser(user) },
                                                modifier = Modifier.testTag("promote_admin_${user.userId}")
                                            ) {
                                                Text(strings.promoteToAdmin)
                                            }
                                        }
                                        UserRole.ADMIN -> {
                                            OutlinedButton(
                                                onClick = { onPromoteSuperAdmin(user) },
                                                modifier = Modifier.testTag("promote_super_${user.userId}")
                                            ) {
                                                Text(strings.promoteToSuperAdmin)
                                            }
                                            OutlinedButton(
                                                onClick = { onDemoteAdmin(user.userId) },
                                                modifier = Modifier.testTag("demote_student_${user.userId}")
                                            ) {
                                                Text(strings.demoteToStudent)
                                            }
                                        }
                                        UserRole.SUPER_ADMIN -> {
                                            OutlinedButton(
                                                onClick = { onDemoteSuperAdmin(user.userId) },
                                                modifier = Modifier.testTag("demote_admin_${user.userId}")
                                            ) {
                                                Text(strings.demoteToAdmin)
                                            }
                                        }
                                    }

                                    if (roleEnum != UserRole.SUPER_ADMIN) {
                                        val nextDisabled = !user.accountDisabled
                                        OutlinedButton(
                                            onClick = { onToggleAccountDisabled(user, nextDisabled) },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = if (nextDisabled) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.secondary
                                                }
                                            ),
                                            modifier = Modifier.testTag("toggle_account_disabled_${user.userId}")
                                        ) {
                                            Icon(
                                                imageVector = if (nextDisabled) Icons.Default.Block else Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.size(4.dp))
                                            Text(if (nextDisabled) strings.disableAccountAction else strings.enableAccountAction)
                                        }
                                    }
                                }

                                if (canTimedBan) {
                                    if (isTimedBanned) {
                                        OutlinedButton(
                                            onClick = { onTimedBanUser(user, 0L, "") },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.secondary
                                            ),
                                            modifier = Modifier.testTag("unban_user_${user.userId}")
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(strings.unbanUserAction)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { banTargetUser = user },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            modifier = Modifier.testTag("timed_ban_${user.userId}")
                                        ) {
                                            Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(strings.banUserAction)
                                        }
                                    }
                                }

                                if (currentRole == UserRole.SUPER_ADMIN && user.userId != currentUserId) {
                                    OutlinedButton(
                                        onClick = { deleteTargetUser = user },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.testTag("delete_account_${user.userId}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(strings.deleteAccountAction)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        AddAccountDialog(
            isSuperAdmin = currentRole == UserRole.SUPER_ADMIN,
            departments = departments,
            courses = courses,
            onDismiss = { showInviteDialog = false },
            onConfirm = { email, nameHint, role, deptIds, years, courseIds ->
                onInviteAccount(email, nameHint, role, deptIds, years, courseIds)
                showInviteDialog = false
            }
        )
    }

    val scopeTarget = doctorScopeTargetUser
    if (scopeTarget != null) {
        DoctorScopeDialog(
            targetUser = scopeTarget,
            departments = departments,
            courses = courses,
            onDismiss = { doctorScopeTargetUser = null },
            onConfirm = { deptIds, years, courseIds ->
                if (UserRole.fromRaw(scopeTarget.role) == UserRole.DOCTOR) {
                    onUpdateDoctorScope(scopeTarget, deptIds, years, courseIds)
                } else {
                    onPromoteDoctor(scopeTarget, deptIds, years, courseIds)
                }
                doctorScopeTargetUser = null
            }
        )
    }

    val targetBan = banTargetUser
    if (targetBan != null) {
        TimedBanDialog(
            targetUser = targetBan,
            onDismiss = { banTargetUser = null },
            onConfirm = { minutes, reason ->
                onTimedBanUser(targetBan, minutes, reason)
                banTargetUser = null
            }
        )
    }

    val placementTarget = studentPlacementTargetUser
    if (placementTarget != null) {
        EditStudentPlacementDialog(
            targetUser = placementTarget,
            departments = departments,
            academicSections = academicSections,
            onDismiss = { studentPlacementTargetUser = null },
            onConfirm = { deptId, deptName, year, section, code ->
                onUpdateStudentPlacement(placementTarget, deptId, deptName, year, section, code)
                studentPlacementTargetUser = null
            }
        )
    }

    val targetDelete = deleteTargetUser
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTargetUser = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(strings.deleteAccountConfirmTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${targetDelete.displayName} (${targetDelete.role})", fontWeight = FontWeight.Bold)
                    Text(strings.deleteAccountConfirmBody)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteUser(targetDelete)
                        deleteTargetUser = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_account")
                ) {
                    Text(strings.deleteAccountAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetUser = null }) {
                    Text(strings.cancelAction)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimedBanDialog(
    targetUser: UserProfile,
    onDismiss: () -> Unit,
    onConfirm: (Long, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var durationMinutes by remember { mutableLongStateOf(60L) }
    var customMinutesText by remember { mutableStateOf("60") }
    var reason by remember { mutableStateOf("") }

    val presets = listOf(
        60L to "1h",
        360L to "6h",
        1440L to "24h",
        4320L to "3d",
        10080L to "7d",
        43200L to "30d"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.timedBanTitle}: ${targetUser.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEach { (mins, label) ->
                        FilterChip(
                            selected = durationMinutes == mins,
                            onClick = {
                                durationMinutes = mins
                                customMinutesText = mins.toString()
                            },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(6)
                        customMinutesText = digits
                        durationMinutes = digits.toLongOrNull() ?: 0L
                    },
                    label = { Text(strings.durationLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ban_duration_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(strings.banReasonLabel) },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("ban_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(durationMinutes.coerceAtLeast(1L), reason) },
                enabled = durationMinutes > 0L,
                modifier = Modifier.testTag("confirm_timed_ban")
            ) {
                Text(strings.banUserAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAccountDialog(
    isSuperAdmin: Boolean,
    departments: List<AcademicDepartment>,
    courses: List<Course>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, UserRole, List<String>, List<String>, List<String>) -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var email by remember { mutableStateOf("") }
    var nameHint by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.STUDENT) }
    var selectedDeptIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedYears by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedCourseIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val hasDoctorScope = selectedRole != UserRole.DOCTOR ||
        selectedDeptIds.isNotEmpty() || selectedYears.isNotEmpty() || selectedCourseIds.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addAccountAction) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = nameHint,
                    onValueChange = { nameHint = it },
                    label = { Text(strings.inviteNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_name_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(strings.inviteEmailLabel) },
                    placeholder = { Text("student@gmail.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_email_input")
                )
                Text(text = strings.selectRoleLabel, style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedRole == UserRole.STUDENT,
                        onClick = { selectedRole = UserRole.STUDENT },
                        label = { Text(strings.roleStudent) }
                    )
                    FilterChip(
                        selected = selectedRole == UserRole.DOCTOR,
                        onClick = { selectedRole = UserRole.DOCTOR },
                        label = { Text(if (isAr) "دكتور" else "Doctor") },
                        modifier = Modifier.testTag("invite_doctor_chip")
                    )
                    if (isSuperAdmin) {
                        FilterChip(
                            selected = selectedRole == UserRole.ADMIN,
                            onClick = { selectedRole = UserRole.ADMIN },
                            label = { Text(strings.roleAdmin) }
                        )
                        FilterChip(
                            selected = selectedRole == UserRole.SUPER_ADMIN,
                            onClick = { selectedRole = UserRole.SUPER_ADMIN },
                            label = { Text(strings.roleSuperAdmin) },
                            modifier = Modifier.testTag("invite_super_admin_chip")
                        )
                    }
                }

                if (selectedRole == UserRole.DOCTOR) {
                    DoctorScopePickerContent(
                        departments = departments,
                        courses = courses,
                        selectedDeptIds = selectedDeptIds,
                        selectedYears = selectedYears,
                        selectedCourseIds = selectedCourseIds,
                        onToggleDept = { id ->
                            selectedDeptIds = if (id in selectedDeptIds) selectedDeptIds - id else selectedDeptIds + id
                        },
                        onToggleYear = { yr ->
                            selectedYears = if (yr in selectedYears) selectedYears - yr else selectedYears + yr
                        },
                        onToggleCourse = { cid ->
                            selectedCourseIds = if (cid in selectedCourseIds) selectedCourseIds - cid else selectedCourseIds + cid
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        email,
                        nameHint,
                        selectedRole,
                        if (selectedRole == UserRole.DOCTOR) selectedDeptIds else emptyList(),
                        if (selectedRole == UserRole.DOCTOR) selectedYears else emptyList(),
                        if (selectedRole == UserRole.DOCTOR) selectedCourseIds else emptyList()
                    )
                },
                enabled = email.isNotBlank() && nameHint.isNotBlank() && hasDoctorScope,
                modifier = Modifier.testTag("confirm_add_account")
            ) {
                Text(strings.addAccountAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@Composable
private fun DoctorScopeDialog(
    targetUser: UserProfile,
    departments: List<AcademicDepartment>,
    courses: List<Course>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>, List<String>, List<String>) -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var selectedDeptIds by remember(targetUser.userId) { mutableStateOf(targetUser.assignedDepartmentIds) }
    var selectedYears by remember(targetUser.userId) { mutableStateOf(targetUser.assignedYears) }
    var selectedCourseIds by remember(targetUser.userId) { mutableStateOf(targetUser.assignedCourseIds) }
    val hasScope = selectedDeptIds.isNotEmpty() || selectedYears.isNotEmpty() || selectedCourseIds.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isAr) "نطاق صلاحيات الدكتور: ${targetUser.displayName}"
                else "Doctor Scope: ${targetUser.displayName}"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DoctorScopePickerContent(
                    departments = departments,
                    courses = courses,
                    selectedDeptIds = selectedDeptIds,
                    selectedYears = selectedYears,
                    selectedCourseIds = selectedCourseIds,
                    onToggleDept = { id ->
                        selectedDeptIds = if (id in selectedDeptIds) selectedDeptIds - id else selectedDeptIds + id
                    },
                    onToggleYear = { yr ->
                        selectedYears = if (yr in selectedYears) selectedYears - yr else selectedYears + yr
                    },
                    onToggleCourse = { cid ->
                        selectedCourseIds = if (cid in selectedCourseIds) selectedCourseIds - cid else selectedCourseIds + cid
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedDeptIds, selectedYears, selectedCourseIds) },
                enabled = hasScope,
                modifier = Modifier.testTag("confirm_doctor_scope")
            ) {
                Text(if (isAr) "حفظ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoctorScopePickerContent(
    departments: List<AcademicDepartment>,
    courses: List<Course>,
    selectedDeptIds: List<String>,
    selectedYears: List<String>,
    selectedCourseIds: List<String>,
    onToggleDept: (String) -> Unit,
    onToggleYear: (String) -> Unit,
    onToggleCourse: (String) -> Unit
) {
    val isAr = LocalAppStrings.current.language == AppLanguage.ARABIC
    val allYears = remember(departments) {
        val fromDepts = departments.flatMap { it.years }.distinct()
        fromDepts.ifEmpty {
            listOf("الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة")
        }
    }

    Text(
        text = if (isAr) "اختر قسماً أو فرقة أو مادة واحدة على الأقل:" else "Select at least one department, year, or course:",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (departments.isNotEmpty()) {
        Text(
            text = if (isAr) "الأقسام المخصصة" else "Assigned Departments",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            departments.forEach { dept ->
                FilterChip(
                    selected = dept.id in selectedDeptIds,
                    onClick = { onToggleDept(dept.id) },
                    label = { Text(dept.name) }
                )
            }
        }
    }

    Text(
        text = if (isAr) "الفرق المخصصة" else "Assigned Academic Years",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        allYears.forEach { yr ->
            FilterChip(
                selected = yr in selectedYears,
                onClick = { onToggleYear(yr) },
                label = { Text(yr) }
            )
        }
    }

    if (courses.isNotEmpty()) {
        Text(
            text = if (isAr) "المواد المخصصة" else "Assigned Courses",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            courses.take(25).forEach { course ->
                FilterChip(
                    selected = course.id in selectedCourseIds,
                    onClick = { onToggleCourse(course.id) },
                    label = { Text(course.title) }
                )
            }
        }
    }
}

private fun formatScopeSummary(
    deptIds: List<String>,
    years: List<String>,
    courseIds: List<String>,
    departments: List<AcademicDepartment>,
    courses: List<Course>,
    isAr: Boolean
): String {
    val deptNames = deptIds.mapNotNull { id -> departments.firstOrNull { it.id == id }?.name ?: id }
    val courseNames = courseIds.mapNotNull { id -> courses.firstOrNull { it.id == id }?.title ?: id }
    val parts = buildList {
        if (deptNames.isNotEmpty()) add((if (isAr) "الأقسام: " else "Depts: ") + deptNames.joinToString(", "))
        if (years.isNotEmpty()) add((if (isAr) "الفرق: " else "Years: ") + years.joinToString(", "))
        if (courseNames.isNotEmpty()) add((if (isAr) "المواد: " else "Courses: ") + courseNames.joinToString(", "))
    }
    return parts.joinToString(" • ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentRosterManagementCard(
    rosterState: UiState<List<StudentRosterEntry>>,
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection> = emptyList(),
    onUpsertRosterEntry: (String, String, String?, String?, String?, String?) -> Unit,
    onImportRosterUri: (Uri) -> Unit,
    onDownloadRosterTemplate: () -> Unit,
    onUnlinkRosterClaim: (String) -> Unit,
    onDeleteRosterEntry: (String) -> Unit,
    onDeleteAllRosterEntries: () -> Unit = {},
    canDeleteRoster: Boolean = true
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var searchQuery by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<StudentRosterEntry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showConfirmDeleteAll by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportRosterUri(uri)
    }

    val entries = (rosterState as? UiState.Success)?.data.orEmpty()
    val filtered = remember(entries, searchQuery) {
        if (searchQuery.isBlank()) entries
        else {
            val q = searchQuery.trim()
            entries.filter {
                it.studentCode.contains(q, ignoreCase = true) ||
                    it.studentName.contains(q, ignoreCase = true) ||
                    (it.sectionName?.contains(q, ignoreCase = true) == true)
            }
        }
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "${strings.rosterManagementTitle} (${entries.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        filePicker.launch(
                            arrayOf(
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "text/csv",
                                "text/comma-separated-values",
                                "*/*"
                            )
                        )
                    },
                    modifier = Modifier.testTag("import_roster_excel_btn")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.importRosterAction)
                }

                OutlinedButton(
                    onClick = onDownloadRosterTemplate,
                    modifier = Modifier.testTag("download_roster_template_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.downloadRosterTemplateAction)
                }

                OutlinedButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_roster_entry_btn")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.addRosterEntryAction)
                }

                if (canDeleteRoster && entries.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showConfirmDeleteAll = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("clear_all_roster_btn")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (isAr) "مسح الكل" else "Clear All")
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text(if (isAr) "ابحث بالكود أو الاسم أو السكشن..." else "Search by code, name, or section...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (filtered.isEmpty()) {
                Text(
                    text = if (isAr) "لا توجد سجلات في كشف الطلاب بعد." else "No student roster entries yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                filtered.take(40).forEach { entry ->
                    val isClaimed = !entry.claimedByUid.isNullOrBlank()
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${entry.studentName} (#${entry.studentCode})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val sub = listOfNotNull(
                                        entry.departmentName?.takeIf { it.isNotBlank() },
                                        entry.academicYear?.takeIf { it.isNotBlank() },
                                        entry.sectionName?.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                Surface(
                                    color = if (isClaimed) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Text(
                                        text = if (isClaimed) strings.rosterClaimedByLabel else strings.rosterUnclaimedLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isClaimed) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(onClick = { editingEntry = entry }) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(strings.editCourseAction)
                                }
                                if (isClaimed) {
                                    OutlinedButton(onClick = { onUnlinkRosterClaim(entry.studentCode) }) {
                                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(strings.unlinkRosterClaimAction)
                                    }
                                }
                                if (canDeleteRoster) {
                                    OutlinedButton(
                                        onClick = { onDeleteRosterEntry(entry.studentCode) },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        )
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(strings.deleteLabel)
                                    }
                                }
                            }
                        }
                    }
                }
                if (filtered.size > 40) {
                    Text(
                        text = if (isAr) "يظهر أول 40 سجل فقط — استخدم البحث للوصول السريع." else "Showing first 40 entries — use search to filter.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showAddDialog || editingEntry != null) {
        UpsertRosterDialog(
            initialEntry = editingEntry,
            departments = departments,
            academicSections = academicSections,
            onDismiss = {
                showAddDialog = false
                editingEntry = null
            },
            onConfirm = { code, name, deptId, deptName, year, section ->
                onUpsertRosterEntry(code, name, deptId, deptName, year, section)
                showAddDialog = false
                editingEntry = null
            }
        )
    }

    if (showConfirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { showConfirmDeleteAll = false },
            title = {
                Text(if (isAr) "مسح جميع الأسماء والأكواد" else "Clear All Roster Entries")
            },
            text = {
                val countLabel = if (entries.size >= 150) "${entries.size}+" else "${entries.size}"
                Text(
                    if (isAr) {
                        "سيتم حذف جميع الأسماء والأكواد المسجلة في الكشف نهائياً ($countLabel سجل). هل تريد المتابعة؟"
                    } else {
                        "This will permanently delete all student names and codes ($countLabel entries) from the roster. Continue?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDeleteAll = false
                        onDeleteAllRosterEntries()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_all_roster_btn")
                ) {
                    Text(if (isAr) "مسح الكل نهائياً" else "Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDeleteAll = false }) {
                    Text(strings.cancelAction)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditStudentPlacementDialog(
    targetUser: UserProfile,
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (String?, String, String, String, String?) -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var selectedDeptId by remember(targetUser.userId) { mutableStateOf(targetUser.departmentId) }
    var deptName by remember(targetUser.userId) { mutableStateOf(targetUser.departmentName.orEmpty()) }
    var academicYear by remember(targetUser.userId) {
        mutableStateOf(targetUser.academicYear.orEmpty().ifBlank { "الفرقة الأولى" })
    }
    var sectionName by remember(targetUser.userId) { mutableStateOf(targetUser.sectionName.orEmpty()) }
    var studentCode by remember(targetUser.userId) { mutableStateOf(targetUser.studentCode.orEmpty()) }

    val availableYears = remember(selectedDeptId, departments) {
        departments.firstOrNull { it.id == selectedDeptId }?.years
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة")
    }
    val quickSections = remember(academicSections) {
        academicSections
            .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4") }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.editStudentPlacementAction}: ${targetUser.displayName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = studentCode,
                    onValueChange = { studentCode = it },
                    label = { Text(strings.studentCodeLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_edit_student_code_input")
                )
                if (departments.isNotEmpty()) {
                    Text(strings.placementDepartmentHint, style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        departments.forEach { dept ->
                            FilterChip(
                                selected = selectedDeptId == dept.id || deptName.equals(dept.name, ignoreCase = true),
                                onClick = {
                                    selectedDeptId = dept.id
                                    deptName = dept.name
                                },
                                label = { Text(dept.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = deptName,
                    onValueChange = {
                        deptName = it
                        selectedDeptId = departments.firstOrNull { d -> d.name.equals(it.trim(), ignoreCase = true) }?.id
                    },
                    label = { Text(strings.placementDepartmentHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(strings.placementYearHint, style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableYears.forEach { yr ->
                        FilterChip(
                            selected = academicYear == yr,
                            onClick = { academicYear = yr },
                            label = { Text(yr) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickSections.forEach { sec ->
                        FilterChip(
                            selected = sectionName == sec,
                            onClick = { sectionName = sec },
                            label = { Text(sec) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    label = { Text(strings.placementSectionHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_edit_student_section_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedDeptId,
                        deptName.trim(),
                        academicYear.trim(),
                        sectionName.trim(),
                        studentCode.trim().ifBlank { null }
                    )
                },
                enabled = deptName.isNotBlank() && academicYear.isNotBlank() && sectionName.isNotBlank(),
                modifier = Modifier.testTag("confirm_edit_student_placement")
            ) {
                Text(if (isAr) "حفظ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpsertRosterDialog(
    initialEntry: StudentRosterEntry?,
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?, String?, String?, String?) -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var studentCode by remember(initialEntry) { mutableStateOf(initialEntry?.studentCode.orEmpty()) }
    var studentName by remember(initialEntry) { mutableStateOf(initialEntry?.studentName.orEmpty()) }
    var selectedDeptId by remember(initialEntry) { mutableStateOf(initialEntry?.departmentId) }
    var deptName by remember(initialEntry) { mutableStateOf(initialEntry?.departmentName.orEmpty()) }
    var academicYear by remember(initialEntry) { mutableStateOf(initialEntry?.academicYear.orEmpty()) }
    var sectionName by remember(initialEntry) { mutableStateOf(initialEntry?.sectionName.orEmpty()) }

    val availableYears = remember(selectedDeptId, departments) {
        departments.firstOrNull { it.id == selectedDeptId }?.years
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة")
    }
    val quickSections = remember(academicSections) {
        academicSections
            .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4") }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialEntry == null) strings.addRosterEntryAction else strings.editStudentPlacementAction)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = studentCode,
                    onValueChange = { studentCode = it },
                    enabled = initialEntry == null,
                    label = { Text(strings.studentCodeLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("roster_code_input")
                )
                OutlinedTextField(
                    value = studentName,
                    onValueChange = { studentName = it },
                    label = { Text(strings.fullNameConfirmLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("roster_name_input")
                )
                if (departments.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        departments.forEach { dept ->
                            FilterChip(
                                selected = selectedDeptId == dept.id || deptName.equals(dept.name, ignoreCase = true),
                                onClick = {
                                    selectedDeptId = dept.id
                                    deptName = dept.name
                                },
                                label = { Text(dept.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = deptName,
                    onValueChange = {
                        deptName = it
                        selectedDeptId = departments.firstOrNull { d -> d.name.equals(it.trim(), ignoreCase = true) }?.id
                    },
                    label = { Text(strings.placementDepartmentHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableYears.forEach { yr ->
                        FilterChip(
                            selected = academicYear == yr,
                            onClick = { academicYear = yr },
                            label = { Text(yr) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickSections.forEach { sec ->
                        FilterChip(
                            selected = sectionName == sec,
                            onClick = { sectionName = sec },
                            label = { Text(sec) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    label = { Text(strings.placementSectionHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        studentCode.trim(),
                        studentName.trim(),
                        selectedDeptId,
                        deptName.trim().ifBlank { null },
                        academicYear.trim().ifBlank { null },
                        sectionName.trim().ifBlank { null }
                    )
                },
                enabled = studentCode.isNotBlank() && studentName.isNotBlank(),
                modifier = Modifier.testTag("confirm_upsert_roster")
            ) {
                Text(if (isAr) "حفظ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

