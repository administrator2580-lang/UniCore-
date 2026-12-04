package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AcademicDepartment
import com.example.data.model.StudentRosterEntry
import com.example.data.model.UserProfile
import com.example.data.preferences.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.util.ArabicNormalizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnboardingPlacementDialog(
    userProfile: UserProfile?,
    departments: List<AcademicDepartment>,
    isBlockingFirstTime: Boolean,
    onLookupRoster: suspend (String) -> Result<StudentRosterEntry?> = { Result.success(null) },
    onDismiss: () -> Unit,
    onSavePlacement: (
        studentCode: String,
        enteredFullName: String,
        departmentId: String?,
        departmentName: String,
        academicYear: String,
        sectionName: String
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    val scope = rememberCoroutineScope()

    var studentCode by remember(userProfile?.studentCode) {
        mutableStateOf(userProfile?.studentCode.orEmpty())
    }
    var fullName by remember(userProfile?.displayName) {
        mutableStateOf(userProfile?.displayName.orEmpty())
    }
    var selectedDeptId by remember(userProfile?.departmentId, departments) {
        mutableStateOf(
            userProfile?.departmentId?.takeIf { it.isNotBlank() }
                ?: departments.firstOrNull()?.id
        )
    }
    var customDepartmentName by remember(userProfile?.departmentName) {
        mutableStateOf(
            userProfile?.departmentName?.takeIf { it.isNotBlank() }
                ?: departments.firstOrNull()?.name
                ?: ""
        )
    }
    var selectedYear by remember(userProfile?.academicYear) {
        mutableStateOf(userProfile?.academicYear.orEmpty())
    }
    var sectionName by remember(userProfile?.sectionName) {
        mutableStateOf(userProfile?.sectionName.orEmpty())
    }
    var rosterPreview by remember { mutableStateOf<StudentRosterEntry?>(null) }
    var isLookingUp by remember { mutableStateOf(false) }

    fun applyRosterDefaults(entry: StudentRosterEntry?) {
        rosterPreview = entry
        if (entry == null) return
        if (!entry.departmentId.isNullOrBlank()) {
            selectedDeptId = entry.departmentId
        } else if (!entry.departmentName.isNullOrBlank()) {
            val matchedDept = departments.firstOrNull {
                ArabicNormalizer.normalizeArabicName(it.name) ==
                    ArabicNormalizer.normalizeArabicName(entry.departmentName)
            }
            if (matchedDept != null) {
                selectedDeptId = matchedDept.id
                customDepartmentName = matchedDept.name
            } else {
                selectedDeptId = null
                customDepartmentName = entry.departmentName
            }
        }
        if (!entry.academicYear.isNullOrBlank()) {
            selectedYear = entry.academicYear
        }
        if (!entry.sectionName.isNullOrBlank()) {
            sectionName = entry.sectionName
        }
    }

    LaunchedEffect(studentCode) {
        val norm = ArabicNormalizer.normalizeStudentCode(studentCode)
        if (norm.length < 3) {
            rosterPreview = null
            return@LaunchedEffect
        }
        delay(450L)
        isLookingUp = true
        val res = onLookupRoster(norm)
        isLookingUp = false
        applyRosterDefaults(res.getOrNull())
    }

    val selectedDept = remember(departments, selectedDeptId) {
        departments.firstOrNull { it.id == selectedDeptId }
    }
    val defaultYears = remember {
        listOf("الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة")
    }
    val availableYears = remember(selectedDept) {
        selectedDept?.years?.takeIf { it.isNotEmpty() } ?: defaultYears
    }
    val quickSections = remember {
        listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4", "Section A", "Section B")
    }

    val effectiveDeptName = (selectedDept?.name ?: customDepartmentName).trim()
    val normCode = ArabicNormalizer.normalizeStudentCode(studentCode)
    val canSave = normCode.length >= 2 &&
        fullName.trim().length >= 3 &&
        effectiveDeptName.length >= 2 &&
        selectedYear.trim().isNotEmpty() &&
        sectionName.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = { if (!isBlockingFirstTime) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBlockingFirstTime,
            dismissOnClickOutside = !isBlockingFirstTime
        ),
        icon = {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = strings.placementTitle,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = strings.placementTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.placementSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = studentCode,
                        onValueChange = { studentCode = it },
                        label = { Text(strings.studentCodeLabel) },
                        placeholder = { Text(strings.studentCodePlaceholder) },
                        leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("placement_student_code_input")
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isLookingUp = true
                                val res = onLookupRoster(studentCode)
                                isLookingUp = false
                                applyRosterDefaults(res.getOrNull())
                            }
                        },
                        enabled = normCode.length >= 2 && !isLookingUp,
                        modifier = Modifier.testTag("lookup_roster_button")
                    ) {
                        if (isLookingUp) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(strings.verifyRosterAction)
                        }
                    }
                }

                rosterPreview?.let { entry ->
                    val claimedOther = !entry.claimedByUid.isNullOrBlank() && entry.claimedByUid != userProfile?.userId
                    Surface(
                        color = if (claimedOther) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            1.dp,
                            if (claimedOther) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (claimedOther) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (claimedOther) {
                                    if (isAr) "هذا الكود مسجل لحساب طالب آخر بالفعل" else "This student code is already claimed by another account"
                                } else {
                                    val meta = listOfNotNull(entry.departmentName, entry.academicYear, entry.sectionName)
                                        .filter { it.isNotBlank() }.joinToString(" • ")
                                    if (isAr) {
                                        "تم العثور على الكود في كشف الطلاب" + if (meta.isNotBlank()) " ($meta)" else ""
                                    } else {
                                        "Code verified in student roster" + if (meta.isNotBlank()) " ($meta)" else ""
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (claimedOther) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(strings.fullNameConfirmLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("placement_full_name_input")
                )

                if (departments.isNotEmpty()) {
                    Text(
                        text = strings.placementDepartmentHint,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        departments.forEach { dept ->
                            FilterChip(
                                selected = selectedDeptId == dept.id,
                                onClick = {
                                    selectedDeptId = dept.id
                                    customDepartmentName = dept.name
                                    if (selectedYear !in dept.years) {
                                        selectedYear = dept.years.firstOrNull().orEmpty()
                                    }
                                },
                                label = { Text(dept.name) },
                                modifier = Modifier.testTag("placement_dept_${dept.id}")
                            )
                        }
                        FilterChip(
                            selected = selectedDeptId == null,
                            onClick = { selectedDeptId = null },
                            label = { Text(strings.unassignedDept) }
                        )
                    }
                }

                if (departments.isEmpty() || selectedDeptId == null) {
                    OutlinedTextField(
                        value = customDepartmentName,
                        onValueChange = { customDepartmentName = it },
                        label = { Text(strings.placementDepartmentHint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("placement_department_input")
                    )
                }

                Text(
                    text = strings.placementYearHint,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableYears.forEach { yearLabel ->
                        FilterChip(
                            selected = selectedYear == yearLabel,
                            onClick = { selectedYear = yearLabel },
                            label = { Text(yearLabel) },
                            modifier = Modifier.testTag("placement_year_$yearLabel")
                        )
                    }
                }
                OutlinedTextField(
                    value = selectedYear,
                    onValueChange = { selectedYear = it },
                    label = { Text(strings.placementYearHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("placement_year_input")
                )

                Text(
                    text = strings.placementSectionHint,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("placement_section_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSavePlacement(
                        normCode,
                        fullName.trim(),
                        selectedDept?.id,
                        effectiveDeptName,
                        selectedYear.trim(),
                        sectionName.trim()
                    )
                    if (!isBlockingFirstTime) onDismiss()
                },
                enabled = canSave,
                modifier = Modifier.testTag("confirm_placement_button")
            ) {
                Text(strings.savePlacementAction)
            }
        },
        dismissButton = {
            if (!isBlockingFirstTime) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancel_placement_button")
                ) {
                    Text(strings.cancelAction)
                }
            }
        }
    )
}

