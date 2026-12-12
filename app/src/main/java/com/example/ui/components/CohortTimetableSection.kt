package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RenewableEnergyTimetablePreset
import com.example.data.model.ScheduleItemType
import com.example.data.model.ScheduleTimetable
import com.example.data.model.TimetableSlot
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.SleekDarkCard
import com.example.ui.viewmodel.UniCoreViewModel
import com.example.util.ArabicNormalizer
import com.example.util.XlsxHelper

private data class TimetableDayTab(val id: Int, val ar: String, val en: String)

private val TIMETABLE_DAYS = listOf(
    TimetableDayTab(0, "السبت", "Saturday"),
    TimetableDayTab(1, "الأحد", "Sunday"),
    TimetableDayTab(2, "الاثنين", "Monday"),
    TimetableDayTab(3, "الثلاثاء", "Tuesday"),
    TimetableDayTab(4, "الأربعاء", "Wednesday"),
    TimetableDayTab(5, "الخميس", "Thursday"),
    TimetableDayTab(6, "الجمعة", "Friday")
)

private enum class StudentTimetableScopeFilter {
    MY_ALL,
    GENERAL_ONLY,
    MY_SECTION_ONLY
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.cohortWeeklyTimetableItems(
    userRole: UserRole,
    userProfile: UserProfile?,
    canManage: Boolean,
    timetableState: UniCoreViewModel.ScheduleTimetableUiState,
    selectedBundleId: String?,
    onSelectBundleId: (String) -> Unit,
    selectedDayFilter: Int?,
    onSelectDayFilter: (Int?) -> Unit,
    selectedSectionFilter: String,
    onSelectSectionFilter: (String) -> Unit,
    onRefreshTimetable: () -> Unit,
    onOpenQuickImport: () -> Unit,
    onStartSlotQr: (TimetableSlot, ScheduleTimetable) -> Unit
) {
    val bundles = timetableState.bundles
    val activeBundle = bundles.firstOrNull { it.id == selectedBundleId } ?: bundles.firstOrNull()

    item(key = "cohort_timetable_header_card") {
        val strings = LocalAppStrings.current
        val isAr = strings.language == AppLanguage.ARABIC
        val canManageTimetable = com.unicore.core.rbac.UniCoreRbac.capabilitiesFor(userRole).canManageTimetable
        val isStudent = userRole == UserRole.STUDENT

        val availableDays = remember(activeBundle) {
            val presentDays = activeBundle?.entries?.map { it.dayOfWeek }?.toSet().orEmpty()
            TIMETABLE_DAYS.filter { it.id < 6 || it.id in presentDays }
        }
        val staffSectionScopes = remember(activeBundle) {
            activeBundle?.entries
                ?.map { it.sectionScope.trim() }
                ?.filter { it.isNotBlank() && ArabicNormalizer.normalizeSectionKey(it) != "ALL" }
                ?.distinct()
                .orEmpty()
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cohort_weekly_timetable_card"),
            colors = CardDefaults.cardColors(containerColor = SleekDarkCard),
            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.42f))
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
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.weeklyTimetableTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AmberSpark
                        )
                        if (activeBundle != null) {
                            Text(
                                text = activeBundle.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (activeBundle.universitySubtitle.isNotBlank()) {
                                Text(
                                    text = activeBundle.universitySubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        color = when {
                            timetableState.isBundledFallback -> GoldGlow.copy(alpha = 0.16f)
                            timetableState.isFromCache -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            1.dp,
                            if (timetableState.isBundledFallback) GoldGlow.copy(alpha = 0.45f) else EmeraldLight.copy(alpha = 0.45f)
                        )
                    ) {
                        Text(
                            text = when {
                                timetableState.isBundledFallback -> strings.bundledPresetBadge
                                timetableState.isFromCache -> strings.cacheTtl60Badge
                                else -> strings.liveServerBadge
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (timetableState.isBundledFallback) AmberSpark else EmeraldLight,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (activeBundle != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOfNotNull(
                            activeBundle.departmentName.takeIf { it.isNotBlank() },
                            activeBundle.academicYear.takeIf { it.isNotBlank() },
                            activeBundle.academicSeason.takeIf { it.isNotBlank() },
                            activeBundle.sectionScope.takeIf { it.isNotBlank() },
                            "${activeBundle.entries.size} ${strings.periodsCountSuffix}",
                            if (!activeBundle.isBundledFallback) "v${activeBundle.version}" else null
                        ).forEach { badge ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = onRefreshTimetable,
                        enabled = !timetableState.isRefreshing,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("refresh_lectures_timetable_button")
                    ) {
                        if (timetableState.isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = strings.refreshTimetableAction, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.size(6.dp))
                        Text(strings.refreshTimetableAction)
                    }

                    if (canManageTimetable) {
                        Button(
                            onClick = onOpenQuickImport,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldGlow,
                                contentColor = SleekDarkCard
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("super_admin_quick_timetable_import_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = strings.quickTimetableImportAction, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.quickTimetableImportAction, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (bundles.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bundles.forEach { b ->
                            FilterChip(
                                selected = activeBundle?.id == b.id,
                                onClick = { onSelectBundleId(b.id) },
                                label = { Text("${b.academicYear} • ${b.departmentName}") }
                            )
                        }
                    }
                }

                if (!timetableState.error.isNullOrBlank()) {
                    Text(
                        text = timetableState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Day filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedDayFilter == null,
                        onClick = { onSelectDayFilter(null) },
                        label = { Text(strings.allDaysFilter) },
                        modifier = Modifier.testTag("timetable_day_filter_all")
                    )
                    availableDays.forEach { d ->
                        FilterChip(
                            selected = selectedDayFilter == d.id,
                            onClick = { onSelectDayFilter(d.id) },
                            label = { Text(if (isAr) d.ar else d.en) },
                            modifier = Modifier.testTag("timetable_day_filter_${d.id}")
                        )
                    }
                }

                // Section filter chips (strict isolation for students)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isStudent) {
                        val studentSec = userProfile?.sectionName.orEmpty().trim()
                        FilterChip(
                            selected = selectedSectionFilter == StudentTimetableScopeFilter.MY_ALL.name,
                            onClick = { onSelectSectionFilter(StudentTimetableScopeFilter.MY_ALL.name) },
                            label = { Text(strings.mySectionAndGeneralFilter) },
                            modifier = Modifier.testTag("timetable_section_filter_my_all")
                        )
                        FilterChip(
                            selected = selectedSectionFilter == StudentTimetableScopeFilter.GENERAL_ONLY.name,
                            onClick = { onSelectSectionFilter(StudentTimetableScopeFilter.GENERAL_ONLY.name) },
                            label = { Text(strings.generalLecturesOnlyFilter) },
                            modifier = Modifier.testTag("timetable_section_filter_general")
                        )
                        if (studentSec.isNotBlank()) {
                            FilterChip(
                                selected = selectedSectionFilter == StudentTimetableScopeFilter.MY_SECTION_ONLY.name,
                                onClick = { onSelectSectionFilter(StudentTimetableScopeFilter.MY_SECTION_ONLY.name) },
                                label = { Text(studentSec) },
                                modifier = Modifier.testTag("timetable_section_filter_my_sec")
                            )
                        }
                    } else {
                        FilterChip(
                            selected = selectedSectionFilter == "STAFF_ALL",
                            onClick = { onSelectSectionFilter("STAFF_ALL") },
                            label = { Text(strings.allTypes) },
                            modifier = Modifier.testTag("timetable_section_filter_staff_all")
                        )
                        FilterChip(
                            selected = selectedSectionFilter == "GENERAL_ONLY",
                            onClick = { onSelectSectionFilter("GENERAL_ONLY") },
                            label = { Text(strings.generalLecturesOnlyFilter) },
                            modifier = Modifier.testTag("timetable_section_filter_staff_general")
                        )
                        staffSectionScopes.forEach { scopeLabel ->
                            FilterChip(
                                selected = selectedSectionFilter == scopeLabel,
                                onClick = { onSelectSectionFilter(scopeLabel) },
                                label = { Text(scopeLabel) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (timetableState.isLoading && activeBundle == null) {
        item(key = "cohort_timetable_loading") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        }
        return
    }

    if (activeBundle != null) {
        val isStudent = userRole == UserRole.STUDENT
        val studentSection = userProfile?.sectionName.orEmpty().trim()

        val filteredSlots = activeBundle.entries
            .filter { slot ->
                val dayOk = selectedDayFilter == null || slot.dayOfWeek == selectedDayFilter
                val isGeneralSlot = ArabicNormalizer.normalizeSectionKey(slot.sectionScope) == "ALL"
                val sectionOk = if (isStudent) {
                    val withinStudentIsolation = isGeneralSlot ||
                        studentSection.isBlank() ||
                        ArabicNormalizer.sectionsMatch(studentSection, slot.sectionScope)
                    if (!withinStudentIsolation) {
                        false
                    } else {
                        when (selectedSectionFilter) {
                            StudentTimetableScopeFilter.GENERAL_ONLY.name -> isGeneralSlot
                            StudentTimetableScopeFilter.MY_SECTION_ONLY.name -> !isGeneralSlot
                            else -> true
                        }
                    }
                } else {
                    when (selectedSectionFilter) {
                        "GENERAL_ONLY" -> isGeneralSlot
                        "STAFF_ALL", StudentTimetableScopeFilter.MY_ALL.name, "" -> true
                        else -> ArabicNormalizer.normalizeSectionKey(slot.sectionScope) ==
                            ArabicNormalizer.normalizeSectionKey(selectedSectionFilter) ||
                            slot.sectionScope.equals(selectedSectionFilter, ignoreCase = true)
                    }
                }
                dayOk && sectionOk
            }
            .sortedWith(compareBy<TimetableSlot> { it.dayOfWeek }.thenBy { it.orderIndex })

        if (filteredSlots.isEmpty()) {
            item(key = "cohort_timetable_empty") {
                val emptyStrings = LocalAppStrings.current
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = emptyStrings.noScheduleTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(
                items = filteredSlots,
                key = { idx, slot -> "tt_${activeBundle.id}_${slot.dayOfWeek}_${slot.orderIndex}_$idx" }
            ) { idx, slot ->
                TimetablePeriodCard(
                    slot = slot,
                    canManage = canManage,
                    onStartSlotQr = { onStartSlotQr(slot, activeBundle) },
                    modifier = Modifier.testTag("timetable_slot_card_$idx")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimetablePeriodCard(
    slot: TimetableSlot,
    canManage: Boolean,
    onStartSlotQr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    val dayMeta = TIMETABLE_DAYS.firstOrNull { it.id == slot.dayOfWeek } ?: TIMETABLE_DAYS.first()
    val dayLabel = if (isAr) dayMeta.ar else dayMeta.en
    val isSection = slot.slotType == ScheduleItemType.SECTION.name
    val isGeneral = ArabicNormalizer.normalizeSectionKey(slot.sectionScope) == "ALL"

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isGeneral) GoldGlow.copy(alpha = 0.42f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = GoldGlow.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = AmberSpark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    color = if (isSection) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = if (isSection) strings.scheduleTypeSection else strings.generalLecturesOnlyFilter,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = slot.sectionScope,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (slot.startTimeText.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(12.dp))
                            Text(
                                text = listOf(slot.startTimeText, slot.endTimeText).filter { it.isNotBlank() }.joinToString(" – "),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            Text(
                text = slot.subject,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.Person,
                    contentDescription = strings.instructorRoleLabel,
                    modifier = Modifier.size(16.dp),
                    tint = AmberSpark
                )
                Text(
                    text = "${strings.instructorRoleLabel}: ${slot.instructorName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = strings.hallOrLabLabel,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${strings.hallOrLabLabel}: ${slot.roomOrLab}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (canManage) {
                    OutlinedButton(
                        onClick = onStartSlotQr,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = strings.startQrAttendanceAction, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("QR")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuperAdminQuickTimetableDialog(
    activeBundle: ScheduleTimetable?,
    initialSheetUrl: String = "",
    onDismiss: () -> Unit,
    onPublishOfficial2026: () -> Unit,
    onPublishRaw: (
        rawText: String,
        timetableId: String,
        titleOverride: String?,
        subtitleOverride: String?,
        departmentName: String,
        academicYear: String,
        academicSeason: String,
        sectionScope: String
    ) -> Unit,
    onImportFileUri: (
        uri: Uri,
        timetableId: String,
        titleOverride: String?,
        subtitleOverride: String?,
        departmentName: String,
        academicYear: String,
        academicSeason: String,
        sectionScope: String
    ) -> Unit,
    onSyncUrl: (
        rawUrl: String,
        timetableId: String,
        departmentName: String,
        academicYear: String,
        academicSeason: String,
        sectionScope: String
    ) -> Unit,
    onDeleteTimetable: (String) -> Unit,
    canDeleteTimetable: Boolean = true
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current
    val preset = remember { RenewableEnergyTimetablePreset.buildDefaultTimetable() }
    val seedTimetable = activeBundle ?: preset

    var timetableId by rememberSaveable { mutableStateOf(seedTimetable.id.ifBlank { RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID }) }
    var academicYear by rememberSaveable { mutableStateOf(seedTimetable.academicYear.ifBlank { RenewableEnergyTimetablePreset.ACADEMIC_YEAR }) }
    var departmentName by rememberSaveable { mutableStateOf(seedTimetable.departmentName.ifBlank { RenewableEnergyTimetablePreset.DEPARTMENT_NAME }) }
    var academicSeason by rememberSaveable { mutableStateOf(seedTimetable.academicSeason.ifBlank { RenewableEnergyTimetablePreset.ACADEMIC_SEASON }) }
    var sectionScope by rememberSaveable { mutableStateOf(seedTimetable.sectionScope.ifBlank { RenewableEnergyTimetablePreset.SECTION_SCOPE }) }
    var titleOverride by rememberSaveable { mutableStateOf(seedTimetable.title) }
    var urlInput by rememberSaveable { mutableStateOf(initialSheetUrl) }
    var rawText by remember { mutableStateOf(XlsxHelper.serializeTimetableToCsv(seedTimetable)) }

    LaunchedEffect(activeBundle?.id, activeBundle?.version) {
        if (activeBundle != null) {
            timetableId = activeBundle.id.ifBlank { RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID }
            academicYear = activeBundle.academicYear
            departmentName = activeBundle.departmentName
            academicSeason = activeBundle.academicSeason
            sectionScope = activeBundle.sectionScope
            titleOverride = activeBundle.title
            rawText = XlsxHelper.serializeTimetableToCsv(activeBundle)
        }
    }

    val previewParse = remember(rawText, departmentName, academicYear, academicSeason, sectionScope) {
        runCatching {
            XlsxHelper.parseTimetableInput(
                rawText = rawText,
                defaultDepartment = departmentName,
                defaultYear = academicYear,
                defaultSeason = academicSeason,
                defaultSectionScope = sectionScope
            )
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportFileUri(
                uri,
                timetableId.trim().ifBlank { RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID },
                titleOverride.takeIf { it.isNotBlank() },
                null,
                departmentName.trim(),
                academicYear.trim(),
                academicSeason.trim(),
                sectionScope.trim()
            )
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.quickTimetableImportAction, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.timetableJsonCsvHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = {
                        onPublishOfficial2026()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldGlow,
                        contentColor = SleekDarkCard
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("publish_official_renewable_2026_button")
                ) {
                    Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.publishOfficial2026Btn, fontWeight = FontWeight.Bold)
                }

                HorizontalDivider()

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = academicYear,
                        onValueChange = { academicYear = it },
                        label = { Text(strings.academicYearLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = departmentName,
                        onValueChange = { departmentName = it },
                        label = { Text(strings.departmentNameLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sectionScope,
                        onValueChange = { sectionScope = it },
                        label = { Text(strings.sectionScopeLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = academicSeason,
                        onValueChange = { academicSeason = it },
                        label = { Text("Season / العام") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = titleOverride,
                    onValueChange = { titleOverride = it },
                    label = { Text(strings.courseTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = timetableId,
                    onValueChange = { timetableId = it },
                    label = { Text("Timetable ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            filePicker.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/json",
                                    "text/plain",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("upload_timetable_file_button")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("CSV / JSON / XLSX")
                    }

                    OutlinedButton(
                        onClick = {
                            val json = XlsxHelper.serializeTimetableToJson(seedTimetable)
                            rawText = json
                            clipboard.setText(AnnotatedString(json))
                            Toast.makeText(context, strings.copyJsonAction, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("copy_timetable_json_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(strings.copyJsonAction)
                    }

                    OutlinedButton(
                        onClick = {
                            val csv = XlsxHelper.serializeTimetableToCsv(seedTimetable)
                            rawText = csv
                            clipboard.setText(AnnotatedString(csv))
                            Toast.makeText(context, strings.copyCsvAction, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("copy_timetable_csv_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(strings.copyCsvAction)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text(strings.scheduleImportUrlLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            if (urlInput.isNotBlank()) {
                                onSyncUrl(
                                    urlInput.trim(),
                                    timetableId.trim().ifBlank { RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID },
                                    departmentName.trim(),
                                    academicYear.trim(),
                                    academicSeason.trim(),
                                    sectionScope.trim()
                                )
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("sync_timetable_url_button")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = strings.syncScheduleAction, modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("CSV / JSON") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("timetable_raw_input")
                )

                val previewMsg = previewParse.fold(
                    onSuccess = { p -> "✓ ${p.entries.size} ${strings.periodsCountSuffix} (${p.academicYear} • ${p.departmentName})" },
                    onFailure = { "⚠️ تعذر قراءة الصيغة الحالية — راجع CSV أو JSON." }
                )
                Text(
                    text = previewMsg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (previewParse.isSuccess && (previewParse.getOrNull()?.entries?.isNotEmpty() == true)) {
                        EmeraldLight
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )

                if (canDeleteTimetable && activeBundle != null && !activeBundle.isBundledFallback) {
                    OutlinedButton(
                        onClick = {
                            onDeleteTimetable(activeBundle.id)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("delete_published_timetable_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(strings.deleteTimetableAction, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onPublishRaw(
                        rawText,
                        timetableId.trim().ifBlank { RenewableEnergyTimetablePreset.DEFAULT_TIMETABLE_ID },
                        titleOverride.trim().takeIf { it.isNotBlank() },
                        null,
                        departmentName.trim(),
                        academicYear.trim(),
                        academicSeason.trim(),
                        sectionScope.trim()
                    )
                    onDismiss()
                },
                enabled = previewParse.getOrNull()?.entries?.isNotEmpty() == true,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("publish_timetable_raw_button")
            ) {
                Text(strings.publishTimetableAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}
