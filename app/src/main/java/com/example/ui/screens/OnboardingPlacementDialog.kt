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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AcademicDepartment
import com.example.data.model.AcademicSection
import com.example.data.model.StudentRosterEntry
import com.example.data.model.UserProfile
import com.example.data.preferences.AppLanguage
import com.example.security.InputValidator
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.SleekDarkCard
import com.example.util.ArabicNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnboardingPlacementDialog(
    userProfile: UserProfile?,
    departments: List<AcademicDepartment>,
    academicSections: List<AcademicSection> = emptyList(),
    isBlockingFirstTime: Boolean,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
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

    var showInstructionsStep by remember(userProfile?.userId, isBlockingFirstTime) {
        mutableStateOf(isBlockingFirstTime)
    }
    var studentCode by remember(userProfile?.userId) {
        mutableStateOf(userProfile?.studentCode.orEmpty())
    }
    var fullName by remember(userProfile?.userId) {
        mutableStateOf(userProfile?.displayName.orEmpty())
    }
    var selectedDeptId by remember(userProfile?.userId) {
        mutableStateOf(
            userProfile?.departmentId?.takeIf { it.isNotBlank() }
                ?: departments.firstOrNull()?.id
        )
    }
    var customDepartmentName by remember(userProfile?.userId) {
        mutableStateOf(
            userProfile?.departmentName?.takeIf { it.isNotBlank() }
                ?: departments.firstOrNull()?.name
                ?: ""
        )
    }
    var selectedYear by remember(userProfile?.userId) {
        mutableStateOf(userProfile?.academicYear.orEmpty())
    }
    var sectionName by remember(userProfile?.userId) {
        mutableStateOf(userProfile?.sectionName.orEmpty())
    }
    var rosterPreview by remember { mutableStateOf<StudentRosterEntry?>(null) }
    var isLookingUp by remember { mutableStateOf(false) }
    var lookupError by remember { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(departments) {
        if (selectedDeptId.isNullOrBlank() && customDepartmentName.isBlank() && departments.isNotEmpty()) {
            selectedDeptId = departments.first().id
            customDepartmentName = departments.first().name
        }
    }

    fun clearAllErrors() {
        localError = null
        lookupError = null
        onClearError()
    }

    fun applyRosterDefaults(entry: StudentRosterEntry?) {
        rosterPreview = entry
        if (entry == null) return
        val entryDeptId = entry.departmentId?.takeIf { it.isNotBlank() }
        val entryDeptName = entry.departmentName?.takeIf { it.isNotBlank() }
        if (entryDeptId != null) {
            selectedDeptId = entryDeptId
        } else if (entryDeptName != null) {
            val matchedDept = departments.firstOrNull {
                ArabicNormalizer.normalizeArabicName(it.name) ==
                    ArabicNormalizer.normalizeArabicName(entryDeptName)
            }
            if (matchedDept != null) {
                selectedDeptId = matchedDept.id
                customDepartmentName = matchedDept.name
            } else {
                selectedDeptId = null
                customDepartmentName = entryDeptName
            }
        }
        entry.academicYear?.takeIf { it.isNotBlank() }?.let {
            selectedYear = it
        }
        entry.sectionName?.takeIf { it.isNotBlank() }?.let {
            sectionName = it
        }
    }

    LaunchedEffect(studentCode) {
        val norm = ArabicNormalizer.normalizeStudentCode(studentCode)
        if (norm.length < 3) {
            rosterPreview = null
            lookupError = null
            return@LaunchedEffect
        }
        delay(450L)
        isLookingUp = true
        try {
            val res = onLookupRoster(norm)
            if (res.isSuccess) {
                lookupError = null
                applyRosterDefaults(res.getOrNull())
            } else {
                rosterPreview = null
                lookupError = InputValidator.safeUserErrorMessage(
                    res.exceptionOrNull(),
                    if (isAr) "تعذر التحقق من الكود في كشف الطلاب." else "Could not check student roster."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            rosterPreview = null
            lookupError = InputValidator.safeUserErrorMessage(
                e,
                if (isAr) "تعذر التحقق من الكود في كشف الطلاب." else "Could not check student roster."
            )
        } finally {
            isLookingUp = false
        }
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
    val quickSections = remember(academicSections, selectedDeptId, selectedYear) {
        val dynamic = academicSections
            .filter { sec ->
                val deptMatches = sec.departmentId.isNullOrBlank() || selectedDeptId.isNullOrBlank() || sec.departmentId == selectedDeptId
                val yearMatches = sec.academicYear.isNullOrBlank() ||
                    sec.academicYear.equals("ALL", ignoreCase = true) ||
                    selectedYear.isBlank() ||
                    sec.academicYear.equals(selectedYear.trim(), ignoreCase = true)
                deptMatches && yearMatches
            }
            .sortedWith(compareBy<AcademicSection> { it.orderIndex }.thenBy { it.name })
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        dynamic.ifEmpty {
            listOf("سكشن 1", "سكشن 2", "سكشن 3", "سكشن 4", "Section A", "Section B")
        }
    }

    val effectiveDeptName = (selectedDept?.name ?: customDepartmentName).trim()
    val normCode = ArabicNormalizer.normalizeStudentCode(studentCode)
    val displayError = localError ?: errorMessage

    AlertDialog(
        onDismissRequest = { if (!isBlockingFirstTime && !isSaving) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBlockingFirstTime && !isSaving,
            dismissOnClickOutside = !isBlockingFirstTime && !isSaving
        ),
        icon = {
            Surface(
                color = if (showInstructionsStep) SleekDarkCard else MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                border = if (showInstructionsStep) BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f)) else null
            ) {
                Icon(
                    imageVector = if (showInstructionsStep) Icons.Default.Info else Icons.Default.School,
                    contentDescription = if (showInstructionsStep) strings.studentGuidelinesCardTitle else strings.placementTitle,
                    tint = if (showInstructionsStep) AmberSpark else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = if (showInstructionsStep) strings.studentGuidelinesCardTitle else strings.placementTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (showInstructionsStep) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("placement_instructions_step"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = SleekDarkCard,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.studentGuidelinesBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.placementSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { showInstructionsStep = true },
                        modifier = Modifier.testTag("placement_view_instructions_button")
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.campusInstructionsTab)
                    }
                }

                if (!displayError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("placement_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = displayError,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = studentCode,
                        onValueChange = {
                            studentCode = it
                            clearAllErrors()
                        },
                        enabled = !isSaving,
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
                            clearAllErrors()
                            scope.launch {
                                isLookingUp = true
                                try {
                                    val res = onLookupRoster(studentCode)
                                    if (res.isSuccess) {
                                        val entry = res.getOrNull()
                                        applyRosterDefaults(entry)
                                        if (entry == null) {
                                            lookupError = if (isAr) {
                                                "لم يتم العثور على هذا الكود في كشف الطلاب."
                                            } else {
                                                "Student code not found in roster."
                                            }
                                        }
                                    } else {
                                        rosterPreview = null
                                        lookupError = InputValidator.safeUserErrorMessage(
                                            res.exceptionOrNull(),
                                            if (isAr) "تعذر التحقق من الكود." else "Roster lookup failed."
                                        )
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    rosterPreview = null
                                    lookupError = InputValidator.safeUserErrorMessage(
                                        e,
                                        if (isAr) "تعذر التحقق من الكود." else "Roster lookup failed."
                                    )
                                } finally {
                                    isLookingUp = false
                                }
                            }
                        },
                        enabled = normCode.length >= 2 && !isLookingUp && !isSaving,
                        modifier = Modifier.testTag("lookup_roster_button")
                    ) {
                        if (isLookingUp) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(strings.verifyRosterAction)
                        }
                    }
                }

                if (!lookupError.isNullOrBlank()) {
                    Text(
                        text = lookupError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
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
                    onValueChange = {
                        fullName = it
                        clearAllErrors()
                    },
                    enabled = !isSaving,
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
                                enabled = !isSaving,
                                onClick = {
                                    selectedDeptId = dept.id
                                    customDepartmentName = dept.name
                                    if (selectedYear !in dept.years) {
                                        selectedYear = dept.years.firstOrNull().orEmpty()
                                    }
                                    clearAllErrors()
                                },
                                label = { Text(dept.name) },
                                modifier = Modifier.testTag("placement_dept_${dept.id}")
                            )
                        }
                        FilterChip(
                            selected = selectedDeptId == null,
                            enabled = !isSaving,
                            onClick = {
                                selectedDeptId = null
                                clearAllErrors()
                            },
                            label = { Text(strings.unassignedDept) }
                        )
                    }
                }

                if (departments.isEmpty() || selectedDeptId == null) {
                    OutlinedTextField(
                        value = customDepartmentName,
                        onValueChange = {
                            customDepartmentName = it
                            clearAllErrors()
                        },
                        enabled = !isSaving,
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
                            enabled = !isSaving,
                            onClick = {
                                selectedYear = yearLabel
                                clearAllErrors()
                            },
                            label = { Text(yearLabel) },
                            modifier = Modifier.testTag("placement_year_$yearLabel")
                        )
                    }
                }
                OutlinedTextField(
                    value = selectedYear,
                    onValueChange = {
                        selectedYear = it
                        clearAllErrors()
                    },
                    enabled = !isSaving,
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
                            enabled = !isSaving,
                            onClick = {
                                sectionName = sec
                                clearAllErrors()
                            },
                            label = { Text(sec) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = {
                        sectionName = it
                        clearAllErrors()
                    },
                    enabled = !isSaving,
                    label = { Text(strings.placementSectionHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("placement_section_input")
                )
            }
            }
        },
        confirmButton = {
            if (showInstructionsStep) {
                Button(
                    onClick = { showInstructionsStep = false },
                    modifier = Modifier.testTag("placement_instructions_continue_button")
                ) {
                    Text(strings.understandAndContinuePlacement)
                }
            } else {
                Button(
                    onClick = {
                        val trimmedName = fullName.trim()
                        val trimmedYear = selectedYear.trim()
                        val trimmedSection = sectionName.trim()
                        when {
                            normCode.length < 2 -> {
                                localError = if (isAr) {
                                    "أدخل كود الطالب الجامعي الصحيح (رقمان على الأقل)."
                                } else {
                                    "Enter a valid student code (at least 2 characters)."
                                }
                            }
                            trimmedName.length < 3 -> {
                                localError = if (isAr) {
                                    "يرجى إدخال الاسم الكامل المطابق لكشف الكلية (3 أحرف على الأقل)."
                                } else {
                                    "Enter your full name as registered in the roster (at least 3 characters)."
                                }
                            }
                            effectiveDeptName.length < 2 -> {
                                localError = if (isAr) {
                                    "يرجى اختيار أو كتابة القسم العلمي."
                                } else {
                                    "Please choose or enter your department."
                                }
                            }
                            trimmedYear.isEmpty() -> {
                                localError = if (isAr) {
                                    "يرجى اختيار أو كتابة الفرقة الدراسية."
                                } else {
                                    "Please choose or enter your academic year."
                                }
                            }
                            trimmedSection.isEmpty() -> {
                                localError = if (isAr) {
                                    "يرجى اختيار أو كتابة رقم السكشن."
                                } else {
                                    "Please choose or enter your section."
                                }
                            }
                            else -> {
                                clearAllErrors()
                                onSavePlacement(
                                    normCode,
                                    trimmedName,
                                    selectedDept?.id,
                                    effectiveDeptName,
                                    trimmedYear,
                                    trimmedSection
                                )
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("confirm_placement_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(strings.savePlacementAction)
                }
            }
        },
        dismissButton = {
            if (!isBlockingFirstTime) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("cancel_placement_button")
                ) {
                    Text(strings.cancelAction)
                }
            }
        }
    )
}
